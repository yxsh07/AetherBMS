package com.example.ui.screens.fieldops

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AlarmPriority
import com.example.domain.model.ConnectionMode
import com.example.domain.model.WorkOrder
import com.example.domain.model.WorkOrderStatus
import com.example.ui.components.AetherCard
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import com.example.viewmodel.BmsUiState

@Composable
fun FieldOpsScreen(
    uiState: BmsUiState,
    onToggleShiftAttendance: () -> Unit,
    onSelectWorkOrderFilter: (WorkOrderStatus?) -> Unit,
    onCreateWorkOrder: (assetId: String, title: String, description: String, priority: AlarmPriority, photoLabel: String?) -> Unit,
    onSubmitPmChecklist: (chws: Double, chwr: Double, approach: Double, filterDp: Int, checks: Map<String, Boolean>) -> Unit,
    onFlushOfflineQueue: () -> Unit,
    onToggleConnectionMode: () -> Unit,
    onAdvanceWorkOrder: (String, WorkOrderStatus) -> Unit,
    onClearAuditLog: () -> Unit,
    onExportAuditCsv: () -> Unit = {},
    onExportAuditXlsx: () -> Unit = {},
    onInspectAsset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.snapshot
    val syncQueue = uiState.syncQueue
    val shift = uiState.shiftAttendance
    val role = uiState.activeRole

    var showCreateTicketDialog by remember { mutableStateOf(false) }
    var showQrScannerModal by remember { mutableStateOf(false) }

    val filteredWorkOrders = remember(snap.workOrders, uiState.workOrderFilter) {
        if (uiState.workOrderFilter == null) snap.workOrders
        else snap.workOrders.filter { it.status == uiState.workOrderFilter }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 156.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Field Ops",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "Shift GPS · Work Orders · PM Logs · Offline Sync",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = AetherPalette.TextSecondary
                    )
                }
            }

            // 1. Shift Attendance Geofenced Banner
            item {
                AetherCard(
                    borderColor = if (shift.isCheckedIn) AetherPalette.RunningGreen.copy(alpha = 0.45f) else AetherPalette.HairlineBorder,
                    modifier = Modifier.testTag("shift_attendance_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AetherPalette.RunningGreenBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.GpsFixed, contentDescription = null, tint = AetherPalette.RunningGreen, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = shift.geofenceLabel,
                                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                                        color = AetherPalette.RunningGreenText
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (shift.isCheckedIn) "On-Shift (${role.shortLabel})" else "Shift Standby",
                                style = MaterialTheme.typography.titleMedium,
                                color = AetherPalette.TextPrimary
                            )
                            Text(
                                text = if (shift.isCheckedIn) "Checked In at ${shift.lastActionTime} · GPS ±${shift.gpsAccuracyMeters}m"
                                else "Last status: ${shift.lastActionTime}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AetherPalette.TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Button(
                            onClick = onToggleShiftAttendance,
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("shift_checkin_button"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (shift.isCheckedIn) AetherPalette.SurfaceRaised else AetherPalette.PillActiveDark,
                                contentColor = if (shift.isCheckedIn) AetherPalette.TextPrimary else AetherPalette.PillActiveText
                            )
                        ) {
                            Text(
                                text = if (shift.isCheckedIn) "Check Out" else "Check In",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // 2. Unified Offline Sync Queue Indicator (Overrides, Tickets, PM Logs, Alarm Acks)
            item {
                val isOffline = uiState.connectionMode == ConnectionMode.OFFLINE_QUEUE
                AetherCard(
                    borderColor = if (syncQueue.isNotEmpty() || isOffline) AetherPalette.AlarmP2High.copy(alpha = 0.55f) else AetherPalette.HairlineBorder,
                    modifier = Modifier.testTag("offline_queue_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (syncQueue.isNotEmpty() || isOffline) Icons.Rounded.CloudSync else Icons.Rounded.CloudDone,
                                contentDescription = "Offline Sync Queue",
                                tint = if (syncQueue.isNotEmpty() || isOffline) AetherPalette.AlarmP2High else AetherPalette.RunningGreen,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Offline Sync Queue", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                                Text(
                                    text = when {
                                        syncQueue.isNotEmpty() -> "${syncQueue.size} item${if (syncQueue.size == 1) "" else "s"} queued offline · Auto-flushes online"
                                        isOffline -> "Offline active — new tickets, PM logs & acks buffer locally"
                                        else -> "All plant controls, tickets & PM logs synchronized"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (syncQueue.isNotEmpty() || isOffline) AetherPalette.AlarmP2Text else AetherPalette.TextSecondary
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (syncQueue.isNotEmpty()) AetherPalette.AlarmP2Tint else AetherPalette.RunningGreenBg
                        ) {
                            Text(
                                text = "${syncQueue.size}",
                                style = AetherTelemetryType.MetricValue,
                                color = if (syncQueue.isNotEmpty()) AetherPalette.AlarmP2Text else AetherPalette.RunningGreenText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (syncQueue.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        syncQueue.forEachIndexed { idx, item ->
                            if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = AetherPalette.HairlineSubtle)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                                    Text("${item.entityType.label} · ${item.subtitle} · ${item.createdAt}", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextMuted)
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = AetherPalette.AlarmP2Tint) {
                                    Text(
                                        text = item.status.label,
                                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                                        color = AetherPalette.AlarmP2Text,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onFlushOfflineQueue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sync_offline_queue_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AetherPalette.PurplePrimary,
                                contentColor = AetherPalette.PillActiveText
                            )
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sync Now (${syncQueue.size}) & Go Online", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onToggleConnectionMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("field_ops_toggle_offline"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            Text(
                                text = if (isOffline) "Switch Back to Online (Auto-Flush)" else "Enable Offline Queue Mode",
                                style = MaterialTheme.typography.labelMedium,
                                color = AetherPalette.TextSecondary
                            )
                        }
                    }
                }
            }

            // 3. Work Orders & Tickets Section with Status Filter Chips + New Ticket Button
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Work Orders & Tickets", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                            Text("${snap.workOrders.count { it.status != WorkOrderStatus.CLOSED }} active across Floor 1", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                        }
                        Surface(
                            modifier = Modifier
                                .testTag("new_ticket_button")
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showCreateTicketDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            color = AetherPalette.PillActiveDark
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = AetherPalette.PillActiveText, modifier = Modifier.size(16.dp))
                                Text("New Ticket", style = MaterialTheme.typography.labelMedium, color = AetherPalette.PillActiveText)
                            }
                        }
                    }

                    // Filter Chips: All / Open / In Progress / No Access / Closed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WorkOrderFilterChip(
                            label = "All (${snap.workOrders.size})",
                            selected = uiState.workOrderFilter == null,
                            onClick = { onSelectWorkOrderFilter(null) },
                            testTag = "wo_filter_all"
                        )
                        WorkOrderStatus.entries.forEach { status ->
                            val cnt = snap.workOrders.count { it.status == status }
                            WorkOrderFilterChip(
                                label = "${status.label} ($cnt)",
                                selected = uiState.workOrderFilter == status,
                                onClick = { onSelectWorkOrderFilter(status) },
                                testTag = "wo_filter_${status.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            if (filteredWorkOrders.isEmpty()) {
                item {
                    AetherCard {
                        Text(
                            text = "No tickets in '${uiState.workOrderFilter?.label ?: "All"}' status.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AetherPalette.TextSecondary
                        )
                    }
                }
            } else {
                items(filteredWorkOrders, key = { it.id }) { wo ->
                    WorkOrderCard(
                        workOrder = wo,
                        onAdvance = { next -> onAdvanceWorkOrder(wo.id, next) },
                        onInspectAsset = { onInspectAsset(wo.assetId) }
                    )
                }
            }

            // 4. Interactive Preventive Maintenance (PM) Checklist
            item {
                PmChecklistCard(
                    defaultChws = snap.chiller.chwsTempC,
                    defaultChwr = snap.chiller.chwrTempC,
                    defaultFilterDp = snap.mainAhu.filterDeltaPPa,
                    activeRole = role,
                    recentLogs = snap.pmLogs,
                    onSubmitPmChecklist = onSubmitPmChecklist
                )
            }

            // 5. RBAC Audit Trail
            item {
                AetherCard(modifier = Modifier.testTag("rbac_audit_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("RBAC Audit Trail", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                        }

                        OutlinedButton(
                            onClick = onClearAuditLog,
                            enabled = role.canClearAuditLog && snap.auditLog.isNotEmpty(),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("clear_audit_log_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            Icon(
                                imageVector = if (role.canClearAuditLog) Icons.Rounded.DeleteOutline else Icons.Rounded.Lock,
                                contentDescription = "Clear audit log",
                                tint = if (role.canClearAuditLog) AetherPalette.TextPrimary else AetherPalette.TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (role.canClearAuditLog) "Clear" else "Admin",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (role.canClearAuditLog) AetherPalette.TextPrimary else AetherPalette.TextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Written Audit Report Export Strip (CSV & Excel .xlsx)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportAuditCsv,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("export_audit_csv_button"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Export Audit CSV",
                                tint = AetherPalette.TextPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Export CSV",
                                style = MaterialTheme.typography.labelMedium,
                                color = AetherPalette.TextPrimary
                            )
                        }

                        OutlinedButton(
                            onClick = onExportAuditXlsx,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("export_audit_xlsx_button"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, AetherPalette.PurplePrimary.copy(alpha = 0.4f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Export Audit Excel Report",
                                tint = AetherPalette.PurplePrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Export Excel (.xlsx)",
                                style = MaterialTheme.typography.labelMedium,
                                color = AetherPalette.PurplePrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (snap.auditLog.isEmpty()) {
                        Text("No audit entries recorded yet.", style = MaterialTheme.typography.bodySmall, color = AetherPalette.TextMuted)
                    } else {
                        snap.auditLog.take(10).forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = AetherPalette.HairlineSubtle)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = "${entry.assetId} · ${entry.role.label}",
                                        style = AetherTelemetryType.MicroCode,
                                        color = if (entry.isOverrideAction) AetherPalette.PurplePrimary else AetherPalette.TextSecondary
                                    )
                                    Text(entry.timestamp, style = AetherTelemetryType.MicroCode, color = AetherPalette.TextMuted)
                                }
                                Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = AetherPalette.TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // QR Asset Scanner Floating Action Button docked cleanly above floating nav bar
        FloatingActionButton(
            onClick = { showQrScannerModal = true },
            containerColor = AetherPalette.PurplePrimary,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp)
                .testTag("qr_scanner_fab")
        ) {
            Icon(
                imageVector = Icons.Rounded.QrCodeScanner,
                contentDescription = "Scan equipment QR code",
                modifier = Modifier.size(24.dp)
            )
        }
    }

    if (showCreateTicketDialog) {
        CreateWorkOrderDialog(
            onDismiss = { showCreateTicketDialog = false },
            onSubmit = onCreateWorkOrder
        )
    }

    if (showQrScannerModal) {
        QrAssetScannerModal(
            onDismiss = { showQrScannerModal = false },
            onAssetScanned = onInspectAsset
        )
    }
}

@Composable
private fun WorkOrderFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .height(36.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) AetherPalette.PillActiveDark else AetherPalette.SurfaceCard,
        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
    ) {
        Box(modifier = Modifier.padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) AetherPalette.PillActiveText else AetherPalette.TextSecondary
            )
        }
    }
}

@Composable
private fun WorkOrderCard(
    workOrder: WorkOrder,
    onAdvance: (WorkOrderStatus) -> Unit,
    onInspectAsset: () -> Unit
) {
    val nextStatus = when (workOrder.status) {
        WorkOrderStatus.OPEN -> WorkOrderStatus.IN_PROGRESS
        WorkOrderStatus.IN_PROGRESS -> WorkOrderStatus.NO_ACCESS
        WorkOrderStatus.NO_ACCESS -> WorkOrderStatus.CLOSED
        WorkOrderStatus.CLOSED -> WorkOrderStatus.OPEN
    }
    val nextLabel = when (workOrder.status) {
        WorkOrderStatus.OPEN -> "Start Work"
        WorkOrderStatus.IN_PROGRESS -> "No Access"
        WorkOrderStatus.NO_ACCESS -> "Close"
        WorkOrderStatus.CLOSED -> "Reopen"
    }

    val statusBg = when (workOrder.status) {
        WorkOrderStatus.OPEN -> AetherPalette.AlarmP2Tint
        WorkOrderStatus.IN_PROGRESS -> AetherPalette.PurpleTint
        WorkOrderStatus.NO_ACCESS -> AetherPalette.AlarmP3Tint
        WorkOrderStatus.CLOSED -> AetherPalette.RunningGreenBg
    }
    val statusFg = when (workOrder.status) {
        WorkOrderStatus.OPEN -> AetherPalette.AlarmP2Text
        WorkOrderStatus.IN_PROGRESS -> AetherPalette.PurplePrimary
        WorkOrderStatus.NO_ACCESS -> AetherPalette.AlarmP3Text
        WorkOrderStatus.CLOSED -> AetherPalette.RunningGreenText
    }

    AetherCard(
        modifier = Modifier.testTag("work_order_${workOrder.id.lowercase()}"),
        cornerRadius = 20.dp,
        contentPadding = 16.dp,
        onClick = onInspectAsset
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            IsaAlarmShapeBadge(priority = workOrder.priority, size = 22.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("${workOrder.id} · ${workOrder.assetId} · ${workOrder.createdAt}", style = AetherTelemetryType.MicroCode, color = AetherPalette.TextMuted)
                Text(workOrder.title, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(workOrder.description, style = MaterialTheme.typography.bodySmall, color = AetherPalette.TextSecondary)
                if (workOrder.photoLabel != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = AetherPalette.SurfaceRaised) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(13.dp))
                            Text(workOrder.photoLabel, style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp), color = AetherPalette.TextSecondary)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(workOrder.assignee, style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusBg,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = workOrder.status.label,
                        style = AetherTelemetryType.MicroCode,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Button(
                onClick = { onAdvance(nextStatus) },
                modifier = Modifier
                    .height(40.dp)
                    .testTag("wo_action_${workOrder.id.lowercase()}"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherPalette.PillActiveDark,
                    contentColor = AetherPalette.PillActiveText
                )
            ) {
                Text(nextLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
