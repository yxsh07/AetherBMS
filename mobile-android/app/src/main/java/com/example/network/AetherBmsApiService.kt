package com.example.network

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.Json

/**
 * Runtime backend configuration toggled from the Settings screen.
 * Defaults to Mock Demo mode with standard Android Emulator localhost URL (10.0.2.2:8080).
 */
data class BackendSettingsConfig(
    val baseUrl: String = DEFAULT_EMULATOR_BASE_URL,
    val useLiveCloudServer: Boolean = false
) {
    val normalizedBaseUrl: String
        get() {
            val trimmed = baseUrl.trim().trimEnd('/')
            return when {
                trimmed.isEmpty() -> DEFAULT_EMULATOR_BASE_URL
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                else -> "http://$trimmed"
            }
        }

    val webSocketUrl: String
        get() {
            val clean = normalizedBaseUrl
                .removePrefix("https://")
                .removePrefix("http://")
            val scheme = if (normalizedBaseUrl.startsWith("https://")) "wss" else "ws"
            return "$scheme://$clean/ws/telemetry"
        }

    fun webSocketUrlWithToken(jwtToken: String?): String =
        if (jwtToken.isNullOrBlank()) webSocketUrl else "$webSocketUrl?token=$jwtToken"

    companion object {
        const val DEFAULT_EMULATOR_BASE_URL = "http://10.0.2.2:8080"
        const val SAMPLE_LAN_BASE_URL = "http://192.168.1.100:8000"
    }
}

/**
 * Clean REST client contract ready for Retrofit or Ktor HttpClient implementation in Antigravity.
 *
 * Endpoint Map:
 * - GET  /api/v1/building/snapshot
 * - GET  /api/v1/points/{id}/trends
 * - POST /api/v1/points/{id}/override
 * - POST /api/v1/points/{id}/relinquish
 * - POST /api/v1/alarms/{id}/ack
 * - POST /api/v1/tickets
 * - POST /api/v1/pm-logs
 */
interface AetherBmsApiService {
    suspend fun login(request: LoginRequestDto): Result<TokenResponseDto>
    suspend fun getBuildingSnapshot(): Result<BuildingSnapshotDto>
    suspend fun getPointTrends(pointId: String, range: String = "24h"): Result<PointTrendsResponseDto>
    suspend fun overridePoint(pointId: String, request: PointOverrideRequestDto): Result<CommandAckResponseDto>
    suspend fun relinquishPoint(pointId: String, request: PointRelinquishRequestDto): Result<CommandAckResponseDto>
    suspend fun acknowledgeAlarm(alarmId: String, request: AlarmAckRequestDto): Result<CommandAckResponseDto>
    suspend fun createTicket(request: CreateTicketRequestDto): Result<TicketDto>
    suspend fun submitPmLog(request: SubmitPmLogRequestDto): Result<PmLogResponseDto>
    suspend fun recordAttendance(request: AttendanceRequestDto): Result<AttendanceResponseDto>
    suspend fun getFloors(): Result<List<FloorSummaryDto>> = Result.success(emptyList())
    suspend fun getFloorSnapshot(floorCode: String): Result<FloorSnapshotDto> =
        Result.failure(UnsupportedOperationException("Multi-floor snapshot not supported"))
    suspend fun exportAuditReport(format: String): Result<ByteArray> =
        Result.failure(UnsupportedOperationException("Audit report export not supported"))
}

enum class WebSocketConnectionState(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting…"),
    CONNECTED("Connected"),
    MOCK_LOOPBACK("Mock Demo Loop")
}

/**
 * WebSocket streaming interface targeting ws://<BASE_URL>/ws/telemetry.
 * Implement with OkHttp WebSocket or Ktor WebSockets in Google Antigravity.
 */
interface BmsTelemetryWebSocketClient {
    val connectionState: StateFlow<WebSocketConnectionState>
    val telemetryFrames: Flow<TelemetryFrameDto>

    fun connect(wsUrl: String)
    fun disconnect()
}

/**
 * Shared JSON serializer instance configured for lenient FastAPI payload parsing.
 */
object BmsNetworkJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }
}

/**
 * Default placeholder WebSocket client used while running in Mock Demo mode.
 */
class MockTelemetryWebSocketClient : BmsTelemetryWebSocketClient {
    private val _state = MutableStateFlow(WebSocketConnectionState.MOCK_LOOPBACK)
    override val connectionState: StateFlow<WebSocketConnectionState> = _state.asStateFlow()
    override val telemetryFrames: Flow<TelemetryFrameDto> = emptyFlow()

    override fun connect(wsUrl: String) {
        _state.value = WebSocketConnectionState.MOCK_LOOPBACK
    }

    override fun disconnect() {
        _state.value = WebSocketConnectionState.DISCONNECTED
    }
}
