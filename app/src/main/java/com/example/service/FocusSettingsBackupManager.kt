package com.example.service

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.local.AlarmVibrationPattern
import com.example.data.local.AppColorTheme
import com.example.data.local.AppLanguage
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.local.AppListMode
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.AppThemeMode
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.local.EarphoneTimerStateEntity
import com.example.data.local.FocusHomeTheme
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.HomeBackgroundMode
import com.example.data.local.HomeFolderEntity
import com.example.data.local.PomodoroScheduleEntity
import com.example.data.local.WebsiteGuardConfigEntity
import com.example.data.local.WebsiteRuleType
import com.example.data.repository.FocusRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SettingsBackupSummary(
    val quickBlockAppsCount: Int,
    val globalAllowlistCount: Int,
    val profilesCount: Int,
    val websitesCount: Int,
    val alarmsCount: Int,
    val homeFoldersCount: Int = 0,
    val appLaunchRoutinesCount: Int = 0,
    val pomodoroSchedulesCount: Int = 0,
    val hasContextTriggers: Boolean = false,
    val hasCustomPreferences: Boolean = false,
    val hasCustomTimerPrefs: Boolean = false
) {
    val hasAnyUserSettings: Boolean
        get() = quickBlockAppsCount > 0 ||
            profilesCount > 0 ||
            websitesCount > 0 ||
            alarmsCount > 0 ||
            homeFoldersCount > 0 ||
            appLaunchRoutinesCount > 0 ||
            pomodoroSchedulesCount > 0 ||
            hasContextTriggers ||
            hasCustomPreferences ||
            hasCustomTimerPrefs
}

/**
 * Automatic, zero-interaction settings snapshot & self-healing recovery manager.
 *
 * - On every settings change, atomically mirrors all manual settings (Quick Block apps/mode,
 *   Global Allowlist, Schedules/Limits, Website rules & config, Earphone Alarms) into
 *   `filesDir/focus_settings_snapshot.json` (which survives in-place updates and is explicitly
 *   included in Android Auto Backup & Device Transfer rules).
 * - On startup and after `ACTION_MY_PACKAGE_REPLACED` (app update), checks existing Room DB
 *   first (never overwriting existing data), and automatically restores from the snapshot file
 *   if the DB was unexpectedly empty.
 */
object FocusSettingsBackupManager {

    private const val TAG = "FocusAutoBackup"
    private const val BACKUP_SCHEMA_VERSION = 1
    private const val MAX_BACKUP_FILE_BYTES = 4 * 1024 * 1024
    const val AUTO_SNAPSHOT_FILENAME = "focus_settings_snapshot.json"
    private const val AUTO_SNAPSHOT_TMP_FILENAME = "focus_settings_snapshot.json.tmp"

    private val snapshotMutex = Mutex()

    fun buildSuggestedBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
        return "FocusBlock_Backup_${stamp}.json"
    }

    fun getSnapshotFile(context: Context): File =
        File(context.applicationContext.filesDir, AUTO_SNAPSHOT_FILENAME)

    /**
     * Atomically writes the latest manual settings snapshot to internal storage so updates
     * and Android Auto Backup always have an up-to-date, crash-safe mirror.
     */
    suspend fun saveAutoSnapshot(context: Context, repository: FocusRepository): SettingsBackupSummary? {
        return snapshotMutex.withLock {
            runCatching {
                val (json, summary) = exportToJson(repository)
                val targetFile = getSnapshotFile(context)
                val tmpFile = File(targetFile.parentFile, AUTO_SNAPSHOT_TMP_FILENAME)
                tmpFile.writeText(json, Charsets.UTF_8)
                if (!tmpFile.renameTo(targetFile)) {
                    targetFile.writeText(json, Charsets.UTF_8)
                    tmpFile.delete()
                }
                summary
            }.onFailure { err ->
                Log.w(TAG, "Auto snapshot save skipped: ${err.message}")
            }.getOrNull()
        }
    }

    /**
     * Checks existing Room data on app start or update:
     * - If Room already contains any user settings, keeps them untouched and refreshes the snapshot.
     * - If Room is empty AND an existing snapshot file has saved user settings, automatically
     *   restores all of them silently without any manual user action.
     */
    suspend fun verifyAndAutoRestoreIfNeeded(
        context: Context,
        repository: FocusRepository
    ): Boolean {
        return snapshotMutex.withLock {
            runCatching {
                val hasDbData = hasExistingUserDataInDb(repository)
                val snapshotFile = getSnapshotFile(context)

                if (hasDbData) {
                    // Existing DB settings are intact — keep snapshot synchronized.
                    if (!snapshotFile.exists()) {
                        val (json, _) = exportToJson(repository)
                        snapshotFile.writeText(json, Charsets.UTF_8)
                    }
                    return@runCatching false
                }

                if (!snapshotFile.exists() || snapshotFile.length() == 0L) {
                    return@runCatching false
                }

                val jsonText = snapshotFile.readText(Charsets.UTF_8)
                val summary = importFromJson(repository, jsonText)
                Log.i(
                    TAG,
                    "Auto-restored settings from snapshot: apps=${summary.quickBlockAppsCount}, " +
                        "profiles=${summary.profilesCount}, sites=${summary.websitesCount}, alarms=${summary.alarmsCount}"
                )
                summary.hasAnyUserSettings || summary.globalAllowlistCount > 0
            }.onFailure { err ->
                Log.w(TAG, "Auto restore check failed: ${err.message}")
            }.getOrDefault(false)
        }
    }

    private suspend fun hasExistingUserDataInDb(repository: FocusRepository): Boolean {
        val quick = repository.getQuickBlockStateSnapshot()
        if (quick.selectedPackages.isNotEmpty() || quick.isActive) return true
        if (repository.getAllProfiles().isNotEmpty()) return true
        if (repository.getAllBlockedWebsites().isNotEmpty()) return true
        if (repository.getAllEarphoneAlarms().isNotEmpty()) return true
        if (repository.getAllAppLaunchRoutines().isNotEmpty()) return true
        if (repository.getAllPomodoroSchedules().isNotEmpty()) return true
        if (repository.getAllHomeFolders().isNotEmpty()) return true
        val webCfg = repository.getWebsiteGuardConfigSnapshot()
        if (webCfg.isEnabled) return true
        val prefs = repository.getAppPreferencesSnapshot()
        if (prefs.themeMode != AppThemeMode.SYSTEM.name ||
            prefs.colorTheme != AppColorTheme.COBALT.name ||
            prefs.lightColorTheme.isNotBlank() ||
            prefs.focusHomeTheme != FocusHomeTheme.MIDNIGHT.name ||
            prefs.homeBackgroundMode != HomeBackgroundMode.FOLLOW_APP_THEME.name ||
            prefs.homeBackgroundImagePath.isNotBlank() ||
            prefs.customHomeColorHex.isNotBlank() ||
            prefs.appLanguage != AppLanguage.SYSTEM.name
        ) {
            return true
        }
        if (repository.getContextTriggerConfigSnapshot().hasAnyTriggerEnabled) return true
        val timer = repository.getEarphoneTimerStateSnapshot()
        if (isCustomTimerPrefs(timer)) return true
        return false
    }

    private fun isCustomTimerPrefs(timer: EarphoneTimerStateEntity): Boolean {
        val def = EarphoneTimerStateEntity()
        return timer.label != def.label ||
            timer.totalDurationMillis != def.totalDurationMillis ||
            timer.earphoneOnly != def.earphoneOnly ||
            timer.ringInSilentOrVibrate != def.ringInSilentOrVibrate ||
            timer.vibrateWhenSoundSuppressed != def.vibrateWhenSoundSuppressed ||
            timer.volumePercent != def.volumePercent ||
            timer.vibrationEnabled != def.vibrationEnabled ||
            timer.vibrationPattern != def.vibrationPattern
    }

    suspend fun exportToJson(repository: FocusRepository): Pair<String, SettingsBackupSummary> {
        val quick = repository.getQuickBlockStateSnapshot()
        val allowlist = repository.getGlobalAllowlistSnapshot()
        val profiles = repository.getAllProfiles()
        val webConfig = repository.getWebsiteGuardConfigSnapshot()
        val websites = repository.getAllBlockedWebsites()
        val alarms = repository.getAllEarphoneAlarms()
        val routines = repository.getAllAppLaunchRoutines()
        val pomodoroSchedules = repository.getAllPomodoroSchedules()
        val appPrefs = repository.getAppPreferencesSnapshot()
        val homeFolders = repository.getAllHomeFolders()
        val contextTriggers = repository.getContextTriggerConfigSnapshot()
        val earphoneTimer = repository.getEarphoneTimerStateSnapshot()

        val root = JSONObject().apply {
            put("app", "FocusBlock")
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())

            put(
                "quickBlock",
                JSONObject().apply {
                    put("selectedPackagesCsv", quick.selectedPackagesCsv)
                    put("listMode", quick.listMode)
                }
            )

            put(
                "globalAllowlist",
                JSONObject().apply {
                    put("allowedPackagesCsv", allowlist.allowedPackagesCsv)
                    put("defaultsInitialized", allowlist.defaultsInitialized)
                }
            )

            put(
                "profiles",
                JSONArray().apply {
                    for (p in profiles) {
                        put(
                            JSONObject().apply {
                                put("name", p.name)
                                put("triggerType", p.triggerType)
                                put("listMode", p.listMode)
                                put("isEnabled", p.isEnabled)
                                put("packageNamesCsv", p.packageNamesCsv)
                                put("daysOfWeekCsv", p.daysOfWeekCsv)
                                put("startHour", p.startHour)
                                put("startMinute", p.startMinute)
                                put("endHour", p.endHour)
                                put("endMinute", p.endMinute)
                                put("dailyLimitMinutes", p.dailyLimitMinutes)
                                put("createdAt", p.createdAt)
                            }
                        )
                    }
                }
            )

            put(
                "websiteGuardConfig",
                JSONObject().apply {
                    put("isEnabled", webConfig.isEnabled)
                    put("blockDohResolvers", webConfig.blockDohResolvers)
                    put("blockBypassApps", webConfig.blockBypassApps)
                    put("blockBrowserUrlBar", webConfig.blockBrowserUrlBar)
                }
            )

            put(
                "blockedWebsites",
                JSONArray().apply {
                    for (w in websites) {
                        put(
                            JSONObject().apply {
                                put("pattern", w.pattern)
                                put("ruleType", w.ruleType)
                                put("label", w.label)
                                put("isEnabled", w.isEnabled)
                                put("createdAt", w.createdAt)
                            }
                        )
                    }
                }
            )

            put(
                "earphoneAlarms",
                JSONArray().apply {
                    for (a in alarms) {
                        put(
                            JSONObject().apply {
                                put("label", a.label)
                                put("hour", a.hour)
                                put("minute", a.minute)
                                put("daysOfWeekCsv", a.daysOfWeekCsv)
                                put("isEnabled", a.isEnabled)
                                put("earphoneOnly", a.earphoneOnly)
                                put("ringInSilentOrVibrate", a.ringInSilentOrVibrate)
                                put("vibrateWhenSoundSuppressed", a.vibrateWhenSoundSuppressed)
                                put("soundUri", a.soundUri)
                                put("soundTitle", a.soundTitle)
                                put("volumePercent", a.volumePercent)
                                put("vibrationEnabled", a.vibrationEnabled)
                                put("vibrationIntensity", a.vibrationIntensity)
                                put("vibrationPattern", a.vibrationPattern)
                                put("snoozeMinutes", a.snoozeMinutes)
                                put("createdAt", a.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "appPreferences",
                JSONObject().apply {
                    put("themeMode", appPrefs.themeMode)
                    put("colorTheme", appPrefs.colorTheme)
                    put("lightColorTheme", appPrefs.lightColorTheme)
                    put("focusHomeTheme", appPrefs.focusHomeTheme)
                    put("showBlockedInHome", appPrefs.showBlockedInHome)
                    put("autoCategorizeNewApps", appPrefs.autoCategorizeNewApps)
                    put("homeBackgroundMode", appPrefs.homeBackgroundMode)
                    put("homeBackgroundImagePath", appPrefs.homeBackgroundImagePath)
                    put("homeBackgroundDimAlpha", appPrefs.homeBackgroundDimAlpha.toDouble())
                    put("customHomeColorHex", appPrefs.customHomeColorHex)
                    put("appLanguage", appPrefs.appLanguage)
                }
            )

            put(
                "appLaunchRoutines",
                JSONArray().apply {
                    for (r in routines) {
                        put(
                            JSONObject().apply {
                                put("label", r.label)
                                put("targetPackageName", r.targetPackageName)
                                put("targetAppName", r.targetAppName)
                                put("targetUrl", r.targetUrl)
                                put("hour", r.hour)
                                put("minute", r.minute)
                                put("daysOfWeekCsv", r.daysOfWeekCsv)
                                put("isEnabled", r.isEnabled)
                                put("wakeScreenWhenLocked", r.wakeScreenWhenLocked)
                                put("createdAt", r.createdAt)
                            }
                        )
                    }
                }
            )

            put(
                "pomodoroSchedules",
                JSONArray().apply {
                    for (s in pomodoroSchedules) {
                        put(
                            JSONObject().apply {
                                put("label", s.label)
                                put("hour", s.hour)
                                put("minute", s.minute)
                                put("daysOfWeekCsv", s.daysOfWeekCsv)
                                put("focusMinutes", s.focusMinutes)
                                put("breakMinutes", s.breakMinutes)
                                put("totalCycles", s.totalCycles)
                                put("selectedProfileId", s.selectedProfileId)
                                put("ruleName", s.ruleName)
                                put("isEnabled", s.isEnabled)
                                put("createdAt", s.createdAt)
                            }
                        )
                    }
                }
            )

            put(
                "homeFolders",
                JSONArray().apply {
                    for (f in homeFolders) {
                        put(
                            JSONObject().apply {
                                put("name", f.name)
                                put("packageNamesCsv", f.packageNamesCsv)
                                put("colorHex", f.colorHex)
                                put("sortOrder", f.sortOrder)
                                put("createdAt", f.createdAt)
                            }
                        )
                    }
                }
            )

            put(
                "contextTriggers",
                JSONObject().apply {
                    put("triggerOnChargingAtNight", contextTriggers.triggerOnChargingAtNight)
                    put("chargingNightStartHour", contextTriggers.chargingNightStartHour)
                    put("chargingNightEndHour", contextTriggers.chargingNightEndHour)
                    put("triggerOnEarphoneConnected", contextTriggers.triggerOnEarphoneConnected)
                    put("triggerOnWifiConnected", contextTriggers.triggerOnWifiConnected)
                    put("autoFocusDurationMinutes", contextTriggers.autoFocusDurationMinutes)
                }
            )

            put(
                "earphoneTimerPrefs",
                JSONObject().apply {
                    put("label", earphoneTimer.label)
                    put("totalDurationMillis", earphoneTimer.totalDurationMillis)
                    put("earphoneOnly", earphoneTimer.earphoneOnly)
                    put("ringInSilentOrVibrate", earphoneTimer.ringInSilentOrVibrate)
                    put("vibrateWhenSoundSuppressed", earphoneTimer.vibrateWhenSoundSuppressed)
                    put("volumePercent", earphoneTimer.volumePercent)
                    put("vibrationEnabled", earphoneTimer.vibrationEnabled)
                    put("vibrationPattern", earphoneTimer.vibrationPattern)
                }
            )

            put(
                "emergencyPassEligiblePackagesCsv",
                repository.getEmergencyPassStateSnapshot().eligiblePackagesCsv
            )
        }

        val summary = SettingsBackupSummary(
            quickBlockAppsCount = quick.selectedPackages.size,
            globalAllowlistCount = allowlist.allowedPackages.size,
            profilesCount = profiles.size,
            websitesCount = websites.size,
            alarmsCount = alarms.size,
            homeFoldersCount = homeFolders.size,
            appLaunchRoutinesCount = routines.size,
            pomodoroSchedulesCount = pomodoroSchedules.size,
            hasContextTriggers = contextTriggers.hasAnyTriggerEnabled,
            hasCustomPreferences = appPrefs.themeMode != AppThemeMode.SYSTEM.name ||
                appPrefs.colorTheme != AppColorTheme.COBALT.name ||
                appPrefs.lightColorTheme.isNotBlank() ||
                appPrefs.focusHomeTheme != FocusHomeTheme.MIDNIGHT.name ||
                appPrefs.homeBackgroundMode != HomeBackgroundMode.FOLLOW_APP_THEME.name ||
                appPrefs.homeBackgroundImagePath.isNotBlank() ||
                appPrefs.customHomeColorHex.isNotBlank() ||
                appPrefs.appLanguage != AppLanguage.SYSTEM.name,
            hasCustomTimerPrefs = isCustomTimerPrefs(earphoneTimer)
        )
        return root.toString(2) to summary
    }

    suspend fun importFromJson(repository: FocusRepository, jsonText: String): SettingsBackupSummary {
        val root = JSONObject(jsonText)
        val appMarker = root.optString("app", "")
        require(appMarker == "FocusBlock" && root.has("schemaVersion")) {
            "포커스블록 백업 파일 형식이 아닙니다."
        }

        val currentQuick = repository.getQuickBlockStateSnapshot()
        val quickObj = root.optJSONObject("quickBlock")
        val restoredQuick = currentQuick.copy(
            selectedPackagesCsv = quickObj?.optString("selectedPackagesCsv", "") ?: "",
            listMode = AppListMode.fromStored(quickObj?.optString("listMode", "BLOCKLIST") ?: "BLOCKLIST").name
        )

        val allowObj = root.optJSONObject("globalAllowlist")
        val restoredAllowlist = GlobalAllowlistEntity(
            id = 1,
            allowedPackagesCsv = allowObj?.optString("allowedPackagesCsv", "") ?: "",
            defaultsInitialized = true
        )

        val profilesArray = root.optJSONArray("profiles") ?: JSONArray()
        val restoredProfiles = buildList {
            for (i in 0 until profilesArray.length()) {
                val obj = profilesArray.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                add(
                    BlockProfileEntity(
                        name = name,
                        triggerType = BlockTriggerType.fromStored(obj.optString("triggerType", "SCHEDULE")).name,
                        listMode = AppListMode.fromStored(obj.optString("listMode", "BLOCKLIST")).name,
                        isEnabled = obj.optBoolean("isEnabled", true),
                        packageNamesCsv = obj.optString("packageNamesCsv", ""),
                        daysOfWeekCsv = obj.optString("daysOfWeekCsv", "1,2,3,4,5"),
                        startHour = obj.optInt("startHour", 9).coerceIn(0, 23),
                        startMinute = obj.optInt("startMinute", 0).coerceIn(0, 59),
                        endHour = obj.optInt("endHour", 18).coerceIn(0, 23),
                        endMinute = obj.optInt("endMinute", 0).coerceIn(0, 59),
                        dailyLimitMinutes = obj.optInt("dailyLimitMinutes", 30).coerceAtLeast(1),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val webCfgObj = root.optJSONObject("websiteGuardConfig")
        val restoredWebConfig = WebsiteGuardConfigEntity(
            id = 1,
            isEnabled = webCfgObj?.optBoolean("isEnabled", false) ?: false,
            blockDohResolvers = webCfgObj?.optBoolean("blockDohResolvers", true) ?: true,
            blockBypassApps = webCfgObj?.optBoolean("blockBypassApps", true) ?: true,
            blockBrowserUrlBar = webCfgObj?.optBoolean("blockBrowserUrlBar", true) ?: true
        )

        val websitesArray = root.optJSONArray("blockedWebsites") ?: JSONArray()
        val restoredWebsites = buildList {
            for (i in 0 until websitesArray.length()) {
                val obj = websitesArray.optJSONObject(i) ?: continue
                val pattern = obj.optString("pattern", "").trim()
                if (pattern.length < 2) continue
                add(
                    BlockedWebsiteEntity(
                        pattern = pattern,
                        ruleType = WebsiteRuleType.fromStored(obj.optString("ruleType", "DOMAIN")).name,
                        label = obj.optString("label", pattern).ifBlank { pattern },
                        isEnabled = obj.optBoolean("isEnabled", true),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val alarmsArray = root.optJSONArray("earphoneAlarms") ?: JSONArray()
        val restoredAlarms = buildList {
            for (i in 0 until alarmsArray.length()) {
                val obj = alarmsArray.optJSONObject(i) ?: continue
                add(
                    EarphoneAlarmEntity(
                        label = obj.optString("label", ""),
                        hour = obj.optInt("hour", 7).coerceIn(0, 23),
                        minute = obj.optInt("minute", 30).coerceIn(0, 59),
                        daysOfWeekCsv = obj.optString("daysOfWeekCsv", ""),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        earphoneOnly = obj.optBoolean("earphoneOnly", true),
                        ringInSilentOrVibrate = obj.optBoolean("ringInSilentOrVibrate", false),
                        vibrateWhenSoundSuppressed = obj.optBoolean("vibrateWhenSoundSuppressed", true),
                        soundUri = obj.optString("soundUri", ""),
                        soundTitle = obj.optString("soundTitle", ""),
                        volumePercent = obj.optInt("volumePercent", 80).coerceIn(0, 100),
                        vibrationEnabled = obj.optBoolean("vibrationEnabled", true),
                        vibrationIntensity = obj.optInt("vibrationIntensity", 3).coerceIn(1, 4),
                        vibrationPattern = AlarmVibrationPattern.fromStored(
                            obj.optString("vibrationPattern", AlarmVibrationPattern.DEFAULT.name)
                        ).name,
                        snoozeMinutes = obj.optInt("snoozeMinutes", 5).coerceIn(0, 30),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val prefsObj = root.optJSONObject("appPreferences")
        val restoredPrefs = if (prefsObj != null) {
            val rawLightColor = prefsObj.optString("lightColorTheme", "").trim()
            AppPreferencesEntity(
                id = 1,
                themeMode = AppThemeMode.fromStored(prefsObj.optString("themeMode", AppThemeMode.SYSTEM.name)).name,
                colorTheme = AppColorTheme.fromStored(prefsObj.optString("colorTheme", AppColorTheme.COBALT.name)).name,
                lightColorTheme = if (rawLightColor.isBlank()) "" else AppColorTheme.fromStored(rawLightColor).name,
                focusHomeTheme = FocusHomeTheme.fromStored(
                    prefsObj.optString("focusHomeTheme", FocusHomeTheme.MIDNIGHT.name)
                ).name,
                showBlockedInHome = prefsObj.optBoolean("showBlockedInHome", false),
                autoCategorizeNewApps = prefsObj.optBoolean("autoCategorizeNewApps", false),
                homeBackgroundMode = HomeBackgroundMode.fromStored(
                    prefsObj.optString("homeBackgroundMode", HomeBackgroundMode.FOLLOW_APP_THEME.name)
                ).name,
                homeBackgroundImagePath = prefsObj.optString("homeBackgroundImagePath", ""),
                homeBackgroundDimAlpha = prefsObj.optDouble("homeBackgroundDimAlpha", 0.35).toFloat().coerceIn(0f, 0.75f),
                customHomeColorHex = prefsObj.optString("customHomeColorHex", ""),
                appLanguage = AppLanguage.fromStored(
                    prefsObj.optString("appLanguage", AppLanguage.SYSTEM.name)
                ).name
            )
        } else {
            null
        }

        val routinesArray = root.optJSONArray("appLaunchRoutines")
        val restoredRoutines: List<AppLaunchRoutineEntity>? = if (routinesArray != null) {
            buildList {
                for (i in 0 until routinesArray.length()) {
                    val obj = routinesArray.optJSONObject(i) ?: continue
                    val pkg = obj.optString("targetPackageName", obj.optString("packageName", "")).trim()
                    val url = obj.optString("targetUrl", obj.optString("url", "")).trim()
                    if (pkg.isEmpty() && url.isEmpty()) continue
                    val fallbackName = if (url.isNotEmpty()) {
                        AppRoutineScheduler.extractDisplayHost(url)
                    } else {
                        pkg
                    }
                    add(
                        AppLaunchRoutineEntity(
                            label = obj.optString("label", ""),
                            targetPackageName = pkg,
                            targetAppName = obj.optString("targetAppName", obj.optString("appName", fallbackName)),
                            targetUrl = url,
                            hour = obj.optInt("hour", 8).coerceIn(0, 23),
                            minute = obj.optInt("minute", 0).coerceIn(0, 59),
                            daysOfWeekCsv = obj.optString("daysOfWeekCsv", ""),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            wakeScreenWhenLocked = obj.optBoolean("wakeScreenWhenLocked", obj.optBoolean("wakeScreenOnLock", true)),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else {
            null
        }

        val foldersArray = root.optJSONArray("homeFolders")
        val restoredFolders: List<HomeFolderEntity>? = if (foldersArray != null) {
            buildList<HomeFolderEntity> {
                for (i in 0 until foldersArray.length()) {
                    val obj = foldersArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    add(
                        HomeFolderEntity(
                            name = name,
                            packageNamesCsv = obj.optString("packageNamesCsv", ""),
                            colorHex = obj.optString("colorHex", "#2558FF"),
                            sortOrder = obj.optInt("sortOrder", i),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else {
            null
        }

        val trigObj = root.optJSONObject("contextTriggers")
        val restoredTriggers = if (trigObj != null) {
            ContextTriggerConfigEntity(
                id = 1,
                triggerOnChargingAtNight = trigObj.optBoolean("triggerOnChargingAtNight", false),
                chargingNightStartHour = trigObj.optInt("chargingNightStartHour", 22).coerceIn(0, 23),
                chargingNightEndHour = trigObj.optInt("chargingNightEndHour", 7).coerceIn(0, 23),
                triggerOnEarphoneConnected = trigObj.optBoolean("triggerOnEarphoneConnected", false),
                triggerOnWifiConnected = trigObj.optBoolean("triggerOnWifiConnected", false),
                autoFocusDurationMinutes = trigObj.optInt("autoFocusDurationMinutes", 45).coerceIn(5, 240)
            )
        } else {
            null
        }

        val timerObj = root.optJSONObject("earphoneTimerPrefs")
        val restoredTimer = if (timerObj != null) {
            EarphoneTimerStateEntity(
                id = 1,
                label = timerObj.optString("label", ""),
                totalDurationMillis = timerObj.optLong("totalDurationMillis", 10 * 60_000L).coerceAtLeast(1_000L),
                earphoneOnly = timerObj.optBoolean("earphoneOnly", true),
                ringInSilentOrVibrate = timerObj.optBoolean("ringInSilentOrVibrate", false),
                vibrateWhenSoundSuppressed = timerObj.optBoolean("vibrateWhenSoundSuppressed", true),
                volumePercent = timerObj.optInt("volumePercent", 80).coerceIn(0, 100),
                vibrationEnabled = timerObj.optBoolean("vibrationEnabled", true),
                vibrationPattern = AlarmVibrationPattern.fromStored(
                    timerObj.optString("vibrationPattern", AlarmVibrationPattern.DEFAULT.name)
                ).name
            )
        } else {
            null
        }

        val restoredEmergencyEligibleCsv = if (root.has("emergencyPassEligiblePackagesCsv")) {
            root.optString("emergencyPassEligiblePackagesCsv", "")
        } else {
            null
        }

        val pomodoroArray = root.optJSONArray("pomodoroSchedules")
        val restoredPomodoroSchedules: List<PomodoroScheduleEntity>? = if (pomodoroArray != null) {
            buildList {
                for (i in 0 until pomodoroArray.length()) {
                    val obj = pomodoroArray.optJSONObject(i) ?: continue
                    add(
                        PomodoroScheduleEntity(
                            label = obj.optString("label", ""),
                            hour = obj.optInt("hour", 9).coerceIn(0, 23),
                            minute = obj.optInt("minute", 0).coerceIn(0, 59),
                            daysOfWeekCsv = obj.optString("daysOfWeekCsv", ""),
                            focusMinutes = obj.optInt("focusMinutes", 25).coerceIn(1, 180),
                            breakMinutes = obj.optInt("breakMinutes", 5).coerceIn(1, 60),
                            totalCycles = PomodoroCycleEngine.sanitizeCycles(obj.optInt("totalCycles", 4)),
                            selectedProfileId = obj.optLong("selectedProfileId", -1L),
                            ruleName = obj.optString("ruleName", ""),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else {
            null
        }

        repository.restoreAllFromBackup(
            quickBlock = restoredQuick,
            globalAllowlist = restoredAllowlist,
            profiles = restoredProfiles,
            websiteGuardConfig = restoredWebConfig,
            blockedWebsites = restoredWebsites,
            earphoneAlarms = restoredAlarms,
            appPreferences = restoredPrefs,
            homeFolders = restoredFolders,
            contextTriggerConfig = restoredTriggers,
            earphoneTimerState = restoredTimer,
            emergencyPassEligiblePackagesCsv = restoredEmergencyEligibleCsv,
            appLaunchRoutines = restoredRoutines,
            pomodoroSchedules = restoredPomodoroSchedules
        )

        return SettingsBackupSummary(
            quickBlockAppsCount = restoredQuick.selectedPackages.size,
            globalAllowlistCount = restoredAllowlist.allowedPackages.size,
            profilesCount = restoredProfiles.size,
            websitesCount = restoredWebsites.size,
            alarmsCount = restoredAlarms.size,
            homeFoldersCount = restoredFolders?.size ?: 0,
            appLaunchRoutinesCount = restoredRoutines?.size ?: 0,
            pomodoroSchedulesCount = restoredPomodoroSchedules?.size ?: 0,
            hasContextTriggers = restoredTriggers?.hasAnyTriggerEnabled == true,
            hasCustomPreferences = restoredPrefs != null && (
                restoredPrefs.themeMode != AppThemeMode.SYSTEM.name ||
                    restoredPrefs.colorTheme != AppColorTheme.COBALT.name ||
                    restoredPrefs.lightColorTheme.isNotBlank() ||
                    restoredPrefs.focusHomeTheme != FocusHomeTheme.MIDNIGHT.name ||
                    restoredPrefs.homeBackgroundMode != HomeBackgroundMode.FOLLOW_APP_THEME.name ||
                    restoredPrefs.homeBackgroundImagePath.isNotBlank() ||
                    restoredPrefs.customHomeColorHex.isNotBlank() ||
                    restoredPrefs.appLanguage != AppLanguage.SYSTEM.name
                ),
            hasCustomTimerPrefs = restoredTimer != null && isCustomTimerPrefs(restoredTimer)
        )
    }

    /**
     * Validates a FocusBlock backup JSON string and builds a [SettingsBackupSummary] preview
     * without mutating the database.
     */
    fun parseBackupPreview(jsonText: String): SettingsBackupSummary {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("백업 파일이 비어 있습니다.")
        }
        val root = try {
            JSONObject(trimmed)
        } catch (err: Exception) {
            throw IllegalArgumentException("올바른 JSON 백업 파일이 아닙니다.", err)
        }

        val appMarker = root.optString("app", "")
        val hasKnownSection = root.has("quickBlock") ||
            root.has("profiles") ||
            root.has("earphoneAlarms") ||
            root.has("appLaunchRoutines") ||
            root.has("pomodoroSchedules") ||
            root.has("homeFolders") ||
            root.has("blockedWebsites") ||
            root.has("appPreferences")
        if (appMarker != "FocusBlock" && !hasKnownSection) {
            throw IllegalArgumentException("포커스블록 설정 백업 파일이 아닙니다.")
        }

        val quickPackagesCount = root.optJSONObject("quickBlock")
            ?.optString("selectedPackagesCsv", "")
            ?.split(",")
            ?.map { it.trim() }
            ?.count { it.isNotEmpty() } ?: 0

        val allowlistCount = root.optJSONObject("globalAllowlist")
            ?.optString("allowedPackagesCsv", "")
            ?.split(",")
            ?.map { it.trim() }
            ?.count { it.isNotEmpty() } ?: 0

        val profilesArray = root.optJSONArray("profiles")
        val profilesCount = if (profilesArray != null) {
            (0 until profilesArray.length()).count { idx ->
                val obj = profilesArray.optJSONObject(idx)
                obj != null && obj.optString("name", "").trim().isNotEmpty()
            }
        } else 0

        val websitesArray = root.optJSONArray("blockedWebsites")
        val websitesCount = if (websitesArray != null) {
            (0 until websitesArray.length()).count { idx ->
                val obj = websitesArray.optJSONObject(idx)
                obj != null && obj.optString("pattern", "").trim().isNotEmpty()
            }
        } else 0

        val alarmsArray = root.optJSONArray("earphoneAlarms")
        val alarmsCount = if (alarmsArray != null) {
            (0 until alarmsArray.length()).count { idx ->
                alarmsArray.optJSONObject(idx) != null
            }
        } else 0

        val routinesArray = root.optJSONArray("appLaunchRoutines")
        val routinesCount = if (routinesArray != null) {
            (0 until routinesArray.length()).count { idx ->
                val obj = routinesArray.optJSONObject(idx)
                obj != null && (
                    obj.optString("targetPackageName", obj.optString("packageName", "")).trim().isNotEmpty() ||
                        obj.optString("targetUrl", obj.optString("url", "")).trim().isNotEmpty()
                    )
            }
        } else 0

        val foldersArray = root.optJSONArray("homeFolders")
        val foldersCount = if (foldersArray != null) {
            (0 until foldersArray.length()).count { idx ->
                val obj = foldersArray.optJSONObject(idx)
                obj != null && obj.optString("name", "").trim().isNotEmpty()
            }
        } else 0

        val trigObj = root.optJSONObject("contextTriggers")
        val hasContextTriggers = trigObj != null && (
            trigObj.optBoolean("triggerOnChargingAtNight", false) ||
                trigObj.optBoolean("triggerOnEarphoneConnected", false) ||
                trigObj.optBoolean("triggerOnWifiConnected", false)
            )

        val prefsObj = root.optJSONObject("appPreferences")
        val hasCustomPrefs = prefsObj != null && (
            prefsObj.optString("themeMode", AppThemeMode.SYSTEM.name) != AppThemeMode.SYSTEM.name ||
                prefsObj.optString("colorTheme", AppColorTheme.COBALT.name) != AppColorTheme.COBALT.name ||
                prefsObj.optString("lightColorTheme", "").isNotBlank() ||
                prefsObj.optString("focusHomeTheme", FocusHomeTheme.MIDNIGHT.name) != FocusHomeTheme.MIDNIGHT.name ||
                prefsObj.optString("homeBackgroundMode", HomeBackgroundMode.FOLLOW_APP_THEME.name) != HomeBackgroundMode.FOLLOW_APP_THEME.name ||
                prefsObj.optString("customHomeColorHex", "").isNotBlank() ||
                prefsObj.optString("appLanguage", AppLanguage.SYSTEM.name) != AppLanguage.SYSTEM.name
            )

        val timerObj = root.optJSONObject("earphoneTimerPrefs")
        val hasCustomTimer = timerObj != null && (
            timerObj.optString("label", "").isNotBlank() ||
                timerObj.optLong("totalDurationMillis", 10 * 60_000L) != 10 * 60_000L ||
                !timerObj.optBoolean("earphoneOnly", true) ||
                timerObj.optBoolean("ringInSilentOrVibrate", false) ||
                timerObj.optInt("volumePercent", 80) != 80
            )

        val pomodoroSchedulesArray = root.optJSONArray("pomodoroSchedules")
        val pomodoroSchedulesCount = if (pomodoroSchedulesArray != null) {
            (0 until pomodoroSchedulesArray.length()).count { idx ->
                pomodoroSchedulesArray.optJSONObject(idx) != null
            }
        } else 0

        return SettingsBackupSummary(
            quickBlockAppsCount = quickPackagesCount,
            globalAllowlistCount = allowlistCount,
            profilesCount = profilesCount,
            websitesCount = websitesCount,
            alarmsCount = alarmsCount,
            homeFoldersCount = foldersCount,
            appLaunchRoutinesCount = routinesCount,
            pomodoroSchedulesCount = pomodoroSchedulesCount,
            hasContextTriggers = hasContextTriggers,
            hasCustomPreferences = hasCustomPrefs,
            hasCustomTimerPrefs = hasCustomTimer
        )
    }

    /**
     * Exports all FocusBlock settings to a user-selected Storage Access Framework document URI.
     * Requires zero storage permissions.
     */
    suspend fun exportToUri(
        context: Context,
        repository: FocusRepository,
        uri: Uri
    ): SettingsBackupSummary = withContext(Dispatchers.IO) {
        val (json, summary) = exportToJson(repository)
        val output = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")
        }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("선택한 위치에 백업 파일을 쓸 수 없습니다.")
        output.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
            stream.flush()
        }
        summary
    }

    /**
     * Reads a UTF-8 JSON backup file from a Storage Access Framework document URI with a 4 MB cap.
     */
    suspend fun readBackupTextFromUri(
        context: Context,
        uri: Uri
    ): String = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("선택한 파일을 열 수 없습니다.")
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_BACKUP_FILE_BYTES) {
                    throw IllegalArgumentException("백업 파일 크기가 너무 큽니다 (최대 4MB).")
                }
                out.write(buffer, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    /**
     * Restores all settings from a validated backup JSON string, cancels previously scheduled
     * alarms & routines, refreshes the internal auto-snapshot, and reschedules all restored items.
     */
    suspend fun restoreFromJsonAndReschedule(
        context: Context,
        repository: FocusRepository,
        jsonText: String
    ): SettingsBackupSummary {
        parseBackupPreview(jsonText)
        val previousAlarms = repository.getAllEarphoneAlarms()
        val previousRoutines = repository.getAllAppLaunchRoutines()
        val previousPomodoros = repository.getAllPomodoroSchedules()
        previousAlarms.forEach { EarphoneAlarmScheduler.cancelAlarm(context, it.id) }
        previousRoutines.forEach { AppRoutineScheduler.cancelRoutine(context, it.id) }
        previousPomodoros.forEach { PomodoroScheduleScheduler.cancelAlarm(context, it.id) }

        val summary = importFromJson(repository, jsonText)
        saveAutoSnapshot(context, repository)
        EarphoneAlarmScheduler.rescheduleAllEnabled(context, repository)
        AppRoutineScheduler.rescheduleAllEnabled(context, repository)
        PomodoroScheduleScheduler.rescheduleAllEnabled(context, repository)
        return summary
    }
}
