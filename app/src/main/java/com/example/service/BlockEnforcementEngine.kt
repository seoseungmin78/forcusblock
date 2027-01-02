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
import com.example.data.local.EmergencyPassEntity
import com.example.data.local.PomodoroStateEntity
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

    private val lastBlockedWebsiteAt = ConcurrentHashMap<String, Long>()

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
            val webConfig = app.repository.getWebsiteGuardConfigSnapshot()
            val emergencyPass = app.repository.getEmergencyPassStateSnapshot()
            val pomodoro = app.repository.getPomodoroStateSnapshot()
            RuleSnapshot(global.allowedPackages, quick, profiles, strict, webConfig, emergencyPass, pomodoro)
        }

        // Anti-bypass guard: block third-party VPN / Proxy / Tor apps while Website Guard anti-bypass is active
        if (snapshot.webConfig.isEnabled &&
            snapshot.webConfig.blockBypassApps &&
            WebsiteRuleEvaluator.isBypassVpnOrProxyPackage(pkg)
        ) {
            val previous = lastBlockedAt[pkg] ?: 0L
            if (now - previous < 900L && overlayManager.isShowing) return false
            lastBlockedAt[pkg] = now

            val appLabel = app.appsProvider.getAppLabel(pkg)
            val bypassDecision = BlockDecision(
                isBlocked = true,
                ruleName = "우회 접속 앱 차단",
                detailText = "웹 차단 보호 중에는 VPN · 프록시 · 우회 브라우저를 사용할 수 없습니다",
                remainingMillis = 0L
            )
            withContext(Dispatchers.IO) {
                app.repository.recordBlockEvent(
                    packageName = pkg,
                    appName = appLabel,
                    ruleName = bypassDecision.ruleName
                )
            }
            val enforcePause = snapshot.strictState.isCurrentlyLocked(now) &&
                snapshot.strictState.enforceMindfulPause
            withContext(Dispatchers.Main.immediate) {
                enforceOnMainThread(
                    pkg = pkg,
                    appLabel = appLabel,
                    decision = bypassDecision,
                    enforcePause = enforcePause,
                    accessibilityService = accessibilityService,
                    sourceLabel = "$sourceLabel · 우회 방지"
                )
            }
            return true
        }

        if (pkg in snapshot.globalAllowed) return false
        if (snapshot.emergencyPass.isPassActiveFor(pkg, now)) return false

        val isTargetedByPomodoro = snapshot.pomodoro.isBlockingNow(now) &&
            FocusRuleEvaluator.isPackageTargetedByPomodoro(pkg, snapshot.pomodoro)
        val isTargetedByQuick = snapshot.quickState.isCurrentlyRunning(now) &&
            FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, snapshot.quickState)
        val matchingProfiles = snapshot.enabledProfiles.filter {
            FocusRuleEvaluator.isPackageTargetedByProfile(pkg, it)
        }
        if (!isTargetedByPomodoro && !isTargetedByQuick && matchingProfiles.isEmpty()) return false

        val needsUsageCheck = matchingProfiles.any {
            it.parsedTriggerType == BlockTriggerType.DAILY_LIMIT
        }
        val todayUsageMs = if (needsUsageCheck) {
            withContext(Dispatchers.IO) { app.usageStatsProvider.getTodayUsageForPackage(pkg) }
        } else {
            0L
        }

        val emergencyExemptPkg = if (snapshot.emergencyPass.isAnyPassActive(now)) {
            snapshot.emergencyPass.activePackageName
        } else {
            null
        }

        val decision = FocusRuleEvaluator.evaluate(
            packageName = pkg,
            quickBlock = snapshot.quickState,
            enabledProfiles = matchingProfiles,
            todayUsageMillisForPackage = todayUsageMs,
            nowMillis = now,
            globalAllowedPackages = snapshot.globalAllowed,
            emergencyPassExemptPackage = emergencyExemptPkg,
            pomodoro = snapshot.pomodoro
        )

        if (!decision.isBlocked) return false

        val previous = lastBlockedAt[pkg] ?: 0L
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

    /**
     * Enforces a blocked website attempt detected by either the Local DNS Firewall or the
     * Browser Address-Bar Accessibility Inspector (DoH/Private DNS/Incognito anti-bypass).
     */
    suspend fun enforceBlockedWebsite(
        domainOrUrl: String,
        matchedLabel: String,
        sourceLabel: String,
        accessibilityService: AccessibilityService? = FocusBlockAccessibilityService.activeInstance,
        triggerHomeEjection: Boolean = true
    ): Boolean {
        val key = domainOrUrl.trim().lowercase()
        if (key.isEmpty()) return false

        val now = System.currentTimeMillis()
        val prev = lastBlockedWebsiteAt[key] ?: 0L
        if (now - prev < 2000L) return false
        lastBlockedWebsiteAt[key] = now

        _lastDetectedPackageFlow.value = key
        _lastEngineSourceFlow.value = sourceLabel

        val strictState = withContext(Dispatchers.IO) {
            app.repository.recordBlockEvent(
                packageName = "web:$key",
                appName = matchedLabel,
                ruleName = "웹사이트 차단"
            )
            app.repository.getStrictModeStateSnapshot()
        }

        val enforcePause = strictState.isCurrentlyLocked(now) && strictState.enforceMindfulPause
        val decision = BlockDecision(
            isBlocked = true,
            ruleName = "웹사이트 차단 ($sourceLabel)",
            detailText = "$domainOrUrl 접속이 차단되었습니다",
            remainingMillis = 0L
        )

        withContext(Dispatchers.Main.immediate) {
            overlayManager.show(
                appName = matchedLabel,
                ruleName = decision.ruleName,
                detailText = decision.detailText,
                remainingMillis = 0L,
                enforceMindfulPause = enforcePause,
                accessibilityContext = accessibilityService,
                onGoHome = { navigateToHome(accessibilityService) },
                onOpenFocusBlock = {
                    navigateToHome(accessibilityService)
                    openFocusBlockApp()
                }
            )
            if (triggerHomeEjection) {
                navigateToHome(accessibilityService)
            }
            app.notificationHelper.showAppBlockedAlert(
                appName = matchedLabel,
                ruleName = "웹사이트 차단"
            )
        }
        return true
    }

    /**
     * Enforces Strict Mode anti-tamper protection when a user attempts to uninstall, force-stop,
     * revoke Accessibility Service, or deactivate Device Admin while Strict Mode is locked.
     */
    suspend fun enforceStrictTamperAttempt(
        pkg: String,
        reason: StrictTamperDetector.TamperReason,
        remainingStrictMillis: Long,
        accessibilityService: AccessibilityService? = FocusBlockAccessibilityService.activeInstance
    ): Boolean {
        val now = System.currentTimeMillis()
        val key = "strict_tamper:${reason.name}"
        val prev = lastBlockedAt[key] ?: 0L
        if (now - prev < 1_000L && overlayManager.isShowing) return false
        lastBlockedAt[key] = now

        _lastDetectedPackageFlow.value = pkg
        _lastEngineSourceFlow.value = "엄격 모드 우회 방지"

        val strictState = withContext(Dispatchers.IO) {
            app.repository.recordBlockEvent(
                packageName = pkg,
                appName = "포커스블록 보호",
                ruleName = reason.koTitle
            )
            app.repository.getStrictModeStateSnapshot()
        }

        val enforcePause = strictState.isCurrentlyLocked(now) && strictState.enforceMindfulPause
        val decision = BlockDecision(
            isBlocked = true,
            ruleName = reason.koTitle,
            detailText = reason.koDetail,
            remainingMillis = remainingStrictMillis.coerceAtLeast(0L)
        )

        withContext(Dispatchers.Main.immediate) {
            enforceOnMainThread(
                pkg = pkg,
                appLabel = "포커스블록",
                decision = decision,
                enforcePause = enforcePause,
                accessibilityService = accessibilityService,
                sourceLabel = "엄격 모드 우회 방지"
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

        val homeSent = navigateToHome(accessibilityService)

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

        app.notificationHelper.showAppBlockedAlert(
            appName = appLabel,
            ruleName = decision.ruleName
        )
    }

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
        val strictState: StrictModeEntity,
        val webConfig: com.example.data.local.WebsiteGuardConfigEntity,
        val emergencyPass: EmergencyPassEntity,
        val pomodoro: PomodoroStateEntity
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
