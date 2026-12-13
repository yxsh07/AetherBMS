package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.TelemetryFreshness
import com.example.network.BackendSettingsConfig
import com.example.network.WebSocketConnectionState
import com.example.ui.components.AetherCard
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    config: BackendSettingsConfig,
    pendingSyncCount: Int,
    freshnessState: TelemetryFreshness = TelemetryFreshness.LIVE,
    webSocketState: WebSocketConnectionState = WebSocketConnectionState.MOCK_LOOPBACK,
    authStatusLabel: String = "Mock Demo Operator",
    lastSuccessfulUpdateEpochMs: Long? = null,
    onNavigateBack: () -> Unit,
    onSaveConfig: (baseUrl: String, useLiveCloudServer: Boolean) -> Unit,
    onRetryConnection: () -> Unit = {},
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var baseUrlInput by remember(config.baseUrl) { mutableStateOf(config.baseUrl) }
    var useLiveServer by remember(config.useLiveCloudServer) { mutableStateOf(config.useLiveCloudServer) }
    val previewConfig = remember(baseUrlInput, useLiveServer) {
        BackendSettingsConfig(baseUrl = baseUrlInput, useLiveCloudServer = useLiveServer)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background)
    ) {
        // Header matching Equipment Control polish
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                modifier = Modifier
                    .size(44.dp)
                    .testTag("settings_back_button")
                    .clip(CircleShape)
                    .clickable(onClick = onNavigateBack),
                shape = CircleShape,
                color = AetherPalette.SurfaceCard,
                border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                        contentDescription = "Navigate back",
                        tint = AetherPalette.TextPrimary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(start = 4.dp)
                    )
                }
            }

            Text(
                text = "Backend Settings",
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                color = AetherPalette.TextPrimary
            )

            Spacer(modifier = Modifier.size(44.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Data Source Mode Selector (Mock Demo vs Live Cloud Server)
            item {
                AetherCard(modifier = Modifier.testTag("settings_mode_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Cloud, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Telemetry Data Source", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                            Text("Switch between built-in physics simulator and FastAPI cloud", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = AetherPalette.SurfaceRaised,
                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp)
                        ) {
                            ModeTogglePill(
                                label = "Mock Demo",
                                selected = !useLiveServer,
                                onClick = { useLiveServer = false },
                                testTag = "settings_mode_mock",
                                modifier = Modifier.weight(1f)
                            )
                            ModeTogglePill(
                                label = "Live Cloud Server",
                                selected = useLiveServer,
                                onClick = { useLiveServer = true },
                                testTag = "settings_mode_live",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (useLiveServer) AetherPalette.PurpleSurfaceNote else AetherPalette.RunningGreenBg
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (useLiveServer) Icons.Rounded.Dns else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (useLiveServer) AetherPalette.PurplePrimary else AetherPalette.RunningGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (useLiveServer) {
                                    "Live Cloud selected — targets FastAPI + TimescaleDB + BOPTEST at configured URL (safe Mock fallback while offline)."
                                } else {
                                    "Mock Demo active (Default) — 2-second hospital chiller, AHU, and 5-zone BOPTEST physics loop running locally."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AetherPalette.TextPrimary
                            )
                        }
                    }
                }
            }

            // 2. FastAPI Backend Base URL & WebSocket Endpoint
            item {
                AetherCard(modifier = Modifier.testTag("settings_url_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Api, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Backend Base URL", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                            Text("FastAPI + TimescaleDB + BOPTEST Server", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = { Text("Server Base URL") },
                        placeholder = { Text(BackendSettingsConfig.DEFAULT_EMULATOR_BASE_URL) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_base_url_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AetherPalette.PurplePrimary,
                            unfocusedBorderColor = AetherPalette.HairlineBorder
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Quick Presets: Android Emulator vs Physical Phone LAN IP
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UrlPresetChip(
                            label = "Emulator (10.0.2.2)",
                            onClick = { baseUrlInput = BackendSettingsConfig.DEFAULT_EMULATOR_BASE_URL }
                        )
                        UrlPresetChip(
                            label = "LAN IP (192.168.1.100)",
                            onClick = { baseUrlInput = BackendSettingsConfig.SAMPLE_LAN_BASE_URL }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AetherPalette.SurfaceRaised,
                        border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("DERIVED WEBSOCKET STREAM", style = AetherTelemetryType.MicroCode, color = AetherPalette.TextMuted)
                            Text(
                                text = previewConfig.webSocketUrl,
                                style = AetherTelemetryType.CompactValue.copy(fontSize = 12.sp),
                                color = AetherPalette.PurplePrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { onSaveConfig(baseUrlInput, useLiveServer) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_save_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AetherPalette.PillActiveDark,
                            contentColor = AetherPalette.PillActiveText
                        )
                    ) {
                        Text("Save Backend Configuration", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // 3. Antigravity Export Ready Architecture Summary
            item {
                AetherCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = AetherPalette.BlueAccent, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Antigravity Export Contracts", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                            Text("Kotlin @Serializable REST + Room-Ready Sync Queue", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val endpoints = listOf(
                        "GET" to "/api/v1/building/snapshot",
                        "GET" to "/api/v1/points/{id}/trends",
                        "POST" to "/api/v1/points/{id}/override",
                        "POST" to "/api/v1/points/{id}/relinquish",
                        "POST" to "/api/v1/alarms/{id}/ack",
                        "POST" to "/api/v1/tickets",
                        "POST" to "/api/v1/pm-logs",
                        "WS" to "/ws/telemetry"
                    )
                    endpoints.forEachIndexed { idx, (method, path) ->
                        if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = AetherPalette.HairlineSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (method == "POST") AetherPalette.PurpleTint else AetherPalette.BlueIconCircle
                            ) {
                                Text(
                                    text = method,
                                    style = AetherTelemetryType.MicroCode.copy(fontSize = 9.5.sp),
                                    color = if (method == "POST") AetherPalette.PurplePrimary else AetherPalette.BlueAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(path, style = MaterialTheme.typography.bodySmall, color = AetherPalette.TextPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = AetherPalette.HairlineSubtle)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = AetherPalette.RunningGreen, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Room Outbox ($pendingSyncCount item${if (pendingSyncCount == 1) "" else "s"} pending) · ${freshnessState.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.TextSecondary
                        )
                    }
                    if (config.useLiveCloudServer) {
                        val lastSyncTime = remember(lastSuccessfulUpdateEpochMs) {
                            lastSuccessfulUpdateEpochMs?.let {
                                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(it))
                            } ?: "Waiting first sync"
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Stream: ${webSocketState.label} · Auth: $authStatusLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.TextSecondary
                        )
                        Text(
                            text = "Last successful update: $lastSyncTime",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (freshnessState == TelemetryFreshness.LIVE) AetherPalette.RunningGreenText else AetherPalette.AlarmP2Text
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = onRetryConnection,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AetherPalette.PurplePrimary)
                        ) {
                            Text("Reconnect Stream & Sync Outbox", color = AetherPalette.PurplePrimary)
                        }
                    }
                    if (onSignOut != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                onNavigateBack()
                                onSignOut()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AetherPalette.AlarmP1Critical.copy(alpha = 0.45f))
                        ) {
                            Text("Sign out", color = AetherPalette.AlarmP1Text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) AetherPalette.PillActiveDark else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) AetherPalette.PillActiveText else AetherPalette.TextSecondary
        )
    }
}

@Composable
private fun UrlPresetChip(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = AetherPalette.SurfaceRaised,
        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = AetherPalette.TextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
