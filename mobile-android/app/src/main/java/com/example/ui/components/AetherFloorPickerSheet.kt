package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.example.domain.model.FloorSummary
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AetherFloorPickerPill(
    selectedFloorCode: String,
    availableFloors: List<FloorSummary>,
    onSelectFloor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var sheetVisible by remember { mutableStateOf(false) }
    val pillShape = RoundedCornerShape(22.dp)
    val pillLabel = when (selectedFloorCode) {
        "PLANT" -> "Plant"
        "1F" -> "Floor 1"
        else -> selectedFloorCode
    }

    Surface(
        modifier = modifier
            .clip(pillShape)
            .clickable { sheetVisible = true }
            .testTag("floor_picker_pill"),
        shape = pillShape,
        color = AetherPalette.SurfaceCard,
        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Layers,
                contentDescription = "Select Floor",
                tint = AetherPalette.TextPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = pillLabel,
                style = MaterialTheme.typography.titleSmall,
                color = AetherPalette.TextPrimary
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = AetherPalette.TextPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }

    if (sheetVisible) {
        ModalBottomSheet(
            onDismissRequest = { sheetVisible = false },
            containerColor = AetherPalette.SurfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                Text(
                    text = "Select Hospital Level",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = AetherPalette.TextPrimary
                )
                Text(
                    text = "Switch between Central Plant, Basements B2–B1, Ground Floor, and Clinical Levels 1F–11F",
                    style = MaterialTheme.typography.bodySmall,
                    color = AetherPalette.TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                val displayFloors = availableFloors.ifEmpty {
                    listOf(
                        FloorSummary("PLANT", "Central Chiller & Utility Plant", -3, "plant", 2, 18, 0, 248.0, 0.96, 22.0),
                        FloorSummary("1F", "Floor 1 · Core Surgical OT, ICU & NICU", 1, "clinical_critical", 5, 10, 0, 84.0, 0.98, 22.0)
                    )
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayFloors, key = { it.code }) { floor ->
                        val isSelected = floor.code == selectedFloorCode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    sheetVisible = false
                                    onSelectFloor(floor.code)
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) AetherPalette.PurpleTint else AetherPalette.SurfaceRaised,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) AetherPalette.PurplePrimary else AetherPalette.HairlineSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (floor.code == "PLANT") "PLANT" else floor.code,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) AetherPalette.PurplePrimary else AetherPalette.TextPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${floor.equipmentCount} equip · ${floor.zoneCount} zones",
                                            style = AetherTelemetryType.MicroCode,
                                            color = AetherPalette.TextSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = floor.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AetherPalette.TextSecondary
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.0f", floor.powerKw)} kW",
                                        style = AetherTelemetryType.MicroCode,
                                        color = AetherPalette.TextPrimary
                                    )
                                    if (floor.activeAlarmCount > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = AetherPalette.AlarmP1PillBg
                                        ) {
                                            Text(
                                                text = "${floor.activeAlarmCount} ALM",
                                                style = AetherTelemetryType.MicroCode,
                                                color = AetherPalette.AlarmP1Text,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = AetherPalette.PurplePrimary,
                                            modifier = Modifier.size(18.dp)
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
