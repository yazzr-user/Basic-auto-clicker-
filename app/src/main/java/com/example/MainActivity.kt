package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.permission.PermissionManager
import com.example.permission.SonicPermissionType
import com.example.service.SonicScreenCaptureService
import com.example.ui.SonicViewModel
import com.example.ui.screens.BasicClickerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PermissionsAndAppsScreen
import com.example.ui.screens.ProfilesAndCustomScreen
import com.example.ui.screens.SmartAutomationScreen
import com.example.ui.theme.SonicClickerTheme
import kotlinx.serialization.Serializable

@Serializable object DashboardRoute
@Serializable object BasicClickerRoute
@Serializable object SmartAutomationRoute
@Serializable object PermissionsAppsRoute
@Serializable object ProfilesCustomRoute

data class NavTabItem<T : Any>(
    val route: T,
    val label: String,
    val icon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: SonicViewModel = viewModel()
            val customization by viewModel.customization.collectAsStateWithLifecycle()

            SonicClickerTheme(customization = customization) {
                SonicMainShell(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun SonicMainShell(viewModel: SonicViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val allProfiles by viewModel.allProfiles.collectAsStateWithLifecycle()
    val clickPresets by viewModel.clickPresets.collectAsStateWithLifecycle()
    val swipePresets by viewModel.swipePresets.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val powerMode by viewModel.powerMode.collectAsStateWithLifecycle()
    val stopOnCriticalThermal by viewModel.stopOnCriticalThermal.collectAsStateWithLifecycle()
    val customization by viewModel.customization.collectAsStateWithLifecycle()
    val isFloatingVisible by viewModel.isFloatingVisible.collectAsStateWithLifecycle()
    val isProjectionActive by viewModel.isProjectionActive.collectAsStateWithLifecycle()
    val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val simulatorEstimates by viewModel.simulatorEstimates.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val dryRunResult by viewModel.dryRunMatchResult.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(context, SonicScreenCaptureService::class.java).apply {
                putExtra(SonicScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(SonicScreenCaptureService.EXTRA_DATA_INTENT, result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            viewModel.refreshPermissions()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val exportSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportToUri(it, exportAllBundle = false) } }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportToUri(it, exportAllBundle = true) } }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importFromUri(it) } }

    fun triggerMediaProjectionConsent() {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    fun handlePermissionAction(type: SonicPermissionType) {
        when (type) {
            SonicPermissionType.ACCESSIBILITY_SERVICE ->
                viewModel.openSystemIntent(PermissionManager.createAccessibilitySettingsIntent())
            SonicPermissionType.MEDIA_PROJECTION ->
                triggerMediaProjectionConsent()
            SonicPermissionType.OVERLAY ->
                viewModel.openSystemIntent(PermissionManager.createOverlaySettingsIntent(context))
            SonicPermissionType.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.openSystemIntent(PermissionManager.createNotificationSettingsIntent(context))
                }
            }
            SonicPermissionType.FOREGROUND_SERVICE ->
                viewModel.refreshPermissions()
            SonicPermissionType.BATTERY_OPTIMIZATION ->
                viewModel.openSystemIntent(PermissionManager.createBatteryOptimizationIntent(context))
            SonicPermissionType.PACKAGE_VISIBILITY -> {
                viewModel.loadInstalledApps()
                navController.navigate(PermissionsAppsRoute) {
                    launchSingleTop = true
                }
            }
            SonicPermissionType.STORAGE_SAF -> {
                navController.navigate(ProfilesCustomRoute) {
                    launchSingleTop = true
                }
            }
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem(DashboardRoute, "Dashboard", Icons.Default.Dashboard, "nav_dashboard"),
            NavTabItem(BasicClickerRoute, "Clicker", Icons.Default.TouchApp, "nav_clicker"),
            NavTabItem(SmartAutomationRoute, "Smart", Icons.Default.Route, "nav_smart"),
            NavTabItem(PermissionsAppsRoute, "Perms", Icons.Default.Security, "nav_perms"),
            NavTabItem(ProfilesCustomRoute, "Profiles", Icons.Default.Tune, "nav_profiles")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 600

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!isExpandedWidth) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = currentDest?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (isExpandedWidth) {
                NavigationRail {
                    tabs.forEach { tab ->
                        val selected = currentDest?.hasRoute(tab.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            activeProfile = activeProfile,
                            telemetry = telemetry,
                            powerMode = powerMode,
                            stopOnCriticalThermal = stopOnCriticalThermal,
                            isAccessibilityConnected = isAccessibilityConnected,
                            isProjectionActive = isProjectionActive,
                            isFloatingVisible = isFloatingVisible,
                            simulatorEstimates = simulatorEstimates,
                            onToggleGlobal = viewModel::setGlobalEnabled,
                            onToggleBasic = viewModel::toggleBasicClicker,
                            onToggleConditional = viewModel::toggleConditionalAutomation,
                            onToggleSwipe = viewModel::toggleSwipeSequencer,
                            onPauseResume = viewModel::togglePauseResume,
                            onEmergencyStop = viewModel::emergencyStop,
                            onResetCounters = viewModel::resetCounters,
                            onToggleFloating = viewModel::toggleFloatingPanel,
                            onPowerModeChange = viewModel::setPowerMode,
                            onStopOnCriticalThermalChange = viewModel::setStopOnCriticalThermal,
                            onTestModeChange = { tm ->
                                viewModel.updateConditionalConfig { it.copy(testModeOnly = tm) }
                            },
                            onRespondConfirmation = viewModel::respondPendingConfirmation,
                            onNavigateToPermissions = {
                                navController.navigate(PermissionsAppsRoute) { launchSingleTop = true }
                            }
                        )
                    }

                    composable<BasicClickerRoute> {
                        BasicClickerScreen(
                            basicClick = activeProfile.basicClick,
                            swipeConfig = activeProfile.swipeConfig,
                            telemetry = telemetry,
                            clickPresets = clickPresets,
                            swipePresets = swipePresets,
                            isFloatingVisible = isFloatingVisible,
                            onUpdateBasic = viewModel::updateBasicClick,
                            onUpdateSwipe = viewModel::updateSwipeConfig,
                            onAddClickPoint = viewModel::addClickPoint,
                            onMoveClickPoint = viewModel::moveClickPoint,
                            onDeleteClickPoint = viewModel::deleteClickPoint,
                            onAddSwipeSequence = viewModel::addSwipeSequence,
                            onDeleteSwipeSequence = viewModel::deleteSwipeSequence,
                            onSaveClickPreset = viewModel::saveClickPreset,
                            onApplyClickPreset = viewModel::applyClickPreset,
                            onDeleteClickPreset = viewModel::deleteClickPreset,
                            onSaveSwipePreset = viewModel::saveSwipePreset,
                            onApplySwipePreset = viewModel::applySwipePreset,
                            onDeleteSwipePreset = viewModel::deleteSwipePreset,
                            onToggleBasicRunning = viewModel::toggleBasicClicker,
                            onToggleSwipeRunning = viewModel::toggleSwipeSequencer,
                            onToggleFloating = viewModel::toggleFloatingPanel
                        )
                    }

                    composable<SmartAutomationRoute> {
                        SmartAutomationScreen(
                            config = activeProfile.conditionalConfig,
                            telemetry = telemetry,
                            isProjectionActive = isProjectionActive,
                            dryRunResult = dryRunResult,
                            onUpdateConfig = viewModel::updateConditionalConfig,
                            onToggleConditional = viewModel::toggleConditionalAutomation,
                            onAuthorizeMediaProjection = ::triggerMediaProjectionConsent,
                            onReleaseMediaProjection = viewModel::releaseProjection,
                            onRunDryTest = viewModel::runConditionDryTest
                        )
                    }

                    composable<PermissionsAppsRoute> {
                        PermissionsAndAppsScreen(
                            permissions = permissions,
                            installedApps = installedApps,
                            targetAppConfig = activeProfile.targetAppConfig,
                            allProfiles = allProfiles,
                            activeForegroundPkg = telemetry.activeForegroundPackage,
                            onRefreshPermissions = viewModel::refreshPermissions,
                            onPermissionAction = ::handlePermissionAction,
                            onUpdateTargetConfig = viewModel::updateTargetAppConfig,
                            onRefreshApps = viewModel::loadInstalledApps
                        )
                    }

                    composable<ProfilesCustomRoute> {
                        ProfilesAndCustomScreen(
                            activeProfile = activeProfile,
                            allProfiles = allProfiles,
                            customization = customization,
                            onCreateProfile = viewModel::createProfile,
                            onRenameProfile = viewModel::renameProfile,
                            onDuplicateProfile = viewModel::duplicateProfile,
                            onActivateProfile = viewModel::activateProfile,
                            onDeleteProfile = viewModel::deleteProfile,
                            onExportActiveProfile = {
                                exportSingleLauncher.launch("${activeProfile.name.replace(" ", "_")}.json")
                            },
                            onExportFullBackup = {
                                exportBackupLauncher.launch("sonic_clicker_backup.json")
                            },
                            onImportBackup = {
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            onUpdateCustomization = viewModel::updateCustomization
                        )
                    }
                }
            }
        }
    }
}
