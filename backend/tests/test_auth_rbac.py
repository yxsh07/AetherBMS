"""Tests for JWT authentication and 4-role RBAC enforcement."""

from __future__ import annotations

import pytest
from httpx import AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.db.models import Alarm, utcnow
from tests.conftest import auth_headers


@pytest.mark.asyncio
async def test_login_all_four_roles(client: AsyncClient) -> None:
    expected = {
        "mechanic@hospital.demo": "mechanic",
        "engineer@hospital.demo": "engineer",
        "admin@hospital.demo": "admin",
        "superadmin@hospital.demo": "super_admin",
    }
    for email, expected_role in expected.items():
        resp = await client.post("/api/v1/auth/login", json={"email": email, "password": "demo-pass"})
        assert resp.status_code == 200
        body = resp.json()
        assert body["role"] == expected_role
        assert body["token_type"] == "bearer"

        me = await client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {body['access_token']}"})
        assert me.status_code == 200
        assert me.json()["role"] == expected_role


@pytest.mark.asyncio
async def test_invalid_credentials_and_missing_jwt(client: AsyncClient) -> None:
    bad_login = await client.post(
        "/api/v1/auth/login",
        json={"email": "engineer@hospital.demo", "password": "wrong-password"},
    )
    assert bad_login.status_code == 401

    unauth_snapshot = await client.get("/api/v1/building/snapshot")
    assert unauth_snapshot.status_code == 401


@pytest.mark.asyncio
async def test_mechanic_is_blocked_from_p8_and_p1_alarm_ack(
    client: AsyncClient,
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    mech_headers = await auth_headers(client, "mechanic@hospital.demo")

    override_resp = await client.post(
        "/api/v1/points/AHU01_SAT_SP/override",
        headers=mech_headers,
        json={
            "asset_id": "AHU-01",
            "priority_level": 8,
            "target_value": 16.5,
            "auto_relinquish_minutes": 30,
            "pin_verified": True,
        },
    )
    assert override_resp.status_code == 403

    async with db_session_factory() as db:
        db.add(
            Alarm(
                id="ALM-TEST-P1",
                equip_id="SOUTH_NICU",
                point_id="SOUTH_NICU.rh",
                priority="P1",
                title="NICU High Humidity",
                subsystem="Clinical",
                measured_value="64% RH",
                limit_value="60% RH",
                suppressed=False,
                is_acknowledged=False,
                is_active=True,
                created_at=utcnow(),
            )
        )
        db.add(
            Alarm(
                id="ALM-TEST-P3",
                equip_id="AHU-01",
                point_id="ahu01.filter_dp_pa",
                priority="P3",
                title="Filter Warning",
                subsystem="Air Handling",
                measured_value="260 Pa",
                limit_value="250 Pa",
                suppressed=False,
                is_acknowledged=False,
                is_active=True,
                created_at=utcnow(),
            )
        )
        await db.commit()

    p1_ack = await client.post(
        "/api/v1/alarms/ALM-TEST-P1/ack",
        headers=mech_headers,
        json={"acknowledged_at_iso": utcnow().isoformat()},
    )
    assert p1_ack.status_code == 403

    p3_ack = await client.post(
        "/api/v1/alarms/ALM-TEST-P3/ack",
        headers=mech_headers,
        json={"acknowledged_at_iso": utcnow().isoformat()},
    )
    assert p3_ack.status_code == 200
