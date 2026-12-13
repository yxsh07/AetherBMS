package com.example.data.mock

import com.example.domain.model.AhuUnit
import com.example.domain.model.AlarmPriority
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.BacnetPriorityArray
import com.example.domain.model.BacnetPrioritySlot
import com.example.domain.model.BmsAlarm
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ChillerUnit
import com.example.domain.model.ClinicalZone
import com.example.domain.model.ConnectionMode
import com.example.domain.model.ControllablePoint
import com.example.domain.model.EquipmentRunState
import com.example.domain.model.FaultScenario
import com.example.domain.model.FloorEquipmentItem
import com.example.domain.model.FloorSummary
import com.example.domain.model.HeatPumpUnit
import com.example.domain.model.OfflineCommand
import com.example.domain.model.PmChecklistSubmission
import com.example.domain.model.PumpUnit
import com.example.domain.model.RelinquishDuration
import com.example.domain.model.ShiftAttendanceState
import com.example.domain.model.TerminalVavUnit
import com.example.domain.model.UserRole
import com.example.domain.model.WorkOrder
import com.example.domain.model.WorkOrderStatus
import com.example.domain.repository.BmsRepository
import com.example.local.InMemorySyncRepository
import com.example.local.OfflineSyncQueueItem
import com.example.local.SyncEntityType
import com.example.local.SyncRepository
import com.example.network.AlarmAckRequestDto
import com.example.network.BackendSettingsConfig
import com.example.network.BmsNetworkJson
import com.example.network.CreateTicketRequestDto
import com.example.network.PointOverrideRequestDto
import com.example.network.SubmitPmLogRequestDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin

class MockHospitalBmsRepository(
    private val syncRepository: SyncRepository = InMemorySyncRepository(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    enableSimulationLoop: Boolean = true
) : BmsRepository {

    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)

    private val _activeRole = MutableStateFlow(UserRole.PLANT_ENGINEER)
    override val activeRole: StateFlow<UserRole> = _activeRole.asStateFlow()

    private val _connectionMode = MutableStateFlow(ConnectionMode.LIVE_SIM)
    override val connectionMode: StateFlow<ConnectionMode> = _connectionMode.asStateFlow()

    private val _offlineQueue = MutableStateFlow<List<OfflineCommand>>(emptyList())
    override val offlineQueue: StateFlow<List<OfflineCommand>> = _offlineQueue.asStateFlow()

    override val syncQueue: StateFlow<List<OfflineSyncQueueItem>> = syncRepository.pendingItems

    private val _shiftAttendance = MutableStateFlow(ShiftAttendanceState())
    override val shiftAttendance: StateFlow<ShiftAttendanceState> = _shiftAttendance.asStateFlow()

    private val _backendConfig = MutableStateFlow(BackendSettingsConfig())
    override val backendConfig: StateFlow<BackendSettingsConfig> = _backendConfig.asStateFlow()

    private val _selectedFloorCode = MutableStateFlow("1F")
    override val selectedFloorCode: StateFlow<String> = _selectedFloorCode.asStateFlow()

    private val _availableFloors = MutableStateFlow(
        listOf(
            "PLANT" to "Central Chiller & Utility Plant",
            "B2" to "Basement 2 · Plant Vault & Water Tanks",
            "B1" to "Basement 1 · Radiology & CSSD",
            "GF" to "Ground Floor · Emergency & OPD",
            "1F" to "Floor 1 · Core Surgical OT, ICU & NICU",
            "2F" to "Floor 2 · Cardiac OT Complex",
            "3F" to "Floor 3 · General Surgical Theatres",
            "4F" to "Floor 4 · Oncology & BMT Wing",
            "5F" to "Floor 5 · Orthopedic & Neuro Wards",
            "6F" to "Floor 6 · Maternal & Neonatal",
            "7F" to "Floor 7 · General Medical Ward A",
            "8F" to "Floor 8 · General Medical Ward B",
            "9F" to "Floor 9 · Executive & Telemetry",
            "10F" to "Floor 10 · Dialysis & Lab",
            "11F" to "Floor 11 · Admin & Roof AHU"
        ).mapIndexed { idx, (code, label) ->
            FloorSummary(code, label, idx - 3, "clinical", 2, 4, 0, 52.0 + idx * 3.0, 0.91, 22.0)
        }
    )
    override val availableFloors: StateFlow<List<FloorSummary>> = _availableFloors.asStateFlow()

    private val _floorEquipment = MutableStateFlow<List<FloorEquipmentItem>>(emptyList())
    override val floorEquipment: StateFlow<List<FloorEquipmentItem>> = _floorEquipment.asStateFlow()

    override suspend fun selectFloor(floorCode: String) {
        _selectedFloorCode.value = floorCode
        val info = _availableFloors.value.firstOrNull { it.code == floorCode }
        _snapshot.update { it.copy(floorLabel = "${floorCode} · ${info?.name ?: floorCode}") }
    }

    // In-memory replay actions indexed by OfflineSyncQueueItem.id
    private val queuedReplayActions = mutableMapOf<String, () -> Unit>()

    private var tickCount = 0L
    private var lowDeltaTSyndromeActive = true
    private var nicuHighRhFault = false
    private var nicuLowRhFault = false
    private var ch01MinOffLock = false
    private var ahuAutoRecipeLock = false
    private var ch01DischargeAlarmActive = true
    private var ahuFilterAlarmActive = true
    private var vavSupplyAlarmActive = true
    private var pumpRuntimeInfoActive = true

    private val _snapshot = MutableStateFlow(createInitialSnapshot())
    override val snapshot: StateFlow<BuildingSnapshot> = _snapshot.asStateFlow()

    init {
        if (enableSimulationLoop) {
            scope.launch {
                while (isActive) {
                    delay(2000L)
                    tickPhysics()
                }
            }
        }
    }

    override fun setRole(role: UserRole) {
        val previous = _activeRole.value
        _activeRole.value = role
        _shiftAttendance.update { it.copy(operatorRole = role) }
        if (previous != role) {
            appendAudit(
                assetId = "RBAC",
                summary = "Switched operator session from ${previous.label} to ${role.label}",
                isOverride = false
            )
        }
    }

    override suspend fun toggleConnectionMode(): Result<Int> {
        return if (_connectionMode.value == ConnectionMode.LIVE_SIM) {
            _connectionMode.value = ConnectionMode.OFFLINE_QUEUE
            appendAudit(
                assetId = "GATEWAY",
                summary = "Telemetry link switched to OFFLINE QUEUE — mutations buffering locally",
                isOverride = false
            )
            Result.success(0)
        } else {
            _connectionMode.value = ConnectionMode.LIVE_SIM
            val flushed = flushOfflineQueue().getOrDefault(0)
            appendAudit(
                assetId = "GATEWAY",
                summary = if (flushed > 0) {
                    "Reconnected LIVE · SIM — auto-flushed $flushed queued item(s)"
                } else {
                    "Telemetry link restored to LIVE · SIM"
                },
                isOverride = false
            )
            Result.success(flushed)
        }
    }

    override fun updateBackendConfig(baseUrl: String, useLiveCloudServer: Boolean) {
        val cleaned = baseUrl.trim().ifBlank { BackendSettingsConfig.DEFAULT_EMULATOR_BASE_URL }
        _backendConfig.value = BackendSettingsConfig(
            baseUrl = cleaned,
            useLiveCloudServer = useLiveCloudServer
        )
        appendAudit(
            assetId = "SETTINGS",
            summary = "Backend set to ${if (useLiveCloudServer) "Live Cloud ($cleaned)" else "Mock Demo ($cleaned)"}",
            isOverride = false
        )
    }

    override fun toggleShiftAttendance(): String {
        val now = nowTime()
        val role = _activeRole.value
        val nextCheckedIn = !_shiftAttendance.value.isCheckedIn
        _shiftAttendance.value = ShiftAttendanceState(
            isCheckedIn = nextCheckedIn,
            lastActionTime = now,
            geofenceLabel = "On-Site: Virtual Hospital Plant Room",
            gpsAccuracyMeters = 6,
            operatorRole = role
        )
        val actionText = if (nextCheckedIn) "Checked In" else "Checked Out"
        appendAudit(
            assetId = "SHIFT",
            summary = "$actionText (${role.shortLabel}) · Verified On-Site GPS at $now",
            isOverride = false
        )
        return "$actionText at $now · On-Site GPS verified"
    }

    override suspend fun writeManualOverrideP8(
        assetId: String,
        pointId: String,
        targetValue: Double,
        duration: RelinquishDuration
    ): Result<String> {
        val role = _activeRole.value
        if (!role.canEditControls) {
            return Result.failure(IllegalStateException("Engineer Role Required"))
        }
        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            return Result.failure(
                IllegalStateException("Offline equipment control prohibited — reconnect before relinquishing P8")
            )
        }

        val currentSnap = _snapshot.value
        val point = findPoint(currentSnap, pointId)
            ?: return Result.failure(IllegalArgumentException("Point $pointId not found"))

        if (point.priorityArray.isControlBlocked) {
            val reason = point.priorityArray.higherPriorityLockSlot?.let {
                "Locked by Priority P${it.level} (${it.name})"
            } ?: point.priorityArray.autoRecipeReason.ifBlank { "Locked by Auto Recipe" }
            return Result.failure(IllegalStateException(reason))
        }

        val clamped = targetValue.coerceIn(point.minValue, point.maxValue)
        val formattedVal = formatPointValue(clamped, point.unit)

        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            return Result.failure(
                IllegalStateException("Offline equipment control prohibited — reconnect before writing Priority 8")
            )
        }

        applyP8Write(assetId, pointId, clamped, duration, role)
        return Result.success("Confirmed P8 override: ${point.label} = $formattedVal (${duration.label})")
    }

    override suspend fun relinquishManualP8(
        assetId: String,
        pointId: String
    ): Result<String> {
        val role = _activeRole.value
        if (!role.canEditControls) {
            return Result.failure(IllegalStateException("Engineer Role Required"))
        }
        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            return Result.failure(
                IllegalStateException("Offline equipment control prohibited — reconnect before relinquishing P8")
            )
        }

        var restoredLabel = "P16 Auto"
        _snapshot.update { snap ->
            val updated = updatePointInSnapshot(snap, pointId) { pt ->
                val newSlots = pt.priorityArray.slots.map { slot ->
                    if (slot.level == 8) slot.copy(value = null, sourceNote = "") else slot
                }
                val newArray = pt.priorityArray.copy(
                    slots = newSlots,
                    p8ExpiresAtEpochMs = null
                )
                val winner = newArray.winningSlot
                restoredLabel = "P${winner.level} ${winner.name} (${formatPointValue(winner.value ?: 0.0, pt.unit)})"
                pt.copy(priorityArray = newArray)
            }
            reconcileEquipmentStates(updated)
        }

        appendAudit(
            assetId = assetId,
            summary = "Relinquished P8 Manual Override -> Restored $restoredLabel",
            isOverride = false
        )
        return Result.success("Relinquished P8 — restored $restoredLabel")
    }

    override suspend fun acknowledgeAlarm(alarmId: String): Result<String> {
        val role = _activeRole.value
        val target = _snapshot.value.alarms.firstOrNull { it.id == alarmId }
            ?: return Result.failure(IllegalArgumentException("Alarm not found"))

        if (target.priority == AlarmPriority.P1_CRITICAL && !role.canAcknowledgeP1) {
            return Result.failure(IllegalStateException("Engineer or Admin role required for Critical alarms"))
        }

        val ackTime = nowTime()
        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            val syncId = "SYNC-ACK-${System.currentTimeMillis() % 100000}"
            val dto = AlarmAckRequestDto(
                operatorRole = role.name,
                acknowledgedAtIso = ackTime
            )
            enqueueSyncItem(
                id = syncId,
                type = SyncEntityType.ALARM_ACK,
                targetId = alarmId,
                title = "Acknowledge ${target.assetId} (${target.priority.code})",
                subtitle = "${target.title} · ${role.shortLabel}",
                payloadJson = BmsNetworkJson.instance.encodeToString(dto)
            ) {
                applyAlarmAck(alarmId, role, ackTime)
            }
            appendAudit(
                assetId = target.assetId,
                summary = "Queued offline Ack for ${target.priority.label}: ${target.title}",
                isOverride = false
            )
            return Result.success("Ack queued offline (${syncRepository.pendingItems.value.size} pending)")
        }

        applyAlarmAck(alarmId, role, ackTime)
        return Result.success("${target.priority.code} alarm acknowledged by ${role.shortLabel} at $ackTime")
    }

    override suspend fun advanceWorkOrder(orderId: String, nextStatus: WorkOrderStatus): Result<Unit> {
        val order = _snapshot.value.workOrders.firstOrNull { it.id == orderId }
            ?: return Result.failure(IllegalArgumentException("Work order not found"))

        _snapshot.update { snap ->
            snap.copy(
                workOrders = snap.workOrders.map { wo ->
                    if (wo.id == orderId) wo.copy(status = nextStatus) else wo
                }
            )
        }
        appendAudit(
            assetId = order.assetId,
            summary = "Work order ${order.id} moved to ${nextStatus.label}",
            isOverride = false
        )
        return Result.success(Unit)
    }

    override suspend fun createWorkOrder(
        assetId: String,
        title: String,
        description: String,
        priority: AlarmPriority,
        photoLabel: String?
    ): Result<String> {
        val role = _activeRole.value
        val woId = "WO-${4100 + (System.currentTimeMillis() % 899)}"
        val createdAt = nowTime()
        val newOrder = WorkOrder(
            id = woId,
            assetId = assetId,
            title = title.trim(),
            description = description.trim().ifBlank { "Field dispatch raised from AetherBMS." },
            priority = priority,
            assignee = when (role) {
                UserRole.MECHANIC -> "A. Nair · Field Mechanic"
                UserRole.PLANT_ENGINEER -> "S. Kulkarni · Plant Eng"
                UserRole.FACILITY_ADMIN -> "R. Deshmukh · Facility Admin"
            },
            status = WorkOrderStatus.OPEN,
            createdAt = createdAt,
            photoLabel = photoLabel
        )

        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            val syncId = "SYNC-WO-${System.currentTimeMillis() % 100000}"
            val dto = CreateTicketRequestDto(
                assetId = assetId,
                title = newOrder.title,
                description = newOrder.description,
                severity = priority.code,
                createdByRole = role.name,
                photoAttachmentRef = photoLabel
            )
            enqueueSyncItem(
                id = syncId,
                type = SyncEntityType.WORK_ORDER,
                targetId = woId,
                title = "Ticket $woId · $assetId",
                subtitle = "${newOrder.title} (${priority.code})",
                payloadJson = BmsNetworkJson.instance.encodeToString(dto)
            ) {
                insertWorkOrder(newOrder)
            }
            appendAudit(
                assetId = assetId,
                summary = "Queued offline work order $woId: ${newOrder.title}",
                isOverride = false
            )
            return Result.success("Ticket $woId queued offline")
        }

        insertWorkOrder(newOrder)
        return Result.success("Created ticket $woId for $assetId")
    }

    override suspend fun submitPmChecklist(
        chwsTempC: Double,
        chwrTempC: Double,
        approachTempC: Double,
        filterDeltaPPa: Int,
        checks: Map<String, Boolean>
    ): Result<String> {
        val role = _activeRole.value
        val logId = "PM-${System.currentTimeMillis() % 10000}"
        val signedAt = nowTime()
        val passed = checks.values.count { it }
        val total = checks.size
        val submission = PmChecklistSubmission(
            id = logId,
            checklistTitle = "CH-01 Daily Chiller Log & Coil Inspection",
            assetId = "CH-01",
            chwsTempC = chwsTempC,
            chwrTempC = chwrTempC,
            approachTempC = approachTempC,
            filterDeltaPPa = filterDeltaPPa,
            passedChecks = passed,
            totalChecks = total,
            signedByRole = role,
            signedAt = signedAt
        )

        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            val syncId = "SYNC-PM-${System.currentTimeMillis() % 100000}"
            val dto = SubmitPmLogRequestDto(
                checklistId = logId,
                assetId = "CH-01",
                chwsTempC = chwsTempC,
                chwrTempC = chwrTempC,
                approachTempC = approachTempC,
                filterDeltaPPa = filterDeltaPPa,
                checks = checks,
                signedByRole = role.name,
                signedAtIso = signedAt
            )
            enqueueSyncItem(
                id = syncId,
                type = SyncEntityType.PM_LOG,
                targetId = "CH-01",
                title = "PM Sign-Off · CH-01 Daily Log",
                subtitle = "$passed/$total passed · ΔP ${filterDeltaPPa} Pa · ${role.shortLabel}",
                payloadJson = BmsNetworkJson.instance.encodeToString(dto)
            ) {
                insertPmSubmission(submission)
            }
            appendAudit(
                assetId = "CH-01",
                summary = "Queued offline PM Log $logId ($passed/$total passed, Approach ${approachTempC}°C)",
                isOverride = false
            )
            return Result.success("PM checklist $logId queued offline")
        }

        insertPmSubmission(submission)
        return Result.success("Signed off CH-01 Daily PM Log ($passed/$total checks passed)")
    }

    override suspend fun flushOfflineQueue(): Result<Int> {
        val pending = syncRepository.pendingItems.value
        if (pending.isEmpty()) {
            _connectionMode.value = ConnectionMode.LIVE_SIM
            return Result.success(0)
        }

        pending.reversed().forEach { item ->
            queuedReplayActions.remove(item.id)?.invoke()
        }
        syncRepository.clearAll()
        _offlineQueue.value = emptyList()
        _connectionMode.value = ConnectionMode.LIVE_SIM
        appendAudit(
            assetId = "GATEWAY",
            summary = "Synchronized ${pending.size} offline item(s) to hospital BMS backend",
            isOverride = true
        )
        return Result.success(pending.size)
    }

    override suspend fun clearAuditLog(): Result<Unit> {
        if (!_activeRole.value.canClearAuditLog) {
            return Result.failure(IllegalStateException("Facility Admin role required"))
        }
        _snapshot.update { it.copy(auditLog = emptyList()) }
        return Result.success(Unit)
    }

    override suspend fun triggerFaultScenario(scenario: FaultScenario) {
        when (scenario) {
            FaultScenario.LOW_DELTA_T_SYNDROME -> {
                lowDeltaTSyndromeActive = true
                appendAudit("CH-01", "Injected FDD Fault: Low Chilled Water ΔT Syndrome (ΔT = 2.9°C, 3 zone warnings suppressed)")
            }
            FaultScenario.NICU_HIGH_RH_P1 -> {
                nicuHighRhFault = true
                nicuLowRhFault = false
                appendAudit("SOUTH_NICU", "Injected P1 Fault: South NICU High Humidity >62% RH (64% RH vs 60% max)")
            }
            FaultScenario.NICU_RH_LOW_P1 -> {
                nicuLowRhFault = true
                nicuHighRhFault = false
                appendAudit("SOUTH_NICU", "Injected P1 Fault: South NICU RH dropped below 45% ASHRAE 170 floor")
            }
            FaultScenario.CH01_MIN_OFF_P6 -> {
                ch01MinOffLock = true
                _snapshot.update { snap ->
                    val updated = updatePointInSnapshot(snap, "CH01_CHWS_SP") { pt ->
                        val newSlots = pt.priorityArray.slots.map { slot ->
                            if (slot.level == 6) slot.copy(value = 7.5, sourceNote = "Min-Off Anti-Short-Cycle Lock")
                            else slot
                        }
                        pt.copy(priorityArray = pt.priorityArray.copy(slots = newSlots))
                    }
                    reconcileEquipmentStates(updated)
                }
                appendAudit("CH-01", "Engaged BACnet Priority P6 Min-Off Safety Lock on CH-01")
            }
            FaultScenario.AHU_AUTO_RECIPE -> {
                ahuAutoRecipeLock = true
                _snapshot.update { snap ->
                    val u1 = updatePointInSnapshot(snap, "AHU01_SAT_SP") { pt ->
                        pt.copy(
                            priorityArray = pt.priorityArray.copy(
                                autoRecipeLocked = true,
                                autoRecipeReason = "NABH OT Positive-Pressure Auto Recipe Active"
                            )
                        )
                    }
                    val u2 = updatePointInSnapshot(u1, "AHU01_FAN_CMD") { pt ->
                        pt.copy(
                            priorityArray = pt.priorityArray.copy(
                                autoRecipeLocked = true,
                                autoRecipeReason = "NABH OT Positive-Pressure Auto Recipe Active"
                            )
                        )
                    }
                    reconcileEquipmentStates(u2)
                }
                appendAudit("AHU-01", "Enabled NABH Purge Auto-Recipe Lock on AHU-01")
            }
            FaultScenario.RESTORE_NOMINAL -> {
                lowDeltaTSyndromeActive = false
                nicuHighRhFault = false
                nicuLowRhFault = false
                ch01MinOffLock = false
                ahuAutoRecipeLock = false
                ch01DischargeAlarmActive = false
                ahuFilterAlarmActive = false
                vavSupplyAlarmActive = false
                pumpRuntimeInfoActive = false
                _snapshot.update { snap ->
                    val clearedCh = updatePointInSnapshot(snap, "CH01_CHWS_SP") { pt ->
                        pt.copy(
                            priorityArray = pt.priorityArray.copy(
                                slots = pt.priorityArray.slots.map { slot ->
                                    if (slot.level == 6) slot.copy(value = null, sourceNote = "") else slot
                                }
                            )
                        )
                    }
                    val clearedSat = updatePointInSnapshot(clearedCh, "AHU01_SAT_SP") { pt ->
                        pt.copy(priorityArray = pt.priorityArray.copy(autoRecipeLocked = false, autoRecipeReason = ""))
                    }
                    val clearedFan = updatePointInSnapshot(clearedSat, "AHU01_FAN_CMD") { pt ->
                        pt.copy(priorityArray = pt.priorityArray.copy(autoRecipeLocked = false, autoRecipeReason = ""))
                    }
                    reconcileEquipmentStates(clearedFan.copy(alarms = emptyList()))
                }
                appendAudit("PLANT", "Restored all clinical zones and plant loops to nominal envelope")
            }
        }
        tickPhysics()
    }

    private suspend fun enqueueSyncItem(
        id: String,
        type: SyncEntityType,
        targetId: String,
        title: String,
        subtitle: String,
        payloadJson: String,
        replay: () -> Unit
    ) {
        queuedReplayActions[id] = replay
        syncRepository.enqueue(
            OfflineSyncQueueItem(
                id = id,
                entityType = type,
                targetId = targetId,
                title = title,
                subtitle = subtitle,
                payloadJson = payloadJson,
                createdAt = nowTime()
            )
        )
    }

    private fun applyAlarmAck(alarmId: String, role: UserRole, ackTime: String) {
        var ackedTitle = alarmId
        var ackedAsset = "PLANT"
        _snapshot.update { snap ->
            snap.copy(
                alarms = snap.alarms.map { alarm ->
                    if (alarm.id == alarmId) {
                        ackedTitle = alarm.title
                        ackedAsset = alarm.assetId
                        alarm.copy(
                            isAcknowledged = true,
                            acknowledgedByRole = role,
                            acknowledgedAt = ackTime
                        )
                    } else alarm
                }
            )
        }
        appendAudit(
            assetId = ackedAsset,
            summary = "Acknowledged by ${role.shortLabel} at $ackTime: $ackedTitle",
            isOverride = false
        )
    }

    private fun insertWorkOrder(order: WorkOrder) {
        _snapshot.update { snap ->
            snap.copy(workOrders = listOf(order) + snap.workOrders)
        }
        appendAudit(
            assetId = order.assetId,
            summary = "Created Work Order ${order.id}: ${order.title} (${order.priority.code})",
            isOverride = false
        )
    }

    private fun insertPmSubmission(submission: PmChecklistSubmission) {
        _snapshot.update { snap ->
            snap.copy(pmLogs = listOf(submission) + snap.pmLogs)
        }
        appendAudit(
            assetId = submission.assetId,
            summary = "Signed PM Log ${submission.id}: CHWS ${submission.chwsTempC}°C / CHWR ${submission.chwrTempC}°C / ΔP ${submission.filterDeltaPPa} Pa (${submission.passedChecks}/${submission.totalChecks})",
            isOverride = false
        )
    }

    private fun applyP8Write(
        assetId: String,
        pointId: String,
        targetValue: Double,
        duration: RelinquishDuration,
        role: UserRole
    ) {
        val expiresAt = System.currentTimeMillis() + duration.minutes * 60_000L
        var pointLabel = pointId
        var unit = ""
        _snapshot.update { snap ->
            val updated = updatePointInSnapshot(snap, pointId) { pt ->
                pointLabel = pt.label
                unit = pt.unit
                val newSlots = pt.priorityArray.slots.map { slot ->
                    if (slot.level == 8) {
                        slot.copy(value = targetValue, sourceNote = "${role.shortLabel} (${duration.label})")
                    } else slot
                }
                pt.copy(
                    priorityArray = pt.priorityArray.copy(
                        slots = newSlots,
                        p8ExpiresAtEpochMs = expiresAt
                    )
                )
            }
            reconcileEquipmentStates(updated)
        }
        appendAudit(
            assetId = assetId,
            summary = "P8 Manual Override: $pointLabel -> ${formatPointValue(targetValue, unit)} (Auto-relinquish ${duration.label})",
            isOverride = true
        )
    }

    private fun tickPhysics() {
        tickCount++
        val now = System.currentTimeMillis()
        val waveA = sin(tickCount * 0.35)
        val waveB = sin(tickCount * 0.21 + 1.1)
        val waveC = sin(tickCount * 0.47 + 2.3)

        _snapshot.update { snap ->
            val chSp = expireP8IfNeeded(snap.chiller.setpointPoint, now)
            val pumpVfdPt = expireP8IfNeeded(snap.primaryPump.vfdPoint, now)
            val hpSp = expireP8IfNeeded(snap.heatPump.setpointPoint, now)
            val ahuSatPt = expireP8IfNeeded(snap.mainAhu.supplyTempPoint, now)
            val ahuFanPt = expireP8IfNeeded(snap.mainAhu.fanSpeedPoint, now)
            val ahuValvePt = expireP8IfNeeded(snap.mainAhu.coolingValvePoint, now)

            val targetChws = chSp.activeValue
            val chws = round1(targetChws + waveA * 0.12)
            val baseDeltaT = if (lowDeltaTSyndromeActive) 2.9 else 5.3
            val deltaT = round1(baseDeltaT + waveB * 0.12 + (7.0 - targetChws) * 0.12)
            val chwr = round1(chws + deltaT)
            val vfdTarget = pumpVfdPt.activeValue.roundToInt()
            val vfdLive = (vfdTarget + (waveC * 1.2).roundToInt()).coerceIn(35, 100)
            val flowLps = round1(18.4 * (vfdLive / 72.0) + waveA * 0.18)
            val coolingLoadTr = round1((flowLps * 4.186 * deltaT) / 3.517)
            val effBase = if (lowDeltaTSyndromeActive) 1.18 else 1.07
            val effKwPerTr = round2((effBase + waveB * 0.02 + (6.8 - chws) * 0.02).coerceIn(0.88, 1.38))
            val powerKw = round1(coolingLoadTr * effKwPerTr)
            val cop = round2(3.517 / effKwPerTr)
            val loadPct = ((coolingLoadTr / 145.0) * 100.0).roundToInt().coerceIn(25, 100)
            val dischargeTemp = round1((if (ch01DischargeAlarmActive) 42.5 else 37.8) + waveA * 0.35)

            val updatedChiller = snap.chiller.copy(
                chwsTempC = chws,
                chwrTempC = chwr,
                deltaTC = deltaT,
                flowLps = flowLps,
                powerKw = powerKw,
                coolingLoadTr = coolingLoadTr,
                efficiencyKwPerTr = effKwPerTr,
                cop = cop,
                loadPercent = loadPct,
                dischargeTempC = dischargeTemp,
                setpointPoint = chSp
            )

            val updatedPump = snap.primaryPump.copy(
                vfdPercent = vfdLive,
                diffPressureKpa = round1(145.0 * (vfdLive / 72.0) + waveB * 1.5),
                powerKw = round1(14.6 * (vfdLive / 72.0)),
                vfdPoint = pumpVfdPt
            )

            val updatedHp = snap.heatPump.copy(
                supplyTempC = round1(hpSp.activeValue + waveC * 0.2),
                returnTempC = round1(hpSp.activeValue - 6.3 + waveA * 0.15),
                powerKw = round1(24.8 + waveB * 0.6),
                cop = round2(3.85 + waveA * 0.07),
                setpointPoint = hpSp
            )

            val fanLive = (ahuFanPt.activeValue.roundToInt() + (waveA * 1.0).roundToInt()).coerceIn(30, 100)
            val valveLive = (ahuValvePt.activeValue.roundToInt() + (waveB * 1.5).roundToInt()).coerceIn(10, 100)
            val satLive = round1(ahuSatPt.activeValue + waveB * 0.14)
            val staticPa = (245 * (fanLive / 68.0) + waveC * 3.0).roundToInt().coerceIn(140, 340)
            val filterDp = if (ahuFilterAlarmActive) (280 + (waveA * 3.0).roundToInt()) else (210 + (waveA * 3.0).roundToInt())

            val updatedAhu = snap.mainAhu.copy(
                supplyAirTempC = satLive,
                returnAirTempC = round1(23.4 + waveC * 0.15),
                staticPressurePa = staticPa,
                fanSpeedPercent = fanLive,
                oaDamperPercent = (22 + (waveB * 1.0).roundToInt()).coerceIn(15, 40),
                coolingValvePercent = valveLive,
                filterDeltaPPa = filterDp,
                supplyTempPoint = ahuSatPt,
                fanSpeedPoint = ahuFanPt,
                coolingValvePoint = ahuValvePt
            )

            val updatedZones = snap.zones.map { zone ->
                when (zone.id) {
                    "CORE_OT" -> zone.copy(
                        tempC = round1(20.8 + waveA * 0.1),
                        rhPercent = (48 + (waveB * 1.0).roundToInt()).coerceIn(44, 52),
                        vavDamperPercent = (74 + (waveA * 2).roundToInt()).coerceIn(40, 100)
                    )
                    "NORTH_ICU" -> zone.copy(
                        tempC = round1(22.4 + waveB * 0.12),
                        rhPercent = (51 + (waveC * 1.0).roundToInt()).coerceIn(46, 56),
                        vavDamperPercent = (62 + (waveB * 2).roundToInt()).coerceIn(35, 100)
                    )
                    "SOUTH_NICU" -> zone.copy(
                        tempC = round1(23.1 + waveC * 0.1),
                        rhPercent = when {
                            nicuHighRhFault -> (64 + (waveA * 1.0).roundToInt()).coerceIn(63, 66)
                            nicuLowRhFault -> (41 + (waveA * 1.0).roundToInt()).coerceIn(39, 43)
                            else -> (54 + (waveA * 1.0).roundToInt()).coerceIn(49, 57)
                        },
                        vavDamperPercent = (66 + (waveC * 2).roundToInt()).coerceIn(35, 100)
                    )
                    "EAST_BMT" -> zone.copy(
                        tempC = round1(21.9 + waveA * 0.1),
                        rhPercent = (46 + (waveB * 1.0).roundToInt()).coerceIn(42, 50),
                        vavDamperPercent = (70 + (waveA * 2).roundToInt()).coerceIn(40, 100)
                    )
                    "WEST_OPD" -> zone.copy(
                        tempC = round1(24.6 + waveB * 0.1),
                        rhPercent = (58 + (waveC * 1.0).roundToInt()).coerceIn(55, 60),
                        vavDamperPercent = (78 + (waveB * 2).roundToInt()).coerceIn(45, 95)
                    )
                    else -> zone
                }
            }

            val updatedVavs = snap.terminalVavs.map { vav ->
                val linkedZone = updatedZones.firstOrNull { it.id == vav.zoneId }
                val isFault = linkedZone?.activeAlarmPriority != null
                vav.copy(
                    damperPercent = linkedZone?.vavDamperPercent ?: vav.damperPercent,
                    reheatValvePercent = linkedZone?.reheatValvePercent ?: vav.reheatValvePercent,
                    state = if (isFault) EquipmentRunState.FAULT else EquipmentRunState.RUNNING
                )
            }

            val updatedAlarms = syncDynamicAlarms(
                existing = snap.alarms,
                chiller = updatedChiller,
                ahu = updatedAhu,
                zones = updatedZones,
                chillerLocked = ch01MinOffLock
            )

            reconcileEquipmentStates(
                snap.copy(
                    timestampEpochMs = now,
                    chiller = updatedChiller,
                    primaryPump = updatedPump,
                    heatPump = updatedHp,
                    mainAhu = updatedAhu,
                    zones = updatedZones,
                    terminalVavs = updatedVavs,
                    alarms = updatedAlarms
                )
            )
        }
    }

    private fun buildLowDeltaTRootCauseAlarm(deltaTC: Double, existing: BmsAlarm?): BmsAlarm {
        val dtText = "ΔT = ${String.format(Locale.US, "%.1f", deltaTC)}°C"
        val children = listOf(
            BmsAlarm(
                id = "ALM-CHILD-WEST-OPD",
                assetId = "WEST_OPD",
                title = "West OPD/Ward – High Cooling Demand",
                subsystem = "Suppressed Downstream Warning · VAV-105 92%",
                measuredValue = "24.6°C",
                limitValue = "SP 24.0°C",
                priority = AlarmPriority.P3_MEDIUM,
                timestamp = "09:35 AM",
                isRootCause = false,
                parentAlarmId = "ALM-CH01-LOW-DT"
            ),
            BmsAlarm(
                id = "ALM-CHILD-NORTH-ICU",
                assetId = "NORTH_ICU",
                title = "North General ICU – Cooling Coil Approach Lag",
                subsystem = "Suppressed Downstream Warning · AHU-01 CCV 88%",
                measuredValue = "22.4°C",
                limitValue = "Target 22.0°C",
                priority = AlarmPriority.P3_MEDIUM,
                timestamp = "09:34 AM",
                isRootCause = false,
                parentAlarmId = "ALM-CH01-LOW-DT"
            ),
            BmsAlarm(
                id = "ALM-CHILD-SOUTH-NICU",
                assetId = "SOUTH_NICU",
                title = "South NICU – VAV-103 Reheat Compensation Active",
                subsystem = "Suppressed Downstream Warning · Low Coil ΔT",
                measuredValue = "14.8°C SAT",
                limitValue = "Design 14.0°C",
                priority = AlarmPriority.P3_MEDIUM,
                timestamp = "09:33 AM",
                isRootCause = false,
                parentAlarmId = "ALM-CH01-LOW-DT"
            )
        )
        return (existing ?: BmsAlarm(
            id = "ALM-CH01-LOW-DT",
            assetId = "CH-01",
            title = "Low Chilled Water ΔT Syndrome — CH-01, $dtText",
            subsystem = "Chiller Plant FDD · Primary Loop",
            measuredValue = dtText,
            limitValue = "Min ΔT 4.5°C",
            priority = AlarmPriority.P2_HIGH,
            timestamp = "09:37 AM",
            isRootCause = true,
            suppressedChildren = children
        )).copy(
            title = "Low Chilled Water ΔT Syndrome — CH-01, $dtText",
            measuredValue = dtText,
            suppressedChildren = children
        )
    }

    private fun syncDynamicAlarms(
        existing: List<BmsAlarm>,
        chiller: ChillerUnit,
        ahu: AhuUnit,
        zones: List<ClinicalZone>,
        chillerLocked: Boolean
    ): List<BmsAlarm> {
        val byId = existing.associateBy { it.id }.toMutableMap()

        if (lowDeltaTSyndromeActive) {
            byId["ALM-CH01-LOW-DT"] = buildLowDeltaTRootCauseAlarm(chiller.deltaTC, byId["ALM-CH01-LOW-DT"])
        } else {
            byId.remove("ALM-CH01-LOW-DT")
        }

        if (ch01DischargeAlarmActive) {
            val prev = byId["ALM-CH01-DISC"]
            byId["ALM-CH01-DISC"] = (prev ?: BmsAlarm(
                id = "ALM-CH01-DISC",
                assetId = "CH-01",
                title = "CH-01 – High Discharge Temperature",
                subsystem = "Chiller Plant",
                measuredValue = "${chiller.dischargeTempC}°C",
                limitValue = "40°C",
                priority = AlarmPriority.P1_CRITICAL,
                timestamp = "09:38 AM",
                isRootCause = true
            )).copy(measuredValue = "${chiller.dischargeTempC}°C")
        } else {
            byId.remove("ALM-CH01-DISC")
        }

        if (ahuFilterAlarmActive) {
            val prev = byId["ALM-AHU01-DP"]
            byId["ALM-AHU01-DP"] = (prev ?: BmsAlarm(
                id = "ALM-AHU01-DP",
                assetId = "AHU-01",
                title = "AHU-01 – Filter ΔP High",
                subsystem = "Air Handling",
                measuredValue = "${ahu.filterDeltaPPa} Pa",
                limitValue = "250 Pa",
                priority = AlarmPriority.P2_HIGH,
                timestamp = "09:36 AM",
                isRootCause = true
            )).copy(measuredValue = "${ahu.filterDeltaPPa} Pa")
        } else {
            byId.remove("ALM-AHU01-DP")
        }

        if (vavSupplyAlarmActive) {
            val prev = byId["ALM-VAV03-LOW"]
            byId["ALM-VAV03-LOW"] = prev ?: BmsAlarm(
                id = "ALM-VAV03-LOW",
                assetId = "SOUTH_NICU",
                title = "VAV-03 – Supply Air Low",
                subsystem = "South Zone",
                measuredValue = "14.8°C",
                limitValue = "Target: 16°C",
                priority = AlarmPriority.P3_MEDIUM,
                timestamp = "09:32 AM",
                isRootCause = false
            )
        } else {
            byId.remove("ALM-VAV03-LOW")
        }

        if (pumpRuntimeInfoActive) {
            val prev = byId["ALM-CHWP01-RUN"]
            byId["ALM-CHWP01-RUN"] = prev ?: BmsAlarm(
                id = "ALM-CHWP01-RUN",
                assetId = "CHWP-01",
                title = "Pump CHWP-01 – Running Long",
                subsystem = "> 8 hrs continuous operation",
                measuredValue = "8.4 hrs",
                limitValue = "8.0 hrs",
                priority = AlarmPriority.P4_INFO,
                timestamp = "08:50 AM",
                isRootCause = false
            )
        } else {
            byId.remove("ALM-CHWP01-RUN")
        }

        val nicuZone = zones.firstOrNull { it.id == "SOUTH_NICU" }
        if (nicuHighRhFault && nicuZone != null) {
            val prev = byId["ALM-NICU-RH-HIGH"]
            byId["ALM-NICU-RH-HIGH"] = (prev ?: BmsAlarm(
                id = "ALM-NICU-RH-HIGH",
                assetId = "SOUTH_NICU",
                title = "South NICU – High Humidity (>62% RH) P1 Critical",
                subsystem = "South NICU · ASHRAE 170 Envelope Breach",
                measuredValue = "${nicuZone.rhPercent}% RH",
                limitValue = "Max 60% RH",
                priority = AlarmPriority.P1_CRITICAL,
                timestamp = nowTime(),
                isRootCause = true
            )).copy(measuredValue = "${nicuZone.rhPercent}% RH")
        } else {
            byId.remove("ALM-NICU-RH-HIGH")
        }

        if (nicuLowRhFault && nicuZone != null) {
            val prev = byId["ALM-NICU-RH"]
            byId["ALM-NICU-RH"] = (prev ?: BmsAlarm(
                id = "ALM-NICU-RH",
                assetId = "SOUTH_NICU",
                title = "South NICU – Humidity Below ASHRAE Floor",
                subsystem = "South NICU · Clinical Zone",
                measuredValue = "${nicuZone.rhPercent}% RH",
                limitValue = "45–60% RH",
                priority = AlarmPriority.P1_CRITICAL,
                timestamp = nowTime(),
                isRootCause = true
            )).copy(measuredValue = "${nicuZone.rhPercent}% RH")
        } else {
            byId.remove("ALM-NICU-RH")
        }

        if (chillerLocked) {
            val prev = byId["ALM-CH01-P6"]
            byId["ALM-CH01-P6"] = prev ?: BmsAlarm(
                id = "ALM-CH01-P6",
                assetId = "CH-01",
                title = "CH-01 – P6 Min-Off Safety Lock Active",
                subsystem = "Chiller Plant · BACnet P6",
                measuredValue = "P6 Locked (7.5°C)",
                limitValue = "Auto P12/P16",
                priority = AlarmPriority.P2_HIGH,
                timestamp = nowTime(),
                isRootCause = true
            )
        } else {
            byId.remove("ALM-CH01-P6")
        }

        return byId.values.sortedWith(
            compareBy<BmsAlarm> { it.isAcknowledged }
                .thenByDescending { it.suppressedChildren.isNotEmpty() }
                .thenBy { it.priority.ordinal }
        )
    }

    private fun reconcileEquipmentStates(snap: BuildingSnapshot): BuildingSnapshot {
        val chState = when {
            snap.chiller.setpointPoint.priorityArray.higherPriorityLockSlot != null -> EquipmentRunState.FAULT
            snap.chiller.setpointPoint.priorityArray.hasManualP8 -> EquipmentRunState.MANUAL_OVERRIDE
            else -> EquipmentRunState.RUNNING
        }
        val pumpState = when {
            snap.primaryPump.vfdPoint.priorityArray.hasManualP8 -> EquipmentRunState.MANUAL_OVERRIDE
            else -> EquipmentRunState.RUNNING
        }
        val hpState = when {
            snap.heatPump.setpointPoint.priorityArray.hasManualP8 -> EquipmentRunState.MANUAL_OVERRIDE
            else -> EquipmentRunState.RUNNING
        }
        val ahuHasP8 = snap.mainAhu.supplyTempPoint.priorityArray.hasManualP8 ||
            snap.mainAhu.fanSpeedPoint.priorityArray.hasManualP8 ||
            snap.mainAhu.coolingValvePoint.priorityArray.hasManualP8
        val ahuState = when {
            ahuHasP8 -> EquipmentRunState.MANUAL_OVERRIDE
            else -> EquipmentRunState.RUNNING
        }

        return snap.copy(
            chiller = snap.chiller.copy(state = chState),
            primaryPump = snap.primaryPump.copy(state = pumpState),
            heatPump = snap.heatPump.copy(state = hpState),
            mainAhu = snap.mainAhu.copy(state = ahuState)
        )
    }

    private fun expireP8IfNeeded(point: ControllablePoint, now: Long): ControllablePoint {
        val exp = point.priorityArray.p8ExpiresAtEpochMs ?: return point
        if (now < exp) return point
        val cleared = point.priorityArray.slots.map { slot ->
            if (slot.level == 8) slot.copy(value = null, sourceNote = "") else slot
        }
        return point.copy(
            priorityArray = point.priorityArray.copy(slots = cleared, p8ExpiresAtEpochMs = null)
        )
    }

    private fun findPoint(snap: BuildingSnapshot, pointId: String): ControllablePoint? {
        return listOf(
            snap.chiller.setpointPoint,
            snap.primaryPump.vfdPoint,
            snap.heatPump.setpointPoint,
            snap.mainAhu.supplyTempPoint,
            snap.mainAhu.fanSpeedPoint,
            snap.mainAhu.coolingValvePoint
        ).firstOrNull { it.id == pointId }
    }

    private fun updatePointInSnapshot(
        snap: BuildingSnapshot,
        pointId: String,
        transform: (ControllablePoint) -> ControllablePoint
    ): BuildingSnapshot {
        return snap.copy(
            chiller = if (snap.chiller.setpointPoint.id == pointId) {
                snap.chiller.copy(setpointPoint = transform(snap.chiller.setpointPoint))
            } else snap.chiller,
            primaryPump = if (snap.primaryPump.vfdPoint.id == pointId) {
                snap.primaryPump.copy(vfdPoint = transform(snap.primaryPump.vfdPoint))
            } else snap.primaryPump,
            heatPump = if (snap.heatPump.setpointPoint.id == pointId) {
                snap.heatPump.copy(setpointPoint = transform(snap.heatPump.setpointPoint))
            } else snap.heatPump,
            mainAhu = snap.mainAhu.copy(
                supplyTempPoint = if (snap.mainAhu.supplyTempPoint.id == pointId) {
                    transform(snap.mainAhu.supplyTempPoint)
                } else snap.mainAhu.supplyTempPoint,
                fanSpeedPoint = if (snap.mainAhu.fanSpeedPoint.id == pointId) {
                    transform(snap.mainAhu.fanSpeedPoint)
                } else snap.mainAhu.fanSpeedPoint,
                coolingValvePoint = if (snap.mainAhu.coolingValvePoint.id == pointId) {
                    transform(snap.mainAhu.coolingValvePoint)
                } else snap.mainAhu.coolingValvePoint
            )
        )
    }

    private fun appendAudit(assetId: String, summary: String, isOverride: Boolean = false) {
        val entry = AuditLogEntry(
            id = "AUD-${System.currentTimeMillis() % 1000000}",
            timestamp = nowTime(),
            role = _activeRole.value,
            assetId = assetId,
            summary = summary,
            isOverrideAction = isOverride
        )
        _snapshot.update { snap ->
            snap.copy(auditLog = (listOf(entry) + snap.auditLog).take(40))
        }
    }

    private fun createBacnetSlots(
        p12AiValue: Double? = null,
        p16ScheduleValue: Double,
        p12Note: String = "AI Plant Optimizer",
        p16Note: String = "Hospital 24x7 Clinical Schedule"
    ): List<BacnetPrioritySlot> {
        val names = mapOf(
            1 to "Manual Life Safety",
            2 to "Auto Life Safety",
            3 to "Available",
            4 to "Available",
            5 to "Critical Equip Control",
            6 to "Min On/Off Lock",
            7 to "Available",
            8 to "Manual Operator",
            9 to "Available",
            10 to "Available",
            11 to "Available",
            12 to "AI Optimizer",
            13 to "Demand Limit",
            14 to "Available",
            15 to "Available",
            16 to "Schedule"
        )
        return (1..16).map { level ->
            when (level) {
                12 -> BacnetPrioritySlot(level, names[level]!!, p12AiValue, if (p12AiValue != null) p12Note else "")
                16 -> BacnetPrioritySlot(level, names[level]!!, p16ScheduleValue, p16Note)
                else -> BacnetPrioritySlot(level, names[level]!!, null)
            }
        }
    }

    private fun createInitialSnapshot(): BuildingSnapshot {
        val chPoint = ControllablePoint(
            id = "CH01_CHWS_SP",
            assetId = "CH-01",
            label = "Leaving Water Setpoint",
            unit = "°C",
            minValue = 6.0,
            maxValue = 8.0,
            step = 0.2,
            priorityArray = BacnetPriorityArray(
                pointId = "CH01_CHWS_SP",
                unit = "°C",
                slots = createBacnetSlots(p12AiValue = 6.8, p16ScheduleValue = 7.0)
            )
        )
        val pumpPoint = ControllablePoint(
            id = "CHWP01_VFD_CMD",
            assetId = "CHWP-01",
            label = "Primary Pump VFD Speed",
            unit = "%",
            minValue = 40.0,
            maxValue = 100.0,
            step = 2.0,
            priorityArray = BacnetPriorityArray(
                pointId = "CHWP01_VFD_CMD",
                unit = "%",
                slots = createBacnetSlots(p12AiValue = 72.0, p16ScheduleValue = 75.0)
            )
        )
        val hpPoint = ControllablePoint(
            id = "HP01_HW_SP",
            assetId = "HP-01",
            label = "DHW Supply Temp Setpoint",
            unit = "°C",
            minValue = 48.0,
            maxValue = 60.0,
            step = 0.5,
            priorityArray = BacnetPriorityArray(
                pointId = "HP01_HW_SP",
                unit = "°C",
                slots = createBacnetSlots(p12AiValue = null, p16ScheduleValue = 54.5)
            )
        )
        val ahuSatPoint = ControllablePoint(
            id = "AHU01_SAT_SP",
            assetId = "AHU-01",
            label = "Supply Air Temp Setpoint",
            unit = "°C",
            minValue = 12.0,
            maxValue = 17.5,
            step = 0.2,
            priorityArray = BacnetPriorityArray(
                pointId = "AHU01_SAT_SP",
                unit = "°C",
                slots = createBacnetSlots(p12AiValue = 14.2, p16ScheduleValue = 14.5)
            )
        )
        val ahuFanPoint = ControllablePoint(
            id = "AHU01_FAN_CMD",
            assetId = "AHU-01",
            label = "Supply Fan Speed",
            unit = "%",
            minValue = 40.0,
            maxValue = 100.0,
            step = 2.0,
            priorityArray = BacnetPriorityArray(
                pointId = "AHU01_FAN_CMD",
                unit = "%",
                slots = createBacnetSlots(p12AiValue = 68.0, p16ScheduleValue = 70.0)
            )
        )
        val ahuValvePoint = ControllablePoint(
            id = "AHU01_CCV_CMD",
            assetId = "AHU-01",
            label = "Cooling Coil Valve",
            unit = "%",
            minValue = 15.0,
            maxValue = 100.0,
            step = 2.0,
            priorityArray = BacnetPriorityArray(
                pointId = "AHU01_CCV_CMD",
                unit = "%",
                slots = createBacnetSlots(p12AiValue = 64.0, p16ScheduleValue = 60.0)
            )
        )

        val zones = listOf(
            ClinicalZone(
                id = "CORE_OT",
                code = "CORE · OT / ICU",
                shortTitle = "Core Surgical OT/ICU",
                boptestZoneId = "BOPTEST-Z1-CORE",
                tempC = 20.8,
                tempMinC = 19.0,
                tempMaxC = 22.0,
                rhPercent = 48,
                rhMinPercent = 40,
                rhMaxPercent = 55,
                pressurePa = 18.0,
                coolingSetpointC = 20.5,
                vavDamperPercent = 74,
                reheatValvePercent = 12,
                ashraeStandard = "ASHRAE 170 Operating Room (Pos +15 Pa)",
                tempHistory24h = listOf(20.6f, 20.7f, 20.5f, 20.8f, 21.0f, 20.9f, 20.7f, 20.8f, 20.9f, 20.8f, 20.7f, 20.8f),
                rhHistory24h = listOf(47f, 48f, 48f, 49f, 50f, 49f, 48f, 47f, 48f, 49f, 48f, 48f)
            ),
            ClinicalZone(
                id = "NORTH_ICU",
                code = "NORTH · General ICU",
                shortTitle = "North General ICU",
                boptestZoneId = "BOPTEST-Z2-NORTH",
                tempC = 22.4,
                tempMinC = 21.0,
                tempMaxC = 24.0,
                rhPercent = 51,
                rhMinPercent = 40,
                rhMaxPercent = 60,
                pressurePa = 6.0,
                coolingSetpointC = 22.5,
                vavDamperPercent = 62,
                reheatValvePercent = 8,
                ashraeStandard = "ASHRAE 170 Intensive Care (6 ACH)",
                tempHistory24h = listOf(22.1f, 22.2f, 22.3f, 22.5f, 22.6f, 22.4f, 22.3f, 22.4f, 22.5f, 22.4f, 22.3f, 22.4f),
                rhHistory24h = listOf(50f, 51f, 52f, 51f, 53f, 52f, 51f, 50f, 51f, 52f, 51f, 51f)
            ),
            ClinicalZone(
                id = "SOUTH_NICU",
                code = "SOUTH · NICU",
                shortTitle = "South NICU",
                boptestZoneId = "BOPTEST-Z3-SOUTH",
                tempC = 23.1,
                tempMinC = 22.0,
                tempMaxC = 25.0,
                rhPercent = 54,
                rhMinPercent = 45,
                rhMaxPercent = 60,
                pressurePa = 8.0,
                coolingSetpointC = 23.0,
                vavDamperPercent = 66,
                reheatValvePercent = 18,
                ashraeStandard = "ASHRAE 170 Neonatal ICU (RH 45–60%)",
                tempHistory24h = listOf(23.0f, 23.1f, 23.2f, 23.1f, 23.3f, 23.2f, 23.0f, 23.1f, 23.2f, 23.1f, 23.0f, 23.1f),
                rhHistory24h = listOf(53f, 54f, 55f, 54f, 53f, 54f, 55f, 54f, 53f, 54f, 54f, 54f)
            ),
            ClinicalZone(
                id = "EAST_BMT",
                code = "EAST · BMT Isolation",
                shortTitle = "East BMT Isolation",
                boptestZoneId = "BOPTEST-Z4-EAST",
                tempC = 21.9,
                tempMinC = 20.0,
                tempMaxC = 23.0,
                rhPercent = 46,
                rhMinPercent = 35,
                rhMaxPercent = 55,
                pressurePa = 15.0,
                coolingSetpointC = 22.0,
                vavDamperPercent = 70,
                reheatValvePercent = 10,
                ashraeStandard = "ASHRAE 170 Protective Env (12 ACH, +15 Pa)",
                tempHistory24h = listOf(21.8f, 21.9f, 21.7f, 21.8f, 22.0f, 21.9f, 21.8f, 21.9f, 22.0f, 21.9f, 21.8f, 21.9f),
                rhHistory24h = listOf(45f, 46f, 47f, 46f, 45f, 46f, 47f, 46f, 46f, 45f, 46f, 46f)
            ),
            ClinicalZone(
                id = "WEST_OPD",
                code = "WEST · OPD / Ward",
                shortTitle = "West OPD/Ward",
                boptestZoneId = "BOPTEST-Z5-WEST",
                tempC = 24.6,
                tempMinC = 21.0,
                tempMaxC = 25.0,
                rhPercent = 58,
                rhMinPercent = 30,
                rhMaxPercent = 60,
                pressurePa = 0.0,
                coolingSetpointC = 24.0,
                vavDamperPercent = 78,
                reheatValvePercent = 0,
                ashraeStandard = "NABH General Ward (21–25°C, ≤60% RH)",
                tempHistory24h = listOf(23.5f, 23.7f, 23.9f, 24.1f, 24.3f, 24.4f, 24.5f, 24.6f, 24.5f, 24.6f, 24.7f, 24.6f),
                rhHistory24h = listOf(52f, 53f, 54f, 55f, 56f, 57f, 57f, 58f, 58f, 59f, 58f, 58f)
            )
        )

        val vavs = listOf(
            TerminalVavUnit("VAV-101", "Core OT Terminal Box", "CORE_OT", EquipmentRunState.RUNNING, 74, 12, 1420, 20.5),
            TerminalVavUnit("VAV-102", "North ICU Terminal Box", "NORTH_ICU", EquipmentRunState.RUNNING, 62, 8, 980, 22.5),
            TerminalVavUnit("VAV-103", "South NICU Terminal Box", "SOUTH_NICU", EquipmentRunState.RUNNING, 66, 18, 860, 23.0),
            TerminalVavUnit("VAV-104", "East BMT Isolation Box", "EAST_BMT", EquipmentRunState.RUNNING, 70, 10, 1180, 22.0),
            TerminalVavUnit("VAV-105", "West OPD/Ward Box", "WEST_OPD", EquipmentRunState.RUNNING, 78, 0, 1140, 24.0)
        )

        val initialAlarms = listOf(
            buildLowDeltaTRootCauseAlarm(2.9, null),
            BmsAlarm(
                id = "ALM-CH01-DISC",
                assetId = "CH-01",
                title = "CH-01 – High Discharge Temperature",
                subsystem = "Chiller Plant",
                measuredValue = "42.5°C",
                limitValue = "40°C",
                priority = AlarmPriority.P1_CRITICAL,
                timestamp = "09:38 AM",
                isRootCause = true
            ),
            BmsAlarm(
                id = "ALM-AHU01-DP",
                assetId = "AHU-01",
                title = "AHU-01 – Filter ΔP High",
                subsystem = "Air Handling",
                measuredValue = "280 Pa",
                limitValue = "250 Pa",
                priority = AlarmPriority.P2_HIGH,
                timestamp = "09:36 AM",
                isRootCause = true
            ),
            BmsAlarm(
                id = "ALM-VAV03-LOW",
                assetId = "SOUTH_NICU",
                title = "VAV-03 – Supply Air Low",
                subsystem = "South Zone",
                measuredValue = "14.8°C",
                limitValue = "Target: 16°C",
                priority = AlarmPriority.P3_MEDIUM,
                timestamp = "09:32 AM",
                isRootCause = false
            ),
            BmsAlarm(
                id = "ALM-CHWP01-RUN",
                assetId = "CHWP-01",
                title = "Pump CHWP-01 – Running Long",
                subsystem = "> 8 hrs continuous operation",
                measuredValue = "8.4 hrs",
                limitValue = "8.0 hrs",
                priority = AlarmPriority.P4_INFO,
                timestamp = "08:50 AM",
                isRootCause = false
            )
        )

        val workOrders = listOf(
            WorkOrder(
                id = "WO-4081",
                assetId = "AHU-01",
                title = "Replace Final HEPA Bank (Bank B)",
                description = "Differential pressure reached 280 Pa above 250 Pa clinical changeover threshold.",
                priority = AlarmPriority.P2_HIGH,
                assignee = "R. Deshmukh · HVAC Tech",
                status = WorkOrderStatus.OPEN,
                createdAt = "09:36 AM",
                photoLabel = "HEPA_BankB_Gauge.jpg"
            ),
            WorkOrder(
                id = "WO-4082",
                assetId = "CH-01",
                title = "Inspect CH-01 Low ΔT Bypass Valve",
                description = "Chilled water ΔT dropped to 2.9°C; verify 3-way coil bypass and condenser discharge loop.",
                priority = AlarmPriority.P1_CRITICAL,
                assignee = "S. Kulkarni · Plant Eng",
                status = WorkOrderStatus.IN_PROGRESS,
                createdAt = "09:38 AM"
            ),
            WorkOrder(
                id = "WO-4080",
                assetId = "VAV-101",
                title = "Calibrate Core OT Reheat Actuator",
                description = "Surgical suite occupied until 16:00; deferred pending OT turnover window.",
                priority = AlarmPriority.P3_MEDIUM,
                assignee = "A. Nair · Field Mech",
                status = WorkOrderStatus.NO_ACCESS,
                createdAt = "08:10 AM"
            ),
            WorkOrder(
                id = "WO-4079",
                assetId = "CHWP-01",
                title = "Verify Primary Pump Bearing Vibration",
                description = "Completed quarterly vibration check; RMS 1.4 mm/s within ISO 10816 Zone A.",
                priority = AlarmPriority.P4_INFO,
                assignee = "A. Nair · Field Mech",
                status = WorkOrderStatus.CLOSED,
                createdAt = "Yesterday"
            )
        )

        val initialPmLogs = listOf(
            PmChecklistSubmission(
                id = "PM-9021",
                checklistTitle = "CH-01 Daily Chiller Log & Coil Inspection",
                assetId = "CH-01",
                chwsTempC = 6.8,
                chwrTempC = 12.1,
                approachTempC = 1.6,
                filterDeltaPPa = 218,
                passedChecks = 4,
                totalChecks = 4,
                signedByRole = UserRole.PLANT_ENGINEER,
                signedAt = "Yesterday · 07:30 AM"
            )
        )

        val audit = listOf(
            AuditLogEntry(
                id = "AUD-001",
                timestamp = "09:15 AM",
                role = UserRole.PLANT_ENGINEER,
                assetId = "CH-01",
                summary = "AI Optimizer P12 engaged CHWS reset to 6.8°C (COP 3.29)",
                isOverrideAction = false
            ),
            AuditLogEntry(
                id = "AUD-002",
                timestamp = "09:37 AM",
                role = UserRole.FACILITY_ADMIN,
                assetId = "CH-01",
                summary = "FDD Engine grouped 3 downstream zone warnings under Low ΔT Syndrome",
                isOverrideAction = false
            )
        )

        return BuildingSnapshot(
            timestampEpochMs = System.currentTimeMillis(),
            chiller = ChillerUnit(deltaTC = 2.9, chwrTempC = 9.7, dischargeTempC = 42.5, setpointPoint = chPoint),
            primaryPump = PumpUnit(vfdPoint = pumpPoint),
            heatPump = HeatPumpUnit(setpointPoint = hpPoint),
            mainAhu = AhuUnit(
                filterDeltaPPa = 280,
                supplyTempPoint = ahuSatPoint,
                fanSpeedPoint = ahuFanPoint,
                coolingValvePoint = ahuValvePoint
            ),
            zones = zones,
            terminalVavs = vavs,
            alarms = initialAlarms,
            workOrders = workOrders,
            pmLogs = initialPmLogs,
            auditLog = audit,
            // Alarms & Trends primary screenshot curves (20°C..50°C axis)
            trendChws24h = listOf(30.4f, 32.8f, 33.9f, 34.4f, 33.1f, 35.6f, 35.2f, 38.4f, 42.5f, 39.2f, 37.8f, 36.4f, 38.2f),
            trendZoneAvg24h = listOf(25.1f, 25.8f, 26.5f, 26.2f, 27.0f, 27.6f, 29.8f, 31.2f, 31.4f, 30.8f, 30.9f, 29.4f, 28.8f),
            // Analytics multi-series curves
            trendChwsWater24h = listOf(6.7f, 6.8f, 6.8f, 6.9f, 6.7f, 6.8f, 6.9f, 6.8f, 6.8f, 6.9f, 6.8f, 6.7f, 6.8f),
            trendChwrWater24h = listOf(12.0f, 12.1f, 12.2f, 11.9f, 11.6f, 11.2f, 10.6f, 10.1f, 9.7f, 10.4f, 11.4f, 11.9f, 12.1f),
            trendEfficiencyKwPerTr24h = listOf(0.98f, 0.99f, 1.01f, 1.03f, 1.05f, 1.09f, 1.14f, 1.19f, 1.22f, 1.16f, 1.10f, 1.06f, 1.07f),
            trendComfortCompliance24h = listOf(100f, 100f, 100f, 100f, 96f, 95f, 92f, 88f, 90f, 94f, 98f, 100f, 100f),
            trendPowerKw24h = listOf(92f, 94f, 96f, 99f, 105f, 110f, 114f, 112f, 111f, 113f, 112f, 110f, 108f)
        )
    }

    private fun nowTime(): String = timeFormat.format(Date())
    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun formatPointValue(v: Double, unit: String): String =
        if (unit == "%") "${v.roundToInt()}%" else String.format(Locale.US, "%.1f%s", v, unit)
}
