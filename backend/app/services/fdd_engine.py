"""Deterministic HVAC Fault Detection & Diagnostics (FDD) and Brick/Haystack parent-child alarm clustering."""

from __future__ import annotations

from collections import deque
from dataclasses import dataclass

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.models import Alarm, Equipment, EquipmentEdge, Point, Space, utcnow


@dataclass(frozen=True)
class PlantKpis:
    delta_t_c: float
    cooling_kw: float
    cooling_tr: float
    cop: float
    kw_per_tr: float


def compute_plant_kpis(
    *,
    chws_c: float,
    chwr_c: float,
    flow_lps: float,
    chiller_power_kw: float,
) -> PlantKpis:
    """Compute thermodynamic chilled-water plant KPIs from normalized engineering units."""
    delta_t_c = round(chwr_c - chws_c, 3)
    cooling_kw = max(0.0, flow_lps * 4.186 * delta_t_c)
    cooling_tr = cooling_kw / 3.517
    if cooling_tr > 5.0 and chiller_power_kw > 0.0:
        cop = round(cooling_kw / chiller_power_kw, 3)
        kw_per_tr = round(chiller_power_kw / cooling_tr, 3)
    else:
        cop = 0.0
        kw_per_tr = 0.0
    return PlantKpis(
        delta_t_c=delta_t_c,
        cooling_kw=round(cooling_kw, 3),
        cooling_tr=round(cooling_tr, 3),
        cop=cop,
        kw_per_tr=kw_per_tr,
    )


class FddEngine:
    """Stateful consecutive-step FDD evaluator and topological alarm clusterer."""

    def __init__(self) -> None:
        self.low_delta_t_streak: int = 0
        self.eff_drift_streak: int = 0

    def reset_streaks(self) -> None:
        self.low_delta_t_streak = 0
        self.eff_drift_streak = 0

    async def find_upstream_root_cause_alarm(
        self,
        db: AsyncSession,
        equip_id: str,
    ) -> Alarm | None:
        """Traverse equipment_edges upstream and return the nearest active P1/P2 root-cause alarm."""
        edge_rows = (await db.execute(select(EquipmentEdge))).scalars().all()
        parents_by_child: dict[str, list[str]] = {}
        for edge in edge_rows:
            parents_by_child.setdefault(edge.child_equip_id, []).append(edge.parent_equip_id)

        active_alarms = (
            await db.execute(
                select(Alarm).where(
                    Alarm.is_active.is_(True),
                    Alarm.suppressed.is_(False),
                    Alarm.priority.in_(["P1", "P2"]),
                )
            )
        ).scalars().all()
        alarms_by_equip: dict[str, list[Alarm]] = {}
        for alarm in active_alarms:
            alarms_by_equip.setdefault(alarm.equip_id, []).append(alarm)

        visited: set[str] = {equip_id}
        queue: deque[str] = deque(parents_by_child.get(equip_id, []))
        while queue:
            ancestor_id = queue.popleft()
            if ancestor_id in visited:
                continue
            visited.add(ancestor_id)
            candidates = alarms_by_equip.get(ancestor_id, [])
            if candidates:
                candidates.sort(key=lambda a: (a.priority, a.created_at))
                return candidates[0]
            for next_parent in parents_by_child.get(ancestor_id, []):
                if next_parent not in visited:
                    queue.append(next_parent)
        return None

    async def raise_or_update_alarm(
        self,
        db: AsyncSession,
        *,
        alarm_id: str,
        equip_id: str,
        point_id: str | None,
        priority: str,
        title: str,
        subsystem: str,
        measured_value: str,
        limit_value: str,
        allow_suppression: bool = True,
    ) -> Alarm:
        """Create or update an alarm, applying parent-child suppression when an upstream fault exists."""
        upstream = (
            await self.find_upstream_root_cause_alarm(db, equip_id)
            if allow_suppression
            else None
        )
        root_cause_id = upstream.id if upstream is not None and upstream.id != alarm_id else None
        suppressed = root_cause_id is not None

        existing = await db.get(Alarm, alarm_id)
        now = utcnow()
        if existing is not None:
            existing.priority = priority
            existing.title = title
            existing.subsystem = subsystem
            existing.measured_value = measured_value
            existing.limit_value = limit_value
            existing.root_cause_alarm_id = root_cause_id
            existing.suppressed = suppressed
            existing.is_active = True
            existing.resolved_at = None
            return existing

        alarm = Alarm(
            id=alarm_id,
            equip_id=equip_id,
            point_id=point_id,
            priority=priority,
            title=title,
            subsystem=subsystem,
            measured_value=measured_value,
            limit_value=limit_value,
            root_cause_alarm_id=root_cause_id,
            suppressed=suppressed,
            is_acknowledged=False,
            is_active=True,
            created_at=now,
        )
        db.add(alarm)
        await db.flush()
        return alarm

    async def resolve_alarm(self, db: AsyncSession, alarm_id: str) -> None:
        existing = await db.get(Alarm, alarm_id)
        if existing is not None and existing.is_active:
            existing.is_active = False
            existing.resolved_at = utcnow()

    async def evaluate_batch(self, db: AsyncSession) -> list[Alarm]:
        """Evaluate all deterministic HVAC FDD rules against current point readings."""
        points = (await db.execute(select(Point))).scalars().all()
        pt_val = {p.id: float(p.cur_val) for p in points}

        chiller = await db.get(Equipment, "CH-01")
        rated_cop = chiller.rated_cop if chiller is not None else 3.3

        chws = pt_val.get("ch01.chws_temp", 6.8)
        chwr = pt_val.get("ch01.chwr_temp", 12.1)
        flow = pt_val.get("ch01.chw_flow", 18.4)
        ch_kw = pt_val.get("ch01.power_kw", 112.0)

        kpis = compute_plant_kpis(
            chws_c=chws,
            chwr_c=chwr,
            flow_lps=flow,
            chiller_power_kw=ch_kw,
        )

        # Rule 1: Low Delta-T Syndrome (P2 High): delta_t_c < 3.5 and cooling_tr > 10 for 3 consecutive steps
        if kpis.delta_t_c < 3.5 and kpis.cooling_tr > 10.0:
            self.low_delta_t_streak += 1
        else:
            self.low_delta_t_streak = 0

        if self.low_delta_t_streak >= 3:
            await self.raise_or_update_alarm(
                db,
                alarm_id="ALM-CH01-LOW-DT",
                equip_id="CH-01",
                point_id="ch01.chwr_temp",
                priority="P2",
                title=f"Low Chilled Water ΔT Syndrome — CH-01, ΔT = {kpis.delta_t_c:.1f}°C",
                subsystem="Chiller Plant FDD · Primary Loop",
                measured_value=f"ΔT = {kpis.delta_t_c:.1f}°C",
                limit_value="Min ΔT 3.5°C",
                allow_suppression=False,
            )
        elif self.low_delta_t_streak == 0:
            await self.resolve_alarm(db, "ALM-CH01-LOW-DT")

        # Rule 2: Chiller Efficiency Drift (P3 Medium): cop < 0.85 * rated_cop or kw_per_tr > 1.35 for 3 steps
        if kpis.cooling_tr > 5.0 and (kpis.cop < 0.85 * rated_cop or kpis.kw_per_tr > 1.35):
            self.eff_drift_streak += 1
        else:
            self.eff_drift_streak = 0

        if self.eff_drift_streak >= 3:
            await self.raise_or_update_alarm(
                db,
                alarm_id="ALM-CH01-EFF-DRIFT",
                equip_id="CH-01",
                point_id="ch01.power_kw",
                priority="P3",
                title="CH-01 – Chiller Efficiency Drift",
                subsystem="Chiller Plant FDD · Energy",
                measured_value=f"{kpis.kw_per_tr:.2f} kW/TR (COP {kpis.cop:.2f})",
                limit_value=f"COP ≥ {0.85 * rated_cop:.2f} / ≤1.35 kW/TR",
                allow_suppression=True,
            )
        elif self.eff_drift_streak == 0:
            await self.resolve_alarm(db, "ALM-CH01-EFF-DRIFT")

        # Rule 3: ASHRAE 170 / NABH Clinical Temperature & Humidity Breaches
        spaces = (await db.execute(select(Space))).scalars().all()
        ahu_ccv = pt_val.get("AHU01_CCV_CMD", 0.0)
        for space in spaces:
            temp_c = pt_val.get(f"{space.id}.temp", (space.temp_min + space.temp_max) / 2.0)
            rh_pct = pt_val.get(f"{space.id}.rh", (space.rh_min + space.rh_max) / 2.0)
            reheat_pct = pt_val.get(f"{space.id}.reheat", 0.0)

            temp_breach = temp_c < space.temp_min or temp_c > space.temp_max
            rh_breach = rh_pct < space.rh_min or rh_pct > space.rh_max
            clinical_alarm_id = f"ALM-ZONE-{space.id}-ENV"

            if temp_breach or rh_breach:
                severe = (
                    (space.id == "SOUTH_NICU" and rh_breach)
                    or (space.id == "CORE_OT" and (temp_c > space.temp_max + 0.8 or rh_pct > space.rh_max + 4))
                    or temp_c > space.temp_max + 1.5
                    or rh_pct > space.rh_max + 4
                )
                prio = "P1" if severe else "P2"
                measured = f"{temp_c:.1f}°C · {int(round(rh_pct))}% RH"
                limits = f"{space.temp_min:.0f}–{space.temp_max:.0f}°C · {space.rh_min:.0f}–{space.rh_max:.0f}% RH"
                await self.raise_or_update_alarm(
                    db,
                    alarm_id=clinical_alarm_id,
                    equip_id=space.id,
                    point_id=f"{space.id}.rh" if rh_breach else f"{space.id}.temp",
                    priority=prio,
                    title=f"{space.name} – ASHRAE 170 / NABH Envelope Breach",
                    subsystem=f"{space.clinical_class} · Clinical Compliance",
                    measured_value=measured,
                    limit_value=limits,
                    allow_suppression=True,
                )
            else:
                await self.resolve_alarm(db, clinical_alarm_id)

            # Rule 4: Simultaneous Heating & Cooling (P3)
            sim_alarm_id = f"ALM-ZONE-{space.id}-SIMHC"
            if ahu_ccv > 20.0 and reheat_pct > 20.0:
                await self.raise_or_update_alarm(
                    db,
                    alarm_id=sim_alarm_id,
                    equip_id=space.id,
                    point_id=f"{space.id}.reheat",
                    priority="P3",
                    title=f"{space.name} – Simultaneous Cooling & Reheat",
                    subsystem="Air-Side FDD · Energy Waste",
                    measured_value=f"CCV {ahu_ccv:.0f}% · Reheat {reheat_pct:.0f}%",
                    limit_value="Concurrent ≤20%",
                    allow_suppression=True,
                )
            else:
                await self.resolve_alarm(db, sim_alarm_id)

        # Rule 5: Water Tank Low Reserve Level (P2 High, < 25%) & OT Cleanroom DP Breach (< 5 Pa)
        for t_idx in range(1, 6):
            tid = f"TANK-0{t_idx}"
            lvl_key = f"tank0{t_idx}.level"
            if lvl_key in pt_val:
                lvl = pt_val[lvl_key]
                alm_id = f"ALM-{tid}-LOW"
                if lvl < 25.0:
                    await self.raise_or_update_alarm(
                        db,
                        alarm_id=alm_id,
                        equip_id=tid,
                        point_id=lvl_key,
                        priority="P2",
                        title=f"{tid} – Water Reserve Low ({lvl:.1f}%)",
                        subsystem="Utilities · Domestic & Makeup Tanks",
                        measured_value=f"{lvl:.1f}%",
                        limit_value="Min 25.0%",
                        allow_suppression=False,
                    )
                else:
                    await self.resolve_alarm(db, alm_id)

        for ot_idx in range(1, 10):
            ot_id = f"OT-0{ot_idx}"
            dp_key = f"{ot_id}.dp1"
            if dp_key in pt_val:
                dp_val = pt_val[dp_key]
                alm_id = f"ALM-{ot_id}-DP"
                if dp_val < 5.0:
                    await self.raise_or_update_alarm(
                        db,
                        alarm_id=alm_id,
                        equip_id=ot_id,
                        point_id=dp_key,
                        priority="P1",
                        title=f"{ot_id} – Cleanroom Positive Pressure Loss",
                        subsystem="OT Cleanroom · ASHRAE 170",
                        measured_value=f"+{dp_val:.1f} Pa",
                        limit_value="Min +5.0 Pa",
                        allow_suppression=True,
                    )
                else:
                    await self.resolve_alarm(db, alm_id)

        await db.commit()
        result = await db.execute(select(Alarm).where(Alarm.is_active.is_(True)))
        return list(result.scalars().all())
