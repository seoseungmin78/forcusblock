package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FocusBlockApp
import com.example.data.local.AppListMode
import com.example.data.local.BlockEventEntity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.StrictModeEntity
import com.example.data.repository.AppUsageEntry
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.SystemPermissionStatus
import com.example.service.FocusRuleEvaluator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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

data class FocusUiState(
    val nowMillis: Long = System.currentTimeMillis(),
    val permissionStatus: SystemPermissionStatus = SystemPermissionStatus(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = true,
    val quickBlock: QuickBlockStateEntity = QuickBlockStateEntity(),
    val globalAllowlist: GlobalAllowlistEntity = GlobalAllowlistEntity(),
    val strictMode: StrictModeEntity = StrictModeEntity(),
    val profiles: List<BlockProfileEntity> = emptyList(),
    val recentEvents: List<BlockEventEntity> = emptyList(),
    val weeklyBlockCounts: List<DailyBlockCount> = emptyList(),
    val todayUsageList: List<AppUsageEntry> = emptyList(),
    val isLoadingUsage: Boolean = false,
    val lastDetectedPackage: String? = null,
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
            profiles.count { FocusRuleEvaluator.isProfileCurrentlyActive(it, nowMillis) }

    val totalTodayScreenTimeMillis: Long
        get() = todayUsageList.sumOf { it.foregroundMillis }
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
    private val snackbarMessage = MutableStateFlow<String?>(null)

    private val coreDataFlow = combine(
        repository.quickBlockState,
        repository.strictModeState,
        repository.profiles,
        repository.recentBlockEvents,
        repository.observeLastSevenDaysEvents()
    ) { quick, strict, profiles, recent, sevenDayEvents ->
        CoreDataBundle(quick, strict, profiles, recent, sevenDayEvents)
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

    val uiState: StateFlow<FocusUiState> = combine(
        coreDataFlow,
        repository.globalAllowlist,
        systemDataFlow,
        isLoadingApps,
        combine(isLoadingUsage, com.example.service.FocusBlockAccessibilityService.lastDetectedPackageFlow) { loading, lastPkg ->
            loading to lastPkg
        }
    ) { core, globalAllow, sys, loadingApps, usageAndDetected ->
        FocusUiState(
            nowMillis = sys.nowMillis,
            permissionStatus = sys.permissionStatus,
            installedApps = sys.installedApps,
            isLoadingApps = loadingApps,
            quickBlock = core.quick,
            globalAllowlist = globalAllow,
            strictMode = core.strict,
            profiles = core.profiles,
            recentEvents = core.recentEvents,
            weeklyBlockCounts = buildWeeklyCounts(core.sevenDayEvents, sys.nowMillis),
            todayUsageList = sys.todayUsageList,
            isLoadingUsage = usageAndDetected.first,
            lastDetectedPackage = usageAndDetected.second,
            snackbarMessage = sys.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FocusUiState()
    )

    init {
        startClockTicker()
        observeAccessibilityConnection()
        seedEssentialAllowlistIfNeeded()
        loadInstalledApps()
        refreshSystemStatusAndUsage()
    }

    private fun observeAccessibilityConnection() {
        viewModelScope.launch {
            com.example.service.FocusBlockAccessibilityService.isConnectedFlow.collect { connected ->
                permissionStatus.value = usageStatsProvider.checkPermissionStatus(connected)
            }
        }
    }

    private fun seedEssentialAllowlistIfNeeded() {
        viewModelScope.launch {
            val essentials = appsProvider.resolveDefaultEssentialPackages()
            repository.seedGlobalAllowlistDefaultsIfNeeded(essentials)
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                nowTicker.value = now
                if (repository.expireQuickBlockIfNeeded(now)) {
                    notificationHelper.cancelQuickBlockNotification()
                }
                repository.expireStrictModeIfNeeded(now)
                delay(1000L)
            }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            isLoadingApps.value = true
            installedApps.value = appsProvider.loadLaunchableApps()
            isLoadingApps.value = false
        }
    }

    fun refreshSystemStatusAndUsage() {
        val status = usageStatsProvider.checkPermissionStatus()
        permissionStatus.value = status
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
            snackbarMessage.value = "공통 항상 허용 앱 ${packages.size}개를 저장했습니다."
        }
    }

    fun startQuickBlock(durationMinutes: Int) {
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
            notificationHelper.cancelQuickBlockNotification()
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
            snackbarMessage.value = "'${profile.name}' 규칙을 저장했습니다."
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
            snackbarMessage.value = "'${profile.name}' 규칙을 삭제했습니다."
        }
    }

    fun activateStrictMode(
        durationMillis: Long,
        lockProfiles: Boolean,
        lockQuickBlock: Boolean,
        enforceMindfulPause: Boolean
    ) {
        if (durationMillis <= 0L) return
        viewModelScope.launch {
            repository.activateStrictMode(
                durationMillis = durationMillis,
                lockProfiles = lockProfiles,
                lockQuickBlock = lockQuickBlock,
                enforceMindfulPause = enforceMindfulPause
            )
            snackbarMessage.value = "엄격 모드가 잠겼습니다. 타이머 종료 전까지 해제할 수 없습니다."
        }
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
}

private data class CoreDataBundle(
    val quick: QuickBlockStateEntity,
    val strict: StrictModeEntity,
    val profiles: List<BlockProfileEntity>,
    val recentEvents: List<BlockEventEntity>,
    val sevenDayEvents: List<BlockEventEntity>
)

private data class SystemDataBundle(
    val nowMillis: Long,
    val permissionStatus: SystemPermissionStatus,
    val installedApps: List<InstalledAppInfo>,
    val todayUsageList: List<AppUsageEntry>,
    val snackbarMessage: String?
)
