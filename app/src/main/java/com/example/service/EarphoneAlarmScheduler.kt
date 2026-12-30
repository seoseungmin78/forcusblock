package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.repository.FocusRepository

/**
 * Schedules and cancels exact Earphone Alarms via Android AlarmManager.
 */
object EarphoneAlarmScheduler {

    const val ACTION_EARPHONE_ALARM_TRIGGER = "com.aistudio.focusblock.ACTION_EARPHONE_ALARM_TRIGGER"
    const val ACTION_EARPHONE_TIMER_TRIGGER = "com.aistudio.focusblock.ACTION_EARPHONE_TIMER_TRIGGER"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"

    private const val SNOOZE_REQUEST_CODE_OFFSET = 100_000
    private const val TIMER_REQUEST_CODE = 200_001

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAlarm(
        context: Context,
        alarm: EarphoneAlarmEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        cancelAlarm(context, alarm.id)
        if (!alarm.isEnabled) return null

        val triggerAtMillis = EarphoneAlarmDecisionEngine.computeNextTriggerMillis(alarm, nowMillis)
        scheduleInternal(
            context = context,
            alarmId = alarm.id,
            triggerAtMillis = triggerAtMillis,
            isSnooze = false
        )
        return triggerAtMillis
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Long,
        snoozeMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val triggerAtMillis = nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
        scheduleInternal(
            context = context,
            alarmId = alarmId,
            triggerAtMillis = triggerAtMillis,
            isSnooze = true
        )
        return triggerAtMillis
    }

    fun cancelAlarm(context: Context, alarmId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(buildTriggerPendingIntent(context, alarmId, isSnooze = false))
        alarmManager.cancel(buildTriggerPendingIntent(context, alarmId, isSnooze = true))
    }

    fun scheduleTimer(
        context: Context,
        triggerAtMillis: Long
    ) {
        cancelTimer(context)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildTimerTriggerPendingIntent(context)
        val showIntent = PendingIntent.getActivity(
            context,
            TIMER_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms(context)) {
            runCatching {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    pendingIntent
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelTimer(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(buildTimerTriggerPendingIntent(context))
    }

    suspend fun rescheduleAllEnabled(context: Context, repository: FocusRepository) {
        val enabled = repository.getEnabledEarphoneAlarms()
        val now = System.currentTimeMillis()
        for (alarm in enabled) {
            scheduleAlarm(context, alarm, now)
        }
        val timer = repository.getEarphoneTimerStateSnapshot()
        if (timer.isCurrentlyRunning(now)) {
            scheduleTimer(context, timer.endTimeMillis)
        }
    }

    private fun scheduleInternal(
        context: Context,
        alarmId: Long,
        triggerAtMillis: Long,
        isSnooze: Boolean
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildTriggerPendingIntent(context, alarmId, isSnooze)
        val showIntent = PendingIntent.getActivity(
            context,
            alarmId.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms(context)) {
            runCatching {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    pendingIntent
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun buildTriggerPendingIntent(
        context: Context,
        alarmId: Long,
        isSnooze: Boolean
    ): PendingIntent {
        val intent = Intent(context, EarphoneAlarmReceiver::class.java).apply {
            action = ACTION_EARPHONE_ALARM_TRIGGER
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        val reqCode = alarmId.toInt() + if (isSnooze) SNOOZE_REQUEST_CODE_OFFSET else 0
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildTimerTriggerPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, EarphoneAlarmReceiver::class.java).apply {
            action = ACTION_EARPHONE_TIMER_TRIGGER
        }
        return PendingIntent.getBroadcast(
            context,
            TIMER_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
