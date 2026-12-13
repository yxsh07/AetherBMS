package com.example.domain.model

enum class UserRole(
    val label: String,
    val shortLabel: String,
    val canAcknowledgeP1: Boolean,
    val canAcknowledgeRoutine: Boolean,
    val canEditControls: Boolean,
    val canClearAuditLog: Boolean
) {
    MECHANIC(
        label = "Mechanic",
        shortLabel = "Mechanic",
        canAcknowledgeP1 = false,
        canAcknowledgeRoutine = true,
        canEditControls = false,
        canClearAuditLog = false
    ),
    PLANT_ENGINEER(
        label = "Plant Engineer",
        shortLabel = "Engineer",
        canAcknowledgeP1 = true,
        canAcknowledgeRoutine = true,
        canEditControls = true,
        canClearAuditLog = false
    ),
    FACILITY_ADMIN(
        label = "Facility Admin",
        shortLabel = "Admin",
        canAcknowledgeP1 = true,
        canAcknowledgeRoutine = true,
        canEditControls = true,
        canClearAuditLog = true
    )
}

enum class ConnectionMode(val badgeLabel: String) {
    LIVE_SIM("LIVE · SIM"),
    OFFLINE_QUEUE("OFFLINE QUEUE")
}

enum class TelemetryFreshness(val label: String) {
    LIVE("LIVE"),
    STALE("STALE"),
    OFFLINE("OFFLINE")
}

enum class EquipmentRunState(val label: String) {
    RUNNING("Running"),
    STANDBY("Standby"),
    MANUAL_OVERRIDE("Manual P8"),
    FAULT("Fault")
}

enum class ControlModeFilter(val label: String) {
    ALL("All"),
    AUTO_RECIPE("Auto Recipe"),
    MANUAL_P8("Manual P8"),
    FAULT("Fault")
}

enum class AlarmPriority(val code: String, val badgeNumber: String, val label: String) {
    P1_CRITICAL("P1", "1", "P1 Critical"),
    P2_HIGH("P2", "2", "P2 High"),
    P3_MEDIUM("P3", "3", "P3 Medium"),
    P4_INFO("P4", "4", "P4 Info")
}

enum class RelinquishDuration(val label: String, val minutes: Int) {
    MIN_30("30m", 30),
    HOUR_1("1h", 60),
    HOUR_4("4h", 240)
}

data class BacnetPrioritySlot(
    val level: Int,
    val name: String,
    val value: Double?,
    val sourceNote: String = ""
)

data class BacnetPriorityArray(
    val pointId: String,
    val unit: String,
    val slots: List<BacnetPrioritySlot>,
    val p8ExpiresAtEpochMs: Long? = null,
    val autoRecipeLocked: Boolean = false,
    val autoRecipeReason: String = ""
) {
    val winningSlot: BacnetPrioritySlot
        get() = slots.firstOrNull { it.value != null }
            ?: BacnetPrioritySlot(16, "Schedule", 0.0, "Default")

    val hasManualP8: Boolean
        get() = slots.firstOrNull { it.level == 8 }?.value != null

    val higherPriorityLockSlot: BacnetPrioritySlot?
        get() = slots.firstOrNull { it.level in 1..6 && it.value != null }

    val fallbackAfterP8: BacnetPrioritySlot
        get() = slots.firstOrNull { it.level > 8 && it.value != null }
            ?: BacnetPrioritySlot(16, "Schedule", 0.0, "Fallback Schedule")

    val isControlBlocked: Boolean
        get() = higherPriorityLockSlot != null || autoRecipeLocked
}

data class ControllablePoint(
    val id: String,
    val assetId: String,
    val label: String,
    val unit: String,
    val minValue: Double,
    val maxValue: Double,
    val step: Double,
    val priorityArray: BacnetPriorityArray
) {
    val activeValue: Double
        get() = priorityArray.winningSlot.value ?: minValue
}

data class ChillerUnit(
    val id: String = "CH-01",
    val name: String = "Air-Cooled Chiller",
    val state: EquipmentRunState = EquipmentRunState.RUNNING,
    val chwsTempC: Double = 6.8,
    val chwrTempC: Double = 12.1,
    val deltaTC: Double = 5.3,
    val flowLps: Double = 18.4,
    val powerKw: Double = 112.0,
    val coolingLoadTr: Double = 104.7,
    val efficiencyKwPerTr: Double = 1.07,
    val cop: Double = 3.29,
    val loadPercent: Int = 72,
    val dischargeTempC: Double = 38.4,
    val setpointPoint: ControllablePoint
)

data class PumpUnit(
    val id: String = "CHWP-01",
    val name: String = "Primary CHW Pump",
    val state: EquipmentRunState = EquipmentRunState.RUNNING,
    val vfdPercent: Int = 72,
    val diffPressureKpa: Double = 145.0,
    val powerKw: Double = 14.6,
    val runtimeHours: Double = 8.4,
    val vfdPoint: ControllablePoint
)

data class HeatPumpUnit(
    val id: String = "HP-01",
    val name: String = "DHW Heat Pump",
    val state: EquipmentRunState = EquipmentRunState.RUNNING,
    val supplyTempC: Double = 54.5,
    val returnTempC: Double = 48.2,
    val powerKw: Double = 24.8,
    val cop: Double = 3.85,
    val setpointPoint: ControllablePoint
)

data class AhuUnit(
    val id: String = "AHU-01",
    val name: String = "Main Clinical AHU",
    val state: EquipmentRunState = EquipmentRunState.RUNNING,
    val supplyAirTempC: Double = 14.2,
    val returnAirTempC: Double = 23.4,
    val staticPressurePa: Int = 245,
    val fanSpeedPercent: Int = 68,
    val oaDamperPercent: Int = 22,
    val coolingValvePercent: Int = 64,
    val filterDeltaPPa: Int = 262,
    val supplyTempPoint: ControllablePoint,
    val fanSpeedPoint: ControllablePoint,
    val coolingValvePoint: ControllablePoint
)

data class TerminalVavUnit(
    val id: String,
    val name: String,
    val zoneId: String,
    val state: EquipmentRunState,
    val damperPercent: Int,
    val reheatValvePercent: Int,
    val airflowCfm: Int,
    val setpointC: Double
)

data class ClinicalZone(
    val id: String,
    val code: String,
    val shortTitle: String,
    val boptestZoneId: String,
    val tempC: Double,
    val tempMinC: Double,
    val tempMaxC: Double,
    val rhPercent: Int,
    val rhMinPercent: Int,
    val rhMaxPercent: Int,
    val pressurePa: Double,
    val coolingSetpointC: Double,
    val vavDamperPercent: Int,
    val reheatValvePercent: Int,
    val ashraeStandard: String,
    val tempHistory24h: List<Float>,
    val rhHistory24h: List<Float>
) {
    val isTempBreach: Boolean get() = tempC < tempMinC || tempC > tempMaxC
    val isRhBreach: Boolean get() = rhPercent < rhMinPercent || rhPercent > rhMaxPercent
    val isNabhCompliant: Boolean get() = !isTempBreach && !isRhBreach

    val activeAlarmPriority: AlarmPriority?
        get() = when {
            (id == "SOUTH_NICU" && (rhPercent < rhMinPercent || rhPercent > rhMaxPercent)) ||
                (id == "CORE_OT" && (tempC > tempMaxC + 0.8 || rhPercent > rhMaxPercent + 4)) ||
                tempC > tempMaxC + 1.5 || rhPercent > rhMaxPercent + 4 -> AlarmPriority.P1_CRITICAL
            isTempBreach || isRhBreach -> AlarmPriority.P2_HIGH
            else -> null
        }
}

data class BmsAlarm(
    val id: String,
    val assetId: String,
    val title: String,
    val subsystem: String,
    val measuredValue: String,
    val limitValue: String,
    val priority: AlarmPriority,
    val timestamp: String,
    val isRootCause: Boolean,
    val parentAlarmId: String? = null,
    val suppressedChildren: List<BmsAlarm> = emptyList(),
    val isAcknowledged: Boolean = false,
    val acknowledgedByRole: UserRole? = null,
    val acknowledgedAt: String? = null
)

enum class WorkOrderStatus(val label: String) {
    OPEN("Open"),
    IN_PROGRESS("In Progress"),
    NO_ACCESS("No Access"),
    CLOSED("Closed")
}

data class WorkOrder(
    val id: String,
    val assetId: String,
    val title: String,
    val description: String,
    val priority: AlarmPriority,
    val assignee: String,
    val status: WorkOrderStatus,
    val createdAt: String = "09:15 AM",
    val photoLabel: String? = null
)

data class ShiftAttendanceState(
    val isCheckedIn: Boolean = false,
    val lastActionTime: String = "Not checked in",
    val geofenceLabel: String = "On-Site: Virtual Hospital Plant Room",
    val gpsAccuracyMeters: Int = 8,
    val operatorRole: UserRole = UserRole.PLANT_ENGINEER
)

data class PmChecklistSubmission(
    val id: String,
    val checklistTitle: String,
    val assetId: String,
    val chwsTempC: Double,
    val chwrTempC: Double,
    val approachTempC: Double,
    val filterDeltaPPa: Int,
    val passedChecks: Int,
    val totalChecks: Int,
    val signedByRole: UserRole,
    val signedAt: String
)

data class OfflineCommand(
    val id: String,
    val assetId: String,
    val pointId: String,
    val pointLabel: String,
    val targetValue: Double,
    val unit: String,
    val relinquishDuration: RelinquishDuration,
    val issuedByRole: UserRole,
    val createdAt: String
)

data class AuditLogEntry(
    val id: String,
    val timestamp: String,
    val role: UserRole,
    val assetId: String,
    val summary: String,
    val isOverrideAction: Boolean = false
)

enum class FaultScenario(val label: String, val description: String) {
    LOW_DELTA_T_SYNDROME(
        "Low ΔT Syndrome (P2)",
        "Inject CH-01 ΔT = 2.9°C + 3 suppressed zone warnings"
    ),
    NICU_HIGH_RH_P1(
        "South NICU High Humidity >62% (P1)",
        "Raise South NICU RH to 64% (>60% ASHRAE limit)"
    ),
    NICU_RH_LOW_P1(
        "South NICU Low Humidity <45% (P1)",
        "Drop South NICU RH to 41% (<45% ASHRAE floor)"
    ),
    CH01_MIN_OFF_P6(
        "CH-01 P6 Safety Lock",
        "Engage P6 Min-Off Anti-Short-Cycle Lock on Chiller"
    ),
    AHU_AUTO_RECIPE(
        "AHU Auto Recipe Lock",
        "Enable NABH Purge Auto-Recipe lock on AHU-01"
    ),
    RESTORE_NOMINAL(
        "Restore Nominal Envelope",
        "Clear all active faults to calm ASHRAE 170 state"
    )
}

data class BuildingSnapshot(
    val siteName: String = "Virtual Multispecialty Hospital — Floor 1",
    val floorLabel: String = "Level 1 · Clinical Block",
    val timestampEpochMs: Long,
    val deviceStatus: String = "LIVE",
    val chiller: ChillerUnit,
    val primaryPump: PumpUnit,
    val heatPump: HeatPumpUnit,
    val mainAhu: AhuUnit,
    val zones: List<ClinicalZone>,
    val terminalVavs: List<TerminalVavUnit>,
    val alarms: List<BmsAlarm>,
    val workOrders: List<WorkOrder>,
    val pmLogs: List<PmChecklistSubmission>,
    val auditLog: List<AuditLogEntry>,
    val trendChws24h: List<Float>,
    val trendZoneAvg24h: List<Float>,
    val trendChwsWater24h: List<Float>,
    val trendChwrWater24h: List<Float>,
    val trendEfficiencyKwPerTr24h: List<Float>,
    val trendComfortCompliance24h: List<Float>,
    val trendPowerKw24h: List<Float>,
    val trendZoneTemp24h: List<Float> = trendZoneAvg24h,
    val trendZoneRh24h: List<Float> = emptyList()
) {
    val nabhCompliancePercent: Int
        get() = if (zones.isEmpty()) 100 else (zones.count { it.isNabhCompliant } * 100) / zones.size

    val activeRootCauseAlarms: List<BmsAlarm>
        get() = alarms.filter { it.isRootCause && !it.isAcknowledged }

    val highestActiveAlarmPriority: AlarmPriority?
        get() = alarms.filterNot { it.isAcknowledged }.minByOrNull { it.priority.ordinal }?.priority
}

data class FloorSummary(
    val code: String,
    val name: String,
    val sortOrder: Int,
    val floorType: String,
    val zoneCount: Int,
    val equipmentCount: Int,
    val activeAlarmCount: Int,
    val powerKw: Double,
    val ikwPerTr: Double,
    val avgTempC: Double
)

data class FloorEquipmentItem(
    val id: String,
    val floorCode: String,
    val spaceId: String? = null,
    val name: String,
    val brickClass: String,
    val subsystem: String,
    val status: String,
    val hasManualP8: Boolean = false,
    val keyMetrics: Map<String, Double> = emptyMap(),
    val controllablePoints: List<ControllablePoint> = emptyList()
)
