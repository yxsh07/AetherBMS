package com.example.data.remote

import com.example.data.mock.MockHospitalBmsRepository
import com.example.domain.model.AlarmPriority
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ConnectionMode
import com.example.domain.model.FaultScenario
import com.example.domain.model.FloorEquipmentItem
import com.example.domain.model.FloorSummary
import com.example.domain.model.OfflineCommand
import com.example.domain.model.PmChecklistSubmission
import com.example.domain.model.RelinquishDuration
import com.example.domain.model.ShiftAttendanceState
import com.example.domain.model.TelemetryFreshness
import com.example.domain.model.UserRole
import com.example.domain.model.WorkOrder
import com.example.domain.model.WorkOrderStatus
import com.example.domain.repository.BmsRepository
import com.example.local.BmsSettingsStorage
import com.example.local.CachedSnapshotEntity
import com.example.local.OfflineOutboxDao
import com.example.local.OfflineSyncQueueItem
import com.example.local.OutboxSyncWorker
import com.example.local.PendingAckEntity
import com.example.local.PendingPmLogEntity
import com.example.local.PendingTicketEntity
import com.example.local.SyncEntityType
import com.example.local.SyncItemStatus
import com.example.network.AetherBmsApiService
import com.example.network.AttendanceRequestDto
import com.example.network.BackendSettingsConfig
import com.example.network.BmsApiException
import com.example.network.BmsNetworkJson
import com.example.network.BmsTelemetryWebSocketClient
import com.example.network.BuildingSnapshotDto
import com.example.network.LoginRequestDto
import com.example.network.NetworkConnectivityObserver
import com.example.network.PointOverrideRequestDto
import com.example.network.PointRelinquishRequestDto
import com.example.network.WebSocketConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RemoteHospitalBmsRepository(
    private val apiService: AetherBmsApiService,
    private val webSocketClient: BmsTelemetryWebSocketClient,
    private val outboxDao: OfflineOutboxDao,
    private val settingsStorage: BmsSettingsStorage,
    private val connectivityObserver: NetworkConnectivityObserver,
    private val scheduleSyncWork: () -> Unit,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    baselineSnapshot: BuildingSnapshot = MockHospitalBmsRepository(enableSimulationLoop = false).snapshot.value
) : BmsRepository {

    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)

    private val _snapshot = MutableStateFlow(baselineSnapshot)
    override val snapshot: StateFlow<BuildingSnapshot> = _snapshot.asStateFlow()

    private val _connectionMode = MutableStateFlow(ConnectionMode.LIVE_SIM)
    override val connectionMode: StateFlow<ConnectionMode> = _connectionMode.asStateFlow()

    private val _activeRole = MutableStateFlow(UserRole.PLANT_ENGINEER)
    override val activeRole: StateFlow<UserRole> = _activeRole.asStateFlow()

    // Equipment commands must NEVER queue offline
    private val _offlineQueue = MutableStateFlow<List<OfflineCommand>>(emptyList())
    override val offlineQueue: StateFlow<List<OfflineCommand>> = _offlineQueue.asStateFlow()

    private val _shiftAttendance = MutableStateFlow(ShiftAttendanceState())
    override val shiftAttendance: StateFlow<ShiftAttendanceState> = _shiftAttendance.asStateFlow()

    private val _backendConfig = MutableStateFlow(BackendSettingsConfig(useLiveCloudServer = true))
    override val backendConfig: StateFlow<BackendSettingsConfig> = _backendConfig.asStateFlow()

    private val _lastSuccessfulUpdateEpochMs = MutableStateFlow<Long?>(null)
    override val lastSuccessfulUpdateEpochMs: StateFlow<Long?> = _lastSuccessfulUpdateEpochMs.asStateFlow()

    override val webSocketState: StateFlow<WebSocketConnectionState> = webSocketClient.connectionState

    private val _authStatusLabel = MutableStateFlow("Not authenticated")
    override val authStatusLabel: StateFlow<String> = _authStatusLabel.asStateFlow()

    private val _availableFloors = MutableStateFlow<List<FloorSummary>>(emptyList())
    override val availableFloors: StateFlow<List<FloorSummary>> = _availableFloors.asStateFlow()

    private val _selectedFloorCode = MutableStateFlow("1F")
    override val selectedFloorCode: StateFlow<String> = _selectedFloorCode.asStateFlow()

    private val _floorEquipment = MutableStateFlow<List<FloorEquipmentItem>>(emptyList())
    override val floorEquipment: StateFlow<List<FloorEquipmentItem>> = _floorEquipment.asStateFlow()

    private var baseSnapshotCache: BuildingSnapshot? = null

    private val _cachedDeviceStatus = MutableStateFlow("LIVE")
    private var liveActive = false
    private var activeJwtToken: String? = null
    private var trendRange = "24h"
    private var latestTrends = LiveTrendSeriesBundle()
    private val extraPmLogs = mutableListOf<PmChecklistSubmission>()
    private val extraAuditLogs = mutableListOf<AuditLogEntry>()
    private var streamJobs: MutableList<Job> = mutableListOf()

    override val syncQueue: StateFlow<List<OfflineSyncQueueItem>> = combine(
        outboxDao.observePendingAcks(),
        outboxDao.observePendingTickets(),
        outboxDao.observePendingPmLogs()
    ) { acks, tickets, pmLogs ->
        val mappedAcks = acks.map {
            OfflineSyncQueueItem(
                id = it.id,
                entityType = SyncEntityType.ALARM_ACK,
                targetId = it.alarmId,
                title = "Ack ${it.alarmId}",
                subtitle = "${it.operatorRole} · ${it.lastError ?: "Waiting network"}",
                payloadJson = it.alarmId,
                createdAt = it.createdAtLabel,
                createdAtEpochMs = it.createdAtEpochMs,
                retryCount = it.retryCount,
                status = parseSyncStatus(it.status)
            )
        }
        val mappedTickets = tickets.map {
            OfflineSyncQueueItem(
                id = it.id,
                entityType = SyncEntityType.WORK_ORDER,
                targetId = it.assetId,
                title = "${it.assetId} · ${it.title}",
                subtitle = "${it.severity} Ticket · ${it.lastError ?: "Queued in Room"}",
                payloadJson = it.description,
                createdAt = it.createdAtLabel,
                createdAtEpochMs = it.createdAtEpochMs,
                retryCount = it.retryCount,
                status = parseSyncStatus(it.status)
            )
        }
        val mappedPms = pmLogs.map {
            OfflineSyncQueueItem(
                id = it.id,
                entityType = SyncEntityType.PM_LOG,
                targetId = it.assetId,
                title = "PM Sign-Off (${it.assetId})",
                subtitle = "CHWS ${it.chwsTempC}°C / ΔP ${it.filterDeltaPPa} Pa",
                payloadJson = it.checksJson,
                createdAt = it.createdAtLabel,
                createdAtEpochMs = it.createdAtEpochMs,
                retryCount = it.retryCount,
                status = parseSyncStatus(it.status)
            )
        }
        (mappedAcks + mappedTickets + mappedPms).sortedByDescending { it.createdAtEpochMs }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val freshnessState: StateFlow<TelemetryFreshness> = combine(
        connectivityObserver.isOnline,
        _connectionMode,
        webSocketClient.connectionState,
        _cachedDeviceStatus
    ) { isOnline, mode, wsState, deviceStatus ->
        when {
            mode == ConnectionMode.OFFLINE_QUEUE || !isOnline -> TelemetryFreshness.OFFLINE
            deviceStatus.equals("STALE", ignoreCase = true) -> TelemetryFreshness.STALE
            wsState != WebSocketConnectionState.CONNECTED -> TelemetryFreshness.STALE
            else -> TelemetryFreshness.LIVE
        }
    }.stateIn(scope, SharingStarted.Eagerly, TelemetryFreshness.STALE)

    fun currentJwtToken(): String? = activeJwtToken

    fun start(config: BackendSettingsConfig) {
        val next = config.copy(baseUrl = config.normalizedBaseUrl, useLiveCloudServer = true)
        if (_backendConfig.value.normalizedBaseUrl != next.normalizedBaseUrl) {
            activeJwtToken = null
        }
        _backendConfig.value = next
        if (liveActive) {
            scope.launch { connectAndSyncInternal() }
            return
        }
        liveActive = true

        streamJobs += scope.launch {
            restoreCachedSnapshotIfAvailable()
            connectAndSyncInternal()
        }

        streamJobs += scope.launch {
            webSocketClient.telemetryFrames.collect { frame ->
                applyIncomingSnapshot(frame.snapshot, fromWebSocket = true)
            }
        }

        streamJobs += scope.launch {
            var wasOnline = connectivityObserver.isOnline.value
            connectivityObserver.isOnline.collectLatest { online ->
                if (!liveActive) return@collectLatest
                if (online && !wasOnline && _connectionMode.value == ConnectionMode.LIVE_SIM) {
                    connectAndSyncInternal()
                    flushOfflineQueue()
                }
                wasOnline = online
            }
        }
    }

    fun stop() {
        liveActive = false
        webSocketClient.disconnect()
        streamJobs.forEach { it.cancel() }
        streamJobs.clear()
    }

    private suspend fun restoreCachedSnapshotIfAvailable() {
        val cached = outboxDao.getCachedSnapshot() ?: return
        runCatching {
            BmsNetworkJson.instance.decodeFromString<BuildingSnapshotDto>(cached.snapshotJson)
        }.onSuccess { dto ->
            _cachedDeviceStatus.value = cached.deviceStatus
            _lastSuccessfulUpdateEpochMs.value = cached.lastSuccessfulEpochMs
            _snapshot.value = SnapshotDtoMapper.toDomain(
                dto = dto,
                previous = _snapshot.value,
                trendBundle = latestTrends,
                extraPmLogs = extraPmLogs,
                extraAuditLogs = extraAuditLogs
            )
        }
    }

    private suspend fun connectAndSyncInternal() {
        if (!liveActive || _connectionMode.value == ConnectionMode.OFFLINE_QUEUE || !connectivityObserver.isOnline.value) {
            webSocketClient.disconnect()
            return
        }

        if (activeJwtToken.isNullOrBlank()) {
            val savedSession = settingsStorage.getAuthSession()
            val expectedEmail = demoEmailForRole(_activeRole.value)
            if (!savedSession.jwtToken.isNullOrBlank() && savedSession.email == expectedEmail) {
                activeJwtToken = savedSession.jwtToken
                _authStatusLabel.value = "${savedSession.email} (${_activeRole.value.shortLabel})"
            } else {
                authenticateCurrentRole()
            }
        }

        val snapshotRes = fetchSnapshotWithAuthRetry()
        if (snapshotRes.isSuccess) {
            refreshMultiFloorState()
            refreshTrends(trendRange)
            OutboxSyncWorker.drainOutbox(outboxDao, apiService)
        }

        val wsUrl = _backendConfig.value.webSocketUrlWithToken(activeJwtToken)
        webSocketClient.connect(wsUrl)
    }

    private suspend fun authenticateCurrentRole(): Result<TokenResponseSession> {
        val role = _activeRole.value
        val email = demoEmailForRole(role)
        val res = apiService.login(LoginRequestDto(email = email, password = DEMO_PASSWORD))
        return res.fold(
            onSuccess = { token ->
                activeJwtToken = token.accessToken
                _authStatusLabel.value = "${token.email} (${role.shortLabel})"
                settingsStorage.saveAuthSession(token.accessToken, token.role, token.email)
                Result.success(TokenResponseSession(token.accessToken, token.email))
            },
            onFailure = { err ->
                _authStatusLabel.value = "Auth failed: ${err.message ?: "offline"}"
                Result.failure(err)
            }
        )
    }

    private suspend fun fetchSnapshotWithAuthRetry(): Result<BuildingSnapshotDto> {
        var res = apiService.getBuildingSnapshot()
        val firstErr = res.exceptionOrNull()
        if (firstErr is BmsApiException && firstErr.statusCode == 401) {
            activeJwtToken = null
            if (authenticateCurrentRole().isSuccess) {
                res = apiService.getBuildingSnapshot()
            }
        }
        res.onSuccess { dto -> applyIncomingSnapshot(dto, fromWebSocket = false) }
        return res
    }

    private suspend fun applyIncomingSnapshot(dto: BuildingSnapshotDto, fromWebSocket: Boolean) {
        val nowMs = System.currentTimeMillis()
        _cachedDeviceStatus.value = dto.deviceStatus
        if (fromWebSocket || dto.deviceStatus.equals("LIVE", ignoreCase = true)) {
            _lastSuccessfulUpdateEpochMs.value = nowMs
            settingsStorage.saveLastSyncEpochMs(nowMs)
        } else if (_lastSuccessfulUpdateEpochMs.value == null) {
            _lastSuccessfulUpdateEpochMs.value = dto.timestampEpochMs
        }

        val mapped = SnapshotDtoMapper.toDomain(
            dto = dto,
            previous = baseSnapshotCache ?: _snapshot.value,
            trendBundle = latestTrends,
            extraPmLogs = extraPmLogs,
            extraAuditLogs = extraAuditLogs
        )
        baseSnapshotCache = mapped
        _snapshot.value = mapped
        if (fromWebSocket) {
            scope.launch { refreshMultiFloorState() }
        }

        val serialized = runCatching { BmsNetworkJson.instance.encodeToString(dto) }.getOrNull()
        if (serialized != null) {
            outboxDao.upsertCachedSnapshot(
                CachedSnapshotEntity(
                    snapshotJson = serialized,
                    deviceStatus = dto.deviceStatus,
                    lastSuccessfulEpochMs = _lastSuccessfulUpdateEpochMs.value ?: nowMs,
                    baseUrl = _backendConfig.value.normalizedBaseUrl
                )
            )
        }
    }

    override suspend fun selectFloor(floorCode: String) {
        _selectedFloorCode.value = floorCode
        refreshMultiFloorState()
    }

    private suspend fun refreshMultiFloorState() {
        apiService.getFloors().onSuccess { list ->
            _availableFloors.value = SnapshotDtoMapper.mapFloorSummaries(list)
        }
        val activeFloor = _selectedFloorCode.value
        apiService.getFloorSnapshot(activeFloor).onSuccess { flSnap ->
            _floorEquipment.value = SnapshotDtoMapper.mapFloorEquipment(flSnap)
            val base = baseSnapshotCache ?: _snapshot.value
            _snapshot.value = SnapshotDtoMapper.overlayFloorSnapshot(base, flSnap)
        }
    }

    override fun setRole(role: UserRole) {
        val previous = _activeRole.value
        _activeRole.value = role
        _shiftAttendance.update { it.copy(operatorRole = role) }
        if (previous != role) {
            activeJwtToken = null
            appendAudit("RBAC", "Switched operator session from ${previous.label} to ${role.label}")
            scope.launch {
                settingsStorage.saveActiveRole(role)
                if (liveActive) {
                    authenticateCurrentRole()
                    webSocketClient.disconnect()
                    connectAndSyncInternal()
                }
            }
        }
    }

    override suspend fun toggleConnectionMode(): Result<Int> {
        val next = if (_connectionMode.value == ConnectionMode.LIVE_SIM) {
            ConnectionMode.OFFLINE_QUEUE
        } else {
            ConnectionMode.LIVE_SIM
        }
        _connectionMode.value = next
        if (next == ConnectionMode.OFFLINE_QUEUE) {
            webSocketClient.disconnect()
            return Result.success(0)
        }
        if (liveActive) {
            connectAndSyncInternal()
        }
        return flushOfflineQueue()
    }

    override fun updateBackendConfig(baseUrl: String, useLiveCloudServer: Boolean) {
        val updated = BackendSettingsConfig(baseUrl = baseUrl, useLiveCloudServer = useLiveCloudServer)
        val urlChanged = _backendConfig.value.normalizedBaseUrl != updated.normalizedBaseUrl
        _backendConfig.value = updated
        if (urlChanged) {
            activeJwtToken = null
        }
        scope.launch {
            settingsStorage.saveBackendConfig(updated.normalizedBaseUrl, useLiveCloudServer)
            if (liveActive && useLiveCloudServer) {
                webSocketClient.disconnect()
                connectAndSyncInternal()
            }
        }
    }

    override fun toggleShiftAttendance(): String {
        val current = _shiftAttendance.value
        val nextCheckedIn = !current.isCheckedIn
        val actionLabel = if (nextCheckedIn) "Checked In" else "Checked Out"
        val nowStr = nowTime()
        _shiftAttendance.value = current.copy(
            isCheckedIn = nextCheckedIn,
            lastActionTime = "$actionLabel · $nowStr",
            operatorRole = _activeRole.value
        )
        scope.launch {
            if (_connectionMode.value == ConnectionMode.LIVE_SIM && connectivityObserver.isOnline.value) {
                apiService.recordAttendance(
                    AttendanceRequestDto(
                        action = if (nextCheckedIn) "check_in" else "check_out",
                        geofenceLabel = current.geofenceLabel,
                        gpsAccuracyM = current.gpsAccuracyMeters
                    )
                )
            }
        }
        appendAudit("SHIFT", "Geofenced $actionLabel (${current.geofenceLabel})")
        return "$actionLabel at $nowStr"
    }

    override suspend fun refreshTrends(range: String) {
        val normalizedRange = if (range.contains("7d", ignoreCase = true)) "7d" else "24h"
        trendRange = normalizedRange
        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE || !connectivityObserver.isOnline.value) return

        coroutineScope {
            val chwsDef = async { apiService.getPointTrends("ch01.chws_temp", normalizedRange) }
            val chwrDef = async { apiService.getPointTrends("ch01.chwr_temp", normalizedRange) }
            val flowDef = async { apiService.getPointTrends("ch01.chw_flow", normalizedRange) }
            val powerDef = async { apiService.getPointTrends("ch01.power_kw", normalizedRange) }
            val dischDef = async { apiService.getPointTrends("ch01.discharge_temp", normalizedRange) }
            val zoneTempDef = async { apiService.getPointTrends("CORE_OT.temp", normalizedRange) }
            val zoneRhDef = async { apiService.getPointTrends("SOUTH_NICU.rh", normalizedRange) }

            val chwsSamples = chwsDef.await().getOrNull()?.samples.orEmpty()
            val chwrSamples = chwrDef.await().getOrNull()?.samples.orEmpty()
            val flowSamples = flowDef.await().getOrNull()?.samples.orEmpty()
            val powerSamples = powerDef.await().getOrNull()?.samples.orEmpty()
            val dischSamples = dischDef.await().getOrNull()?.samples.orEmpty()
            val zTempSamples = zoneTempDef.await().getOrNull()?.samples.orEmpty()
            val zRhSamples = zoneRhDef.await().getOrNull()?.samples.orEmpty()

            latestTrends = LiveTrendSeriesBundle(
                chwsWaterSeries = SnapshotDtoMapper.resampleSamples(chwsSamples).ifEmpty { _snapshot.value.trendChwsWater24h },
                chwrWaterSeries = SnapshotDtoMapper.resampleSamples(chwrSamples).ifEmpty { _snapshot.value.trendChwrWater24h },
                efficiencyKwPerTrSeries = SnapshotDtoMapper.computeKwPerTrSeries(
                    chwsSamples, chwrSamples, flowSamples, powerSamples
                ).ifEmpty { _snapshot.value.trendEfficiencyKwPerTr24h },
                zoneTempSeries = SnapshotDtoMapper.resampleSamples(zTempSamples).ifEmpty { _snapshot.value.trendZoneTemp24h },
                zoneRhSeries = SnapshotDtoMapper.resampleSamples(zRhSamples).ifEmpty { _snapshot.value.trendZoneRh24h },
                ahuSatSeries = SnapshotDtoMapper.resampleSamples(dischSamples).ifEmpty { _snapshot.value.trendChws24h },
                powerKwSeries = SnapshotDtoMapper.resampleSamples(powerSamples).ifEmpty { _snapshot.value.trendPowerKw24h }
            )

            _snapshot.update { cur ->
                cur.copy(
                    trendChwsWater24h = latestTrends.chwsWaterSeries,
                    trendChwrWater24h = latestTrends.chwrWaterSeries,
                    trendEfficiencyKwPerTr24h = latestTrends.efficiencyKwPerTrSeries,
                    trendZoneAvg24h = latestTrends.zoneTempSeries,
                    trendZoneTemp24h = latestTrends.zoneTempSeries,
                    trendZoneRh24h = latestTrends.zoneRhSeries,
                    trendChws24h = latestTrends.ahuSatSeries,
                    trendPowerKw24h = latestTrends.powerKwSeries
                )
            }
        }
    }

    override suspend fun retryLiveConnection() {
        connectAndSyncInternal()
    }

    /**
     * Online-only Priority 8 equipment override. Never queued offline or permitted when STALE.
     */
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
        val freshness = freshnessState.value
        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE ||
            !connectivityObserver.isOnline.value ||
            freshness != TelemetryFreshness.LIVE
        ) {
            return Result.failure(
                IllegalStateException("Remote P8 control blocked while ${freshness.label} — live cloud connection required")
            )
        }

        val req = PointOverrideRequestDto(
            assetId = assetId,
            priorityLevel = 8,
            targetValue = targetValue,
            autoRelinquishMinutes = duration.minutes,
            operatorRole = backendRoleString(role),
            pinVerified = true
        )
        val res = apiService.overridePoint(pointId, req)
        return res.fold(
            onSuccess = { ack ->
                appendAudit(assetId, "P8 override on $pointId = $targetValue (${duration.label})", isOverride = true)
                fetchSnapshotWithAuthRetry()
                refreshMultiFloorState()
                Result.success(ack.message)
            },
            onFailure = { err ->
                Result.failure(err)
            }
        )
    }

    /**
     * Online-only Priority 8 relinquish. Never queued offline or permitted when STALE.
     */
    override suspend fun relinquishManualP8(assetId: String, pointId: String): Result<String> {
        val role = _activeRole.value
        if (!role.canEditControls) {
            return Result.failure(IllegalStateException("Engineer Role Required"))
        }
        val freshness = freshnessState.value
        if (_connectionMode.value == ConnectionMode.OFFLINE_QUEUE ||
            !connectivityObserver.isOnline.value ||
            freshness != TelemetryFreshness.LIVE
        ) {
            return Result.failure(
                IllegalStateException("Relinquish blocked while ${freshness.label} — live cloud connection required")
            )
        }

        val res = apiService.relinquishPoint(
            pointId = pointId,
            request = PointRelinquishRequestDto(
                assetId = assetId,
                priorityLevel = 8,
                operatorRole = backendRoleString(role)
            )
        )
        return res.fold(
            onSuccess = { ack ->
                appendAudit(assetId, "Relinquished P8 on $pointId -> P${ack.activePriority ?: 16}")
                fetchSnapshotWithAuthRetry()
                refreshMultiFloorState()
                Result.success(ack.message)
            },
            onFailure = { err -> Result.failure(err) }
        )
    }

    /**
     * Offline-first Field Ops action: writes PendingAckEntity to Room first, then flushes when online.
     */
    override suspend fun acknowledgeAlarm(alarmId: String): Result<String> {
        val role = _activeRole.value
        val target = _snapshot.value.alarms.firstOrNull { it.id == alarmId }
            ?: return Result.failure(IllegalArgumentException("Alarm not found"))

        if (target.priority == AlarmPriority.P1_CRITICAL && !role.canAcknowledgeP1) {
            return Result.failure(IllegalStateException("Engineer or Admin role required for Critical alarms"))
        }

        val ackEpoch = System.currentTimeMillis()
        val ackIso = isoFormat.format(Date(ackEpoch))
        val entity = PendingAckEntity(
            id = "ACK-$alarmId-$ackEpoch",
            alarmId = alarmId,
            operatorRole = backendRoleString(role),
            acknowledgedAtIso = ackIso,
            note = null,
            createdAtLabel = nowTime(),
            createdAtEpochMs = ackEpoch
        )
        outboxDao.insertPendingAck(entity)

        _snapshot.update { snap ->
            snap.copy(
                alarms = snap.alarms.map { alarm ->
                    if (alarm.id == alarmId) alarm.copy(
                        isAcknowledged = true,
                        acknowledgedByRole = role,
                        acknowledgedAt = nowTime()
                    ) else alarm
                }
            )
        }

        if (_connectionMode.value == ConnectionMode.LIVE_SIM && connectivityObserver.isOnline.value) {
            val outcome = OutboxSyncWorker.drainOutbox(outboxDao, apiService)
            if (outcome.syncedCount > 0) {
                fetchSnapshotWithAuthRetry()
                return Result.success("Acknowledged ${target.assetId} on FastAPI backend")
            }
        }
        if (_connectionMode.value != ConnectionMode.OFFLINE_QUEUE) {
            scheduleSyncWork()
        }
        appendAudit(target.assetId, "Saved Alarm Ack in Room outbox: ${target.title}")
        return Result.success("Queued Alarm Ack in Room outbox")
    }

    override suspend fun advanceWorkOrder(orderId: String, nextStatus: WorkOrderStatus): Result<Unit> {
        _snapshot.update { snap ->
            snap.copy(
                workOrders = snap.workOrders.map { wo ->
                    if (wo.id == orderId) wo.copy(status = nextStatus) else wo
                }
            )
        }
        appendAudit(orderId, "Updated work order status to ${nextStatus.label}")
        return Result.success(Unit)
    }

    /**
     * Offline-first Field Ops action: writes PendingTicketEntity to Room first, then flushes when online.
     */
    override suspend fun createWorkOrder(
        assetId: String,
        title: String,
        description: String,
        priority: AlarmPriority,
        photoLabel: String?
    ): Result<String> {
        val role = _activeRole.value
        val nowMs = System.currentTimeMillis()
        val localId = "WO-OUTBOX-${nowMs % 100000}"
        val nowLabel = nowTime()

        outboxDao.insertPendingTicket(
            PendingTicketEntity(
                id = localId,
                assetId = assetId,
                title = title,
                description = description,
                severity = priority.code,
                createdByRole = backendRoleString(role),
                photoAttachmentRef = photoLabel,
                linkedAlarmId = null,
                createdAtLabel = nowLabel,
                createdAtEpochMs = nowMs
            )
        )

        val localOrder = WorkOrder(
            id = localId,
            assetId = assetId,
            title = title,
            description = description,
            priority = priority,
            assignee = "Shift Duty Engineer",
            status = WorkOrderStatus.OPEN,
            createdAt = nowLabel,
            photoLabel = photoLabel
        )
        _snapshot.update { it.copy(workOrders = listOf(localOrder) + it.workOrders) }

        if (_connectionMode.value == ConnectionMode.LIVE_SIM && connectivityObserver.isOnline.value) {
            val outcome = OutboxSyncWorker.drainOutbox(outboxDao, apiService)
            if (outcome.syncedCount > 0) {
                fetchSnapshotWithAuthRetry()
                return Result.success("Created ticket for $assetId on FastAPI backend")
            }
        }
        if (_connectionMode.value != ConnectionMode.OFFLINE_QUEUE) {
            scheduleSyncWork()
        }
        appendAudit(assetId, "Saved work order draft to Room outbox: $title")
        return Result.success("Saved Work Order in Room outbox")
    }

    /**
     * Offline-first Field Ops action: writes PendingPmLogEntity to Room first, then flushes when online.
     */
    override suspend fun submitPmChecklist(
        chwsTempC: Double,
        chwrTempC: Double,
        approachTempC: Double,
        filterDeltaPPa: Int,
        checks: Map<String, Boolean>
    ): Result<String> {
        val role = _activeRole.value
        val nowMs = System.currentTimeMillis()
        val pmId = "PM-${nowMs % 100000}"
        val checksJson = BmsNetworkJson.instance.encodeToString(checks)
        val signedAtIso = isoFormat.format(Date(nowMs))

        outboxDao.insertPendingPmLog(
            PendingPmLogEntity(
                id = pmId,
                checklistId = pmId,
                assetId = "CH-01",
                chwsTempC = chwsTempC,
                chwrTempC = chwrTempC,
                approachTempC = approachTempC,
                filterDeltaPPa = filterDeltaPPa,
                checksJson = checksJson,
                signedByRole = backendRoleString(role),
                signedAtIso = signedAtIso,
                createdAtLabel = nowTime(),
                createdAtEpochMs = nowMs
            )
        )

        val localSub = PmChecklistSubmission(
            id = pmId,
            checklistTitle = "Chiller & AHU Preventive Log",
            assetId = "CH-01 / AHU-01",
            chwsTempC = chwsTempC,
            chwrTempC = chwrTempC,
            approachTempC = approachTempC,
            filterDeltaPPa = filterDeltaPPa,
            passedChecks = checks.count { it.value },
            totalChecks = checks.size,
            signedByRole = role,
            signedAt = nowTime()
        )
        extraPmLogs.add(0, localSub)
        _snapshot.update { it.copy(pmLogs = listOf(localSub) + it.pmLogs) }

        if (_connectionMode.value == ConnectionMode.LIVE_SIM && connectivityObserver.isOnline.value) {
            val outcome = OutboxSyncWorker.drainOutbox(outboxDao, apiService)
            if (outcome.syncedCount > 0) {
                fetchSnapshotWithAuthRetry()
                return Result.success("PM Checklist signed & synced to FastAPI backend")
            }
        }
        if (_connectionMode.value != ConnectionMode.OFFLINE_QUEUE) {
            scheduleSyncWork()
        }
        appendAudit("PM-LOG", "Saved PM Checklist in Room outbox (${localSub.passedChecks}/${localSub.totalChecks})")
        return Result.success("Saved PM Log in Room outbox")
    }

    override suspend fun flushOfflineQueue(): Result<Int> {
        if (!connectivityObserver.isOnline.value || _connectionMode.value == ConnectionMode.OFFLINE_QUEUE) {
            scheduleSyncWork()
            return Result.success(0)
        }
        val outcome = OutboxSyncWorker.drainOutbox(outboxDao, apiService)
        if (outcome.syncedCount > 0) {
            fetchSnapshotWithAuthRetry()
            appendAudit("OUTBOX", "Flushed ${outcome.syncedCount} Field Ops outbox item(s) to FastAPI")
        }
        if (outcome.transientFailures > 0) {
            scheduleSyncWork()
        }
        return Result.success(outcome.syncedCount)
    }

    override suspend fun clearAuditLog(): Result<Unit> {
        if (!_activeRole.value.canClearAuditLog) {
            return Result.failure(IllegalStateException("Facility Admin role required"))
        }
        extraAuditLogs.clear()
        _snapshot.update { it.copy(auditLog = emptyList()) }
        return Result.success(Unit)
    }

    override suspend fun triggerFaultScenario(scenario: FaultScenario) {
        appendAudit("SIM", "Fault injection requested (${scenario.label}) — controlled by simulation adapter")
    }

    override suspend fun signInWithCredentials(email: String, password: String): Result<UserRole> {
        val cleanEmail = email.trim().lowercase()
        val loginRes = apiService.login(LoginRequestDto(email = cleanEmail, password = password))
        return loginRes.fold(
            onSuccess = { tok ->
                val resolvedRole = when (tok.role.lowercase()) {
                    "mechanic" -> UserRole.MECHANIC
                    "admin", "facility_admin", "super_admin" -> UserRole.FACILITY_ADMIN
                    else -> UserRole.PLANT_ENGINEER
                }
                activeJwtToken = tok.accessToken
                _activeRole.value = resolvedRole
                _shiftAttendance.update { it.copy(operatorRole = resolvedRole) }
                _authStatusLabel.value = "${tok.email} (${resolvedRole.shortLabel})"
                settingsStorage.saveAuthSession(tok.accessToken, tok.email, tok.role)
                settingsStorage.saveActiveRole(resolvedRole)
                appendAudit("RBAC", "Signed in as ${tok.email} (${resolvedRole.label})")
                if (liveActive) {
                    webSocketClient.disconnect()
                    connectAndSyncInternal()
                }
                Result.success(resolvedRole)
            },
            onFailure = { err -> Result.failure(err) }
        )
    }

    override suspend fun exportAuditReport(format: String): Result<ByteArray> =
        apiService.exportAuditReport(format)

    private fun appendAudit(assetId: String, summary: String, isOverride: Boolean = false) {
        val entry = AuditLogEntry(
            id = "AUD-${System.currentTimeMillis() % 1000000}",
            timestamp = nowTime(),
            role = _activeRole.value,
            assetId = assetId,
            summary = summary,
            isOverrideAction = isOverride
        )
        extraAuditLogs.add(0, entry)
        if (extraAuditLogs.size > 40) extraAuditLogs.removeAt(extraAuditLogs.lastIndex)
        _snapshot.update { it.copy(auditLog = (listOf(entry) + it.auditLog).take(50)) }
    }

    private fun nowTime(): String = timeFormat.format(Date())

    private fun parseSyncStatus(raw: String): SyncItemStatus = when (raw) {
        SyncItemStatus.SYNCING.name -> SyncItemStatus.SYNCING
        SyncItemStatus.FAILED.name -> SyncItemStatus.FAILED
        else -> SyncItemStatus.PENDING
    }

    private data class TokenResponseSession(val token: String, val email: String)

    companion object {
        const val DEMO_PASSWORD = "demo-pass"

        fun demoEmailForRole(role: UserRole): String = when (role) {
            UserRole.MECHANIC -> "mechanic@hospital.demo"
            UserRole.PLANT_ENGINEER -> "engineer@hospital.demo"
            UserRole.FACILITY_ADMIN -> "admin@hospital.demo"
        }

        fun backendRoleString(role: UserRole): String = when (role) {
            UserRole.MECHANIC -> "mechanic"
            UserRole.PLANT_ENGINEER -> "engineer"
            UserRole.FACILITY_ADMIN -> "admin"
        }
    }
}
