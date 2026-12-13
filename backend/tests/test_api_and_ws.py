"""Tests for REST API endpoints, MQTT Sparkplug ingestion, and /ws/telemetry."""

from __future__ import annotations

import json

import pytest
from fastapi.testclient import TestClient
from httpx import AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.db.models import Point, utcnow
from app.main import create_app
from app.services.mqtt_bridge import MqttSparkplugBridge
from tests.conftest import auth_headers


@pytest.mark.asyncio
async def test_snapshot_trends_tickets_pm_and_audit_endpoints(client: AsyncClient) -> None:
    headers = await auth_headers(client, "engineer@hospital.demo")

    snap_resp = await client.get("/api/v1/building/snapshot", headers=headers)
    assert snap_resp.status_code == 200
    snap = snap_resp.json()
    assert snap["chiller"]["id"] == "CH-01"
    assert len(snap["zones"]) == 5

    trends_resp = await client.get("/api/v1/points/ch01.chws_temp/trends?range=24h", headers=headers)
    assert trends_resp.status_code == 200
    assert len(trends_resp.json()["samples"]) >= 1

    ticket_resp = await client.post(
        "/api/v1/tickets",
        headers=headers,
        json={
            "asset_id": "CH-01",
            "title": "Inspect chilled water valve",
            "description": "Low delta-T field check",
            "severity": "P2",
        },
    )
    assert ticket_resp.status_code == 200
    assert ticket_resp.json()["asset_id"] == "CH-01"

    pm_resp = await client.post(
        "/api/v1/pm-logs",
        headers=headers,
        json={
            "checklist_id": "CH-01-DAILY",
            "asset_id": "CH-01",
            "chws_temp_c": 6.8,
            "chwr_temp_c": 12.1,
            "approach_temp_c": 1.6,
            "filter_delta_p_pa": 215,
            "checks": {"oil_level_ok": True, "condenser_clean": True},
            "signed_at_iso": utcnow().isoformat(),
        },
    )
    assert pm_resp.status_code == 200
    assert pm_resp.json()["status"] == "recorded"

    audits_resp = await client.get("/api/v1/audit-logs", headers=headers)
    assert audits_resp.status_code == 200
    actions = {row["action"] for row in audits_resp.json()}
    assert "CREATE_TICKET" in actions
    assert "SUBMIT_PM_LOG" in actions

    csv_resp = await client.get("/api/v1/audit-logs/export?format=csv", headers=headers)
    assert csv_resp.status_code == 200
    assert "text/csv" in csv_resp.headers["content-type"]
    csv_body = csv_resp.content.decode("utf-8-sig")
    assert "AetherBMS Facility Control & Compliance Audit Report" in csv_body
    assert "Executive Summary" in csv_body
    assert "CREATE_TICKET" in csv_body

    xlsx_resp = await client.get("/api/v1/audit-logs/export?format=xlsx", headers=headers)
    assert xlsx_resp.status_code == 200
    assert "spreadsheetml.sheet" in xlsx_resp.headers["content-type"]
    import io
    import zipfile

    with zipfile.ZipFile(io.BytesIO(xlsx_resp.content)) as zf:
        names = set(zf.namelist())
        assert "xl/workbook.xml" in names
        assert "xl/worksheets/sheet1.xml" in names
        assert "xl/worksheets/sheet2.xml" in names
        assert b"Audit Report" in zf.read("xl/workbook.xml")
        assert b"Audit Trail" in zf.read("xl/workbook.xml")
        assert b"CREATE_TICKET" in zf.read("xl/worksheets/sheet2.xml")


@pytest.mark.asyncio
async def test_mqtt_sparkplug_ndeath_marks_points_stale(
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    bridge = MqttSparkplugBridge()
    async with db_session_factory() as db:
        await bridge.handle_sparkplug_status(db, "NDEATH")
        pt = await db.get(Point, "ch01.chws_temp")
        assert pt is not None
        assert pt.cur_status == "STALE"

        await bridge.handle_sparkplug_status(db, "NBIRTH")
        await db.refresh(pt)
        assert pt.cur_status == "LIVE"


def test_websocket_requires_jwt_and_streams_initial_frame(
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    app = create_app()
    with TestClient(app) as sync_client:
        login_resp = sync_client.post(
            "/api/v1/auth/login",
            json={"email": "engineer@hospital.demo", "password": "demo-pass"},
        )
        assert login_resp.status_code == 200
        token = login_resp.json()["access_token"]

        with sync_client.websocket_connect(f"/ws/telemetry?token={token}") as ws:
            raw = ws.receive_text()
            frame = json.loads(raw)
            assert frame["event_type"] == "snapshot_init"
            assert frame["snapshot"]["chiller"]["id"] == "CH-01"
            assert len(frame["snapshot"]["zones"]) == 5

            ws.send_text("ping")
            assert ws.receive_text() == "pong"
