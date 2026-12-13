"""Schema-agnostic InfluxDB discovery & historical replay adapter for data/influx_raw/."""

from __future__ import annotations

import argparse
import asyncio
import csv
import json
import os
import re
import sys
import time
from collections.abc import Iterator
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import aiomqtt
import psycopg
import yaml

from units import normalize_to_canonical

UNIT_RE = re.compile(r"\(([^)]+)\)|_([cCfFkK]|degC|pa|kPa|kW|kw|W|lps|L/s|rh|pct|%)$")


@dataclass
class DiscoveryFileSummary:
    file_path: str
    file_format: str
    row_count: int
    measurements: set[str] = field(default_factory=set)
    tags: dict[str, set[str]] = field(default_factory=dict)
    fields: dict[str, dict[str, Any]] = field(default_factory=dict)
    min_timestamp: str | None = None
    max_timestamp: str | None = None
    detected_units: dict[str, str] = field(default_factory=dict)


@dataclass
class NormalizedReplayRow:
    timestamp: datetime
    measurement: str
    tags: dict[str, str]
    fields: dict[str, float]


def _parse_timestamp(raw: str | int | float | None) -> datetime | None:
    if raw is None:
        return None
    text = str(raw).strip()
    if not text:
        return None
    if text.isdigit():
        num = int(text)
        if num > 10**17:
            return datetime.fromtimestamp(num / 1e9, tz=timezone.utc)
        if num > 10**14:
            return datetime.fromtimestamp(num / 1e6, tz=timezone.utc)
        if num > 10**11:
            return datetime.fromtimestamp(num / 1e3, tz=timezone.utc)
        return datetime.fromtimestamp(num, tz=timezone.utc)
    try:
        dt = datetime.fromisoformat(text.replace("Z", "+00:00"))
        return dt if dt.tzinfo is not None else dt.replace(tzinfo=timezone.utc)
    except ValueError:
        return None


def _detect_unit_from_name(field_name: str, metadata_unit: str | None = None) -> str:
    if metadata_unit and metadata_unit.strip():
        return metadata_unit.strip()
    match = UNIT_RE.search(field_name)
    if match:
        token = match.group(1) or match.group(2)
        if token:
            return f"inferred_from_name:{token}"
    return "unknown (verify before ingestion)"


def _split_lp_unquoted(text: str, sep: str) -> list[str]:
    parts: list[str] = []
    current: list[str] = []
    escaped = False
    in_quotes = False
    for ch in text:
        if escaped:
            current.append(ch)
            escaped = False
        elif ch == "\\":
            current.append(ch)
            escaped = True
        elif ch == '"':
            in_quotes = not in_quotes
            current.append(ch)
        elif ch == sep and not in_quotes:
            parts.append("".join(current))
            current = []
        else:
            current.append(ch)
    parts.append("".join(current))
    return parts


def _parse_lp_value(raw: str) -> float | None:
    s = raw.strip()
    if not s or s.startswith('"') or s.lower() in {"true", "false", "t", "f"}:
        return None
    if s.endswith("i") or s.endswith("u"):
        s = s[:-1]
    try:
        return float(s)
    except ValueError:
        return None


def _try_float(raw: str | None) -> float | None:
    if raw is None:
        return None
    s = raw.strip()
    if not s:
        return None
    try:
        return float(s)
    except ValueError:
        return None


def detect_file_format(path: Path) -> str:
    """Detect whether a file is InfluxDB annotated CSV, pivoted Flux CSV, plain CSV, or Line Protocol."""
    with path.open("r", encoding="utf-8", errors="replace") as f:
        sample_lines = [line.strip() for _, line in zip(range(20), f) if line.strip()]

    has_annotations = any(line.startswith("#datatype") or line.startswith("#group") for line in sample_lines)
    header_line = next((l for l in sample_lines if not l.startswith("#")), "")

    if has_annotations and "_field" in header_line and "_value" in header_line:
        return "influx_annotated_csv"

    if ",result,table," in header_line or header_line.startswith("result,table,"):
        return "influx_pivoted_csv"

    if path.suffix.lower() == ".csv":
        if has_annotations:
            return "influx_pivoted_csv"
        return "plain_csv"

    if sample_lines and "," in sample_lines[0] and not ("=" in sample_lines[0] and " " in sample_lines[0]):
        return "plain_csv"

    return "line_protocol"


def _update_ts_str(summary: DiscoveryFileSummary, ts_str: str) -> None:
    if summary.min_timestamp is None or ts_str < summary.min_timestamp:
        summary.min_timestamp = ts_str
    if summary.max_timestamp is None or ts_str > summary.max_timestamp:
        summary.max_timestamp = ts_str


def _record_field_stat(
    summary: DiscoveryFileSummary,
    field_name: str,
    val: float,
    unit_hint: str | None = None,
) -> None:
    stat = summary.fields.get(field_name)
    if stat is None:
        summary.fields[field_name] = {"min": val, "max": val, "count": 1}
        summary.detected_units[field_name] = _detect_unit_from_name(field_name, unit_hint)
    else:
        if val < stat["min"]:
            stat["min"] = val
        if val > stat["max"]:
            stat["max"] = val
        stat["count"] += 1


def _is_flux_header_row(row: list[str]) -> bool:
    if len(row) < 3:
        return False
    stripped = [c.strip() for c in row]
    return "result" in stripped and "table" in stripped and ("_time" in stripped or "_measurement" in stripped)


def _iter_csv_rows(
    path: Path,
    fmt: str,
    summary: DiscoveryFileSummary | None = None,
    max_rows: int = 0,
) -> Iterator[NormalizedReplayRow]:
    """Stream rows from annotated, pivoted multi-table, or plain CSV in constant memory."""
    reserved_meta = {"", "result", "table", "_start", "_stop", "_time", "_measurement", "_field", "_value", "unit", "_unit"}
    headers: list[str] = []
    seen_rows = 0

    with path.open("r", encoding="utf-8", errors="replace", newline="") as f:
        reader = csv.reader(f)
        for row in reader:
            if not row or all(not c.strip() for c in row):
                continue
            first_cell = row[0].lstrip()
            if first_cell.startswith("#"):
                continue

            if not headers or _is_flux_header_row(row):
                headers = [c.strip() for c in row]
                continue

            if len(row) != len(headers):
                # Fallback if an unexpected header shift appears without 'result,table'
                if any(c.strip() in {"_time", "timestamp", "time"} for c in row):
                    headers = [c.strip() for c in row]
                    continue

            rec = {headers[i]: row[i] for i in range(min(len(headers), len(row)))}

            if fmt == "influx_annotated_csv":
                ts_raw = rec.get("_time", "")
                ts = _parse_timestamp(ts_raw)
                if ts is None:
                    continue
                measurement = (rec.get("_measurement") or path.stem).strip()
                field_name = (rec.get("_field") or "value").strip()
                val = _try_float(rec.get("_value"))
                if val is None:
                    continue
                unit_hint = rec.get("unit") or rec.get("_unit")
                tags = {
                    k: v.strip()
                    for k, v in rec.items()
                    if k and k not in reserved_meta and v and v.strip() != ""
                }
                fields = {field_name: val}
            else:
                ts_col = next(
                    (
                        h
                        for h in headers
                        if h in {"_time", "time", "timestamp", "ts", "date"}
                        or "time" in h.lower()
                    ),
                    None,
                )
                ts_raw = rec.get(ts_col, "") if ts_col else ""
                ts = _parse_timestamp(ts_raw) if ts_col else datetime.now(timezone.utc)
                if ts is None:
                    continue

                measurement = (
                    rec.get("_measurement")
                    or rec.get("measurement")
                    or path.stem
                ).strip()
                unit_hint = (rec.get("unit") or rec.get("units") or "").strip() or None

                tags = {}
                fields = {}
                for k, raw_val in rec.items():
                    if not k or k in reserved_meta or k == ts_col or k in {"measurement", "units"}:
                        continue
                    num = _try_float(raw_val)
                    if num is not None:
                        fields[k] = num
                    elif raw_val and raw_val.strip() != "":
                        tags[k] = raw_val.strip()

                if not fields:
                    continue

            if summary is not None:
                summary.row_count += 1
                summary.measurements.add(measurement)
                for tk, tv in tags.items():
                    tset = summary.tags.get(tk)
                    if tset is None:
                        summary.tags[tk] = {tv}
                    elif len(tset) < 100:
                        tset.add(tv)
                _update_ts_str(summary, ts.isoformat())
                for fk, fv in fields.items():
                    _record_field_stat(summary, fk, fv, unit_hint)

            yield NormalizedReplayRow(
                timestamp=ts,
                measurement=measurement,
                tags=tags,
                fields=fields,
            )

            seen_rows += 1
            if max_rows > 0 and seen_rows >= max_rows:
                break


def _iter_line_protocol_rows(
    path: Path,
    summary: DiscoveryFileSummary | None = None,
    max_rows: int = 0,
) -> Iterator[NormalizedReplayRow]:
    seen_rows = 0
    with path.open("r", encoding="utf-8", errors="replace") as f:
        for raw_line in f:
            line = raw_line.strip()
            if not line or line.startswith("#"):
                continue
            sections = _split_lp_unquoted(line, " ")
            if len(sections) < 2:
                continue
            meas_and_tags = _split_lp_unquoted(sections[0], ",")
            measurement = meas_and_tags[0].replace("\\ ", " ")
            tags: dict[str, str] = {}
            for kv in meas_and_tags[1:]:
                if "=" in kv:
                    tk, tv = kv.split("=", 1)
                    tags[tk] = tv.replace("\\ ", " ")

            fields: dict[str, float] = {}
            for fkv in _split_lp_unquoted(sections[1], ","):
                if "=" in fkv:
                    fk, fv = fkv.split("=", 1)
                    parsed = _parse_lp_value(fv)
                    if parsed is not None:
                        fields[fk] = parsed

            if not fields:
                continue

            ts = _parse_timestamp(sections[2]) if len(sections) >= 3 else datetime.now(timezone.utc)
            if ts is None:
                ts = datetime.now(timezone.utc)

            if summary is not None:
                summary.row_count += 1
                summary.measurements.add(measurement)
                for tk, tv in tags.items():
                    tset = summary.tags.get(tk)
                    if tset is None:
                        summary.tags[tk] = {tv}
                    elif len(tset) < 100:
                        tset.add(tv)
                _update_ts_str(summary, ts.isoformat())
                for fk, fv in fields.items():
                    _record_field_stat(summary, fk, fv)

            yield NormalizedReplayRow(timestamp=ts, measurement=measurement, tags=tags, fields=fields)

            seen_rows += 1
            if max_rows > 0 and seen_rows >= max_rows:
                break


def parse_influx_file(
    path: Path,
    *,
    max_rows: int = 0,
) -> tuple[DiscoveryFileSummary, list[NormalizedReplayRow]]:
    """Parse any supported raw file into a summary and normalized row list."""
    fmt = detect_file_format(path)
    summary = DiscoveryFileSummary(file_path=str(path), file_format=fmt, row_count=0)
    if fmt == "line_protocol":
        rows = list(_iter_line_protocol_rows(path, summary=summary, max_rows=max_rows))
    else:
        rows = list(_iter_csv_rows(path, fmt, summary=summary, max_rows=max_rows))
    rows.sort(key=lambda r: r.timestamp)
    return summary, rows


def inspect_influx_file_summary(path: Path, *, max_rows: int = 0) -> DiscoveryFileSummary:
    """Stream a raw file in O(1) memory and return only its discovery summary."""
    fmt = detect_file_format(path)
    summary = DiscoveryFileSummary(file_path=str(path), file_format=fmt, row_count=0)
    iterator = (
        _iter_line_protocol_rows(path, summary=summary, max_rows=max_rows)
        if fmt == "line_protocol"
        else _iter_csv_rows(path, fmt, summary=summary, max_rows=max_rows)
    )
    for _ in iterator:
        pass
    return summary


def discover_directory(
    raw_dir: Path,
    *,
    max_rows_per_file: int = 0,
) -> tuple[list[DiscoveryFileSummary], list[NormalizedReplayRow]]:
    """Inspect all CSV / LP / TXT files in data/influx_raw/ and return summaries + rows."""
    if not raw_dir.exists():
        return [], []
    files = sorted(
        p for p in raw_dir.rglob("*") if p.is_file() and p.suffix.lower() in {".csv", ".lp", ".txt"}
    )
    summaries: list[DiscoveryFileSummary] = []
    all_rows: list[NormalizedReplayRow] = []
    for file_path in files:
        if file_path.name.lower() == "readme.txt":
            continue
        summary, rows = parse_influx_file(file_path, max_rows=max_rows_per_file)
        summaries.append(summary)
        all_rows.extend(rows)
    all_rows.sort(key=lambda r: r.timestamp)
    return summaries, all_rows


def discover_directory_summaries(
    raw_dir: Path,
    *,
    max_rows_per_file: int = 0,
) -> list[DiscoveryFileSummary]:
    """Stream-inspect all CSV / LP files in data/influx_raw/ without holding rows in RAM."""
    if not raw_dir.exists():
        return []
    files = sorted(
        p for p in raw_dir.rglob("*") if p.is_file() and p.suffix.lower() in {".csv", ".lp", ".txt"}
    )
    summaries: list[DiscoveryFileSummary] = []
    for file_path in files:
        if file_path.name.lower() == "readme.txt":
            continue
        summaries.append(inspect_influx_file_summary(file_path, max_rows=max_rows_per_file))
    return summaries


def build_discovery_report(summaries: list[DiscoveryFileSummary]) -> dict[str, Any]:
    """Build structured discovery report containing measurements, tags, fields, timestamps, units."""
    return {
        "files_inspected": len(summaries),
        "files": [
            {
                "file_path": s.file_path,
                "format": s.file_format,
                "row_count": s.row_count,
                "measurements": sorted(s.measurements),
                "tags": {k: sorted(v) for k, v in sorted(s.tags.items())},
                "fields": s.fields,
                "timestamps": {
                    "min": s.min_timestamp,
                    "max": s.max_timestamp,
                },
                "detected_units": s.detected_units,
            }
            for s in summaries
        ],
    }


def generate_draft_point_map(summaries: list[DiscoveryFileSummary], output_path: Path) -> dict[str, Any]:
    """Generate a draft influx_point_map.yaml leaving unmapped points explicit for human review."""
    mappings: list[dict[str, Any]] = []
    seen_keys: set[tuple[str, str]] = set()
    for s in summaries:
        meas_label = ", ".join(sorted(s.measurements)) or Path(s.file_path).stem
        for field_name, unit_desc in sorted(s.detected_units.items()):
            key = (meas_label, field_name)
            if key in seen_keys:
                continue
            seen_keys.add(key)
            mappings.append(
                {
                    "measurement": meas_label,
                    "source_field": field_name,
                    "detected_unit": unit_desc,
                    "canonical_point_id": "UNMAPPED_VERIFY_BEFORE_INGEST",
                    "conversion": "identity",
                }
            )

    draft = {
        "schema_verified": False,
        "notes": "Review detected_unit and assign canonical_point_id (e.g., ch01.chws_temp) before replay.",
        "mappings": mappings,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(yaml.safe_dump(draft, sort_keys=False), encoding="utf-8")
    return draft


def apply_low_delta_t_fault(metrics: dict[str, float]) -> dict[str, float]:
    """Inject a non-destructive demo Low Delta-T Syndrome fault in memory."""
    mutated = dict(metrics)
    chws = mutated.get("ch01.chws_temp", 6.8)
    mutated["ch01.chws_temp"] = chws
    mutated["ch01.chwr_temp"] = round(chws + 2.8, 3)
    mutated["ch01.chw_flow"] = max(mutated.get("ch01.chw_flow", 22.0), 22.0)
    mutated["ch01.power_kw"] = max(mutated.get("ch01.power_kw", 118.0), 118.0)
    return mutated


def shift_replay_timestamps(
    rows: list[NormalizedReplayRow],
    *,
    anchor_now: datetime | None = None,
    speed: int = 1,
) -> list[tuple[datetime, NormalizedReplayRow]]:
    """Shift historical timestamps relative to now() scaled by playback speed (1x, 10x, 60x)."""
    if not rows:
        return []
    if speed not in {1, 10, 60}:
        raise ValueError("speed must be 1, 10, or 60")
    now = anchor_now or datetime.now(timezone.utc)
    t0 = rows[0].timestamp
    shifted: list[tuple[datetime, NormalizedReplayRow]] = []
    for row in rows:
        delta_s = (row.timestamp - t0).total_seconds() / float(speed)
        shifted.append((now + timedelta(seconds=delta_s), row))
    return shifted


async def replay_rows(
    rows: list[NormalizedReplayRow],
    *,
    point_map_path: Path | None,
    speed: int = 1,
    inject_fault: str = "none",
    sink: str = "mqtt",
    mqtt_host: str = "localhost",
    mqtt_port: int = 1883,
    site_id: str = "hospital01",
    database_url: str | None = None,
    dry_run_rows: int = 0,
    realtime_sleep: bool = True,
) -> int:
    """Replay normalized rows to MQTT and/or TimescaleDB without modifying source files."""
    if not rows:
        return 0

    mapping_by_field: dict[str, dict[str, str]] = {}
    mapping_by_entity_field: dict[tuple[str, str], dict[str, str]] = {}
    if point_map_path and point_map_path.exists():
        cfg = yaml.safe_load(point_map_path.read_text(encoding="utf-8")) or {}
        for item in cfg.get("mappings", []):
            canonical = item.get("canonical_point_id", "")
            if canonical and canonical != "UNMAPPED_VERIFY_BEFORE_INGEST":
                entry = {
                    "canonical_point_id": canonical,
                    "conversion": str(item.get("conversion", "identity")),
                }
                ent = str(item.get("entity_id", "")).strip()
                sf = str(item["source_field"])
                if ent:
                    mapping_by_entity_field[(ent, sf)] = entry
                else:
                    mapping_by_field[sf] = entry

    limited = rows[:dry_run_rows] if dry_run_rows > 0 else rows
    shifted = shift_replay_timestamps(limited, speed=speed)

    mqtt_client: aiomqtt.Client | None = None
    if sink in {"mqtt", "both"}:
        mqtt_client = aiomqtt.Client(hostname=mqtt_host, port=mqtt_port)

    async def _stream(client: aiomqtt.Client | None) -> int:
        sent = 0
        start_wall = time.monotonic()
        first_ts = shifted[0][0]
        db_rows: list[tuple[datetime, str, float, str]] = []

        for target_ts, row in shifted:
            if realtime_sleep and sent > 0:
                offset_s = (target_ts - first_ts).total_seconds()
                sleep_for = max(0.0, offset_s - (time.monotonic() - start_wall))
                if sleep_for > 0:
                    await asyncio.sleep(min(sleep_for, 5.0))

            metrics: dict[str, float] = {}
            entity_id = row.tags.get("componentId") or row.tags.get("deviceId") or ""
            for src_field, raw_val in row.fields.items():
                rule = mapping_by_entity_field.get((entity_id, src_field)) or mapping_by_field.get(src_field)
                if rule is not None:
                    pid = rule["canonical_point_id"]
                    conv = rule["conversion"]
                    metrics[pid] = normalize_to_canonical(raw_val, conv)
                else:
                    tag_prefix = f"{entity_id}." if entity_id else f"{row.measurement}."
                    metrics[f"{tag_prefix}{src_field}"] = raw_val

            if inject_fault == "low-delta-t":
                metrics = apply_low_delta_t_fault(metrics)

            if client is not None:
                payload = json.dumps({"timestamp": target_ts.isoformat(), "metrics": metrics})
                await client.publish(f"bms/v1/telemetry/{site_id}", payload, qos=0)

            if sink in {"timescaledb", "both"}:
                for pid, val in metrics.items():
                    db_rows.append((target_ts, pid, val, "ok"))

            sent += 1

        if sink in {"timescaledb", "both"} and database_url and db_rows:
            pg_dsn = database_url.replace("postgresql+asyncpg://", "postgresql://")
            with psycopg.connect(pg_dsn) as conn:
                with conn.cursor() as cur:
                    with cur.copy("COPY telemetry (time, point_id, value, quality) FROM STDIN") as copy:
                        for item in db_rows:
                            copy.write_row(item)
                conn.commit()
        return sent

    if mqtt_client is not None:
        async with mqtt_client as client:
            return await _stream(client)
    return await _stream(None)


def main() -> None:
    parser = argparse.ArgumentParser(description="AetherBMS Schema-Agnostic InfluxDB Discovery & Replay Adapter")
    parser.add_argument("--raw-dir", type=Path, default=Path("data/influx_raw"))
    parser.add_argument("--discover", action="store_true", help="Inspect data/influx_raw/ and emit discovery report + draft map")
    parser.add_argument("--mode", choices=["influx-replay"], default="influx-replay")
    parser.add_argument("--map", type=Path, default=Path("sim-adapter/influx_point_map.yaml"))
    parser.add_argument("--report-out", type=Path, default=Path("sim-adapter/discovery_report.json"))
    parser.add_argument("--max-rows-per-file", type=int, default=0)
    parser.add_argument("--speed", type=int, choices=[1, 10, 60], default=10)
    parser.add_argument("--inject-fault", choices=["none", "low-delta-t"], default="none")
    parser.add_argument("--sink", choices=["mqtt", "timescaledb", "both"], default="mqtt")
    parser.add_argument("--mqtt-host", default=os.getenv("MQTT_HOST", "localhost"))
    parser.add_argument("--mqtt-port", type=int, default=int(os.getenv("MQTT_PORT", "1883")))
    parser.add_argument("--database-url", default=os.getenv("DATABASE_URL"))
    parser.add_argument("--dry-run-rows", type=int, default=0)
    args = parser.parse_args()

    if args.discover:
        summaries = discover_directory_summaries(args.raw_dir, max_rows_per_file=args.max_rows_per_file)
        report = build_discovery_report(summaries)
        args.report_out.parent.mkdir(parents=True, exist_ok=True)
        args.report_out.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(json.dumps(report, indent=2))
        if summaries:
            generate_draft_point_map(summaries, args.map)
            print(f"Discovery report written to {args.report_out}")
            print(f"Draft point mapping written to {args.map}")
        else:
            print(f"No CSV/LP files found in {args.raw_dir}. Add raw exports before generating a mapping.")
        return

    _, rows = discover_directory(args.raw_dir, max_rows_per_file=args.max_rows_per_file or args.dry_run_rows)
    if not rows:
        print(f"No replayable rows found in {args.raw_dir}. Run --discover after adding raw InfluxDB files.")
        return

    loop_factory = asyncio.SelectorEventLoop if sys.platform == "win32" else None
    count = asyncio.run(
        replay_rows(
            rows,
            point_map_path=args.map,
            speed=args.speed,
            inject_fault=args.inject_fault,
            sink=args.sink,
            mqtt_host=args.mqtt_host,
            mqtt_port=args.mqtt_port,
            database_url=args.database_url,
            dry_run_rows=args.dry_run_rows,
        ),
        loop_factory=loop_factory,
    )
    print(f"Replayed {count} row(s) at {args.speed}x speed.")


if __name__ == "__main__":
    main()
