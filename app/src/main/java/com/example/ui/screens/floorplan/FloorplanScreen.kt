package com.example.ui.screens.floorplan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ClinicalZone
import com.example.domain.model.EquipmentRunState
import com.example.ui.components.AetherCard
import com.example.ui.components.IsaAlarmShapeBadge
import com.example.ui.components.IsaStatusPill
import com.example.ui.components.color
import com.example.ui.theme.AetherPalette
import com.example.viewmodel.BmsUiState
import java.util.Locale
import kotlin.math.roundToInt

private data class ZoneOverlayPlacement(
    val zoneId: String,
    val leftFrac: Float,
    val topFrac: Float,
    val widthFrac: Float,
    val heightFrac: Float,
    val multilineTitle: Boolean = false
)

private val FLOORPLAN_ZONE_PLACEMENTS = listOf(
    ZoneOverlayPlacement("NORTH_ICU", leftFrac = 0.28f, topFrac = 0.06f, widthFrac = 0.44f, heightFrac = 0.20f, multilineTitle = false),
    ZoneOverlayPlacement("WEST_OPD", leftFrac = 0.045f, topFrac = 0.34f, widthFrac = 0.225f, heightFrac = 0.34f, multilineTitle = true),
    ZoneOverlayPlacement("CORE_OT", leftFrac = 0.32f, topFrac = 0.34f, widthFrac = 0.36f, heightFrac = 0.24f, multilineTitle = false),
    ZoneOverlayPlacement("EAST_BMT", leftFrac = 0.73f, topFrac = 0.34f, widthFrac = 0.225f, heightFrac = 0.34f, multilineTitle = true),
    ZoneOverlayPlacement("SOUTH_NICU", leftFrac = 0.30f, topFrac = 0.71f, widthFrac = 0.40f, heightFrac = 0.22f, multilineTitle = false)
)

@Composable
fun FloorplanScreen(
    uiState: BmsUiState,
    initialZoneId: String?,
    onConsumeInitialZone: () -> Unit,
    onOpenEquipment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.snapshot
    var selectedZoneId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(initialZoneId) {
        if (initialZoneId != null) {
            selectedZoneId = initialZoneId
            onConsumeInitialZone()
        }
    }

    val selectedZone = remember(selectedZoneId, snap.zones) {
        snap.zones.firstOrNull { it.id == selectedZoneId }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val q = searchQuery.trim().lowercase()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title Row: "Floorplan / Level 1 · Clinical Block" + "Floor 1 v" pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Floorplan",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = snap.floorLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = AetherPalette.TextSecondary
                    )
                }

                val pillShape = RoundedCornerShape(22.dp)
                Surface(
                    modifier = Modifier
                        .shadow(6.dp, pillShape, ambientColor = Color(0x14334168), spotColor = Color(0x16334168))
                        .clip(pillShape)
                        .clickable {
                            scale = 1f
                            panOffset = Offset.Zero
                        }
                        .testTag("floorplan_reset_zoom"),
                    shape = pillShape,
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = "Select floor",
                            tint = AetherPalette.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Floor 1",
                            style = MaterialTheme.typography.titleSmall,
                            color = AetherPalette.TextPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Expand floors",
                            tint = AetherPalette.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Clinical Zone Map Card (Exact architectural blueprint + live interactive overlays)
        item {
            AetherCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Map,
                            contentDescription = "Clinical Zone Map",
                            tint = AetherPalette.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Clinical Zone Map",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                            color = AetherPalette.TextPrimary
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(AetherPalette.RunningGreen)
                        )
                        Text(
                            text = "Normal",
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.TextSecondary
                        )
                        Text(
                            text = "|",
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.HairlineBorder
                        )
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(AetherPalette.BlueprintFill)
                                .border(1.dp, AetherPalette.HairlineBorder, RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "Clinical envelope",
                            style = MaterialTheme.typography.labelSmall,
                            color = AetherPalette.TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Interactive Pinch-to-Zoom + Pan Architectural Blueprint Viewport
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9.2f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AetherPalette.SurfaceCard)
                        .clipToBounds()
                        .testTag("floorplan_interactive_canvas")
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 2.5f)
                                val maxX = (size.width * (newScale - 1f)) / 2f + 24f
                                val maxY = (size.height * (newScale - 1f)) / 2f + 24f
                                val nextPan = panOffset + pan
                                scale = newScale
                                panOffset = Offset(
                                    x = nextPan.x.coerceIn(-maxX, maxX),
                                    y = nextPan.y.coerceIn(-maxY, maxY)
                                )
                            }
                        }
                ) {
                    val mapWidthPx = constraints.maxWidth.toFloat()
                    val mapHeightPx = constraints.maxHeight.toFloat()
                    val containerWidth = maxWidth
                    val containerHeight = maxHeight
                    val zonesById = remember(snap.zones) { snap.zones.associateBy { it.id } }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_floorplan_blueprint_1796830030392),
                            contentDescription = "Hospital Floor 1 Clinical Architectural Blueprint",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Interactive Live Zone Overlays mapped proportionally to the blueprint rooms
                        FLOORPLAN_ZONE_PLACEMENTS.forEach { placement ->
                            val zone = zonesById[placement.zoneId] ?: return@forEach
                            val alarmPriority = zone.activeAlarmPriority
                            val dotColor = alarmPriority?.color() ?: AetherPalette.RunningGreen
                            val zoneTint = alarmPriority?.color()?.copy(alpha = 0.16f) ?: Color.Transparent
                            val zoneBorder = alarmPriority?.color()?.copy(alpha = 0.65f) ?: Color.Transparent

                            val boxW = containerWidth * placement.widthFrac
                            val boxH = containerHeight * placement.heightFrac

                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = (mapWidthPx * placement.leftFrac).roundToInt(),
                                            y = (mapHeightPx * placement.topFrac).roundToInt()
                                        )
                                    }
                                    .width(boxW)
                                    .height(boxH)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(zoneTint)
                                    .border(
                                        width = if (alarmPriority != null) 1.5.dp else 0.dp,
                                        color = zoneBorder,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .testTag("zone_chip_${zone.id.lowercase()}")
                                    .clickable { selectedZoneId = zone.id },
                                contentAlignment = Alignment.Center
                            ) {
                                ZoneBlueprintLabel(
                                    zone = zone,
                                    dotColor = dotColor,
                                    multilineTitle = placement.multilineTitle
                                )
                            }
                        }
                    }
                }
            }
        }

        // Chiller Plant Group (Exact match to screenshot)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AetherPalette.BlueIconCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AcUnit,
                            contentDescription = "Chiller Plant",
                            tint = AetherPalette.BlueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Chiller Plant",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                        color = AetherPalette.TextPrimary
                    )
                }

                if (q.isEmpty() || "ch-01 chiller".contains(q)) {
                    EquipmentStripRowCard(
                        drawableRes = R.drawable.ic_chiller_line,
                        assetId = snap.chiller.id,
                        assetSubtitle = snap.chiller.name,
                        metricText = "CHWS ${String.format(Locale.US, "%.1f", snap.chiller.chwsTempC)}°C",
                        state = snap.chiller.state,
                        testTag = "floorplan_asset_ch-01",
                        onClick = { onOpenEquipment(snap.chiller.id) }
                    )
                }

                if (q.isEmpty() || "chwp-01 pump".contains(q)) {
                    EquipmentStripRowCard(
                        drawableRes = R.drawable.ic_pump_line,
                        assetId = snap.primaryPump.id,
                        assetSubtitle = "Primary Pump",
                        metricText = "${snap.primaryPump.vfdPercent}% VFD",
                        state = snap.primaryPump.state,
                        testTag = "floorplan_asset_chwp-01",
                        onClick = { onOpenEquipment(snap.primaryPump.id) }
                    )
                }
            }
        }

        // Air Handling Group (Exact match to screenshot)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(AetherPalette.PurpleTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Air,
                            contentDescription = "Air Handling",
                            tint = AetherPalette.PurplePrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Air Handling",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                        color = AetherPalette.TextPrimary
                    )
                }

                if (q.isEmpty() || "ahu-01 main ahu air".contains(q)) {
                    EquipmentStripRowCard(
                        drawableRes = R.drawable.img_ahu_unit_1796830030857,
                        assetId = snap.mainAhu.id,
                        assetSubtitle = "Main AHU",
                        metricText = "Supply ${String.format(Locale.US, "%.1f", snap.mainAhu.supplyAirTempC)}°C",
                        state = snap.mainAhu.state,
                        testTag = "floorplan_asset_ahu-01",
                        onClick = { onOpenEquipment(snap.mainAhu.id) }
                    )
                }
            }
        }

        // Bottom Search Bar ("Search asset or zone") matching screenshot
        item {
            val searchShape = RoundedCornerShape(20.dp)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { value ->
                    searchQuery = value
                    val matchedZone = snap.zones.firstOrNull {
                        value.length >= 3 && (it.shortTitle.lowercase().contains(value.lowercase()) || it.code.lowercase().contains(value.lowercase()))
                    }
                    if (matchedZone != null && value.endsWith("\n")) {
                        selectedZoneId = matchedZone.id
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, searchShape, ambientColor = Color(0x12334168), spotColor = Color(0x14334168))
                    .testTag("floorplan_search_input"),
                placeholder = {
                    Text(
                        text = "Search asset or zone",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AetherPalette.TextMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search asset or zone",
                        tint = AetherPalette.TextSecondary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = AetherPalette.TextSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = searchShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AetherPalette.SurfaceCard,
                    unfocusedContainerColor = AetherPalette.SurfaceCard,
                    focusedBorderColor = AetherPalette.PurplePrimary,
                    unfocusedBorderColor = AetherPalette.HairlineSubtle,
                    focusedTextColor = AetherPalette.TextPrimary,
                    unfocusedTextColor = AetherPalette.TextPrimary
                )
            )
        }
    }

    if (selectedZone != null) {
        ZoneFaceplateBottomSheet(
            zone = selectedZone,
            onDismiss = { selectedZoneId = null },
            onInspectAhu = { onOpenEquipment("AHU-01") }
        )
    }
}

@Composable
private fun ZoneBlueprintLabel(
    zone: ClinicalZone,
    dotColor: Color,
    multilineTitle: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            val faultPriority = zone.activeAlarmPriority
            if (faultPriority != null) {
                IsaAlarmShapeBadge(priority = faultPriority, size = 15.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = if (multilineTitle) {
                    when (zone.id) {
                        "WEST_OPD" -> "WEST ·\nOPD / Ward"
                        "EAST_BMT" -> "EAST ·\nBMT Isolation"
                        else -> zone.code
                    }
                } else {
                    zone.code
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (multilineTitle) 8.5.sp else 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = AetherPalette.TextPrimary,
                textAlign = TextAlign.Start,
                maxLines = if (multilineTitle) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = "${String.format(Locale.US, "%.1f", zone.tempC)}°C · ${zone.rhPercent}% RH",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (multilineTitle) 8.sp else 8.8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = zone.activeAlarmPriority?.color() ?: AetherPalette.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
fun EquipmentStripRowCard(
    drawableRes: Int,
    assetId: String,
    assetSubtitle: String,
    metricText: String,
    state: EquipmentRunState,
    testTag: String,
    onClick: () -> Unit
) {
    AetherCard(
        modifier = Modifier.testTag(testTag),
        cornerRadius = 18.dp,
        contentPadding = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = assetSubtitle,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(44.dp)
                        .height(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = AetherPalette.TextPrimary)) {
                            append(assetId)
                        }
                        withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = AetherPalette.TextSecondary)) {
                            append(" · $assetSubtitle")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(AetherPalette.HairlineBorder)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = metricText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = AetherPalette.TextPrimary,
                maxLines = 1
            )

            Spacer(modifier = Modifier.width(8.dp))

            IsaStatusPill(state = state)
        }
    }
}
