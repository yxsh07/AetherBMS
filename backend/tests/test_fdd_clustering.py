"""Tests for HVAC FDD rules (Low Delta-T, Efficiency Drift, Clinical Breach) and alarm clustering."""

from __future__ import annotations

import pytest
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.db.models import Alarm, Point
from app.services.fdd_engine import FddEngine, compute_plant_kpis


def test_compute_plant_kpis_formula_and_guard() -> None:
    kpis = compute_plant_kpis(chws_c=6.8, chwr_c=12.1, flow_lps=18.4, chiller_power_kw=112.0)
    assert kpis.delta_t_c == pytest.approx(5.3, abs=0.01)
    assert kpis.cooling_kw == pytest.approx(408.219, abs=0.1)
    assert kpis.cooling_tr == pytest.approx(116.07, abs=0.1)
    assert kpis.cop == pytest.approx(3.645, abs=0.05)

    idle = compute_plant_kpis(chws_c=7.0, chwr_c=7.2, flow_lps=2.0, chiller_power_kw=5.0)
    assert idle.cooling_tr <= 5.0
    assert idle.cop == 0.0
    assert idle.kw_per_tr == 0.0


@pytest.mark.asyncio
async def test_low_delta_t_triggers_after_three_steps_and_suppresses_downstream_alarms(
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    engine = FddEngine()

    async with db_session_factory() as db:
        # Inject Low Delta-T: chws=6.8, chwr=9.6 => delta_t=2.8 (<3.5), flow=25 L/s => TR ~ 83 (>10)
        (await db.get(Point, "ch01.chws_temp")).cur_val = 6.8  # type: ignore[union-attr]
        (await db.get(Point, "ch01.chwr_temp")).cur_val = 9.6  # type: ignore[union-attr]
        (await db.get(Point, "ch01.chw_flow")).cur_val = 25.0  # type: ignore[union-attr]
        (await db.get(Point, "ch01.power_kw")).cur_val = 120.0  # type: ignore[union-attr]
        await db.commit()

        # Step 1 & 2 should NOT trigger Low Delta-T yet
        await engine.evaluate_batch(db)
        assert await db.get(Alarm, "ALM-CH01-LOW-DT") is None

        await engine.evaluate_batch(db)
        assert await db.get(Alarm, "ALM-CH01-LOW-DT") is None

        # Step 3 triggers Low Delta-T Syndrome (P2)
        await engine.evaluate_batch(db)
        low_dt_alarm = await db.get(Alarm, "ALM-CH01-LOW-DT")
        assert low_dt_alarm is not None
        assert low_dt_alarm.is_active is True
        assert low_dt_alarm.priority == "P2"
        assert low_dt_alarm.suppressed is False

        # Now simulate downstream zone breach in WEST_OPD while CH-01 Low Delta-T is active
        (await db.get(Point, "WEST_OPD.temp")).cur_val = 26.8  # type: ignore[union-attr]
        await db.commit()

        await engine.evaluate_batch(db)
        zone_alarm = await db.get(Alarm, "ALM-ZONE-WEST_OPD-ENV")
        assert zone_alarm is not None
        assert zone_alarm.is_active is True
        assert zone_alarm.root_cause_alarm_id == "ALM-CH01-LOW-DT"
        assert zone_alarm.suppressed is True


@pytest.mark.asyncio
async def test_efficiency_drift_and_nicu_clinical_breach(
    db_session_factory: async_sessionmaker[AsyncSession],
) -> None:
    engine = FddEngine()

    async with db_session_factory() as db:
        # Healthy delta-T (5.0C), flow 10 L/s => ~59.5 TR; high power 120 kW => ~2.01 kW/TR (>1.35) & COP ~1.74 (<0.85*3.3)
        (await db.get(Point, "ch01.chws_temp")).cur_val = 7.0  # type: ignore[union-attr]
        (await db.get(Point, "ch01.chwr_temp")).cur_val = 12.0  # type: ignore[union-attr]
        (await db.get(Point, "ch01.chw_flow")).cur_val = 10.0  # type: ignore[union-attr]
        (await db.get(Point, "ch01.power_kw")).cur_val = 120.0  # type: ignore[union-attr]
        # NICU RH breach (>60% RH) -> P1 Critical
        (await db.get(Point, "SOUTH_NICU.rh")).cur_val = 64.0  # type: ignore[union-attr]
        await db.commit()

        for _ in range(3):
            await engine.evaluate_batch(db)

        eff_alarm = await db.get(Alarm, "ALM-CH01-EFF-DRIFT")
        assert eff_alarm is not None
        assert eff_alarm.priority == "P3"

        nicu_alarm = await db.get(Alarm, "ALM-ZONE-SOUTH_NICU-ENV")
        assert nicu_alarm is not None
        assert nicu_alarm.priority == "P1"
        assert nicu_alarm.suppressed is False
