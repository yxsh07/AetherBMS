package com.example.ui.screens.overview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AlarmPriority
import com.example.domain.model.FaultScenario
import com.example.ui.components.AetherCard
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.components.IsaDeviationBar
import com.example.ui.components.color
import com.example.ui.screens.floorplan.EquipmentStripRowCard
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import com.example.viewmodel.BmsUiState
import java.util.Locale

private data class QuickSearchMatch(
    val id: String,
    val title: String,
    val subtitle: String,
    val isZone: Boolean
)

@Composable
fun OverviewScreen(
    uiState: BmsUiState,
    onSearchQueryChange: (String) -> Unit,
    onOpenEquipment: (String) -> Unit,
    onOpenZoneOnFloorplan: (String) -> Unit,
    onOpenAlarms: () -> Unit,
    onTriggerFaultScenario: (FaultScenario) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.snapshot
    val searchMatches = remember(uiState.searchQuery, snap) {
        val q = uiState.searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else {
            val assets = listOf(
                QuickSearchMatch(snap.chiller.id, "${snap.chiller.id} · ${snap.chiller.name}", "CHWS ${snap.chiller.chwsTempC}°C · ${snap.chiller.efficiencyKwPerTr} kW/TR", false),
                QuickSearchMatch(snap.primaryPump.id, "${snap.primaryPump.id} · ${snap.primaryPump.name}", "${snap.primaryPump.vfdPercent}% VFD · ${snap.primaryPump.diffPressureKpa} kPa", false),
                QuickSearchMatch(snap.heatPump.id, "${snap.heatPump.id} · ${snap.heatPump.name}", "Supply ${snap.heatPump.supplyTempC}°C · COP ${snap.heatPump.cop}", false),
                QuickSearchMatch(snap.mainAhu.id, "${snap.mainAhu.id} · ${snap.mainAhu.name}", "SAT ${snap.mainAhu.supplyAirTempC}°C · ${snap.mainAhu.staticPressurePa} Pa", false)
            ) + snap.terminalVavs.map { vav ->
                QuickSearchMatch(vav.id, "${vav.id} · ${vav.name}", "Damper ${vav.damperPercent}% · ${vav.airflowCfm} CFM", false)
            }
            val zones = snap.zones.map { zone ->
                QuickSearchMatch(zone.id, "${zone.shortTitle} (${zone.boptestZoneId})", "${zone.tempC}°C · ${zone.rhPercent}% RH", true)
            }
            (assets + zones).filter {
                it.id.lowercase().contains(q) || it.title.lowercase().contains(q)
            }.take(6)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Overview",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "Level 1 · Role: ${uiState.activeRole.label}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = AetherPalette.TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AetherPalette.PurpleTint
                ) {
                    Text(
                        text = "2s Telemetry",
                        style = AetherTelemetryType.MicroCode,
                        color = AetherPalette.PurplePrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Quick Search Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val searchShape = RoundedCornerShape(20.dp)
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(6.dp, searchShape, ambientColor = Color(0x12334168), spotColor = Color(0x14334168))
                        .testTag("overview_quick_search"),
                    placeholder = {
                        Text(
                            text = "Search asset ID (CH-01, AHU-01) or zone",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AetherPalette.TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = AetherPalette.TextSecondary)
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = AetherPalette.TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = searchShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AetherPalette.SurfaceCard,
                        unfocusedContainerColor = AetherPalette.SurfaceCard,
                        focusedBorderColor = AetherPalette.PurplePrimary,
                        unfocusedBorderColor = AetherPalette.HairlineSubtle,
                        focusedTextColor = AetherPalette.TextPrimary,
                        unfocusedTextColor = AetherPalette.TextPrimary
                    )
                )

                if (searchMatches.isNotEmpty()) {
                    AetherCard {
                        Text("QUICK JUMP", style = AetherTelemetryType.MicroCode, color = AetherPalette.PurplePrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        searchMatches.forEachIndexed { idx, match ->
                            if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = AetherPalette.HairlineSubtle)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSearchQueryChange("")
                                        if (match.isZone) onOpenZoneOnFloorplan(match.id)
                                        else onOpenEquipment(match.id)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(match.title, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(match.subtitle, style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AetherPalette.TextMuted)
                            }
                        }
                    }
                }
            }
        }

        // 4 KPI Hero Cards (2x2 Grid)
        item {
            val rootCauseCount = snap.activeRootCauseAlarms.size
            val highestPriority = snap.highestActiveAlarmPriority
            val compliancePct = snap.nabhCompliancePercent
            val compliantZones = snap.zones.count { it.isNabhCompliant }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OverviewKpiCard(
                        title = "Plant Efficiency",
                        value = String.format(Locale.US, "%.2f", snap.chiller.efficiencyKwPerTr),
                        unit = "kW/TR",
                        subtitle = "COP ${String.format(Locale.US, "%.2f", snap.chiller.cop)} · ${snap.chiller.powerKw.toInt()} kW",
                        accentColor = AetherPalette.PurplePrimary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_plant_efficiency"),
                        onClick = { onOpenEquipment("CH-01") }
                    )
                    OverviewKpiCard(
                        title = "Cooling Load",
                        value = String.format(Locale.US, "%.1f", snap.chiller.coolingLoadTr),
                        unit = "TR",
                        subtitle = "ΔT ${String.format(Locale.US, "%.1f", snap.chiller.deltaTC)}°C · ${snap.chiller.flowLps} L/s",
                        accentColor = AetherPalette.BlueAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_cooling_load"),
                        onClick = { onOpenEquipment("CH-01") }
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OverviewKpiCard(
                        title = "NABH Compliance",
                        value = "$compliancePct%",
                        unit = "",
                        subtitle = "$compliantZones/${snap.zones.size} zones nominal",
                        accentColor = if (compliancePct == 100) AetherPalette.RunningGreenText else AetherPalette.AlarmP2Text,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_nabh_compliance"),
                        onClick = { onOpenZoneOnFloorplan("CORE_OT") }
                    )
                    OverviewKpiCard(
                        title = "Root-Cause Alarms",
                        value = "$rootCauseCount",
                        unit = "ACTIVE",
                        subtitle = highestPriority?.label ?: "All systems nominal",
                        accentColor = highestPriority?.color() ?: AetherPalette.RunningGreenText,
                        alarmBadge = highestPriority,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_active_alarms"),
                        onClick = onOpenAlarms
                    )
                }
            }
        }

        // Chiller Plant & Air Handling Summary Strips (Exact Equipment Card Rhythm)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AetherPalette.BlueIconCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = AetherPalette.BlueAccent, modifier = Modifier.size(18.dp))
                    }
                    Text("Chiller Plant", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                }

                EquipmentStripRowCard(
                    drawableRes = R.drawable.ic_chiller_line,
                    assetId = snap.chiller.id,
                    assetSubtitle = snap.chiller.name,
                    metricText = "CHWS ${String.format(Locale.US, "%.1f", snap.chiller.chwsTempC)}°C",
                    state = snap.chiller.state,
                    testTag = "summary_asset_ch-01",
                    onClick = { onOpenEquipment(snap.chiller.id) }
                )

                EquipmentStripRowCard(
                    drawableRes = R.drawable.ic_pump_line,
                    assetId = snap.primaryPump.id,
                    assetSubtitle = "Primary Pump",
                    metricText = "${snap.primaryPump.vfdPercent}% VFD",
                    state = snap.primaryPump.state,
                    testTag = "summary_asset_chwp-01",
                    onClick = { onOpenEquipment(snap.primaryPump.id) }
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AetherPalette.PurpleTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Air, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(18.dp))
                    }
                    Text("Air Handling & Deviation Bands", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                }

                EquipmentStripRowCard(
                    drawableRes = R.drawable.img_ahu_unit_1796830030857,
                    assetId = snap.mainAhu.id,
                    assetSubtitle = "Main AHU",
                    metricText = "Supply ${String.format(Locale.US, "%.1f", snap.mainAhu.supplyAirTempC)}°C",
                    state = snap.mainAhu.state,
                    testTag = "summary_asset_ahu-01",
                    onClick = { onOpenEquipment(snap.mainAhu.id) }
                )

                AetherCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IsaDeviationBar(
                            value = snap.chiller.chwsTempC.toFloat(),
                            scaleMin = 4.5f,
                            scaleMax = 10.0f,
                            normalMin = 6.0f,
                            normalMax = 8.0f,
                            label = "CH-01 Leaving Water",
                            rangeText = "6.0–8.0°C",
                            valueText = "${String.format(Locale.US, "%.1f", snap.chiller.chwsTempC)}°C"
                        )
                        IsaDeviationBar(
                            value = snap.mainAhu.supplyAirTempC.toFloat(),
                            scaleMin = 10.5f,
                            scaleMax = 18.0f,
                            normalMin = 13.0f,
                            normalMax = 15.5f,
                            label = "AHU-01 Supply Air",
                            rangeText = "13.0–15.5°C",
                            valueText = "${String.format(Locale.US, "%.1f", snap.mainAhu.supplyAirTempC)}°C"
                        )
                    }
                }
            }
        }

        // Fault Simulator Quick Strip
        item {
            AetherCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(18.dp))
                    Text("Fault & Interlock Simulator", style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FaultScenario.entries.forEach { scenario ->
                        val isRestore = scenario == FaultScenario.RESTORE_NOMINAL
                        Surface(
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("sim_${scenario.name.lowercase()}")
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onTriggerFaultScenario(scenario) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isRestore) AetherPalette.PurpleTint else AetherPalette.SurfaceRaised,
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = scenario.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isRestore) AetherPalette.PurplePrimary else AetherPalette.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewKpiCard(
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    alarmBadge: AlarmPriority? = null,
    onClick: () -> Unit
) {
    AetherCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        contentPadding = 16.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = AetherPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (alarmBadge != null) {
                IsaAlarmShapeBadge(priority = alarmBadge, size = 18.dp)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = AetherTelemetryType.HeroValue,
                color = AetherPalette.TextPrimary
            )
            if (unit.isNotEmpty()) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = unit,
                    style = AetherTelemetryType.MicroCode,
                    color = accentColor,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = AetherPalette.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
