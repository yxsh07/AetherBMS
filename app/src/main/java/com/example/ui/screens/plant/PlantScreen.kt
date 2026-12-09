package com.example.ui.screens.plant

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ControlModeFilter
import com.example.domain.model.EquipmentRunState
import com.example.ui.components.AetherCard
import com.example.ui.components.IsaStatusPill
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.viewmodel.BmsUiState
import java.util.Locale

private data class PlantAssetRowModel(
    val id: String,
    val name: String,
    val metricsLine: String,
    val controlBadge: String,
    val state: EquipmentRunState,
    val isAutoRecipe: Boolean,
    val isManualP8: Boolean,
    val isFault: Boolean,
    val drawableRes: Int?,
    val onClick: () -> Unit
)

@Composable
fun PlantScreen(
    uiState: BmsUiState,
    onSelectFilter: (ControlModeFilter) -> Unit,
    onOpenEquipment: (String) -> Unit,
    onOpenZoneOnFloorplan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.snapshot
    val filter = uiState.plantFilter

    fun matchesFilter(isAuto: Boolean, isP8: Boolean, isFault: Boolean): Boolean = when (filter) {
        ControlModeFilter.ALL -> true
        ControlModeFilter.AUTO_RECIPE -> isAuto
        ControlModeFilter.MANUAL_P8 -> isP8
        ControlModeFilter.FAULT -> isFault
    }

    val chillerPlantItems = listOf(
        PlantAssetRowModel(
            id = snap.chiller.id,
            name = snap.chiller.name,
            metricsLine = "CHWS ${snap.chiller.chwsTempC}°C · ΔT ${snap.chiller.deltaTC}°C · ${snap.chiller.efficiencyKwPerTr} kW/TR",
            controlBadge = "P${snap.chiller.setpointPoint.priorityArray.winningSlot.level} ${snap.chiller.setpointPoint.priorityArray.winningSlot.name}",
            state = snap.chiller.state,
            isAutoRecipe = !snap.chiller.setpointPoint.priorityArray.hasManualP8,
            isManualP8 = snap.chiller.setpointPoint.priorityArray.hasManualP8,
            isFault = snap.chiller.state == EquipmentRunState.FAULT,
            drawableRes = R.drawable.ic_chiller_line,
            onClick = { onOpenEquipment(snap.chiller.id) }
        ),
        PlantAssetRowModel(
            id = snap.primaryPump.id,
            name = snap.primaryPump.name,
            metricsLine = "${snap.primaryPump.vfdPercent}% VFD · ${snap.primaryPump.diffPressureKpa} kPa · ${snap.chiller.flowLps} L/s",
            controlBadge = "P${snap.primaryPump.vfdPoint.priorityArray.winningSlot.level} ${snap.primaryPump.vfdPoint.priorityArray.winningSlot.name}",
            state = snap.primaryPump.state,
            isAutoRecipe = !snap.primaryPump.vfdPoint.priorityArray.hasManualP8,
            isManualP8 = snap.primaryPump.vfdPoint.priorityArray.hasManualP8,
            isFault = snap.primaryPump.state == EquipmentRunState.FAULT,
            drawableRes = R.drawable.ic_pump_line,
            onClick = { onOpenEquipment(snap.primaryPump.id) }
        ),
        PlantAssetRowModel(
            id = snap.heatPump.id,
            name = snap.heatPump.name,
            metricsLine = "DHW ${snap.heatPump.supplyTempC}°C · ${snap.heatPump.powerKw} kW · COP ${snap.heatPump.cop}",
            controlBadge = "P${snap.heatPump.setpointPoint.priorityArray.winningSlot.level} ${snap.heatPump.setpointPoint.priorityArray.winningSlot.name}",
            state = snap.heatPump.state,
            isAutoRecipe = !snap.heatPump.setpointPoint.priorityArray.hasManualP8,
            isManualP8 = snap.heatPump.setpointPoint.priorityArray.hasManualP8,
            isFault = snap.heatPump.state == EquipmentRunState.FAULT,
            drawableRes = R.drawable.ic_chiller_line,
            onClick = { onOpenEquipment(snap.heatPump.id) }
        )
    ).filter { matchesFilter(it.isAutoRecipe, it.isManualP8, it.isFault) }

    val ahuHasP8 = snap.mainAhu.supplyTempPoint.priorityArray.hasManualP8 ||
        snap.mainAhu.fanSpeedPoint.priorityArray.hasManualP8 ||
        snap.mainAhu.coolingValvePoint.priorityArray.hasManualP8
    val ahuAutoLocked = snap.mainAhu.supplyTempPoint.priorityArray.autoRecipeLocked
    val ahuItems = listOf(
        PlantAssetRowModel(
            id = snap.mainAhu.id,
            name = snap.mainAhu.name,
            metricsLine = "SAT ${snap.mainAhu.supplyAirTempC}°C · Static ${snap.mainAhu.staticPressurePa} Pa · Fan ${snap.mainAhu.fanSpeedPercent}% · Valve ${snap.mainAhu.coolingValvePercent}%",
            controlBadge = if (ahuAutoLocked) "Auto Recipe Lock" else "P${snap.mainAhu.supplyTempPoint.priorityArray.winningSlot.level} ${snap.mainAhu.supplyTempPoint.priorityArray.winningSlot.name}",
            state = snap.mainAhu.state,
            isAutoRecipe = ahuAutoLocked || !ahuHasP8,
            isManualP8 = ahuHasP8,
            isFault = snap.mainAhu.state == EquipmentRunState.FAULT,
            drawableRes = R.drawable.img_ahu_unit_1796830030857,
            onClick = { onOpenEquipment(snap.mainAhu.id) }
        )
    ).filter { matchesFilter(it.isAutoRecipe, it.isManualP8, it.isFault) }

    val vavItems = snap.terminalVavs.map { vav ->
        PlantAssetRowModel(
            id = vav.id,
            name = vav.name,
            metricsLine = "Damper ${vav.damperPercent}% · Reheat ${vav.reheatValvePercent}% · ${vav.airflowCfm} CFM",
            controlBadge = "Auto P16 · SP ${vav.setpointC}°C",
            state = vav.state,
            isAutoRecipe = true,
            isManualP8 = false,
            isFault = vav.state == EquipmentRunState.FAULT,
            drawableRes = null,
            onClick = { onOpenZoneOnFloorplan(vav.zoneId) }
        )
    }.filter { matchesFilter(it.isAutoRecipe, it.isManualP8, it.isFault) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Plant & P&ID",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = AetherPalette.TextPrimary
                )
                Text(
                    text = "Chilled Water & Clinical Air Loop Schematic",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = AetherPalette.TextSecondary
                )
            }
        }

        // Static 2D Horizontal P&ID Flow Schematic on Compose Canvas
        item {
            AetherCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Primary Chilled Water → AHU Loop",
                        style = MaterialTheme.typography.titleSmall,
                        color = AetherPalette.TextPrimary
                    )
                    Surface(shape = RoundedCornerShape(10.dp), color = AetherPalette.PurpleTint) {
                        Text(
                            text = "P&ID LIVE",
                            style = AetherTelemetryType.MicroCode,
                            color = AetherPalette.PurplePrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                PlantPidSchematicCanvas(
                    snapshot = snap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .testTag("plant_pid_canvas")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "CHWS ${String.format(Locale.US, "%.1f", snap.chiller.chwsTempC)}°C / CHWR ${String.format(Locale.US, "%.1f", snap.chiller.chwrTempC)}°C",
                        style = AetherTelemetryType.MicroCode,
                        color = AetherPalette.TextSecondary
                    )
                    Text(
                        text = "Static ${snap.mainAhu.staticPressurePa} Pa · OA ${snap.mainAhu.oaDamperPercent}%",
                        style = AetherTelemetryType.MicroCode,
                        color = AetherPalette.TextSecondary
                    )
                }
            }
        }

        // Filter Pills
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ControlModeFilter.entries.forEach { mode ->
                    val selected = filter == mode
                    Surface(
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("plant_filter_${mode.name.lowercase()}")
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSelectFilter(mode) },
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) AetherPalette.PillActiveDark else AetherPalette.SurfaceCard,
                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) AetherPalette.PillActiveText else AetherPalette.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (chillerPlantItems.isNotEmpty()) {
            item { EquipmentGroupHeader("Chiller Plant", chillerPlantItems.size) }
            items(chillerPlantItems.size, key = { chillerPlantItems[it].id }) { idx ->
                EquipmentListCard(chillerPlantItems[idx])
            }
        }

        if (ahuItems.isNotEmpty()) {
            item { EquipmentGroupHeader("Air Handling Units", ahuItems.size) }
            items(ahuItems.size, key = { ahuItems[it].id }) { idx ->
                EquipmentListCard(ahuItems[idx])
            }
        }

        if (vavItems.isNotEmpty()) {
            item { EquipmentGroupHeader("Terminal VAVs", vavItems.size) }
            items(vavItems.size, key = { vavItems[it].id }) { idx ->
                EquipmentListCard(vavItems[idx])
            }
        }

        if (chillerPlantItems.isEmpty() && ahuItems.isEmpty() && vavItems.isEmpty()) {
            item {
                AetherCard {
                    Text(
                        text = "No equipment matches '${filter.label}'.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AetherPalette.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun EquipmentGroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = AetherPalette.TextPrimary)
        Text("$count unit${if (count == 1) "" else "s"}", style = AetherTelemetryType.MicroCode, color = AetherPalette.TextMuted)
    }
}

@Composable
private fun EquipmentListCard(item: PlantAssetRowModel) {
    AetherCard(
        modifier = Modifier.testTag("plant_asset_${item.id.lowercase()}"),
        cornerRadius = 20.dp,
        contentPadding = 14.dp,
        onClick = item.onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (item.drawableRes != null) {
                    Image(
                        painter = painterResource(id = item.drawableRes),
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(46.dp)
                            .height(30.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AetherPalette.PurpleTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = item.name, tint = AetherPalette.PurplePrimary, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.id, style = AetherTelemetryType.CompactValue, color = AetherPalette.TextPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.controlBadge,
                            style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                            color = if (item.isManualP8) AetherPalette.PurplePrimary else AetherPalette.TextMuted
                        )
                    }
                    Text(item.name, style = MaterialTheme.typography.titleSmall, color = AetherPalette.TextPrimary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(item.metricsLine, style = MaterialTheme.typography.labelSmall, color = AetherPalette.TextSecondary)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IsaStatusPill(state = item.state)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AetherPalette.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PlantPidSchematicCanvas(
    snapshot: BuildingSnapshot,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = AetherPalette.BlueprintFill.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val centerY = h * 0.48f

            val pipeColor = AetherPalette.BlueprintWall
            val returnPipeColor = AetherPalette.BlueprintWall.copy(alpha = 0.45f)

            fun stateOutline(state: EquipmentRunState): Color = when (state) {
                EquipmentRunState.FAULT -> AetherPalette.AlarmP1Critical
                EquipmentRunState.MANUAL_OVERRIDE -> AetherPalette.PurplePrimary
                else -> AetherPalette.BlueprintWall
            }

            drawLine(pipeColor, Offset(w * 0.16f, centerY), Offset(w * 0.88f, centerY), 2.4.dp.toPx(), cap = StrokeCap.Round)
            val returnY = h * 0.82f
            drawLine(returnPipeColor, Offset(w * 0.52f, centerY + 18.dp.toPx()), Offset(w * 0.52f, returnY), 1.5.dp.toPx())
            drawLine(returnPipeColor, Offset(w * 0.52f, returnY), Offset(w * 0.09f, returnY), 1.5.dp.toPx())
            drawLine(returnPipeColor, Offset(w * 0.09f, returnY), Offset(w * 0.09f, centerY + 18.dp.toPx()), 1.5.dp.toPx())

            listOf(0.24f, 0.42f, 0.62f, 0.82f).forEach { frac ->
                val ax = w * frac
                val arrow = Path().apply {
                    moveTo(ax + 4.dp.toPx(), centerY)
                    lineTo(ax - 3.dp.toPx(), centerY - 3.5.dp.toPx())
                    lineTo(ax - 3.dp.toPx(), centerY + 3.5.dp.toPx())
                    close()
                }
                drawPath(arrow, color = AetherPalette.PurplePrimary)
            }

            // CH-01 Evaporator
            val chRect = Size(w * 0.16f, 36.dp.toPx())
            val chTopLeft = Offset(w * 0.02f, centerY - chRect.height / 2f)
            drawRoundRect(Color.White, chTopLeft, chRect, CornerRadius(6.dp.toPx(), 6.dp.toPx()))
            drawRoundRect(stateOutline(snapshot.chiller.state), chTopLeft, chRect, CornerRadius(6.dp.toPx(), 6.dp.toPx()), style = Stroke(1.8.dp.toPx()))

            // CHWP-01 Pump
            val pumpCenter = Offset(w * 0.33f, centerY)
            val pumpR = 16.dp.toPx()
            drawCircle(Color.White, pumpR, pumpCenter)
            drawCircle(stateOutline(snapshot.primaryPump.state), pumpR, pumpCenter, style = Stroke(1.8.dp.toPx()))
            val impPath = Path().apply {
                moveTo(pumpCenter.x + pumpR * 0.58f, pumpCenter.y)
                lineTo(pumpCenter.x - pumpR * 0.45f, pumpCenter.y - pumpR * 0.48f)
                lineTo(pumpCenter.x - pumpR * 0.45f, pumpCenter.y + pumpR * 0.48f)
                close()
            }
            drawPath(impPath, color = AetherPalette.BlueprintWall, style = Stroke(1.3.dp.toPx()))

            // AHU-01 Cooling Coil
            val coilW = w * 0.14f
            val coilH = 38.dp.toPx()
            val coilTL = Offset(w * 0.45f, centerY - coilH / 2f)
            drawRoundRect(Color.White, coilTL, Size(coilW, coilH), CornerRadius(5.dp.toPx(), 5.dp.toPx()))
            drawRoundRect(stateOutline(snapshot.mainAhu.state), coilTL, Size(coilW, coilH), CornerRadius(5.dp.toPx(), 5.dp.toPx()), style = Stroke(1.8.dp.toPx()))
            val zig = Path().apply {
                moveTo(coilTL.x + coilW * 0.25f, coilTL.y + 6.dp.toPx())
                lineTo(coilTL.x + coilW * 0.75f, coilTL.y + coilH * 0.33f)
                lineTo(coilTL.x + coilW * 0.25f, coilTL.y + coilH * 0.66f)
                lineTo(coilTL.x + coilW * 0.75f, coilTL.y + coilH - 6.dp.toPx())
            }
            drawPath(zig, color = AetherPalette.BlueAccent, style = Stroke(1.4.dp.toPx()))

            // Supply Fan
            val fanCenter = Offset(w * 0.72f, centerY)
            val fanR = 16.dp.toPx()
            drawCircle(Color.White, fanR, fanCenter)
            drawCircle(stateOutline(snapshot.mainAhu.state), fanR, fanCenter, style = Stroke(1.8.dp.toPx()))
            drawLine(AetherPalette.BlueprintWall, Offset(fanCenter.x - 8.dp.toPx(), fanCenter.y), Offset(fanCenter.x + 8.dp.toPx(), fanCenter.y), 1.4.dp.toPx())
            drawLine(AetherPalette.BlueprintWall, Offset(fanCenter.x, fanCenter.y - 8.dp.toPx()), Offset(fanCenter.x, fanCenter.y + 8.dp.toPx()), 1.4.dp.toPx())

            // Ductwork Header
            val ductTL = Offset(w * 0.85f, centerY - 14.dp.toPx())
            val ductSize = Size(w * 0.13f, 28.dp.toPx())
            drawRoundRect(Color.White, ductTL, ductSize, CornerRadius(4.dp.toPx(), 4.dp.toPx()))
            drawRoundRect(AetherPalette.BlueprintWall, ductTL, ductSize, CornerRadius(4.dp.toPx(), 4.dp.toPx()), style = Stroke(1.4.dp.toPx()))

            fun drawCenteredLabel(text: String, cx: Float, y: Float, color: Color) {
                val layout = textMeasurer.measure(
                    text = text,
                    style = TextStyle(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = color
                    )
                )
                drawText(layout, topLeft = Offset((cx - layout.size.width / 2f).coerceIn(0f, w - layout.size.width), y))
            }

            drawCenteredLabel("CH-01", w * 0.10f, 3.dp.toPx(), AetherPalette.TextPrimary)
            drawCenteredLabel("${String.format(Locale.US, "%.1f", snapshot.chiller.chwsTempC)}°C", w * 0.10f, 16.dp.toPx(), AetherPalette.PurplePrimary)

            drawCenteredLabel("CHWP-01", w * 0.33f, 3.dp.toPx(), AetherPalette.TextPrimary)
            drawCenteredLabel("${snapshot.primaryPump.vfdPercent}% VFD", w * 0.33f, 16.dp.toPx(), AetherPalette.TextSecondary)

            drawCenteredLabel("AHU COIL", w * 0.52f, 3.dp.toPx(), AetherPalette.TextPrimary)
            drawCenteredLabel("CCV ${snapshot.mainAhu.coolingValvePercent}%", w * 0.52f, 16.dp.toPx(), AetherPalette.TextSecondary)

            drawCenteredLabel("SUP FAN", w * 0.72f, 3.dp.toPx(), AetherPalette.TextPrimary)
            drawCenteredLabel("${snapshot.mainAhu.fanSpeedPercent}%", w * 0.72f, 16.dp.toPx(), AetherPalette.TextSecondary)

            drawCenteredLabel("DUCT", w * 0.915f, 3.dp.toPx(), AetherPalette.TextPrimary)
            drawCenteredLabel("${snapshot.mainAhu.staticPressurePa} Pa", w * 0.915f, 16.dp.toPx(), AetherPalette.TextSecondary)

            drawCenteredLabel("CHWR ${String.format(Locale.US, "%.1f", snapshot.chiller.chwrTempC)}°C · ΔT ${String.format(Locale.US, "%.1f", snapshot.chiller.deltaTC)}°C", w * 0.31f, h - 16.dp.toPx(), AetherPalette.TextSecondary)
            drawCenteredLabel("SAT ${String.format(Locale.US, "%.1f", snapshot.mainAhu.supplyAirTempC)}°C", w * 0.80f, h - 16.dp.toPx(), AetherPalette.PurplePrimary)
        }
    }
}
