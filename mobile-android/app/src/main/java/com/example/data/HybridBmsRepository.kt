package com.example.data

import android.content.Context
import com.example.data.mock.MockHospitalBmsRepository
import com.example.data.remote.RemoteHospitalBmsRepository
import com.example.domain.model.AlarmPriority
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ConnectionMode
import com.example.domain.model.FaultScenario
import com.example.domain.model.FloorEquipmentItem
import com.example.domain.model.FloorSummary
import com.example.domain.model.OfflineCommand
import com.example.domain.model.RelinquishDuration
import com.example.domain.model.ShiftAttendanceState
import com.example.domain.model.TelemetryFreshness
import com.example.domain.model.UserRole
import com.example.domain.model.WorkOrderStatus
import com.example.domain.repository.BmsRepository
import com.example.local.BmsPreferencesStore
import com.example.local.OfflineDatabase
import com.example.local.OfflineSyncQueueItem
import com.example.local.OutboxSyncWorker
import com.example.network.AndroidNetworkConnectivityObserver
import com.example.network.BackendSettingsConfig
import com.example.network.KtorAetherBmsApiService
import com.example.network.KtorTelemetryWebSocketClient
import com.example.network.WebSocketConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Coordinating repository that switches seamlessly between Mock Demo Mode and
 * Live Cloud Server Mode via Settings while preserving UI state and Room outbox safety.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HybridBmsRepository(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : BmsRepository {

    private val appContext = context.applicationContext
    private val prefsStore = BmsPreferencesStore(appContext)
    private val db = OfflineDatabase.getInstance(appContext)
    private val connectivityObserver = AndroidNetworkConnectivityObserver(appContext)

    private val _backendConfig = MutableStateFlow(BackendSettingsConfig())
    override val backendConfig: StateFlow<BackendSettingsConfig> = _backendConfig.asStateFlow()

    private val mockRepo = MockHospitalBmsRepository(scope = scope)

    private var jwtProvider: () -> String? = { null }

    private val apiService = KtorAetherBmsApiService(
        baseUrlProvider = { _backendConfig.value.normalizedBaseUrl },
        tokenProvider = { jwtProvider() }
    )

    private val wsClient = KtorTelemetryWebSocketClient(scope = scope)

    private val remoteRepo: RemoteHospitalBmsRepository = RemoteHospitalBmsRepository(
        apiService = apiService,
        webSocketClient = wsClient,
        outboxDao = db.outboxDao(),
        settingsStorage = prefsStore,
        connectivityObserver = connectivityObserver,
        scheduleSyncWork = { OutboxSyncWorker.schedule(appContext) },
        scope = scope
    )

    init {
        jwtProvider = { remoteRepo.currentJwtToken() }
        scope.launch {
            val savedConfig = prefsStore.getBackendConfig()
            val savedRole = prefsStore.getActiveRole()
            _backendConfig.value = savedConfig
            mockRepo.setRole(savedRole)
            remoteRepo.setRole(savedRole)
            if (savedConfig.useLiveCloudServer) {
                remoteRepo.start(savedConfig)
            }
        }
    }

    private fun activeRepo(): BmsRepository =
        if (_backendConfig.value.useLiveCloudServer) remoteRepo else mockRepo

    private fun <T> switchFlow(
        initial: T,
        selector: (BmsRepository) -> StateFlow<T>
    ): StateFlow<T> = _backendConfig
        .flatMapLatest { cfg ->
            selector(if (cfg.useLiveCloudServer) remoteRepo else mockRepo)
        }
        .stateIn(scope, SharingStarted.Eagerly, initial)

    override val snapshot: StateFlow<BuildingSnapshot> =
        switchFlow(mockRepo.snapshot.value) { it.snapshot }

    override val connectionMode: StateFlow<ConnectionMode> =
        switchFlow(ConnectionMode.LIVE_SIM) { it.connectionMode }

    override val activeRole: StateFlow<UserRole> =
        switchFlow(UserRole.PLANT_ENGINEER) { it.activeRole }

    override val offlineQueue: StateFlow<List<OfflineCommand>> =
        switchFlow(emptyList()) { it.offlineQueue }

    override val syncQueue: StateFlow<List<OfflineSyncQueueItem>> =
        switchFlow(emptyList()) { it.syncQueue }

    override val shiftAttendance: StateFlow<ShiftAttendanceState> =
        switchFlow(ShiftAttendanceState()) { it.shiftAttendance }

    override val freshnessState: StateFlow<TelemetryFreshness> =
        switchFlow(TelemetryFreshness.LIVE) { it.freshnessState }

    override val lastSuccessfulUpdateEpochMs: StateFlow<Long?> =
        switchFlow(null) { it.lastSuccessfulUpdateEpochMs }

    override val webSocketState: StateFlow<WebSocketConnectionState> =
        switchFlow(WebSocketConnectionState.MOCK_LOOPBACK) { it.webSocketState }

    override val authStatusLabel: StateFlow<String> =
        switchFlow("Mock Demo Operator") { it.authStatusLabel }

    override val availableFloors: StateFlow<List<FloorSummary>> =
        switchFlow(emptyList()) { it.availableFloors }

    override val selectedFloorCode: StateFlow<String> =
        switchFlow("1F") { it.selectedFloorCode }

    override val floorEquipment: StateFlow<List<FloorEquipmentItem>> =
        switchFlow(emptyList()) { it.floorEquipment }

    override suspend fun selectFloor(floorCode: String) {
        activeRepo().selectFloor(floorCode)
    }

    override fun setRole(role: UserRole) {
        mockRepo.setRole(role)
        remoteRepo.setRole(role)
        scope.launch { prefsStore.saveActiveRole(role) }
    }

    override suspend fun toggleConnectionMode(): Result<Int> =
        activeRepo().toggleConnectionMode()

    override fun updateBackendConfig(baseUrl: String, useLiveCloudServer: Boolean) {
        val next = BackendSettingsConfig(baseUrl = baseUrl, useLiveCloudServer = useLiveCloudServer)
        val normalized = next.copy(baseUrl = next.normalizedBaseUrl)
        _backendConfig.value = normalized
        mockRepo.updateBackendConfig(normalized.normalizedBaseUrl, false)
        if (useLiveCloudServer) {
            scope.launch { prefsStore.saveBackendConfig(normalized.normalizedBaseUrl, true) }
            remoteRepo.start(normalized)
        } else {
            remoteRepo.stop()
            scope.launch {
                prefsStore.saveBackendConfig(normalized.normalizedBaseUrl, false)
            }
        }
    }

    override fun toggleShiftAttendance(): String =
        activeRepo().toggleShiftAttendance()

    override suspend fun refreshTrends(range: String) {
        activeRepo().refreshTrends(range)
    }

    override suspend fun retryLiveConnection() {
        activeRepo().retryLiveConnection()
    }

    override suspend fun writeManualOverrideP8(
        assetId: String,
        pointId: String,
        targetValue: Double,
        duration: RelinquishDuration
    ): Result<String> = activeRepo().writeManualOverrideP8(assetId, pointId, targetValue, duration)

    override suspend fun relinquishManualP8(assetId: String, pointId: String): Result<String> =
        activeRepo().relinquishManualP8(assetId, pointId)

    override suspend fun acknowledgeAlarm(alarmId: String): Result<String> =
        activeRepo().acknowledgeAlarm(alarmId)

    override suspend fun advanceWorkOrder(orderId: String, nextStatus: WorkOrderStatus): Result<Unit> =
        activeRepo().advanceWorkOrder(orderId, nextStatus)

    override suspend fun createWorkOrder(
        assetId: String,
        title: String,
        description: String,
        priority: AlarmPriority,
        photoLabel: String?
    ): Result<String> = activeRepo().createWorkOrder(assetId, title, description, priority, photoLabel)

    override suspend fun submitPmChecklist(
        chwsTempC: Double,
        chwrTempC: Double,
        approachTempC: Double,
        filterDeltaPPa: Int,
        checks: Map<String, Boolean>
    ): Result<String> = activeRepo().submitPmChecklist(chwsTempC, chwrTempC, approachTempC, filterDeltaPPa, checks)

    override suspend fun flushOfflineQueue(): Result<Int> =
        activeRepo().flushOfflineQueue()

    override suspend fun clearAuditLog(): Result<Unit> =
        activeRepo().clearAuditLog()

    override suspend fun triggerFaultScenario(scenario: FaultScenario) {
        activeRepo().triggerFaultScenario(scenario)
    }

    override suspend fun signInWithCredentials(email: String, password: String): Result<UserRole> =
        if (_backendConfig.value.useLiveCloudServer) {
            remoteRepo.signInWithCredentials(email, password).onSuccess { role ->
                mockRepo.setRole(role)
            }
        } else {
            val matchedRole = when {
                email.contains("mechanic", ignoreCase = true) -> UserRole.MECHANIC
                email.contains("admin", ignoreCase = true) -> UserRole.FACILITY_ADMIN
                else -> UserRole.PLANT_ENGINEER
            }
            if (password == "demo-pass") {
                setRole(matchedRole)
                Result.success(matchedRole)
            } else {
                Result.failure(IllegalArgumentException("Invalid password (demo password: demo-pass)"))
            }
        }

    override suspend fun exportAuditReport(format: String): Result<ByteArray> =
        if (_backendConfig.value.useLiveCloudServer) {
            remoteRepo.exportAuditReport(format)
        } else {
            Result.failure(UnsupportedOperationException("Use local AuditReportExporter"))
        }
}
