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
import com.example.ui.components.AetherFloorPickerPill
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
    onSelectFloor: (String) -> Unit = {},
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Plant & P&ID",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "${uiState.selectedFloorCode} · Chilled Water & Clinical Air Loop",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = AetherPalette.TextSecondary
                    )
                }
                AetherFloorPickerPill(
                    selectedFloorCode = uiState.selectedFloorCode,
                    availableFloors = uiState.availableFloors,
                    onSelectFloor = onSelectFloor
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
                    onOpenEquipment = onOpenEquipment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(186.dp)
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

        val extraFloorItems = uiState.floorEquipment.filter { eq ->
            eq.id !in setOf("CH-01", "CHWP-01", "HP-01", "AHU-01") && !eq.brickClass.contains("VAV")
        }
        if (extraFloorItems.isNotEmpty()) {
            item { EquipmentGroupHeader("${uiState.selectedFloorCode} Assets & Sensors", extraFloorItems.size) }
            items(extraFloorItems.size, key = { extraFloorItems[it].id }) { idx ->
                val eq = extraFloorItems[idx]
                val metricsSummary = eq.keyMetrics.entries.take(3).joinToString(" · ") { (k, v) ->
                    "${k.substringAfterLast(".")} ${String.format(Locale.US, "%.1f", v)}"
                }.ifEmpty { eq.brickClass.removePrefix("brick:") }
                EquipmentListCard(
                    PlantAssetRowModel(
                        id = eq.id,
                        name = "${eq.id} · ${eq.name}",
                        metricsLine = metricsSummary,
                        controlBadge = if (eq.hasManualP8) "P8 Override" else eq.floorCode,
                        state = if (eq.hasManualP8) EquipmentRunState.MANUAL_OVERRIDE else EquipmentRunState.RUNNING,
                        isAutoRecipe = !eq.hasManualP8,
                        isManualP8 = eq.hasManualP8,
                        isFault = eq.status.equals("fault", ignoreCase = true),
                        drawableRes = if (eq.brickClass.contains("Chiller")) R.drawable.ic_chiller_line else R.drawable.img_ahu_unit_1796830030857,
                        onClick = { onOpenEquipment(eq.id) }
                    )
                )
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
    onOpenEquipment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    fun dotColor(state: EquipmentRunState): Color = when (state) {
        EquipmentRunState.FAULT -> AetherPalette.AlarmP1Critical
        EquipmentRunState.MANUAL_OVERRIDE -> AetherPalette.PurplePrimary
        EquipmentRunState.STANDBY -> AetherPalette.TextMuted
        EquipmentRunState.RUNNING -> AetherPalette.RunningGreen
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFAFBFD),
        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            // CHWS (Blue Supply) & CHWR (Violet Return) Piping Layer connecting equipment badges cleanly
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val pipeY = h * 0.56f
                val returnY = h * 0.85f
                val chwsColor = Color(0xFF2563EB)
                val chwrColor = Color(0xFF6D5CE7)
                val airColor = Color(0xFF64748B)

                // Visible CHWS segments in gaps: CH-01..CHWP-01 and CHWP-01..AHU-01
                drawLine(chwsColor, Offset(w * 0.25f, pipeY), Offset(w * 0.37f, pipeY), 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xFF93C5FD), Offset(w * 0.25f, pipeY), Offset(w * 0.37f, pipeY), 1.4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(chwsColor, Offset(w * 0.59f, pipeY), Offset(w * 0.71f, pipeY), 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xFF93C5FD), Offset(w * 0.59f, pipeY), Offset(w * 0.71f, pipeY), 1.4.dp.toPx(), cap = StrokeCap.Round)

                // Supply directional arrowheads cleanly centered in gaps
                listOf(0.31f, 0.65f).forEach { frac ->
                    val ax = w * frac
                    val arrow = Path().apply {
                        moveTo(ax + 4.dp.toPx(), pipeY)
                        lineTo(ax - 3.dp.toPx(), pipeY - 3.5.dp.toPx())
                        lineTo(ax - 3.dp.toPx(), pipeY + 3.5.dp.toPx())
                        close()
                    }
                    drawPath(arrow, color = chwsColor)
                }

                // AHU Supply Air branch right edge
                drawLine(airColor, Offset(w * 0.94f, pipeY), Offset(w * 0.99f, pipeY), 3.dp.toPx(), cap = StrokeCap.Round)

                // CHWR Return Loop below equipment cards
                drawLine(chwrColor, Offset(w * 0.83f, pipeY + 24.dp.toPx()), Offset(w * 0.83f, returnY), 2.8.dp.toPx(), cap = StrokeCap.Round)
                drawLine(chwrColor, Offset(w * 0.83f, returnY), Offset(w * 0.14f, returnY), 2.8.dp.toPx(), cap = StrokeCap.Round)
                drawLine(chwrColor, Offset(w * 0.14f, returnY), Offset(w * 0.14f, pipeY + 24.dp.toPx()), 2.8.dp.toPx(), cap = StrokeCap.Round)

                val rx = w * 0.485f
                val retArrow = Path().apply {
                    moveTo(rx - 4.dp.toPx(), returnY)
                    lineTo(rx + 3.dp.toPx(), returnY - 3.5.dp.toPx())
                    lineTo(rx + 3.dp.toPx(), returnY + 3.5.dp.toPx())
                    close()
                }
                drawPath(retArrow, color = chwrColor)
            }

            // Shaded Simulation Assets Row with crisp gaps for CHWS arrows: CH-01 -> CHWP-01 -> AHU-01
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Node 1: Chiller (CH-01)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenEquipment(snapshot.chiller.id) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(dotColor(snapshot.chiller.state))
                        )
                        Text(
                            text = snapshot.chiller.id,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            color = AetherPalette.TextPrimary
                        )
                    }
                    Text(
                        text = "${snapshot.chiller.loadPercent}% Load",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = AetherPalette.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_chiller_3d_1796830029500),
                            contentDescription = "CH-01 Chiller",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                    }
                }

                // Node 2: Primary Pump (CHWP-01)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(0.9f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenEquipment(snapshot.primaryPump.id) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(dotColor(snapshot.primaryPump.state))
                        )
                        Text(
                            text = snapshot.primaryPump.id,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            color = AetherPalette.TextPrimary
                        )
                    }
                    Text(
                        text = "${snapshot.primaryPump.vfdPercent}% VFD",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = AetherPalette.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_pump_line),
                            contentDescription = "CHWP-01 Pump",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(6.dp)
                        )
                    }
                }

                // Node 3: Main AHU (AHU-01)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenEquipment(snapshot.mainAhu.id) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(dotColor(snapshot.mainAhu.state))
                        )
                        Text(
                            text = snapshot.mainAhu.id,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            color = AetherPalette.TextPrimary
                        )
                    }
                    Text(
                        text = "SAT ${String.format(Locale.US, "%.1f", snapshot.mainAhu.supplyAirTempC)}°C · ${snapshot.mainAhu.fanSpeedPercent}%",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 9.8.sp),
                        color = AetherPalette.TextSecondary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_ahu_unit_1796830030857),
                            contentDescription = "AHU-01 Main Unit",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                    }
                }
            }

            // Bottom Loop Callout Pills (CHWS / CHWR ΔT / VAV Duct Static)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEFF6FF)) {
                    Text(
                        text = "CHWS ${String.format(Locale.US, "%.1f", snapshot.chiller.chwsTempC)}°C",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = Color(0xFF1D4ED8),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF3F1FE)) {
                    Text(
                        text = "CHWR ${String.format(Locale.US, "%.1f", snapshot.chiller.chwrTempC)}°C · ΔT ${String.format(Locale.US, "%.1f", snapshot.chiller.deltaTC)}°C",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = Color(0xFF5B48D9),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF1F5F9)) {
                    Text(
                        text = "${snapshot.mainAhu.staticPressurePa} Pa",
                        style = AetherTelemetryType.MicroCode.copy(fontSize = 10.sp),
                        color = AetherPalette.TextSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
