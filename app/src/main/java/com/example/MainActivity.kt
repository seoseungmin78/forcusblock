package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.service.FocusDeviceAdminReceiver
import com.example.service.FocusQuickTileService
import com.example.service.FocusSettingsBackupManager
import com.example.ui.components.AppThemeSheet
import com.example.ui.components.BackupRestoreConfirmDialog
import com.example.ui.components.InstallPermissionRequiredDialog
import com.example.ui.components.PermissionSetupDialog
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.screens.AlarmEditorScreen
import com.example.ui.screens.EarphoneAlarmsScreen
import com.example.ui.screens.FocusHomeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.SchedulesScreen
import com.example.ui.screens.StrictModeScreen
import com.example.ui.screens.WebsitesScreen
import com.example.ui.i18n.ProvideAppLanguage
import com.example.ui.i18n.lStr
import com.example.ui.theme.FocusBlockTheme
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.resolveDarkTheme
import com.example.ui.viewmodel.FocusViewModel
import com.example.update.AppUpdateManager

const val ROUTE_FOCUS_HOME = "focus_home"
const val ROUTE_HOME = "home"
const val ROUTE_SCHEDULES = "schedules"
const val ROUTE_WEBSITES = "websites"
const val ROUTE_EARPHONE_ALARMS = "earphone_alarms"
const val ROUTE_ALARM_EDITOR = "alarm_editor/{alarmId}"
const val ROUTE_STRICT = "strict"
const val ROUTE_INSIGHTS = "insights"

private data class FocusNavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: FocusViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val prefs = uiState.appPreferences
            val isDark = resolveDarkTheme(prefs.parsedThemeMode)
            ProvideAppLanguage(language = prefs.parsedLanguage) {
                FocusBlockTheme(
                    darkTheme = isDark,
                    colorTheme = prefs.resolvedColorTheme(isDark),
                    focusHomeTheme = prefs.parsedFocusHomeTheme
                ) {
                    FocusBlockAppShell(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun FocusBlockAppShell(
    viewModel: FocusViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stopwatchState by viewModel.stopwatchState.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
    var themeSheetFocusHomeFirst by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemStatusAndUsage()
        viewModel.onAppForegroundedForUpdateCheck()
        if (!granted) {
            viewModel.showSnackbarMessage("알림 권한이 거부되어 새 버전 알림이 표시되지 않을 수 있습니다.")
        }
    }

    val isImportingWallpaper by viewModel.isImportingWallpaper.collectAsStateWithLifecycle()
    val wallpaperErrorMessage by viewModel.wallpaperErrorMessage.collectAsStateWithLifecycle()
    val pendingBackupImport by viewModel.pendingBackupImport.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onVpnConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onDeviceAdminActivationResult()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSettingsToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.prepareImportFromUri(uri)
        }
    }

    val homeWallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setHomeWallpaperImage(uri)
        }
    }

    // Refresh live Accessibility / UsageStats / Overlay / VPN status & check app update on foreground resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatusAndUsage()
                viewModel.refreshInstalledAppsInBackground()
                viewModel.onAppForegroundedForUpdateCheck()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val destinations = remember {
        listOf(
            FocusNavDestination(
                route = ROUTE_FOCUS_HOME,
                labelRes = R.string.nav_focus_home,
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_focus_home"
            ),
            FocusNavDestination(
                route = ROUTE_HOME,
                labelRes = R.string.nav_quick_block,
                selectedIcon = Icons.Rounded.Bolt,
                unselectedIcon = Icons.Outlined.Bolt,
                testTag = "nav_home"
            ),
            FocusNavDestination(
                route = ROUTE_SCHEDULES,
                labelRes = R.string.nav_schedules,
                selectedIcon = Icons.Rounded.Schedule,
                unselectedIcon = Icons.Outlined.Schedule,
                testTag = "nav_schedules"
            ),
            FocusNavDestination(
                route = ROUTE_INSIGHTS,
                labelRes = R.string.nav_insights,
                selectedIcon = Icons.Rounded.BarChart,
                unselectedIcon = Icons.Outlined.BarChart,
                testTag = "nav_insights"
            )
        )
    }

    val openAccessibilitySettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
        Unit
    }

    val openUsageAccessSettings = {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val openedDirect = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }.isSuccess
        if (!openedDirect) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
        Unit
    }

    val openOverlayPermissionSettings = {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val openedDirect = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }.isSuccess
        if (!openedDirect) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
        Unit
    }

    val openAppDetailsSettings = {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
        Unit
    }

    val openNetworkSettings = {
        val opened = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
        Unit
    }

    val openFocusLauncher = {
        runCatching {
            context.startActivity(
                Intent(context, FocusLauncherActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
        Unit
    }

    val openHomeAppSettings = {
        val opened = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_HOME_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
        Unit
    }

    val openExactAlarmSettings = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val opened = runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }.isSuccess
            if (!opened) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                    )
                }
            }
        }
        Unit
    }

    val toggleWebsiteGuardWithVpnConsent: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            val prepareIntent = runCatching { VpnService.prepare(context) }.getOrNull()
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.setWebsiteGuardEnabled(true)
            }
        } else {
            viewModel.setWebsiteGuardEnabled(false)
        }
    }

    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (uiState.showPermissionDialog) {
        PermissionSetupDialog(
            status = uiState.permissionStatus,
            onOpenUsageAccessSettings = openUsageAccessSettings,
            onOpenOverlayPermissionSettings = openOverlayPermissionSettings,
            onRequestNotificationPermission = requestNotifications,
            onOpenAccessibilitySettings = openAccessibilitySettings,
            onOpenAppDetailsSettings = openAppDetailsSettings,
            onTestOverlayNow = viewModel::runLiveOverlaySelfTest,
            onDismiss = viewModel::dismissPermissionDialog
        )
    }

    val openUnknownSourcesSettings = {
        val opened = runCatching {
            context.startActivity(AppUpdateManager.createUnknownSourcesSettingsIntent(context))
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
        Unit
    }

    if (appUpdateState.showInstallPermissionDialog) {
        InstallPermissionRequiredDialog(
            onOpenSettings = {
                viewModel.dismissInstallPermissionDialog()
                openUnknownSourcesSettings()
            },
            onDismiss = viewModel::dismissInstallPermissionDialog
        )
    }

    val pendingBackup = pendingBackupImport
    if (pendingBackup != null) {
        BackupRestoreConfirmDialog(
            summary = pendingBackup.summary,
            onConfirm = viewModel::confirmPendingBackupImport,
            onDismiss = viewModel::dismissPendingBackupImport
        )
    }

    val requestEnableDeviceAdmin = {
        runCatching {
            deviceAdminLauncher.launch(FocusDeviceAdminReceiver.createActivationIntent(context))
        }.onFailure {
            viewModel.showSnackbarMessage("기기 관리자 설정 화면을 열 수 없습니다.")
        }
        Unit
    }

    val exportBackupFile = {
        runCatching {
            exportBackupLauncher.launch(FocusSettingsBackupManager.buildSuggestedBackupFileName())
        }.onFailure {
            viewModel.showSnackbarMessage("백업 파일 저장 화면을 열 수 없습니다.")
        }
        Unit
    }

    val importBackupFile = {
        runCatching {
            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }.onFailure {
            viewModel.showSnackbarMessage("백업 파일 선택 화면을 열 수 없습니다.")
        }
        Unit
    }

    val launchUpdate = appUpdateState.availableUpdate
    if (appUpdateState.showUpdateAvailableDialog && launchUpdate != null && !appUpdateState.showInstallPermissionDialog) {
        UpdateAvailableDialog(
            currentVersionName = appUpdateState.currentVersionName,
            metadata = launchUpdate,
            onDownloadNow = viewModel::startAppUpdateDownload,
            onDismiss = viewModel::dismissUpdateAvailableDialog
        )
    }

    if (showThemeSheet) {
        AppThemeSheet(
            preferences = uiState.appPreferences,
            isImportingWallpaper = isImportingWallpaper,
            wallpaperErrorMessage = wallpaperErrorMessage,
            onSelectLanguage = viewModel::updateAppLanguage,
            onSelectThemeMode = viewModel::updateAppThemeMode,
            onSelectDarkColorTheme = viewModel::updateAppColorTheme,
            onSelectLightColorTheme = viewModel::updateLightAppColorTheme,
            onApplyColorThemeToBoth = viewModel::applyColorThemeToBothModes,
            onSetHomeBackgroundFollowAppTheme = viewModel::setHomeBackgroundFollowAppTheme,
            onSelectFocusHomeTheme = viewModel::updateFocusHomeTheme,
            onSelectHomeCustomColor = viewModel::updateHomeCustomColor,
            onLaunchPhotoPicker = {
                homeWallpaperPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onActivateSavedWallpaperImage = viewModel::activateSavedWallpaperImage,
            onClearHomeWallpaperImage = viewModel::clearHomeWallpaperImage,
            onUpdateHomeDimAlpha = viewModel::updateHomeBackgroundDimAlpha,
            onDismiss = { showThemeSheet = false },
            initialFocusOnHomeThemes = themeSheetFocusHomeFirst
        )
    }

    val showBottomChrome = currentRoute != ROUTE_ALARM_EDITOR
    val chrome = LocalFocusChromePalette.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomChrome && !useNavRail) {
                    Column {
                        HorizontalDivider(color = chrome.navBarTopBorder, thickness = 0.75.dp)
                        NavigationBar(
                            containerColor = chrome.navBarContainer,
                            tonalElevation = 0.dp
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route ||
                                    (dest.route == ROUTE_HOME && (currentRoute == ROUTE_STRICT || currentRoute == ROUTE_WEBSITES)) ||
                                    (dest.route == ROUTE_SCHEDULES && currentRoute == ROUTE_EARPHONE_ALARMS)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = lStr(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = lStr(dest.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = chrome.navSelectedIcon,
                                        selectedTextColor = chrome.navSelectedText,
                                        indicatorColor = chrome.navIndicator,
                                        unselectedIconColor = chrome.navUnselected,
                                        unselectedTextColor = chrome.navUnselected
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showBottomChrome && useNavRail) {
                    NavigationRail(
                        containerColor = chrome.navBarContainer
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route ||
                                (dest.route == ROUTE_HOME && (currentRoute == ROUTE_STRICT || currentRoute == ROUTE_WEBSITES)) ||
                                (dest.route == ROUTE_SCHEDULES && currentRoute == ROUTE_EARPHONE_ALARMS)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = lStr(dest.labelRes)
                                    )
                                },
                                label = { Text(lStr(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = chrome.navSelectedIcon,
                                    selectedTextColor = chrome.navSelectedText,
                                    indicatorColor = chrome.navIndicator,
                                    unselectedIconColor = chrome.navUnselected,
                                    unselectedTextColor = chrome.navUnselected
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_FOCUS_HOME) {
                            FocusHomeScreen(
                                uiState = uiState,
                                appsProvider = viewModel.appsProvider,
                                onOpenHomeThemeSheet = {
                                    themeSheetFocusHomeFirst = true
                                    showThemeSheet = true
                                },
                                onOpenQuickBlockTab = { navigateTo(ROUTE_HOME) },
                                onSaveFolder = viewModel::saveHomeFolder,
                                onDeleteFolder = viewModel::deleteHomeFolder,
                                onAutoOrganizeFolders = viewModel::autoOrganizeHomeFolders,
                                onToggleAutoCategorizeNewApps = viewModel::updateAutoCategorizeNewApps,
                                onActivateEmergencyPass = viewModel::activateEmergencyPass
                            )
                        }
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                uiState = uiState,
                                appsProvider = viewModel.appsProvider,
                                onUpdateQuickMode = viewModel::updateQuickBlockMode,
                                onUpdateQuickApps = viewModel::updateQuickBlockPackages,
                                onUpdateGlobalAllowlist = viewModel::updateGlobalAllowlist,
                                onStartQuickBlock = viewModel::startQuickBlock,
                                onStopQuickBlock = viewModel::stopQuickBlock,
                                onOpenAccessibilitySettings = openAccessibilitySettings,
                                onOpenUsageAccessSettings = openUsageAccessSettings,
                                onOpenOverlayPermissionSettings = openOverlayPermissionSettings,
                                onRequestNotificationPermission = requestNotifications,
                                onOpenPermissionDialog = viewModel::openPermissionDialog,
                                onRunOverlaySelfTest = viewModel::runLiveOverlaySelfTest,
                                onOpenFocusLauncher = openFocusLauncher,
                                onToggleHomeLauncherAlias = viewModel::setHomeLauncherAliasEnabled,
                                onOpenHomeAppSettings = openHomeAppSettings,
                                onOpenStrictMode = {
                                    navController.navigate(ROUTE_STRICT) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenWebsiteSettings = {
                                    navController.navigate(ROUTE_WEBSITES) {
                                        launchSingleTop = true
                                    }
                                },
                                onToggleWebsiteGuard = toggleWebsiteGuardWithVpnConsent,
                                onOpenThemeSheet = {
                                    themeSheetFocusHomeFirst = false
                                    showThemeSheet = true
                                },
                                onSelectLanguage = viewModel::updateAppLanguage,
                                onStartPomodoro = viewModel::startPomodoro,
                                onStopPomodoro = viewModel::stopPomodoro,
                                onSavePomodoroSchedule = viewModel::savePomodoroSchedule,
                                onTogglePomodoroSchedule = viewModel::togglePomodoroSchedule,
                                onDeletePomodoroSchedule = viewModel::deletePomodoroSchedule,
                                onActivateEmergencyPass = viewModel::activateEmergencyPass,
                                onUpdateEmergencyPassEligiblePackages = viewModel::updateEmergencyPassEligiblePackages,
                                onRequestAddQuickTile = {
                                    FocusQuickTileService.requestAddTileToShade(context) { msg ->
                                        viewModel.showSnackbarMessage(msg)
                                    }
                                }
                            )
                        }
                        composable(ROUTE_SCHEDULES) {
                            SchedulesScreen(
                                uiState = uiState,
                                appsProvider = viewModel.appsProvider,
                                onSaveProfile = viewModel::saveProfile,
                                onToggleProfile = viewModel::toggleProfileEnabled,
                                onDeleteProfile = viewModel::deleteProfile,
                                onAddAlarm = { navController.navigate("alarm_editor/-1") },
                                onEditAlarm = { alarm -> navController.navigate("alarm_editor/${alarm.id}") },
                                onToggleAlarm = viewModel::toggleEarphoneAlarm,
                                onDeleteAlarm = viewModel::deleteEarphoneAlarm,
                                onTestRingAlarm = viewModel::testRingEarphoneAlarm,
                                onOpenExactAlarmSettings = openExactAlarmSettings,
                                onOpenOverlayPermissionSettings = openOverlayPermissionSettings,
                                onSaveRoutine = viewModel::saveAppLaunchRoutine,
                                onToggleRoutine = viewModel::toggleAppLaunchRoutine,
                                onDeleteRoutine = viewModel::deleteAppLaunchRoutine,
                                onTestRunRoutine = viewModel::testRunAppLaunchRoutine,
                                onUpdateContextTriggers = viewModel::updateContextTriggerConfig,
                                stopwatchState = stopwatchState,
                                onStartTimer = viewModel::startEarphoneTimer,
                                onPauseTimer = viewModel::pauseEarphoneTimer,
                                onResumeTimer = viewModel::resumeEarphoneTimer,
                                onAddTimerTime = viewModel::addTimeToEarphoneTimer,
                                onResetTimer = viewModel::resetEarphoneTimer,
                                onUpdateTimerPrefs = viewModel::updateEarphoneTimerPrefs,
                                onTestRingTimer = viewModel::testRingEarphoneTimer,
                                onToggleStopwatch = viewModel::toggleStopwatch,
                                onRecordStopwatchLap = viewModel::recordStopwatchLap,
                                onResetStopwatch = viewModel::resetStopwatch
                            )
                        }
                        composable(ROUTE_WEBSITES) {
                            WebsitesScreen(
                                uiState = uiState,
                                onToggleWebsiteGuard = toggleWebsiteGuardWithVpnConsent,
                                onUpdateWebsiteGuardConfig = viewModel::updateWebsiteGuardConfig,
                                onAddWebsiteRule = viewModel::addWebsiteRule,
                                onApplyPresetBundle = viewModel::applyWebsitePresetBundle,
                                onAddTopWebsitesBatch = viewModel::addTopWebsitesBatch,
                                onClearAllWebsites = viewModel::clearAllBlockedWebsites,
                                onToggleWebsiteRule = viewModel::toggleWebsiteRule,
                                onDeleteWebsiteRule = viewModel::deleteWebsiteRule,
                                onOpenNetworkSettings = openNetworkSettings,
                                onOpenAccessibilitySettings = openAccessibilitySettings,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_EARPHONE_ALARMS) {
                            EarphoneAlarmsScreen(
                                uiState = uiState,
                                appsProvider = viewModel.appsProvider,
                                onAddAlarm = { navController.navigate("alarm_editor/-1") },
                                onEditAlarm = { alarm -> navController.navigate("alarm_editor/${alarm.id}") },
                                onToggleAlarm = viewModel::toggleEarphoneAlarm,
                                onDeleteAlarm = viewModel::deleteEarphoneAlarm,
                                onTestRingAlarm = viewModel::testRingEarphoneAlarm,
                                onOpenExactAlarmSettings = openExactAlarmSettings,
                                onOpenOverlayPermissionSettings = openOverlayPermissionSettings,
                                onSaveRoutine = viewModel::saveAppLaunchRoutine,
                                onToggleRoutine = viewModel::toggleAppLaunchRoutine,
                                onDeleteRoutine = viewModel::deleteAppLaunchRoutine,
                                onTestRunRoutine = viewModel::testRunAppLaunchRoutine,
                                stopwatchState = stopwatchState,
                                onStartTimer = viewModel::startEarphoneTimer,
                                onPauseTimer = viewModel::pauseEarphoneTimer,
                                onResumeTimer = viewModel::resumeEarphoneTimer,
                                onAddTimerTime = viewModel::addTimeToEarphoneTimer,
                                onResetTimer = viewModel::resetEarphoneTimer,
                                onUpdateTimerPrefs = viewModel::updateEarphoneTimerPrefs,
                                onTestRingTimer = viewModel::testRingEarphoneTimer,
                                onToggleStopwatch = viewModel::toggleStopwatch,
                                onRecordStopwatchLap = viewModel::recordStopwatchLap,
                                onResetStopwatch = viewModel::resetStopwatch
                            )
                        }
                        composable(
                            route = ROUTE_ALARM_EDITOR,
                            arguments = listOf(navArgument("alarmId") { type = NavType.LongType })
                        ) { entry ->
                            val alarmId = entry.arguments?.getLong("alarmId") ?: -1L
                            val existing = remember(alarmId, uiState.earphoneAlarms) {
                                if (alarmId > 0L) uiState.earphoneAlarms.firstOrNull { it.id == alarmId } else null
                            }
                            AlarmEditorScreen(
                                existingAlarm = existing,
                                onBack = { navController.popBackStack() },
                                onSave = { saved ->
                                    viewModel.saveEarphoneAlarm(saved)
                                    navController.popBackStack()
                                },
                                onDelete = if (existing != null) {
                                    { toDelete ->
                                        viewModel.deleteEarphoneAlarm(toDelete)
                                        navController.popBackStack()
                                    }
                                } else null
                            )
                        }
                        composable(ROUTE_STRICT) {
                            StrictModeScreen(
                                uiState = uiState,
                                appsProvider = viewModel.appsProvider,
                                onActivateStrictMode = viewModel::activateStrictMode,
                                onActivateEmergencyPass = viewModel::activateEmergencyPass,
                                onUpdateEmergencyPassEligiblePackages = viewModel::updateEmergencyPassEligiblePackages,
                                onRequestEnableDeviceAdmin = requestEnableDeviceAdmin,
                                onDeactivateDeviceAdmin = viewModel::deactivateDeviceAdmin,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_INSIGHTS) {
                            InsightsScreen(
                                uiState = uiState,
                                appsProvider = viewModel.appsProvider,
                                onRefreshUsage = viewModel::refreshSystemStatusAndUsage,
                                onOpenUsageAccessSettings = openUsageAccessSettings,
                                appUpdateState = appUpdateState,
                                onSaveUpdateMetadataUrl = viewModel::saveUpdateMetadataUrl,
                                onCheckAppUpdateNow = viewModel::checkForAppUpdateManually,
                                onStartAppUpdateDownload = viewModel::startAppUpdateDownload,
                                onInstallPendingApk = viewModel::installPendingVerifiedApk,
                                onRequestNotificationPermission = requestNotifications,
                                onOpenUnknownSourcesSettings = openUnknownSourcesSettings,
                                isBackupBusy = isBackupBusy,
                                onExportBackup = exportBackupFile,
                                onImportBackup = importBackupFile
                            )
                        }
                    }
                }
            }
        }
    }
}
