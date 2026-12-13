package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.RemoteHospitalBmsRepository
import com.example.domain.model.AlarmPriority
import com.example.domain.model.ConnectionMode
import com.example.domain.model.RelinquishDuration
import com.example.domain.model.TelemetryFreshness
import com.example.domain.model.UserRole
import com.example.local.BmsSettingsStorage
import com.example.local.OfflineDatabase
import com.example.local.PersistedAuthSession
import com.example.network.AetherBmsApiService
import com.example.network.AlarmAckRequestDto
import com.example.network.AttendanceRequestDto
import com.example.network.AttendanceResponseDto
import com.example.network.BackendSettingsConfig
import com.example.network.BmsTelemetryWebSocketClient
import com.example.network.BuildingSnapshotDto
import com.example.network.CommandAckResponseDto
import com.example.network.CreateTicketRequestDto
import com.example.network.LoginRequestDto
import com.example.network.NetworkConnectivityObserver
import com.example.network.PmLogResponseDto
import com.example.network.PointOverrideRequestDto
import com.example.network.PointRelinquishRequestDto
import com.example.network.PointTrendsResponseDto
import com.example.network.SubmitPmLogRequestDto
import com.example.network.TelemetryFrameDto
import com.example.network.TicketDto
import com.example.network.TokenResponseDto
import com.example.network.WebSocketConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteRepositorySafetyTest {

    private lateinit var db: OfflineDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OfflineDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `equipment p8 actuation is blocked offline and stale and never queued to room`() = runTest {
        val connectivity = FakeConnectivityObserver(false)
        val wsClient = FakeWebSocketClient()
        val api = RecordingFakeApiService()
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val repo = RemoteHospitalBmsRepository(
            apiService = api,
            webSocketClient = wsClient,
            outboxDao = db.outboxDao(),
            settingsStorage = FakeSettingsStorage(),
            connectivityObserver = connectivity,
            scheduleSyncWork = {},
            scope = scope
        )
        repo.setRole(UserRole.PLANT_ENGINEER)
        repo.start(BackendSettingsConfig(useLiveCloudServer = true))

        val offlineOverride = repo.writeManualOverrideP8("CH-01", "CH01_CHWS_SP", 6.4, RelinquishDuration.HOUR_1)
        assertTrue(offlineOverride.isFailure)
        assertEquals(0, api.overrideCalls)
        assertTrue(db.outboxDao().getPendingTickets().isEmpty())

        // Simulate online transport but STALE WebSocket state
        connectivity.online.value = true
        wsClient.state.value = WebSocketConnectionState.DISCONNECTED
        delay(50)
        assertEquals(TelemetryFreshness.STALE, repo.freshnessState.value)

        val staleRelinquish = repo.relinquishManualP8("CH-01", "CH01_CHWS_SP")
        assertTrue(staleRelinquish.isFailure)
        assertEquals(0, api.relinquishCalls)
    }

    @Test
    fun `field ops actions write to room outbox offline and drain when connectivity returns`() = runTest {
        val connectivity = FakeConnectivityObserver(false)
        val wsClient = FakeWebSocketClient()
        val api = RecordingFakeApiService()
        var syncScheduledCount = 0
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val repo = RemoteHospitalBmsRepository(
            apiService = api,
            webSocketClient = wsClient,
            outboxDao = db.outboxDao(),
            settingsStorage = FakeSettingsStorage(),
            connectivityObserver = connectivity,
            scheduleSyncWork = { syncScheduledCount += 1 },
            scope = scope
        )
        repo.setRole(UserRole.PLANT_ENGINEER)

        // Perform offline Field Ops actions -> must persist into Room entities
        val targetAlarmId = repo.snapshot.value.alarms.first().id
        val ackRes = repo.acknowledgeAlarm(targetAlarmId)
        val ticketRes = repo.createWorkOrder("CH-01", "Low Delta-T", "Inspect strainer", AlarmPriority.P2_HIGH, null)
        val pmRes = repo.submitPmChecklist(6.8, 12.1, 2.2, 210, mapOf("strainer" to true))

        assertTrue(ackRes.isSuccess)
        assertTrue(ticketRes.isSuccess)
        assertTrue(pmRes.isSuccess)
        assertTrue(syncScheduledCount >= 3)
        assertEquals(1, db.outboxDao().getPendingAcks().size)
        assertEquals(1, db.outboxDao().getPendingTickets().size)
        assertEquals(1, db.outboxDao().getPendingPmLogs().size)

        // Restore connectivity -> drain outbox cleanly to FastAPI
        connectivity.online.value = true
        val flushRes = repo.flushOfflineQueue()
        assertEquals(3, flushRes.getOrThrow())
        assertEquals(1, api.ackCalls)
        assertEquals(1, api.ticketCalls)
        assertEquals(1, api.pmCalls)
        assertTrue(db.outboxDao().getPendingAcks().isEmpty())
        assertTrue(db.outboxDao().getPendingTickets().isEmpty())
        assertTrue(db.outboxDao().getPendingPmLogs().isEmpty())
    }

    private class FakeConnectivityObserver(initialOnline: Boolean) : NetworkConnectivityObserver {
        val online = MutableStateFlow(initialOnline)
        override val isOnline: StateFlow<Boolean> = online.asStateFlow()
    }

    private class FakeWebSocketClient : BmsTelemetryWebSocketClient {
        val state = MutableStateFlow(WebSocketConnectionState.DISCONNECTED)
        override val connectionState: StateFlow<WebSocketConnectionState> = state.asStateFlow()
        val frames = MutableSharedFlow<TelemetryFrameDto>(extraBufferCapacity = 8)
        override val telemetryFrames: Flow<TelemetryFrameDto> = frames.asSharedFlow()
        override fun connect(wsUrl: String) {
            state.value = WebSocketConnectionState.CONNECTED
        }
        override fun disconnect() {
            state.value = WebSocketConnectionState.DISCONNECTED
        }
    }

    private class FakeSettingsStorage : BmsSettingsStorage {
        private val cfg = MutableStateFlow(BackendSettingsConfig(useLiveCloudServer = true))
        private val jwt = MutableStateFlow<String?>("fake-jwt")
        override val backendConfigFlow: Flow<BackendSettingsConfig> = cfg
        override val jwtTokenFlow: Flow<String?> = jwt
        override suspend fun getBackendConfig() = cfg.value
        override suspend fun saveBackendConfig(baseUrl: String, useLiveCloudServer: Boolean) {
            cfg.value = BackendSettingsConfig(baseUrl, useLiveCloudServer)
        }
        override suspend fun getAuthSession() = PersistedAuthSession("fake-jwt", "engineer", "engineer@hospital.demo")
        override suspend fun saveAuthSession(token: String?, roleName: String?, email: String?) {
            jwt.value = token
        }
        override suspend fun saveActiveRole(role: UserRole) {}
        override suspend fun getActiveRole() = UserRole.PLANT_ENGINEER
        override suspend fun saveLastSyncEpochMs(epochMs: Long) {}
        override suspend fun getLastSyncEpochMs(): Long? = null
    }

    private class RecordingFakeApiService : AetherBmsApiService {
        var overrideCalls = 0
        var relinquishCalls = 0
        var ackCalls = 0
        var ticketCalls = 0
        var pmCalls = 0

        override suspend fun login(request: LoginRequestDto) =
            Result.success(TokenResponseDto("fake-jwt", "bearer", "engineer", request.email, "Engineer"))

        override suspend fun getBuildingSnapshot(): Result<BuildingSnapshotDto> =
            Result.failure(IllegalStateException("Offline test snapshot stub"))

        override suspend fun getPointTrends(pointId: String, range: String): Result<PointTrendsResponseDto> =
            Result.success(PointTrendsResponseDto(pointId, "°C", range, emptyList()))

        override suspend fun overridePoint(pointId: String, request: PointOverrideRequestDto): Result<CommandAckResponseDto> {
            overrideCalls += 1
            return Result.success(CommandAckResponseDto("ok", "Applied"))
        }

        override suspend fun relinquishPoint(pointId: String, request: PointRelinquishRequestDto): Result<CommandAckResponseDto> {
            relinquishCalls += 1
            return Result.success(CommandAckResponseDto("ok", "Relinquished"))
        }

        override suspend fun acknowledgeAlarm(alarmId: String, request: AlarmAckRequestDto): Result<CommandAckResponseDto> {
            ackCalls += 1
            return Result.success(CommandAckResponseDto("ok", "Acked"))
        }

        override suspend fun createTicket(request: CreateTicketRequestDto): Result<TicketDto> {
            ticketCalls += 1
            return Result.success(
                TicketDto("WO-1", request.assetId, request.title, request.description, request.severity, "Engineer", "open", "now")
            )
        }

        override suspend fun submitPmLog(request: SubmitPmLogRequestDto): Result<PmLogResponseDto> {
            pmCalls += 1
            return Result.success(PmLogResponseDto("PM-1", "recorded", "now"))
        }

        override suspend fun recordAttendance(request: AttendanceRequestDto): Result<AttendanceResponseDto> =
            Result.success(AttendanceResponseDto("ATT-1", request.action, "engineer", "now"))
    }
}
