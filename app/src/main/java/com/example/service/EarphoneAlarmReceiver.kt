package com.example.service

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.example.FocusBlockApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives exact alarm triggers and reschedules all enabled alarms (plus active blocking
 * services) after device reboot, in-place app updates, time changes, or permission grants.
 */
class EarphoneAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            EarphoneAlarmScheduler.ACTION_EARPHONE_ALARM_TRIGGER -> {
                val alarmId = intent.getLongExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, -1L)
                val isSnooze = intent.getBooleanExtra(EarphoneAlarmScheduler.EXTRA_IS_SNOOZE, false)
                if (alarmId > 0L) {
                    EarphoneAlarmRingingService.startRinging(context, alarmId, isSnooze)
                }
            }

            EarphoneAlarmScheduler.ACTION_EARPHONE_TIMER_TRIGGER -> {
                EarphoneAlarmRingingService.startTimerRinging(context)
            }

            AppRoutineScheduler.ACTION_APP_ROUTINE_TRIGGER -> {
                val routineId = intent.getLongExtra(AppRoutineScheduler.EXTRA_ROUTINE_ID, -1L)
                if (routineId > 0L) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val app = context.applicationContext as? FocusBlockApp ?: return@launch
                            val routine = app.repository.getAppLaunchRoutineById(routineId) ?: return@launch
                            if (!routine.isEnabled) return@launch
                            val now = System.currentTimeMillis()
                            app.repository.markAppLaunchRoutineExecuted(routine.id, now)
                            if (routine.isRepeating) {
                                // Schedule next repeating day slightly in the future
                                AppRoutineScheduler.scheduleRoutine(app, routine, now + 60_000L)
                            } else {
                                app.repository.setAppLaunchRoutineEnabled(routine.id, false)
                            }
                            AppRoutineScheduler.triggerRoutineExecution(app, routine)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            PomodoroScheduleScheduler.ACTION_POMODORO_SCHEDULE_TRIGGER -> {
                val scheduleId = intent.getLongExtra(PomodoroScheduleScheduler.EXTRA_POMODORO_SCHEDULE_ID, -1L)
                if (scheduleId > 0L) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val app = context.applicationContext as? FocusBlockApp ?: return@launch
                            PomodoroScheduleScheduler.executeScheduledPomodoro(app, scheduleId)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            PomodoroScheduleScheduler.ACTION_POMODORO_PHASE_TICK -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val app = context.applicationContext as? FocusBlockApp ?: return@launch
                        PomodoroScheduleScheduler.handlePhaseTick(app)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val app = context.applicationContext as? FocusBlockApp ?: return@launch
                        FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(app, app.repository)
                        EarphoneAlarmScheduler.rescheduleAllEnabled(app, app.repository)
                        AppRoutineScheduler.rescheduleAllEnabled(app, app.repository)
                        PomodoroScheduleScheduler.rescheduleAllEnabled(app, app.repository)

                        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                            val now = System.currentTimeMillis()
                            val quick = app.repository.getQuickBlockStateSnapshot()
                            val pomodoro = app.repository.getPomodoroStateSnapshot()
                            val hasActiveRules = quick.isCurrentlyRunning(now) ||
                                pomodoro.isBlockingNow(now) ||
                                app.repository.getEnabledProfiles().isNotEmpty()
                            if (hasActiveRules) {
                                FocusGuardForegroundService.start(app)
                            }
                            val webCfg = app.repository.getWebsiteGuardConfigSnapshot()
                            if (webCfg.isEnabled && runCatching { VpnService.prepare(app) }.getOrNull() == null) {
                                FocusDnsVpnService.start(app)
                            }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
