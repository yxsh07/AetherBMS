package com.example.ui.screens.fieldops

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.PmChecklistSubmission
import com.example.domain.model.UserRole
import com.example.ui.components.AetherCard
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import java.util.Locale

private val PM_INSPECTION_CHECKS = listOf(
    "Condenser Coil Fins Clean & Unobstructed",
    "Oil Sight Glass & Sump Heater Normal",
    "Primary Pump Mechanical Seal Dry",
    "Flow Switch & Safety Interlocks Verified"
)

/**
 * Interactive Preventive Maintenance Checklist:
 * "CH-01 Daily Chiller Log & Coil Inspection" with CHWS, CHWR, Approach Temp, Filter ΔP
 * readings, Pass/Fail switches, Digital Sign-off, and recent signed PM log history.
 */
@Composable
fun PmChecklistCard(
    defaultChws: Double,
    defaultChwr: Double,
    defaultFilterDp: Int,
    activeRole: UserRole,
    recentLogs: List<PmChecklistSubmission>,
    onSubmitPmChecklist: (
        chwsTempC: Double,
        chwrTempC: Double,
        approachTempC: Double,
        filterDeltaPPa: Int,
        checks: Map<String, Boolean>
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var chwsInput by remember { mutableStateOf(String.format(Locale.US, "%.1f", defaultChws)) }
    var chwrInput by remember { mutableStateOf(String.format(Locale.US, "%.1f", defaultChwr)) }
    var approachInput by remember { mutableStateOf("1.6") }
    var filterDpInput by remember { mutableStateOf(defaultFilterDp.toString()) }

    val checkStates = remember {
        mutableStateMapOf<String, Boolean>().apply {
            PM_INSPECTION_CHECKS.forEach { put(it, true) }
        }
    }

    AetherCard(modifier = modifier.testTag("pm_checklist_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Checklist, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "CH-01 Daily Chiller Log & Coil Inspection",
                        style = MaterialTheme.typography.titleSmall,
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "Preventive Maintenance · Digital Sign-Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = AetherPalette.TextSecondary
                    )
                }
            }
            Surface(shape = RoundedCornerShape(10.dp), color = AetherPalette.PurpleTint) {
                Text(
                    text = "DAILY PM",
                    style = AetherTelemetryType.MicroCode,
                    color = AetherPalette.PurplePrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2x2 Numeric Inspection Readings (CHWS, CHWR, Approach Temp, Filter ΔP)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactReadingField(
                label = "CHWS (°C)",
                value = chwsInput,
                onValueChange = { chwsInput = it },
                modifier = Modifier.weight(1f)
            )
            CompactReadingField(
                label = "CHWR (°C)",
                value = chwrInput,
                onValueChange = { chwrInput = it },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactReadingField(
                label = "Approach (°C)",
                value = approachInput,
                onValueChange = { approachInput = it },
                modifier = Modifier.weight(1f)
            )
            CompactReadingField(
                label = "Filter ΔP (Pa)",
                value = filterDpInput,
                onValueChange = { filterDpInput = it },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Pass/Fail Inspection Switches
        PM_INSPECTION_CHECKS.forEachIndexed { idx, itemLabel ->
            if (idx > 0) HorizontalDivider(color = AetherPalette.HairlineSubtle)
            val passed = checkStates[itemLabel] ?: true
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(itemLabel, style = MaterialTheme.typography.bodySmall, color = AetherPalette.TextPrimary)
                    Text(
                        text = if (passed) "PASS" else "FAIL — Flagged for follow-up",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = if (passed) AetherPalette.RunningGreenText else AetherPalette.AlarmP1Text
                    )
                }
                Switch(
                    checked = passed,
                    onCheckedChange = { checkStates[itemLabel] = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AetherPalette.RunningGreen,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = AetherPalette.AlarmP1Critical.copy(alpha = 0.7f)
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                val chws = chwsInput.toDoubleOrNull() ?: defaultChws
                val chwr = chwrInput.toDoubleOrNull() ?: defaultChwr
                val approach = approachInput.toDoubleOrNull() ?: 1.6
                val filterDp = filterDpInput.toIntOrNull() ?: defaultFilterDp
                onSubmitPmChecklist(chws, chwr, approach, filterDp, checkStates.toMap())
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("pm_digital_signoff_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AetherPalette.PillActiveDark,
                contentColor = AetherPalette.PillActiveText
            )
        ) {
            Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Digital Sign-Off (${activeRole.shortLabel})", style = MaterialTheme.typography.labelLarge)
        }

        if (recentLogs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = AetherPalette.HairlineSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Recent Signed Logs", style = MaterialTheme.typography.labelMedium, color = AetherPalette.TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            recentLogs.take(3).forEach { log ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = AetherPalette.SurfaceRaised,
                    border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${log.id} · ${log.signedByRole.shortLabel} (${log.signedAt})", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextPrimary)
                            Text(
                                text = "CHWS ${log.chwsTempC}°C / CHWR ${log.chwrTempC}°C · App ${log.approachTempC}°C · ΔP ${log.filterDeltaPPa} Pa",
                                style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                                color = AetherPalette.TextSecondary
                            )
                        }
                        Text(
                            text = "${log.passedChecks}/${log.totalChecks}",
                            style = AetherTelemetryType.CompactValue,
                            color = AetherPalette.RunningGreenText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactReadingField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AetherPalette.PurplePrimary,
            unfocusedBorderColor = AetherPalette.HairlineBorder,
            focusedContainerColor = AetherPalette.SurfaceCard,
            unfocusedContainerColor = AetherPalette.SurfaceRaised
        )
    )
}
