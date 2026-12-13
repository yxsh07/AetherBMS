package com.example.ui.screens.floorplan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AlarmPriority
import com.example.domain.model.ClinicalZone
import com.example.domain.model.FloorEquipmentItem
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.components.color
import com.example.ui.theme.AetherPalette
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private data class CadRoomBox(
    val zoneId: String,
    val title: String,
    val leftFrac: Float,
    val topFrac: Float,
    val widthFrac: Float,
    val heightFrac: Float,
    val isOt: Boolean = false,
    val isMri: Boolean = false,
    val alignTop: Boolean = false
)

/**
 * Multi-floor architectural CAD vector blueprint renderer for PLANT, B2, B1, GF, and 2F..11F.
 * Renders crisp double walls, shafts, beds/OT tables/MRI/chillers/tanks, green Normal dots,
 * and bounded Clinical envelope alarm highlights matching the flagship 1F CAD blueprint.
 */
@Composable
fun MultiFloorBlueprintViewport(
    floorCode: String,
    zones: List<ClinicalZone>,
    floorEquipment: List<FloorEquipmentItem>,
    selectedZoneId: String?,
    onSelectZone: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val rooms = resolveFloorRooms(floorCode, zones)
    val zonesById = zones.associateBy { it.id }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Blueprint sheet background & drafting grid
            drawRect(color = Color(0xFFFAFBFD), size = size)
            val step = (min(w, h) / 14f).coerceAtLeast(14f)
            var gx = 0f
            while (gx <= w) {
                drawLine(Color(0xFFECEEF2), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += step
            }
            var gy = 0f
            while (gy <= h) {
                drawLine(Color(0xFFECEEF2), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += step
            }

            // Outer building envelope & elevator/stairwell spine for multi-floor wings
            if (floorCode != "PLANT") {
                val padX = w * 0.035f
                val padY = h * 0.055f
                drawRect(
                    color = Color(0xFFF2F4F8),
                    topLeft = Offset(padX, padY),
                    size = Size(w - padX * 2f, h - padY * 2f)
                )
                drawRect(
                    color = AetherPalette.BlueprintWall,
                    topLeft = Offset(padX, padY),
                    size = Size(w - padX * 2f, h - padY * 2f),
                    style = Stroke(width = 2.6.dp.toPx())
                )
                drawCoreShafts(w * 0.44f, h * 0.075f, w * 0.12f, h * 0.15f)
            }

            // Draw individual architectural rooms with double walls & clinical fixtures
            rooms.forEach { room ->
                val rx = w * room.leftFrac
                val ry = h * room.topFrac
                val rw = w * room.widthFrac
                val rh = h * room.heightFrac

                drawRect(color = Color.White, topLeft = Offset(rx, ry), size = Size(rw, rh))
                drawRect(
                    color = AetherPalette.BlueprintFill,
                    topLeft = Offset(rx + 4f, ry + 4f),
                    size = Size((rw - 8f).coerceAtLeast(1f), (rh - 8f).coerceAtLeast(1f))
                )
                drawRect(
                    color = AetherPalette.BlueprintWall,
                    topLeft = Offset(rx, ry),
                    size = Size(rw, rh),
                    style = Stroke(width = 2.4.dp.toPx())
                )
                drawRect(
                    color = Color(0xFFCBD5E1),
                    topLeft = Offset(rx + 4f, ry + 4f),
                    size = Size((rw - 8f).coerceAtLeast(1f), (rh - 8f).coerceAtLeast(1f)),
                    style = Stroke(width = 0.9.dp.toPx())
                )

                when {
                    room.isOt -> {
                        val otCy = if (rh < 110.dp.toPx()) ry + rh * 0.78f else ry + rh * 0.68f
                        val otScale = if (rh < 110.dp.toPx()) 0.72f else 1f
                        drawOtTableAndBoom(rx + rw * 0.5f, otCy, rw * 0.28f * otScale, rh * 0.24f * otScale)
                    }
                    room.isMri -> drawMriGantry(rx + rw * 0.78f, ry + rh * 0.54f, min(rw, rh) * 0.16f)
                    floorCode != "PLANT" && floorCode != "B2" -> {
                        val bedW = min(rw * 0.14f, 34.dp.toPx())
                        val bedH = bedW * 0.54f
                        drawBedIcon(rx + 10.dp.toPx(), ry + 10.dp.toPx(), bedW, bedH)
                        drawBedIcon(rx + rw - bedW - 10.dp.toPx(), ry + 10.dp.toPx(), bedW, bedH)
                        if (rh > 100.dp.toPx()) {
                            drawBedIcon(rx + 10.dp.toPx(), ry + rh - bedH - 10.dp.toPx(), bedW, bedH)
                            drawBedIcon(rx + rw - bedW - 10.dp.toPx(), ry + rh - bedH - 10.dp.toPx(), bedW, bedH)
                        }
                    }
                }
            }

            // Render plant/tank CAD silhouettes above the translucent room floor
            when (floorCode) {
                "PLANT" -> drawPlantEquipment(w, h)
                "B2" -> drawB2Equipment(w, h, floorEquipment)
                else -> Unit
            }
        }

        // Interactive Clinical Zone overlays & bounded Clinical envelope alert boxes
        rooms.forEach { room ->
            val zone = zonesById[room.zoneId]
            val alarmPriority = zone?.activeAlarmPriority
            val isSelected = selectedZoneId == room.zoneId
            val boxW = maxWidth * room.widthFrac
            val boxH = maxHeight * room.heightFrac

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (widthPx * room.leftFrac).roundToInt(),
                            y = (heightPx * room.topFrac).roundToInt()
                        )
                    }
                    .width(boxW)
                    .height(boxH)
                    .testTag("zone_chip_${room.zoneId.lowercase()}")
                    .clickable { onSelectZone(room.zoneId) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = if (room.alignTop) Alignment.TopCenter else Alignment.Center
            ) {
                val boxColor = alarmPriority?.color()
                val overlayMod = if (boxColor != null) {
                    Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(boxColor.copy(alpha = 0.13f))
                        .border(1.6.dp, boxColor, RoundedCornerShape(9.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                } else if (isSelected) {
                    Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(AetherPalette.PurpleTint.copy(alpha = 0.7f))
                        .border(1.4.dp, AetherPalette.PurplePrimary, RoundedCornerShape(9.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                } else {
                    Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                }

                Column(
                    modifier = overlayMod,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (alarmPriority != null) {
                            IsaAlarmShapeBadge(priority = alarmPriority, size = 14.dp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(AetherPalette.RunningGreen)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = room.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = AetherPalette.TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (zone != null) {
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = "${String.format(Locale.US, "%.1f", zone.tempC)}°C · ${zone.rhPercent}% RH",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.8.sp,
                                lineHeight = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = alarmPriority?.color() ?: AetherPalette.TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun resolveFloorRooms(floorCode: String, zones: List<ClinicalZone>): List<CadRoomBox> {
    return when (floorCode) {
        "PLANT" -> listOf(
            CadRoomBox("PLANT_CHILLER_HALL", "Chiller & Pump Hall", 0.03f, 0.06f, 0.60f, 0.88f, alignTop = true),
            CadRoomBox("PLANT_TOWER_DECK", "Tower Deck", 0.65f, 0.06f, 0.32f, 0.88f, alignTop = true)
        )
        "B2" -> listOf(
            CadRoomBox("B2_LT_PANEL", "LT Switchgear", 0.045f, 0.07f, 0.36f, 0.86f, alignTop = true),
            CadRoomBox("B2_TANK_VAULT", "Water Tank Vault", 0.56f, 0.07f, 0.395f, 0.86f, alignTop = true)
        )
        "B1" -> listOf(
            CadRoomBox("B1_CSSD_STERILE", "CSSD Sterile (+12 Pa)", 0.22f, 0.07f, 0.56f, 0.28f),
            CadRoomBox("B1_RADIOLOGY_MRI", "MRI & CT Scan Bay", 0.14f, 0.40f, 0.72f, 0.52f, isMri = true)
        )
        "GF" -> listOf(
            CadRoomBox("GF_EMERGENCY_ER", "ER & Trauma", 0.05f, 0.08f, 0.38f, 0.84f),
            CadRoomBox("GF_PHARMACY_OPD", "OPD & Pharmacy", 0.57f, 0.08f, 0.38f, 0.84f)
        )
        "2F" -> listOf(
            CadRoomBox("2F_CARDIAC_OT2", "Cardiac OT-02", 0.23f, 0.07f, 0.42f, 0.30f, isOt = true, alignTop = true),
            CadRoomBox("2F_CARDIAC_OT1", "Cardiac OT-01", 0.23f, 0.41f, 0.42f, 0.51f, isOt = true, alignTop = true),
            CadRoomBox("2F_CATH_LAB", "Cath Lab", 0.67f, 0.26f, 0.28f, 0.66f, isOt = true, alignTop = true)
        )
        "3F" -> listOf(
            CadRoomBox("3F_ORTHO_OT4", "Ortho OT-04", 0.24f, 0.06f, 0.48f, 0.28f, isOt = true, alignTop = true),
            CadRoomBox("3F_NEURO_OT3", "Neuro OT-03", 0.24f, 0.37f, 0.48f, 0.31f, isOt = true, alignTop = true),
            CadRoomBox("3F_PACU_RECOVERY", "PACU Recovery", 0.16f, 0.71f, 0.68f, 0.22f)
        )
        "4F" -> listOf(
            CadRoomBox("4F_ONCO_WARD", "Oncology Day Care", 0.05f, 0.25f, 0.38f, 0.68f),
            CadRoomBox("4F_BMT_ISO_1", "BMT (+18 Pa)", 0.57f, 0.25f, 0.38f, 0.68f)
        )
        else -> {
            val east = zones.firstOrNull { it.id.endsWith("WING_A") } ?: zones.firstOrNull()
            val west = zones.firstOrNull { it.id.endsWith("WING_B") } ?: zones.getOrNull(1)
            buildList {
                if (west != null) add(CadRoomBox(west.id, west.shortTitle, 0.05f, 0.25f, 0.38f, 0.68f))
                if (east != null) add(CadRoomBox(east.id, east.shortTitle, 0.57f, 0.25f, 0.38f, 0.68f))
            }
        }
    }
}

private fun DrawScope.drawCoreShafts(x: Float, y: Float, w: Float, h: Float) {
    val half = w * 0.46f
    drawRect(color = Color(0xFFEEF1F5), topLeft = Offset(x, y), size = Size(half, h))
    drawRect(color = Color(0xFF64748B), topLeft = Offset(x, y), size = Size(half, h), style = Stroke(1.2.dp.toPx()))
    drawLine(Color(0xFF94A3B8), Offset(x, y), Offset(x + half, y + h), strokeWidth = 1f)
    drawLine(Color(0xFF94A3B8), Offset(x + half, y), Offset(x, y + h), strokeWidth = 1f)

    val sx = x + w - half
    drawRect(color = Color.White, topLeft = Offset(sx, y), size = Size(half, h))
    drawRect(color = Color(0xFF64748B), topLeft = Offset(sx, y), size = Size(half, h), style = Stroke(1.2.dp.toPx()))
    for (i in 1..4) {
        val ly = y + (h / 5f) * i
        drawLine(Color(0xFF94A3B8), Offset(sx, ly), Offset(sx + half, ly), strokeWidth = 1f)
    }
}

private fun DrawScope.drawBedIcon(x: Float, y: Float, w: Float, h: Float) {
    drawRoundRect(color = Color.White, topLeft = Offset(x, y), size = Size(w, h), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFF9CA3AF), topLeft = Offset(x, y), size = Size(w, h), cornerRadius = CornerRadius(3f, 3f), style = Stroke(1f))
    drawRoundRect(color = Color(0xFFE5E7EB), topLeft = Offset(x + 2f, y + 3f), size = Size(w * 0.22f, h - 6f), cornerRadius = CornerRadius(2f, 2f))
}

private fun DrawScope.drawOtTableAndBoom(cx: Float, cy: Float, w: Float, h: Float) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
    drawRoundRect(
        color = Color(0xFFCBD5E1),
        topLeft = Offset(cx - w * 0.72f, cy - h * 0.65f),
        size = Size(w * 1.44f, h * 1.3f),
        cornerRadius = CornerRadius(6f, 6f),
        style = Stroke(width = 1.1.dp.toPx(), pathEffect = dash)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - w * 0.45f, cy + h * 0.1f),
        size = Size(w * 0.9f, h * 0.34f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawRoundRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset(cx - w * 0.45f, cy + h * 0.1f),
        size = Size(w * 0.9f, h * 0.34f),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(1.1.dp.toPx())
    )
    drawCircle(color = Color(0xFF94A3B8), radius = h * 0.18f, center = Offset(cx - w * 0.22f, cy - h * 0.22f), style = Stroke(1.1.dp.toPx()))
    drawCircle(color = Color(0xFF94A3B8), radius = h * 0.15f, center = Offset(cx + w * 0.22f, cy - h * 0.18f), style = Stroke(1.1.dp.toPx()))
}

private fun DrawScope.drawMriGantry(cx: Float, cy: Float, r: Float) {
    drawCircle(color = Color.White, radius = r, center = Offset(cx, cy))
    drawCircle(color = Color(0xFF94A3B8), radius = r, center = Offset(cx, cy), style = Stroke(1.2.dp.toPx()))
    drawCircle(color = Color(0xFFE5E7EB), radius = r * 0.48f, center = Offset(cx, cy))
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - r * 0.28f, cy + r * 0.4f),
        size = Size(r * 0.56f, r * 1.05f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawRoundRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset(cx - r * 0.28f, cy + r * 0.4f),
        size = Size(r * 0.56f, r * 1.05f),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(1.1.dp.toPx())
    )
}

private fun DrawScope.drawPlantEquipment(w: Float, h: Float) {
    // Header manifold pipe
    drawLine(Color(0xFF2563EB).copy(alpha = 0.45f), Offset(w * 0.06f, h * 0.54f), Offset(w * 0.60f, h * 0.54f), strokeWidth = 3.dp.toPx())
    // 4 Chillers in left bay
    for (i in 0..3) {
        val bx = w * (0.06f + i * 0.135f)
        val by = h * 0.28f
        drawRoundRect(color = Color.White, topLeft = Offset(bx, by), size = Size(w * 0.115f, h * 0.21f), cornerRadius = CornerRadius(5f, 5f))
        drawRoundRect(color = Color(0xFF64748B), topLeft = Offset(bx, by), size = Size(w * 0.115f, h * 0.21f), cornerRadius = CornerRadius(5f, 5f), style = Stroke(1.2.dp.toPx()))
    }
    // Primary pumps
    for (i in 0..4) {
        val px = w * (0.10f + i * 0.108f)
        val py = h * 0.72f
        drawCircle(color = Color.White, radius = min(w, h) * 0.055f, center = Offset(px, py))
        drawCircle(color = Color(0xFF2563EB).copy(alpha = 0.7f), radius = min(w, h) * 0.055f, center = Offset(px, py), style = Stroke(1.5.dp.toPx()))
    }
    // Cooling towers on right deck
    for (i in 0..3) {
        val col = i % 2
        val row = i / 2
        val tx = w * (0.74f + col * 0.13f)
        val ty = h * (0.40f + row * 0.28f)
        drawCircle(color = Color.White, radius = min(w, h) * 0.075f, center = Offset(tx, ty))
        drawCircle(color = Color(0xFF64748B), radius = min(w, h) * 0.075f, center = Offset(tx, ty), style = Stroke(1.3.dp.toPx()))
    }
}

private fun DrawScope.drawB2Equipment(w: Float, h: Float, equipment: List<FloorEquipmentItem>) {
    // Left bay switchgear panels
    for (i in 0..3) {
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.08f, h * (0.34f + i * 0.13f)),
            size = Size(w * 0.28f, h * 0.085f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = Color(0xFF94A3B8),
            topLeft = Offset(w * 0.08f, h * (0.34f + i * 0.13f)),
            size = Size(w * 0.28f, h * 0.085f),
            cornerRadius = CornerRadius(3f, 3f),
            style = Stroke(1.1.dp.toPx())
        )
    }
    // Right bay 5 circular water storage tanks
    val r = min(w, h) * 0.078f
    for (i in 0..4) {
        val col = i % 3
        val row = i / 3
        val cx = w * (0.635f + col * 0.12f)
        val cy = h * (0.44f + row * 0.26f)
        drawCircle(color = Color(0xFFEFF6FF), radius = r, center = Offset(cx, cy))
        drawCircle(color = Color(0xFF64748B), radius = r, center = Offset(cx, cy), style = Stroke(1.4.dp.toPx()))
        val tankId = "TANK-0${i + 1}"
        if (equipment.any { it.id == tankId && it.hasManualP8 }) {
            drawCircle(color = Color(0xFF2563EB), radius = r * 0.4f, center = Offset(cx, cy), style = Stroke(1.4.dp.toPx()))
        }
    }
}
