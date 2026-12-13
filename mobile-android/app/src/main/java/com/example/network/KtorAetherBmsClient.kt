package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.utils.io.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class BmsApiException(
    val statusCode: Int,
    override val message: String
) : IllegalStateException(message) {
    val isPermanentClientRejection: Boolean
        get() = statusCode in listOf(400, 403, 404, 409, 422)
}

fun createDefaultKtorClient(): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            pingInterval(20, TimeUnit.SECONDS)
            retryOnConnectionFailure(true)
        }
    }
    install(ContentNegotiation) {
        json(BmsNetworkJson.instance)
    }
    install(WebSockets) {
        pingIntervalMillis = 20_000L
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 8_000L
        requestTimeoutMillis = 12_000L
        socketTimeoutMillis = 30_000L
    }
}

class KtorAetherBmsApiService(
    private val baseUrlProvider: () -> String,
    private val tokenProvider: () -> String?,
    private val httpClient: HttpClient = createDefaultKtorClient()
) : AetherBmsApiService {

    private fun url(path: String): String {
        val base = BackendSettingsConfig(baseUrl = baseUrlProvider()).normalizedBaseUrl
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$base$cleanPath"
    }

    override suspend fun login(request: LoginRequestDto): Result<TokenResponseDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/auth/login")) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun getBuildingSnapshot(): Result<BuildingSnapshotDto> = runApiCall {
        val response = httpClient.get(url("/api/v1/building/snapshot")) {
            attachAuthHeader()
        }
        decodeOrThrow(response)
    }

    override suspend fun getPointTrends(pointId: String, range: String): Result<PointTrendsResponseDto> = runApiCall {
        val response = httpClient.get(url("/api/v1/points/$pointId/trends")) {
            attachAuthHeader()
            parameter("range", range)
        }
        decodeOrThrow(response)
    }

    override suspend fun overridePoint(
        pointId: String,
        request: PointOverrideRequestDto
    ): Result<CommandAckResponseDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/points/$pointId/override")) {
            attachAuthHeader()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun relinquishPoint(
        pointId: String,
        request: PointRelinquishRequestDto
    ): Result<CommandAckResponseDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/points/$pointId/relinquish")) {
            attachAuthHeader()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun acknowledgeAlarm(
        alarmId: String,
        request: AlarmAckRequestDto
    ): Result<CommandAckResponseDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/alarms/$alarmId/ack")) {
            attachAuthHeader()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun createTicket(request: CreateTicketRequestDto): Result<TicketDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/tickets")) {
            attachAuthHeader()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun submitPmLog(request: SubmitPmLogRequestDto): Result<PmLogResponseDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/pm-logs")) {
            attachAuthHeader()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun recordAttendance(request: AttendanceRequestDto): Result<AttendanceResponseDto> = runApiCall {
        val response = httpClient.post(url("/api/v1/attendance")) {
            attachAuthHeader()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        decodeOrThrow(response)
    }

    override suspend fun getFloors(): Result<List<FloorSummaryDto>> = runApiCall {
        val response = httpClient.get(url("/api/v1/floors")) {
            attachAuthHeader()
        }
        decodeOrThrow(response)
    }

    override suspend fun getFloorSnapshot(floorCode: String): Result<FloorSnapshotDto> = runApiCall {
        val response = httpClient.get(url("/api/v1/floors/$floorCode/snapshot")) {
            attachAuthHeader()
        }
        decodeOrThrow(response)
    }

    override suspend fun exportAuditReport(format: String): Result<ByteArray> = runCatching {
        val response = httpClient.get(url("/api/v1/audit-logs/export")) {
            attachAuthHeader()
            parameter("format", format)
        }
        if (!response.status.isSuccess()) {
            throw BmsApiException(response.status.value, "Export failed (${response.status.value})")
        }
        response.bodyAsChannel().toByteArray()
    }

    private fun io.ktor.client.request.HttpRequestBuilder.attachAuthHeader() {
        val token = tokenProvider()
        if (!token.isNullOrBlank()) {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
    }

    private suspend inline fun <reified T> decodeOrThrow(response: HttpResponse): T {
        if (response.status.isSuccess()) {
            return response.body()
        }
        val rawBody = runCatching { response.bodyAsText() }.getOrDefault("")
        val parsedDetail = runCatching {
            BmsNetworkJson.instance.decodeFromString<FastApiErrorDto>(rawBody).detail
        }.getOrNull()
        val msg = parsedDetail?.takeIf { it.isNotBlank() }
            ?: "HTTP ${response.status.value}: ${response.status.description}"
        throw BmsApiException(response.status.value, msg)
    }

    private suspend inline fun <T> runApiCall(crossinline block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}

/**
 * Ktor WebSocket client consuming TelemetryFrameDto from ws://<BASE_URL>/ws/telemetry
 * with bounded exponential reconnect backoff: 1s, 2s, 5s, 15s.
 */
class KtorTelemetryWebSocketClient(
    private val httpClient: HttpClient = createDefaultKtorClient(),
    private val backoffScheduleMs: List<Long> = RECONNECT_BACKOFF_MS,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val sessionConnector: suspend (String) -> DefaultClientWebSocketSession = { url ->
        httpClient.webSocketSession(urlString = url)
    }
) : BmsTelemetryWebSocketClient {

    private val _connectionState = MutableStateFlow(WebSocketConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<WebSocketConnectionState> = _connectionState.asStateFlow()

    private val _telemetryFrames = MutableSharedFlow<TelemetryFrameDto>(extraBufferCapacity = 32)
    override val telemetryFrames: Flow<TelemetryFrameDto> = _telemetryFrames.asSharedFlow()

    private var connectionJob: Job? = null
    private val connectionSeq = AtomicLong(0L)

    override fun connect(wsUrl: String) {
        val myToken = connectionSeq.incrementAndGet()
        connectionJob?.cancel()
        connectionJob = scope.launch {
            var attempt = 0
            while (isActive && connectionSeq.get() == myToken) {
                if (connectionSeq.get() == myToken) {
                    _connectionState.value = WebSocketConnectionState.CONNECTING
                }
                try {
                    val session = sessionConnector(wsUrl)
                    if (connectionSeq.get() == myToken) {
                        _connectionState.value = WebSocketConnectionState.CONNECTED
                    }
                    attempt = 0
                    try {
                        for (frame in session.incoming) {
                            if (!isActive || connectionSeq.get() != myToken) break
                            if (frame is Frame.Text) {
                                val textPayload = frame.readText()
                                runCatching {
                                    BmsNetworkJson.instance.decodeFromString<TelemetryFrameDto>(textPayload)
                                }.onSuccess { decoded ->
                                    _telemetryFrames.tryEmit(decoded)
                                }
                            }
                        }
                    } finally {
                        runCatching { session.close() }
                    }
                } catch (ce: CancellationException) {
                    if (connectionSeq.get() == myToken) {
                        _connectionState.value = WebSocketConnectionState.DISCONNECTED
                    }
                    throw ce
                } catch (_: Throwable) {
                    // Fall through to exponential reconnect backoff
                }

                if (!isActive || connectionSeq.get() != myToken) break
                _connectionState.value = WebSocketConnectionState.DISCONNECTED
                val waitMs = backoffScheduleMs[attempt.coerceAtMost(backoffScheduleMs.lastIndex)]
                attempt += 1
                delayFn(waitMs)
            }
        }
    }

    override fun disconnect() {
        connectionSeq.incrementAndGet()
        connectionJob?.cancel()
        connectionJob = null
        _connectionState.value = WebSocketConnectionState.DISCONNECTED
    }

    companion object {
        val RECONNECT_BACKOFF_MS = listOf(1_000L, 2_000L, 5_000L, 15_000L)
    }
}

interface NetworkConnectivityObserver {
    val isOnline: StateFlow<Boolean>
}

class AndroidNetworkConnectivityObserver(context: Context) : NetworkConnectivityObserver {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    init {
        val cm = connectivityManager
        if (cm != null) {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            runCatching {
                cm.registerNetworkCallback(
                    request,
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            _isOnline.value = true
                        }

                        override fun onLost(network: Network) {
                            _isOnline.value = checkCurrentConnectivity()
                        }

                        override fun onCapabilitiesChanged(
                            network: Network,
                            networkCapabilities: NetworkCapabilities
                        ) {
                            _isOnline.value = networkCapabilities.hasCapability(
                                NetworkCapabilities.NET_CAPABILITY_INTERNET
                            )
                        }
                    }
                )
            }
        }
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
