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
    val overlayGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val guardServiceRunning: Boolean = false,
    val dnsVpnRunning: Boolean = false,
    val vpnPermissionPrepared: Boolean = false,
    val privateDnsMode: String = ""
) {
    /**
     * Blocking works reliably whenever EITHER:
     * 1. Usage Access + Overlay Shield are granted (Foreground Watchdog engine — works even without Accessibility), OR
     * 2. Accessibility Service is actively connected (instant event engine + TYPE_ACCESSIBILITY_OVERLAY).
     */
    val canBlockReliably: Boolean
        get() = (usageAccessGranted && overlayGranted) || accessibilityServiceConnected

    val coreBlockingReady: Boolean
        get() = usageAccessGranted && overlayGranted

    val isPrivateDnsStrictOrAuto: Boolean
        get() = privateDnsMode.equals("hostname", ignoreCase = true) ||
            privateDnsMode.equals("opportunistic", ignoreCase = true)
}

class UsageStatsProvider(
    private val context: Context,
    private val appsProvider: InstalledAppsProvider
) {
    fun checkPermissionStatus(
        isServiceConnected: Boolean = FocusBlockAccessibilityService.isConnectedFlow.value,
        isGuardRunning: Boolean = com.example.service.FocusGuardForegroundService.isRunningFlow.value,
        isDnsVpnRunning: Boolean = com.example.service.FocusDnsVpnService.isRunningFlow.value
    ): SystemPermissionStatus {
        val enabledInSystem = isAccessibilityServiceEnabled()
        val vpnPrepared = runCatching { android.net.VpnService.prepare(context) == null }.getOrDefault(false)
        val privateDns = runCatching {
            Settings.Global.getString(context.contentResolver, "private_dns_mode").orEmpty()
        }.getOrDefault("")
        return SystemPermissionStatus(
            accessibilityEnabled = enabledInSystem || isServiceConnected,
            accessibilityServiceConnected = isServiceConnected,
            usageAccessGranted = hasUsageStatsPermission(),
            overlayGranted = hasOverlayPermission(),
            notificationsGranted = hasNotificationPermission(),
            guardServiceRunning = isGuardRunning,
            dnsVpnRunning = isDnsVpnRunning,
            vpnPermissionPrepared = vpnPrepared,
            privateDnsMode = privateDns
        )
    }

    fun hasOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(context)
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
     * Reliable foreground app detector using UsageEvents.
     * Scans 10 minutes first (fast), falling back to 60 minutes for long-running apps.
     */
    suspend fun getCurrentForegroundPackage(): String? = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission()) return@withContext null
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@withContext null

        val now = System.currentTimeMillis()
        queryLatestResumedPackage(usageStatsManager, now - 600_000L, now)
            ?: queryLatestResumedPackage(usageStatsManager, now - 3_600_000L, now)
    }

    private fun queryLatestResumedPackage(
        usageStatsManager: UsageStatsManager,
        startMillis: Long,
        endMillis: Long
    ): String? {
        val events = usageStatsManager.queryEvents(startMillis, endMillis) ?: return null
        val event = UsageEvents.Event()
        var latestResumedPkg: String? = null
        var latestResumedTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg == "com.android.systemui" || pkg == "android") continue
            @Suppress("DEPRECATION")
            val isResumed = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            if (isResumed && event.timeStamp >= latestResumedTime) {
                latestResumedTime = event.timeStamp
                latestResumedPkg = pkg
            }
        }
        return latestResumedPkg
    }
}
