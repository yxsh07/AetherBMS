"""SQLAlchemy 2.x async ORM models for AetherBMS (PostgreSQL 16 + TimescaleDB)."""

from __future__ import annotations

from datetime import datetime, timezone
from enum import Enum
from typing import Any

from sqlalchemy import (
    JSON,
    Boolean,
    DateTime,
    Double,
    ForeignKey,
    Index,
    Integer,
    String,
    Text,
    UniqueConstraint,
)
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship


def utcnow() -> datetime:
    """Return timezone-aware UTC timestamp."""
    return datetime.now(timezone.utc)


def ensure_utc(dt: datetime | None) -> datetime | None:
    """Normalize naive timestamps returned by SQLite test drivers to UTC."""
    if dt is None:
        return None
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


JSONBCompat = JSON().with_variant(JSONB(), "postgresql")


class UserRole(str, Enum):
    MECHANIC = "mechanic"
    ENGINEER = "engineer"
    ADMIN = "admin"
    SUPER_ADMIN = "super_admin"


class Base(DeclarativeBase):
    """Declarative base for all AetherBMS ORM models."""


class User(Base):
    __tablename__ = "users"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    email: Mapped[str] = mapped_column(String(255), unique=True, nullable=False, index=True)
    full_name: Mapped[str] = mapped_column(String(128), nullable=False)
    password_hash: Mapped[str] = mapped_column(String(255), nullable=False)
    pin_hash: Mapped[str] = mapped_column(String(255), nullable=False)
    role: Mapped[str] = mapped_column(String(32), nullable=False, default=UserRole.MECHANIC.value)
    site_scope: Mapped[str] = mapped_column(String(64), nullable=False, default="hospital01")
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)


class Site(Base):
    __tablename__ = "sites"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    name: Mapped[str] = mapped_column(String(255), nullable=False)
    floor_label: Mapped[str] = mapped_column(String(128), nullable=False)
    timezone_name: Mapped[str] = mapped_column("timezone", String(64), nullable=False, default="Asia/Kolkata")
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)

    floors: Mapped[list[Floor]] = relationship(back_populates="site", cascade="all, delete-orphan")
    spaces: Mapped[list[Space]] = relationship(back_populates="site", cascade="all, delete-orphan")
    equipment_items: Mapped[list[Equipment]] = relationship(back_populates="site", cascade="all, delete-orphan")


class Floor(Base):
    __tablename__ = "floors"

    code: Mapped[str] = mapped_column(String(16), primary_key=True)  # PLANT, B2, B1, GF, 1F..11F
    site_id: Mapped[str] = mapped_column(ForeignKey("sites.id", ondelete="CASCADE"), nullable=False, index=True)
    sort_order: Mapped[int] = mapped_column(Integer, nullable=False, default=1)
    name: Mapped[str] = mapped_column(String(128), nullable=False)
    floor_type: Mapped[str] = mapped_column(String(32), nullable=False, default="clinical")
    power_kw_point_id: Mapped[str | None] = mapped_column(String(64), nullable=True)
    ikw_per_tr_point_id: Mapped[str | None] = mapped_column(String(64), nullable=True)
    design_load_kw: Mapped[float] = mapped_column(Double, nullable=False, default=50.0)

    site: Mapped[Site] = relationship(back_populates="floors")


class Space(Base):
    __tablename__ = "spaces"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    site_id: Mapped[str] = mapped_column(ForeignKey("sites.id", ondelete="CASCADE"), nullable=False, index=True)
    floor_code: Mapped[str] = mapped_column(
        ForeignKey("floors.code", ondelete="CASCADE"), nullable=False, default="1F", index=True
    )
    boptest_zone_id: Mapped[str] = mapped_column(String(64), nullable=False)
    code: Mapped[str] = mapped_column(String(64), nullable=False)
    name: Mapped[str] = mapped_column(String(128), nullable=False)
    clinical_class: Mapped[str] = mapped_column(String(64), nullable=False)
    ashrae_standard: Mapped[str] = mapped_column(String(255), nullable=False)
    temp_min: Mapped[float] = mapped_column(Double, nullable=False)
    temp_max: Mapped[float] = mapped_column(Double, nullable=False)
    rh_min: Mapped[float] = mapped_column(Double, nullable=False)
    rh_max: Mapped[float] = mapped_column(Double, nullable=False)
    min_ach: Mapped[float] = mapped_column(Double, nullable=False)
    target_pressure_pa: Mapped[float] = mapped_column(Double, nullable=False, default=0.0)
    metadata_json: Mapped[dict[str, Any]] = mapped_column(JSONBCompat, nullable=False, default=dict)

    site: Mapped[Site] = relationship(back_populates="spaces")
    equipment_items: Mapped[list[Equipment]] = relationship(back_populates="space")


class Equipment(Base):
    __tablename__ = "equipment"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    site_id: Mapped[str] = mapped_column(ForeignKey("sites.id", ondelete="CASCADE"), nullable=False, index=True)
    floor_code: Mapped[str] = mapped_column(
        ForeignKey("floors.code", ondelete="CASCADE"), nullable=False, default="1F", index=True
    )
    space_id: Mapped[str | None] = mapped_column(ForeignKey("spaces.id", ondelete="SET NULL"), nullable=True, index=True)
    name: Mapped[str] = mapped_column(String(128), nullable=False)
    brick_class: Mapped[str] = mapped_column(String(128), nullable=False)
    subsystem: Mapped[str] = mapped_column(String(64), nullable=False, default="hvac")
    haystack_tags: Mapped[list[str]] = mapped_column(JSONBCompat, nullable=False, default=list)
    metadata_json: Mapped[dict[str, Any]] = mapped_column(JSONBCompat, nullable=False, default=dict)
    floor_x: Mapped[float] = mapped_column(Double, nullable=False, default=0.0)
    floor_y: Mapped[float] = mapped_column(Double, nullable=False, default=0.0)
    qr_code: Mapped[str] = mapped_column(String(128), nullable=False, unique=True)
    status: Mapped[str] = mapped_column(String(32), nullable=False, default="Running")
    rated_cop: Mapped[float] = mapped_column(Double, nullable=False, default=3.2)

    site: Mapped[Site] = relationship(back_populates="equipment_items")
    space: Mapped[Space | None] = relationship(back_populates="equipment_items")
    points: Mapped[list[Point]] = relationship(back_populates="equipment", cascade="all, delete-orphan")


class EquipmentEdge(Base):
    __tablename__ = "equipment_edges"
    __table_args__ = (
        UniqueConstraint("parent_equip_id", "child_equip_id", "relation", name="uq_equipment_edge"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    parent_equip_id: Mapped[str] = mapped_column(
        ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False, index=True
    )
    child_equip_id: Mapped[str] = mapped_column(
        ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False, index=True
    )
    relation: Mapped[str] = mapped_column(String(32), nullable=False, default="feeds")


class Point(Base):
    __tablename__ = "points"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    equip_id: Mapped[str] = mapped_column(ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False, index=True)
    floor_code: Mapped[str] = mapped_column(String(16), nullable=False, default="1F", index=True)
    category: Mapped[str] = mapped_column(String(64), nullable=False, default="telemetry")
    label: Mapped[str] = mapped_column(String(128), nullable=False)
    source_tag: Mapped[str] = mapped_column(String(128), nullable=False, unique=True)
    unit: Mapped[str] = mapped_column(String(32), nullable=False)
    min_val: Mapped[float] = mapped_column(Double, nullable=False, default=0.0)
    max_val: Mapped[float] = mapped_column(Double, nullable=False, default=100.0)
    step_val: Mapped[float] = mapped_column(Double, nullable=False, default=0.5)
    is_writable: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    priority_array: Mapped[list[dict[str, Any]]] = mapped_column(JSONBCompat, nullable=False, default=list)
    relinquish_default: Mapped[float] = mapped_column(Double, nullable=False, default=0.0)
    active_priority: Mapped[int] = mapped_column(Integer, nullable=False, default=17)
    p8_expires_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True, index=True)
    cur_val: Mapped[float] = mapped_column(Double, nullable=False, default=0.0)
    cur_status: Mapped[str] = mapped_column(String(32), nullable=False, default="LIVE")
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)

    equipment: Mapped[Equipment] = relationship(back_populates="points")


class Alarm(Base):
    __tablename__ = "alarms"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    equip_id: Mapped[str] = mapped_column(ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False, index=True)
    point_id: Mapped[str | None] = mapped_column(ForeignKey("points.id", ondelete="SET NULL"), nullable=True)
    priority: Mapped[str] = mapped_column(String(8), nullable=False)  # P1, P2, P3, P4
    title: Mapped[str] = mapped_column(String(255), nullable=False)
    subsystem: Mapped[str] = mapped_column(String(128), nullable=False)
    measured_value: Mapped[str] = mapped_column(String(64), nullable=False)
    limit_value: Mapped[str] = mapped_column(String(64), nullable=False)
    root_cause_alarm_id: Mapped[str | None] = mapped_column(
        ForeignKey("alarms.id", ondelete="SET NULL"), nullable=True, index=True
    )
    suppressed: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    is_acknowledged: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    acknowledged_by: Mapped[str | None] = mapped_column(String(128), nullable=True)
    acknowledged_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)
    resolved_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class WorkOrder(Base):
    __tablename__ = "work_orders"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    asset_id: Mapped[str] = mapped_column(ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False, index=True)
    linked_alarm_id: Mapped[str | None] = mapped_column(
        ForeignKey("alarms.id", ondelete="SET NULL"), nullable=True
    )
    title: Mapped[str] = mapped_column(String(255), nullable=False)
    description: Mapped[str] = mapped_column(Text, nullable=False)
    severity: Mapped[str] = mapped_column(String(32), nullable=False)
    assignee: Mapped[str] = mapped_column(String(128), nullable=False, default="Unassigned")
    status: Mapped[str] = mapped_column(String(32), nullable=False, default="Open")
    created_by_role: Mapped[str] = mapped_column(String(64), nullable=False)
    photo_attachment_ref: Mapped[str | None] = mapped_column(String(255), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)


class PmLog(Base):
    __tablename__ = "pm_logs"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    checklist_id: Mapped[str] = mapped_column(String(64), nullable=False)
    asset_id: Mapped[str] = mapped_column(ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False, index=True)
    chws_temp_c: Mapped[float] = mapped_column(Double, nullable=False)
    chwr_temp_c: Mapped[float] = mapped_column(Double, nullable=False)
    approach_temp_c: Mapped[float] = mapped_column(Double, nullable=False)
    filter_delta_p_pa: Mapped[int] = mapped_column(Integer, nullable=False)
    checks: Mapped[dict[str, bool]] = mapped_column(JSONBCompat, nullable=False, default=dict)
    signed_by_role: Mapped[str] = mapped_column(String(64), nullable=False)
    signed_by_user_id: Mapped[str | None] = mapped_column(
        ForeignKey("users.id", ondelete="SET NULL"), nullable=True
    )
    signed_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)


class AttendanceLog(Base):
    __tablename__ = "attendance_logs"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    user_id: Mapped[str | None] = mapped_column(ForeignKey("users.id", ondelete="SET NULL"), nullable=True)
    operator_role: Mapped[str] = mapped_column(String(64), nullable=False)
    action: Mapped[str] = mapped_column(String(32), nullable=False)  # check_in / check_out
    geofence_label: Mapped[str] = mapped_column(String(255), nullable=False)
    gps_accuracy_m: Mapped[int] = mapped_column(Integer, nullable=False, default=8)
    recorded_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow)


class AuditLog(Base):
    __tablename__ = "audit_logs"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    actor_user_id: Mapped[str | None] = mapped_column(String(64), nullable=True)
    actor_email: Mapped[str] = mapped_column(String(255), nullable=False)
    actor_role: Mapped[str] = mapped_column(String(64), nullable=False)
    asset_id: Mapped[str] = mapped_column(String(64), nullable=False, index=True)
    point_id: Mapped[str | None] = mapped_column(String(64), nullable=True, index=True)
    action: Mapped[str] = mapped_column(String(64), nullable=False)
    priority_level: Mapped[int | None] = mapped_column(Integer, nullable=True)
    previous_value: Mapped[float | None] = mapped_column(Double, nullable=True)
    new_value: Mapped[float | None] = mapped_column(Double, nullable=True)
    expires_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    reason: Mapped[str] = mapped_column(Text, nullable=False, default="")
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=utcnow, index=True)


class Telemetry(Base):
    __tablename__ = "telemetry"
    __table_args__ = (Index("ix_telemetry_point_time", "point_id", "time"),)

    time: Mapped[datetime] = mapped_column(DateTime(timezone=True), primary_key=True)
    point_id: Mapped[str] = mapped_column(String(64), primary_key=True)
    value: Mapped[float] = mapped_column(Double, nullable=False)
    quality: Mapped[str] = mapped_column(String(32), nullable=False, default="ok")
