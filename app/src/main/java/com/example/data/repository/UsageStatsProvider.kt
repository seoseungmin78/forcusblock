package com.example.data.repository

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.service.FocusBlockAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

data class AppUsageEntry(
    val packageName: String,
    val appName: String,
    val foregroundMillis: Long
)

data class SystemPermissionStatus(
    val accessibilityEnabled: Boolean = false,
    val accessibilityServiceConnected: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val notificationsGranted: Boolean = true
) {
    val coreBlockingReady: Boolean
        get() = accessibilityServiceConnected && usageAccessGranted
}

class UsageStatsProvider(
    private val context: Context,
    private val appsProvider: InstalledAppsProvider
) {
    fun checkPermissionStatus(isServiceConnected: Boolean = FocusBlockAccessibilityService.isConnectedFlow.value): SystemPermissionStatus {
        val enabledInSystem = isAccessibilityServiceEnabled()
        return SystemPermissionStatus(
            accessibilityEnabled = enabledInSystem || isServiceConnected,
            accessibilityServiceConnected = isServiceConnected,
            usageAccessGranted = hasUsageStatsPermission(),
            notificationsGranted = hasNotificationPermission()
        )
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        // 1. Official AccessibilityManager query (most reliable across Android 13-16 & One UI)
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val expectedClass = FocusBlockAccessibilityService::class.java.name
        val activeMatch = runCatching {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info ->
                    val si = info.resolveInfo?.serviceInfo
                    si != null && si.packageName == context.packageName && si.name == expectedClass
                } == true
        }.getOrDefault(false)
        if (activeMatch) return true

        // 2. Fallback to Settings.Secure string check
        val expectedComponent = ComponentName(context, FocusBlockAccessibilityService::class.java)
            .flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expectedShort = ComponentName(context, FocusBlockAccessibilityService::class.java)
            .flattenToShortString()

        return enabledServices.split(":").any {
            it.equals(expectedComponent, ignoreCase = true) ||
                it.equals(expectedShort, ignoreCase = true)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    suspend fun getTodayUsageMap(): Map<String, Long> = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission()) return@withContext emptyMap()
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@withContext emptyMap()

        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()

        val totals = mutableMapOf<String, Long>()
        val activeStart = mutableMapOf<String, Long>()
        val events = usageStatsManager.queryEvents(startOfDay, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED,
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    activeStart[pkg] = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val started = activeStart.remove(pkg)
                    if (started != null && event.timeStamp >= started) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (event.timeStamp - started)
                    }
                }
            }
        }

        for ((pkg, started) in activeStart) {
            if (now >= started) {
                totals[pkg] = (totals[pkg] ?: 0L) + (now - started)
            }
        }

        if (totals.isEmpty()) {
            val stats = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                startOfDay,
                now
            )
            stats?.forEach { stat ->
                if (stat.totalTimeInForeground > 0L) {
                    totals[stat.packageName] =
                        (totals[stat.packageName] ?: 0L) + stat.totalTimeInForeground
                }
            }
        }

        totals
    }

    suspend fun getTodayAppUsageList(): List<AppUsageEntry> = withContext(Dispatchers.IO) {
        val launcherPkg = appsProvider.getDefaultLauncherPackage()
        val usageMap = getTodayUsageMap()
        usageMap
            .filter { (pkg, ms) ->
                ms >= 10_000L &&
                    pkg != "com.android.systemui" &&
                    pkg != launcherPkg
            }
            .map { (pkg, ms) ->
                AppUsageEntry(
                    packageName = pkg,
                    appName = appsProvider.getAppLabel(pkg),
                    foregroundMillis = ms
                )
            }
            .sortedByDescending { it.foregroundMillis }
    }

    suspend fun getTodayUsageForPackage(packageName: String): Long {
        return getTodayUsageMap()[packageName] ?: 0L
    }

    /**
     * Secondary foreground detector using UsageEvents over the last 60 seconds.
     * Useful on OEMs where AccessibilityWindowInfo temporarily reports null during animations.
     */
    suspend fun getCurrentForegroundPackage(): String? = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission()) return@withContext null
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@withContext null

        val now = System.currentTimeMillis()
        val events = usageStatsManager.queryEvents(now - 60_000L, now)
        val event = UsageEvents.Event()
        var latestResumedPkg: String? = null
        var latestResumedTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            @Suppress("DEPRECATION")
            val isResumed = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            if (isResumed) {
                if (event.timeStamp >= latestResumedTime) {
                    latestResumedTime = event.timeStamp
                    latestResumedPkg = pkg
                }
            }
        }
        latestResumedPkg
    }
}
