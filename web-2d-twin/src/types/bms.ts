export interface TokenResponse {
  access_token: string;
  token_type: string;
  role: string;
  email: string;
  full_name: string;
}

export interface ChillerDto {
  id: string;
  name: string;
  state: string;
  chws_temp_c: number;
  chwr_temp_c: number;
  delta_t_c: number;
  flow_lps: number;
  power_kw: number;
  cooling_load_tr: number;
  efficiency_kw_per_tr: number;
  cop: number;
  load_percent: number;
  discharge_temp_c: number;
}

export interface PumpDto {
  id: string;
  name: string;
  state: string;
  vfd_percent: number;
  diff_pressure_kpa: number;
  power_kw: number;
  runtime_hours: number;
}

export interface HeatPumpDto {
  id: string;
  name: string;
  state: string;
  supply_temp_c: number;
  return_temp_c: number;
  power_kw: number;
  cop: number;
}

export interface AhuDto {
  id: string;
  name: string;
  state: string;
  supply_air_temp_c: number;
  return_air_temp_c: number;
  static_pressure_pa: number;
  fan_speed_percent: number;
  oa_damper_percent: number;
  cooling_valve_percent: number;
  filter_delta_p_pa: number;
}

export interface ClinicalZoneDto {
  id: string;
  boptest_zone_id: string;
  name: string;
  temp_c: number;
  rh_percent: number;
  pressure_pa: number;
  cooling_setpoint_c: number;
  vav_damper_percent: number;
  reheat_valve_percent: number;
}

export interface AlarmDto {
  id: string;
  asset_id: string;
  title: string;
  subsystem: string;
  measured_value: string;
  limit_value: string;
  priority: string;
  timestamp: string;
  is_root_cause: boolean;
  parent_alarm_id: string | null;
  is_acknowledged: boolean;
  acknowledged_by: string | null;
}

export interface TicketDto {
  id: string;
  asset_id: string;
  title: string;
  description: string;
  severity: string;
  assignee: string;
  status: string;
  created_at: string;
  photo_attachment_ref: string | null;
}

export interface BuildingSnapshotDto {
  site_name: string;
  floor_label: string;
  timestamp_epoch_ms: number;
  device_status: string;
  chiller: ChillerDto;
  primary_pump: PumpDto;
  heat_pump: HeatPumpDto;
  main_ahu: AhuDto;
  zones: ClinicalZoneDto[];
  alarms: AlarmDto[];
  work_orders: TicketDto[];
}

export interface TelemetryFrameDto {
  event_type: string;
  server_time_ms: number;
  snapshot: BuildingSnapshotDto;
}

export interface TrendSampleDto {
  timestamp_iso: string;
  value: number;
}

export interface PointTrendsResponseDto {
  point_id: string;
  unit: string;
  range: string;
  samples: TrendSampleDto[];
}

export interface PrioritySlotDto {
  level: number;
  name: string;
  value: number | null;
  is_locked_safety: boolean;
  expires_at_iso: string | null;
}

export interface PointDetailDto {
  id: string;
  equip_id: string;
  label: string;
  source_tag: string;
  unit: string;
  min_val: number;
  max_val: number;
  step_val: number;
  is_writable: boolean;
  cur_val: number;
  cur_status: string;
  active_priority: number;
  relinquish_default: number;
  p8_expires_at_iso: string | null;
  priority_array: PrioritySlotDto[];
}

export interface AuditLogDto {
  id: string;
  actor_email: string;
  actor_role: string;
  asset_id: string;
  point_id: string | null;
  action: string;
  priority_level: number | null;
  previous_value: number | null;
  new_value: number | null;
  expires_at_iso: string | null;
  reason: string;
  created_at_iso: string;
}

export interface CommandAckResponseDto {
  status: string;
  message: string;
  active_priority: number | null;
}

export interface DemoUserOption {
  label: string;
  role: "engineer" | "facility_admin" | "super_admin" | "mechanic";
  email: string;
  canControl: boolean;
}

export interface FloorSummaryDto {
  code: string;
  name: string;
  sort_order: number;
  floor_type: string;
  zone_count: number;
  equipment_count: number;
  active_alarm_count: number;
  power_kw: number;
  ikw_per_tr: number;
  avg_temp_c: number;
}

export interface EquipmentSummaryDto {
  id: string;
  floor_code: string;
  space_id: string | null;
  name: string;
  brick_class: string;
  subsystem: string;
  status: string;
  has_manual_p8: boolean;
  key_metrics: Record<string, number>;
}

export interface FloorSnapshotDto {
  floor: FloorSummaryDto;
  site_name: string;
  timestamp_epoch_ms: number;
  device_status: string;
  zones: ClinicalZoneDto[];
  equipment: EquipmentSummaryDto[];
  points: PointDetailDto[];
  alarms: AlarmDto[];
}
