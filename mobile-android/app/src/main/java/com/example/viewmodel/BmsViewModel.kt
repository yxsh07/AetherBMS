package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.HybridBmsRepository
import com.example.data.mock.MockHospitalBmsRepository
import com.example.domain.model.AlarmPriority
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ConnectionMode
import com.example.domain.model.ControlModeFilter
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
import com.example.local.OfflineSyncQueueItem
import com.example.network.BackendSettingsConfig
import com.example.network.WebSocketConnectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BmsUiState(
    val snapshot: BuildingSnapshot,
    val activeRole: UserRole = UserRole.PLANT_ENGINEER,
    val connectionMode: ConnectionMode = ConnectionMode.LIVE_SIM,
    val offlineQueue: List<OfflineCommand> = emptyList(),
    val syncQueue: List<OfflineSyncQueueItem> = emptyList(),
    val shiftAttendance: ShiftAttendanceState = ShiftAttendanceState(),
    val backendConfig: BackendSettingsConfig = BackendSettingsConfig(),
    val freshnessState: TelemetryFreshness = TelemetryFreshness.LIVE,
    val lastSuccessfulUpdateEpochMs: Long? = null,
    val webSocketState: WebSocketConnectionState = WebSocketConnectionState.MOCK_LOOPBACK,
    val authStatusLabel: String = "Mock Demo Operator",
    val searchQuery: String = "",
    val plantFilter: ControlModeFilter = ControlModeFilter.ALL,
    val alarmPriorityFilter: AlarmPriority? = null,
    val rootCauseOnly: Boolean = false,
    val workOrderFilter: WorkOrderStatus? = null,
    val pendingControlPointId: String? = null,
    val availableFloors: List<FloorSummary> = emptyList(),
    val selectedFloorCode: String = "1F",
    val floorEquipment: List<FloorEquipmentItem> = emptyList(),
    val isAuthenticated: Boolean = false,
    val authenticatedEmail: String = "engineer@hospital.demo",
    val isAuthenticating: Boolean = false,
    val loginError: String? = null
)

class BmsViewModel(
    private val repository: BmsRepository = MockHospitalBmsRepository()
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _plantFilter = MutableStateFlow(ControlModeFilter.ALL)
    private val _alarmPriorityFilter = MutableStateFlow<AlarmPriority?>(null)
    private val _rootCauseOnly = MutableStateFlow(false)
    private val _workOrderFilter = MutableStateFlow<WorkOrderStatus?>(null)
    private val _pendingControlPointId = MutableStateFlow<String?>(null)
    private val _isAuthenticated = MutableStateFlow(false)
    private val _authenticatedEmail = MutableStateFlow("engineer@hospital.demo")
    private val _isAuthenticating = MutableStateFlow(false)
    private val _loginError = MutableStateFlow<String?>(null)

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val filtersFlow = combine(
        _searchQuery,
        _plantFilter,
        _alarmPriorityFilter,
        _rootCauseOnly,
        combine(_workOrderFilter, _pendingControlPointId) { wo, pending -> wo to pending }
    ) { q, pf, af, rc, woAndPending ->
        FilterBundle(
            searchQuery = q,
            plantFilter = pf,
            alarmPriorityFilter = af,
            rootCauseOnly = rc,
            workOrderFilter = woAndPending.first,
            pendingPointId = woAndPending.second
        )
    }

    private val liveStatusFlow = combine(
        repository.freshnessState,
        repository.lastSuccessfulUpdateEpochMs,
        repository.webSocketState,
        repository.authStatusLabel,
        combine(_isAuthenticated, _authenticatedEmail, _isAuthenticating, _loginError) { auth, email, busy, err ->
            AuthStateBundle(auth, email, busy, err)
        }
    ) { freshness, lastUpdateMs, wsState, authLabel, authBundle ->
        LiveStatusBundle(freshness, lastUpdateMs, wsState, authLabel, authBundle)
    }

    private val floorBundleFlow = combine(
        repository.availableFloors,
        repository.selectedFloorCode,
        repository.floorEquipment
    ) { floors, selectedCode, equip ->
        Triple(floors, selectedCode, equip)
    }

    private val repoExtrasFlow = combine(
        repository.syncQueue,
        repository.shiftAttendance,
        repository.backendConfig,
        liveStatusFlow,
        floorBundleFlow
    ) { syncQ, shift, cfg, live, floorBundle ->
        RepoExtrasBundle(syncQ, shift, cfg, live, floorBundle)
    }

    val uiState: StateFlow<BmsUiState> = combine(
        repository.snapshot,
        repository.activeRole,
        repository.connectionMode,
        combine(repository.offlineQueue, repoExtrasFlow) { cmdQ, extras -> cmdQ to extras },
        filtersFlow
    ) { snap, role, mode, queuesAndExtras, filters ->
        val (cmdQueue, extras) = queuesAndExtras
        val (floors, selFloor, floorEquip) = extras.floorBundle
        BmsUiState(
            snapshot = snap,
            activeRole = role,
            connectionMode = mode,
            offlineQueue = cmdQueue,
            syncQueue = extras.syncQueue,
            shiftAttendance = extras.shiftAttendance,
            backendConfig = extras.backendConfig,
            freshnessState = extras.liveStatus.freshness,
            lastSuccessfulUpdateEpochMs = extras.liveStatus.lastUpdateMs,
            webSocketState = extras.liveStatus.wsState,
            authStatusLabel = extras.liveStatus.authLabel,
            searchQuery = filters.searchQuery,
            plantFilter = filters.plantFilter,
            alarmPriorityFilter = filters.alarmPriorityFilter,
            rootCauseOnly = filters.rootCauseOnly,
            workOrderFilter = filters.workOrderFilter,
            pendingControlPointId = filters.pendingPointId,
            availableFloors = floors,
            selectedFloorCode = selFloor,
            floorEquipment = floorEquip,
            isAuthenticated = extras.liveStatus.authBundle.isAuthenticated,
            authenticatedEmail = extras.liveStatus.authBundle.email,
            isAuthenticating = extras.liveStatus.authBundle.isAuthenticating,
            loginError = extras.liveStatus.authBundle.loginError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BmsUiState(snapshot = repository.snapshot.value)
    )

    fun setRole(role: UserRole) {
        repository.setRole(role)
        _snackbarMessages.tryEmit("Role active: ${role.label}")
    }

    fun selectFloor(floorCode: String) {
        viewModelScope.launch {
            repository.selectFloor(floorCode)
        }
    }

    fun toggleConnectionMode() {
        viewModelScope.launch {
            val result = repository.toggleConnectionMode()
            val mode = repository.connectionMode.value
            val flushed = result.getOrDefault(0)
            val msg = when {
                mode == ConnectionMode.OFFLINE_QUEUE -> "Offline Mode active — actions will queue locally"
                flushed > 0 -> "Back Online — auto-flushed $flushed queued item(s)"
                else -> "Connection mode: ${mode.badgeLabel}"
            }
            _snackbarMessages.tryEmit(msg)
        }
    }

    fun updateBackendConfig(baseUrl: String, useLiveCloudServer: Boolean) {
        repository.updateBackendConfig(baseUrl, useLiveCloudServer)
        val modeLabel = if (useLiveCloudServer) "Live Cloud Server" else "Mock Demo"
        _snackbarMessages.tryEmit("Saved: $modeLabel (${baseUrl.trim()})")
    }

    fun toggleShiftAttendance() {
        val msg = repository.toggleShiftAttendance()
        _snackbarMessages.tryEmit(msg)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setPlantFilter(filter: ControlModeFilter) {
        _plantFilter.value = filter
    }

    fun setAlarmPriorityFilter(priority: AlarmPriority?) {
        _alarmPriorityFilter.value = if (_alarmPriorityFilter.value == priority) null else priority
    }

    fun setRootCauseOnly(enabled: Boolean) {
        _rootCauseOnly.value = enabled
    }

    fun setWorkOrderFilter(status: WorkOrderStatus?) {
        _workOrderFilter.value = status
    }

    /**
     * Executes Safe Confirmed Control with mandatory 1.5s equipment handshake lock.
     */
    fun confirmSafeOverrideP8(
        assetId: String,
        pointId: String,
        targetValue: Double,
        duration: RelinquishDuration
    ) {
        if (_pendingControlPointId.value != null) return
        viewModelScope.launch {
            _pendingControlPointId.value = pointId
            delay(1500L)
            val result = repository.writeManualOverrideP8(assetId, pointId, targetValue, duration)
            _pendingControlPointId.value = null
            result.fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Command rejected") }
            )
        }
    }

    fun relinquishP8(assetId: String, pointId: String) {
        viewModelScope.launch {
            val result = repository.relinquishManualP8(assetId, pointId)
            result.fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Relinquish failed") }
            )
        }
    }

    fun acknowledgeAlarm(alarmId: String) {
        viewModelScope.launch {
            val result = repository.acknowledgeAlarm(alarmId)
            result.fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "RBAC denied") }
            )
        }
    }

    fun advanceWorkOrder(orderId: String, nextStatus: WorkOrderStatus) {
        viewModelScope.launch {
            repository.advanceWorkOrder(orderId, nextStatus)
            _snackbarMessages.tryEmit("Work order $orderId -> ${nextStatus.label}")
        }
    }

    fun createWorkOrder(
        assetId: String,
        title: String,
        description: String,
        priority: AlarmPriority,
        photoLabel: String?
    ) {
        viewModelScope.launch {
            val result = repository.createWorkOrder(assetId, title, description, priority, photoLabel)
            result.fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Ticket creation failed") }
            )
        }
    }

    fun submitPmChecklist(
        chwsTempC: Double,
        chwrTempC: Double,
        approachTempC: Double,
        filterDeltaPPa: Int,
        checks: Map<String, Boolean>
    ) {
        viewModelScope.launch {
            val result = repository.submitPmChecklist(chwsTempC, chwrTempC, approachTempC, filterDeltaPPa, checks)
            result.fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "PM sign-off failed") }
            )
        }
    }

    fun flushOfflineQueue() {
        viewModelScope.launch {
            val result = repository.flushOfflineQueue()
            result.onSuccess { count ->
                val msg = if (count > 0) "Synced $count queued item(s)" else "Offline queue is empty"
                _snackbarMessages.tryEmit(msg)
            }
        }
    }

    fun clearAuditLog() {
        viewModelScope.launch {
            val result = repository.clearAuditLog()
            result.fold(
                onSuccess = { _snackbarMessages.tryEmit("Audit log cleared by Facility Admin") },
                onFailure = { _snackbarMessages.tryEmit(it.message ?: "Admin role required") }
            )
        }
    }

    fun triggerFaultScenario(scenario: FaultScenario) {
        viewModelScope.launch {
            repository.triggerFaultScenario(scenario)
            _snackbarMessages.tryEmit("Scenario applied: ${scenario.label}")
        }
    }

    fun refreshTrends(rangeLabel: String) {
        viewModelScope.launch {
            repository.refreshTrends(rangeLabel)
        }
    }

    fun retryLiveConnection() {
        viewModelScope.launch {
            repository.retryLiveConnection()
            _snackbarMessages.tryEmit("Refreshing FastAPI connection")
        }
    }

    fun signInWithCredentials(
        email: String,
        password: String,
        role: UserRole,
        baseUrl: String,
        useLiveCloudServer: Boolean
    ) {
        if (_isAuthenticating.value) return
        viewModelScope.launch {
            _isAuthenticating.value = true
            _loginError.value = null
            repository.setRole(role)
            repository.updateBackendConfig(baseUrl, useLiveCloudServer)
            val result = repository.signInWithCredentials(email, password)
            _isAuthenticating.value = false
            result.fold(
                onSuccess = { resolvedRole ->
                    _authenticatedEmail.value = email.trim().lowercase()
                    _isAuthenticated.value = true
                    _snackbarMessages.tryEmit("Signed in as ${resolvedRole.label}")
                },
                onFailure = { err ->
                    _loginError.value = err.message ?: "Sign-in failed"
                }
            )
        }
    }

    fun signOut() {
        _isAuthenticated.value = false
        _loginError.value = null
        _snackbarMessages.tryEmit("Signed out of AetherBMS")
    }

    fun exportAuditReport(context: Context, format: String) {
        viewModelScope.launch {
            val snap = repository.snapshot.value
            val role = repository.activeRole.value
            val email = _authenticatedEmail.value
            val useLive = repository.backendConfig.value.useLiveCloudServer

            val remoteBytes = if (useLive) repository.exportAuditReport(format).getOrNull() else null
            val bytes = remoteBytes ?: if (format.equals("xlsx", ignoreCase = true)) {
                com.example.local.AuditReportExporter.generateWrittenAuditXlsx(snap, role, email)
            } else {
                com.example.local.AuditReportExporter.generateWrittenAuditCsv(snap, role, email)
            }

            runCatching {
                com.example.local.AuditReportExporter.writeAndShareAuditFile(context, format, bytes)
            }.onSuccess { file ->
                _snackbarMessages.tryEmit("Exported ${file.name}")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Export failed")
            }
        }
    }

    private data class AuthStateBundle(
        val isAuthenticated: Boolean = false,
        val email: String = "engineer@hospital.demo",
        val isAuthenticating: Boolean = false,
        val loginError: String? = null
    )

    private data class FilterBundle(
        val searchQuery: String,
        val plantFilter: ControlModeFilter,
        val alarmPriorityFilter: AlarmPriority?,
        val rootCauseOnly: Boolean,
        val workOrderFilter: WorkOrderStatus?,
        val pendingPointId: String?
    )

    private data class LiveStatusBundle(
        val freshness: TelemetryFreshness,
        val lastUpdateMs: Long?,
        val wsState: WebSocketConnectionState,
        val authLabel: String,
        val authBundle: AuthStateBundle = AuthStateBundle()
    )

    private data class RepoExtrasBundle(
        val syncQueue: List<OfflineSyncQueueItem>,
        val shiftAttendance: ShiftAttendanceState,
        val backendConfig: BackendSettingsConfig,
        val liveStatus: LiveStatusBundle,
        val floorBundle: Triple<List<FloorSummary>, String, List<FloorEquipmentItem>>
    )

    companion object {
        const val DEMO_OPERATOR_PIN = "1234"

        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BmsViewModel(HybridBmsRepository(context.applicationContext)) as T
            }
        }
    }
}
