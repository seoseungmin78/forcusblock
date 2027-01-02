package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.FocusBlockApp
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

class FocusBlockAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    internal val overlayManager: BlockShieldOverlayManager
        get() = (application as FocusBlockApp).enforcementEngine.overlayManager

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isConnectedFlow.value = true
        Log.i(TAG, "FocusBlockAccessibilityService connected")

        val app = application as? FocusBlockApp ?: return
        app.enforcementEngine.refreshSystemExemptPackages()

        serviceScope.launch {
            runCatching {
                val essentials = app.appsProvider.resolveDefaultEssentialPackages()
                app.repository.seedGlobalAllowlistDefaultsIfNeeded(essentials)
            }.onFailure { err ->
                Log.w(TAG, "Skipped seeding default allowlist: ${err.message}")
            }
        }

        startForegroundMonitorLoop(app)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) activeInstance = null
        _isConnectedFlow.value = false
        (application as? FocusBlockApp)?.enforcementEngine?.overlayManager?.dismiss()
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

        val app = application as? FocusBlockApp ?: return
        val candidatePkg = resolveActiveForegroundPackage(app, event) ?: return
        if (app.enforcementEngine.isHomeOrSelf(candidatePkg)) {
            app.enforcementEngine.onReturnedToHomeOrSelf(candidatePkg)
            return
        }
        if (app.enforcementEngine.isAlwaysSystemExempt(candidatePkg)) return

        // Extract Settings / Installer visible text on main thread if potentially tampering
        val isTamperCandidate = StrictTamperDetector.isProtectedSettingsOrInstallerPackage(candidatePkg)
        val settingsTexts = if (isTamperCandidate) {
            collectVisibleWindowTexts()
        } else {
            emptyList()
        }

        // Extract browser URL bar text on the main accessibility thread before launching IO work
        val detectedBrowserUrl = if (WebsiteRuleEvaluator.isKnownBrowserPackage(candidatePkg)) {
            extractBrowserUrlBarText(candidatePkg)
        } else {
            null
        }

        serviceScope.launch {
            if (isTamperCandidate && settingsTexts.isNotEmpty()) {
                val tamperBlocked = evaluateStrictTamperAndEnforce(app, candidatePkg, settingsTexts)
                if (tamperBlocked) {
                    delay(260L)
                    withContext(Dispatchers.Main.immediate) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                    return@launch
                }
            }

            val blocked = evaluateAndEnforce(candidatePkg)
            if (blocked) {
                delay(320L)
                withContext(Dispatchers.Main.immediate) {
                    val stillPkg = resolveActiveForegroundPackage(app, null)
                    if (stillPkg == candidatePkg) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                }
                return@launch
            }

            if (!detectedBrowserUrl.isNullOrBlank()) {
                evaluateBrowserUrlAndEnforce(app, detectedBrowserUrl)
            }
        }
    }

    internal suspend fun evaluateStrictTamperAndEnforce(
        app: FocusBlockApp = application as FocusBlockApp,
        candidatePkg: String,
        visibleTexts: Collection<String>
    ): Boolean {
        val now = System.currentTimeMillis()
        val strictState = app.repository.getStrictModeStateSnapshot()
        if (!strictState.isCurrentlyLocked(now) || !strictState.preventTampering) return false

        val reason = StrictTamperDetector.detectTamperReason(
            packageName = candidatePkg,
            visibleTexts = visibleTexts,
            selfPackageName = app.packageName
        ) ?: return false

        return app.enforcementEngine.enforceStrictTamperAttempt(
            pkg = candidatePkg,
            reason = reason,
            remainingStrictMillis = (strictState.endTimeMillis - now).coerceAtLeast(0L),
            accessibilityService = this
        )
    }

    private fun collectVisibleWindowTexts(maxNodes: Int = 120): List<String> {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return emptyList()
        val texts = ArrayList<String>(32)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            val t = node.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) texts.add(t)
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty() && desc != t) texts.add(desc)
            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
            }
        }
        return texts
    }

    internal suspend fun evaluateBrowserUrlAndEnforce(
        app: FocusBlockApp = application as FocusBlockApp,
        rawUrl: String
    ): Boolean {
        val webConfig = app.repository.getWebsiteGuardConfigSnapshot()
        if (!webConfig.isEnabled || !webConfig.blockBrowserUrlBar) return false
        val enabledWebRules = app.repository.getEnabledBlockedWebsites()
        if (enabledWebRules.isEmpty()) return false

        val decision = WebsiteRuleEvaluator.evaluateBrowserUrl(rawUrl, enabledWebRules)
        if (!decision.isBlocked) return false

        return app.enforcementEngine.enforceBlockedWebsite(
            domainOrUrl = WebsiteRuleEvaluator.normalizeDomainInput(rawUrl).ifBlank { rawUrl },
            matchedLabel = decision.matchedLabel,
            sourceLabel = "브라우저 우회 감지",
            accessibilityService = this,
            triggerHomeEjection = true
        )
    }

    private fun extractBrowserUrlBarText(browserPkg: String): String? {
        val viewIds = WebsiteRuleEvaluator.BROWSER_URL_BAR_VIEW_IDS[browserPkg] ?: return null
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        for (viewId in viewIds) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(viewId) }.getOrNull()
            if (!nodes.isNullOrEmpty()) {
                for (node in nodes) {
                    val text = node.text?.toString()?.trim()
                    if (!text.isNullOrBlank()) {
                        return text
                    }
                }
            }
        }
        return null
    }

    private fun startForegroundMonitorLoop(app: FocusBlockApp) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            while (isActive) {
                delay(1000L)
                if (powerManager != null && !powerManager.isInteractive) continue

                val windowPkg = withContext(Dispatchers.Main.immediate) {
                    resolveActiveForegroundPackage(app, null)
                }
                val activePkg = windowPkg ?: app.usageStatsProvider.getCurrentForegroundPackage()
                    ?: continue

                if (StrictTamperDetector.isProtectedSettingsOrInstallerPackage(activePkg)) {
                    val texts = withContext(Dispatchers.Main.immediate) { collectVisibleWindowTexts() }
                    if (texts.isNotEmpty() && evaluateStrictTamperAndEnforce(app, activePkg, texts)) {
                        continue
                    }
                }

                evaluateAndEnforce(activePkg)
            }
        }
    }

    private fun resolveActiveForegroundPackage(
        app: FocusBlockApp,
        event: AccessibilityEvent?
    ): String? {
        if (event != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val eventPkg = event.packageName?.toString()
            if (!eventPkg.isNullOrBlank() && !app.enforcementEngine.isTransientOverlayPackage(eventPkg)) {
                return eventPkg
            }
        }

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

        if (!focusedAppWindowPkg.isNullOrBlank() &&
            !app.enforcementEngine.isTransientOverlayPackage(focusedAppWindowPkg)
        ) {
            return focusedAppWindowPkg
        }

        val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!rootPkg.isNullOrBlank() && !app.enforcementEngine.isTransientOverlayPackage(rootPkg)) {
            return rootPkg
        }

        return null
    }

    internal suspend fun evaluateAndEnforce(pkg: String): Boolean {
        val app = application as? FocusBlockApp ?: return false
        return app.enforcementEngine.evaluateAndEnforce(
            pkg = pkg,
            sourceLabel = "접근성 엔진",
            accessibilityService = this
        )
    }

    override fun onInterrupt() {
        // No continuous feedback resources to release
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        _isConnectedFlow.value = false
        monitorJob?.cancel()
        (application as? FocusBlockApp)?.enforcementEngine?.overlayManager?.dismiss()
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "FocusBlockService"

        @Volatile
        internal var activeInstance: FocusBlockAccessibilityService? = null

        private val _isConnectedFlow = MutableStateFlow(false)
        val isConnectedFlow: StateFlow<Boolean> = _isConnectedFlow.asStateFlow()
    }
}
