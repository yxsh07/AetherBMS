"""Tests for BOPTEST REST lifecycle, Priority 8 command conversion, mock-physics, and fault injection."""

from __future__ import annotations

import json
from pathlib import Path

import httpx
import pytest

from boptest_bridge import BoptestSimulationBridge, PointMappingConfig


def _load_cfg() -> PointMappingConfig:
    return PointMappingConfig.from_yaml(Path(__file__).resolve().parents[1] / "point_mapping.yaml")


@pytest.mark.asyncio
async def test_boptest_lifecycle_overwrites_relinquish_and_stop() -> None:
    calls: list[tuple[str, str, dict | None]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        body = json.loads(request.content.decode("utf-8")) if request.content else None
        calls.append((request.method, request.url.path, body))

        if request.url.path == "/testcases/multizone_office_simple_air/select":
            return httpx.Response(200, json={"testid": "tid-123"})
        if request.url.path == "/scenario/tid-123":
            return httpx.Response(200, json={"status": 200, "payload": {"time_period": "peak_cool_day"}})
        if request.url.path == "/step/tid-123":
            return httpx.Response(200, json={"status": 200, "payload": 300})
        if request.url.path == "/advance/tid-123":
            return httpx.Response(
                200,
                json={
                    "status": 200,
                    "payload": {
                        "chi_reaTSup_y": 279.95,
                        "chi_reaTRet_y": 285.25,
                        "chi_reaFloSup_y": 0.0184,
                        "chi_reaPChi_y": 112000.0,
                        "chi_reaPPumDis_y": 14600.0,
                        "hvac_reaAhu_TSup_y": 289.65,
                        "hvac_reaAhu_TRet_y": 296.55,
                        "hvac_reaAhu_dp_sup_y": 245.0,
                        "hvac_reaAhu_PFanSup_y": 18200.0,
                        "hvac_reaZonCor_TZon_y": 293.95,
                        "hvac_reaZonCor_RHZon_y": 0.48,
                    },
                },
            )
        if request.url.path == "/kpi/tid-123":
            return httpx.Response(200, json={"status": 200, "payload": {"ener_tot": 1.25}})
        if request.url.path == "/stop/tid-123":
            return httpx.Response(200, json={"status": 200})
        return httpx.Response(404)

    transport = httpx.MockTransport(handler)
    async with httpx.AsyncClient(transport=transport) as client:
        bridge = BoptestSimulationBridge(
            mapping=_load_cfg(),
            mode="boptest",
            boptest_url="http://boptest.local",
            http_client=client,
        )
        await bridge.start_boptest_session(client)

        # Stage Priority 8 override: AHU01_SAT_SP -> 16.5°C
        assert bridge.handle_command_message(
            {
                "point_id": "AHU01_SAT_SP",
                "asset_id": "AHU-01",
                "priority_level": 8,
                "activate": 1,
                "value": 16.5,
            }
        )
        metrics, kpis, acks = await bridge.step_once(client, tick=1)
        assert metrics["ch01.chws_temp"] == pytest.approx(6.8, abs=0.01)
        assert metrics["ch01.chwr_temp"] == pytest.approx(12.1, abs=0.01)
        assert metrics["ch01.chw_flow"] == pytest.approx(18.4, abs=0.01)
        assert metrics["ch01.power_kw"] == pytest.approx(112.0, abs=0.01)
        assert metrics["ahu01.sup_air_temp"] == pytest.approx(16.5, abs=0.01)
        assert metrics["CORE_OT.rh"] == pytest.approx(48.0, abs=0.1)
        assert kpis is None
        assert len(acks) == 1
        assert acks[0]["status"] == "confirmed"
        assert acks[0]["si_payload_sent"] == pytest.approx(289.65, abs=0.01)

        adv_call = next(c for c in calls if c[1] == "/advance/tid-123")
        assert adv_call[2] == {
            "hvac_oveAhu_TSupSet_u": 289.65,
            "hvac_oveAhu_TSupSet_activate": 1,
        }

        # Relinquish command -> activate=0
        bridge.handle_command_message(
            {
                "point_id": "AHU01_SAT_SP",
                "asset_id": "AHU-01",
                "priority_level": 8,
                "activate": 0,
                "value": 14.2,
            }
        )
        _, kpis_12, _ = await bridge.step_once(client, tick=12)
        assert kpis_12 == {"ener_tot": 1.25}
        last_adv = [c for c in calls if c[1] == "/advance/tid-123"][-1]
        assert last_adv[2] == {"hvac_oveAhu_TSupSet_activate": 0}

        await bridge.stop_boptest_session(client)
        assert any(c[0] == "PUT" and c[1] == "/stop/tid-123" for c in calls)


@pytest.mark.asyncio
async def test_mock_physics_dry_run_and_fault_injection() -> None:
    bridge = BoptestSimulationBridge(
        mapping=_load_cfg(),
        mode="mock-physics",
        inject_fault="low-delta-t",
    )
    results = await bridge.run(dry_run_steps=5, tick_interval=0.0, publish_mqtt=False)
    assert len(results) == 5
    last = results[-1]
    assert (last["ch01.chwr_temp"] - last["ch01.chws_temp"]) < 3.5

    nicu_bridge = BoptestSimulationBridge(
        mapping=_load_cfg(),
        mode="mock-physics",
        inject_fault="nicu-rh",
    )
    nicu_results = await nicu_bridge.run(dry_run_steps=2, tick_interval=0.0, publish_mqtt=False)
    assert nicu_results[-1]["SOUTH_NICU.rh"] == 64.0
