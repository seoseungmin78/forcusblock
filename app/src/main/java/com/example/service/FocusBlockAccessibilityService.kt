package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.BlockShieldActivity
import com.example.FocusBlockApp
import com.example.data.local.BlockTriggerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class FocusBlockAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastBlockedAt = ConcurrentHashMap<String, Long>()
    private var defaultLauncherPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as? FocusBlockApp ?: return
        defaultLauncherPackage = app.appsProvider.getDefaultLauncherPackage()
        serviceScope.launch {
            val essentials = app.appsProvider.resolveDefaultEssentialPackages()
            app.repository.seedGlobalAllowlistDefaultsIfNeeded(essentials)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        // Always exempt self, System UI, Android framework dialogs, and default Home Launcher
        if (pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg == defaultLauncherPackage
        ) {
            return
        }

        val app = application as? FocusBlockApp ?: return

        serviceScope.launch {
            val now = System.currentTimeMillis()
            val globalAllowlist = app.repository.getGlobalAllowlistSnapshot()
            val globalAllowed = globalAllowlist.allowedPackages
            if (pkg in globalAllowed) return@launch

            val quickState = app.repository.getQuickBlockStateSnapshot()
            val enabledProfiles = app.repository.getEnabledProfiles()

            val isTargetedByQuick = quickState.isCurrentlyRunning(now) &&
                FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, quickState)
            val matchingProfiles = enabledProfiles.filter {
                FocusRuleEvaluator.isPackageTargetedByProfile(pkg, it)
            }
            if (!isTargetedByQuick && matchingProfiles.isEmpty()) return@launch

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

            if (decision.isBlocked) {
                val previous = lastBlockedAt[pkg] ?: 0L
                if (now - previous < 2500L) return@launch
                lastBlockedAt[pkg] = now

                val appLabel = app.appsProvider.getAppLabel(pkg)
                app.repository.recordBlockEvent(
                    packageName = pkg,
                    appName = appLabel,
                    ruleName = decision.ruleName
                )

                val strictState = app.repository.getStrictModeStateSnapshot()
                val enforcePause = strictState.isCurrentlyLocked(now) &&
                    strictState.enforceMindfulPause

                performGlobalAction(GLOBAL_ACTION_HOME)

                val shieldIntent = Intent(
                    this@FocusBlockAccessibilityService,
                    BlockShieldActivity::class.java
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(BlockShieldActivity.EXTRA_PACKAGE_NAME, pkg)
                    putExtra(BlockShieldActivity.EXTRA_APP_NAME, appLabel)
                    putExtra(BlockShieldActivity.EXTRA_RULE_NAME, decision.ruleName)
                    putExtra(BlockShieldActivity.EXTRA_DETAIL_TEXT, decision.detailText)
                    putExtra(BlockShieldActivity.EXTRA_REMAINING_MILLIS, decision.remainingMillis)
                    putExtra(BlockShieldActivity.EXTRA_MINDFUL_PAUSE, enforcePause)
                    putExtra(BlockShieldActivity.EXTRA_IS_PREVIEW, false)
                }
                startActivity(shieldIntent)
            }
        }
    }

    override fun onInterrupt() {
        // No continuous feedback resources to release
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
