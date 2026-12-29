package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.inputmethod.InputMethodManager
import com.example.BlockShieldActivity
import com.example.FocusBlockApp
import com.example.MainActivity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.StrictModeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified blocking coordinator shared by BOTH real-device engines:
 * - Engine 1: [FocusBlockAccessibilityService] (instant window events + GLOBAL_ACTION_HOME)
 * - Engine 2: [FocusGuardForegroundService] (350ms UsageStatsManager polling + TYPE_APPLICATION_OVERLAY)
 *
 * Ensures blocking works 100% reliably on Android 14-16 / Samsung One UI even when sideloaded
 * AccessibilityService is disabled by Android Restricted Settings.
 */
class BlockEnforcementEngine(private val app: FocusBlockApp) {

    val overlayManager = BlockShieldOverlayManager(app)

    private val lastBlockedAt = ConcurrentHashMap<String, Long>()
    @Volatile private var launcherPackages: Set<String> = emptySet()
    @Volatile private var imePackages: Set<String> = emptySet()

    private val _lastDetectedPackageFlow = MutableStateFlow<String?>(null)
    val lastDetectedPackageFlow: StateFlow<String?> = _lastDetectedPackageFlow.asStateFlow()

    private val _lastEngineSourceFlow = MutableStateFlow<String?>(null)
    val lastEngineSourceFlow: StateFlow<String?> = _lastEngineSourceFlow.asStateFlow()

    fun refreshSystemExemptPackages() {
        val pm = app.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val homeInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(homeIntent, 0)
        }
        val dynamicLaunchers = homeInfos.mapNotNull { it.activityInfo?.packageName }.toSet()
        launcherPackages = dynamicLaunchers + KNOWN_OEM_LAUNCHERS

        val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imePackages = runCatching {
            imm?.enabledInputMethodList?.mapNotNull { it.packageName }?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())
    }

    fun isHomeOrSelf(pkg: String): Boolean {
        if (launcherPackages.isEmpty()) refreshSystemExemptPackages()
        return pkg == app.packageName || pkg in launcherPackages
    }

    fun isAlwaysSystemExempt(pkg: String): Boolean {
        if (launcherPackages.isEmpty()) refreshSystemExemptPackages()
        return pkg == app.packageName ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.samsung.android.permissioncontroller" ||
            pkg in launcherPackages ||
            pkg in imePackages
    }

    fun isTransientOverlayPackage(pkg: String): Boolean {
        if (imePackages.isEmpty()) refreshSystemExemptPackages()
        return pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg in imePackages
    }

    fun onReturnedToHomeOrSelf(pkg: String) {
        _lastDetectedPackageFlow.value = pkg
        lastBlockedAt.clear()
    }

    suspend fun evaluateAndEnforce(
        pkg: String,
        sourceLabel: String,
        accessibilityService: AccessibilityService? = null
    ): Boolean {
        if (pkg.isBlank()) return false

        if (isHomeOrSelf(pkg)) {
            onReturnedToHomeOrSelf(pkg)
            return false
        }
        if (isAlwaysSystemExempt(pkg)) return false

        _lastDetectedPackageFlow.value = pkg
        _lastEngineSourceFlow.value = sourceLabel

        val now = System.currentTimeMillis()
        val snapshot = withContext(Dispatchers.IO) {
            val global = app.repository.getGlobalAllowlistSnapshot()
            val quick = app.repository.getQuickBlockStateSnapshot()
            val profiles = app.repository.getEnabledProfiles()
            val strict = app.repository.getStrictModeStateSnapshot()
            RuleSnapshot(global.allowedPackages, quick, profiles, strict)
        }

        if (pkg in snapshot.globalAllowed) return false

        val isTargetedByQuick = snapshot.quickState.isCurrentlyRunning(now) &&
            FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, snapshot.quickState)
        val matchingProfiles = snapshot.enabledProfiles.filter {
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
            quickBlock = snapshot.quickState,
            enabledProfiles = matchingProfiles,
            todayUsageMillisForPackage = todayUsageMs,
            nowMillis = now,
            globalAllowedPackages = snapshot.globalAllowed
        )

        if (!decision.isBlocked) return false

        val previous = lastBlockedAt[pkg] ?: 0L
        // Allow re-blocking after 900ms (or immediately if overlay was dismissed)
        if (now - previous < 900L && overlayManager.isShowing) return false
        lastBlockedAt[pkg] = now

        val appLabel = app.appsProvider.getAppLabel(pkg)
        withContext(Dispatchers.IO) {
            app.repository.recordBlockEvent(
                packageName = pkg,
                appName = appLabel,
                ruleName = decision.ruleName
            )
        }

        val enforcePause = snapshot.strictState.isCurrentlyLocked(now) &&
            snapshot.strictState.enforceMindfulPause

        withContext(Dispatchers.Main.immediate) {
            enforceOnMainThread(
                pkg = pkg,
                appLabel = appLabel,
                decision = decision,
                enforcePause = enforcePause,
                accessibilityService = accessibilityService,
                sourceLabel = sourceLabel
            )
        }

        return true
    }

    private fun enforceOnMainThread(
        pkg: String,
        appLabel: String,
        decision: BlockDecision,
        enforcePause: Boolean,
        accessibilityService: AccessibilityService?,
        sourceLabel: String
    ) {
        val canDrawOverlays = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)

        // 1. Attach full-screen blocking shield immediately (TYPE_APPLICATION_OVERLAY or TYPE_ACCESSIBILITY_OVERLAY)
        val overlayShown = overlayManager.show(
            appName = appLabel,
            ruleName = decision.ruleName,
            detailText = decision.detailText,
            remainingMillis = decision.remainingMillis,
            enforceMindfulPause = enforcePause,
            accessibilityContext = accessibilityService,
            onGoHome = { navigateToHome(accessibilityService) },
            onOpenFocusBlock = {
                navigateToHome(accessibilityService)
                openFocusBlockApp()
            }
        )

        // 2. Eject blocked app to Home screen
        val homeSent = navigateToHome(accessibilityService)

        // 3. Fallback: if overlay could not attach AND SYSTEM_ALERT_WINDOW allows BAL, launch BlockShieldActivity
        if (!overlayShown && canDrawOverlays) {
            val shieldIntent = Intent(app, BlockShieldActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(BlockShieldActivity.EXTRA_APP_NAME, appLabel)
                putExtra(BlockShieldActivity.EXTRA_RULE_NAME, decision.ruleName)
                putExtra(BlockShieldActivity.EXTRA_DETAIL_TEXT, decision.detailText)
                putExtra(BlockShieldActivity.EXTRA_REMAINING_MILLIS, decision.remainingMillis)
                putExtra(BlockShieldActivity.EXTRA_MINDFUL_PAUSE, enforcePause)
                putExtra(BlockShieldActivity.EXTRA_IS_PREVIEW, false)
            }
            runCatching { app.startActivity(shieldIntent) }
        }

        Log.i(
            TAG,
            "Blocked $pkg via ${decision.ruleName} [engine=$sourceLabel, overlay=$overlayShown, home=$homeSent]"
        )

        // 4. High-priority block notification
        app.notificationHelper.showAppBlockedAlert(
            appName = appLabel,
            ruleName = decision.ruleName
        )
    }

    /**
     * Runs a live, real-OS overlay shield test so the user can immediately verify on their phone
     * that FocusBlock can cover the screen and return to Home.
     */
    fun triggerLiveOverlaySelfTest(
        accessibilityService: AccessibilityService? = FocusBlockAccessibilityService.activeInstance
    ): Boolean {
        return overlayManager.show(
            appName = "차단막 자가 진단",
            ruleName = "실제 오버레이 테스트",
            detailText = "이 화면이 보이면 차단막 표시가 정상 작동 중입니다!",
            remainingMillis = 15_000L,
            enforceMindfulPause = false,
            accessibilityContext = accessibilityService,
            onGoHome = { overlayManager.dismiss() },
            onOpenFocusBlock = { overlayManager.dismiss() }
        )
    }

    fun navigateToHome(accessibilityService: AccessibilityService? = FocusBlockAccessibilityService.activeInstance): Boolean {
        if (accessibilityService != null) {
            val ok = accessibilityService.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            if (ok) return true
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            app.startActivity(homeIntent)
            true
        }.getOrDefault(false)
    }

    private fun openFocusBlockApp() {
        val openIntent = Intent(app, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching { app.startActivity(openIntent) }
    }

    private data class RuleSnapshot(
        val globalAllowed: Set<String>,
        val quickState: QuickBlockStateEntity,
        val enabledProfiles: List<BlockProfileEntity>,
        val strictState: StrictModeEntity
    )

    companion object {
        private const val TAG = "BlockEnforcementEngine"
        private val KNOWN_OEM_LAUNCHERS = setOf(
            "com.sec.android.app.launcher",
            "com.google.android.apps.nexuslauncher",
            "com.miui.home",
            "com.oppo.launcher",
            "com.huawei.android.launcher",
            "com.android.launcher3"
        )
    }
}
