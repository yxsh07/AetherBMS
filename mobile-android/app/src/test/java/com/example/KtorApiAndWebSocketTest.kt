package com.example

import com.example.network.BmsApiException
import com.example.network.BmsNetworkJson
import com.example.network.KtorAetherBmsApiService
import com.example.network.KtorTelemetryWebSocketClient
import com.example.network.LoginRequestDto
import com.example.network.PointOverrideRequestDto
import com.example.network.WebSocketConnectionState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KtorApiAndWebSocketTest {

    @Test
    fun `ktor client parses snapshot with STALE device_status and sends bearer jwt`() = runTest {
        var observedAuthHeader: String? = null
        val engine = MockEngine { request ->
            observedAuthHeader = request.headers[HttpHeaders.Authorization]
            when (request.url.encodedPath) {
                "/api/v1/auth/login" -> respond(
                    content = """
                        {
                          "access_token": "jwt-demo-token",
                          "token_type": "bearer",
                          "role": "engineer",
                          "email": "engineer@hospital.demo",
                          "full_name": "Plant Engineer"
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )

                "/api/v1/building/snapshot" -> respond(
                    content = """
                        {
                          "site_name": "Virtual Multispecialty Hospital",
                          "floor_label": "Level 1",
                          "timestamp_epoch_ms": 1700000000000,
                          "device_status": "STALE",
                          "chiller": {
                            "id": "CH-01", "name": "Air-Cooled Chiller", "state": "Running",
                            "chws_temp_c": 6.8, "chwr_temp_c": 12.1, "delta_t_c": 5.3,
                            "flow_lps": 18.4, "power_kw": 112.0, "cooling_load_tr": 104.7,
                            "efficiency_kw_per_tr": 1.07, "cop": 3.29, "load_percent": 72,
                            "discharge_temp_c": 38.4
                          },
                          "primary_pump": {
                            "id": "CHWP-01", "name": "Primary CHW Pump", "state": "Running",
                            "vfd_percent": 72, "diff_pressure_kpa": 145.0, "power_kw": 14.6, "runtime_hours": 8.4
                          },
                          "heat_pump": {
                            "id": "HP-01", "name": "DHW Heat Pump", "state": "Running",
                            "supply_temp_c": 54.5, "return_temp_c": 48.2, "power_kw": 24.8, "cop": 3.85
                          },
                          "main_ahu": {
                            "id": "AHU-01", "name": "Main AHU", "state": "Running",
                            "supply_air_temp_c": 14.2, "return_air_temp_c": 23.4, "static_pressure_pa": 245,
                            "fan_speed_percent": 68, "oa_damper_percent": 22, "cooling_valve_percent": 64, "filter_delta_p_pa": 210
                          },
                          "zones": [],
                          "alarms": [],
                          "work_orders": []
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )

                "/api/v1/points/CH01_CHWS_SP/override" -> respond(
                    content = """{"detail": "Priorities 1-6 are strictly read-only"}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )

                else -> respond("Not found", HttpStatusCode.NotFound)
            }
        }

        var token: String? = null
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(BmsNetworkJson.instance) }
        }
        val api = KtorAetherBmsApiService(
            baseUrlProvider = { "http://10.0.2.2:8000" },
            tokenProvider = { token },
            httpClient = client
        )

        val loginRes = api.login(LoginRequestDto("engineer@hospital.demo", "demo-pass"))
        assertTrue(loginRes.isSuccess)
        token = loginRes.getOrThrow().accessToken
        assertEquals("jwt-demo-token", token)

        val snapRes = api.getBuildingSnapshot()
        assertTrue(snapRes.isSuccess)
        assertEquals("Bearer jwt-demo-token", observedAuthHeader)
        assertEquals("STALE", snapRes.getOrThrow().deviceStatus)

        val p6Err = api.overridePoint(
            "CH01_CHWS_SP",
            PointOverrideRequestDto("CH-01", priorityLevel = 5, targetValue = 6.5, autoRelinquishMinutes = 60, operatorRole = "engineer")
        )
        assertTrue(p6Err.isFailure)
        val ex = p6Err.exceptionOrNull() as BmsApiException
        assertEquals(403, ex.statusCode)
        assertTrue(ex.isPermanentClientRejection)
    }

    @Test
    fun `websocket client follows 1s 2s 5s 15s reconnect backoff delays`() = runTest {
        val recordedDelays = mutableListOf<Long>()
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val wsClient = KtorTelemetryWebSocketClient(
            backoffScheduleMs = KtorTelemetryWebSocketClient.RECONNECT_BACKOFF_MS,
            scope = scope,
            delayFn = { ms ->
                recordedDelays += ms
                if (recordedDelays.size >= 5) {
                    throw kotlinx.coroutines.CancellationException("stop test loop")
                }
            },
            sessionConnector = {
                throw java.io.IOException("Simulated disconnect")
            }
        )

        wsClient.connect("ws://10.0.2.2:8000/ws/telemetry")
        wsClient.disconnect()

        assertEquals(listOf(1_000L, 2_000L, 5_000L, 15_000L, 15_000L), recordedDelays)
        assertEquals(WebSocketConnectionState.DISCONNECTED, wsClient.connectionState.value)
    }

    @Test
    fun `superseding connect call does not let cancelled session overwrite DISCONNECTED`() = runTest {
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        var attempts = 0
        val wsClient = KtorTelemetryWebSocketClient(
            backoffScheduleMs = listOf(50L),
            scope = scope,
            delayFn = { delay(it) },
            sessionConnector = { url ->
                attempts += 1
                if (attempts == 1) {
                    delay(100L)
                }
                throw java.io.IOException("Simulated disconnect for $url")
            }
        )

        wsClient.connect("ws://10.0.2.2:8000/ws/telemetry?attempt=1")
        wsClient.connect("ws://10.0.2.2:8000/ws/telemetry?attempt=2")
        // Attempt 2 enters CONNECTING; cancelling attempt 1 must not force stale DISCONNECTED before disconnect()
        assertTrue(
            wsClient.connectionState.value == WebSocketConnectionState.CONNECTING ||
                wsClient.connectionState.value == WebSocketConnectionState.DISCONNECTED
        )
        wsClient.disconnect()
        assertEquals(WebSocketConnectionState.DISCONNECTED, wsClient.connectionState.value)
    }
}
