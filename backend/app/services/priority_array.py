"""BACnet 16-level priority arbitration, RBAC enforcement, auto-relinquish, and immutable audit logging."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from typing import Any, Awaitable, Callable
from uuid import uuid4

from fastapi import HTTPException, status
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import AuthenticatedActor
from app.db.models import AuditLog, Equipment, Point, UserRole, ensure_utc, utcnow
from app.db.seed import PRIORITY_SLOT_NAMES

ALLOWED_OVERRIDE_ROLES = {UserRole.ENGINEER, UserRole.ADMIN, UserRole.SUPER_ADMIN}
MAX_OVERRIDE_MINUTES = 240

CommandPublisher = Callable[[dict[str, Any]], Awaitable[None]]


def resolve_priority_array(
    array_16: list[dict[str, Any] | float | None],
    relinquish_default: float,
) -> tuple[int, float]:
    """Resolve winning BACnet priority slot (1..16) or fallback level 17 (relinquish_default)."""
    if not array_16:
        return 17, float(relinquish_default)

    # Support either a flat 16-item list of float|None or list of slot dicts {level, value}
    if all(item is None or isinstance(item, (int, float)) for item in array_16):
        for idx, val in enumerate(array_16, start=1):
            if val is not None:
                return idx, float(val)
        return 17, float(relinquish_default)

    sorted_slots = sorted(
        (item for item in array_16 if isinstance(item, dict)),
        key=lambda s: int(s.get("level", 17)),
    )
    for slot in sorted_slots:
        val = slot.get("value")
        if val is not None:
            return int(slot["level"]), float(val)
    return 17, float(relinquish_default)


def _normalize_slots(raw_slots: list[dict[str, Any]]) -> list[dict[str, Any]]:
    by_level = {int(s["level"]): dict(s) for s in raw_slots if isinstance(s, dict) and "level" in s}
    normalized: list[dict[str, Any]] = []
    for level in range(1, 17):
        existing = by_level.get(level)
        if existing is not None:
            normalized.append(
                {
                    "level": level,
                    "name": existing.get("name", PRIORITY_SLOT_NAMES[level]),
                    "value": existing.get("value"),
                    "source_note": existing.get("source_note", ""),
                }
            )
        else:
            normalized.append(
                {
                    "level": level,
                    "name": PRIORITY_SLOT_NAMES[level],
                    "value": None,
                    "source_note": "",
                }
            )
    return normalized


async def record_audit(
    db: AsyncSession,
    *,
    actor_user_id: str | None,
    actor_email: str,
    actor_role: str,
    asset_id: str,
    point_id: str | None,
    action: str,
    priority_level: int | None,
    previous_value: float | None,
    new_value: float | None,
    expires_at: datetime | None = None,
    reason: str = "",
) -> AuditLog:
    """Append an immutable audit_logs row."""
    entry = AuditLog(
        id=f"AUD-{uuid4().hex[:12].upper()}",
        actor_user_id=actor_user_id,
        actor_email=actor_email,
        actor_role=actor_role,
        asset_id=asset_id,
        point_id=point_id,
        action=action,
        priority_level=priority_level,
        previous_value=previous_value,
        new_value=new_value,
        expires_at=expires_at,
        reason=reason,
        created_at=utcnow(),
    )
    db.add(entry)
    return entry


async def apply_priority_override(
    db: AsyncSession,
    *,
    point_id: str,
    actor: AuthenticatedActor,
    priority_level: int,
    target_value: float,
    auto_relinquish_minutes: int | None,
    pin_verified: bool,
    publish_command: CommandPublisher | None = None,
) -> tuple[Point, str]:
    """Validate RBAC + safety rules, write Priority 8 override, audit, and publish MQTT command."""
    point = await db.get(Point, point_id)
    if point is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Point '{point_id}' not found")

    if priority_level < 7 or priority_level > 16:
        await record_audit(
            db,
            actor_user_id=actor.user_id,
            actor_email=actor.email,
            actor_role=actor.role.value,
            asset_id=point.equip_id,
            point_id=point.id,
            action="REJECTED_PRIORITY_WRITE",
            priority_level=priority_level,
            previous_value=point.cur_val,
            new_value=target_value,
            reason=f"Priority {priority_level} is strictly read-only / invalid",
        )
        await db.commit()
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail=f"Priorities 1-6 are strictly read-only (requested priority {priority_level})",
        )

    if actor.role not in ALLOWED_OVERRIDE_ROLES:
        await record_audit(
            db,
            actor_user_id=actor.user_id,
            actor_email=actor.email,
            actor_role=actor.role.value,
            asset_id=point.equip_id,
            point_id=point.id,
            action="REJECTED_RBAC_OVERRIDE",
            priority_level=priority_level,
            previous_value=point.cur_val,
            new_value=target_value,
            reason=f"Role '{actor.role.value}' is read-only for equipment actuation",
        )
        await db.commit()
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail=f"Role '{actor.role.value}' cannot issue manual overrides",
        )

    if priority_level != 8 and actor.role != UserRole.SUPER_ADMIN:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Manual operator overrides must target Priority 8",
        )

    if not point.is_writable:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Point '{point_id}' is read-only telemetry",
        )

    if not pin_verified:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="PIN or biometric verification is required for Priority 8 override",
        )

    if priority_level == 8:
        if auto_relinquish_minutes is None or auto_relinquish_minutes < 1 or auto_relinquish_minutes > MAX_OVERRIDE_MINUTES:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail=f"auto_relinquish_minutes is required (1..{MAX_OVERRIDE_MINUTES} minutes) for Priority 8 overrides",
            )

    if target_value < point.min_val or target_value > point.max_val:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail=f"target_value {target_value} outside bounds [{point.min_val}, {point.max_val}]",
        )

    slots = _normalize_slots(point.priority_array)
    blocking_slot = next((s for s in slots if 1 <= int(s["level"]) <= 6 and s["value"] is not None), None)
    if blocking_slot is not None:
        await record_audit(
            db,
            actor_user_id=actor.user_id,
            actor_email=actor.email,
            actor_role=actor.role.value,
            asset_id=point.equip_id,
            point_id=point.id,
            action="BLOCKED_BY_SAFETY_PRIORITY",
            priority_level=priority_level,
            previous_value=point.cur_val,
            new_value=target_value,
            reason=f"Blocked by Priority {blocking_slot['level']} ({blocking_slot['name']})",
        )
        await db.commit()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=f"Control locked by Priority {blocking_slot['level']} ({blocking_slot['name']})",
        )

    now = utcnow()
    expires_at = (
        now + timedelta(minutes=auto_relinquish_minutes)
        if priority_level == 8 and auto_relinquish_minutes is not None
        else None
    )

    prev_value = point.cur_val
    for slot in slots:
        if int(slot["level"]) == priority_level:
            slot["value"] = float(target_value)
            slot["source_note"] = f"Manual Override ({actor.role.value})"
            break

    winning_slot, resolved_value = resolve_priority_array(slots, point.relinquish_default)
    point.priority_array = slots
    point.active_priority = winning_slot
    point.cur_val = resolved_value
    if priority_level == 8:
        point.p8_expires_at = expires_at
    point.updated_at = now

    equip = await db.get(Equipment, point.equip_id)
    if equip is not None and winning_slot == 8:
        equip.status = "Manual P8"

    await record_audit(
        db,
        actor_user_id=actor.user_id,
        actor_email=actor.email,
        actor_role=actor.role.value,
        asset_id=point.equip_id,
        point_id=point.id,
        action=f"OVERRIDE_P{priority_level}",
        priority_level=priority_level,
        previous_value=prev_value,
        new_value=resolved_value,
        expires_at=expires_at,
        reason=f"Override {point.id} -> {resolved_value} {point.unit} (P{priority_level})",
    )
    await db.commit()
    await db.refresh(point)

    if publish_command is not None:
        await publish_command(
            {
                "point_id": point.id,
                "source_tag": point.source_tag,
                "asset_id": point.equip_id,
                "priority_level": priority_level,
                "activate": 1,
                "value": resolved_value,
                "unit": point.unit,
                "expires_at": expires_at.isoformat() if expires_at else None,
            }
        )

    return point, f"Priority {priority_level} override applied ({resolved_value} {point.unit})"


async def relinquish_priority_slot(
    db: AsyncSession,
    *,
    point_id: str,
    actor: AuthenticatedActor | None,
    priority_level: int = 8,
    is_auto: bool = False,
    publish_command: CommandPublisher | None = None,
) -> tuple[Point, str]:
    """Write NULL to the specified priority slot (>=7), recompute active value, and audit."""
    point = await db.get(Point, point_id)
    if point is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Point '{point_id}' not found")

    if priority_level < 7 or priority_level > 16:
        if actor is not None:
            await record_audit(
                db,
                actor_user_id=actor.user_id,
                actor_email=actor.email,
                actor_role=actor.role.value,
                asset_id=point.equip_id,
                point_id=point.id,
                action="REJECTED_PRIORITY_RELINQUISH",
                priority_level=priority_level,
                previous_value=point.cur_val,
                new_value=None,
                reason=f"Cannot relinquish read-only safety priority {priority_level}",
            )
            await db.commit()
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail=f"Priorities 1-6 are strictly read-only (cannot relinquish priority {priority_level})",
        )

    if not is_auto:
        if actor is None or actor.role not in ALLOWED_OVERRIDE_ROLES:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="Only engineers or administrators may relinquish Priority 8 overrides",
            )

    now = utcnow()
    prev_value = point.cur_val
    slots = _normalize_slots(point.priority_array)
    for slot in slots:
        if int(slot["level"]) == priority_level:
            slot["value"] = None
            slot["source_note"] = ""
            break

    winning_slot, resolved_value = resolve_priority_array(slots, point.relinquish_default)
    point.priority_array = slots
    point.active_priority = winning_slot
    point.cur_val = resolved_value
    if priority_level == 8:
        point.p8_expires_at = None
    point.updated_at = now

    equip = await db.get(Equipment, point.equip_id)
    if equip is not None and winning_slot != 8 and equip.status == "Manual P8":
        equip.status = "Running"

    actor_user_id = "system-expiry-sweeper" if is_auto else actor.user_id
    actor_email = "system@aetherbms.local" if is_auto else actor.email
    actor_role = "system" if is_auto else actor.role.value
    action_name = f"AUTO_RELINQUISH_P{priority_level}" if is_auto else f"RELINQUISH_P{priority_level}"

    await record_audit(
        db,
        actor_user_id=actor_user_id,
        actor_email=actor_email,
        actor_role=actor_role,
        asset_id=point.equip_id,
        point_id=point.id,
        action=action_name,
        priority_level=priority_level,
        previous_value=prev_value,
        new_value=resolved_value,
        reason=f"Relinquished P{priority_level} (NULL); active control restored to P{winning_slot} ({resolved_value} {point.unit})",
    )
    await db.commit()
    await db.refresh(point)

    if publish_command is not None:
        await publish_command(
            {
                "point_id": point.id,
                "source_tag": point.source_tag,
                "asset_id": point.equip_id,
                "priority_level": priority_level,
                "activate": 0,
                "value": resolved_value,
                "unit": point.unit,
                "expires_at": None,
            }
        )

    return point, f"Relinquished P{priority_level}; restored P{winning_slot} ({resolved_value} {point.unit})"


async def sweep_expired_overrides(
    db: AsyncSession,
    *,
    now: datetime | None = None,
    publish_command: CommandPublisher | None = None,
) -> list[str]:
    """Auto-relinquish all points whose Priority 8 override has reached expires_at <= now."""
    current_time = now or utcnow()
    result = await db.execute(select(Point).where(Point.p8_expires_at.is_not(None)))
    candidates = result.scalars().all()
    relinquished_ids: list[str] = []

    for point in candidates:
        exp = ensure_utc(point.p8_expires_at)
        if exp is not None and exp <= current_time:
            await relinquish_priority_slot(
                db,
                point_id=point.id,
                actor=None,
                priority_level=8,
                is_auto=True,
                publish_command=publish_command,
            )
            relinquished_ids.append(point.id)

    return relinquished_ids
