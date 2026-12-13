"""AetherBMS IBPSA BOPTEST & Mock-Physics Co-Simulation Bridge."""

from __future__ import annotations

import argparse
import asyncio
import json
import logging
import math
import os
import signal
import sys
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import aiomqtt
import httpx
import yaml

from hospital_catalog import synthesize_multifloor_metrics
from influx_replay import apply_low_delta_t_fault
from mock_physics import MockPhysicsModel
from units import denormalize_to_si, normalize_to_canonical

logger = logging.getLogger(__name__)


@dataclass
class PointMappingConfig:
    testcase: str
    time_period: str
    electricity_price: str
    step_seconds: int
    telemetry: list[dict[str, str]]
    controls_by_point_id: dict[str, dict[str, str]]
    controls_by_source_tag: dict[str, dict[str, str]]

    @classmethod
    def from_yaml(cls, path: Path) -> PointMappingConfig:
        raw = yaml.safe_load(path.read_text(encoding="utf-8")) or {}
        scenario = raw.get("scenario", {})
        controls = raw.get("controls", [])
        by_id: dict[str, dict[str, str]] = {}
        by_tag: dict[str, dict[str, str]] = {}
        for item in controls:
            if "canonical_point_id" in item:
                by_id[str(item["canonical_point_id"])] = item
            if "source_tag" in item:
                by_tag[str(item["source_tag"])] = item
        return cls(
            testcase=str(raw.get("testcase", "multizone_office_simple_air")),
            time_period=str(scenario.get("time_period", "peak_cool_day")),
            electricity_price=str(scenario.get("electricity_price", "dynamic")),
            step_seconds=int(raw.get("step_seconds", 300)),
            telemetry=list(raw.get("telemetry", [])),
            controls_by_point_id=by_id,
            controls_by_source_tag=by_tag,
        )


def unwrap_boptest_payload(body: dict[str, Any]) -> Any:
    """Handle both BOPTEST v0.9 payload envelopes and flat JSON responses."""
    if isinstance(body, dict) and "payload" in body:
        return body["payload"]
    return body


@dataclass
class BoptestSimulationBridge:
    """Bridges IBPSA BOPTEST (or MockPhysicsModel) with Mosquitto MQTT Sparkplug B."""

    mapping: PointMappingConfig
    mode: str = "boptest"  # boptest | mock-physics
    boptest_url: str = "http://localhost:8001"
    mqtt_host: str = "localhost"
    mqtt_port: int = 1883
    site_id: str = "hospital01"
    inject_fault: str = "none"
    http_client: httpx.AsyncClient | None = None
    active_commands: dict[str, dict[str, Any]] = field(default_factory=dict)
    floor_overrides: dict[str, float] = field(default_factory=dict)
    step_counter: int = 0
    pending_acks: list[dict[str, Any]] = field(default_factory=list)
    testid: str | None = None
    mock_model: MockPhysicsModel = field(default_factory=MockPhysicsModel)

    def __post_init__(self) -> None:
        self.mock_model.inject_fault = self.inject_fault

    def handle_command_message(self, command: dict[str, Any]) -> bool:
        """Consume a Priority 8 command from FastAPI/MQTT and stage BOPTEST / multi-floor overwrite."""
        point_id = str(command.get("point_id", ""))
        source_tag = str(command.get("source_tag", ""))
        activate = int(command.get("activate", 1))
        value = float(command.get("value", 0.0))

        # Track multi-floor override locally and couple master floor commands into BOPTEST if direct mapping absent
        if activate == 1 and point_id:
            self.floor_overrides[point_id] = value
        elif activate == 0 and point_id:
            self.floor_overrides.pop(point_id, None)

        ctrl = self.mapping.controls_by_point_id.get(point_id) or self.mapping.controls_by_source_tag.get(source_tag)
        if ctrl is None:
            # Map upper-floor master AHU SAT overrides to BOPTEST AHU01_SAT_SP if no dedicated FMU input exists
            if point_id.startswith("AHU_") and point_id.endswith("_SAT_SP"):
                ctrl = self.mapping.controls_by_point_id.get("AHU01_SAT_SP")
            elif point_id.startswith("CH0") and point_id.endswith("_CHWS_SP"):
                ctrl = self.mapping.controls_by_point_id.get("CH01_CHWS_SP")

        if ctrl is None:
            if point_id:
                self.pending_acks.append(
                    {
                        "point_id": point_id,
                        "asset_id": command.get("asset_id", ""),
                        "priority_level": int(command.get("priority_level", 8)),
                        "activate": activate,
                        "canonical_value": value,
                        "boptest_u": "synthesized_multifloor",
                        "status": "staged",
                    }
                )
                return True
            logger.debug("Ignoring unmapped control command for point_id=%s source_tag=%s", point_id, source_tag)
            return False

        self.active_commands[ctrl["canonical_point_id"]] = {
            "control": ctrl,
            "activate": activate,
            "value": value,
            "priority_level": int(command.get("priority_level", 8)),
        }
        self.pending_acks.append(
            {
                "point_id": point_id or ctrl["canonical_point_id"],
                "asset_id": command.get("asset_id", ""),
                "priority_level": int(command.get("priority_level", 8)),
                "activate": activate,
                "canonical_value": value,
                "boptest_u": ctrl["boptest_u"],
                "status": "staged",
            }
        )
        return True

    def build_boptest_advance_payload(self) -> dict[str, float | int]:
        """Convert staged canonical Priority 8 commands into BOPTEST SI _u + _activate payload."""
        payload: dict[str, float | int] = {}
        to_remove: list[str] = []
        for canonical_id, cmd in self.active_commands.items():
            ctrl = cmd["control"]
            activate = int(cmd["activate"])
            u_key = ctrl["boptest_u"]
            act_key = ctrl["boptest_activate"]
            if activate == 1:
                si_value = denormalize_to_si(float(cmd["value"]), ctrl["conversion"])
                payload[u_key] = si_value
                payload[act_key] = 1
            else:
                payload[act_key] = 0
                to_remove.append(canonical_id)
        for key in to_remove:
            self.active_commands.pop(key, None)
        return payload

    def normalize_measurements(self, raw_y: dict[str, Any]) -> dict[str, float]:
        """Convert BOPTEST SI measurements (_y) into canonical AetherBMS engineering units."""
        metrics: dict[str, float] = {}
        for item in self.mapping.telemetry:
            bop_key = item["boptest_point"]
            if bop_key in raw_y and isinstance(raw_y[bop_key], (int, float)):
                metrics[item["canonical_point_id"]] = normalize_to_canonical(
                    float(raw_y[bop_key]), item["conversion"]
                )

        # Derive zone RH% from coil dewpoint/supply air temp if BOPTEST omits direct RHZon_y
        coil_dp_c = min(metrics.get("ahu01.sup_air_temp", 12.5), 14.0)
        for zone_id in ("CORE_OT", "NORTH_ICU", "SOUTH_NICU", "EAST_BMT", "WEST_OPD"):
            rh_key = f"{zone_id}.rh"
            t_key = f"{zone_id}.temp"
            if rh_key not in metrics and t_key in metrics:
                t_c = metrics[t_key]
                es = math.exp((17.625 * t_c) / (243.04 + t_c))
                ea = math.exp((17.625 * coil_dp_c) / (243.04 + coil_dp_c))
                metrics[rh_key] = round(max(20.0, min(95.0, 100.0 * (ea / es))), 1)

        if self.inject_fault == "low-delta-t":
            metrics = apply_low_delta_t_fault(metrics)
        elif self.inject_fault == "nicu-rh":
            metrics["SOUTH_NICU.rh"] = 64.0
        self.step_counter += 1
        return synthesize_multifloor_metrics(metrics, self.floor_overrides, tick=self.step_counter)

    async def start_boptest_session(self, client: httpx.AsyncClient) -> str:
        """Select multizone_office_simple_air, set scenario, and configure 300s step."""
        base = self.boptest_url.rstrip("/")
        select_resp = await client.post(f"{base}/testcases/{self.mapping.testcase}/select")
        select_resp.raise_for_status()
        select_body = select_resp.json()
        testid = str(
            select_body.get("testid")
            or unwrap_boptest_payload(select_body).get("testid")
        )
        self.testid = testid

        scen_resp = await client.put(
            f"{base}/scenario/{testid}",
            json={
                "time_period": self.mapping.time_period,
                "electricity_price": self.mapping.electricity_price,
            },
        )
        scen_resp.raise_for_status()

        step_resp = await client.put(
            f"{base}/step/{testid}",
            json={"step": self.mapping.step_seconds},
        )
        step_resp.raise_for_status()
        return testid

    async def stop_boptest_session(self, client: httpx.AsyncClient) -> None:
        """Always stop the BOPTEST testid on shutdown to free worker slots."""
        if not self.testid:
            return
        base = self.boptest_url.rstrip("/")
        try:
            await client.put(f"{base}/stop/{self.testid}")
        except Exception as exc:  # noqa: BLE001
            logger.warning("Failed to stop BOPTEST testid %s: %s", self.testid, exc)
        finally:
            self.testid = None

    async def step_once(
        self,
        client: httpx.AsyncClient | None = None,
        *,
        tick: int = 1,
    ) -> tuple[dict[str, float], dict[str, Any] | None, list[dict[str, Any]]]:
        """Advance simulation by one 300s step and return normalized metrics, optional KPIs, and ACKs."""
        advance_payload = self.build_boptest_advance_payload()
        kpis: dict[str, Any] | None = None

        if self.mode == "boptest":
            if client is None or not self.testid:
                raise RuntimeError("BOPTEST HTTP client and testid must be initialized in boptest mode")
            base = self.boptest_url.rstrip("/")
            adv_resp = await client.post(f"{base}/advance/{self.testid}", json=advance_payload)
            adv_resp.raise_for_status()
            raw_y = unwrap_boptest_payload(adv_resp.json()) or {}
            if tick % 12 == 0:
                kpi_resp = await client.get(f"{base}/kpi/{self.testid}")
                kpi_resp.raise_for_status()
                kpis = unwrap_boptest_payload(kpi_resp.json())
        else:
            self.mock_model.apply_overwrites(advance_payload)
            raw_y = self.mock_model.advance()
            if tick % 12 == 0:
                kpis = self.mock_model.get_kpis()

        metrics = self.normalize_measurements(raw_y)
        acks = []
        for ack in self.pending_acks:
            acks.append(
                {
                    **ack,
                    "status": "confirmed",
                    "confirmed_at": datetime.now(timezone.utc).isoformat(),
                    "si_payload_sent": advance_payload.get(ack["boptest_u"]),
                }
            )
        self.pending_acks.clear()
        return metrics, kpis, acks

    async def run(
        self,
        *,
        dry_run_steps: int = 0,
        tick_interval: float = 2.5,
        publish_mqtt: bool = True,
        stop_event: asyncio.Event | None = None,
    ) -> list[dict[str, float]]:
        """Run co-simulation loop with MQTT NBIRTH/NDEATH lifecycle and guaranteed BOPTEST cleanup."""
        stop_ev = stop_event or asyncio.Event()
        collected: list[dict[str, float]] = []

        async def _execute_loop(http_client: httpx.AsyncClient | None, mqtt_client: aiomqtt.Client | None) -> None:
            if self.mode == "boptest":
                assert http_client is not None
                await self.start_boptest_session(http_client)

            if mqtt_client is not None:
                birth_payload = json.dumps(
                    {
                        "node_id": "sim-adapter",
                        "mode": self.mode,
                        "testcase": self.mapping.testcase,
                        "timestamp": datetime.now(timezone.utc).isoformat(),
                    }
                )
                await mqtt_client.publish(f"spBv1.0/{self.site_id}/NBIRTH/sim-adapter", birth_payload, qos=1)
                await mqtt_client.publish(f"spBv1.0/{self.site_id}/DBIRTH/sim-adapter", birth_payload, qos=1)
                await mqtt_client.subscribe(f"bms/v1/commands/{self.site_id}")

            async def _listen_commands() -> None:
                if mqtt_client is None:
                    return
                async for msg in mqtt_client.messages:
                    try:
                        cmd = json.loads(msg.payload.decode("utf-8"))
                        if isinstance(cmd, dict):
                            self.handle_command_message(cmd)
                    except Exception:  # noqa: BLE001
                        continue

            cmd_task: asyncio.Task[None] | None = None
            if mqtt_client is not None:
                cmd_task = asyncio.create_task(_listen_commands())

            try:
                tick = 0
                while not stop_ev.is_set():
                    tick += 1
                    metrics, kpis, acks = await self.step_once(http_client, tick=tick)
                    collected.append(metrics)

                    if mqtt_client is not None:
                        now_iso = datetime.now(timezone.utc).isoformat()
                        tel_body: dict[str, Any] = {"timestamp": now_iso, "metrics": metrics}
                        if kpis is not None:
                            tel_body["kpis"] = kpis
                        payload_json = json.dumps(tel_body)
                        await mqtt_client.publish(f"bms/v1/telemetry/{self.site_id}", payload_json, qos=0)
                        await mqtt_client.publish(f"spBv1.0/{self.site_id}/DDATA/sim-adapter", payload_json, qos=0)
                        for ack in acks:
                            await mqtt_client.publish(f"bms/v1/acks/{self.site_id}", json.dumps(ack), qos=1)

                    if dry_run_steps > 0 and tick >= dry_run_steps:
                        break
                    await asyncio.sleep(tick_interval)
            finally:
                if cmd_task is not None:
                    cmd_task.cancel()
                    await asyncio.gather(cmd_task, return_exceptions=True)
                if self.mode == "boptest" and http_client is not None:
                    await self.stop_boptest_session(http_client)

        http_ctx = self.http_client or httpx.AsyncClient(timeout=httpx.Timeout(300.0, connect=15.0))
        owns_http = self.http_client is None

        try:
            if publish_mqtt:
                will = aiomqtt.Will(
                    topic=f"spBv1.0/{self.site_id}/NDEATH/sim-adapter",
                    payload=json.dumps({"node_id": "sim-adapter", "status": "NDEATH"}),
                    qos=1,
                )
                async with aiomqtt.Client(
                    hostname=self.mqtt_host,
                    port=self.mqtt_port,
                    will=will,
                ) as mqtt_client:
                    await _execute_loop(http_ctx, mqtt_client)
            else:
                await _execute_loop(http_ctx, None)
        finally:
            if owns_http:
                await http_ctx.aclose()

        return collected


def main() -> None:
    parser = argparse.ArgumentParser(description="AetherBMS IBPSA BOPTEST & Mock-Physics Bridge")
    parser.add_argument("--mode", choices=["boptest", "mock-physics"], default="boptest")
    parser.add_argument("--mapping", type=Path, default=Path(__file__).with_name("point_mapping.yaml"))
    parser.add_argument("--boptest-url", default=os.getenv("BOPTEST_URL", "http://localhost:8001"))
    parser.add_argument("--mqtt-host", default=os.getenv("MQTT_HOST", "localhost"))
    parser.add_argument("--mqtt-port", type=int, default=int(os.getenv("MQTT_PORT", "1883")))
    parser.add_argument("--site-id", default=os.getenv("SITE_ID", "hospital01"))
    parser.add_argument("--tick-interval", type=float, default=2.5)
    parser.add_argument("--dry-run-steps", type=int, default=0)
    parser.add_argument("--no-mqtt", action="store_true")
    parser.add_argument("--inject-fault", choices=["none", "low-delta-t", "nicu-rh"], default="none")
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    mapping = PointMappingConfig.from_yaml(args.mapping)
    bridge = BoptestSimulationBridge(
        mapping=mapping,
        mode=args.mode,
        boptest_url=args.boptest_url,
        mqtt_host=args.mqtt_host,
        mqtt_port=args.mqtt_port,
        site_id=args.site_id,
        inject_fault=args.inject_fault,
    )

    stop_event = asyncio.Event()

    def _handle_sig(_sig: int, _frame: Any) -> None:
        stop_event.set()

    for sig in (signal.SIGINT, signal.SIGTERM):
        try:
            signal.signal(sig, _handle_sig)
        except ValueError:
            pass

    loop_factory = asyncio.SelectorEventLoop if sys.platform == "win32" else None
    results = asyncio.run(
        bridge.run(
            dry_run_steps=args.dry_run_steps,
            tick_interval=args.tick_interval,
            publish_mqtt=not args.no_mqtt,
            stop_event=stop_event,
        ),
        loop_factory=loop_factory,
    )
    print(f"Completed {len(results)} step(s) in mode={args.mode}.")
    if results:
        print(json.dumps(results[-1], indent=2))


if __name__ == "__main__":
    main()
