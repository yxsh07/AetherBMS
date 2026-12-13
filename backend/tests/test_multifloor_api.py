"""Tests for multi-floor hospital endpoints, Brick filtering, OT/Tank FDD, and floor P8 overrides."""

from __future__ import annotations

import pytest
from httpx import AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.services.mqtt_bridge import MqttSparkplugBridge
from tests.conftest import auth_headers


@pytest.mark.asyncio
async def test_floors_and_floor_snapshots_across_15_levels(client: AsyncClient) -> None:
    headers = await auth_headers(client, "engineer@hospital.demo")

    floors_resp = await client.get("/api/v1/floors", headers=headers)
    assert floors_resp.status_code == 200
    floors = floors_resp.json()
    codes = [f["code"] for f in floors]
    assert codes[:5] == ["PLANT", "B2", "B1", "GF", "1F"]
    assert "11F" in codes
    assert len(codes) == 15

    # Central plant has 4 chillers, 5 primary pumps, 4 condenser pumps, 4 cooling towers
    plant_resp = await client.get("/api/v1/floors/PLANT/snapshot", headers=headers)
    assert plant_resp.status_code == 200
    plant_snap = plant_resp.json()
    equip_ids = {e["id"] for e in plant_snap["equipment"]}
    assert {"CH-01", "CH-04", "CHWP-05", "CDP-04", "CT-04"}.issubset(equip_ids)

    # Filter equipment by floor and brick class
    b2_tanks = await client.get(
        "/api/v1/equipment?floor_code=B2&brick_class=brick:Water_Tank", headers=headers
    )
    assert b2_tanks.status_code == 200
    assert len(b2_tanks.json()) == 5

    # Floor 2F includes OT Cleanrooms and Floor 2F zones
    f2_resp = await client.get("/api/v1/floors/2F/snapshot", headers=headers)
    assert f2_resp.status_code == 200
    f2 = f2_resp.json()
    assert f2["floor"]["code"] == "2F"
    assert len(f2["zones"]) >= 3
    assert any(e["brick_class"] == "brick:Operating_Room_AHU" for e in f2["equipment"])


@pytest.mark.asyncio
async def test_floor_ahu_priority_8_override_and_fdd_tank_ot_alarms(
    client: AsyncClient,
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    eng_headers = await auth_headers(client, "engineer@hospital.demo")
    mech_headers = await auth_headers(client, "mechanic@hospital.demo")

    # Mechanic blocked (403)
    mech_res = await client.post(
        "/api/v1/points/AHU_4F_SAT_SP/override",
        headers=mech_headers,
        json={"asset_id": "AHU-4F", "priority_level": 8, "target_value": 15.2, "auto_relinquish_minutes": 30},
    )
    assert mech_res.status_code == 403

    # Engineer applies bounded Priority 8 override on Floor 4F AHU
    ok_res = await client.post(
        "/api/v1/points/AHU_4F_SAT_SP/override",
        headers=eng_headers,
        json={"asset_id": "AHU-4F", "priority_level": 8, "target_value": 15.2, "auto_relinquish_minutes": 30},
    )
    assert ok_res.status_code == 200
    assert ok_res.json()["active_priority"] == 8

    # Tank low-level + OT DP breach trigger alarms cleanly via MQTT ingestion
    bridge = MqttSparkplugBridge()
    async with db_session_factory() as db:
        await bridge.ingest_telemetry_payload(
            db,
            {"metrics": {"tank01.level": 18.0, "OT-02.dp1": 2.4}},
        )

    f2_snap = (await client.get("/api/v1/floors/2F/snapshot", headers=eng_headers)).json()
    assert any(a["asset_id"] == "OT-02" and a["priority"] == "P1" for a in f2_snap["alarms"])
    b2_snap = (await client.get("/api/v1/floors/B2/snapshot", headers=eng_headers)).json()
    assert any(a["asset_id"] == "TANK-01" and a["priority"] == "P2" for a in b2_snap["alarms"])
