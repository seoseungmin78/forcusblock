package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.repository.FocusRepository
import com.example.data.repository.InstalledAppsProvider
import com.example.data.repository.UsageStatsProvider
import com.example.service.AppRoutineScheduler
import com.example.service.BlockEnforcementEngine
import com.example.service.EarphoneAlarmScheduler
import com.example.service.FocusNotificationHelper
import com.example.service.FocusSettingsBackupManager
import com.example.service.PomodoroScheduleScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class FocusBlockApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set
    lateinit var repository: FocusRepository
        private set
    lateinit var appsProvider: InstalledAppsProvider
        private set
    lateinit var usageStatsProvider: UsageStatsProvider
        private set
    lateinit var notificationHelper: FocusNotificationHelper
        private set
    lateinit var enforcementEngine: BlockEnforcementEngine
        private set
    lateinit var contextTriggerManager: com.example.service.FocusContextTriggerManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = FocusRepository(database.focusDao())
        appsProvider = InstalledAppsProvider(this)
        usageStatsProvider = UsageStatsProvider(this, appsProvider)
        notificationHelper = FocusNotificationHelper(this)
        notificationHelper.ensureChannel()
        com.example.update.AppUpdateManager.ensureUpdateChannel(this)
        enforcementEngine = BlockEnforcementEngine(this)
        contextTriggerManager = com.example.service.FocusContextTriggerManager(this)
        contextTriggerManager.start()

        startAutomaticSettingsPreservation()
    }

    override fun onTerminate() {
        super.onTerminate()
        stopBackgroundPreservationForTesting()
    }

    internal fun stopBackgroundPreservationForTesting() {
        appScope.coroutineContext[kotlinx.coroutines.Job]?.cancelChildren()
    }

    /**
     * Automatically checks existing saved settings on startup/update, recovers silently if DB
     * was empty while a snapshot exists, and continuously mirrors manual changes to the
     * internal snapshot file without requiring any manual backup/restore action.
     */
    private fun startAutomaticSettingsPreservation() {
        appScope.launch {
            val restored = FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(
                context = this@FocusBlockApp,
                repository = repository
            )
            if (restored) {
                EarphoneAlarmScheduler.rescheduleAllEnabled(this@FocusBlockApp, repository)
                AppRoutineScheduler.rescheduleAllEnabled(this@FocusBlockApp, repository)
                PomodoroScheduleScheduler.rescheduleAllEnabled(this@FocusBlockApp, repository)
            }

            // Continuously mirror any manual setting change to focus_settings_snapshot.json
            val timerPrefsFlow = repository.earphoneTimerState
                .map {
                    it.copy(
                        isRunning = false,
                        isPaused = false,
                        endTimeMillis = 0L,
                        pausedRemainingMillis = 0L
                    )
                }
                .distinctUntilChanged()

            combine(
                repository.quickBlockState,
                repository.globalAllowlist,
                repository.profiles,
                repository.websiteGuardConfig,
                repository.blockedWebsites
            ) { quick, allow, profiles, webCfg, sites ->
                listOf(quick, allow, profiles, webCfg, sites)
            }.combine(
                combine(
                    repository.earphoneAlarms,
                    repository.appPreferences,
                    repository.homeFolders,
                    repository.contextTriggerConfig,
                    timerPrefsFlow
                ) { alarms, prefs, folders, triggers, timerPrefs ->
                    listOf(alarms, prefs, folders, triggers, timerPrefs)
                }
            ) { core, extra ->
                core to extra
            }.combine(repository.appLaunchRoutines) { pair, routines ->
                pair to routines
            }.combine(repository.pomodoroSchedules) { triple, pomodoroSchedules ->
                triple to pomodoroSchedules
            }
                .drop(1)
                .collect {
                    delay(400)
                    FocusSettingsBackupManager.saveAutoSnapshot(this@FocusBlockApp, repository)
                }
        }
    }
}
