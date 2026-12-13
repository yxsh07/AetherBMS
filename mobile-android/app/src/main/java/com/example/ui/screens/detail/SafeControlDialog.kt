package com.example.ui.screens.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.BacnetPriorityArray
import com.example.domain.model.ControllablePoint
import com.example.domain.model.RelinquishDuration
import com.example.ui.components.AetherCard
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import com.example.viewmodel.BmsViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BacnetPriorityArrayCard(
    priorityArray: BacnetPriorityArray,
    modifier: Modifier = Modifier
) {
    var showAllSlots by remember { mutableStateOf(false) }
    val winner = priorityArray.winningSlot
    val visibleSlots = remember(priorityArray, showAllSlots) {
        if (showAllSlots) priorityArray.slots
        else priorityArray.slots.filter { slot ->
            slot.value != null || slot.level in setOf(1, 6, 8, 12, 16)
        }
    }

    AetherCard(modifier = modifier.testTag("bacnet_priority_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "BACnet 16-Level Priority Array",
                    style = MaterialTheme.typography.titleMedium,
                    color = AetherPalette.TextPrimary
                )
                Text(
                    text = "Winning Slot: P${winner.level} · ${winner.name}",
                    style = AetherTelemetryType.MicroCode,
                    color = when {
                        winner.level in 1..6 -> AetherPalette.AlarmP2Text
                        winner.level == 8 -> AetherPalette.PurplePrimary
                        else -> AetherPalette.TextSecondary
                    }
                )
            }
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showAllSlots = !showAllSlots }
                    .testTag("bacnet_expand_toggle"),
                shape = RoundedCornerShape(12.dp),
                color = AetherPalette.SurfaceRaised,
                border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
            ) {
                Text(
                    text = if (showAllSlots) "Active Only" else "All 16 Slots",
                    style = MaterialTheme.typography.labelSmall,
                    color = AetherPalette.TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        visibleSlots.forEachIndexed { idx, slot ->
            if (idx > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 5.dp),
                    color = AetherPalette.HairlineSubtle
                )
            }
            val isWinner = slot.level == winner.level
            val slotColor = when {
                isWinner && slot.level in 1..6 -> AetherPalette.AlarmP2Text
                isWinner && slot.level == 8 -> AetherPalette.PurplePrimary
                isWinner -> AetherPalette.TextPrimary
                else -> AetherPalette.TextMuted
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            isWinner && slot.level == 8 -> AetherPalette.PurpleTint
                            isWinner && slot.level in 1..6 -> AetherPalette.AlarmP2Tint
                            isWinner -> AetherPalette.SurfaceRaised
                            else -> AetherPalette.SurfaceCard
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "P${slot.level.toString().padStart(2, '0')}",
                        style = AetherTelemetryType.MicroCode,
                        color = slotColor,
                        modifier = Modifier.width(34.dp)
                    )
                    Column {
                        Text(
                            text = slot.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isWinner) AetherPalette.TextPrimary else AetherPalette.TextSecondary
                        )
                        if (slot.sourceNote.isNotEmpty()) {
                            Text(
                                text = slot.sourceNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = AetherPalette.TextMuted
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isWinner) {
                        Text(
                            text = "WIN",
                            style = AetherTelemetryType.MicroCode,
                            color = slotColor,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    Text(
                        text = slot.value?.let { formatVal(it, priorityArray.unit) } ?: "NULL",
                        style = AetherTelemetryType.CompactValue,
                        color = slotColor
                    )
                }
            }
        }
    }
}

@Composable
fun SafeControlConfirmDialog(
    point: ControllablePoint,
    onDismiss: () -> Unit,
    onConfirm: (targetValue: Double, duration: RelinquishDuration) -> Unit
) {
    var targetValue by remember(point.id) { mutableDoubleStateOf(point.activeValue) }
    var selectedDuration by remember { mutableStateOf(RelinquishDuration.HOUR_1) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AetherPalette.SurfaceCard,
        titleContentColor = AetherPalette.TextPrimary,
        textContentColor = AetherPalette.TextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "Safe Confirmed Control",
                    tint = AetherPalette.PurplePrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Safe Confirmed Override (P8)",
                        style = MaterialTheme.typography.titleMedium,
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "${point.assetId} · ${point.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AetherPalette.TextSecondary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AetherPalette.SurfaceRaised,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "1. Target Value",
                                style = MaterialTheme.typography.labelMedium,
                                color = AetherPalette.TextSecondary
                            )
                            Text(
                                text = "Bounds: ${formatVal(point.minValue, point.unit)} – ${formatVal(point.maxValue, point.unit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AetherPalette.TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    targetValue = (targetValue - point.step).coerceIn(point.minValue, point.maxValue)
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("safe_control_dec")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease target", tint = AetherPalette.TextPrimary)
                            }
                            Text(
                                text = formatVal(targetValue, point.unit),
                                style = AetherTelemetryType.HeroValue,
                                color = AetherPalette.PurplePrimary
                            )
                            IconButton(
                                onClick = {
                                    targetValue = (targetValue + point.step).coerceIn(point.minValue, point.maxValue)
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("safe_control_inc")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase target", tint = AetherPalette.TextPrimary)
                            }
                        }
                        Slider(
                            value = targetValue.toFloat(),
                            onValueChange = { raw ->
                                val stepped = ((raw / point.step).roundToInt() * point.step)
                                    .coerceIn(point.minValue, point.maxValue)
                                targetValue = stepped
                            },
                            valueRange = point.minValue.toFloat()..point.maxValue.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = AetherPalette.PurplePrimary,
                                activeTrackColor = AetherPalette.PurplePrimary,
                                inactiveTrackColor = AetherPalette.HairlineBorder
                            )
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "2. Mandatory Auto-Relinquish Timer",
                        style = MaterialTheme.typography.labelMedium,
                        color = AetherPalette.TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RelinquishDuration.entries.forEach { dur ->
                            val selected = selectedDuration == dur
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("timer_${dur.label}")
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedDuration = dur },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) AetherPalette.PurpleTint else AetherPalette.SurfaceRaised,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) AetherPalette.PurplePrimary else AetherPalette.HairlineBorder
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = dur.label,
                                        style = AetherTelemetryType.CompactValue,
                                        color = if (selected) AetherPalette.PurplePrimary else AetherPalette.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "3. Operator 4-Digit PIN",
                            style = MaterialTheme.typography.labelMedium,
                            color = AetherPalette.TextSecondary
                        )
                        Text(
                            text = "Demo PIN: ${BmsViewModel.DEMO_OPERATOR_PIN}",
                            style = AetherTelemetryType.MicroCode,
                            color = AetherPalette.TextMuted
                        )
                    }
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { input ->
                            pinInput = input.filter { it.isDigit() }.take(4)
                            pinError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("safe_control_pin_input"),
                        placeholder = { Text("Enter 4-digit PIN", color = AetherPalette.TextMuted) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Operator PIN",
                                tint = AetherPalette.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = pinError != null,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = AetherPalette.SurfaceRaised,
                            unfocusedContainerColor = AetherPalette.SurfaceRaised,
                            focusedBorderColor = AetherPalette.PurplePrimary,
                            unfocusedBorderColor = AetherPalette.HairlineBorder,
                            focusedTextColor = AetherPalette.TextPrimary,
                            unfocusedTextColor = AetherPalette.TextPrimary
                        )
                    )
                    if (pinError != null) {
                        Text(
                            text = pinError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.AlarmP1Text
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
            ) {
                Text("Cancel", color = AetherPalette.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pinInput != BmsViewModel.DEMO_OPERATOR_PIN) {
                        pinError = "Invalid PIN. Use demo PIN ${BmsViewModel.DEMO_OPERATOR_PIN}."
                    } else {
                        onConfirm(targetValue, selectedDuration)
                    }
                },
                enabled = pinInput.length == 4,
                modifier = Modifier.testTag("safe_control_confirm_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherPalette.PurplePrimary,
                    contentColor = AetherPalette.PillActiveText,
                    disabledContainerColor = AetherPalette.SurfaceRaised,
                    disabledContentColor = AetherPalette.TextMuted
                )
            ) {
                Text("Commit P8 Override")
            }
        }
    )
}

internal fun formatVal(value: Double, unit: String): String =
    if (unit == "%") "${value.roundToInt()}%" else String.format(Locale.US, "%.1f%s", value, unit)
