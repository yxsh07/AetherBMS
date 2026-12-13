package com.example.ui.screens.fieldops

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.AlarmPriority
import com.example.ui.components.color
import com.example.ui.components.tintColor
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType

private val TICKET_EQUIPMENT_OPTIONS = listOf(
    "CH-01", "CHWP-01", "AHU-01", "HP-01", "VAV-101", "VAV-103", "SOUTH_NICU"
)

data class TicketDraft(
    val assetId: String = "CH-01",
    val title: String = "",
    val description: String = "",
    val priority: AlarmPriority = AlarmPriority.P2_HIGH
)

/**
 * Reusable Work Order creation dialog used by both Alarms ("Create Work Order" pre-filled)
 * and Field Ops ("+ New Ticket"). Uses Play-compliant zero-permission Photo Picker (PickVisualMedia)
 * with a simulated plant camera attachment option for emulator verification.
 */
@Composable
fun CreateWorkOrderDialog(
    initialDraft: TicketDraft = TicketDraft(),
    onDismiss: () -> Unit,
    onSubmit: (assetId: String, title: String, description: String, priority: AlarmPriority, photoLabel: String?) -> Unit
) {
    var selectedAsset by remember { mutableStateOf(initialDraft.assetId) }
    var title by remember { mutableStateOf(initialDraft.title) }
    var notes by remember { mutableStateOf(initialDraft.description) }
    var priority by remember { mutableStateOf(initialDraft.priority) }
    var photoLabel by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoLabel = "Gallery_${uri.lastPathSegment?.takeLast(12) ?: "Photo.jpg"}"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("create_work_order_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = AetherPalette.SurfaceCard,
            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Create Maintenance Ticket", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                        Text("Dispatches to Field Ops CMMS (queues if offline)", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AetherPalette.TextSecondary)
                    }
                }

                // Equipment Selector Chips
                Text("Equipment / Zone", style = MaterialTheme.typography.labelMedium, color = AetherPalette.TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TICKET_EQUIPMENT_OPTIONS.forEach { asset ->
                        val selected = selectedAsset == asset
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedAsset = asset },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) AetherPalette.PillActiveDark else AetherPalette.SurfaceRaised,
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            Text(
                                text = asset,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) AetherPalette.PillActiveText else AetherPalette.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Severity Selector
                Text("Severity", style = MaterialTheme.typography.labelMedium, color = AetherPalette.TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlarmPriority.entries.forEach { sev ->
                        val selected = priority == sev
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { priority = sev },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) sev.tintColor() else AetherPalette.SurfaceRaised,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) sev.color() else AetherPalette.HairlineBorder
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sev.code,
                                    style = AetherTelemetryType.MicroCode,
                                    color = if (selected) sev.color() else AetherPalette.TextSecondary
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Ticket Summary") },
                    placeholder = { Text("e.g., Inspect CH-01 3-way bypass valve") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ticket_title_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AetherPalette.PurplePrimary,
                        unfocusedBorderColor = AetherPalette.HairlineBorder
                    )
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Field Notes & Symptoms") },
                    placeholder = { Text("Observed reading, coil status, isolation access window…") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ticket_notes_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AetherPalette.PurplePrimary,
                        unfocusedBorderColor = AetherPalette.HairlineBorder
                    )
                )

                // Zero-Permission Photo Attachment Row (Android Photo Picker + Simulated Plant Photo)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AetherPalette.SurfaceRaised,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Photo Evidence Attachment", style = MaterialTheme.typography.labelMedium, color = AetherPalette.TextPrimary)
                            if (photoLabel != null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AetherPalette.RunningGreen, modifier = Modifier.size(14.dp))
                                    Text(photoLabel!!, style = AetherTelemetryType.MicroCode, color = AetherPalette.RunningGreenText)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = AetherPalette.PurplePrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Photo Picker", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    photoLabel = "${selectedAsset}_Inspect_${System.currentTimeMillis() % 1000}.jpg"
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("attach_simulated_photo_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                            ) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp), tint = AetherPalette.PurplePrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Snap Tag", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextPrimary)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onSubmit(selectedAsset, title, notes, priority, photoLabel)
                            onDismiss()
                        }
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_ticket_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AetherPalette.PillActiveDark,
                        contentColor = AetherPalette.PillActiveText
                    )
                ) {
                    Text("Submit Work Order", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * QR Asset Scanner Modal triggered by the Field Ops FAB.
 * Lets mechanics scan simulated plant QR placards to jump directly to CH-01, AHU-01, CHWP-01, or HP-01.
 */
@Composable
fun QrAssetScannerModal(
    onDismiss: () -> Unit,
    onAssetScanned: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("qr_scanner_modal"),
            shape = RoundedCornerShape(26.dp),
            color = AetherPalette.SurfaceCard,
            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(22.dp))
                        Column {
                            Text("QR Asset Scanner", style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
                            Text("Scan equipment nameplate to jump to control faceplate", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close scanner", tint = AetherPalette.TextSecondary)
                    }
                }

                // Simulated Viewfinder Reticle Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AetherPalette.PillActiveDark),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "QR viewfinder reticle",
                            tint = AetherPalette.PurpleLight,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                    Text(
                        text = "ALIGN HOSPITAL ASSET QR TAG",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                    )
                }

                Text("Quick-Scan Plant Placards", style = MaterialTheme.typography.labelMedium, color = AetherPalette.TextSecondary)

                val quickTargets = listOf(
                    "CH-01" to "Air-Cooled Chiller · Plant Room",
                    "AHU-01" to "Main Clinical AHU · Floor 1",
                    "CHWP-01" to "Primary CHW Pump · Skid A",
                    "HP-01" to "DHW Heat Pump · Utility Bay"
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickTargets.forEach { (assetId, desc) ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qr_jump_${assetId.lowercase()}")
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onDismiss()
                                    onAssetScanned(assetId)
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = AetherPalette.SurfaceRaised,
                            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(assetId, style = AetherTelemetryType.CompactValue, color = AetherPalette.TextPrimary)
                                    Text(desc, style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                                }
                                Text(
                                    text = "OPEN →",
                                    style = AetherTelemetryType.MicroCode.copy(fontWeight = FontWeight.Bold),
                                    color = AetherPalette.PurplePrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
