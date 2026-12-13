"""Tests for BACnet 16-level priority arbitration, P1-P6 rejection, expiry sweep, and audit logs."""

from __future__ import annotations

from datetime import timedelta

import pytest
from httpx import AsyncClient
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.db.models import AuditLog, Point, utcnow
from app.services.priority_array import resolve_priority_array, sweep_expired_overrides
from tests.conftest import auth_headers


def test_resolve_priority_array_lowest_slot_wins_and_fallback() -> None:
    arr = [None] * 16
    arr[15] = 21.0  # P16
    arr[11] = 19.5  # P12
    assert resolve_priority_array(arr, 22.0) == (12, 19.5)

    arr[7] = 16.5  # P8
    assert resolve_priority_array(arr, 22.0) == (8, 16.5)

    assert resolve_priority_array([None] * 16, 22.0) == (17, 22.0)


@pytest.mark.asyncio
async def test_priority_8_override_requires_expiry_and_audits(
    client: AsyncClient,
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    eng_headers = await auth_headers(client, "engineer@hospital.demo")

    missing_expiry = await client.post(
        "/api/v1/points/AHU01_SAT_SP/override",
        headers=eng_headers,
        json={
            "asset_id": "AHU-01",
            "priority_level": 8,
            "target_value": 16.5,
            "pin_verified": True,
        },
    )
    assert missing_expiry.status_code == 422

    ok_resp = await client.post(
        "/api/v1/points/AHU01_SAT_SP/override",
        headers=eng_headers,
        json={
            "asset_id": "AHU-01",
            "priority_level": 8,
            "target_value": 16.5,
            "auto_relinquish_minutes": 30,
            "pin_verified": True,
        },
    )
    assert ok_resp.status_code == 200
    assert ok_resp.json()["active_priority"] == 8

    async with db_session_factory() as db:
        pt = await db.get(Point, "AHU01_SAT_SP")
        assert pt is not None
        assert pt.active_priority == 8
        assert pt.cur_val == 16.5
        assert pt.p8_expires_at is not None

        audits = (await db.execute(select(AuditLog).where(AuditLog.point_id == "AHU01_SAT_SP"))).scalars().all()
        assert any(a.action == "OVERRIDE_P8" and a.new_value == 16.5 for a in audits)


@pytest.mark.asyncio
async def test_priorities_1_to_6_rejected_with_403_and_audited(
    client: AsyncClient,
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    admin_headers = await auth_headers(client, "superadmin@hospital.demo")

    for prio in range(1, 7):
        write_resp = await client.post(
            "/api/v1/points/CH01_CHWS_SP/override",
            headers=admin_headers,
            json={
                "asset_id": "CH-01",
                "priority_level": prio,
                "target_value": 6.5,
                "auto_relinquish_minutes": 30,
                "pin_verified": True,
            },
        )
        assert write_resp.status_code == 403

        rel_resp = await client.post(
            "/api/v1/points/CH01_CHWS_SP/relinquish",
            headers=admin_headers,
            json={
                "asset_id": "CH-01",
                "priority_level": prio,
            },
        )
        assert rel_resp.status_code == 403

    async with db_session_factory() as db:
        audits = (await db.execute(select(AuditLog).where(AuditLog.point_id == "CH01_CHWS_SP"))).scalars().all()
        assert len([a for a in audits if a.action == "REJECTED_PRIORITY_WRITE"]) == 6
        assert len([a for a in audits if a.action == "REJECTED_PRIORITY_RELINQUISH"]) == 6


@pytest.mark.asyncio
async def test_manual_relinquish_writes_null_and_restores_p12(
    client: AsyncClient,
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    eng_headers = await auth_headers(client, "engineer@hospital.demo")

    await client.post(
        "/api/v1/points/AHU01_SAT_SP/override",
        headers=eng_headers,
        json={
            "asset_id": "AHU-01",
            "priority_level": 8,
            "target_value": 16.5,
            "auto_relinquish_minutes": 30,
            "pin_verified": True,
        },
    )

    rel_resp = await client.post(
        "/api/v1/points/AHU01_SAT_SP/relinquish",
        headers=eng_headers,
        json={"asset_id": "AHU-01", "priority_level": 8},
    )
    assert rel_resp.status_code == 200
    assert rel_resp.json()["active_priority"] == 12

    async with db_session_factory() as db:
        pt = await db.get(Point, "AHU01_SAT_SP")
        assert pt is not None
        slot_8 = next(s for s in pt.priority_array if s["level"] == 8)
        assert slot_8["value"] is None
        assert pt.active_priority == 12
        assert pt.cur_val == 14.2
        assert pt.p8_expires_at is None


@pytest.mark.asyncio
async def test_auto_relinquish_expired_priority_8(
    client: AsyncClient,
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    eng_headers = await auth_headers(client, "engineer@hospital.demo")
    await client.post(
        "/api/v1/points/CH01_CHWS_SP/override",
        headers=eng_headers,
        json={
            "asset_id": "CH-01",
            "priority_level": 8,
            "target_value": 6.2,
            "auto_relinquish_minutes": 30,
            "pin_verified": True,
        },
    )

    async with db_session_factory() as db:
        pt = await db.get(Point, "CH01_CHWS_SP")
        assert pt is not None
        pt.p8_expires_at = utcnow() - timedelta(minutes=1)
        await db.commit()

        relinquished = await sweep_expired_overrides(db)
        assert "CH01_CHWS_SP" in relinquished

        await db.refresh(pt)
        assert pt.active_priority == 12
        assert pt.cur_val == 6.8
        assert pt.p8_expires_at is None

        audits = (await db.execute(select(AuditLog).where(AuditLog.point_id == "CH01_CHWS_SP"))).scalars().all()
        assert any(a.action == "AUTO_RELINQUISH_P8" for a in audits)
