package com.example.ui.screens.floorplan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AlarmPriority
import com.example.domain.model.ClinicalZone
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.components.IsaDeviationBar
import com.example.ui.components.color
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZoneFaceplateBottomSheet(
    zone: ClinicalZone,
    onDismiss: () -> Unit,
    onInspectAhu: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AetherPalette.SurfaceCard,
        contentColor = AetherPalette.TextPrimary,
        scrimColor = AetherPalette.PillActiveDark.copy(alpha = 0.4f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("zone_faceplate_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (zone.activeAlarmPriority != null) {
                        IsaAlarmShapeBadge(priority = zone.activeAlarmPriority!!, size = 26.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column {
                        Text(
                            text = zone.shortTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = AetherPalette.TextPrimary
                        )
                        Text(
                            text = "${zone.boptestZoneId} · ${zone.ashraeStandard}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("zone_faceplate_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close zone faceplate",
                        tint = AetherPalette.TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AetherPalette.SurfaceRaised,
                border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FaceplateMetricColumn(
                        label = "Cooling SP",
                        value = "${String.format(Locale.US, "%.1f", zone.coolingSetpointC)}°C",
                        modifier = Modifier.weight(1f)
                    )
                    FaceplateMetricColumn(
                        label = "VAV Damper",
                        value = "${zone.vavDamperPercent}%",
                        modifier = Modifier.weight(1f)
                    )
                    FaceplateMetricColumn(
                        label = "Reheat Valve",
                        value = "${zone.reheatValvePercent}%",
                        modifier = Modifier.weight(1f)
                    )
                    FaceplateMetricColumn(
                        label = "Diff Press",
                        value = if (zone.pressurePa >= 0) "+${zone.pressurePa.toInt()} Pa" else "${zone.pressurePa.toInt()} Pa",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                IsaDeviationBar(
                    value = zone.tempC.toFloat(),
                    scaleMin = 17.0f,
                    scaleMax = 27.0f,
                    normalMin = zone.tempMinC.toFloat(),
                    normalMax = zone.tempMaxC.toFloat(),
                    label = "Zone Temperature",
                    rangeText = "ASHRAE ${zone.tempMinC.toInt()}–${zone.tempMaxC.toInt()}°C",
                    valueText = "${String.format(Locale.US, "%.1f", zone.tempC)}°C",
                    isCriticalBreach = zone.activeAlarmPriority == AlarmPriority.P1_CRITICAL && zone.isTempBreach
                )

                IsaDeviationBar(
                    value = zone.rhPercent.toFloat(),
                    scaleMin = 25f,
                    scaleMax = 75f,
                    normalMin = zone.rhMinPercent.toFloat(),
                    normalMax = zone.rhMaxPercent.toFloat(),
                    label = "Relative Humidity",
                    rangeText = "Spec ${zone.rhMinPercent}–${zone.rhMaxPercent}%",
                    valueText = "${zone.rhPercent}% RH",
                    isCriticalBreach = zone.activeAlarmPriority == AlarmPriority.P1_CRITICAL && zone.isRhBreach
                )
            }

            HorizontalDivider(color = AetherPalette.HairlineSubtle)

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "24-Hour Temperature Trend",
                        style = MaterialTheme.typography.titleSmall,
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "Shaded: ASHRAE 170 Band",
                        style = MaterialTheme.typography.labelSmall,
                        color = AetherPalette.TextMuted
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                ZoneMiniTrendCanvas(
                    samples = zone.tempHistory24h,
                    normalMin = zone.tempMinC.toFloat(),
                    normalMax = zone.tempMaxC.toFloat(),
                    accentColor = zone.activeAlarmPriority?.color() ?: AetherPalette.PurplePrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                )
            }

            Button(
                onClick = {
                    onDismiss()
                    onInspectAhu()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("zone_faceplate_open_ahu"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherPalette.PillActiveDark,
                    contentColor = AetherPalette.PillActiveText
                )
            ) {
                Text(
                    text = "Inspect Serving Air Handler (AHU-01)",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun FaceplateMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = AetherPalette.TextMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = AetherTelemetryType.CompactValue,
            color = AetherPalette.TextPrimary
        )
    }
}

@Composable
private fun ZoneMiniTrendCanvas(
    samples: List<Float>,
    normalMin: Float,
    normalMax: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = AetherPalette.SurfaceRaised,
        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Canvas(modifier = Modifier.matchParentSize()) {
                if (samples.size < 2) return@Canvas
                val minVal = minOf(samples.min(), normalMin) - 1.0f
                val maxVal = maxOf(samples.max(), normalMax) + 1.0f
                val span = (maxVal - minVal).coerceAtLeast(1f)

                fun yFor(v: Float): Float = size.height - ((v - minVal) / span) * size.height

                val bandTop = yFor(normalMax)
                val bandBottom = yFor(normalMin)
                drawRect(
                    color = AetherPalette.BlueprintFill,
                    topLeft = Offset(0f, bandTop),
                    size = Size(size.width, (bandBottom - bandTop).coerceAtLeast(2f))
                )

                val stepX = size.width / (samples.size - 1)
                val linePath = Path()
                val fillPath = Path()
                samples.forEachIndexed { idx, value ->
                    val x = idx * stepX
                    val y = yFor(value)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        val prevX = (idx - 1) * stepX
                        val prevY = yFor(samples[idx - 1])
                        val cx = (prevX + x) / 2f
                        linePath.cubicTo(cx, prevY, cx, y, x, y)
                        fillPath.cubicTo(cx, prevY, cx, y, x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = accentColor,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                drawCircle(
                    color = accentColor,
                    radius = 4.dp.toPx(),
                    center = Offset(size.width, yFor(samples.last()))
                )
            }
        }
    }
}
