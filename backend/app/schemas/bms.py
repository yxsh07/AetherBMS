"""Pydantic v2 DTOs matching mobile-android/network/BmsNetworkModels.kt and backend auth/audit routes."""

from __future__ import annotations

from pydantic import BaseModel, Field


class LoginRequest(BaseModel):
    email: str
    password: str


class TokenResponse(BaseModel):
    access_token: str
    token_type: str = "bearer"
    role: str
    email: str
    full_name: str


class UserMeResponse(BaseModel):
    user_id: str
    email: str
    full_name: str
    role: str
    site_scope: str


class ChillerDto(BaseModel):
    id: str
    name: str
    state: str
    chws_temp_c: float
    chwr_temp_c: float
    delta_t_c: float
    flow_lps: float
    power_kw: float
    cooling_load_tr: float
    efficiency_kw_per_tr: float
    cop: float
    load_percent: int
    discharge_temp_c: float


class PumpDto(BaseModel):
    id: str
    name: str
    state: str
    vfd_percent: int
    diff_pressure_kpa: float
    power_kw: float
    runtime_hours: float


class HeatPumpDto(BaseModel):
    id: str
    name: str
    state: str
    supply_temp_c: float
    return_temp_c: float
    power_kw: float
    cop: float


class AhuDto(BaseModel):
    id: str
    name: str
    state: str
    supply_air_temp_c: float
    return_air_temp_c: float
    static_pressure_pa: int
    fan_speed_percent: int
    oa_damper_percent: int
    cooling_valve_percent: int
    filter_delta_p_pa: int


class ClinicalZoneDto(BaseModel):
    id: str
    boptest_zone_id: str
    name: str
    temp_c: float
    rh_percent: int
    pressure_pa: float
    cooling_setpoint_c: float
    vav_damper_percent: int
    reheat_valve_percent: int


class AlarmDto(BaseModel):
    id: str
    asset_id: str
    title: str
    subsystem: str
    measured_value: str
    limit_value: str
    priority: str
    timestamp: str
    is_root_cause: bool
    parent_alarm_id: str | None = None
    is_acknowledged: bool = False
    acknowledged_by: str | None = None


class TicketDto(BaseModel):
    id: str
    asset_id: str
    title: str
    description: str
    severity: str
    assignee: str
    status: str
    created_at: str
    photo_attachment_ref: str | None = None


class BuildingSnapshotDto(BaseModel):
    site_name: str
    floor_label: str
    timestamp_epoch_ms: int
    device_status: str = "LIVE"
    chiller: ChillerDto
    primary_pump: PumpDto
    heat_pump: HeatPumpDto
    main_ahu: AhuDto
    zones: list[ClinicalZoneDto]
    alarms: list[AlarmDto]
    work_orders: list[TicketDto] = Field(default_factory=list)


class TrendSampleDto(BaseModel):
    timestamp_iso: str
    value: float


class PointTrendsResponseDto(BaseModel):
    point_id: str
    unit: str
    range: str = "24h"
    samples: list[TrendSampleDto]


class PointOverrideRequestDto(BaseModel):
    asset_id: str
    priority_level: int = 8
    target_value: float
    auto_relinquish_minutes: int | None = None
    operator_role: str | None = None
    pin_verified: bool = True


class PointRelinquishRequestDto(BaseModel):
    asset_id: str
    priority_level: int = 8
    operator_role: str | None = None


class AlarmAckRequestDto(BaseModel):
    operator_role: str | None = None
    acknowledged_at_iso: str
    note: str | None = None


class CreateTicketRequestDto(BaseModel):
    asset_id: str
    title: str
    description: str
    severity: str
    created_by_role: str | None = None
    photo_attachment_ref: str | None = None
    linked_alarm_id: str | None = None


class SubmitPmLogRequestDto(BaseModel):
    checklist_id: str
    asset_id: str
    chws_temp_c: float
    chwr_temp_c: float
    approach_temp_c: float
    filter_delta_p_pa: int
    checks: dict[str, bool]
    signed_by_role: str | None = None
    signed_at_iso: str


class PmLogResponseDto(BaseModel):
    log_id: str
    status: str
    recorded_at: str


class AttendanceRequestDto(BaseModel):
    action: str  # check_in / check_out
    geofence_label: str = "On-Site: Virtual Hospital Plant Room"
    gps_accuracy_m: int = 8


class AttendanceResponseDto(BaseModel):
    id: str
    action: str
    operator_role: str
    recorded_at: str


class CommandAckResponseDto(BaseModel):
    status: str
    message: str
    active_priority: int | None = None


class TelemetryFrameDto(BaseModel):
    event_type: str = "snapshot_delta"
    server_time_ms: int
    snapshot: BuildingSnapshotDto


class AuditLogDto(BaseModel):
    id: str
    actor_email: str
    actor_role: str
    asset_id: str
    point_id: str | None = None
    action: str
    priority_level: int | None = None
    previous_value: float | None = None
    new_value: float | None = None
    expires_at_iso: str | None = None
    reason: str
    created_at_iso: str


class PrioritySlotDto(BaseModel):
    level: int
    name: str
    value: float | None = None
    is_locked_safety: bool = False
    expires_at_iso: str | None = None


class PointDetailDto(BaseModel):
    id: str
    equip_id: str
    label: str
    source_tag: str
    unit: str
    min_val: float
    max_val: float
    step_val: float
    is_writable: bool
    cur_val: float
    cur_status: str
    active_priority: int
    relinquish_default: float
    p8_expires_at_iso: str | None = None
    priority_array: list[PrioritySlotDto] = Field(default_factory=list)


class FloorSummaryDto(BaseModel):
    code: str
    name: str
    sort_order: int
    floor_type: str
    zone_count: int
    equipment_count: int
    active_alarm_count: int
    power_kw: float
    ikw_per_tr: float
    avg_temp_c: float


class EquipmentSummaryDto(BaseModel):
    id: str
    floor_code: str
    space_id: str | None = None
    name: str
    brick_class: str
    subsystem: str
    status: str
    has_manual_p8: bool = False
    key_metrics: dict[str, float] = Field(default_factory=dict)


class FloorSnapshotDto(BaseModel):
    floor: FloorSummaryDto
    site_name: str
    timestamp_epoch_ms: int
    device_status: str = "LIVE"
    zones: list[ClinicalZoneDto] = Field(default_factory=list)
    equipment: list[EquipmentSummaryDto] = Field(default_factory=list)
    points: list[PointDetailDto] = Field(default_factory=list)
    alarms: list[AlarmDto] = Field(default_factory=list)
