package com.example.ui.screens.alarms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AetherCard
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import java.util.Locale
import kotlin.math.roundToInt

val TREND_TIME_SLOTS = listOf(
    "12:00 AM", "2:00 AM", "4:00 AM", "6:00 AM", "8:00 AM",
    "10:00 AM", "12:00 PM", "2:00 PM", "3:20 PM", "5:30 PM",
    "8:00 PM", "10:00 PM", "11:55 PM"
)

@Composable
fun TrendLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = AetherPalette.TextSecondary
        )
    }
}

/**
 * Dual-Line Smooth Cubic-Bezier Gradient Area Chart matching the Alarms & Trends screenshot:
 * Y-axis 50°C..20°C, dashed gridlines, purple gradient fill, soft lavender Zone Average line,
 * vertical dashed guide line, circular marker dot, and floating white shadow tooltip card.
 */
@Composable
fun InteractiveTemperatureAreaChart(
    outletSamples: List<Float>,
    zoneSamples: List<Float>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val yMin = 20f
    val yMax = 50f
    val yTicks = listOf("50°C", "40°C", "30°C", "20°C")
    val xTicks = listOf("12AM", "4AM", "8AM", "12PM", "4PM", "8PM", "12AM")
    val density = LocalDensity.current

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(34.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                yTicks.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = AetherPalette.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(outletSamples.size) {
                        detectTapGestures { offset ->
                            if (outletSamples.size > 1) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val idx = (frac * (outletSamples.size - 1)).roundToInt()
                                onSelectIndex(idx)
                            }
                        }
                    }
            ) {
                val plotW = constraints.maxWidth.toFloat()
                val plotH = constraints.maxHeight.toFloat()

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    for (i in 0..3) {
                        val y = h * (i / 3f)
                        drawLine(
                            color = AetherPalette.HairlineBorder,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (i == 3) null else dashEffect
                        )
                    }
                    drawLine(
                        color = AetherPalette.HairlineBorder,
                        start = Offset(0f, 0f),
                        end = Offset(0f, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    for (i in 1..5) {
                        val x = w * (i / 6f)
                        drawLine(
                            color = AetherPalette.HairlineSubtle,
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    fun yFor(v: Float): Float = h - (((v - yMin) / (yMax - yMin)).coerceIn(0f, 1f) * h)

                    val (zoneLine, _) = buildSmoothBezierPaths(zoneSamples, w, h, ::yFor)
                    drawPath(
                        path = zoneLine,
                        color = AetherPalette.PurpleLight.copy(alpha = 0.75f),
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    val (outletLine, outletFill) = buildSmoothBezierPaths(outletSamples, w, h, ::yFor)
                    drawPath(
                        path = outletFill,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                AetherPalette.PurplePrimary.copy(alpha = 0.20f),
                                AetherPalette.PurpleLight.copy(alpha = 0.04f),
                                Color.Transparent
                            )
                        )
                    )
                    drawPath(
                        path = outletLine,
                        color = AetherPalette.PurplePrimary,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    if (outletSamples.size > 1) {
                        val safeIdx = selectedIndex.coerceIn(0, outletSamples.lastIndex)
                        val selX = (safeIdx.toFloat() / (outletSamples.size - 1)) * w
                        val selY = yFor(outletSamples[safeIdx])

                        drawLine(
                            color = AetherPalette.PurpleLight,
                            start = Offset(selX, selY),
                            end = Offset(selX, h),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = dashEffect
                        )
                        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(selX, selY))
                        drawCircle(color = AetherPalette.PurplePrimary, radius = 4.dp.toPx(), center = Offset(selX, selY))
                    }
                }

                if (outletSamples.size > 1) {
                    val safeIdx = selectedIndex.coerceIn(0, outletSamples.lastIndex)
                    val selVal = outletSamples[safeIdx]
                    val selTime = TREND_TIME_SLOTS.getOrElse(safeIdx) { "3:20 PM" }
                    val xFrac = safeIdx.toFloat() / (outletSamples.size - 1)
                    val yFrac = 1f - ((selVal - yMin) / (yMax - yMin)).coerceIn(0f, 1f)

                    val tooltipWidthPx = with(density) { 88.dp.toPx() }
                    val tooltipHeightPx = with(density) { 46.dp.toPx() }
                    val offsetX = (plotW * xFrac - tooltipWidthPx / 2f).coerceIn(0f, (plotW - tooltipWidthPx).coerceAtLeast(0f))
                    val offsetY = (plotH * yFrac - tooltipHeightPx - with(density) { 10.dp.toPx() }).coerceAtLeast(0f)

                    val tipShape = RoundedCornerShape(12.dp)
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                            .shadow(8.dp, tipShape, ambientColor = Color(0x22223052), spotColor = Color(0x24223052)),
                        shape = tipShape,
                        color = AetherPalette.SurfaceCard,
                        border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(AetherPalette.PurplePrimary)
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", selVal)}°C",
                                    style = AetherTelemetryType.CompactValue.copy(fontSize = 12.5.sp),
                                    color = AetherPalette.TextPrimary
                                )
                            }
                            Text(
                                text = selTime,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = AetherPalette.TextSecondary,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 40.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            xTicks.forEach { t ->
                Text(
                    text = t,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = AetherPalette.TextSecondary
                )
            }
        }
    }
}

/**
 * Multi-Series Analytics Chart 1: CHWS vs. CHWR Chilled Water Loop Comparison (24h).
 */
@Composable
fun ChwsVsChwrAnalyticsCard(
    chwsSamples: List<Float>,
    chwrSamples: List<Float>,
    currentDeltaT: Double,
    modifier: Modifier = Modifier
) {
    val isLowDeltaT = currentDeltaT < 4.0
    AetherCard(
        contentPadding = 16.dp,
        modifier = modifier.testTag("analytics_chws_chwr_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DeviceThermostat, contentDescription = null, tint = AetherPalette.BlueAccent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("CHWS vs. CHWR Loop (24h)", style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                    Text("Primary chilled water supply & return", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isLowDeltaT) AetherPalette.AlarmP2Tint else AetherPalette.RunningGreenBg
            ) {
                Text(
                    text = "ΔT ${String.format(Locale.US, "%.1f", currentDeltaT)}°C",
                    style = AetherTelemetryType.MicroCode,
                    color = if (isLowDeltaT) AetherPalette.AlarmP2Text else AetherPalette.RunningGreenText,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrendLegendDot(color = AetherPalette.AlarmP2High, label = "CHWR Return (°C)")
            Spacer(modifier = Modifier.width(16.dp))
            TrendLegendDot(color = AetherPalette.BlueAccent, label = "CHWS Supply (°C)")
        }
        Spacer(modifier = Modifier.height(10.dp))
        MultiSeriesCanvasChart(
            primarySamples = chwrSamples,
            secondarySamples = chwsSamples,
            yMin = 5f,
            yMax = 14f,
            yLabels = listOf("14°C", "11°C", "8°C", "5°C"),
            primaryColor = AetherPalette.AlarmP2High,
            secondaryColor = AetherPalette.BlueAccent,
            benchmarkValue = null,
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        )
    }
}

/**
 * Multi-Series Analytics Chart 2: Plant Efficiency (kW/TR) over 24h with 1.05 kW/TR target band.
 */
@Composable
fun PlantEfficiencyKwTrCard(
    kwPerTrSamples: List<Float>,
    currentKwPerTr: Double,
    modifier: Modifier = Modifier
) {
    AetherCard(
        contentPadding = 16.dp,
        modifier = modifier.testTag("analytics_kw_tr_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Plant Efficiency (kW/TR)", style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                    Text("Dashed line: 1.05 kW/TR design benchmark", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                }
            }
            Text(
                text = String.format(Locale.US, "%.2f", currentKwPerTr),
                style = AetherTelemetryType.MetricValue,
                color = AetherPalette.PurplePrimary
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        MultiSeriesCanvasChart(
            primarySamples = kwPerTrSamples,
            secondarySamples = null,
            yMin = 0.85f,
            yMax = 1.35f,
            yLabels = listOf("1.35", "1.18", "1.02", "0.85"),
            primaryColor = AetherPalette.PurplePrimary,
            secondaryColor = null,
            benchmarkValue = 1.05f,
            modifier = Modifier
                .fillMaxWidth()
                .height(122.dp)
        )
    }
}

/**
 * Multi-Series Analytics Chart 3: Zone Comfort Compliance (%) over 24h (ASHRAE 170 / NABH).
 */
@Composable
fun ZoneComfortComplianceCard(
    complianceSamples: List<Float>,
    currentCompliancePercent: Int,
    modifier: Modifier = Modifier
) {
    val compliant = currentCompliancePercent >= 95
    AetherCard(
        contentPadding = 16.dp,
        modifier = modifier.testTag("analytics_compliance_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = AetherPalette.RunningGreen, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Zone Comfort Compliance (%)", style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                    Text("ASHRAE 170 / NABH 5-zone adherence", style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (compliant) AetherPalette.RunningGreenBg else AetherPalette.AlarmP1Tint
            ) {
                Text(
                    text = "$currentCompliancePercent%",
                    style = AetherTelemetryType.CompactValue,
                    color = if (compliant) AetherPalette.RunningGreenText else AetherPalette.AlarmP1Text,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        MultiSeriesCanvasChart(
            primarySamples = complianceSamples,
            secondarySamples = null,
            yMin = 75f,
            yMax = 105f,
            yLabels = listOf("100%", "90%", "80%", "75%"),
            primaryColor = AetherPalette.RunningGreen,
            secondaryColor = null,
            benchmarkValue = 95f,
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
        )
    }
}

@Composable
private fun MultiSeriesCanvasChart(
    primarySamples: List<Float>,
    secondarySamples: List<Float>?,
    yMin: Float,
    yMax: Float,
    yLabels: List<String>,
    primaryColor: Color,
    secondaryColor: Color?,
    benchmarkValue: Float?,
    modifier: Modifier = Modifier
) {
    val xTicks = listOf("12AM", "6AM", "12PM", "6PM", "12AM")
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(34.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                yLabels.forEach { lbl ->
                    Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = AetherPalette.TextSecondary)
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val w = size.width
                val h = size.height
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                for (i in 0..3) {
                    val y = h * (i / 3f)
                    drawLine(
                        color = AetherPalette.HairlineBorder,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i == 3) null else dash
                    )
                }

                fun yFor(v: Float): Float = h - (((v - yMin) / (yMax - yMin)).coerceIn(0f, 1f) * h)

                if (benchmarkValue != null) {
                    val by = yFor(benchmarkValue)
                    drawLine(
                        color = AetherPalette.TextMuted,
                        start = Offset(0f, by),
                        end = Offset(w, by),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    )
                }

                if (secondarySamples != null && secondaryColor != null) {
                    val (secLine, secFill) = buildSmoothBezierPaths(secondarySamples, w, h, ::yFor)
                    drawPath(
                        path = secFill,
                        brush = Brush.verticalGradient(listOf(secondaryColor.copy(alpha = 0.14f), Color.Transparent))
                    )
                    drawPath(
                        path = secLine,
                        color = secondaryColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                val (primLine, primFill) = buildSmoothBezierPaths(primarySamples, w, h, ::yFor)
                drawPath(
                    path = primFill,
                    brush = Brush.verticalGradient(listOf(primaryColor.copy(alpha = 0.18f), Color.Transparent))
                )
                drawPath(
                    path = primLine,
                    color = primaryColor,
                    style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 40.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            xTicks.forEach { t ->
                Text(t, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = AetherPalette.TextSecondary)
            }
        }
    }
}

private fun buildSmoothBezierPaths(
    samples: List<Float>,
    width: Float,
    height: Float,
    yFor: (Float) -> Float
): Pair<Path, Path> {
    val strokePath = Path()
    val fillPath = Path()
    if (samples.size < 2) return strokePath to fillPath
    val stepX = width / (samples.size - 1)
    samples.forEachIndexed { idx, v ->
        val x = idx * stepX
        val y = yFor(v)
        if (idx == 0) {
            strokePath.moveTo(x, y)
            fillPath.moveTo(x, height)
            fillPath.lineTo(x, y)
        } else {
            val prevX = (idx - 1) * stepX
            val prevY = yFor(samples[idx - 1])
            val cx = (prevX + x) / 2f
            strokePath.cubicTo(cx, prevY, cx, y, x, y)
            fillPath.cubicTo(cx, prevY, cx, y, x, y)
        }
    }
    fillPath.lineTo(width, height)
    fillPath.close()
    return strokePath to fillPath
}
