package com.example.ui.screens.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ConnectionMode
import com.example.domain.model.ControllablePoint
import com.example.domain.model.EquipmentRunState
import com.example.domain.model.RelinquishDuration
import com.example.domain.model.TelemetryFreshness
import com.example.domain.model.UserRole
import com.example.ui.components.AetherCard
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.components.IsaDeviationBar
import com.example.ui.components.IsaStatusPill
import com.example.ui.components.pillBgColor
import com.example.ui.components.textColor
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import com.example.viewmodel.BmsUiState
import java.util.Locale

private data class DetailMetric(val label: String, val value: String)

private enum class EquipmentSubTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Outlined.BarChart),
    CONTROLS("Controls", Icons.Outlined.Tune),
    TRENDS("Trends", Icons.AutoMirrored.Rounded.TrendingUp),
    ALARMS("Alarms", Icons.Outlined.Notifications)
}

@Composable
fun EquipmentDetailScreen(
    assetId: String,
    uiState: BmsUiState,
    onNavigateBack: () -> Unit,
    onSelectRole: (UserRole) -> Unit,
    onCommitOverrideP8: (assetId: String, pointId: String, targetValue: Double, duration: RelinquishDuration) -> Unit,
    onRelinquishP8: (assetId: String, pointId: String) -> Unit,
    onAcknowledgeAlarm: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.snapshot
    val role = uiState.activeRole

    val assetCode: String
    val assetName: String
    val heroImageRes: Int
    val assetState: EquipmentRunState
    val headerMetrics: List<DetailMetric>
    val loadPercent: Int
    val powerStr: String
    val copStr: String
    val efficiencyStr: String
    val controllablePoints: List<ControllablePoint>

    when (assetId) {
        "CH-01" -> {
            val ch = snap.chiller
            assetCode = ch.id
            assetName = ch.name
            heroImageRes = R.drawable.img_chiller_3d_1796830029500
            assetState = ch.state
            headerMetrics = listOf(
                DetailMetric("Leaving Water", "${String.format(Locale.US, "%.1f", ch.chwsTempC)} °C"),
                DetailMetric("Entering Water", "${String.format(Locale.US, "%.1f", ch.chwrTempC)}°C"),
                DetailMetric("Load", "${ch.loadPercent}%"),
                DetailMetric("Power", "${String.format(Locale.US, "%.1f", ch.powerKw)} kW")
            )
            loadPercent = ch.loadPercent
            powerStr = "${String.format(Locale.US, "%.1f", ch.powerKw)} kW"
            copStr = String.format(Locale.US, "%.2f", ch.cop)
            efficiencyStr = "${String.format(Locale.US, "%.2f", ch.efficiencyKwPerTr)} kW/TR"
            controllablePoints = listOf(ch.setpointPoint)
        }
        "CHWP-01" -> {
            val pump = snap.primaryPump
            assetCode = pump.id
            assetName = pump.name
            heroImageRes = R.drawable.ic_pump_line
            assetState = pump.state
            headerMetrics = listOf(
                DetailMetric("VFD Speed", "${pump.vfdPercent}%"),
                DetailMetric("Diff Press", "${pump.diffPressureKpa.toInt()} kPa"),
                DetailMetric("Flow", "${snap.chiller.flowLps} L/s"),
                DetailMetric("Power", "${pump.powerKw} kW")
            )
            loadPercent = pump.vfdPercent
            powerStr = "${pump.powerKw} kW"
            copStr = "${pump.diffPressureKpa.toInt()} kPa"
            efficiencyStr = "91%"
            controllablePoints = listOf(pump.vfdPoint)
        }
        "HP-01" -> {
            val hp = snap.heatPump
            assetCode = hp.id
            assetName = hp.name
            heroImageRes = R.drawable.img_chiller_3d_1796830029500
            assetState = hp.state
            headerMetrics = listOf(
                DetailMetric("DHW Supply", "${hp.supplyTempC}°C"),
                DetailMetric("DHW Return", "${hp.returnTempC}°C"),
                DetailMetric("COP", "${hp.cop}"),
                DetailMetric("Power", "${hp.powerKw} kW")
            )
            loadPercent = 66
            powerStr = "${hp.powerKw} kW"
            copStr = "${hp.cop}"
            efficiencyStr = "94%"
            controllablePoints = listOf(hp.setpointPoint)
        }
        else -> {
            val floorEquip = uiState.floorEquipment.firstOrNull { it.id == assetId }
            if (floorEquip != null && floorEquip.id != "AHU-01") {
                assetCode = floorEquip.id
                assetName = floorEquip.name
                heroImageRes = when {
                    floorEquip.brickClass.contains("Chiller", ignoreCase = true) -> R.drawable.img_chiller_3d_1796830029500
                    floorEquip.brickClass.contains("Pump", ignoreCase = true) -> R.drawable.ic_pump_line
                    else -> R.drawable.img_ahu_unit_1796830030857
                }
                assetState = when {
                    floorEquip.hasManualP8 -> EquipmentRunState.MANUAL_OVERRIDE
                    floorEquip.status.equals("fault", ignoreCase = true) -> EquipmentRunState.FAULT
                    else -> EquipmentRunState.RUNNING
                }
                val metricPairs = floorEquip.keyMetrics.entries.take(4).map { (k, v) ->
                    DetailMetric(k.substringAfterLast("."), String.format(Locale.US, "%.1f", v))
                }
                headerMetrics = if (metricPairs.isNotEmpty()) metricPairs else listOf(
                    DetailMetric("Level", floorEquip.floorCode),
                    DetailMetric("Status", floorEquip.status)
                )
                loadPercent = 72
                powerStr = floorEquip.keyMetrics.entries.firstOrNull { it.key.contains("power_kw") }
                    ?.let { "${String.format(Locale.US, "%.1f", it.value)} kW" } ?: "—"
                copStr = floorEquip.floorCode
                efficiencyStr = floorEquip.subsystem
                controllablePoints = floorEquip.controllablePoints.ifEmpty { listOf(snap.mainAhu.supplyTempPoint) }
            } else {
                val ahu = snap.mainAhu
                assetCode = ahu.id
                assetName = ahu.name
                heroImageRes = R.drawable.img_ahu_unit_1796830030857
                assetState = ahu.state
                headerMetrics = listOf(
                    DetailMetric("Supply Air", "${String.format(Locale.US, "%.1f", ahu.supplyAirTempC)}°C"),
                    DetailMetric("Return Air", "${String.format(Locale.US, "%.1f", ahu.returnAirTempC)}°C"),
                    DetailMetric("Fan Load", "${ahu.fanSpeedPercent}%"),
                    DetailMetric("Static", "${ahu.staticPressurePa} Pa")
                )
                loadPercent = ahu.fanSpeedPercent
                powerStr = "18.4 kW"
                copStr = "${ahu.oaDamperPercent}% OA"
                efficiencyStr = "${ahu.coolingValvePercent}% Valve"
                controllablePoints = listOf(
                    ahu.supplyTempPoint,
                    ahu.fanSpeedPoint,
                    ahu.coolingValvePoint
                )
            }
        }
    }

    var activeSubTab by remember(assetId) { mutableStateOf(EquipmentSubTab.OVERVIEW) }
    var selectedPointIdx by remember(assetId) { mutableIntStateOf(0) }
    val activePoint = controllablePoints[selectedPointIdx.coerceIn(0, controllablePoints.lastIndex)]
    var showConfirmDialog by remember { mutableStateOf(false) }
    var roleMenuExpanded by remember { mutableStateOf(false) }

    val isWaitingConfirmation = uiState.pendingControlPointId == activePoint.id
    val priorityArray = activePoint.priorityArray
    val isMechanicLocked = !role.canEditControls
    val isPriorityOrRecipeLocked = priorityArray.isControlBlocked
    val isOfflineOrStaleBlocked = uiState.connectionMode == ConnectionMode.OFFLINE_QUEUE ||
        (uiState.backendConfig.useLiveCloudServer && uiState.freshnessState != TelemetryFreshness.LIVE)
    val canEditNow = !isMechanicLocked && !isPriorityOrRecipeLocked && !isWaitingConfirmation && !isOfflineOrStaleBlocked

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background)
    ) {
        // Exact Top Bar matching Chiller_Equipment_Control_Dashboard mockup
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
                    .testTag("equipment_detail_back")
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
                text = "Equipment control",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = AetherPalette.TextPrimary
            )

            Box {
                Surface(
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("equipment_detail_menu")
                        .clip(CircleShape)
                        .clickable { roleMenuExpanded = true },
                    shape = CircleShape,
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = "Operator role menu",
                            tint = AetherPalette.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = roleMenuExpanded,
                    onDismissRequest = { roleMenuExpanded = false },
                    containerColor = AetherPalette.SurfaceCard
                ) {
                    UserRole.entries.forEach { r ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${r.label}${if (r == role) " (Active)" else ""}",
                                    color = if (r == role) AetherPalette.PurplePrimary else AetherPalette.TextPrimary
                                )
                            },
                            onClick = {
                                onSelectRole(r)
                                roleMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Equipment Card with 3D Chiller Render + 4-Column Metric Strip
            item {
                AetherCard(contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = heroImageRes),
                            contentDescription = assetName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(114.dp)
                                .height(72.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(54.dp)
                                .background(AetherPalette.HairlineBorder)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = assetCode,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = AetherPalette.TextPrimary
                                )
                                IsaStatusPill(state = assetState)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = assetName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AetherPalette.TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = AetherPalette.HairlineSubtle)
                    Spacer(modifier = Modifier.height(14.dp))

                    // 4-Column Hairline-Divided Metric Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        headerMetrics.forEachIndexed { idx, metric ->
                            if (idx > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(32.dp)
                                        .background(AetherPalette.HairlineBorder)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = metric.value,
                                    style = AetherTelemetryType.MetricValue.copy(fontSize = 15.5.sp),
                                    color = AetherPalette.TextPrimary,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = metric.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = AetherPalette.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 4-Way Segmented Pill Bar (Overview / Controls / Trends / Alarms)
            item {
                val trackShape = RoundedCornerShape(24.dp)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = trackShape,
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EquipmentSubTab.entries.forEach { tab ->
                            val selected = activeSubTab == tab
                            Row(
                                modifier = Modifier
                                    .weight(if (selected) 1.25f else 1f)
                                    .height(42.dp)
                                    .testTag("equip_subtab_${tab.name.lowercase()}")
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(if (selected) AetherPalette.PillActiveDark else Color.Transparent)
                                    .clickable { activeSubTab = tab }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) AetherPalette.PillActiveText else AetherPalette.TextPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) AetherPalette.PillActiveText else AetherPalette.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Sub-Tab Content
            when (activeSubTab) {
                EquipmentSubTab.OVERVIEW -> {
                    // Performance Section Header
                    item {
                        SectionIconHeader(
                            icon = Icons.Rounded.MonitorHeart,
                            title = "Performance"
                        )
                    }

                    // Performance Card: Purple Gradient Radial Donut Ring + Power / COP / Efficiency
                    item {
                        AetherCard(contentPadding = 18.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(124.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PurpleDonutGauge(
                                        percent = loadPercent,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "$loadPercent%",
                                            style = AetherTelemetryType.HeroValue.copy(fontSize = 25.sp),
                                            color = AetherPalette.TextPrimary
                                        )
                                        Text(
                                            text = "Load",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AetherPalette.TextSecondary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(16.dp))
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(92.dp)
                                        .background(AetherPalette.HairlineBorder)
                                )
                                Spacer(modifier = Modifier.width(16.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    PerformanceStatRow(
                                        icon = Icons.Rounded.Bolt,
                                        iconTint = AetherPalette.PurplePrimary,
                                        label = "Power",
                                        value = powerStr
                                    )
                                    PerformanceStatRow(
                                        icon = Icons.Rounded.AcUnit,
                                        iconTint = AetherPalette.BlueAccent,
                                        label = "COP",
                                        value = copStr
                                    )
                                    PerformanceStatRow(
                                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                        iconTint = AetherPalette.RunningGreen,
                                        label = "Efficiency",
                                        value = efficiencyStr
                                    )
                                }
                            }
                        }
                    }

                    // Setpoints & Control Section Header
                    item {
                        SectionIconHeader(
                            icon = Icons.Outlined.Settings,
                            title = "Setpoints & Control"
                        )
                    }

                    // Setpoints & Control White Card (Exact match to screenshot + real Safe Control!)
                    item {
                        AetherCard(contentPadding = 16.dp) {
                            // Row 1: Setpoint with lavender pill button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = canEditNow) { showConfirmDialog = true }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeviceThermostat,
                                        contentDescription = activePoint.label,
                                        tint = AetherPalette.PurplePrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = activePoint.label,
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                                            color = AetherPalette.TextPrimary
                                        )
                                        Text(
                                            text = "${formatVal(activePoint.minValue, activePoint.unit)} – ${formatVal(activePoint.maxValue, activePoint.unit)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AetherPalette.TextSecondary
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .testTag("edit_safe_control_button")
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable(enabled = canEditNow) { showConfirmDialog = true },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (canEditNow) AetherPalette.PurpleTint else AetherPalette.SurfaceRaised
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isWaitingConfirmation) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = AetherPalette.PurplePrimary
                                            )
                                        } else {
                                            Text(
                                                text = formatVal(activePoint.activeValue, activePoint.unit),
                                                style = AetherTelemetryType.CompactValue.copy(fontSize = 15.sp),
                                                color = if (canEditNow) AetherPalette.TextPrimary else AetherPalette.TextMuted
                                            )
                                            Icon(
                                                imageVector = if (canEditNow) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.Lock,
                                                contentDescription = "Edit setpoint",
                                                tint = if (canEditNow) AetherPalette.PurplePrimary else AetherPalette.TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 12.dp),
                                color = AetherPalette.HairlineSubtle
                            )

                            // Row 2: Chiller / Equipment Status & Manual Override Switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PowerSettingsNew,
                                        contentDescription = "Equipment Status",
                                        tint = AetherPalette.PurplePrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "$assetCode Status",
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                                            color = AetherPalette.TextPrimary
                                        )
                                        Text(
                                            text = when {
                                                isWaitingConfirmation -> "Waiting for equipment confirmation…"
                                                isOfflineOrStaleBlocked -> "Blocked (${uiState.freshnessState.label} — Live Connection Required)"
                                                isMechanicLocked -> "Engineer Role Required"
                                                isPriorityOrRecipeLocked -> "Locked by P${priorityArray.higherPriorityLockSlot?.level ?: 12} Interlock"
                                                priorityArray.hasManualP8 -> "Manual P8 Override Active"
                                                else -> "Manual Override Available"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isPriorityOrRecipeLocked) AetherPalette.AlarmP2Text else AetherPalette.TextSecondary
                                        )
                                    }
                                }

                                Switch(
                                    checked = assetState == EquipmentRunState.RUNNING || assetState == EquipmentRunState.MANUAL_OVERRIDE,
                                    enabled = canEditNow,
                                    onCheckedChange = {
                                        if (priorityArray.hasManualP8) {
                                            onRelinquishP8(activePoint.assetId, activePoint.id)
                                        } else {
                                            showConfirmDialog = true
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = AetherPalette.PurplePrimary,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = AetherPalette.HairlineBorder
                                    )
                                )
                            }
                        }
                    }

                    // Status Note Soft Lavender Card (Exact match to screenshot + P8 Relinquish trigger!)
                    item {
                        val fallback = priorityArray.fallbackAfterP8
                        val fallbackVal = fallback.value?.let { formatVal(it, activePoint.unit) } ?: "Auto"

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = AetherPalette.PurpleSurfaceNote,
                            border = BorderStroke(1.dp, AetherPalette.PurpleTint)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = "Status Note",
                                        tint = AetherPalette.PurplePrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Status Note",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = AetherPalette.TextPrimary
                                        )
                                        Text(
                                            text = when {
                                                priorityArray.hasManualP8 -> "Manual P8 active (${formatVal(activePoint.activeValue, activePoint.unit)}). Relinquishing restores P${fallback.level} ($fallbackVal)."
                                                isPriorityOrRecipeLocked -> "Control locked by plant interlock. Inspect BACnet Priority Array in Controls tab."
                                                else -> "Operating within normal parameters."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AetherPalette.TextSecondary
                                        )
                                    }
                                }
                                if (priorityArray.hasManualP8 && !isMechanicLocked) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { onRelinquishP8(activePoint.assetId, activePoint.id) },
                                        enabled = !isOfflineOrStaleBlocked && !isWaitingConfirmation,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("relinquish_p8_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, AetherPalette.PurplePrimary)
                                    ) {
                                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Relinquish P8 (Restore P${fallback.level} -> $fallbackVal)",
                                            color = AetherPalette.PurplePrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                EquipmentSubTab.CONTROLS -> {
                    if (controllablePoints.size > 1) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                controllablePoints.forEachIndexed { idx, pt ->
                                    val sel = idx == selectedPointIdx
                                    Surface(
                                        modifier = Modifier
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedPointIdx = idx },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (sel) AetherPalette.PillActiveDark else AetherPalette.SurfaceCard,
                                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = pt.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (sel) AetherPalette.PillActiveText else AetherPalette.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        AetherCard(modifier = Modifier.testTag("safe_control_panel")) {
                            Text(
                                text = "Safe Confirmed Control",
                                style = MaterialTheme.typography.titleMedium,
                                color = AetherPalette.TextPrimary
                            )
                            Text(
                                text = "${activePoint.label} · Active ${formatVal(activePoint.activeValue, activePoint.unit)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AetherPalette.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            if (isMechanicLocked) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("rbac_locked_banner"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = AetherPalette.SurfaceRaised,
                                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = AetherPalette.TextSecondary, modifier = Modifier.size(18.dp))
                                        Text("Engineer Role Required — switch role via top-right menu.", style = MaterialTheme.typography.bodySmall, color = AetherPalette.TextPrimary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            if (isPriorityOrRecipeLocked) {
                                val lockMsg = priorityArray.higherPriorityLockSlot?.let {
                                    "Locked by Priority P${it.level} (${it.name})"
                                } ?: "Locked by Auto Recipe: ${priorityArray.autoRecipeReason}"
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("priority_lock_banner"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = AetherPalette.AlarmP2Tint,
                                    border = BorderStroke(1.dp, AetherPalette.AlarmP2High.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = AetherPalette.AlarmP2Text, modifier = Modifier.size(18.dp))
                                        Text(lockMsg, style = MaterialTheme.typography.bodySmall, color = AetherPalette.AlarmP2Text)
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            if (isOfflineOrStaleBlocked) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("offline_stale_control_lock_banner"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = AetherPalette.AlarmP2Tint,
                                    border = BorderStroke(1.dp, AetherPalette.AlarmP2High.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = AetherPalette.AlarmP2Text, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Equipment actuation blocked (${uiState.freshnessState.label}). Reconnect to Live Cloud before writing Priority 8.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AetherPalette.AlarmP2Text
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            Button(
                                onClick = { showConfirmDialog = true },
                                enabled = canEditNow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AetherPalette.PurplePrimary,
                                    contentColor = AetherPalette.PillActiveText
                                )
                            ) {
                                if (isWaitingConfirmation) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Waiting for equipment confirmation…")
                                } else {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        when {
                                            isOfflineOrStaleBlocked -> "Live Connection Required (${uiState.freshnessState.label})"
                                            isMechanicLocked -> "Engineer Role Required"
                                            else -> "Issue P8 Safe Override"
                                        }
                                    )
                                }
                            }

                            if (priorityArray.hasManualP8) {
                                val fallback = priorityArray.fallbackAfterP8
                                val fbVal = fallback.value?.let { formatVal(it, activePoint.unit) } ?: "Auto"
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onRelinquishP8(activePoint.assetId, activePoint.id) },
                                    enabled = !isMechanicLocked && !isWaitingConfirmation && !isOfflineOrStaleBlocked,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, AetherPalette.PurplePrimary)
                                ) {
                                    Text(
                                        text = "Relinquish P8 (Restore P${fallback.level} Auto -> $fbVal)",
                                        color = AetherPalette.PurplePrimary
                                    )
                                }
                            }
                        }
                    }

                    item {
                        BacnetPriorityArrayCard(priorityArray = priorityArray)
                    }
                }

                EquipmentSubTab.TRENDS -> {
                    item {
                        AetherCard {
                            Text(
                                text = "Analog Operating Envelopes",
                                style = MaterialTheme.typography.titleMedium,
                                color = AetherPalette.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                IsaDeviationBar(
                                    value = snap.chiller.deltaTC.toFloat(),
                                    scaleMin = 2.0f,
                                    scaleMax = 8.5f,
                                    normalMin = 4.5f,
                                    normalMax = 6.5f,
                                    label = "CHWS / CHWR ΔT",
                                    rangeText = "4.5–6.5°C",
                                    valueText = "${String.format(Locale.US, "%.1f", snap.chiller.deltaTC)}°C"
                                )
                                IsaDeviationBar(
                                    value = snap.mainAhu.supplyAirTempC.toFloat(),
                                    scaleMin = 10.5f,
                                    scaleMax = 18.0f,
                                    normalMin = 13.0f,
                                    normalMax = 15.5f,
                                    label = "AHU-01 Supply Air Temp",
                                    rangeText = "13.0–15.5°C",
                                    valueText = "${String.format(Locale.US, "%.1f", snap.mainAhu.supplyAirTempC)}°C"
                                )
                                IsaDeviationBar(
                                    value = snap.mainAhu.staticPressurePa.toFloat(),
                                    scaleMin = 120f,
                                    scaleMax = 340f,
                                    normalMin = 200f,
                                    normalMax = 280f,
                                    label = "Duct Static Pressure",
                                    rangeText = "200–280 Pa",
                                    valueText = "${snap.mainAhu.staticPressurePa} Pa"
                                )
                            }
                        }
                    }
                }

                EquipmentSubTab.ALARMS -> {
                    val assetAlarms = snap.alarms.filter { it.assetId == assetCode }
                    item {
                        AetherCard {
                            Text(
                                text = "Asset Alarms (${assetAlarms.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = AetherPalette.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (assetAlarms.isEmpty()) {
                                Text(
                                    text = "No active alarms for $assetCode.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AetherPalette.TextSecondary
                                )
                            } else {
                                assetAlarms.forEachIndexed { idx, alarm ->
                                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = AetherPalette.HairlineSubtle)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            IsaAlarmShapeBadge(priority = alarm.priority, size = 22.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(alarm.title, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                                                Text("${alarm.measuredValue} (Limit: ${alarm.limitValue})", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable(enabled = !alarm.isAcknowledged) { onAcknowledgeAlarm(alarm.id) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (alarm.isAcknowledged) AetherPalette.SurfaceRaised else alarm.priority.pillBgColor()
                                        ) {
                                            Text(
                                                text = if (alarm.isAcknowledged) "Ack" else "Acknowledge",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (alarm.isAcknowledged) AetherPalette.TextSecondary else alarm.priority.textColor(),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog) {
        SafeControlConfirmDialog(
            point = activePoint,
            onDismiss = { showConfirmDialog = false },
            onConfirm = { targetVal, duration ->
                showConfirmDialog = false
                onCommitOverrideP8(activePoint.assetId, activePoint.id, targetVal, duration)
            }
        )
    }
}

@Composable
private fun SectionIconHeader(icon: ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(AetherPalette.PurpleTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = AetherPalette.PurplePrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            color = AetherPalette.TextPrimary
        )
    }
}

@Composable
private fun PerformanceStatRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = AetherPalette.TextSecondary
            )
        }
        Text(
            text = value,
            style = AetherTelemetryType.CompactValue.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            color = AetherPalette.TextPrimary
        )
    }
}

@Composable
private fun PurpleDonutGauge(
    percent: Int,
    modifier: Modifier = Modifier
) {
    val sweep = (percent.coerceIn(0, 100) / 100f) * 360f
    Canvas(modifier = modifier.padding(8.dp)) {
        val strokeWidth = 12.dp.toPx()
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)

        // Soft lavender track
        drawArc(
            color = AetherPalette.SurfaceRaised,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Purple-to-lavender gradient active arc
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    AetherPalette.PurpleLight,
                    AetherPalette.PurplePrimary,
                    Color(0xFF7B61FF),
                    AetherPalette.PurpleLight
                )
            ),
            startAngle = -90f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}
