package com.example.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FocusBlockApp
import com.example.data.local.AppColorTheme
import com.example.data.local.AppLanguage
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.local.AppListMode
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.AppThemeMode
import com.example.data.local.BlockEventEntity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.local.EarphoneTimerStateEntity
import com.example.data.local.EmergencyPassEntity
import com.example.data.local.FocusHomeTheme
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.HomeBackgroundMode
import com.example.data.local.HomeFolderEntity
import com.example.data.local.PomodoroPhase
import com.example.data.local.PomodoroScheduleEntity
import com.example.data.local.PomodoroStateEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.StrictModeEntity
import com.example.data.local.WebsiteGuardConfigEntity
import com.example.data.local.WebsiteRuleType
import com.example.data.repository.AppUsageEntry
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.SystemPermissionStatus
import com.example.service.AppRoutineScheduler
import com.example.service.AudioDeviceMonitor
import com.example.service.AudioEnvironmentStatus
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.service.EarphoneAlarmRingingService
import com.example.service.EarphoneAlarmScheduler
import com.example.service.FocusBlockAccessibilityService
import com.example.service.FocusDeviceAdminReceiver
import com.example.service.FocusDnsVpnService
import com.example.service.FocusGuardForegroundService
import com.example.service.FocusQuickTileService
import com.example.service.FocusRuleEvaluator
import com.example.service.FocusSettingsBackupManager
import com.example.service.HomeWallpaperStorage
import com.example.service.PomodoroCycleEngine
import com.example.service.PomodoroScheduleScheduler
import com.example.service.PomodoroTransitionKind
import com.example.service.RankedWebsiteItem
import com.example.service.SettingsBackupSummary
import com.example.service.SmartAppCategorizer
import com.example.service.WebsitePresetBundle
import com.example.BuildConfig
import com.example.service.WebsiteRuleEvaluator
import com.example.update.AppUpdateCheckResult
import com.example.update.AppUpdateDownloadResult
import com.example.update.AppUpdateInstallResult
import com.example.update.AppUpdateManager
import com.example.update.AppUpdatePreferences
import com.example.update.AppUpdateUiState
import com.example.update.AppUpdateValidator
import com.example.widget.FocusStatusWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyBlockCount(
    val dayLabel: String,
    val count: Int,
    val isToday: Boolean
)

data class StopwatchLap(
    val lapNumber: Int,
    val splitMillis: Long,
    val totalMillis: Long
)

data class StopwatchUiState(
    val isRunning: Boolean = false,
    val elapsedMillis: Long = 0L,
    val laps: List<StopwatchLap> = emptyList()
)

data class PendingBackupImport(
    val jsonText: String,
    val summary: SettingsBackupSummary
)

data class FocusUiState(
    val nowMillis: Long = System.currentTimeMillis(),
    val permissionStatus: SystemPermissionStatus = SystemPermissionStatus(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = true,
    val quickBlock: QuickBlockStateEntity = QuickBlockStateEntity(),
    val globalAllowlist: GlobalAllowlistEntity = GlobalAllowlistEntity(),
    val strictMode: StrictModeEntity = StrictModeEntity(),
    val profiles: List<BlockProfileEntity> = emptyList(),
    val blockedWebsites: List<BlockedWebsiteEntity> = emptyList(),
    val websiteGuardConfig: WebsiteGuardConfigEntity = WebsiteGuardConfigEntity(),
    val earphoneAlarms: List<EarphoneAlarmEntity> = emptyList(),
    val appLaunchRoutines: List<AppLaunchRoutineEntity> = emptyList(),
    val earphoneTimer: EarphoneTimerStateEntity = EarphoneTimerStateEntity(),
    val appPreferences: AppPreferencesEntity = AppPreferencesEntity(),
    val homeFolders: List<HomeFolderEntity> = emptyList(),
    val pomodoro: PomodoroStateEntity = PomodoroStateEntity(),
    val pomodoroSchedules: List<PomodoroScheduleEntity> = emptyList(),
    val contextTriggers: ContextTriggerConfigEntity = ContextTriggerConfigEntity(),
    val emergencyPass: EmergencyPassEntity = EmergencyPassEntity(),
    val audioStatus: AudioEnvironmentStatus = AudioEnvironmentStatus(),
    val canScheduleExactAlarms: Boolean = true,
    val recentEvents: List<BlockEventEntity> = emptyList(),
    val weeklyBlockCounts: List<DailyBlockCount> = emptyList(),
    val todayUsageList: List<AppUsageEntry> = emptyList(),
    val isLoadingUsage: Boolean = false,
    val lastDetectedPackage: String? = null,
    val lastEngineSource: String? = null,
    val lastOverlayError: String? = null,
    val lastBlockedDomain: String? = null,
    val isHomeLauncherAliasEnabled: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val showPermissionDialog: Boolean = false,
    val snackbarMessage: String? = null
) {
    val isQuickBlockRunning: Boolean
        get() = quickBlock.isCurrentlyRunning(nowMillis)

    val quickBlockRemainingMillis: Long
        get() = if (isQuickBlockRunning) (quickBlock.endTimeMillis - nowMillis).coerceAtLeast(0L) else 0L

    val quickBlockProgress: Float
        get() = if (isQuickBlockRunning && quickBlock.totalDurationMillis > 0L) {
            (quickBlockRemainingMillis.toFloat() / quickBlock.totalDurationMillis.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isPomodoroRunning: Boolean
        get() = pomodoro.isCurrentlyRunning(nowMillis)

    val pomodoroRemainingMillis: Long
        get() = if (isPomodoroRunning) (pomodoro.phaseEndTimeMillis - nowMillis).coerceAtLeast(0L) else 0L

    val isStrictModeLocked: Boolean
        get() = strictMode.isCurrentlyLocked(nowMillis)

    val strictModeRemainingMillis: Long
        get() = if (isStrictModeLocked) (strictMode.endTimeMillis - nowMillis).coerceAtLeast(0L) else 0L

    val strictModeProgress: Float
        get() = if (isStrictModeLocked && strictMode.totalDurationMillis > 0L) {
            (strictModeRemainingMillis.toFloat() / strictMode.totalDurationMillis.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val todayBlockedAttempts: Int
        get() = weeklyBlockCounts.lastOrNull()?.count ?: 0

    val activeRulesCount: Int
        get() = (if (isQuickBlockRunning) 1 else 0) +
            (if (pomodoro.isBlockingNow(nowMillis)) 1 else 0) +
            profiles.count { FocusRuleEvaluator.isProfileCurrentlyActive(it, nowMillis) } +
            (if (websiteGuardConfig.isEnabled && blockedWebsites.any { it.isEnabled }) 1 else 0)

    val totalTodayScreenTimeMillis: Long
        get() = todayUsageList.sumOf { it.foregroundMillis }

    /**
     * Returns true when [pkg] is actively blocked right now by Pomodoro Focus, Quick Block,
     * or an active Schedule, excluding global always-allowed apps and any active Emergency Pass.
     */
    fun isPackageCurrentlyBlocked(pkg: String): Boolean {
        if (pkg in globalAllowlist.allowedPackages) return false
        if (emergencyPass.isPassActiveFor(pkg, nowMillis)) return false
        if (pomodoro.isBlockingNow(nowMillis) && FocusRuleEvaluator.isPackageTargetedByPomodoro(pkg, pomodoro)) {
            return true
        }
        if (isQuickBlockRunning && FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, quickBlock)) {
            return true
        }
        return profiles.any { profile ->
            FocusRuleEvaluator.isProfileCurrentlyActive(profile, nowMillis) &&
                FocusRuleEvaluator.isPackageTargetedByProfile(pkg, profile)
        }
    }
}

class FocusViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FocusBlockApp
    private val repository = app.repository
    val appsProvider = app.appsProvider
    private val usageStatsProvider = app.usageStatsProvider
    private val notificationHelper = app.notificationHelper

    private val nowTicker = MutableStateFlow(System.currentTimeMillis())
    private val permissionStatus = MutableStateFlow(usageStatsProvider.checkPermissionStatus())
    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isLoadingApps = MutableStateFlow(true)
    private val todayUsageList = MutableStateFlow<List<AppUsageEntry>>(emptyList())
    private val isLoadingUsage = MutableStateFlow(false)
    private val homeLauncherAliasEnabled = MutableStateFlow(readHomeLauncherAliasEnabled())
    private val deviceAdminActive = MutableStateFlow(FocusDeviceAdminReceiver.isDeviceAdminActive(app))
    private val canScheduleExactAlarms = MutableStateFlow(EarphoneAlarmScheduler.canScheduleExactAlarms(app))
    private val showPermissionDialog = MutableStateFlow(!usageStatsProvider.checkPermissionStatus().canBlockReliably)
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private val _isImportingWallpaper = MutableStateFlow(false)
    val isImportingWallpaper: StateFlow<Boolean> = _isImportingWallpaper.asStateFlow()
    private val _wallpaperErrorMessage = MutableStateFlow<String?>(null)
    val wallpaperErrorMessage: StateFlow<String?> = _wallpaperErrorMessage.asStateFlow()
    private val _pendingBackupImport = MutableStateFlow<PendingBackupImport?>(null)
    val pendingBackupImport: StateFlow<PendingBackupImport?> = _pendingBackupImport.asStateFlow()
    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val coreDataFlow = combine(
        repository.quickBlockState,
        repository.strictModeState,
        repository.profiles,
        repository.recentBlockEvents,
        repository.observeLastSevenDaysEvents()
    ) { quick, strict, profiles, recent, sevenDayEvents ->
        CoreDataBundle(quick, strict, profiles, recent, sevenDayEvents)
    }

    private val webDataFlow = combine(
        repository.globalAllowlist,
        repository.blockedWebsites,
        repository.websiteGuardConfig,
        FocusDnsVpnService.lastBlockedDomainFlow,
        homeLauncherAliasEnabled
    ) { globalAllow, websites, webConfig, lastDomain, homeAlias ->
        WebDataBundle(globalAllow, websites, webConfig, lastDomain, homeAlias)
    }

    private val alarmDataFlow = combine(
        repository.earphoneAlarms,
        AudioDeviceMonitor.observeStatus(app),
        canScheduleExactAlarms,
        isLoadingApps,
        repository.appPreferences
    ) { alarms, audio, exactPerm, loadingApps, prefs ->
        AlarmDataBundle(alarms, audio, exactPerm, loadingApps, prefs)
    }

    private val systemDataFlow = combine(
        nowTicker,
        permissionStatus,
        installedApps,
        todayUsageList,
        snackbarMessage
    ) { now, perms, apps, usage, snack ->
        SystemDataBundle(now, perms, apps, usage, snack)
    }

    private val diagnosticFlow = combine(
        isLoadingUsage,
        app.enforcementEngine.lastDetectedPackageFlow,
        app.enforcementEngine.lastEngineSourceFlow,
        app.enforcementEngine.overlayManager.lastErrorFlow,
        showPermissionDialog
    ) { loadingUsage, lastPkg, lastSource, lastErr, showDialog ->
        DiagnosticBundle(loadingUsage, lastPkg, lastSource, lastErr, showDialog)
    }

    private val mergedBaseFlow = combine(
        coreDataFlow,
        webDataFlow,
        systemDataFlow,
        alarmDataFlow,
        diagnosticFlow
    ) { core, web, sys, alarmBundle, diag ->
        FocusUiState(
            nowMillis = sys.nowMillis,
            permissionStatus = sys.permissionStatus,
            installedApps = sys.installedApps,
            isLoadingApps = alarmBundle.isLoadingApps,
            quickBlock = core.quick,
            globalAllowlist = web.globalAllowlist,
            strictMode = core.strict,
            profiles = core.profiles,
            blockedWebsites = web.blockedWebsites,
            websiteGuardConfig = web.websiteGuardConfig,
            earphoneAlarms = alarmBundle.alarms,
            appPreferences = alarmBundle.appPreferences,
            audioStatus = alarmBundle.audioStatus,
            canScheduleExactAlarms = alarmBundle.canScheduleExactAlarms,
            recentEvents = core.recentEvents,
            weeklyBlockCounts = buildWeeklyCounts(core.sevenDayEvents, sys.nowMillis),
            todayUsageList = sys.todayUsageList,
            isLoadingUsage = diag.isLoadingUsage,
            lastDetectedPackage = diag.lastDetectedPackage,
            lastEngineSource = diag.lastEngineSource,
            lastOverlayError = diag.lastOverlayError,
            lastBlockedDomain = web.lastBlockedDomain,
            isHomeLauncherAliasEnabled = web.homeLauncherAliasEnabled,
            showPermissionDialog = diag.showPermissionDialog,
            snackbarMessage = sys.snackbarMessage
        )
    }

    private val _stopwatchState = MutableStateFlow(StopwatchUiState())
    val stopwatchState: StateFlow<StopwatchUiState> = _stopwatchState.asStateFlow()
    private var clockTickerJob: Job? = null
    private var stopwatchJob: Job? = null
    private var stopwatchBaseElapsedMs: Long = 0L
    private var stopwatchStartedAtRealtimeMs: Long = 0L

    private val updatePrefs = AppUpdatePreferences(app)
    private val _appUpdateState = MutableStateFlow(
        AppUpdateUiState(
            metadataUrl = updatePrefs.metadataUrl,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            isDownloading = AppUpdateManager.isDownloadCurrentlyActive(app),
            pendingVerifiedApkPath = updatePrefs.pendingVerifiedApkPath.ifBlank { null },
            canInstallPackages = AppUpdateManager.canInstallPackages(app),
            hasNotificationPermission = AppUpdateManager.hasNotificationPermission(app)
        )
    )
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()
    private var updateCheckJob: Job? = null

    private val extrasFlow = combine(
        repository.homeFolders,
        repository.pomodoroState,
        repository.contextTriggerConfig,
        repository.emergencyPassState,
        repository.earphoneTimerState
    ) { folders, pomodoro, triggers, emergencyPass, earphoneTimer ->
        ExtrasBundle(folders, pomodoro, triggers, emergencyPass, earphoneTimer)
    }

    val uiState: StateFlow<FocusUiState> = combine(
        mergedBaseFlow,
        extrasFlow,
        repository.appLaunchRoutines,
        deviceAdminActive,
        repository.pomodoroSchedules
    ) { base, extras, routines, isAdminActive, pomSchedules ->
        base.copy(
            homeFolders = extras.homeFolders,
            pomodoro = extras.pomodoro,
            pomodoroSchedules = pomSchedules,
            contextTriggers = extras.contextTriggers,
            emergencyPass = extras.emergencyPass,
            earphoneTimer = extras.earphoneTimer,
            appLaunchRoutines = routines,
            isDeviceAdminActive = isAdminActive
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FocusUiState()
    )

    init {
        startClockTicker()
        observeEngineStates()
        observeAppUpdateEvents()
        seedEssentialAllowlistIfNeeded()
        loadInstalledApps()
        refreshSystemStatusAndUsage()
        syncGuardServiceState()
    }

    private fun observeAppUpdateEvents() {
        viewModelScope.launch {
            AppUpdateManager.events.collect { evt ->
                val cur = _appUpdateState.value
                _appUpdateState.value = cur.copy(
                    isDownloading = evt.isDownloading,
                    pendingVerifiedApkPath = evt.pendingVerifiedApkPath
                        ?: updatePrefs.pendingVerifiedApkPath.ifBlank { null },
                    canInstallPackages = AppUpdateManager.canInstallPackages(app),
                    hasNotificationPermission = AppUpdateManager.hasNotificationPermission(app),
                    showInstallPermissionDialog = evt.requiresInstallPermission || cur.showInstallPermissionDialog,
                    statusMessage = evt.message ?: cur.statusMessage
                )
                if (!evt.message.isNullOrBlank()) {
                    snackbarMessage.value = evt.message
                }
            }
        }
    }

    private fun observeEngineStates() {
        viewModelScope.launch {
            combine(
                FocusBlockAccessibilityService.isConnectedFlow,
                FocusGuardForegroundService.isRunningFlow,
                FocusDnsVpnService.isRunningFlow
            ) { accConnected, guardRunning, dnsVpnRunning ->
                Triple(accConnected, guardRunning, dnsVpnRunning)
            }.collect { (accConnected, guardRunning, dnsVpnRunning) ->
                permissionStatus.value = usageStatsProvider.checkPermissionStatus(
                    isServiceConnected = accConnected,
                    isGuardRunning = guardRunning,
                    isDnsVpnRunning = dnsVpnRunning
                )
            }
        }
    }

    private fun seedEssentialAllowlistIfNeeded() {
        viewModelScope.launch {
            val essentials = appsProvider.resolveDefaultEssentialPackages()
            repository.seedGlobalAllowlistDefaultsIfNeeded(essentials)
        }
    }

    private fun wakeClockTicker() {
        nowTicker.value = System.currentTimeMillis()
        startClockTicker()
    }

    private fun startClockTicker() {
        clockTickerJob?.cancel()
        clockTickerJob = viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                nowTicker.value = now
                val quick = repository.getQuickBlockStateSnapshot()
                val strict = repository.getStrictModeStateSnapshot()
                val pomodoro = repository.getPomodoroStateSnapshot()
                val emergencyPass = repository.getEmergencyPassStateSnapshot()

                if (pomodoro.isActive) {
                    val step = PomodoroCycleEngine.evaluateStep(pomodoro, now)
                    if (step.transition != PomodoroTransitionKind.NONE) {
                        repository.savePomodoroState(step.nextState)
                        when (step.transition) {
                            PomodoroTransitionKind.ENTERED_BREAK -> {
                                PomodoroScheduleScheduler.schedulePhaseTransition(app, step.nextState.phaseEndTimeMillis)
                                if (!quick.isCurrentlyRunning(now)) {
                                    notificationHelper.cancelQuickBlockNotification()
                                }
                                syncGuardServiceState()
                                FocusStatusWidgetProvider.requestUpdate(app)
                                FocusQuickTileService.requestTileRefresh(app)
                                val doneCycleText = PomodoroCycleEngine.formatCycleProgress(
                                    pomodoro.currentCycle,
                                    pomodoro.totalCycles,
                                    isEnglish = false
                                )
                                snackbarMessage.value =
                                    "집중 $doneCycleText 완료! ${pomodoro.breakMinutes}분 휴식 시작"
                            }

                            PomodoroTransitionKind.ENTERED_NEXT_FOCUS -> {
                                PomodoroScheduleScheduler.schedulePhaseTransition(app, step.nextState.phaseEndTimeMillis)
                                val durationMs = step.shouldStartQuickBlockForMillis
                                    ?: (step.nextState.focusMinutes * 60_000L)
                                val status = usageStatsProvider.checkPermissionStatus()
                                if (status.usageAccessGranted) {
                                    FocusGuardForegroundService.start(app)
                                }
                                val endStr = SimpleDateFormat("HH:mm", Locale.KOREA)
                                    .format(Date(now + durationMs))
                                val ruleLabel = step.nextState.displayRuleName(isEnglish = false)
                                val nextCycleText = PomodoroCycleEngine.formatCycleProgress(
                                    step.nextState.currentCycle,
                                    step.nextState.totalCycles,
                                    isEnglish = false
                                )
                                notificationHelper.showQuickBlockActive(
                                    step.nextState.rulePackages.size,
                                    step.nextState.parsedRuleListMode,
                                    "$endStr (뽀모도로 · $ruleLabel $nextCycleText)"
                                )
                                FocusStatusWidgetProvider.requestUpdate(app)
                                FocusQuickTileService.requestTileRefresh(app)
                                snackbarMessage.value =
                                    "휴식 종료! '$ruleLabel' $nextCycleText 집중을 시작합니다."
                            }

                            PomodoroTransitionKind.COMPLETED_ALL_CYCLES -> {
                                PomodoroScheduleScheduler.cancelPhaseTransition(app)
                                if (!quick.isCurrentlyRunning(now)) {
                                    notificationHelper.cancelQuickBlockNotification()
                                }
                                syncGuardServiceState()
                                FocusStatusWidgetProvider.requestUpdate(app)
                                FocusQuickTileService.requestTileRefresh(app)
                                snackbarMessage.value =
                                    "뽀모도로 ${pomodoro.totalCycles}세트를 모두 완료했습니다!"
                            }

                            PomodoroTransitionKind.NONE -> Unit
                        }
                    }
                } else if (repository.expireQuickBlockIfNeeded(now)) {
                    notificationHelper.cancelQuickBlockNotification()
                    syncGuardServiceState()
                    FocusStatusWidgetProvider.requestUpdate(app)
                    FocusQuickTileService.requestTileRefresh(app)
                }

                repository.expireStrictModeIfNeeded(now)

                // Safety net: if Earphone Timer reached 0 while app is open and AlarmManager hasn't fired yet
                val timer = repository.getEarphoneTimerStateSnapshot()
                if (timer.isRunning && !timer.isPaused && timer.endTimeMillis > 0L && now >= timer.endTimeMillis + 1500L) {
                    if (EarphoneAlarmRingingService.activeAlarmStateFlow.value == null) {
                        EarphoneAlarmRingingService.startTimerRinging(app)
                    }
                }

                // Battery optimization: tick every 1s ONLY while a countdown timer is running;
                // otherwise tick every 15s to avoid unnecessary Compose recompositions & CPU wakeups.
                val hasCountdownRunning = quick.isCurrentlyRunning(now) ||
                    strict.isCurrentlyLocked(now) ||
                    pomodoro.isActive ||
                    emergencyPass.isAnyPassActive(now) ||
                    timer.isCurrentlyRunning(now)
                delay(if (hasCountdownRunning) 1000L else 15_000L)
            }
        }
    }

    private fun syncGuardServiceState() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val quick = repository.getQuickBlockStateSnapshot()
            val pomodoro = repository.getPomodoroStateSnapshot()
            val enabledProfiles = repository.getEnabledProfiles()
            val webConfig = repository.getWebsiteGuardConfigSnapshot()
            val hasAnyActiveAppRule = quick.isCurrentlyRunning(now) ||
                pomodoro.isBlockingNow(now) ||
                enabledProfiles.isNotEmpty() ||
                (webConfig.isEnabled && webConfig.blockBypassApps)
            val status = usageStatsProvider.checkPermissionStatus()
            if (hasAnyActiveAppRule && status.usageAccessGranted) {
                FocusGuardForegroundService.start(app)
            } else if (!hasAnyActiveAppRule) {
                FocusGuardForegroundService.stop(app)
            }

            if (webConfig.isEnabled && VpnService.prepare(app) == null) {
                if (!FocusDnsVpnService.isRunningFlow.value) {
                    FocusDnsVpnService.start(app)
                }
            } else if (!webConfig.isEnabled && FocusDnsVpnService.isRunningFlow.value) {
                FocusDnsVpnService.stop(app)
            }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            isLoadingApps.value = true
            val fresh = appsProvider.loadLaunchableApps()
            installedApps.value = fresh
            isLoadingApps.value = false
            autoCategorizeNewlyInstalledAppsIfEnabled(fresh)
        }
    }

    fun refreshInstalledAppsInBackground() {
        viewModelScope.launch {
            val fresh = appsProvider.loadLaunchableApps()
            installedApps.value = fresh
            isLoadingApps.value = false
            autoCategorizeNewlyInstalledAppsIfEnabled(fresh)
        }
    }

    private suspend fun autoCategorizeNewlyInstalledAppsIfEnabled(freshApps: List<InstalledAppInfo>) {
        if (freshApps.isEmpty()) return
        val prefs = repository.getAppPreferencesSnapshot()
        if (!prefs.autoCategorizeNewApps) return

        val currentPkgs = freshApps.map { it.packageName }.toSet()
        val knownPkgs = prefs.knownCategorizedPackages
        if (knownPkgs.isEmpty()) {
            repository.saveAppPreferences(
                prefs.copy(knownCategorizedPackagesCsv = currentPkgs.sorted().joinToString(","))
            )
            return
        }

        val existingFolders = repository.getAllHomeFolders()
        val alreadyFolderized = existingFolders.flatMap { it.packageList }.toSet()
        val newlyInstalledApps = freshApps.filter {
            it.packageName !in knownPkgs && it.packageName !in alreadyFolderized
        }

        if (newlyInstalledApps.isNotEmpty()) {
            val suggestions = SmartAppCategorizer.suggestFolders(
                apps = newlyInstalledApps,
                existingFolders = existingFolders,
                includeAllApps = false
            )
            val existingByName = existingFolders.associateBy { it.name }.toMutableMap()
            var nextSort = (existingFolders.maxOfOrNull { it.sortOrder } ?: -1) + 1
            for (suggestion in suggestions) {
                val newPkgs = suggestion.apps.map { it.packageName }
                val existing = existingByName[suggestion.name]
                if (existing != null) {
                    val merged = (existing.packageList + newPkgs).distinct()
                    val updated = existing.copy(packageNamesCsv = merged.joinToString(","))
                    repository.upsertHomeFolder(updated)
                    existingByName[suggestion.name] = updated
                } else {
                    val created = HomeFolderEntity(
                        name = suggestion.name,
                        packageNamesCsv = newPkgs.joinToString(","),
                        colorHex = suggestion.colorHex,
                        sortOrder = nextSort++
                    )
                    repository.upsertHomeFolder(created)
                    existingByName[suggestion.name] = created
                }
            }
            snackbarMessage.value =
                "새로 설치된 앱 ${newlyInstalledApps.size}개를 분야별 폴더에 자동 분류했습니다."
        }

        if (currentPkgs != knownPkgs) {
            repository.saveAppPreferences(
                prefs.copy(knownCategorizedPackagesCsv = currentPkgs.sorted().joinToString(","))
            )
        }
    }

    fun refreshSystemStatusAndUsage() {
        val status = usageStatsProvider.checkPermissionStatus()
        permissionStatus.value = status
        canScheduleExactAlarms.value = EarphoneAlarmScheduler.canScheduleExactAlarms(app)
        deviceAdminActive.value = FocusDeviceAdminReceiver.isDeviceAdminActive(app)
        syncGuardServiceState()
        if (status.usageAccessGranted) {
            viewModelScope.launch {
                isLoadingUsage.value = true
                todayUsageList.value = usageStatsProvider.getTodayAppUsageList()
                isLoadingUsage.value = false
            }
        } else {
            todayUsageList.value = emptyList()
        }
    }

    fun openPermissionDialog() {
        permissionStatus.value = usageStatsProvider.checkPermissionStatus()
        showPermissionDialog.value = true
    }

    fun dismissPermissionDialog() {
        showPermissionDialog.value = false
    }

    fun runLiveOverlaySelfTest() {
        val status = usageStatsProvider.checkPermissionStatus()
        permissionStatus.value = status
        if (!status.overlayGranted && !status.accessibilityServiceConnected) {
            showPermissionDialog.value = true
            snackbarMessage.value = "차단막을 띄우려면 먼저 '다른 앱 위에 표시' 권한을 허용해 주세요."
            return
        }
        val shown = app.enforcementEngine.triggerLiveOverlaySelfTest()
        if (!shown) {
            showPermissionDialog.value = true
            snackbarMessage.value = "오버레이 표시 권한이 필요합니다. 권한 설정에서 허용해 주세요."
        }
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    fun updateQuickBlockMode(mode: AppListMode) {
        val state = uiState.value
        if (state.isQuickBlockRunning && state.isStrictModeLocked && state.strictMode.lockQuickBlock) {
            snackbarMessage.value = "엄격 모드 실행 중에는 빠른 차단 모드를 변경할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.saveQuickBlockListMode(mode)
            FocusStatusWidgetProvider.requestUpdate(app)
        }
    }

    fun updateQuickBlockPackages(packages: Set<String>) {
        val state = uiState.value
        if (state.isQuickBlockRunning && state.isStrictModeLocked && state.strictMode.lockQuickBlock) {
            snackbarMessage.value = "엄격 모드 실행 중에는 빠른 차단 대상 앱을 변경할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.saveQuickBlockPackages(packages)
            FocusStatusWidgetProvider.requestUpdate(app)
        }
    }

    fun updateGlobalAllowlist(packages: Set<String>) {
        val state = uiState.value
        if (state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금이 끝날 때까지 공통 항상 허용 목록을 편집할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.saveGlobalAllowlist(packages)
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = "공통 항상 허용 앱 ${packages.size}개를 저장했습니다."
        }
    }

    fun startQuickBlock(durationMinutes: Int) {
        val status = usageStatsProvider.checkPermissionStatus()
        permissionStatus.value = status
        if (!status.canBlockReliably) {
            showPermissionDialog.value = true
            snackbarMessage.value = "차단을 시작하려면 먼저 필수 권한(사용 정보 접근 · 다른 앱 위에 표시)을 허용해 주세요."
            return
        }

        val state = uiState.value
        val mode = state.quickBlock.parsedListMode
        val packages = state.quickBlock.selectedPackages
        if (mode == AppListMode.BLOCKLIST && packages.isEmpty()) {
            snackbarMessage.value = "먼저 차단할 앱을 1개 이상 선택해 주세요."
            return
        }
        val durationMs = durationMinutes.coerceAtLeast(1) * 60_000L
        viewModelScope.launch {
            repository.startQuickBlock(durationMs, packages, mode)
            wakeClockTicker()
            if (status.usageAccessGranted) {
                FocusGuardForegroundService.start(app)
            }
            FocusStatusWidgetProvider.requestUpdate(app)
            FocusQuickTileService.requestTileRefresh(app)
            val endStr = SimpleDateFormat("HH:mm", Locale.KOREA)
                .format(Date(System.currentTimeMillis() + durationMs))
            notificationHelper.showQuickBlockActive(packages.size, mode, endStr)
            snackbarMessage.value = if (mode == AppListMode.ALLOWLIST) {
                "${durationMinutes}분 허용 목록 집중 차단을 시작했습니다."
            } else {
                "${durationMinutes}분 빠른 차단을 시작했습니다."
            }
        }
    }

    fun stopQuickBlock() {
        val state = uiState.value
        if (state.isStrictModeLocked && state.strictMode.lockQuickBlock) {
            snackbarMessage.value = "엄격 모드가 활성화되어 빠른 차단을 중도 종료할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.stopQuickBlock()
            if (state.pomodoro.isActive) {
                repository.savePomodoroState(state.pomodoro.copy(isActive = false, phaseEndTimeMillis = 0L))
            }
            notificationHelper.cancelQuickBlockNotification()
            syncGuardServiceState()
            FocusStatusWidgetProvider.requestUpdate(app)
            FocusQuickTileService.requestTileRefresh(app)
            snackbarMessage.value = "빠른 차단을 종료했습니다."
        }
    }

    fun saveProfile(profile: BlockProfileEntity) {
        val state = uiState.value
        if (profile.id != 0L && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            val existing = state.profiles.firstOrNull { it.id == profile.id }
            if (existing?.isEnabled == true) {
                snackbarMessage.value = "엄격 모드 실행 중에는 활성화된 차단 규칙을 수정할 수 없어요."
                return
            }
        }
        viewModelScope.launch {
            repository.upsertProfile(profile)
            FocusStatusWidgetProvider.requestUpdate(app)
            val status = usageStatsProvider.checkPermissionStatus()
            permissionStatus.value = status
            if (profile.isEnabled && !status.canBlockReliably) {
                showPermissionDialog.value = true
                snackbarMessage.value = "'${profile.name}' 규칙을 저장했습니다. 차단을 작동시키려면 권한을 허용해 주세요."
            } else {
                syncGuardServiceState()
                snackbarMessage.value = "'${profile.name}' 규칙을 저장했습니다."
            }
        }
    }

    fun toggleProfileEnabled(profile: BlockProfileEntity, enabled: Boolean) {
        val state = uiState.value
        if (!enabled && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금이 끝날 때까지 활성 규칙을 끌 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.setProfileEnabled(profile.id, enabled)
            FocusStatusWidgetProvider.requestUpdate(app)
            val status = usageStatsProvider.checkPermissionStatus()
            permissionStatus.value = status
            if (enabled && !status.canBlockReliably) {
                showPermissionDialog.value = true
                snackbarMessage.value = "규칙이 켜졌습니다. 실제 차단을 위해 권한을 허용해 주세요."
            } else {
                syncGuardServiceState()
            }
        }
    }

    fun deleteProfile(profile: BlockProfileEntity) {
        val state = uiState.value
        if (profile.isEnabled && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 실행 중에는 활성 규칙을 삭제할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.deleteProfile(profile.id)
            syncGuardServiceState()
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = "'${profile.name}' 규칙을 삭제했습니다."
        }
    }

    // ---- Website Blocking & Anti-Bypass Actions ----

    fun setWebsiteGuardEnabled(enabled: Boolean) {
        val state = uiState.value
        if (!enabled && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금이 끝날 때까지 웹사이트 차단을 끌 수 없어요."
            return
        }
        viewModelScope.launch {
            val updated = state.websiteGuardConfig.copy(isEnabled = enabled)
            repository.saveWebsiteGuardConfig(updated)
            if (enabled) {
                if (VpnService.prepare(app) == null) {
                    FocusDnsVpnService.start(app)
                    snackbarMessage.value = "로컬 DNS 웹 차단 방화벽이 켜졌습니다."
                }
                syncGuardServiceState()
            } else {
                FocusDnsVpnService.stop(app)
                syncGuardServiceState()
                snackbarMessage.value = "웹사이트 차단을 껐습니다."
            }
            FocusStatusWidgetProvider.requestUpdate(app)
        }
    }

    fun onVpnConsentResult(granted: Boolean) {
        if (granted) {
            viewModelScope.launch {
                val updated = uiState.value.websiteGuardConfig.copy(isEnabled = true)
                repository.saveWebsiteGuardConfig(updated)
                FocusDnsVpnService.start(app)
                syncGuardServiceState()
                FocusStatusWidgetProvider.requestUpdate(app)
                snackbarMessage.value = "로컬 DNS 웹 차단 방화벽이 시작되었습니다."
            }
        } else {
            viewModelScope.launch {
                val updated = uiState.value.websiteGuardConfig.copy(isEnabled = false)
                repository.saveWebsiteGuardConfig(updated)
                snackbarMessage.value = "로컬 VPN 권한이 거부되어 웹사이트 DNS 방화벽을 켜지 못했습니다."
            }
        }
        permissionStatus.value = usageStatsProvider.checkPermissionStatus()
    }

    fun updateWebsiteGuardConfig(config: WebsiteGuardConfigEntity) {
        val state = uiState.value
        if (state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 우회 보호 설정을 변경할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.saveWebsiteGuardConfig(config)
            syncGuardServiceState()
        }
    }

    fun addWebsiteRule(rawInput: String, ruleType: WebsiteRuleType) {
        val normalized = when (ruleType) {
            WebsiteRuleType.DOMAIN -> WebsiteRuleEvaluator.normalizeDomainInput(rawInput)
            WebsiteRuleType.KEYWORD -> WebsiteRuleEvaluator.normalizeKeywordInput(rawInput)
        }
        if (normalized.length < 2) {
            snackbarMessage.value = if (ruleType == WebsiteRuleType.DOMAIN) {
                "올바른 웹사이트 도메인(예: youtube.com)을 입력해 주세요."
            } else {
                "2글자 이상의 차단 키워드를 입력해 주세요."
            }
            return
        }
        val alreadyExists = uiState.value.blockedWebsites.any {
            it.parsedRuleType == ruleType && it.pattern.equals(normalized, ignoreCase = true)
        }
        if (alreadyExists) {
            snackbarMessage.value = "'$normalized' 규칙이 이미 등록되어 있습니다."
            return
        }
        viewModelScope.launch {
            repository.addBlockedWebsite(pattern = normalized, ruleType = ruleType, label = normalized)
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = "'$normalized' 웹사이트 차단 규칙을 추가했습니다."
        }
    }

    fun applyWebsitePresetBundle(bundle: WebsitePresetBundle) {
        viewModelScope.launch {
            val existing = uiState.value.blockedWebsites
                .filter { it.parsedRuleType == WebsiteRuleType.DOMAIN }
                .map { it.pattern.lowercase() }
                .toSet()
            var addedCount = 0
            for ((domain, label) in bundle.entries) {
                val clean = WebsiteRuleEvaluator.normalizeDomainInput(domain)
                if (clean.isNotEmpty() && clean !in existing) {
                    repository.addBlockedWebsite(
                        pattern = clean,
                        ruleType = WebsiteRuleType.DOMAIN,
                        label = label
                    )
                    addedCount++
                }
            }
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = if (addedCount > 0) {
                "'${bundle.title}' ${addedCount}개 사이트를 추가했습니다."
            } else {
                "'${bundle.title}' 사이트가 이미 모두 등록되어 있습니다."
            }
        }
    }

    fun addTopWebsitesBatch(items: List<RankedWebsiteItem>, groupTitle: String) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val pairs = items.map { item ->
                WebsiteRuleEvaluator.normalizeDomainInput(item.domain) to item.label
            }.filter { it.first.length >= 2 }
            val addedCount = repository.addBlockedWebsitesBatch(pairs)
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = if (addedCount > 0) {
                "'$groupTitle' ${addedCount}개 사이트를 차단 목록에 추가했습니다."
            } else {
                "'$groupTitle' 사이트가 이미 모두 등록되어 있습니다."
            }
        }
    }

    fun clearAllBlockedWebsites() {
        val state = uiState.value
        if (state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 등록된 웹사이트를 삭제할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.clearAllBlockedWebsites()
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = "등록된 차단 웹사이트를 모두 삭제했습니다."
        }
    }

    fun setHomeLauncherAliasEnabled(enabled: Boolean) {
        val component = ComponentName(app, HOME_LAUNCHER_ALIAS_CLASS)
        val newState = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        runCatching {
            app.packageManager.setComponentEnabledSetting(
                component,
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
        homeLauncherAliasEnabled.value = readHomeLauncherAliasEnabled()
        snackbarMessage.value = if (enabled) {
            "기본 홈 화면 선택 옵션이 켜졌습니다. '기본 홈 앱 선택'에서 포커스블록 홈을 고를 수 있어요."
        } else {
            "기본 홈 화면 선택 옵션을 껐습니다. 포커스블록 안에서는 언제든 앱 런처를 열 수 있어요."
        }
    }

    private fun readHomeLauncherAliasEnabled(): Boolean {
        val component = ComponentName(app, HOME_LAUNCHER_ALIAS_CLASS)
        return runCatching {
            app.packageManager.getComponentEnabledSetting(component) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
    }

    fun toggleWebsiteRule(site: BlockedWebsiteEntity, enabled: Boolean) {
        val state = uiState.value
        if (!enabled && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 웹사이트 차단 규칙을 끌 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.setBlockedWebsiteEnabled(site.id, enabled)
            FocusStatusWidgetProvider.requestUpdate(app)
        }
    }

    fun deleteWebsiteRule(site: BlockedWebsiteEntity) {
        val state = uiState.value
        if (site.isEnabled && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 활성 웹사이트 규칙을 삭제할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.deleteBlockedWebsite(site.id)
            FocusStatusWidgetProvider.requestUpdate(app)
            snackbarMessage.value = "'${site.label.ifBlank { site.pattern }}' 규칙을 삭제했습니다."
        }
    }

    // ---- Earphone Alarms Actions ----

    fun saveEarphoneAlarm(alarm: EarphoneAlarmEntity) {
        viewModelScope.launch {
            val savedId = repository.upsertEarphoneAlarm(alarm)
            val persisted = alarm.copy(id = savedId)
            val triggerAt = EarphoneAlarmScheduler.scheduleAlarm(app, persisted)
            val timeStr = EarphoneAlarmDecisionEngine.formatFullKoreanTime(persisted.hour, persisted.minute)
            snackbarMessage.value = if (triggerAt != null) {
                val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                    triggerAt,
                    System.currentTimeMillis()
                )
                "$timeStr 이어폰 알람 저장됨 · $countdown"
            } else {
                "$timeStr 이어폰 알람을 저장했습니다."
            }
        }
    }

    fun toggleEarphoneAlarm(alarm: EarphoneAlarmEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setEarphoneAlarmEnabled(alarm.id, enabled)
            val updated = alarm.copy(isEnabled = enabled)
            if (enabled) {
                val triggerAt = EarphoneAlarmScheduler.scheduleAlarm(app, updated)
                if (triggerAt != null) {
                    val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                        triggerAt,
                        System.currentTimeMillis()
                    )
                    snackbarMessage.value = "알람 켜짐 · $countdown"
                }
            } else {
                EarphoneAlarmScheduler.cancelAlarm(app, alarm.id)
                snackbarMessage.value = "알람을 껐습니다."
            }
        }
    }

    fun deleteEarphoneAlarm(alarm: EarphoneAlarmEntity) {
        viewModelScope.launch {
            EarphoneAlarmScheduler.cancelAlarm(app, alarm.id)
            repository.deleteEarphoneAlarm(alarm.id)
            snackbarMessage.value = "'${alarm.label.ifBlank { "이어폰 알람" }}' 알람을 삭제했습니다."
        }
    }

    fun testRingEarphoneAlarm(alarm: EarphoneAlarmEntity) {
        EarphoneAlarmRingingService.startRinging(app, alarm.id, isSnooze = true)
    }

    // ---- Scheduled App Auto-Launch Routines (Works Over Lockscreen) ----

    fun saveAppLaunchRoutine(routine: AppLaunchRoutineEntity) {
        if (!routine.hasValidTarget) {
            snackbarMessage.value = "실행할 앱 또는 링크를 먼저 입력해 주세요."
            return
        }
        viewModelScope.launch {
            val savedId = repository.upsertAppLaunchRoutine(routine)
            val persisted = routine.copy(id = savedId)
            val triggerAt = AppRoutineScheduler.scheduleRoutine(app, persisted)
            val timeStr = EarphoneAlarmDecisionEngine.formatFullKoreanTime(persisted.hour, persisted.minute)
            val targetName = persisted.displayTargetTitle
            snackbarMessage.value = if (triggerAt != null) {
                val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                    triggerAt,
                    System.currentTimeMillis()
                )
                "'$targetName' 자동 실행 루틴 저장됨 ($timeStr · $countdown)"
            } else {
                "'$targetName' 자동 실행 루틴을 저장했습니다."
            }
        }
    }

    fun toggleAppLaunchRoutine(routine: AppLaunchRoutineEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppLaunchRoutineEnabled(routine.id, enabled)
            val updated = routine.copy(isEnabled = enabled)
            val targetName = routine.displayTargetTitle
            if (enabled) {
                val triggerAt = AppRoutineScheduler.scheduleRoutine(app, updated)
                if (triggerAt != null) {
                    val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                        triggerAt,
                        System.currentTimeMillis()
                    )
                    snackbarMessage.value = "'$targetName' 루틴 켜짐 · $countdown"
                }
            } else {
                AppRoutineScheduler.cancelRoutine(app, routine.id)
                snackbarMessage.value = "'$targetName' 루틴을 껐습니다."
            }
        }
    }

    fun deleteAppLaunchRoutine(routine: AppLaunchRoutineEntity) {
        viewModelScope.launch {
            AppRoutineScheduler.cancelRoutine(app, routine.id)
            repository.deleteAppLaunchRoutine(routine.id)
            snackbarMessage.value = "'${routine.label.ifBlank { routine.displayTargetTitle }}' 루틴을 삭제했습니다."
        }
    }

    fun testRunAppLaunchRoutine(routine: AppLaunchRoutineEntity) {
        AppRoutineScheduler.triggerRoutineExecution(app, routine)
    }

    fun activateStrictMode(
        durationMillis: Long,
        lockProfiles: Boolean,
        lockQuickBlock: Boolean,
        enforceMindfulPause: Boolean,
        preventTampering: Boolean = true
    ) {
        if (durationMillis <= 0L) return
        viewModelScope.launch {
            repository.activateStrictMode(
                durationMillis = durationMillis,
                lockProfiles = lockProfiles,
                lockQuickBlock = lockQuickBlock,
                enforceMindfulPause = enforceMindfulPause,
                preventTampering = preventTampering
            )
            wakeClockTicker()
            snackbarMessage.value = "엄격 모드가 잠겼습니다. 타이머 종료 전까지 해제할 수 없습니다."
        }
    }

    fun onDeviceAdminActivationResult() {
        val active = FocusDeviceAdminReceiver.isDeviceAdminActive(app)
        deviceAdminActive.value = active
        if (active) {
            snackbarMessage.value = "삭제 방지 보호(기기 관리자)가 활성화되었습니다."
        }
    }

    fun deactivateDeviceAdmin() {
        if (uiState.value.isStrictModeLocked) {
            snackbarMessage.value = "엄격 모드가 잠겨 있는 동안에는 삭제 방지 보호를 해제할 수 없습니다."
            return
        }
        val deactivated = FocusDeviceAdminReceiver.deactivateDeviceAdmin(app)
        deviceAdminActive.value = FocusDeviceAdminReceiver.isDeviceAdminActive(app)
        snackbarMessage.value = if (deactivated) {
            "삭제 방지 보호(기기 관리자)를 해제했습니다."
        } else {
            "삭제 방지 보호가 이미 꺼져 있습니다."
        }
    }

    // ---- Settings Backup File Export / Import (SAF, zero storage permissions) ----

    fun exportSettingsToUri(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            runCatching {
                FocusSettingsBackupManager.exportToUri(app, repository, uri)
            }.onSuccess { summary ->
                snackbarMessage.value =
                    "설정 백업을 저장했습니다 (폴더 ${summary.homeFoldersCount} · 일정 ${summary.profilesCount} · 알람 ${summary.alarmsCount} · 루틴 ${summary.appLaunchRoutinesCount})."
            }.onFailure { err ->
                snackbarMessage.value = err.message ?: "설정 백업 저장에 실패했습니다."
            }
            _isBackupBusy.value = false
        }
    }

    fun prepareImportFromUri(uri: Uri) {
        if (_isBackupBusy.value) return
        if (uiState.value.isStrictModeLocked) {
            snackbarMessage.value = "엄격 모드가 잠겨 있는 동안에는 설정 파일을 불러올 수 없습니다."
            return
        }
        viewModelScope.launch {
            _isBackupBusy.value = true
            runCatching {
                val jsonText = FocusSettingsBackupManager.readBackupTextFromUri(app, uri)
                val summary = FocusSettingsBackupManager.parseBackupPreview(jsonText)
                PendingBackupImport(jsonText = jsonText, summary = summary)
            }.onSuccess { pending ->
                _pendingBackupImport.value = pending
            }.onFailure { err ->
                snackbarMessage.value = err.message ?: "백업 파일을 읽지 못했습니다."
            }
            _isBackupBusy.value = false
        }
    }

    fun confirmPendingBackupImport() {
        val pending = _pendingBackupImport.value ?: return
        if (uiState.value.isStrictModeLocked) {
            _pendingBackupImport.value = null
            snackbarMessage.value = "엄격 모드가 잠겨 있는 동안에는 설정을 복원할 수 없습니다."
            return
        }
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            _pendingBackupImport.value = null
            runCatching {
                FocusSettingsBackupManager.restoreFromJsonAndReschedule(
                    context = app,
                    repository = repository,
                    jsonText = pending.jsonText
                )
            }.onSuccess { summary ->
                syncGuardServiceState()
                FocusStatusWidgetProvider.requestUpdate(app)
                FocusQuickTileService.requestTileRefresh(app)
                snackbarMessage.value =
                    "설정을 복원했습니다 (폴더 ${summary.homeFoldersCount} · 일정 ${summary.profilesCount} · 알람 ${summary.alarmsCount} · 루틴 ${summary.appLaunchRoutinesCount})."
            }.onFailure { err ->
                snackbarMessage.value = err.message ?: "설정 복원에 실패했습니다."
            }
            _isBackupBusy.value = false
        }
    }

    fun dismissPendingBackupImport() {
        _pendingBackupImport.value = null
    }

    // ---- Theme & Independent Focus Home Wallpaper Actions ----

    fun updateAppThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(current.copy(themeMode = mode.name))
        }
    }

    fun updateAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(current.copy(appLanguage = language.name))
        }
    }

    fun updateAppColorTheme(colorTheme: AppColorTheme) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(current.copy(colorTheme = colorTheme.name))
        }
    }

    fun updateLightAppColorTheme(colorTheme: AppColorTheme) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(current.copy(lightColorTheme = colorTheme.name))
        }
    }

    fun applyColorThemeToBothModes(colorTheme: AppColorTheme) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(
                current.copy(
                    colorTheme = colorTheme.name,
                    lightColorTheme = colorTheme.name
                )
            )
            snackbarMessage.value = "라이트 · 다크 모드 모두 '${colorTheme.displayName}' 색상을 적용했습니다."
        }
    }

    fun setHomeBackgroundFollowAppTheme() {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(
                current.copy(
                    homeBackgroundMode = HomeBackgroundMode.FOLLOW_APP_THEME.name,
                    customHomeColorHex = ""
                )
            )
            snackbarMessage.value = "홈 배경화면이 앱 전체 테마 색상을 따라갑니다."
        }
    }

    fun updateFocusHomeTheme(homeTheme: FocusHomeTheme) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(
                current.copy(
                    focusHomeTheme = homeTheme.name,
                    homeBackgroundMode = HomeBackgroundMode.PRESET_COLOR.name,
                    customHomeColorHex = ""
                )
            )
        }
    }

    fun updateHomeCustomColor(hex: String) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(
                current.copy(
                    homeBackgroundMode = HomeBackgroundMode.PRESET_COLOR.name,
                    customHomeColorHex = hex
                )
            )
        }
    }

    fun activateSavedWallpaperImage() {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            if (current.homeBackgroundImagePath.isNotBlank()) {
                _wallpaperErrorMessage.value = null
                repository.saveAppPreferences(
                    current.copy(homeBackgroundMode = HomeBackgroundMode.CUSTOM_IMAGE.name)
                )
            }
        }
    }

    fun setHomeWallpaperImage(uri: Uri) {
        viewModelScope.launch {
            _isImportingWallpaper.value = true
            _wallpaperErrorMessage.value = null
            try {
                val savedPath = HomeWallpaperStorage.importWallpaperFromUri(
                    context = app,
                    sourceUri = uri
                )
                if (savedPath != null) {
                    val current = repository.getAppPreferencesSnapshot()
                    repository.saveAppPreferences(
                        current.copy(
                            homeBackgroundMode = HomeBackgroundMode.CUSTOM_IMAGE.name,
                            homeBackgroundImagePath = savedPath
                        )
                    )
                    snackbarMessage.value = "홈 배경사진을 적용했습니다."
                } else {
                    val err = "선택한 사진을 불러오지 못했습니다. 다른 사진을 선택해 주세요."
                    _wallpaperErrorMessage.value = err
                    snackbarMessage.value = err
                }
            } finally {
                _isImportingWallpaper.value = false
            }
        }
    }

    fun clearHomeWallpaperImage() {
        viewModelScope.launch {
            _wallpaperErrorMessage.value = null
            val current = repository.getAppPreferencesSnapshot()
            HomeWallpaperStorage.deleteWallpaper(app, current.homeBackgroundImagePath)
            repository.saveAppPreferences(
                current.copy(
                    homeBackgroundMode = HomeBackgroundMode.FOLLOW_APP_THEME.name,
                    homeBackgroundImagePath = ""
                )
            )
            snackbarMessage.value = "홈 배경사진을 해제하고 기본 테마로 복원했습니다."
        }
    }

    fun updateHomeBackgroundDimAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(0f, 0.75f)
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            repository.saveAppPreferences(current.copy(homeBackgroundDimAlpha = clamped))
        }
    }

    fun saveHomeFolder(folder: HomeFolderEntity) {
        val cleanName = folder.name.trim()
        if (cleanName.isEmpty()) {
            snackbarMessage.value = "폴더 이름을 입력해 주세요."
            return
        }
        viewModelScope.launch {
            val nextSort = if (folder.id == 0L) {
                (uiState.value.homeFolders.maxOfOrNull { it.sortOrder } ?: -1) + 1
            } else {
                folder.sortOrder
            }
            repository.upsertHomeFolder(
                folder.copy(
                    name = cleanName,
                    sortOrder = nextSort
                )
            )
            snackbarMessage.value = "'$cleanName' 폴더를 저장했습니다."
        }
    }

    fun deleteHomeFolder(folder: HomeFolderEntity) {
        viewModelScope.launch {
            repository.deleteHomeFolder(folder.id)
            snackbarMessage.value = "'${folder.name}' 폴더를 해제했습니다."
        }
    }

    fun updateAutoCategorizeNewApps(enabled: Boolean) {
        viewModelScope.launch {
            val current = repository.getAppPreferencesSnapshot()
            val installedCsv = installedApps.value.map { it.packageName }.sorted().joinToString(",")
            repository.saveAppPreferences(
                current.copy(
                    autoCategorizeNewApps = enabled,
                    knownCategorizedPackagesCsv = if (enabled && installedCsv.isNotEmpty()) {
                        installedCsv
                    } else {
                        current.knownCategorizedPackagesCsv
                    }
                )
            )
            snackbarMessage.value = if (enabled) {
                "새 앱 자동 분류를 켰습니다. 앞으로 새 앱을 설치하면 알맞은 폴더에 자동 배치됩니다."
            } else {
                "새 앱 자동 분류를 껐습니다."
            }
        }
    }

    fun autoOrganizeHomeFolders(replaceExisting: Boolean = false) {
        val state = uiState.value
        val suggestions = SmartAppCategorizer.suggestFolders(
            apps = state.installedApps,
            existingFolders = state.homeFolders,
            includeAllApps = replaceExisting
        )
        if (suggestions.isEmpty()) {
            snackbarMessage.value = "자동 분류할 앱이 없습니다."
            return
        }
        viewModelScope.launch {
            val totalAppsSorted = suggestions.sumOf { it.apps.size }
            if (replaceExisting) {
                repository.clearAllHomeFolders()
                suggestions.forEachIndexed { index, suggestion ->
                    repository.upsertHomeFolder(
                        HomeFolderEntity(
                            name = suggestion.name,
                            packageNamesCsv = suggestion.apps.joinToString(",") { it.packageName },
                            colorHex = suggestion.colorHex,
                            sortOrder = index
                        )
                    )
                }
                snackbarMessage.value =
                    "전체 앱 ${totalAppsSorted}개를 ${suggestions.size}개 분야별 폴더로 자동 분류했습니다."
            } else {
                val existingByName = repository.getAllHomeFolders().associateBy { it.name }
                var nextSort = (existingByName.values.maxOfOrNull { it.sortOrder } ?: -1) + 1
                var createdOrMerged = 0
                for (suggestion in suggestions) {
                    val newPkgs = suggestion.apps.map { it.packageName }
                    val existing = existingByName[suggestion.name]
                    if (existing != null) {
                        val merged = (existing.packageList + newPkgs).distinct()
                        repository.upsertHomeFolder(
                            existing.copy(packageNamesCsv = merged.joinToString(","))
                        )
                    } else {
                        repository.upsertHomeFolder(
                            HomeFolderEntity(
                                name = suggestion.name,
                                packageNamesCsv = newPkgs.joinToString(","),
                                colorHex = suggestion.colorHex,
                                sortOrder = nextSort++
                            )
                        )
                    }
                    createdOrMerged++
                }
                snackbarMessage.value =
                    "미분류 앱 ${totalAppsSorted}개를 ${createdOrMerged}개 폴더에 자동 정리했습니다."
            }
            val currentPrefs = repository.getAppPreferencesSnapshot()
            val allInstalledCsv = state.installedApps.map { it.packageName }.sorted().joinToString(",")
            if (allInstalledCsv.isNotEmpty()) {
                repository.saveAppPreferences(
                    currentPrefs.copy(knownCategorizedPackagesCsv = allInstalledCsv)
                )
            }
        }
    }

    // ---- Pomodoro Focus/Break Cycle Actions ----

    fun startPomodoro(
        focusMinutes: Int,
        breakMinutes: Int,
        totalCycles: Int,
        selectedProfileId: Long = -1L
    ) {
        val status = usageStatsProvider.checkPermissionStatus()
        permissionStatus.value = status
        if (!status.canBlockReliably) {
            showPermissionDialog.value = true
            snackbarMessage.value = "뽀모도로 차단을 시작하려면 먼저 필수 권한을 허용해 주세요."
            return
        }
        val state = uiState.value
        val selectedProfile = if (selectedProfileId > 0L) {
            state.profiles.firstOrNull { it.id == selectedProfileId }
        } else {
            null
        }
        val resolvedProfileId = selectedProfile?.id ?: -1L
        val resolvedRuleName = selectedProfile?.name?.trim().orEmpty()
        val mode = selectedProfile?.parsedListMode ?: state.quickBlock.parsedListMode
        val packages = selectedProfile?.packageSet ?: state.quickBlock.selectedPackages
        val displayRuleLabel = resolvedRuleName.ifBlank { "빠른 차단" }

        if (mode == AppListMode.BLOCKLIST && packages.isEmpty()) {
            snackbarMessage.value = "'$displayRuleLabel' 규칙에 차단할 앱이 없습니다. 먼저 앱을 1개 이상 선택해 주세요."
            return
        }

        val now = System.currentTimeMillis()
        val startedPomodoro = PomodoroCycleEngine.createStartedState(
            focusMinutes = focusMinutes,
            breakMinutes = breakMinutes,
            totalCycles = totalCycles,
            nowMillis = now,
            selectedProfileId = resolvedProfileId,
            ruleName = resolvedRuleName,
            rulePackagesCsv = packages.sorted().joinToString(","),
            ruleListMode = mode
        )
        val focusMs = startedPomodoro.focusMinutes * 60_000L
        viewModelScope.launch {
            repository.savePomodoroState(startedPomodoro)
            PomodoroScheduleScheduler.schedulePhaseTransition(app, startedPomodoro.phaseEndTimeMillis)
            wakeClockTicker()
            if (status.usageAccessGranted) {
                FocusGuardForegroundService.start(app)
            }
            FocusStatusWidgetProvider.requestUpdate(app)
            FocusQuickTileService.requestTileRefresh(app)
            val endStr = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(now + focusMs))
            val firstCycleText = PomodoroCycleEngine.formatCycleProgress(
                1,
                startedPomodoro.totalCycles,
                isEnglish = false
            )
            val totalCyclesLabel = PomodoroCycleEngine.formatCyclesShort(
                startedPomodoro.totalCycles,
                isEnglish = false
            )
            notificationHelper.showQuickBlockActive(
                packages.size,
                mode,
                "$endStr (뽀모도로 · $displayRuleLabel $firstCycleText)"
            )
            snackbarMessage.value =
                "뽀모도로 시작 [$displayRuleLabel] · ${startedPomodoro.focusMinutes}분 집중 / ${startedPomodoro.breakMinutes}분 휴식 · $totalCyclesLabel"
        }
    }

    fun stopPomodoro() {
        val state = uiState.value
        if (state.isStrictModeLocked && state.strictMode.lockQuickBlock) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 뽀모도로 집중을 중도 종료할 수 없어요."
            return
        }
        viewModelScope.launch {
            repository.savePomodoroState(state.pomodoro.copy(isActive = false, phaseEndTimeMillis = 0L))
            PomodoroScheduleScheduler.cancelPhaseTransition(app)
            if (!state.isQuickBlockRunning) {
                notificationHelper.cancelQuickBlockNotification()
            }
            syncGuardServiceState()
            FocusStatusWidgetProvider.requestUpdate(app)
            FocusQuickTileService.requestTileRefresh(app)
            snackbarMessage.value = "뽀모도로 루틴을 종료했습니다."
        }
    }

    fun savePomodoroSchedule(schedule: PomodoroScheduleEntity) {
        val state = uiState.value
        if (schedule.id > 0L && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 뽀모도로 예약 알람을 수정할 수 없습니다."
            return
        }
        val matchedProfile = if (schedule.selectedProfileId > 0L) {
            state.profiles.firstOrNull { it.id == schedule.selectedProfileId }
        } else {
            null
        }
        val cleaned = schedule.copy(
            label = schedule.label.trim(),
            hour = schedule.hour.coerceIn(0, 23),
            minute = schedule.minute.coerceIn(0, 59),
            focusMinutes = schedule.focusMinutes.coerceIn(1, 180),
            breakMinutes = schedule.breakMinutes.coerceIn(1, 60),
            totalCycles = PomodoroCycleEngine.sanitizeCycles(schedule.totalCycles),
            selectedProfileId = matchedProfile?.id ?: -1L,
            ruleName = matchedProfile?.name?.trim().orEmpty()
        )
        viewModelScope.launch {
            val savedId = repository.upsertPomodoroSchedule(cleaned)
            val saved = cleaned.copy(id = if (cleaned.id > 0L) cleaned.id else savedId)
            val title = saved.label.ifBlank { saved.displayRuleName(isEnglish = false) }
            if (saved.isEnabled) {
                val triggerAt = PomodoroScheduleScheduler.scheduleAlarm(app, saved)
                val countdown = if (triggerAt != null) {
                    EarphoneAlarmDecisionEngine.formatCountdownUntil(triggerAt, System.currentTimeMillis())
                } else {
                    ""
                }
                snackbarMessage.value = if (countdown.isNotBlank()) {
                    "뽀모도로 예약 저장됨 [$title] · $countdown"
                } else {
                    "뽀모도로 예약을 저장했습니다 [$title]."
                }
            } else {
                PomodoroScheduleScheduler.cancelAlarm(app, saved.id)
                snackbarMessage.value = "뽀모도로 예약을 저장했습니다 (꺼짐)."
            }
        }
    }

    fun togglePomodoroSchedule(schedule: PomodoroScheduleEntity, enabled: Boolean) {
        val state = uiState.value
        if (!enabled && state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 뽀모도로 예약 알람을 끌 수 없습니다."
            return
        }
        viewModelScope.launch {
            repository.setPomodoroScheduleEnabled(schedule.id, enabled)
            val updated = schedule.copy(isEnabled = enabled)
            val title = updated.label.ifBlank { updated.displayRuleName(isEnglish = false) }
            if (enabled) {
                val triggerAt = PomodoroScheduleScheduler.scheduleAlarm(app, updated)
                if (triggerAt != null) {
                    val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                        triggerAt,
                        System.currentTimeMillis()
                    )
                    snackbarMessage.value = "'$title' 뽀모도로 알람 켜짐 · $countdown"
                }
            } else {
                PomodoroScheduleScheduler.cancelAlarm(app, schedule.id)
                snackbarMessage.value = "'$title' 뽀모도로 알람을 껐습니다."
            }
        }
    }

    fun deletePomodoroSchedule(schedule: PomodoroScheduleEntity) {
        val state = uiState.value
        if (state.isStrictModeLocked && state.strictMode.lockProfiles) {
            snackbarMessage.value = "엄격 모드 잠금 중에는 뽀모도로 예약 알람을 삭제할 수 없습니다."
            return
        }
        viewModelScope.launch {
            PomodoroScheduleScheduler.cancelAlarm(app, schedule.id)
            repository.deletePomodoroSchedule(schedule.id)
            val title = schedule.label.ifBlank { schedule.displayRuleName(isEnglish = false) }
            snackbarMessage.value = "'$title' 뽀모도로 예약을 삭제했습니다."
        }
    }

    // ---- Context-Aware Auto-Focus Trigger Actions ----

    fun updateContextTriggerConfig(config: ContextTriggerConfigEntity) {
        viewModelScope.launch {
            repository.saveContextTriggerConfig(config)
        }
    }

    // ---- Emergency Temporary Unlock Pass (with Cooldown & Pre-Registered Eligible List) ----

    fun updateEmergencyPassEligiblePackages(packages: Set<String>) {
        if (uiState.value.isStrictModeLocked) {
            snackbarMessage.value = "엄격 모드가 작동 중일 때는 해제권 허용 앱 목록을 수정할 수 없습니다."
            return
        }
        val cleanCsv = packages.map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString(",")
        viewModelScope.launch {
            val current = repository.getEmergencyPassStateSnapshot()
            repository.saveEmergencyPassState(
                current.copy(id = 1, eligiblePackagesCsv = cleanCsv)
            )
            snackbarMessage.value = if (packages.isEmpty()) {
                "해제권 허용 앱 목록을 비웠습니다."
            } else {
                "해제권 허용 앱 ${packages.size}개를 저장했습니다."
            }
        }
    }

    fun activateEmergencyPass(packageName: String, appName: String, durationMinutes: Int) {
        val now = System.currentTimeMillis()
        val current = uiState.value.emergencyPass
        if (!current.isEligibleForPass(packageName)) {
            snackbarMessage.value = "미리 해제권 허용 목록에 등록한 앱만 긴급 해제할 수 있습니다."
            return
        }
        if (current.isInCooldown(now)) {
            val left = FocusRuleEvaluator.formatKoreanDuration(current.remainingCooldownMillis(now))
            snackbarMessage.value = "긴급 해제권 쿨다운 중입니다. (${left} 후 재사용 가능)"
            return
        }
        val cleanMin = durationMinutes.coerceIn(1, 3)
        val cooldownMin = current.cooldownMinutes.coerceAtLeast(30)
        val passEnd = now + cleanMin * 60_000L
        val cooldownEnd = passEnd + cooldownMin * 60_000L
        viewModelScope.launch {
            val latest = repository.getEmergencyPassStateSnapshot()
            if (!latest.isEligibleForPass(packageName)) {
                snackbarMessage.value = "미리 해제권 허용 목록에 등록한 앱만 긴급 해제할 수 있습니다."
                return@launch
            }
            repository.saveEmergencyPassState(
                latest.copy(
                    id = 1,
                    activePackageName = packageName,
                    activeAppName = appName,
                    passEndTimeMillis = passEnd,
                    cooldownEndTimeMillis = cooldownEnd,
                    durationMinutes = cleanMin,
                    cooldownMinutes = cooldownMin
                )
            )
            FocusStatusWidgetProvider.requestUpdate(app)
            wakeClockTicker()
            snackbarMessage.value = "'$appName'을(를) ${cleanMin}분간 긴급 일시 해제했습니다. (${cooldownMin}분 쿨다운 적용)"
        }
    }

    // ---- Earphone Timer Actions ----

    fun startEarphoneTimer(durationMillis: Long, label: String) {
        val cleanMs = durationMillis.coerceAtLeast(1_000L)
        val now = System.currentTimeMillis()
        val endMs = now + cleanMs
        viewModelScope.launch {
            val current = repository.getEarphoneTimerStateSnapshot()
            val updated = current.copy(
                label = label.trim(),
                isRunning = true,
                isPaused = false,
                totalDurationMillis = cleanMs,
                endTimeMillis = endMs,
                pausedRemainingMillis = 0L
            )
            repository.saveEarphoneTimerState(updated)
            EarphoneAlarmScheduler.scheduleTimer(app, endMs)
            wakeClockTicker()
            val endStr = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(endMs))
            snackbarMessage.value = "이어폰 타이머 시작! (${FocusRuleEvaluator.formatKoreanDuration(cleanMs)} · $endStr 종료)"
        }
    }

    fun pauseEarphoneTimer() {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val current = repository.getEarphoneTimerStateSnapshot()
            if (!current.isRunning || current.isPaused) return@launch
            val leftMs = (current.endTimeMillis - now).coerceAtLeast(1_000L)
            EarphoneAlarmScheduler.cancelTimer(app)
            repository.saveEarphoneTimerState(
                current.copy(
                    isRunning = false,
                    isPaused = true,
                    endTimeMillis = 0L,
                    pausedRemainingMillis = leftMs
                )
            )
        }
    }

    fun resumeEarphoneTimer() {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val current = repository.getEarphoneTimerStateSnapshot()
            if (!current.isPaused || current.pausedRemainingMillis <= 0L) return@launch
            val endMs = now + current.pausedRemainingMillis
            repository.saveEarphoneTimerState(
                current.copy(
                    isRunning = true,
                    isPaused = false,
                    endTimeMillis = endMs,
                    pausedRemainingMillis = 0L
                )
            )
            EarphoneAlarmScheduler.scheduleTimer(app, endMs)
            wakeClockTicker()
        }
    }

    fun addTimeToEarphoneTimer(extraMillis: Long) {
        if (extraMillis <= 0L) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val current = repository.getEarphoneTimerStateSnapshot()
            if (current.isRunning && !current.isPaused) {
                val baseEnd = current.endTimeMillis.coerceAtLeast(now)
                val newEnd = baseEnd + extraMillis
                val newTotal = (current.totalDurationMillis + extraMillis).coerceAtLeast(newEnd - now)
                repository.saveEarphoneTimerState(
                    current.copy(
                        totalDurationMillis = newTotal,
                        endTimeMillis = newEnd
                    )
                )
                EarphoneAlarmScheduler.scheduleTimer(app, newEnd)
            } else if (current.isPaused) {
                val newLeft = current.pausedRemainingMillis + extraMillis
                val newTotal = (current.totalDurationMillis + extraMillis).coerceAtLeast(newLeft)
                repository.saveEarphoneTimerState(
                    current.copy(
                        totalDurationMillis = newTotal,
                        pausedRemainingMillis = newLeft
                    )
                )
            }
            wakeClockTicker()
            snackbarMessage.value = "타이머에 ${FocusRuleEvaluator.formatKoreanDuration(extraMillis)}을 추가했습니다."
        }
    }

    fun resetEarphoneTimer() {
        viewModelScope.launch {
            EarphoneAlarmScheduler.cancelTimer(app)
            val current = repository.getEarphoneTimerStateSnapshot()
            repository.saveEarphoneTimerState(
                current.copy(
                    isRunning = false,
                    isPaused = false,
                    endTimeMillis = 0L,
                    pausedRemainingMillis = 0L
                )
            )
            snackbarMessage.value = "타이머를 초기화했습니다."
        }
    }

    fun updateEarphoneTimerPrefs(updated: EarphoneTimerStateEntity) {
        viewModelScope.launch {
            repository.saveEarphoneTimerState(updated)
        }
    }

    fun testRingEarphoneTimer() {
        EarphoneAlarmRingingService.startTimerRinging(app)
    }

    // ---- Stopwatch Actions (Battery-friendly: runs coroutine only while active) ----

    fun toggleStopwatch() {
        val current = _stopwatchState.value
        if (current.isRunning) {
            val elapsed = stopwatchBaseElapsedMs + (SystemClock.elapsedRealtime() - stopwatchStartedAtRealtimeMs)
            stopwatchBaseElapsedMs = elapsed
            stopwatchJob?.cancel()
            stopwatchJob = null
            _stopwatchState.value = current.copy(isRunning = false, elapsedMillis = elapsed)
        } else {
            stopwatchStartedAtRealtimeMs = SystemClock.elapsedRealtime()
            _stopwatchState.value = current.copy(isRunning = true)
            stopwatchJob?.cancel()
            stopwatchJob = viewModelScope.launch {
                while (isActive) {
                    val elapsed = stopwatchBaseElapsedMs +
                        (SystemClock.elapsedRealtime() - stopwatchStartedAtRealtimeMs)
                    _stopwatchState.value = _stopwatchState.value.copy(elapsedMillis = elapsed)
                    delay(60L)
                }
            }
        }
    }

    fun recordStopwatchLap() {
        val current = _stopwatchState.value
        val total = if (current.isRunning) {
            stopwatchBaseElapsedMs + (SystemClock.elapsedRealtime() - stopwatchStartedAtRealtimeMs)
        } else {
            current.elapsedMillis
        }
        if (total <= 0L) return
        val prevTotal = current.laps.firstOrNull()?.totalMillis ?: 0L
        val split = (total - prevTotal).coerceAtLeast(0L)
        val nextLap = StopwatchLap(
            lapNumber = current.laps.size + 1,
            splitMillis = split,
            totalMillis = total
        )
        _stopwatchState.value = current.copy(
            elapsedMillis = total,
            laps = listOf(nextLap) + current.laps
        )
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        stopwatchJob = null
        stopwatchBaseElapsedMs = 0L
        stopwatchStartedAtRealtimeMs = 0L
        _stopwatchState.value = StopwatchUiState()
    }

    fun showSnackbarMessage(message: String) {
        snackbarMessage.value = message
    }

    // ─── App Update (HTTPS latest.json -> Launch Auto-Check -> Notification/Dialog -> DownloadManager -> Install) ───

    private var hasAutoCheckedUpdateOnLaunch: Boolean = false
    private var dismissedUpdateDialogVersionCode: Int = 0

    fun onAppForegroundedForUpdateCheck() {
        val canInstall = AppUpdateManager.canInstallPackages(app)
        val hasNotif = AppUpdateManager.hasNotificationPermission(app)
        val pendingPath = updatePrefs.pendingVerifiedApkPath.ifBlank { null }
        val wasWaitingForInstallPerm = _appUpdateState.value.showInstallPermissionDialog

        _appUpdateState.value = _appUpdateState.value.copy(
            metadataUrl = updatePrefs.metadataUrl,
            isDownloading = AppUpdateManager.isDownloadCurrentlyActive(app),
            pendingVerifiedApkPath = pendingPath,
            canInstallPackages = canInstall,
            hasNotificationPermission = hasNotif,
            showInstallPermissionDialog = if (canInstall) false else _appUpdateState.value.showInstallPermissionDialog
        )

        // If user just returned from Settings after allowing unknown app sources, resume pending APK install
        if (wasWaitingForInstallPerm && canInstall && !pendingPath.isNullOrBlank()) {
            installPendingVerifiedApk()
            return
        }

        val configuredUrl = updatePrefs.metadataUrl
        if (configuredUrl.isBlank()) return

        val isColdLaunchCheck = !hasAutoCheckedUpdateOnLaunch
        val elapsed = System.currentTimeMillis() - updatePrefs.lastCheckedAtMillis
        if (!isColdLaunchCheck && elapsed < AppUpdateManager.AUTO_CHECK_COOLDOWN_MS) return

        hasAutoCheckedUpdateOnLaunch = true
        triggerUpdateCheck(
            forceNotify = false,
            showUpToDateToast = false,
            showDialogIfAvailable = true
        )
    }

    fun dismissUpdateAvailableDialog() {
        val ver = _appUpdateState.value.availableUpdate?.versionCode ?: 0
        if (ver > 0) {
            dismissedUpdateDialogVersionCode = ver
        }
        _appUpdateState.value = _appUpdateState.value.copy(showUpdateAvailableDialog = false)
    }

    fun saveUpdateMetadataUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            val defaultUrl = updatePrefs.resetMetadataUrlToDefault()
            _appUpdateState.value = _appUpdateState.value.copy(
                metadataUrl = defaultUrl,
                availableUpdate = null,
                statusMessage = "기본 업데이트 메타데이터 URL이 자동 적용되었습니다."
            )
            snackbarMessage.value = "기본 업데이트 URL로 복원했습니다."
            return
        }
        if (!AppUpdateValidator.isValidHttpsUrl(trimmed)) {
            val msg = "보안을 위해 https:// 로 시작하는 유효한 URL만 저장할 수 있습니다."
            _appUpdateState.value = _appUpdateState.value.copy(statusMessage = msg)
            snackbarMessage.value = msg
            return
        }
        updatePrefs.metadataUrl = trimmed
        _appUpdateState.value = _appUpdateState.value.copy(
            metadataUrl = trimmed,
            statusMessage = "HTTPS 업데이트 URL이 저장되었습니다."
        )
        snackbarMessage.value = "업데이트 메타데이터 URL을 저장했습니다."
    }

    fun checkForAppUpdateManually() {
        val url = updatePrefs.metadataUrl
        if (url.isBlank()) {
            val msg = "먼저 HTTPS 형식의 latest.json 주소를 입력하고 저장해 주세요."
            _appUpdateState.value = _appUpdateState.value.copy(statusMessage = msg)
            snackbarMessage.value = msg
            return
        }
        dismissedUpdateDialogVersionCode = 0
        triggerUpdateCheck(
            forceNotify = true,
            showUpToDateToast = true,
            showDialogIfAvailable = true
        )
    }

    private fun triggerUpdateCheck(
        forceNotify: Boolean,
        showUpToDateToast: Boolean,
        showDialogIfAvailable: Boolean
    ) {
        if (updateCheckJob?.isActive == true) return
        updateCheckJob = viewModelScope.launch {
            _appUpdateState.value = _appUpdateState.value.copy(
                isChecking = true,
                statusMessage = "새 버전 정보를 확인하는 중..."
            )
            val result = AppUpdateManager.checkForUpdate(
                context = app,
                currentVersionCode = BuildConfig.VERSION_CODE,
                forceNotify = forceNotify
            )
            when (result) {
                is AppUpdateCheckResult.UpdateAvailable -> {
                    val msg = "새 버전 v${result.metadata.versionName} (빌드 ${result.metadata.versionCode})이 있습니다."
                    val shouldOpenDialog = showDialogIfAvailable &&
                        result.metadata.versionCode != dismissedUpdateDialogVersionCode &&
                        !_appUpdateState.value.isDownloading
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isChecking = false,
                        availableUpdate = result.metadata,
                        showUpdateAvailableDialog = shouldOpenDialog,
                        statusMessage = msg
                    )
                    if (showUpToDateToast) snackbarMessage.value = msg
                }
                is AppUpdateCheckResult.UpToDate -> {
                    val msg = "현재 최신 버전(v${BuildConfig.VERSION_NAME})을 사용 중입니다."
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isChecking = false,
                        availableUpdate = null,
                        pendingVerifiedApkPath = null,
                        showUpdateAvailableDialog = false,
                        statusMessage = msg
                    )
                    if (showUpToDateToast) snackbarMessage.value = msg
                }
                AppUpdateCheckResult.NotConfigured -> {
                    _appUpdateState.value = _appUpdateState.value.copy(isChecking = false)
                }
                is AppUpdateCheckResult.Error -> {
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isChecking = false,
                        statusMessage = "확인 실패: ${result.message}"
                    )
                    if (showUpToDateToast) snackbarMessage.value = result.message
                }
            }
        }
    }

    fun startAppUpdateDownload() {
        val metadata = _appUpdateState.value.availableUpdate ?: return
        _appUpdateState.value = _appUpdateState.value.copy(showUpdateAvailableDialog = false)
        when (val res = AppUpdateManager.startApkDownload(app, metadata)) {
            is AppUpdateDownloadResult.Started -> {
                val msg = "v${metadata.versionName} APK 다운로드를 시작했습니다."
                _appUpdateState.value = _appUpdateState.value.copy(
                    isDownloading = true,
                    showUpdateAvailableDialog = false,
                    statusMessage = msg
                )
                snackbarMessage.value = msg
            }
            is AppUpdateDownloadResult.AlreadyInProgress -> {
                val msg = "이미 다운로드가 진행 중입니다. 알림바에서 진행률을 확인해 주세요."
                _appUpdateState.value = _appUpdateState.value.copy(
                    isDownloading = true,
                    statusMessage = msg
                )
                snackbarMessage.value = msg
            }
            is AppUpdateDownloadResult.InvalidUrl -> {
                _appUpdateState.value = _appUpdateState.value.copy(statusMessage = res.message)
                snackbarMessage.value = res.message
            }
            is AppUpdateDownloadResult.Failed -> {
                _appUpdateState.value = _appUpdateState.value.copy(
                    isDownloading = false,
                    statusMessage = res.message
                )
                snackbarMessage.value = res.message
            }
        }
    }

    fun installPendingVerifiedApk() {
        when (val res = AppUpdateManager.launchPendingVerifiedApk(app)) {
            is AppUpdateInstallResult.LaunchedInstaller -> {
                _appUpdateState.value = _appUpdateState.value.copy(
                    showInstallPermissionDialog = false,
                    statusMessage = "시스템 패키지 설치 화면을 열었습니다."
                )
            }
            is AppUpdateInstallResult.PermissionRequired -> {
                _appUpdateState.value = _appUpdateState.value.copy(
                    canInstallPackages = false,
                    showInstallPermissionDialog = true,
                    statusMessage = "'알 수 없는 앱 설치' 권한 허용이 필요합니다."
                )
            }
            is AppUpdateInstallResult.Failed -> {
                _appUpdateState.value = _appUpdateState.value.copy(
                    pendingVerifiedApkPath = null,
                    statusMessage = res.message
                )
                snackbarMessage.value = res.message
            }
            else -> Unit
        }
    }

    fun dismissInstallPermissionDialog() {
        _appUpdateState.value = _appUpdateState.value.copy(showInstallPermissionDialog = false)
    }

    private fun buildWeeklyCounts(
        events: List<BlockEventEntity>,
        nowMillis: Long
    ): List<DailyBlockCount> {
        val dayLabels = arrayOf("일", "월", "화", "수", "목", "금", "토")
        val result = mutableListOf<DailyBlockCount>()
        val baseCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (offset in -6..0) {
            val dayStart = (baseCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val startMs = dayStart.timeInMillis
            val endMs = startMs + 86_400_000L
            val count = events.count { it.timestamp in startMs until endMs }
            val label = dayLabels[(dayStart.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            result.add(
                DailyBlockCount(
                    dayLabel = label,
                    count = count,
                    isToday = offset == 0
                )
            )
        }
        return result
    }

    companion object {
        const val HOME_LAUNCHER_ALIAS_CLASS = "com.example.FocusHomeLauncherAlias"
    }
}

private data class CoreDataBundle(
    val quick: QuickBlockStateEntity,
    val strict: StrictModeEntity,
    val profiles: List<BlockProfileEntity>,
    val recentEvents: List<BlockEventEntity>,
    val sevenDayEvents: List<BlockEventEntity>
)

private data class WebDataBundle(
    val globalAllowlist: GlobalAllowlistEntity,
    val blockedWebsites: List<BlockedWebsiteEntity>,
    val websiteGuardConfig: WebsiteGuardConfigEntity,
    val lastBlockedDomain: String?,
    val homeLauncherAliasEnabled: Boolean
)

private data class AlarmDataBundle(
    val alarms: List<EarphoneAlarmEntity>,
    val audioStatus: AudioEnvironmentStatus,
    val canScheduleExactAlarms: Boolean,
    val isLoadingApps: Boolean,
    val appPreferences: AppPreferencesEntity
)

private data class SystemDataBundle(
    val nowMillis: Long,
    val permissionStatus: SystemPermissionStatus,
    val installedApps: List<InstalledAppInfo>,
    val todayUsageList: List<AppUsageEntry>,
    val snackbarMessage: String?
)

private data class DiagnosticBundle(
    val isLoadingUsage: Boolean,
    val lastDetectedPackage: String?,
    val lastEngineSource: String?,
    val lastOverlayError: String?,
    val showPermissionDialog: Boolean
)

private data class ExtrasBundle(
    val homeFolders: List<HomeFolderEntity>,
    val pomodoro: PomodoroStateEntity,
    val contextTriggers: ContextTriggerConfigEntity,
    val emergencyPass: EmergencyPassEntity,
    val earphoneTimer: EarphoneTimerStateEntity
)
