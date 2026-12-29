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
import com.example.BlockShieldActivity
import com.example.FocusBlockApp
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

    private val lastBlockedAt = ConcurrentHashMap<String, Long>()
    private var launcherPackages: Set<String> = emptySet()
    private var imePackages: Set<String> = emptySet()

    @Volatile private var cachedQuickBlock = QuickBlockStateEntity()
    @Volatile private var cachedProfiles: List<BlockProfileEntity> = emptyList()
    @Volatile private var cachedGlobalAllowlist = GlobalAllowlistEntity()
    @Volatile private var cachedStrictMode = StrictModeEntity()
    @Volatile private var lastObservedForegroundPkg: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnectedFlow.value = true
        Log.i(TAG, "FocusBlockAccessibilityService connected")

        val app = application as? FocusBlockApp ?: return
        refreshSystemExemptPackages()

        // Seed essential apps (Phone/SMS/Settings) once if not initialized yet
        serviceScope.launch {
            val essentials = app.appsProvider.resolveDefaultEssentialPackages()
            app.repository.seedGlobalAllowlistDefaultsIfNeeded(essentials)
        }

        // Keep live in-memory rule snapshots synced with Room for zero-latency event checks
        serviceScope.launch {
            app.repository.quickBlockState.collect { cachedQuickBlock = it }
        }
        serviceScope.launch {
            app.repository.profiles.collect { profiles ->
                cachedProfiles = profiles.filter { it.isEnabled }
            }
        }
        serviceScope.launch {
            app.repository.globalAllowlist.collect { cachedGlobalAllowlist = it }
        }
        serviceScope.launch {
            app.repository.strictModeState.collect { cachedStrictMode = it }
        }

        startForegroundMonitorLoop()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isConnectedFlow.value = false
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

        // Prefer active application window package to ignore transient system/IME overlays
        val candidatePkg = resolveActiveForegroundPackage(event) ?: return

        // Reset debounce immediately when returning to launcher or FocusBlock so rapid re-opens are blocked
        if (candidatePkg == packageName || candidatePkg in launcherPackages) {
            lastObservedForegroundPkg = candidatePkg
            lastBlockedAt.clear()
            return
        }

        if (isAlwaysSystemExempt(candidatePkg)) return

        lastObservedForegroundPkg = candidatePkg
        evaluateAndEnforce(candidatePkg)
    }

    private fun startForegroundMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            while (isActive) {
                delay(1000L)
                if (powerManager != null && !powerManager.isInteractive) continue

                val now = System.currentTimeMillis()
                val hasActiveRule = cachedQuickBlock.isCurrentlyRunning(now) ||
                    cachedProfiles.isNotEmpty()
                if (!hasActiveRule) continue

                val activePkg = withContext(Dispatchers.Main) {
                    resolveActiveForegroundPackage(null)
                } ?: continue

                if (activePkg == packageName || activePkg in launcherPackages) {
                    lastBlockedAt.clear()
                    continue
                }
                if (isAlwaysSystemExempt(activePkg)) continue

                evaluateAndEnforce(activePkg)
            }
        }
    }

    private fun resolveActiveForegroundPackage(event: AccessibilityEvent?): String? {
        // 1. Inspect interactive application windows first (most accurate on Android 11-16 & One UI)
        val appWindowPkg = runCatching {
            windows
                ?.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                ?.maxByOrNull { it.layer }
                ?.root
                ?.packageName
                ?.toString()
        }.getOrNull()

        if (!appWindowPkg.isNullOrBlank() && !isTransientOverlayPackage(appWindowPkg)) {
            return appWindowPkg
        }

        // 2. Active window root fallback
        val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!rootPkg.isNullOrBlank() && !isTransientOverlayPackage(rootPkg)) {
            return rootPkg
        }

        // 3. Direct event package fallback (only on state change to avoid content noise)
        if (event != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val eventPkg = event.packageName?.toString()
            if (!eventPkg.isNullOrBlank() && !isTransientOverlayPackage(eventPkg)) {
                return eventPkg
            }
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

    private fun evaluateAndEnforce(pkg: String) {
        val app = application as? FocusBlockApp ?: return
        val now = System.currentTimeMillis()
        val globalAllowed = cachedGlobalAllowlist.allowedPackages
        if (pkg in globalAllowed) return

        val quickState = cachedQuickBlock
        val enabledProfiles = cachedProfiles

        val isTargetedByQuick = quickState.isCurrentlyRunning(now) &&
            FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, quickState)
        val matchingProfiles = enabledProfiles.filter {
            FocusRuleEvaluator.isPackageTargetedByProfile(pkg, it)
        }
        if (!isTargetedByQuick && matchingProfiles.isEmpty()) return

        serviceScope.launch {
            val needsUsageCheck = matchingProfiles.any {
                it.parsedTriggerType == BlockTriggerType.DAILY_LIMIT
            }
            val todayUsageMs = if (needsUsageCheck) {
                app.usageStatsProvider.getTodayUsageForPackage(pkg)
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

            if (!decision.isBlocked) return@launch

            val previous = lastBlockedAt[pkg] ?: 0L
            if (now - previous < 1200L) return@launch
            lastBlockedAt[pkg] = now

            val appLabel = app.appsProvider.getAppLabel(pkg)
            app.repository.recordBlockEvent(
                packageName = pkg,
                appName = appLabel,
                ruleName = decision.ruleName
            )

            val enforcePause = cachedStrictMode.isCurrentlyLocked(now) &&
                cachedStrictMode.enforceMindfulPause

            // Enforce strictly on Main thread: eject to Home first, then launch Shield screen
            withContext(Dispatchers.Main) {
                val homeSucceeded = performGlobalAction(GLOBAL_ACTION_HOME)
                Log.i(TAG, "Blocked $pkg via ${decision.ruleName} (homeAction=$homeSucceeded)")

                app.notificationHelper.showAppBlockedAlert(
                    appName = appLabel,
                    ruleName = decision.ruleName
                )

                // Give launcher transition a brief beat so Android does not cancel our shield activity
                delay(180L)

                val shieldIntent = Intent(
                    this@FocusBlockAccessibilityService,
                    BlockShieldActivity::class.java
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    putExtra(BlockShieldActivity.EXTRA_PACKAGE_NAME, pkg)
                    putExtra(BlockShieldActivity.EXTRA_APP_NAME, appLabel)
                    putExtra(BlockShieldActivity.EXTRA_RULE_NAME, decision.ruleName)
                    putExtra(BlockShieldActivity.EXTRA_DETAIL_TEXT, decision.detailText)
                    putExtra(BlockShieldActivity.EXTRA_REMAINING_MILLIS, decision.remainingMillis)
                    putExtra(BlockShieldActivity.EXTRA_MINDFUL_PAUSE, enforcePause)
                    putExtra(BlockShieldActivity.EXTRA_IS_PREVIEW, false)
                }
                runCatching {
                    startActivity(shieldIntent)
                }.onFailure { err ->
                    Log.w(TAG, "Shield launch restricted by OS; user was ejected to Home", err)
                }
            }
        }
    }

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
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "FocusBlockService"
        private val _isConnectedFlow = MutableStateFlow(false)
        val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()
    }
}
