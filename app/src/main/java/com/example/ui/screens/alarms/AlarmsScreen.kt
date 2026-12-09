package com.example.ui.screens.alarms

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AlarmPriority
import com.example.domain.model.BmsAlarm
import com.example.domain.model.FaultScenario
import com.example.domain.model.UserRole
import com.example.domain.model.WorkOrderStatus
import com.example.ui.components.AetherCard
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.components.color
import com.example.ui.components.pillBgColor
import com.example.ui.components.textColor
import com.example.ui.components.tintColor
import com.example.ui.screens.fieldops.CreateWorkOrderDialog
import com.example.ui.screens.fieldops.TicketDraft
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import com.example.viewmodel.BmsUiState

private enum class AlarmsSegment(val label: String, val icon: ImageVector) {
    ALARMS("Alarms", Icons.Outlined.Notifications),
    TRENDS("Trends", Icons.AutoMirrored.Rounded.TrendingUp),
    WORK_ORDERS("Work Orders", Icons.Outlined.Assignment)
}

@Composable
fun AlarmsScreen(
    uiState: BmsUiState,
    onTogglePriorityFilter: (AlarmPriority?) -> Unit,
    onToggleRootCauseOnly: (Boolean) -> Unit,
    onAcknowledgeAlarm: (String) -> Unit,
    onCreateWorkOrderFromAlarm: (assetId: String, title: String, description: String, priority: AlarmPriority, photoLabel: String?) -> Unit,
    onInspectAssetOrZone: (String) -> Unit,
    onTriggerFaultScenario: (FaultScenario) -> Unit,
    onAdvanceWorkOrder: (String, WorkOrderStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.snapshot
    var activeSegment by remember { mutableStateOf(AlarmsSegment.ALARMS) }
    var trendRangeLabel by remember { mutableStateOf("Last 24h") }
    var selectedSampleIdx by remember { mutableIntStateOf(8) } // Peak 42.5°C at 3:20 PM
    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var ticketDraftForModal by remember { mutableStateOf<TicketDraft?>(null) }

    val unackByPriority = remember(snap.alarms) {
        AlarmPriority.entries.associateWith { p ->
            snap.alarms.count { it.priority == p && !it.isAcknowledged }
        }
    }
    val filteredAlarms = remember(snap.alarms, uiState.alarmPriorityFilter, uiState.rootCauseOnly) {
        snap.alarms.filter { alarm ->
            val matchesPriority = uiState.alarmPriorityFilter == null || alarm.priority == uiState.alarmPriorityFilter
            val matchesRoot = !uiState.rootCauseOnly || alarm.isRootCause
            matchesPriority && matchesRoot
        }
    }
    val rootCauseGroupedAlarms = remember(filteredAlarms) {
        filteredAlarms.filter { it.suppressedChildren.isNotEmpty() }
    }
    val standardAlarms = remember(filteredAlarms) {
        filteredAlarms.filter { it.suppressedChildren.isEmpty() }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row: "Alarms & Trends / Monitor. Diagnose. Resolve." + "Floor 1 v" + Overflow Simulate Fault menu
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alarms & Trends",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "Monitor. Diagnose. Resolve.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = AetherPalette.TextSecondary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pillShape = RoundedCornerShape(22.dp)
                    Surface(
                        modifier = Modifier.shadow(6.dp, pillShape, ambientColor = Color(0x14334168), spotColor = Color(0x16334168)),
                        shape = pillShape,
                        color = AetherPalette.SurfaceCard,
                        border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Layers, contentDescription = "Floor 1", tint = AetherPalette.TextPrimary, modifier = Modifier.size(16.dp))
                            Text("Floor 1", style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = AetherPalette.TextPrimary, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Overflow Menu with "Simulate Fault" Demo Scenarios
                    Box {
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .shadow(6.dp, CircleShape, ambientColor = Color(0x14334168), spotColor = Color(0x16334168))
                                .testTag("alarms_overflow_menu_button")
                                .clip(CircleShape)
                                .clickable { overflowMenuExpanded = true },
                            shape = CircleShape,
                            color = AetherPalette.SurfaceCard,
                            border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Simulate Fault overflow menu",
                                    tint = AetherPalette.TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = overflowMenuExpanded,
                            onDismissRequest = { overflowMenuExpanded = false },
                            containerColor = AetherPalette.SurfaceCard,
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Science, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(16.dp))
                                        Text("SIMULATE FAULT (DEMO)", style = AetherTelemetryType.MicroCode, color = AetherPalette.PurplePrimary)
                                    }
                                },
                                onClick = {},
                                enabled = false
                            )
                            FaultScenario.entries.forEach { scenario ->
                                DropdownMenuItem(
                                    modifier = Modifier.testTag("overflow_sim_${scenario.name.lowercase()}"),
                                    text = {
                                        Column {
                                            Text(scenario.label, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                                            Text(scenario.description, style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                                        }
                                    },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        onTriggerFaultScenario(scenario)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3-Way Segmented Pill Control (Alarms | Trends | Work Orders)
        item {
            val pillShape = RoundedCornerShape(28.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, pillShape, ambientColor = Color(0x12334168), spotColor = Color(0x14334168)),
                shape = pillShape,
                color = AetherPalette.SurfaceCard,
                border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlarmsSegment.entries.forEach { seg ->
                        val selected = activeSegment == seg
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("alarms_seg_${seg.name.lowercase()}")
                                .clip(RoundedCornerShape(22.dp))
                                .background(if (selected) AetherPalette.PillActiveDark else Color.Transparent)
                                .clickable { activeSegment = seg }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = seg.icon,
                                contentDescription = seg.label,
                                tint = if (selected) AetherPalette.PillActiveText else AetherPalette.TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = seg.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = if (selected) AetherPalette.PillActiveText else AetherPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 4-Column Pastel-Tinted Severity KPI Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeverityPastelCard(
                    priority = AlarmPriority.P1_CRITICAL,
                    label = "Critical",
                    count = unackByPriority[AlarmPriority.P1_CRITICAL] ?: 0,
                    selected = uiState.alarmPriorityFilter == AlarmPriority.P1_CRITICAL,
                    icon = Icons.Rounded.Warning,
                    labelColor = AetherPalette.AlarmP1Text,
                    onClick = { onTogglePriorityFilter(AlarmPriority.P1_CRITICAL) },
                    modifier = Modifier.weight(1f)
                )
                SeverityPastelCard(
                    priority = AlarmPriority.P2_HIGH,
                    label = "High",
                    count = unackByPriority[AlarmPriority.P2_HIGH] ?: 0,
                    selected = uiState.alarmPriorityFilter == AlarmPriority.P2_HIGH,
                    icon = Icons.Rounded.Warning,
                    labelColor = AetherPalette.TextPrimary,
                    onClick = { onTogglePriorityFilter(AlarmPriority.P2_HIGH) },
                    modifier = Modifier.weight(1f)
                )
                SeverityPastelCard(
                    priority = AlarmPriority.P3_MEDIUM,
                    label = "Medium",
                    count = unackByPriority[AlarmPriority.P3_MEDIUM] ?: 0,
                    selected = uiState.alarmPriorityFilter == AlarmPriority.P3_MEDIUM,
                    icon = Icons.Rounded.Error,
                    labelColor = AetherPalette.TextPrimary,
                    onClick = { onTogglePriorityFilter(AlarmPriority.P3_MEDIUM) },
                    modifier = Modifier.weight(1f)
                )
                SeverityPastelCard(
                    priority = AlarmPriority.P4_INFO,
                    label = "Info",
                    count = unackByPriority[AlarmPriority.P4_INFO] ?: 0,
                    selected = uiState.alarmPriorityFilter == AlarmPriority.P4_INFO,
                    icon = Icons.Rounded.Info,
                    labelColor = AetherPalette.TextSecondary,
                    onClick = { onTogglePriorityFilter(AlarmPriority.P4_INFO) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (activeSegment) {
            AlarmsSegment.WORK_ORDERS -> {
                item {
                    AetherCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Linked Work Orders (${snap.workOrders.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = AetherPalette.TextPrimary
                            )
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { ticketDraftForModal = TicketDraft() },
                                shape = RoundedCornerShape(14.dp),
                                color = AetherPalette.PillActiveDark
                            ) {
                                Text(
                                    text = "+ New Ticket",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AetherPalette.PillActiveText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        snap.workOrders.forEachIndexed { idx, wo ->
                            if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = AetherPalette.HairlineSubtle)
                            val nextStatus = when (wo.status) {
                                WorkOrderStatus.OPEN -> WorkOrderStatus.IN_PROGRESS
                                WorkOrderStatus.IN_PROGRESS -> WorkOrderStatus.NO_ACCESS
                                WorkOrderStatus.NO_ACCESS -> WorkOrderStatus.CLOSED
                                WorkOrderStatus.CLOSED -> WorkOrderStatus.OPEN
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(wo.title, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                                    Text("${wo.id} · ${wo.assetId} · ${wo.assignee}", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onAdvanceWorkOrder(wo.id, nextStatus) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = AetherPalette.PurpleTint
                                ) {
                                    Text(
                                        text = wo.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AetherPalette.PurplePrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AlarmsSegment.ALARMS -> {
                // Anti-Alarm-Fatigue Collapsible Root-Cause FDD Card(s)
                rootCauseGroupedAlarms.forEach { rootAlarm ->
                    item(key = rootAlarm.id) {
                        RootCauseFddCard(
                            alarm = rootAlarm,
                            activeRole = uiState.activeRole,
                            onAcknowledge = { onAcknowledgeAlarm(rootAlarm.id) },
                            onCreateWorkOrder = {
                                ticketDraftForModal = TicketDraft(
                                    assetId = rootAlarm.assetId,
                                    title = "Resolve ${rootAlarm.title}",
                                    description = "${rootAlarm.subsystem} (${rootAlarm.measuredValue}, limit ${rootAlarm.limitValue}). ${rootAlarm.suppressedChildren.size} correlated zone warnings suppressed.",
                                    priority = rootAlarm.priority
                                )
                            },
                            onInspectAsset = onInspectAssetOrZone
                        )
                    }
                }

                // Active Alarms Card matching reference screenshot + inline actions
                item {
                    AetherCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Active Alarms (${snap.alarms.count { !it.isAcknowledged }})",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                color = AetherPalette.TextPrimary
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (uiState.alarmPriorityFilter != null) {
                                            onTogglePriorityFilter(null)
                                        } else {
                                            onToggleRootCauseOnly(!uiState.rootCauseOnly)
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        uiState.alarmPriorityFilter != null -> "Show All"
                                        uiState.rootCauseOnly -> "Root Cause Only"
                                        else -> "View All"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AetherPalette.PurplePrimary
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Filter alarms",
                                    tint = AetherPalette.PurplePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (standardAlarms.isEmpty() && rootCauseGroupedAlarms.isEmpty()) {
                            Text(
                                text = "No active alarms in this filter. Plant within ASHRAE 170 envelope.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AetherPalette.TextSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            standardAlarms.forEachIndexed { idx, alarm ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        color = AetherPalette.HairlineSubtle
                                    )
                                }
                                ExpandableAlarmRow(
                                    alarm = alarm,
                                    activeRole = uiState.activeRole,
                                    onAcknowledge = { onAcknowledgeAlarm(alarm.id) },
                                    onCreateWorkOrder = {
                                        ticketDraftForModal = TicketDraft(
                                            assetId = alarm.assetId,
                                            title = alarm.title,
                                            description = "${alarm.subsystem} · Measured ${alarm.measuredValue} (${alarm.limitValue})",
                                            priority = alarm.priority
                                        )
                                    },
                                    onInspect = { onInspectAssetOrZone(alarm.assetId) }
                                )
                            }
                        }
                    }
                }

                // Signature Temperature Trends Card at bottom of Alarms tab (matches screenshot)
                item {
                    TemperatureTrendsHeroCard(
                        outletSamples = snap.trendChws24h,
                        zoneSamples = snap.trendZoneAvg24h,
                        trendRangeLabel = trendRangeLabel,
                        onToggleRange = {
                            trendRangeLabel = if (trendRangeLabel == "Last 24h") "Last 7d" else "Last 24h"
                        },
                        selectedIndex = selectedSampleIdx.coerceIn(0, (snap.trendChws24h.size - 1).coerceAtLeast(0)),
                        onSelectIndex = { selectedSampleIdx = it }
                    )
                }
            }

            AlarmsSegment.TRENDS -> {
                // Multi-Series Analytics Sub-Tab
                item {
                    TemperatureTrendsHeroCard(
                        outletSamples = snap.trendChws24h,
                        zoneSamples = snap.trendZoneAvg24h,
                        trendRangeLabel = trendRangeLabel,
                        onToggleRange = {
                            trendRangeLabel = if (trendRangeLabel == "Last 24h") "Last 7d" else "Last 24h"
                        },
                        selectedIndex = selectedSampleIdx.coerceIn(0, (snap.trendChws24h.size - 1).coerceAtLeast(0)),
                        onSelectIndex = { selectedSampleIdx = it }
                    )
                }
                item {
                    ChwsVsChwrAnalyticsCard(
                        chwsSamples = snap.trendChwsWater24h,
                        chwrSamples = snap.trendChwrWater24h,
                        currentDeltaT = snap.chiller.deltaTC
                    )
                }
                item {
                    PlantEfficiencyKwTrCard(
                        kwPerTrSamples = snap.trendEfficiencyKwPerTr24h,
                        currentKwPerTr = snap.chiller.efficiencyKwPerTr
                    )
                }
                item {
                    ZoneComfortComplianceCard(
                        complianceSamples = snap.trendComfortCompliance24h,
                        currentCompliancePercent = snap.nabhCompliancePercent
                    )
                }
            }
        }
    }

    ticketDraftForModal?.let { draft ->
        CreateWorkOrderDialog(
            initialDraft = draft,
            onDismiss = { ticketDraftForModal = null },
            onSubmit = onCreateWorkOrderFromAlarm
        )
    }
}

@Composable
private fun TemperatureTrendsHeroCard(
    outletSamples: List<Float>,
    zoneSamples: List<Float>,
    trendRangeLabel: String,
    onToggleRange: () -> Unit,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    AetherCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.QueryStats,
                    contentDescription = "Temperature Trends",
                    tint = AetherPalette.PurplePrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Temperature Trends",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                    color = AetherPalette.TextPrimary
                )
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleRange),
                shape = RoundedCornerShape(14.dp),
                color = AetherPalette.SurfaceRaised
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = trendRangeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = AetherPalette.TextPrimary
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Change range",
                        tint = AetherPalette.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrendLegendDot(color = AetherPalette.PurplePrimary, label = "CH-01 Outlet")
            Spacer(modifier = Modifier.width(18.dp))
            TrendLegendDot(color = AetherPalette.PurpleLight, label = "Zone Average")
        }

        Spacer(modifier = Modifier.height(10.dp))

        InteractiveTemperatureAreaChart(
            outletSamples = outletSamples,
            zoneSamples = zoneSamples,
            selectedIndex = selectedIndex,
            onSelectIndex = onSelectIndex,
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .testTag("alarms_temperature_chart")
        )
    }
}

/**
 * Collapsible Anti-Alarm-Fatigue FDD Root-Cause Card:
 * Displays parent Root Cause ("P2 HIGH · Low Chilled Water ΔT Syndrome — CH-01, ΔT = 2.9°C"),
 * pulsing indicator that stops on Acknowledge, expandable "3 correlated downstream zone warnings suppressed"
 * drawer, and Acknowledge / Create Work Order / Jump to Asset actions.
 */
@Composable
private fun RootCauseFddCard(
    alarm: BmsAlarm,
    activeRole: UserRole,
    onAcknowledge: () -> Unit,
    onCreateWorkOrder: () -> Unit,
    onInspectAsset: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val canAck = if (alarm.priority == AlarmPriority.P1_CRITICAL) activeRole.canAcknowledgeP1 else activeRole.canAcknowledgeRoutine

    val pulseAlpha = if (!alarm.isAcknowledged) {
        val infiniteTransition = rememberInfiniteTransition(label = "root_alarm_pulse")
        val anim by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
            label = "root_pulse_alpha"
        )
        anim
    } else 1f

    AetherCard(
        contentPadding = 16.dp,
        borderColor = if (alarm.isAcknowledged) AetherPalette.HairlineBorder else alarm.priority.color().copy(alpha = 0.45f),
        modifier = Modifier.testTag("root_cause_fdd_card")
    ) {
        // Root-Cause Tag + Timestamp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (alarm.isAcknowledged) AetherPalette.SurfaceRaised else alarm.priority.pillBgColor()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(if (alarm.isAcknowledged) AetherPalette.TextMuted else alarm.priority.color())
                    )
                    Text(
                        text = "${alarm.priority.code} ${if (alarm.priority == AlarmPriority.P2_HIGH) "HIGH" else "CRITICAL"} · ROOT CAUSE FDD",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = if (alarm.isAcknowledged) AetherPalette.TextSecondary else alarm.priority.textColor()
                    )
                }
            }
            Text(
                text = if (alarm.isAcknowledged) "Ack · ${alarm.acknowledgedByRole?.shortLabel ?: ""} ${alarm.acknowledgedAt ?: ""}" else alarm.timestamp,
                style = MaterialTheme.typography.labelSmall,
                color = AetherPalette.TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.Top) {
            IsaAlarmShapeBadge(priority = alarm.priority, size = 26.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alarm.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                    color = AetherPalette.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${alarm.subsystem} · ${alarm.limitValue}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AetherPalette.TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Collapsible Suppressed Children Drawer
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("root_cause_expand_suppressed")
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = !expanded },
            shape = RoundedCornerShape(14.dp),
            color = AetherPalette.SurfaceRaised,
            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "${alarm.suppressedChildren.size} correlated downstream zone warnings suppressed",
                            style = MaterialTheme.typography.labelMedium,
                            color = AetherPalette.TextPrimary
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = AetherPalette.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = expanded) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        alarm.suppressedChildren.forEach { child ->
                            HorizontalDivider(color = AetherPalette.HairlineBorder)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onInspectAsset(child.assetId) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(child.title, style = MaterialTheme.typography.labelMedium, color = AetherPalette.TextPrimary)
                                    Text("${child.subsystem} · ${child.measuredValue}", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                                }
                                Text("VIEW →", style = AetherTelemetryType.MicroCode, color = AetherPalette.PurplePrimary)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Action Row: Acknowledge | Create Work Order | Jump to Asset
        AlarmActionStrip(
            alarm = alarm,
            canAck = canAck,
            onAcknowledge = onAcknowledge,
            onCreateWorkOrder = onCreateWorkOrder,
            onInspect = { onInspectAsset(alarm.assetId) }
        )
    }
}

@Composable
private fun ExpandableAlarmRow(
    alarm: BmsAlarm,
    activeRole: UserRole,
    onAcknowledge: () -> Unit,
    onCreateWorkOrder: () -> Unit,
    onInspect: () -> Unit
) {
    var actionsExpanded by remember { mutableStateOf(false) }
    val canAck = if (alarm.priority == AlarmPriority.P1_CRITICAL) activeRole.canAcknowledgeP1 else activeRole.canAcknowledgeRoutine

    val pulseAlpha = if (!alarm.isAcknowledged && alarm.priority != AlarmPriority.P4_INFO) {
        val infiniteTransition = rememberInfiniteTransition(label = "alarm_row_pulse_${alarm.id}")
        val anim by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
            label = "row_pulse"
        )
        anim
    } else 1f

    val subtitleText = when {
        alarm.isAcknowledged -> "Ack by ${alarm.acknowledgedByRole?.shortLabel ?: "Eng"} · ${alarm.acknowledgedAt ?: alarm.timestamp}"
        alarm.priority == AlarmPriority.P4_INFO -> alarm.subsystem
        else -> "${alarm.subsystem} · ${alarm.measuredValue} (${alarm.limitValue})"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("alarm_card_${alarm.id.lowercase()}")
                .clickable { actionsExpanded = !actionsExpanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (alarm.isAcknowledged) AetherPalette.HairlineBorder else alarm.priority.color())
            )
            Spacer(modifier = Modifier.width(10.dp))

            IsaAlarmShapeBadge(priority = alarm.priority, size = 24.dp)
            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alarm.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                    color = AetherPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = AetherPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = alarm.timestamp,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = AetherPalette.TextSecondary
                )

                val pillBg = if (alarm.isAcknowledged) AetherPalette.SurfaceRaised else alarm.priority.pillBgColor()
                val pillFg = if (alarm.isAcknowledged) AetherPalette.TextSecondary else alarm.priority.textColor()
                val dotColor = if (alarm.isAcknowledged) AetherPalette.TextMuted else alarm.priority.color()
                val statusWord = when {
                    alarm.isAcknowledged -> "Ack"
                    alarm.priority == AlarmPriority.P4_INFO -> "Info"
                    else -> "Active"
                }

                Row(
                    modifier = Modifier
                        .testTag("ack_alarm_${alarm.id.lowercase()}")
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .clickable(enabled = !alarm.isAcknowledged && canAck, onClick = onAcknowledge)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusWord,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = pillFg
                    )
                }
            }
        }

        AnimatedVisibility(visible = actionsExpanded) {
            Box(modifier = Modifier.padding(top = 10.dp)) {
                AlarmActionStrip(
                    alarm = alarm,
                    canAck = canAck,
                    onAcknowledge = onAcknowledge,
                    onCreateWorkOrder = onCreateWorkOrder,
                    onInspect = onInspect
                )
            }
        }
    }
}

@Composable
private fun AlarmActionStrip(
    alarm: BmsAlarm,
    canAck: Boolean,
    onAcknowledge: () -> Unit,
    onCreateWorkOrder: () -> Unit,
    onInspect: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !alarm.isAcknowledged && canAck, onClick = onAcknowledge),
            shape = RoundedCornerShape(12.dp),
            color = if (!alarm.isAcknowledged && canAck) AetherPalette.PillActiveDark else AetherPalette.SurfaceRaised
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Acknowledge",
                    tint = if (!alarm.isAcknowledged && canAck) AetherPalette.PillActiveText else AetherPalette.TextMuted,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (alarm.isAcknowledged) "Acked" else "Ack",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!alarm.isAcknowledged && canAck) AetherPalette.PillActiveText else AetherPalette.TextMuted
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1.25f)
                .height(36.dp)
                .testTag("create_wo_from_${alarm.id.lowercase()}")
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onCreateWorkOrder),
            shape = RoundedCornerShape(12.dp),
            color = AetherPalette.PurpleTint
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Icon(Icons.Rounded.AddTask, contentDescription = "Create Work Order", tint = AetherPalette.PurplePrimary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Create WO", style = MaterialTheme.typography.labelSmall, color = AetherPalette.PurplePrimary)
            }
        }

        Surface(
            modifier = Modifier
                .weight(1.1f)
                .height(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onInspect),
            shape = RoundedCornerShape(12.dp),
            color = AetherPalette.SurfaceRaised,
            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Jump to Asset", tint = AetherPalette.TextPrimary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(alarm.assetId.take(7), style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextPrimary)
            }
        }
    }
}

@Composable
private fun SeverityPastelCard(
    priority: AlarmPriority,
    label: String,
    count: Int,
    selected: Boolean,
    icon: ImageVector,
    labelColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .shadow(6.dp, shape, ambientColor = Color(0x12334168), spotColor = Color(0x14334168))
            .testTag("alarm_tile_${priority.code.lowercase()}")
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = priority.tintColor(),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.5.dp,
            color = if (selected) priority.color() else Color.White
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (priority == AlarmPriority.P4_INFO) AetherPalette.AlarmP4Slate else priority.color(),
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = "$count",
                style = AetherTelemetryType.HeroValue.copy(fontSize = 22.sp),
                color = AetherPalette.TextPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                color = labelColor,
                maxLines = 1
            )
        }
    }
}
