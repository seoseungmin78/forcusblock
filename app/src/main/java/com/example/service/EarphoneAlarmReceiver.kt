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

                        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                            val now = System.currentTimeMillis()
                            val quick = app.repository.getQuickBlockStateSnapshot()
                            val hasActiveRules = quick.isCurrentlyRunning(now) ||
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
