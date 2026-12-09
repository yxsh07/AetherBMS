package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.AlarmPriority
import com.example.domain.model.EquipmentRunState
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType

fun AlarmPriority.color(): Color = when (this) {
    AlarmPriority.P1_CRITICAL -> AetherPalette.AlarmP1Critical
    AlarmPriority.P2_HIGH -> AetherPalette.AlarmP2High
    AlarmPriority.P3_MEDIUM -> AetherPalette.AlarmP3Medium
    AlarmPriority.P4_INFO -> AetherPalette.AlarmP4Info
}

fun AlarmPriority.tintColor(): Color = when (this) {
    AlarmPriority.P1_CRITICAL -> AetherPalette.AlarmP1Tint
    AlarmPriority.P2_HIGH -> AetherPalette.AlarmP2Tint
    AlarmPriority.P3_MEDIUM -> AetherPalette.AlarmP3Tint
    AlarmPriority.P4_INFO -> AetherPalette.AlarmP4Tint
}

fun AlarmPriority.pillBgColor(): Color = when (this) {
    AlarmPriority.P1_CRITICAL -> AetherPalette.AlarmP1PillBg
    AlarmPriority.P2_HIGH -> AetherPalette.AlarmP2PillBg
    AlarmPriority.P3_MEDIUM -> AetherPalette.AlarmP3PillBg
    AlarmPriority.P4_INFO -> AetherPalette.AlarmP4PillBg
}

fun AlarmPriority.textColor(): Color = when (this) {
    AlarmPriority.P1_CRITICAL -> AetherPalette.AlarmP1Text
    AlarmPriority.P2_HIGH -> AetherPalette.AlarmP2Text
    AlarmPriority.P3_MEDIUM -> AetherPalette.AlarmP3Text
    AlarmPriority.P4_INFO -> AetherPalette.AlarmP4Text
}

/**
 * Pure white softly elevated 24dp card matching the exact surface feel of the reference screenshots.
 */
@Composable
fun AetherCard(
    modifier: Modifier = Modifier,
    borderColor: Color = AetherPalette.HairlineBorder,
    backgroundColor: Color = AetherPalette.SurfaceCard,
    cornerRadius: Dp = 24.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color(0x14334168),
                spotColor = Color(0x16334168)
            )
            .then(
                if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
            ),
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * Clean severity icon matching the Alarms & Trends screenshot:
 * P1 = Red outlined triangle-warning, P2 = Orange filled triangle-warning,
 * P3 = Yellow filled circle-exclamation, P4 = Blue outlined circle-info.
 */
@Composable
fun IsaAlarmShapeBadge(
    priority: AlarmPriority,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    val icon = when (priority) {
        AlarmPriority.P1_CRITICAL -> Icons.Outlined.WarningAmber
        AlarmPriority.P2_HIGH -> Icons.Rounded.Warning
        AlarmPriority.P3_MEDIUM -> Icons.Rounded.Error
        AlarmPriority.P4_INFO -> Icons.Outlined.Info
    }
    Icon(
        imageVector = icon,
        contentDescription = "${priority.label} alarm",
        tint = priority.color(),
        modifier = modifier.size(size)
    )
}

/**
 * Crisp pastel pill matching the exact green '● Running', purple '● Manual P8', and red '● Fault' badges.
 */
@Composable
fun IsaStatusPill(
    state: EquipmentRunState,
    modifier: Modifier = Modifier
) {
    val (bgColor, fgColor, dotColor) = when (state) {
        EquipmentRunState.RUNNING -> Triple(
            AetherPalette.RunningGreenBg,
            AetherPalette.RunningGreenText,
            AetherPalette.RunningGreen
        )
        EquipmentRunState.STANDBY -> Triple(
            AetherPalette.SurfaceRaised,
            AetherPalette.TextSecondary,
            AetherPalette.TextMuted
        )
        EquipmentRunState.MANUAL_OVERRIDE -> Triple(
            AetherPalette.PurpleTint,
            AetherPalette.PurplePrimary,
            AetherPalette.PurplePrimary
        )
        EquipmentRunState.FAULT -> Triple(
            AetherPalette.AlarmP1PillBg,
            AetherPalette.AlarmP1Text,
            AetherPalette.AlarmP1Critical
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = state.label,
            style = MaterialTheme.typography.labelMedium,
            color = fgColor,
            maxLines = 1
        )
    }
}

/**
 * Clean Analog Deviation Bar styled to match the soft lavender-white light theme.
 */
@Composable
fun IsaDeviationBar(
    value: Float,
    scaleMin: Float,
    scaleMax: Float,
    normalMin: Float,
    normalMax: Float,
    modifier: Modifier = Modifier,
    barHeight: Dp = 10.dp,
    label: String? = null,
    valueText: String? = null,
    rangeText: String? = null,
    isCriticalBreach: Boolean = false
) {
    val span = (scaleMax - scaleMin).coerceAtLeast(0.001f)
    val clampedVal = value.coerceIn(scaleMin, scaleMax)
    val valueFrac = ((clampedVal - scaleMin) / span).coerceIn(0f, 1f)
    val normStartFrac = ((normalMin - scaleMin) / span).coerceIn(0f, 1f)
    val normEndFrac = ((normalMax - scaleMin) / span).coerceIn(0f, 1f)

    val isBreached = value < normalMin || value > normalMax
    val markerColor = when {
        isCriticalBreach -> AetherPalette.AlarmP1Critical
        isBreached -> AetherPalette.AlarmP2High
        else -> AetherPalette.PurplePrimary
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null || valueText != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = AetherPalette.TextSecondary
                    )
                }
                if (valueText != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (rangeText != null) {
                            Text(
                                text = rangeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = AetherPalette.TextMuted
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = valueText,
                            style = AetherTelemetryType.CompactValue,
                            color = if (isBreached || isCriticalBreach) markerColor else AetherPalette.TextPrimary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight + 6.dp)
        ) {
            val trackH = barHeight.toPx()
            val topY = (size.height - trackH) / 2f
            val radius = CornerRadius(trackH / 2f, trackH / 2f)

            drawRoundRect(
                color = AetherPalette.NormalBandTrack,
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackH),
                cornerRadius = radius
            )
            drawRoundRect(
                color = AetherPalette.HairlineBorder,
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackH),
                cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx())
            )

            val bandLeft = size.width * normStartFrac
            val bandWidth = (size.width * (normEndFrac - normStartFrac)).coerceAtLeast(2f)
            drawRect(
                color = AetherPalette.PurpleTint,
                topLeft = Offset(bandLeft, topY + 1.dp.toPx()),
                size = Size(bandWidth, (trackH - 2.dp.toPx()).coerceAtLeast(1f))
            )

            val markerX = (size.width * valueFrac).coerceIn(5.dp.toPx(), size.width - 5.dp.toPx())
            drawLine(
                color = markerColor,
                start = Offset(markerX, 1.dp.toPx()),
                end = Offset(markerX, size.height - 1.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = markerColor,
                radius = 4.dp.toPx(),
                center = Offset(markerX, size.height / 2f)
            )
        }
    }
}
