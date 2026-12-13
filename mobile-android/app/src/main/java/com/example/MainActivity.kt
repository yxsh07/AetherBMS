package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.AetherFloatingBottomBar
import com.example.ui.components.AetherTopAppBar
import com.example.ui.components.BottomNavTab
import com.example.ui.screens.alarms.AlarmsScreen
import com.example.ui.screens.auth.LoginScreen
import com.example.ui.screens.detail.EquipmentDetailScreen
import com.example.ui.screens.fieldops.FieldOpsScreen
import com.example.ui.screens.floorplan.FloorplanScreen
import com.example.ui.screens.overview.OverviewScreen
import com.example.ui.screens.plant.PlantScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.theme.AetherBmsTheme
import com.example.ui.theme.AetherPalette
import com.example.viewmodel.BmsViewModel

private const val ROUTE_EQUIPMENT_DETAIL = "equipment_detail/{assetId}"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            AetherBmsTheme {
                AetherBmsRootApp()
            }
        }
    }
}

@Composable
fun AetherBmsRootApp(
    viewModel: BmsViewModel = viewModel(factory = BmsViewModel.factory(LocalContext.current))
) {
    val appContext = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingFloorplanZoneId by remember { mutableStateOf<String?>(null) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isDetailRoute = currentRoute?.startsWith("equipment_detail/") == true
    val isSettingsRoute = currentRoute == ROUTE_SETTINGS

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    fun navigateToTab(tab: BottomNavTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openEquipmentDetail(assetId: String) {
        val validDetailIds = setOf("CH-01", "CHWP-01", "HP-01", "AHU-01")
        if (assetId in validDetailIds) {
            navController.navigate("equipment_detail/$assetId") {
                launchSingleTop = true
            }
        } else {
            val linkedZone = uiState.snapshot.terminalVavs.firstOrNull { it.id == assetId }?.zoneId
                ?: uiState.snapshot.zones.firstOrNull { it.id == assetId }?.id
            if (linkedZone != null) {
                pendingFloorplanZoneId = linkedZone
                navigateToTab(BottomNavTab.FLOORPLAN)
            } else {
                navigateToTab(BottomNavTab.PLANT)
            }
        }
    }

    fun openZoneOnFloorplan(zoneId: String) {
        pendingFloorplanZoneId = zoneId
        navigateToTab(BottomNavTab.FLOORPLAN)
    }

    fun openSettings() {
        navController.navigate(ROUTE_SETTINGS) {
            launchSingleTop = true
        }
    }

    val pendingOfflineCount = uiState.syncQueue.size

    if (!uiState.isAuthenticated) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = AetherPalette.Background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = AetherPalette.PillActiveDark,
                        contentColor = AetherPalette.PillActiveText,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        ) { innerPadding ->
            LoginScreen(
                initialConfig = uiState.backendConfig,
                isAuthenticating = uiState.isAuthenticating,
                loginError = uiState.loginError,
                onSignIn = viewModel::signInWithCredentials,
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = AetherPalette.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (!isDetailRoute && !isSettingsRoute) {
                AetherTopAppBar(
                    siteName = uiState.snapshot.siteName,
                    connectionMode = uiState.connectionMode,
                    queuedCommandCount = pendingOfflineCount,
                    activeRole = uiState.activeRole,
                    unackAlarmCount = uiState.snapshot.alarms.count { !it.isAcknowledged },
                    useLiveCloudServer = uiState.backendConfig.useLiveCloudServer,
                    freshnessState = uiState.freshnessState,
                    lastSuccessfulUpdateEpochMs = uiState.lastSuccessfulUpdateEpochMs,
                    onToggleConnectionMode = viewModel::toggleConnectionMode,
                    onSelectRole = viewModel::setRole,
                    onOpenAlarms = { navigateToTab(BottomNavTab.ALARMS) },
                    onOpenSettings = ::openSettings,
                    onSignOut = viewModel::signOut
                )
            }
        },
        bottomBar = {
            if (!isSettingsRoute) {
                AetherFloatingBottomBar(
                    currentRoute = if (isDetailRoute) BottomNavTab.FLOORPLAN.route else currentRoute,
                    unackAlarmCount = uiState.snapshot.alarms.count { !it.isAcknowledged },
                    queuedCommandCount = pendingOfflineCount,
                    onSelectTab = ::navigateToTab
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = AetherPalette.PillActiveDark,
                    contentColor = AetherPalette.PillActiveText,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = BottomNavTab.FLOORPLAN.route,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(BottomNavTab.OVERVIEW.route) {
                    OverviewScreen(
                        uiState = uiState,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onOpenEquipment = ::openEquipmentDetail,
                        onOpenZoneOnFloorplan = ::openZoneOnFloorplan,
                        onOpenAlarms = { navigateToTab(BottomNavTab.ALARMS) },
                        onTriggerFaultScenario = viewModel::triggerFaultScenario,
                        onSelectFloor = viewModel::selectFloor
                    )
                }

                composable(BottomNavTab.FLOORPLAN.route) {
                    FloorplanScreen(
                        uiState = uiState,
                        initialZoneId = pendingFloorplanZoneId,
                        onConsumeInitialZone = { pendingFloorplanZoneId = null },
                        onOpenEquipment = ::openEquipmentDetail,
                        onSelectFloor = viewModel::selectFloor
                    )
                }

                composable(BottomNavTab.PLANT.route) {
                    PlantScreen(
                        uiState = uiState,
                        onSelectFilter = viewModel::setPlantFilter,
                        onOpenEquipment = ::openEquipmentDetail,
                        onOpenZoneOnFloorplan = ::openZoneOnFloorplan,
                        onSelectFloor = viewModel::selectFloor
                    )
                }

                composable(BottomNavTab.ALARMS.route) {
                    AlarmsScreen(
                        uiState = uiState,
                        onTogglePriorityFilter = viewModel::setAlarmPriorityFilter,
                        onToggleRootCauseOnly = viewModel::setRootCauseOnly,
                        onAcknowledgeAlarm = viewModel::acknowledgeAlarm,
                        onCreateWorkOrderFromAlarm = viewModel::createWorkOrder,
                        onInspectAssetOrZone = ::openEquipmentDetail,
                        onTriggerFaultScenario = viewModel::triggerFaultScenario,
                        onAdvanceWorkOrder = viewModel::advanceWorkOrder,
                        onRefreshTrends = viewModel::refreshTrends,
                        onSelectFloor = viewModel::selectFloor
                    )
                }

                composable(BottomNavTab.FIELD_OPS.route) {
                    FieldOpsScreen(
                        uiState = uiState,
                        onToggleShiftAttendance = viewModel::toggleShiftAttendance,
                        onSelectWorkOrderFilter = viewModel::setWorkOrderFilter,
                        onCreateWorkOrder = viewModel::createWorkOrder,
                        onSubmitPmChecklist = viewModel::submitPmChecklist,
                        onFlushOfflineQueue = viewModel::flushOfflineQueue,
                        onToggleConnectionMode = viewModel::toggleConnectionMode,
                        onAdvanceWorkOrder = viewModel::advanceWorkOrder,
                        onClearAuditLog = viewModel::clearAuditLog,
                        onExportAuditCsv = { viewModel.exportAuditReport(appContext, "csv") },
                        onExportAuditXlsx = { viewModel.exportAuditReport(appContext, "xlsx") },
                        onInspectAsset = ::openEquipmentDetail
                    )
                }

                composable(
                    route = ROUTE_EQUIPMENT_DETAIL,
                    arguments = listOf(navArgument("assetId") { type = NavType.StringType })
                ) { entry ->
                    val assetId = entry.arguments?.getString("assetId") ?: "CH-01"
                    EquipmentDetailScreen(
                        assetId = assetId,
                        uiState = uiState,
                        onNavigateBack = { navController.popBackStack() },
                        onSelectRole = viewModel::setRole,
                        onCommitOverrideP8 = viewModel::confirmSafeOverrideP8,
                        onRelinquishP8 = viewModel::relinquishP8,
                        onAcknowledgeAlarm = viewModel::acknowledgeAlarm
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        config = uiState.backendConfig,
                        pendingSyncCount = pendingOfflineCount,
                        freshnessState = uiState.freshnessState,
                        webSocketState = uiState.webSocketState,
                        authStatusLabel = uiState.authStatusLabel,
                        lastSuccessfulUpdateEpochMs = uiState.lastSuccessfulUpdateEpochMs,
                        onNavigateBack = { navController.popBackStack() },
                        onSaveConfig = viewModel::updateBackendConfig,
                        onRetryConnection = viewModel::retryLiveConnection,
                        onSignOut = viewModel::signOut
                    )
                }
            }
        }
    }
}
