package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

const val APP_CATEGORY_UNDEFINED = -1

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val appCategory: Int = APP_CATEGORY_UNDEFINED,
    val isGameFlag: Boolean = false,
    val isPreinstalled: Boolean = isSystemApp
)

class InstalledAppsProvider(private val context: Context) {
    private val iconCache = ConcurrentHashMap<String, Drawable>()

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }

        val seen = HashSet<String>()
        val results = mutableListOf<InstalledAppInfo>()
        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == selfPkg || !seen.add(pkg)) continue
            val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
            val appInfo = info.activityInfo.applicationInfo
            val isPreinstalled = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isSystem = isPreinstalled &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val appCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appInfo.category
            } else {
                APP_CATEGORY_UNDEFINED
            }
            @Suppress("DEPRECATION")
            val isLegacyGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            val isGame = isLegacyGame ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appCategory == ApplicationInfo.CATEGORY_GAME)

            results.add(
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isSystemApp = isSystem,
                    appCategory = appCategory,
                    isGameFlag = isGame,
                    isPreinstalled = isPreinstalled
                )
            )
        }

        results.sortedBy { it.appName.lowercase() }
    }

    fun getAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    fun getAppIcon(packageName: String): Drawable? {
        iconCache[packageName]?.let { return it }
        return try {
            val icon = context.packageManager.getApplicationIcon(packageName)
            iconCache[packageName] = icon
            icon
        } catch (_: Exception) {
            null
        }
    }

    fun getDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        return resolveDefaultPackageForIntent(intent)
    }

    /**
     * Dynamically detects the device's real Phone (Dialer), SMS (Messages), and Settings
     * packages using standard Android APIs and scoped intents (no hardcoded OEM assumptions).
     */
    suspend fun resolveDefaultEssentialPackages(): Set<String> = withContext(Dispatchers.IO) {
        val essentials = linkedSetOf<String>()

        // 1. Default Phone / Dialer
        runCatching {
            val telecom = context.getSystemService(android.telecom.TelecomManager::class.java)
            telecom?.defaultDialerPackage
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { essentials.add(it) }
            ?: resolveDefaultPackageForIntent(Intent(Intent.ACTION_DIAL))?.let { essentials.add(it) }

        // 2. Default SMS / Messaging
        runCatching {
            android.provider.Telephony.Sms.getDefaultSmsPackage(context)
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { essentials.add(it) }
            ?: resolveDefaultPackageForIntent(
                Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))
            )?.let { essentials.add(it) }

        // 3. System Settings
        resolveDefaultPackageForIntent(
            Intent(android.provider.Settings.ACTION_SETTINGS)
        )?.let { essentials.add(it) }

        essentials.remove(context.packageName)
        essentials
    }

    private fun resolveDefaultPackageForIntent(intent: Intent): String? {
        val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolveInfo?.activityInfo?.packageName?.takeIf {
            it.isNotBlank() && it != "android"
        }
    }
}
