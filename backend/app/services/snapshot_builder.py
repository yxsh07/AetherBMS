"""Builds BuildingSnapshotDto matching mobile-android/network/BmsNetworkModels.kt from database state."""

from __future__ import annotations

from datetime import datetime, timezone

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.models import Alarm, Equipment, Floor, Point, Site, Space, WorkOrder, ensure_utc
from app.schemas.bms import (
    AhuDto,
    AlarmDto,
    BuildingSnapshotDto,
    ChillerDto,
    ClinicalZoneDto,
    EquipmentSummaryDto,
    FloorSnapshotDto,
    FloorSummaryDto,
    HeatPumpDto,
    PointDetailDto,
    PrioritySlotDto,
    PumpDto,
    TicketDto,
)
from app.services.fdd_engine import compute_plant_kpis


def _format_clock(dt: datetime | None) -> str:
    aware = ensure_utc(dt) or datetime.now(timezone.utc)
    return aware.strftime("%I:%M %p").lstrip("0")


async def build_building_snapshot(
    db: AsyncSession,
    *,
    site_id: str = "hospital01",
    device_status_override: str | None = None,
) -> BuildingSnapshotDto:
    """Assemble live BuildingSnapshotDto from relational tables and latest point values."""
    site = await db.get(Site, site_id)
    site_name = site.name if site else "Virtual Multispecialty Hospital — Floor 1"
    floor_label = site.floor_label if site else "Level 1 · Clinical Block"

    equips = {e.id: e for e in (await db.execute(select(Equipment))).scalars().all()}
    points = {p.id: p for p in (await db.execute(select(Point))).scalars().all()}
    spaces = (
        await db.execute(select(Space).where(Space.site_id == site_id, Space.floor_code == "1F"))
    ).scalars().all()
    alarms = (await db.execute(select(Alarm).where(Alarm.is_active.is_(True)))).scalars().all()
    tickets = (
        await db.execute(select(WorkOrder).order_by(WorkOrder.created_at.desc()).limit(50))
    ).scalars().all()

    def pv(point_id: str, default: float) -> float:
        pt = points.get(point_id)
        return float(pt.cur_val) if pt is not None else default

    if device_status_override is not None:
        device_status = device_status_override
    elif any(p.cur_status == "STALE" for p in points.values()):
        device_status = "STALE"
    else:
        device_status = "LIVE"

    chws = pv("ch01.chws_temp", 6.8)
    chwr = pv("ch01.chwr_temp", 12.1)
    flow = pv("ch01.chw_flow", 18.4)
    ch_kw = pv("ch01.power_kw", 112.0)
    kpis = compute_plant_kpis(chws_c=chws, chwr_c=chwr, flow_lps=flow, chiller_power_kw=ch_kw)

    ch_eq = equips.get("CH-01")
    pump_eq = equips.get("CHWP-01")
    hp_eq = equips.get("HP-01")
    ahu_eq = equips.get("AHU-01")

    chiller_dto = ChillerDto(
        id="CH-01",
        name=ch_eq.name if ch_eq else "Air-Cooled Chiller",
        state=ch_eq.status if ch_eq else "Running",
        chws_temp_c=round(chws, 2),
        chwr_temp_c=round(chwr, 2),
        delta_t_c=round(kpis.delta_t_c, 2),
        flow_lps=round(flow, 2),
        power_kw=round(ch_kw, 2),
        cooling_load_tr=round(kpis.cooling_tr, 2),
        efficiency_kw_per_tr=round(kpis.kw_per_tr, 2),
        cop=round(kpis.cop, 2),
        load_percent=min(100, max(0, int(round((kpis.cooling_tr / 145.0) * 100.0)))),
        discharge_temp_c=round(pv("ch01.discharge_temp", 38.4), 2),
    )

    pump_dto = PumpDto(
        id="CHWP-01",
        name=pump_eq.name if pump_eq else "Primary CHW Pump",
        state=pump_eq.status if pump_eq else "Running",
        vfd_percent=int(round(pv("CHWP01_VFD_CMD", 72.0))),
        diff_pressure_kpa=round(pv("chwp01.dp_kpa", 145.0), 2),
        power_kw=round(pv("chwp01.power_kw", 14.6), 2),
        runtime_hours=round(pv("chwp01.runtime_hrs", 8.4), 2),
    )

    hp_dto = HeatPumpDto(
        id="HP-01",
        name=hp_eq.name if hp_eq else "DHW Heat Pump",
        state=hp_eq.status if hp_eq else "Running",
        supply_temp_c=round(pv("hp01.sup_temp", 54.5), 2),
        return_temp_c=round(pv("hp01.ret_temp", 48.2), 2),
        power_kw=round(pv("hp01.power_kw", 24.8), 2),
        cop=round(pv("hp01.cop", 3.85), 2),
    )

    ahu_dto = AhuDto(
        id="AHU-01",
        name=ahu_eq.name if ahu_eq else "Main Clinical AHU",
        state=ahu_eq.status if ahu_eq else "Running",
        supply_air_temp_c=round(pv("ahu01.sup_air_temp", 14.2), 2),
        return_air_temp_c=round(pv("ahu01.ret_air_temp", 23.4), 2),
        static_pressure_pa=int(round(pv("ahu01.static_press_pa", 245.0))),
        fan_speed_percent=int(round(pv("AHU01_FAN_CMD", 68.0))),
        oa_damper_percent=int(round(pv("ahu01.oa_damper_pct", 22.0))),
        cooling_valve_percent=int(round(pv("AHU01_CCV_CMD", 64.0))),
        filter_delta_p_pa=int(round(pv("ahu01.filter_dp_pa", 210.0))),
    )

    zone_dtos = [
        ClinicalZoneDto(
            id=sp.id,
            boptest_zone_id=sp.boptest_zone_id,
            name=sp.name,
            temp_c=round(pv(f"{sp.id}.temp", (sp.temp_min + sp.temp_max) / 2.0), 2),
            rh_percent=int(round(pv(f"{sp.id}.rh", (sp.rh_min + sp.rh_max) / 2.0))),
            pressure_pa=round(sp.target_pressure_pa, 2),
            cooling_setpoint_c=round(pv(f"{sp.id}.cooling_sp", 22.0), 2),
            vav_damper_percent=int(round(pv(f"{sp.id}.damper", 65.0))),
            reheat_valve_percent=int(round(pv(f"{sp.id}.reheat", 10.0))),
        )
        for sp in sorted(spaces, key=lambda s: s.id)
    ]

    alarm_dtos = [
        AlarmDto(
            id=alm.id,
            asset_id=alm.equip_id,
            title=alm.title,
            subsystem=alm.subsystem,
            measured_value=alm.measured_value,
            limit_value=alm.limit_value,
            priority=alm.priority,
            timestamp=_format_clock(alm.created_at),
            is_root_cause=(not alm.suppressed and alm.root_cause_alarm_id is None),
            parent_alarm_id=alm.root_cause_alarm_id,
            is_acknowledged=alm.is_acknowledged,
            acknowledged_by=alm.acknowledged_by,
        )
        for alm in sorted(alarms, key=lambda a: (a.is_acknowledged, a.suppressed, a.priority))
    ]

    ticket_dtos = [
        TicketDto(
            id=wo.id,
            asset_id=wo.asset_id,
            title=wo.title,
            description=wo.description,
            severity=wo.severity,
            assignee=wo.assignee,
            status=wo.status,
            created_at=_format_clock(wo.created_at),
            photo_attachment_ref=wo.photo_attachment_ref,
        )
        for wo in tickets
    ]

    return BuildingSnapshotDto(
        site_name=site_name,
        floor_label=floor_label,
        timestamp_epoch_ms=int(datetime.now(timezone.utc).timestamp() * 1000),
        device_status=device_status,
        chiller=chiller_dto,
        primary_pump=pump_dto,
        heat_pump=hp_dto,
        main_ahu=ahu_dto,
        zones=zone_dtos,
        alarms=alarm_dtos,
        work_orders=ticket_dtos,
    )


def _to_point_detail_dto(pt: Point) -> PointDetailDto:
    slots = [
        PrioritySlotDto(
            level=int(s.get("level", idx + 1)),
            name=str(s.get("name", f"Priority {idx + 1}")),
            value=float(s["value"]) if s.get("value") is not None else None,
            is_locked_safety=int(s.get("level", idx + 1)) <= 6,
            expires_at_iso=s.get("expires_at_iso"),
        )
        for idx, s in enumerate(pt.priority_array or [])
    ]
    return PointDetailDto(
        id=pt.id,
        equip_id=pt.equip_id,
        label=pt.label,
        source_tag=pt.source_tag,
        unit=pt.unit,
        min_val=float(pt.min_val),
        max_val=float(pt.max_val),
        step_val=float(pt.step_val),
        is_writable=bool(pt.is_writable),
        cur_val=float(pt.cur_val),
        cur_status=str(pt.cur_status),
        active_priority=int(pt.active_priority),
        relinquish_default=float(pt.relinquish_default),
        p8_expires_at_iso=ensure_utc(pt.p8_expires_at).isoformat() if pt.p8_expires_at else None,
        priority_array=slots,
    )


async def build_floors_summary(db: AsyncSession, *, site_id: str = "hospital01") -> list[FloorSummaryDto]:
    """Assemble floor summary cards across PLANT, B2, B1, GF, and 1F..11F."""
    floors = (
        await db.execute(select(Floor).where(Floor.site_id == site_id).order_by(Floor.sort_order.asc()))
    ).scalars().all()
    spaces = (await db.execute(select(Space).where(Space.site_id == site_id))).scalars().all()
    equips = (await db.execute(select(Equipment).where(Equipment.site_id == site_id))).scalars().all()
    points = {p.id: p for p in (await db.execute(select(Point))).scalars().all()}
    active_alarms = (await db.execute(select(Alarm).where(Alarm.is_active.is_(True)))).scalars().all()

    equip_floor = {e.id: e.floor_code for e in equips}
    spaces_by_floor: dict[str, list[Space]] = {}
    for sp in spaces:
        spaces_by_floor.setdefault(sp.floor_code, []).append(sp)

    equip_count_by_floor: dict[str, int] = {}
    for eq in equips:
        equip_count_by_floor[eq.floor_code] = equip_count_by_floor.get(eq.floor_code, 0) + 1

    alarm_count_by_floor: dict[str, int] = {}
    for alm in active_alarms:
        fc = equip_floor.get(alm.equip_id) or (
            next((s.floor_code for s in spaces if s.id == alm.equip_id), "1F")
        )
        alarm_count_by_floor[fc] = alarm_count_by_floor.get(fc, 0) + 1

    summaries: list[FloorSummaryDto] = []
    for fl in floors:
        fl_spaces = spaces_by_floor.get(fl.code, [])
        temps = [
            float(points[f"{sp.id}.temp"].cur_val)
            for sp in fl_spaces
            if f"{sp.id}.temp" in points
        ]
        avg_t = round(sum(temps) / len(temps), 2) if temps else 22.0
        kw_pt = points.get(fl.power_kw_point_id or f"{fl.code}.power_kw")
        ikw_pt = points.get(fl.ikw_per_tr_point_id or f"{fl.code}.ikw_per_tr")
        summaries.append(
            FloorSummaryDto(
                code=fl.code,
                name=fl.name,
                sort_order=fl.sort_order,
                floor_type=fl.floor_type,
                zone_count=len(fl_spaces),
                equipment_count=equip_count_by_floor.get(fl.code, 0),
                active_alarm_count=alarm_count_by_floor.get(fl.code, 0),
                power_kw=round(float(kw_pt.cur_val), 2) if kw_pt else round(float(fl.design_load_kw), 2),
                ikw_per_tr=round(float(ikw_pt.cur_val), 3) if ikw_pt else 0.91,
                avg_temp_c=avg_t,
            )
        )
    return summaries


async def build_floor_snapshot(
    db: AsyncSession,
    floor_code: str,
    *,
    site_id: str = "hospital01",
) -> FloorSnapshotDto | None:
    """Assemble floor-scoped zones, equipment, priority points, and alarms."""
    summaries = await build_floors_summary(db, site_id=site_id)
    floor_summary = next((s for s in summaries if s.code.upper() == floor_code.upper()), None)
    if floor_summary is None:
        return None

    target_code = floor_summary.code
    site = await db.get(Site, site_id)
    site_name = site.name if site else "KMSSH Multispecialty Hospital"

    fl_spaces = (
        await db.execute(select(Space).where(Space.site_id == site_id, Space.floor_code == target_code).order_by(Space.id.asc()))
    ).scalars().all()
    fl_equips = (
        await db.execute(select(Equipment).where(Equipment.site_id == site_id, Equipment.floor_code == target_code).order_by(Equipment.id.asc()))
    ).scalars().all()
    all_points = (await db.execute(select(Point))).scalars().all()
    points_by_id = {p.id: p for p in all_points}

    fl_equip_ids = {e.id for e in fl_equips} | {s.id for s in fl_spaces}
    fl_points = [p for p in all_points if p.floor_code == target_code or p.equip_id in fl_equip_ids]
    points_by_equip: dict[str, list[Point]] = {}
    for pt in fl_points:
        points_by_equip.setdefault(pt.equip_id, []).append(pt)

    device_status = "STALE" if any(p.cur_status == "STALE" for p in fl_points) else "LIVE"

    def pv(point_id: str, default: float) -> float:
        pt = points_by_id.get(point_id)
        return float(pt.cur_val) if pt is not None else default

    zone_dtos = [
        ClinicalZoneDto(
            id=sp.id,
            boptest_zone_id=sp.boptest_zone_id,
            name=sp.name,
            temp_c=round(pv(f"{sp.id}.temp", (sp.temp_min + sp.temp_max) / 2.0), 2),
            rh_percent=int(round(pv(f"{sp.id}.rh", (sp.rh_min + sp.rh_max) / 2.0))),
            pressure_pa=round(sp.target_pressure_pa, 2),
            cooling_setpoint_c=round(pv(f"{sp.id}.cooling_sp", 22.0), 2),
            vav_damper_percent=int(round(pv(f"{sp.id}.damper", 60.0))),
            reheat_valve_percent=int(round(pv(f"{sp.id}.reheat", 8.0))),
        )
        for sp in fl_spaces
    ]

    equip_dtos = [
        EquipmentSummaryDto(
            id=eq.id,
            floor_code=eq.floor_code,
            space_id=eq.space_id,
            name=eq.name,
            brick_class=eq.brick_class,
            subsystem=eq.subsystem,
            status=eq.status,
            has_manual_p8=any(pt.active_priority == 8 for pt in points_by_equip.get(eq.id, [])),
            key_metrics={pt.id: round(float(pt.cur_val), 2) for pt in points_by_equip.get(eq.id, [])},
        )
        for eq in fl_equips
    ]

    active_alarms = (
        await db.execute(select(Alarm).where(Alarm.is_active.is_(True), Alarm.equip_id.in_(list(fl_equip_ids))))
    ).scalars().all() if fl_equip_ids else []

    alarm_dtos = [
        AlarmDto(
            id=alm.id,
            asset_id=alm.equip_id,
            title=alm.title,
            subsystem=alm.subsystem,
            measured_value=alm.measured_value,
            limit_value=alm.limit_value,
            priority=alm.priority,
            timestamp=_format_clock(alm.created_at),
            is_root_cause=(not alm.suppressed and alm.root_cause_alarm_id is None),
            parent_alarm_id=alm.root_cause_alarm_id,
            is_acknowledged=alm.is_acknowledged,
            acknowledged_by=alm.acknowledged_by,
        )
        for alm in sorted(active_alarms, key=lambda a: (a.is_acknowledged, a.suppressed, a.priority))
    ]

    return FloorSnapshotDto(
        floor=floor_summary,
        site_name=site_name,
        timestamp_epoch_ms=int(datetime.now(timezone.utc).timestamp() * 1000),
        device_status=device_status,
        zones=zone_dtos,
        equipment=equip_dtos,
        points=[_to_point_detail_dto(p) for p in fl_points],
        alarms=alarm_dtos,
    )
