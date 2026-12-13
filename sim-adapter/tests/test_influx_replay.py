"""Tests for schema-agnostic InfluxDB discovery, draft mapping, playback speeds, and fault injection."""

from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path

import pytest

from influx_replay import (
    build_discovery_report,
    discover_directory,
    generate_draft_point_map,
    replay_rows,
    shift_replay_timestamps,
)


def test_discovery_annotated_csv_plain_csv_and_line_protocol(tmp_path: Path) -> None:
    raw_dir = tmp_path / "influx_raw"
    raw_dir.mkdir()

    annotated_csv = raw_dir / "chiller_export.csv"
    annotated_csv.write_text(
        "#group,false,false,true,true,false,false,true,true\n"
        "#datatype,string,long,dateTime:RFC3339,dateTime:RFC3339,dateTime:RFC3339,double,string,string\n"
        "#default,_result,,,,,,,\n"
        ",result,table,_start,_stop,_time,_value,_field,_measurement,equip\n"
        ",,0,2026-07-12T00:00:00Z,2026-07-14T00:00:00Z,2026-07-12T01:00:00Z,6.9,chws_temp_C,bms_plant,CH-01\n"
        ",,0,2026-07-12T00:00:00Z,2026-07-14T00:00:00Z,2026-07-12T01:05:00Z,12.2,chwr_temp_C,bms_plant,CH-01\n",
        encoding="utf-8",
    )

    plain_csv = raw_dir / "ahu_plain.csv"
    plain_csv.write_text(
        "timestamp,zone_name,SA_TEMP,FLOW_LPS\n"
        "2026-07-12T01:00:00Z,OT_1,14.1,18.2\n"
        "2026-07-12T01:05:00Z,OT_1,14.3,18.5\n",
        encoding="utf-8",
    )

    lp_file = raw_dir / "pump_dump.lp"
    lp_file.write_text(
        "pump_loop,equip=CHWP-01 power_kw=14.6,dp_kpa=145.0 1783818000000000000\n"
        "pump_loop,equip=CHWP-01 power_kw=14.9,dp_kpa=146.2 1783818300000000000\n",
        encoding="utf-8",
    )

    pivoted_flux_csv = raw_dir / "components_multitable.csv"
    pivoted_flux_csv.write_text(
        ",result,table,_time,_measurement,componentId,siteId,actuator,kw,ra\n"
        ",_result,0,2026-07-11T18:30:00Z,components,kmssh-nas_1,kmssh-nas,0,0.8,24\n"
        "\n"
        ",result,table,_time,_measurement,componentId,siteId,actuator,ahum,atemp,kw,ra\n"
        ",_result,1,2026-07-11T18:30:00Z,components,kmssh-nas_10,kmssh-nas,94,66,26.1,0.49,22.5\n",
        encoding="utf-8",
    )

    summaries, all_rows = discover_directory(raw_dir)
    assert len(summaries) == 4
    assert len(all_rows) == 8

    report = build_discovery_report(summaries)
    formats = {item["format"] for item in report["files"]}
    assert formats == {"influx_annotated_csv", "influx_pivoted_csv", "plain_csv", "line_protocol"}

    pivoted_report = next(item for item in report["files"] if item["format"] == "influx_pivoted_csv")
    assert {"actuator", "ahum", "atemp", "kw", "ra"}.issubset(set(pivoted_report["fields"].keys()))
    assert "kmssh-nas_10" in pivoted_report["tags"]["componentId"]

    plain_report = next(item for item in report["files"] if item["format"] == "plain_csv")
    assert "SA_TEMP" in plain_report["fields"]
    assert plain_report["detected_units"]["SA_TEMP"] == "unknown (verify before ingestion)"
    assert "zone_name" in plain_report["tags"]

    draft_map_path = tmp_path / "influx_point_map.yaml"
    draft = generate_draft_point_map(summaries, draft_map_path)
    assert draft["schema_verified"] is False
    assert all(m["canonical_point_id"] == "UNMAPPED_VERIFY_BEFORE_INGEST" for m in draft["mappings"])


def test_playback_speed_timestamp_scaling(tmp_path: Path) -> None:
    raw_dir = tmp_path / "raw"
    raw_dir.mkdir()
    plain_csv = raw_dir / "sample.csv"
    plain_csv.write_text(
        "timestamp,val\n"
        "2026-07-12T00:00:00Z,10.0\n"
        "2026-07-12T00:01:00Z,11.0\n",
        encoding="utf-8",
    )
    _, rows = discover_directory(raw_dir)
    anchor = datetime(2026, 12, 10, 0, 0, 0, tzinfo=timezone.utc)

    s1 = shift_replay_timestamps(rows, anchor_now=anchor, speed=1)
    s10 = shift_replay_timestamps(rows, anchor_now=anchor, speed=10)
    s60 = shift_replay_timestamps(rows, anchor_now=anchor, speed=60)

    assert (s1[1][0] - s1[0][0]).total_seconds() == pytest.approx(60.0)
    assert (s10[1][0] - s10[0][0]).total_seconds() == pytest.approx(6.0)
    assert (s60[1][0] - s60[0][0]).total_seconds() == pytest.approx(1.0)


@pytest.mark.asyncio
async def test_replay_with_fault_injection_does_not_modify_raw_files(tmp_path: Path) -> None:
    raw_dir = tmp_path / "raw"
    raw_dir.mkdir()
    original_content = (
        "timestamp,chws_temp_c,chwr_temp_c\n"
        "2026-07-12T00:00:00Z,6.8,12.1\n"
        "2026-07-12T00:05:00Z,6.9,12.2\n"
    )
    csv_path = raw_dir / "site.csv"
    csv_path.write_text(original_content, encoding="utf-8")

    _, rows = discover_directory(raw_dir)
    count = await replay_rows(
        rows,
        point_map_path=None,
        speed=60,
        inject_fault="low-delta-t",
        sink="none",
        realtime_sleep=False,
    )
    assert count == 2
    assert csv_path.read_text(encoding="utf-8") == original_content
