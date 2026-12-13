"""Core BMS REST API endpoints matching mobile-android/network/AetherBmsApiService.kt."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from uuid import uuid4

from fastapi import APIRouter, Depends, HTTPException, Query, Response, status
from sqlalchemy import func, select, text
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import AuthenticatedActor, get_current_user
from app.db.models import (
    Alarm,
    AttendanceLog,
    AuditLog,
    Equipment,
    PmLog,
    Point,
    Telemetry,
    UserRole,
    WorkOrder,
    ensure_utc,
    utcnow,
)
from app.db.session import get_db
from app.schemas.bms import (
    AlarmAckRequestDto,
    AttendanceRequestDto,
    AttendanceResponseDto,
    AuditLogDto,
    BuildingSnapshotDto,
    CommandAckResponseDto,
    CreateTicketRequestDto,
    EquipmentSummaryDto,
    FloorSnapshotDto,
    FloorSummaryDto,
    PmLogResponseDto,
    PointDetailDto,
    PointOverrideRequestDto,
    PointRelinquishRequestDto,
    PointTrendsResponseDto,
    PrioritySlotDto,
    SubmitPmLogRequestDto,
    TicketDto,
    TrendSampleDto,
)
from app.services.audit_report import (
    AuditReportContext,
    render_audit_report_csv,
    render_audit_report_xlsx,
)
from app.services.mqtt_bridge import mqtt_bridge
from app.services.priority_array import (
    apply_priority_override,
    record_audit,
    relinquish_priority_slot,
)
from app.services.snapshot_builder import build_building_snapshot, build_floor_snapshot, build_floors_summary
from app.services.ws_manager import ws_manager

router = APIRouter(prefix="/api/v1", tags=["AetherBMS"])


def _parse_range(range_str: str) -> timedelta:
    mapping = {
        "1h": timedelta(hours=1),
        "6h": timedelta(hours=6),
        "24h": timedelta(hours=24),
        "7d": timedelta(days=7),
    }
    return mapping.get(range_str, timedelta(hours=24))


@router.get("/building/snapshot", response_model=BuildingSnapshotDto)
async def get_building_snapshot(
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> BuildingSnapshotDto:
    """Return latest facility telemetry, zones, active alarms, and work orders."""
    return await build_building_snapshot(db)


@router.get("/floors", response_model=list[FloorSummaryDto])
async def list_floors(
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> list[FloorSummaryDto]:
    """Return all hospital levels (PLANT, B2, B1, GF, 1F..11F) with live load & alarm summaries."""
    return await build_floors_summary(db)


@router.get("/floors/{floor_code}/snapshot", response_model=FloorSnapshotDto)
async def get_floor_snapshot(
    floor_code: str,
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> FloorSnapshotDto:
    """Return zones, equipment, priority points, and alarms scoped to a single floor."""
    snap = await build_floor_snapshot(db, floor_code)
    if snap is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Floor '{floor_code}' not found")
    return snap


@router.get("/equipment", response_model=list[EquipmentSummaryDto])
async def list_equipment(
    floor_code: str | None = Query(default=None),
    brick_class: str | None = Query(default=None),
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> list[EquipmentSummaryDto]:
    """List hospital equipment filterable by floor_code and brick_class."""
    stmt = select(Equipment).order_by(Equipment.floor_code.asc(), Equipment.id.asc())
    if floor_code:
        stmt = stmt.where(Equipment.floor_code == floor_code)
    if brick_class:
        stmt = stmt.where(Equipment.brick_class == brick_class)
    equips = (await db.execute(stmt)).scalars().all()
    all_pts = (await db.execute(select(Point))).scalars().all()
    pts_by_eq: dict[str, list[Point]] = {}
    for pt in all_pts:
        pts_by_eq.setdefault(pt.equip_id, []).append(pt)
    return [
        EquipmentSummaryDto(
            id=eq.id,
            floor_code=eq.floor_code,
            space_id=eq.space_id,
            name=eq.name,
            brick_class=eq.brick_class,
            subsystem=eq.subsystem,
            status=eq.status,
            has_manual_p8=any(p.active_priority == 8 for p in pts_by_eq.get(eq.id, [])),
            key_metrics={p.id: round(float(p.cur_val), 2) for p in pts_by_eq.get(eq.id, [])},
        )
        for eq in equips
    ]


@router.get("/points", response_model=list[PointDetailDto])
async def list_points(
    equip_id: str | None = Query(default=None),
    floor_code: str | None = Query(default=None),
    writable_only: bool = Query(default=False),
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> list[PointDetailDto]:
    """Return all points and their full 16-level BACnet priority arrays."""
    stmt = select(Point).order_by(Point.equip_id.asc(), Point.id.asc())
    if equip_id:
        stmt = stmt.where(Point.equip_id == equip_id)
    if floor_code:
        stmt = stmt.where(Point.floor_code == floor_code)
    if writable_only:
        stmt = stmt.where(Point.is_writable.is_(True))
    rows = (await db.execute(stmt)).scalars().all()
    results: list[PointDetailDto] = []
    for pt in rows:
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
        results.append(
            PointDetailDto(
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
        )
    return results


@router.get("/points/{point_id}/trends", response_model=PointTrendsResponseDto)
async def get_point_trends(
    point_id: str,
    range: str = Query(default="24h"),
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> PointTrendsResponseDto:
    """Return historical trend samples (via TimescaleDB 5m continuous aggregate on PG)."""
    point = await db.get(Point, point_id)
    if point is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Point '{point_id}' not found")

    since = utcnow() - _parse_range(range)
    samples: list[TrendSampleDto] = []

    dialect_name = db.bind.dialect.name if db.bind is not None else "sqlite"
    if dialect_name == "postgresql":
        rows = (
            await db.execute(
                text(
                    "SELECT bucket, avg_value FROM telemetry_5m "
                    "WHERE point_id = :point_id AND bucket >= :since "
                    "ORDER BY bucket ASC"
                ),
                {"point_id": point_id, "since": since},
            )
        ).all()
        for bucket, avg_val in rows:
            samples.append(
                TrendSampleDto(
                    timestamp_iso=ensure_utc(bucket).isoformat(),  # type: ignore[union-attr]
                    value=round(float(avg_val), 3),
                )
            )

    if not samples:
        tel_rows = (
            await db.execute(
                select(Telemetry)
                .where(Telemetry.point_id == point_id, Telemetry.time >= since)
                .order_by(Telemetry.time.asc())
            )
        ).scalars().all()
        for row in tel_rows:
            samples.append(
                TrendSampleDto(
                    timestamp_iso=(ensure_utc(row.time) or utcnow()).isoformat(),
                    value=round(float(row.value), 3),
                )
            )

    return PointTrendsResponseDto(
        point_id=point.id,
        unit=point.unit,
        range=range,
        samples=samples,
    )


@router.post("/points/{point_id}/override", response_model=CommandAckResponseDto)
async def override_point(
    point_id: str,
    payload: PointOverrideRequestDto,
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> CommandAckResponseDto:
    """Write a bounded Priority 8 manual override after RBAC & safety validation."""
    point, msg = await apply_priority_override(
        db,
        point_id=point_id,
        actor=actor,
        priority_level=payload.priority_level,
        target_value=payload.target_value,
        auto_relinquish_minutes=payload.auto_relinquish_minutes,
        pin_verified=payload.pin_verified,
        publish_command=mqtt_bridge.publish_command,
    )
    snapshot = await build_building_snapshot(db)
    await ws_manager.broadcast_snapshot(snapshot, event_type="command_ack")
    return CommandAckResponseDto(
        status="ok",
        message=msg,
        active_priority=point.active_priority,
    )


@router.post("/points/{point_id}/relinquish", response_model=CommandAckResponseDto)
async def relinquish_point(
    point_id: str,
    payload: PointRelinquishRequestDto,
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> CommandAckResponseDto:
    """Write NULL to the specified priority slot (>=7) and restore next active priority."""
    point, msg = await relinquish_priority_slot(
        db,
        point_id=point_id,
        actor=actor,
        priority_level=payload.priority_level,
        is_auto=False,
        publish_command=mqtt_bridge.publish_command,
    )
    snapshot = await build_building_snapshot(db)
    await ws_manager.broadcast_snapshot(snapshot, event_type="command_ack")
    return CommandAckResponseDto(
        status="ok",
        message=msg,
        active_priority=point.active_priority,
    )


@router.post("/alarms/{alarm_id}/ack", response_model=CommandAckResponseDto)
async def acknowledge_alarm(
    alarm_id: str,
    payload: AlarmAckRequestDto,
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> CommandAckResponseDto:
    """Acknowledge an active alarm and record an immutable audit trail."""
    alarm = await db.get(Alarm, alarm_id)
    if alarm is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Alarm '{alarm_id}' not found")

    if alarm.priority == "P1" and actor.role == UserRole.MECHANIC:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="P1 Critical alarms require Engineer or Admin acknowledgment",
        )

    try:
        ack_dt = datetime.fromisoformat(payload.acknowledged_at_iso.replace("Z", "+00:00"))
    except ValueError:
        ack_dt = utcnow()

    alarm.is_acknowledged = True
    alarm.acknowledged_by = f"{actor.email} ({actor.role.value})"
    alarm.acknowledged_at = ack_dt

    await record_audit(
        db,
        actor_user_id=actor.user_id,
        actor_email=actor.email,
        actor_role=actor.role.value,
        asset_id=alarm.equip_id,
        point_id=alarm.point_id,
        action="ALARM_ACK",
        priority_level=None,
        previous_value=None,
        new_value=None,
        reason=payload.note or f"Acknowledged alarm {alarm.id} ({alarm.priority})",
    )
    await db.commit()
    snapshot = await build_building_snapshot(db)
    await ws_manager.broadcast_snapshot(snapshot, event_type="alarm_ack")
    return CommandAckResponseDto(status="ok", message=f"Alarm {alarm.id} acknowledged")


@router.post("/tickets", response_model=TicketDto)
async def create_ticket(
    payload: CreateTicketRequestDto,
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> TicketDto:
    """Create a CMMS work order ticket linked to an equipment asset."""
    equip = await db.get(Equipment, payload.asset_id)
    if equip is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Asset '{payload.asset_id}' not found")

    now = utcnow()
    ticket = WorkOrder(
        id=f"WO-{uuid4().hex[:8].upper()}",
        asset_id=payload.asset_id,
        linked_alarm_id=payload.linked_alarm_id,
        title=payload.title,
        description=payload.description,
        severity=payload.severity,
        assignee=actor.full_name,
        status="Open",
        created_by_role=actor.role.value,
        photo_attachment_ref=payload.photo_attachment_ref,
        created_at=now,
        updated_at=now,
    )
    db.add(ticket)
    await record_audit(
        db,
        actor_user_id=actor.user_id,
        actor_email=actor.email,
        actor_role=actor.role.value,
        asset_id=payload.asset_id,
        point_id=None,
        action="CREATE_TICKET",
        priority_level=None,
        previous_value=None,
        new_value=None,
        reason=f"Created ticket {ticket.id}: {payload.title}",
    )
    await db.commit()

    return TicketDto(
        id=ticket.id,
        asset_id=ticket.asset_id,
        title=ticket.title,
        description=ticket.description,
        severity=ticket.severity,
        assignee=ticket.assignee,
        status=ticket.status,
        created_at=now.strftime("%I:%M %p").lstrip("0"),
        photo_attachment_ref=ticket.photo_attachment_ref,
    )


@router.post("/pm-logs", response_model=PmLogResponseDto)
async def submit_pm_log(
    payload: SubmitPmLogRequestDto,
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> PmLogResponseDto:
    """Persist a preventive maintenance checklist submission."""
    equip = await db.get(Equipment, payload.asset_id)
    if equip is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Asset '{payload.asset_id}' not found")

    try:
        signed_at = datetime.fromisoformat(payload.signed_at_iso.replace("Z", "+00:00"))
    except ValueError:
        signed_at = utcnow()

    log_id = f"PM-{uuid4().hex[:8].upper()}"
    pm = PmLog(
        id=log_id,
        checklist_id=payload.checklist_id,
        asset_id=payload.asset_id,
        chws_temp_c=payload.chws_temp_c,
        chwr_temp_c=payload.chwr_temp_c,
        approach_temp_c=payload.approach_temp_c,
        filter_delta_p_pa=payload.filter_delta_p_pa,
        checks=payload.checks,
        signed_by_role=actor.role.value,
        signed_by_user_id=actor.user_id,
        signed_at=signed_at,
    )
    db.add(pm)
    await record_audit(
        db,
        actor_user_id=actor.user_id,
        actor_email=actor.email,
        actor_role=actor.role.value,
        asset_id=payload.asset_id,
        point_id=None,
        action="SUBMIT_PM_LOG",
        priority_level=None,
        previous_value=None,
        new_value=None,
        reason=f"Submitted PM checklist {payload.checklist_id} ({log_id})",
    )
    await db.commit()

    return PmLogResponseDto(
        log_id=log_id,
        status="recorded",
        recorded_at=signed_at.isoformat(),
    )


@router.post("/attendance", response_model=AttendanceResponseDto)
async def log_attendance(
    payload: AttendanceRequestDto,
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> AttendanceResponseDto:
    """Record geofenced field technician shift check-in or check-out."""
    now = utcnow()
    entry = AttendanceLog(
        id=f"ATT-{uuid4().hex[:8].upper()}",
        user_id=actor.user_id,
        operator_role=actor.role.value,
        action=payload.action,
        geofence_label=payload.geofence_label,
        gps_accuracy_m=payload.gps_accuracy_m,
        recorded_at=now,
    )
    db.add(entry)
    await db.commit()
    return AttendanceResponseDto(
        id=entry.id,
        action=entry.action,
        operator_role=entry.operator_role,
        recorded_at=now.isoformat(),
    )


@router.get("/audit-logs", response_model=list[AuditLogDto])
async def list_audit_logs(
    limit: int = Query(default=50, ge=1, le=200),
    _actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> list[AuditLogDto]:
    """Return immutable control & CMMS audit trail entries (newest first)."""
    rows = (
        await db.execute(select(AuditLog).order_by(AuditLog.created_at.desc()).limit(limit))
    ).scalars().all()
    return [
        AuditLogDto(
            id=row.id,
            actor_email=row.actor_email,
            actor_role=row.actor_role,
            asset_id=row.asset_id,
            point_id=row.point_id,
            action=row.action,
            priority_level=row.priority_level,
            previous_value=row.previous_value,
            new_value=row.new_value,
            expires_at_iso=ensure_utc(row.expires_at).isoformat() if row.expires_at else None,
            reason=row.reason,
            created_at_iso=(ensure_utc(row.created_at) or utcnow()).isoformat(),
        )
        for row in rows
    ]


@router.get("/audit-logs/export")
async def export_audit_logs_report(
    format: str = Query(default="csv", pattern="^(csv|xlsx)$"),
    limit: int = Query(default=500, ge=1, le=2000),
    actor: AuthenticatedActor = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Export written Facility Compliance Audit Report + full audit trail in CSV or Excel (.xlsx)."""
    rows = (
        await db.execute(select(AuditLog).order_by(AuditLog.created_at.desc()).limit(limit))
    ).scalars().all()

    active_alarms = (
        await db.execute(select(func.count(Alarm.id)).where(Alarm.is_active.is_(True)))
    ).scalar() or 0
    unack_alarms = (
        await db.execute(
            select(func.count(Alarm.id)).where(Alarm.is_active.is_(True), Alarm.is_acknowledged.is_(False))
        )
    ).scalar() or 0
    pm_count = (await db.execute(select(func.count(PmLog.id)))).scalar() or 0
    wo_count = (await db.execute(select(func.count(WorkOrder.id)))).scalar() or 0
    eq_count = (await db.execute(select(func.count(Equipment.id)))).scalar() or 0

    now = utcnow()
    ctx = AuditReportContext(
        site_name="Virtual Multispecialty Hospital",
        generated_at=now,
        auditor_name=actor.full_name,
        auditor_email=actor.email,
        auditor_role=actor.role.value,
        active_alarm_count=int(active_alarms),
        unack_alarm_count=int(unack_alarms),
        pm_log_count=int(pm_count),
        work_order_count=int(wo_count),
        equipment_count=int(eq_count),
    )

    stamp = now.strftime("%Y%m%d_%H%M%S")
    if format == "xlsx":
        payload = render_audit_report_xlsx(ctx, rows)
        return Response(
            content=payload,
            media_type="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            headers={"Content-Disposition": f'attachment; filename="aetherbms_audit_report_{stamp}.xlsx"'},
        )

    payload = render_audit_report_csv(ctx, rows)
    return Response(
        content=payload,
        media_type="text/csv; charset=utf-8",
        headers={"Content-Disposition": f'attachment; filename="aetherbms_audit_report_{stamp}.csv"'},
    )
