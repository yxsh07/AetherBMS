package com.example.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Antigravity-ready Kotlin @Serializable REST & WebSocket DTOs matching the
 * FastAPI + TimescaleDB + BOPTEST backend specification.
 */
@Serializable
data class LoginRequestDto(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String
)

@Serializable
data class TokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("token_type") val tokenType: String = "bearer",
    @SerialName("role") val role: String,
    @SerialName("email") val email: String,
    @SerialName("full_name") val fullName: String
)

@Serializable
data class BuildingSnapshotDto(
    @SerialName("site_name") val siteName: String,
    @SerialName("floor_label") val floorLabel: String,
    @SerialName("timestamp_epoch_ms") val timestampEpochMs: Long,
    @SerialName("device_status") val deviceStatus: String = "LIVE",
    @SerialName("chiller") val chiller: ChillerDto,
    @SerialName("primary_pump") val primaryPump: PumpDto,
    @SerialName("heat_pump") val heatPump: HeatPumpDto,
    @SerialName("main_ahu") val mainAhu: AhuDto,
    @SerialName("zones") val zones: List<ClinicalZoneDto>,
    @SerialName("alarms") val alarms: List<AlarmDto>,
    @SerialName("work_orders") val workOrders: List<TicketDto> = emptyList()
)

@Serializable
data class ChillerDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("state") val state: String,
    @SerialName("chws_temp_c") val chwsTempC: Double,
    @SerialName("chwr_temp_c") val chwrTempC: Double,
    @SerialName("delta_t_c") val deltaTC: Double,
    @SerialName("flow_lps") val flowLps: Double,
    @SerialName("power_kw") val powerKw: Double,
    @SerialName("cooling_load_tr") val coolingLoadTr: Double,
    @SerialName("efficiency_kw_per_tr") val efficiencyKwPerTr: Double,
    @SerialName("cop") val cop: Double,
    @SerialName("load_percent") val loadPercent: Int,
    @SerialName("discharge_temp_c") val dischargeTempC: Double
)

@Serializable
data class PumpDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("state") val state: String,
    @SerialName("vfd_percent") val vfdPercent: Int,
    @SerialName("diff_pressure_kpa") val diffPressureKpa: Double,
    @SerialName("power_kw") val powerKw: Double,
    @SerialName("runtime_hours") val runtimeHours: Double
)

@Serializable
data class HeatPumpDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("state") val state: String,
    @SerialName("supply_temp_c") val supplyTempC: Double,
    @SerialName("return_temp_c") val returnTempC: Double,
    @SerialName("power_kw") val powerKw: Double,
    @SerialName("cop") val cop: Double
)

@Serializable
data class AhuDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("state") val state: String,
    @SerialName("supply_air_temp_c") val supplyAirTempC: Double,
    @SerialName("return_air_temp_c") val returnAirTempC: Double,
    @SerialName("static_pressure_pa") val staticPressurePa: Int,
    @SerialName("fan_speed_percent") val fanSpeedPercent: Int,
    @SerialName("oa_damper_percent") val oaDamperPercent: Int,
    @SerialName("cooling_valve_percent") val coolingValvePercent: Int,
    @SerialName("filter_delta_p_pa") val filterDeltaPPa: Int
)

@Serializable
data class ClinicalZoneDto(
    @SerialName("id") val id: String,
    @SerialName("boptest_zone_id") val boptestZoneId: String,
    @SerialName("name") val name: String,
    @SerialName("temp_c") val tempC: Double,
    @SerialName("rh_percent") val rhPercent: Int,
    @SerialName("pressure_pa") val pressurePa: Double,
    @SerialName("cooling_setpoint_c") val coolingSetpointC: Double,
    @SerialName("vav_damper_percent") val vavDamperPercent: Int,
    @SerialName("reheat_valve_percent") val reheatValvePercent: Int
)

@Serializable
data class AlarmDto(
    @SerialName("id") val id: String,
    @SerialName("asset_id") val assetId: String,
    @SerialName("title") val title: String,
    @SerialName("subsystem") val subsystem: String,
    @SerialName("measured_value") val measuredValue: String,
    @SerialName("limit_value") val limitValue: String,
    @SerialName("priority") val priority: String,
    @SerialName("timestamp") val timestamp: String,
    @SerialName("is_root_cause") val isRootCause: Boolean,
    @SerialName("parent_alarm_id") val parentAlarmId: String? = null,
    @SerialName("is_acknowledged") val isAcknowledged: Boolean = false,
    @SerialName("acknowledged_by") val acknowledgedBy: String? = null
)

// GET /api/v1/points/{id}/trends
@Serializable
data class PointTrendsResponseDto(
    @SerialName("point_id") val pointId: String,
    @SerialName("unit") val unit: String,
    @SerialName("range") val range: String = "24h",
    @SerialName("samples") val samples: List<TrendSampleDto>
)

@Serializable
data class TrendSampleDto(
    @SerialName("timestamp_iso") val timestampIso: String,
    @SerialName("value") val value: Double
)

// POST /api/v1/points/{id}/override
@Serializable
data class PointOverrideRequestDto(
    @SerialName("asset_id") val assetId: String,
    @SerialName("priority_level") val priorityLevel: Int = 8,
    @SerialName("target_value") val targetValue: Double,
    @SerialName("auto_relinquish_minutes") val autoRelinquishMinutes: Int,
    @SerialName("operator_role") val operatorRole: String,
    @SerialName("pin_verified") val pinVerified: Boolean = true
)

// POST /api/v1/points/{id}/relinquish
@Serializable
data class PointRelinquishRequestDto(
    @SerialName("asset_id") val assetId: String,
    @SerialName("priority_level") val priorityLevel: Int = 8,
    @SerialName("operator_role") val operatorRole: String
)

// POST /api/v1/alarms/{id}/ack
@Serializable
data class AlarmAckRequestDto(
    @SerialName("operator_role") val operatorRole: String,
    @SerialName("acknowledged_at_iso") val acknowledgedAtIso: String,
    @SerialName("note") val note: String? = null
)

// POST /api/v1/tickets
@Serializable
data class CreateTicketRequestDto(
    @SerialName("asset_id") val assetId: String,
    @SerialName("title") val title: String,
    @SerialName("description") val description: String,
    @SerialName("severity") val severity: String,
    @SerialName("created_by_role") val createdByRole: String,
    @SerialName("photo_attachment_ref") val photoAttachmentRef: String? = null,
    @SerialName("linked_alarm_id") val linkedAlarmId: String? = null
)

@Serializable
data class TicketDto(
    @SerialName("id") val id: String,
    @SerialName("asset_id") val assetId: String,
    @SerialName("title") val title: String,
    @SerialName("description") val description: String,
    @SerialName("severity") val severity: String,
    @SerialName("assignee") val assignee: String,
    @SerialName("status") val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("photo_attachment_ref") val photoAttachmentRef: String? = null
)

// POST /api/v1/pm-logs
@Serializable
data class SubmitPmLogRequestDto(
    @SerialName("checklist_id") val checklistId: String,
    @SerialName("asset_id") val assetId: String,
    @SerialName("chws_temp_c") val chwsTempC: Double,
    @SerialName("chwr_temp_c") val chwrTempC: Double,
    @SerialName("approach_temp_c") val approachTempC: Double,
    @SerialName("filter_delta_p_pa") val filterDeltaPPa: Int,
    @SerialName("checks") val checks: Map<String, Boolean>,
    @SerialName("signed_by_role") val signedByRole: String,
    @SerialName("signed_at_iso") val signedAtIso: String
)

@Serializable
data class PmLogResponseDto(
    @SerialName("log_id") val logId: String,
    @SerialName("status") val status: String,
    @SerialName("recorded_at") val recordedAt: String
)

@Serializable
data class CommandAckResponseDto(
    @SerialName("status") val status: String,
    @SerialName("message") val message: String,
    @SerialName("active_priority") val activePriority: Int? = null
)

// POST /api/v1/attendance
@Serializable
data class AttendanceRequestDto(
    @SerialName("action") val action: String,
    @SerialName("geofence_label") val geofenceLabel: String = "On-Site: Virtual Hospital Plant Room",
    @SerialName("gps_accuracy_m") val gpsAccuracyM: Int = 8
)

@Serializable
data class AttendanceResponseDto(
    @SerialName("id") val id: String,
    @SerialName("action") val action: String,
    @SerialName("operator_role") val operatorRole: String,
    @SerialName("recorded_at") val recordedAt: String
)

@Serializable
data class FastApiErrorDto(
    @SerialName("detail") val detail: String? = null
)

// WebSocket telemetry frame (ws://<BASE_URL>/ws/telemetry)
@Serializable
data class TelemetryFrameDto(
    @SerialName("event_type") val eventType: String = "snapshot_delta",
    @SerialName("server_time_ms") val serverTimeMs: Long,
    @SerialName("snapshot") val snapshot: BuildingSnapshotDto
)

@Serializable
data class PrioritySlotDto(
    @SerialName("level") val level: Int,
    @SerialName("name") val name: String,
    @SerialName("value") val value: Double? = null,
    @SerialName("is_locked_safety") val isLockedSafety: Boolean = false,
    @SerialName("expires_at_iso") val expiresAtIso: String? = null
)

@Serializable
data class PointDetailDto(
    @SerialName("id") val id: String,
    @SerialName("equip_id") val equipId: String,
    @SerialName("label") val label: String,
    @SerialName("source_tag") val sourceTag: String,
    @SerialName("unit") val unit: String,
    @SerialName("min_val") val minVal: Double,
    @SerialName("max_val") val maxVal: Double,
    @SerialName("step_val") val stepVal: Double,
    @SerialName("is_writable") val isWritable: Boolean,
    @SerialName("cur_val") val curVal: Double,
    @SerialName("cur_status") val curStatus: String,
    @SerialName("active_priority") val activePriority: Int,
    @SerialName("relinquish_default") val relinquishDefault: Double,
    @SerialName("p8_expires_at_iso") val p8ExpiresAtIso: String? = null,
    @SerialName("priority_array") val priorityArray: List<PrioritySlotDto> = emptyList()
)

@Serializable
data class FloorSummaryDto(
    @SerialName("code") val code: String,
    @SerialName("name") val name: String,
    @SerialName("sort_order") val sortOrder: Int,
    @SerialName("floor_type") val floorType: String,
    @SerialName("zone_count") val zoneCount: Int,
    @SerialName("equipment_count") val equipmentCount: Int,
    @SerialName("active_alarm_count") val activeAlarmCount: Int,
    @SerialName("power_kw") val powerKw: Double,
    @SerialName("ikw_per_tr") val ikwPerTr: Double,
    @SerialName("avg_temp_c") val avgTempC: Double
)

@Serializable
data class EquipmentSummaryDto(
    @SerialName("id") val id: String,
    @SerialName("floor_code") val floorCode: String,
    @SerialName("space_id") val spaceId: String? = null,
    @SerialName("name") val name: String,
    @SerialName("brick_class") val brickClass: String,
    @SerialName("subsystem") val subsystem: String,
    @SerialName("status") val status: String,
    @SerialName("has_manual_p8") val hasManualP8: Boolean = false,
    @SerialName("key_metrics") val keyMetrics: Map<String, Double> = emptyMap()
)

@Serializable
data class FloorSnapshotDto(
    @SerialName("floor") val floor: FloorSummaryDto,
    @SerialName("site_name") val siteName: String,
    @SerialName("timestamp_epoch_ms") val timestampEpochMs: Long,
    @SerialName("device_status") val deviceStatus: String = "LIVE",
    @SerialName("zones") val zones: List<ClinicalZoneDto> = emptyList(),
    @SerialName("equipment") val equipment: List<EquipmentSummaryDto> = emptyList(),
    @SerialName("points") val points: List<PointDetailDto> = emptyList(),
    @SerialName("alarms") val alarms: List<AlarmDto> = emptyList()
)
