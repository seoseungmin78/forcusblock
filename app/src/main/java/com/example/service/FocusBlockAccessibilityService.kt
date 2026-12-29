package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import com.example.FocusBlockApp
import com.example.MainActivity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.StrictModeEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class FocusBlockAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    internal lateinit var overlayManager: BlockShieldOverlayManager
    private val lastBlockedAt = ConcurrentHashMap<String, Long>()
    private var launcherPackages: Set<String> = emptySet()
    private var imePackages: Set<String> = emptySet()

    @Volatile private var rulesLoaded = false
    @Volatile private var cachedQuickBlock = QuickBlockStateEntity()
    @Volatile private var cachedProfiles: List<BlockProfileEntity> = emptyList()
    @Volatile private var cachedGlobalAllowlist = GlobalAllowlistEntity()
    @Volatile private var cachedStrictMode = StrictModeEntity()

    override fun onCreate() {
        super.onCreate()
        overlayManager = BlockShieldOverlayManager(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (!::overlayManager.isInitialized) {
            overlayManager = BlockShieldOverlayManager(this)
        }
        _isConnectedFlow.value = true
        Log.i(TAG, "FocusBlockAccessibilityService connected")

        val app = application as? FocusBlockApp ?: return
        refreshSystemExemptPackages()

        serviceScope.launch {
            val essentials = app.appsProvider.resolveDefaultEssentialPackages()
            app.repository.seedGlobalAllowlistDefaultsIfNeeded(essentials)
            cachedGlobalAllowlist = app.repository.getGlobalAllowlistSnapshot()
            cachedQuickBlock = app.repository.getQuickBlockStateSnapshot()
            cachedProfiles = app.repository.getEnabledProfiles()
            cachedStrictMode = app.repository.getStrictModeStateSnapshot()
            rulesLoaded = true
        }

        serviceScope.launch {
            app.repository.quickBlockState.collect {
                cachedQuickBlock = it
                rulesLoaded = true
            }
        }
        serviceScope.launch {
            app.repository.profiles.collect { profiles ->
                cachedProfiles = profiles.filter { it.isEnabled }
                rulesLoaded = true
            }
        }
        serviceScope.launch {
            app.repository.globalAllowlist.collect {
                cachedGlobalAllowlist = it
                rulesLoaded = true
            }
        }
        serviceScope.launch {
            app.repository.strictModeState.collect {
                cachedStrictMode = it
            }
        }

        startForegroundMonitorLoop()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isConnectedFlow.value = false
        if (::overlayManager.isInitialized) {
            overlayManager.dismiss()
        }
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return
        }

        val candidatePkg = resolveActiveForegroundPackage(event) ?: return
        handleObservedPackage(candidatePkg)
    }

    private fun handleObservedPackage(candidatePkg: String) {
        if (candidatePkg == packageName || candidatePkg in launcherPackages) {
            _lastDetectedPackageFlow.value = candidatePkg
            lastBlockedAt.clear()
            return
        }

        if (isAlwaysSystemExempt(candidatePkg)) return

        _lastDetectedPackageFlow.value = candidatePkg
        serviceScope.launch {
            evaluateAndEnforce(candidatePkg)
        }
    }

    private fun startForegroundMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val app = application as? FocusBlockApp ?: return@launch
            while (isActive) {
                delay(1000L)
                if (powerManager != null && !powerManager.isInteractive) continue

                val now = System.currentTimeMillis()
                val hasActiveRule = cachedQuickBlock.isCurrentlyRunning(now) ||
                    cachedProfiles.isNotEmpty()
                if (!hasActiveRule) continue

                val windowPkg = withContext(Dispatchers.Main) {
                    resolveActiveForegroundPackage(null)
                }
                val activePkg = windowPkg ?: app.usageStatsProvider.getCurrentForegroundPackage()
                    ?: continue

                if (activePkg == packageName || activePkg in launcherPackages) {
                    lastBlockedAt.clear()
                    continue
                }
                if (isAlwaysSystemExempt(activePkg)) continue

                _lastDetectedPackageFlow.value = activePkg
                evaluateAndEnforce(activePkg)
            }
        }
    }

    /**
     * Resolves the foreground app package accurately on stock Android and Samsung One UI:
     * 1. On TYPE_WINDOW_STATE_CHANGED, trusts event.packageName FIRST so background launcher
     *    or edge windows cannot shadow a newly opening app.
     * 2. Otherwise checks only ACTIVE/FOCUSED TYPE_APPLICATION windows (never inactive layers).
     * 3. Falls back to rootInActiveWindow.
     */
    private fun resolveActiveForegroundPackage(event: AccessibilityEvent?): String? {
        // 1. Direct state-change event package FIRST (catches app launch immediately)
        if (event != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val eventPkg = event.packageName?.toString()
            if (!eventPkg.isNullOrBlank() && !isTransientOverlayPackage(eventPkg)) {
                return eventPkg
            }
        }

        // 2. Active / focused application window (ignores inactive background launcher layers)
        val focusedAppWindowPkg = runCatching {
            windows
                ?.filter {
                    it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                        (it.isActive || it.isFocused)
                }
                ?.maxByOrNull { it.layer }
                ?.root
                ?.packageName
                ?.toString()
        }.getOrNull()

        if (!focusedAppWindowPkg.isNullOrBlank() && !isTransientOverlayPackage(focusedAppWindowPkg)) {
            return focusedAppWindowPkg
        }

        // 3. Active window root fallback
        val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!rootPkg.isNullOrBlank() && !isTransientOverlayPackage(rootPkg)) {
            return rootPkg
        }

        return null
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        return pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg in imePackages
    }

    private fun isAlwaysSystemExempt(pkg: String): Boolean {
        return pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg in launcherPackages ||
            pkg in imePackages
    }

    internal suspend fun evaluateAndEnforce(pkg: String): Boolean {
        val app = application as? FocusBlockApp ?: return false
        val now = System.currentTimeMillis()

        // Always fetch fresh Room snapshots on IO so newly toggled Quick Block / profiles
        // take effect immediately with zero cache lag.
        val (globalAllowed, quickState, enabledProfiles, strictState) = withContext(Dispatchers.IO) {
            val global = app.repository.getGlobalAllowlistSnapshot()
            val quick = app.repository.getQuickBlockStateSnapshot()
            val profiles = app.repository.getEnabledProfiles()
            val strict = app.repository.getStrictModeStateSnapshot()
            cachedGlobalAllowlist = global
            cachedQuickBlock = quick
            cachedProfiles = profiles
            cachedStrictMode = strict
            rulesLoaded = true
            RuleSnapshot(global.allowedPackages, quick, profiles, strict)
        }

        if (pkg in globalAllowed) return false

        val isTargetedByQuick = quickState.isCurrentlyRunning(now) &&
            FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, quickState)
        val matchingProfiles = enabledProfiles.filter {
            FocusRuleEvaluator.isPackageTargetedByProfile(pkg, it)
        }
        if (!isTargetedByQuick && matchingProfiles.isEmpty()) return false

        val needsUsageCheck = matchingProfiles.any {
            it.parsedTriggerType == BlockTriggerType.DAILY_LIMIT
        }
        val todayUsageMs = if (needsUsageCheck) {
            withContext(Dispatchers.IO) { app.usageStatsProvider.getTodayUsageForPackage(pkg) }
        } else {
            0L
        }

        val decision = FocusRuleEvaluator.evaluate(
            packageName = pkg,
            quickBlock = quickState,
            enabledProfiles = matchingProfiles,
            todayUsageMillisForPackage = todayUsageMs,
            nowMillis = now,
            globalAllowedPackages = globalAllowed
        )

        if (!decision.isBlocked) return false

        val previous = lastBlockedAt[pkg] ?: 0L
        if (now - previous < 1000L) return false
        lastBlockedAt[pkg] = now

        val appLabel = app.appsProvider.getAppLabel(pkg)
        withContext(Dispatchers.IO) {
            app.repository.recordBlockEvent(
                packageName = pkg,
                appName = appLabel,
                ruleName = decision.ruleName
            )
        }

        val enforcePause = strictState.isCurrentlyLocked(now) &&
            strictState.enforceMindfulPause

        withContext(Dispatchers.Main.immediate) {
            // 1. Immediately cover the blocked app with a BAL-immune TYPE_ACCESSIBILITY_OVERLAY
            if (::overlayManager.isInitialized) {
                overlayManager.show(
                    appName = appLabel,
                    ruleName = decision.ruleName,
                    detailText = decision.detailText,
                    remainingMillis = decision.remainingMillis,
                    enforceMindfulPause = enforcePause,
                    onGoHome = {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    },
                    onOpenFocusBlock = {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        val openIntent = Intent(
                            this@FocusBlockAccessibilityService,
                            MainActivity::class.java
                        ).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        runCatching { startActivity(openIntent) }
                    }
                )
            }

            // 2. Kick the blocked app to Home immediately (and reinforce once after launch animation)
            val homeSucceeded = performGlobalAction(GLOBAL_ACTION_HOME)
            Log.i(TAG, "Blocked $pkg via ${decision.ruleName} (homeAction=$homeSucceeded)")

            // 3. Post block notification alert
            app.notificationHelper.showAppBlockedAlert(
                appName = appLabel,
                ruleName = decision.ruleName
            )
        }

        // Reinforce Home ejection after 320ms in case cold-starting Activity finished resuming
        serviceScope.launch {
            delay(320L)
            withContext(Dispatchers.Main.immediate) {
                val stillPkg = resolveActiveForegroundPackage(null)
                if (stillPkg == pkg) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }
        }

        return true
    }

    private data class RuleSnapshot(
        val globalAllowed: Set<String>,
        val quickState: QuickBlockStateEntity,
        val enabledProfiles: List<BlockProfileEntity>,
        val strictState: StrictModeEntity
    )

    private fun refreshSystemExemptPackages() {
        val pm = packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val homeInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(homeIntent, 0)
        }
        launcherPackages = homeInfos.mapNotNull { it.activityInfo?.packageName }.toSet()

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imePackages = runCatching {
            imm?.enabledInputMethodList?.mapNotNull { it.packageName }?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())
    }

    override fun onInterrupt() {
        // No continuous feedback resources to release
    }

    override fun onDestroy() {
        _isConnectedFlow.value = false
        monitorJob?.cancel()
        if (::overlayManager.isInitialized) {
            overlayManager.dismiss()
        }
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "FocusBlockService"
        private val _isConnectedFlow = MutableStateFlow(false)
        val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()

        private val _lastDetectedPackageFlow = MutableStateFlow<String?>(null)
        val lastDetectedPackageFlow: StateFlow<String?> = _lastDetectedPackageFlow.asStateFlow()
    }
}
