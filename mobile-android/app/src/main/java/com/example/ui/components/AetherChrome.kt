package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ConnectionMode
import com.example.domain.model.TelemetryFreshness
import com.example.domain.model.UserRole
import com.example.ui.theme.AetherPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    OVERVIEW("overview", "Overview", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_overview"),
    FLOORPLAN("floorplan", "Floorplan", Icons.Rounded.LocationOn, Icons.Outlined.LocationOn, "nav_tab_floorplan"),
    PLANT("plant", "Plant", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_plant"),
    ALARMS("alarms", "Alarms", Icons.Rounded.Notifications, Icons.Outlined.Notifications, "nav_tab_alarms"),
    FIELD_OPS("field_ops", "Field Ops", Icons.Rounded.Engineering, Icons.Outlined.Engineering, "nav_tab_field_ops")
}

/**
 * Exact Top App Bar matching the AetherBMS reference mockups:
 * Circular operator avatar (tappable to switch RBAC role) + "AetherBMS / Virtual Multispecialty Hospital"
 * on the left; elevated white "● LIVE · SIM" toggle pill + circular Notification Bell with red badge on the right.
 */
@Composable
fun AetherTopAppBar(
    siteName: String,
    connectionMode: ConnectionMode,
    queuedCommandCount: Int,
    activeRole: UserRole,
    unackAlarmCount: Int,
    useLiveCloudServer: Boolean = false,
    freshnessState: TelemetryFreshness = TelemetryFreshness.LIVE,
    lastSuccessfulUpdateEpochMs: Long? = null,
    onToggleConnectionMode: () -> Unit,
    onSelectRole: (UserRole) -> Unit,
    onOpenAlarms: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var roleMenuExpanded by remember { mutableStateOf(false) }
    val showStaleOrOffline = useLiveCloudServer &&
        (connectionMode == ConnectionMode.OFFLINE_QUEUE || freshnessState != TelemetryFreshness.LIVE)
    val lastSyncLabel = remember(lastSuccessfulUpdateEpochMs) {
        lastSuccessfulUpdateEpochMs?.let {
            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AetherPalette.Background)
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Avatar (RBAC Role Switcher trigger) + Brand & Site Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .testTag("role_switcher_chip")
                            .clip(CircleShape)
                            .border(2.dp, AetherPalette.SurfaceCard, CircleShape)
                            .clickable { roleMenuExpanded = true }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_operator_avatar_1796830031252),
                            contentDescription = "Operator avatar — tap to switch role (${activeRole.label})",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    // Tiny role badge dot at bottom-right of avatar
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(AetherPalette.SurfaceCard)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(
                                when (activeRole) {
                                    UserRole.MECHANIC -> AetherPalette.TextMuted
                                    UserRole.PLANT_ENGINEER -> AetherPalette.PurplePrimary
                                    UserRole.FACILITY_ADMIN -> AetherPalette.PillActiveDark
                                }
                            )
                    )

                    DropdownMenu(
                        expanded = roleMenuExpanded,
                        onDismissRequest = { roleMenuExpanded = false },
                        containerColor = AetherPalette.SurfaceCard,
                        border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                    ) {
                        UserRole.entries.forEach { role ->
                            DropdownMenuItem(
                                modifier = Modifier.testTag("role_option_${role.name.lowercase()}"),
                                text = {
                                    Column {
                                        Text(
                                            text = role.label + if (role == activeRole) " (Active)" else "",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (role == activeRole) AetherPalette.PurplePrimary else AetherPalette.TextPrimary
                                        )
                                        Text(
                                            text = when (role) {
                                                UserRole.MECHANIC -> "Controls locked · Routine Ack · WOs"
                                                UserRole.PLANT_ENGINEER -> "Safe P8 Control · P1 Ack · Overrides"
                                                UserRole.FACILITY_ADMIN -> "Full Plant Control · Audit Clear"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AetherPalette.TextSecondary
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectRole(role)
                                    roleMenuExpanded = false
                                }
                            )
                        }
                        if (onSignOut != null) {
                            androidx.compose.material3.HorizontalDivider(color = AetherPalette.HairlineSubtle)
                            DropdownMenuItem(
                                modifier = Modifier.testTag("top_bar_sign_out"),
                                text = {
                                    Text(
                                        text = "Sign out",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = AetherPalette.AlarmP1Text
                                    )
                                },
                                onClick = {
                                    roleMenuExpanded = false
                                    onSignOut()
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { roleMenuExpanded = true }
                ) {
                    Text(
                        text = "AetherBMS",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = AetherPalette.TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = if (showStaleOrOffline) {
                            "STALE/OFFLINE · Last: ${lastSyncLabel ?: "Cached"}"
                        } else {
                            "Virtual Multispecialty Hospital"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = if (showStaleOrOffline) AetherPalette.AlarmP2Text else AetherPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right: White LIVE · SIM / OFFLINE QUEUE Pill + Circular Bell Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isOffline = connectionMode == ConnectionMode.OFFLINE_QUEUE
                val pillShape = RoundedCornerShape(50)
                Surface(
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("connection_mode_toggle")
                        .clip(pillShape)
                        .clickable(onClick = onToggleConnectionMode),
                    shape = pillShape,
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isOffline || showStaleOrOffline) AetherPalette.AlarmP2High
                                    else AetherPalette.RunningGreen
                                )
                        )
                        Text(
                            text = when {
                                showStaleOrOffline && queuedCommandCount > 0 -> "STALE/OFFLINE ($queuedCommandCount)"
                                showStaleOrOffline -> "STALE/OFFLINE"
                                isOffline && queuedCommandCount > 0 -> "OFFLINE ($queuedCommandCount)"
                                isOffline -> "OFFLINE"
                                useLiveCloudServer -> "LIVE · CLOUD"
                                else -> connectionMode.badgeLabel
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = AetherPalette.TextPrimary,
                            maxLines = 1
                        )
                    }
                }

                // Compact Circular Settings Button next to Bell
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("top_bar_settings_button")
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings),
                    shape = CircleShape,
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Backend settings",
                            tint = if (useLiveCloudServer) AetherPalette.PurplePrimary else AetherPalette.TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Circular Notification Bell with Red Unread Dot
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("top_bar_bell_button")
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAlarms),
                    shape = CircleShape,
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = "Open alarms",
                            tint = AetherPalette.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (unackAlarmCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-8).dp, y = 8.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(AetherPalette.AlarmP1Critical)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Exact Floating White 5-Tab Pill Navigation Bar matching all three screenshots:
 * Pure white pill with soft drop shadow; the active tab transforms into a solid black
 * capsule (#0C101B) displaying icon + text horizontally, while inactive tabs stack icon above label.
 */
@Composable
fun AetherFloatingBottomBar(
    currentRoute: String?,
    unackAlarmCount: Int,
    queuedCommandCount: Int,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val barShape = RoundedCornerShape(34.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 4.dp,
                    shape = barShape,
                    ambientColor = Color(0x14111316),
                    spotColor = Color(0x16111316)
                ),
            shape = barShape,
            color = AetherPalette.SurfaceCard,
            border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val showBadge = (tab == BottomNavTab.ALARMS && unackAlarmCount > 0 && !selected) ||
                        (tab == BottomNavTab.FIELD_OPS && queuedCommandCount > 0 && !selected)

                    if (selected) {
                        // Solid black horizontal pill capsule matching the reference screenshots!
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag(tab.testTag)
                                .clip(RoundedCornerShape(24.dp))
                                .background(AetherPalette.PillActiveDark)
                                .clickable { onSelectTab(tab) }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.selectedIcon,
                                contentDescription = tab.label,
                                tint = AetherPalette.PillActiveText,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = AetherPalette.PillActiveText,
                                maxLines = 1
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag(tab.testTag)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSelectTab(tab) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box {
                                    Icon(
                                        imageVector = tab.unselectedIcon,
                                        contentDescription = tab.label,
                                        tint = AetherPalette.TextPrimary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    if (showBadge) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 2.dp, y = (-1).dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (tab == BottomNavTab.ALARMS) AetherPalette.AlarmP1Critical
                                                    else AetherPalette.AlarmP2High
                                                )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = AetherPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
