package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.FocusBlockApp
import com.example.MainActivity
import com.example.data.local.AppListMode
import com.example.data.local.PomodoroScheduleEntity
import com.example.data.repository.FocusRepository
import com.example.widget.FocusStatusWidgetProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Exact AlarmManager scheduler and background phase-transition driver for Auto-Start Pomodoro Alarms.
 *
 * - Schedules each enabled [PomodoroScheduleEntity] so Pomodoro starts automatically at the user's
 *   chosen time (even when the app is closed or the device is in Doze).
 * - Also schedules exact phase-transition wake alarms (`ACTION_POMODORO_PHASE_TICK`) whenever a
 *   Pomodoro session is running so FOCUS -> BREAK -> NEXT_FOCUS -> COMPLETED runs reliably in the
 *   background without requiring the app UI to stay open.
 */
object PomodoroScheduleScheduler {

    private const val TAG = "PomodoroScheduler"

    const val ACTION_POMODORO_SCHEDULE_TRIGGER = "com.aistudio.focusblock.ACTION_POMODORO_SCHEDULE_TRIGGER"
    const val ACTION_POMODORO_PHASE_TICK = "com.aistudio.focusblock.ACTION_POMODORO_PHASE_TICK"
    const val EXTRA_POMODORO_SCHEDULE_ID = "extra_pomodoro_schedule_id"

    private const val SCHEDULE_REQUEST_CODE_OFFSET = 400_000
    private const val PHASE_TICK_REQUEST_CODE = 499_999

    fun computeNextTriggerMillis(
        schedule: PomodoroScheduleEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val repeatDays = schedule.daysOfWeek
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDays.isEmpty()) {
            if (base.timeInMillis <= nowMillis) {
                base.add(Calendar.DAY_OF_YEAR, 1)
            }
            return base.timeInMillis
        }

        for (dayOffset in 0..7) {
            val candidate = (base.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val isoDay = calendarDayToIso(candidate.get(Calendar.DAY_OF_WEEK))
            if (isoDay in repeatDays && candidate.timeInMillis > nowMillis) {
                return candidate.timeInMillis
            }
        }

        return base.apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
    }

    private fun calendarDayToIso(calDay: Int): Int = when (calDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    fun formatDaysShort(days: Set<Int>, isEnglish: Boolean = false): String {
        if (days.isEmpty()) return if (isEnglish) "Once" else "한 번"
        if (days.size == 7) return if (isEnglish) "Daily" else "매일"
        if (days == setOf(1, 2, 3, 4, 5)) return if (isEnglish) "Weekdays" else "평일"
        if (days == setOf(6, 7)) return if (isEnglish) "Weekends" else "주말"
        val labels = if (isEnglish) {
            mapOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
        } else {
            mapOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
        }
        return days.sorted().mapNotNull { labels[it] }.joinToString("·")
    }

    fun scheduleAlarm(
        context: Context,
        schedule: PomodoroScheduleEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        cancelAlarm(context, schedule.id)
        if (!schedule.isEnabled || schedule.id <= 0L) return null

        val triggerAtMillis = computeNextTriggerMillis(schedule, nowMillis)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return null
        val triggerPi = buildSchedulePendingIntent(context, schedule.id)
        val showIntent = PendingIntent.getActivity(
            context,
            SCHEDULE_REQUEST_CODE_OFFSET + schedule.id.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactOrFallback(alarmManager, triggerAtMillis, triggerPi, showIntent)
        return triggerAtMillis
    }

    fun cancelAlarm(context: Context, scheduleId: Long) {
        if (scheduleId <= 0L) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerPi = buildSchedulePendingIntent(context, scheduleId)
        runCatching { alarmManager.cancel(triggerPi) }
        triggerPi.cancel()
    }

    suspend fun rescheduleAllEnabled(context: Context, repository: FocusRepository) {
        val enabled = repository.getEnabledPomodoroSchedules()
        val now = System.currentTimeMillis()
        for (schedule in enabled) {
            scheduleAlarm(context, schedule, now)
        }
        val activePomodoro = repository.getPomodoroStateSnapshot()
        if (activePomodoro.isCurrentlyRunning(now)) {
            schedulePhaseTransition(context, activePomodoro.phaseEndTimeMillis)
        } else {
            cancelPhaseTransition(context)
        }
    }

    fun schedulePhaseTransition(context: Context, phaseEndTimeMillis: Long) {
        cancelPhaseTransition(context)
        if (phaseEndTimeMillis <= System.currentTimeMillis()) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val tickPi = buildPhaseTickPendingIntent(context)
        val showIntent = PendingIntent.getActivity(
            context,
            PHASE_TICK_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(alarmManager, phaseEndTimeMillis, tickPi, showIntent)
    }

    fun cancelPhaseTransition(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val tickPi = buildPhaseTickPendingIntent(context)
        runCatching { alarmManager.cancel(tickPi) }
        tickPi.cancel()
    }

    private fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        triggerPi: PendingIntent,
        showIntent: PendingIntent
    ) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canExact) {
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                alarmManager.setAlarmClock(info, triggerPi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, triggerPi)
            }
        } catch (err: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to setAndAllowWhileIdle: ${err.message}")
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, triggerPi)
            }
        }
    }

    /**
     * Triggered automatically when a scheduled Pomodoro alarm fires.
     * Resolves the chosen blocking rule, starts the Pomodoro session, ensures the blocking guard
     * service is active, posts the active notification, and schedules the next phase transition.
     */
    suspend fun executeScheduledPomodoro(
        app: FocusBlockApp,
        scheduleId: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val schedule = app.repository.getPomodoroScheduleById(scheduleId) ?: return false
        if (!schedule.isEnabled) return false

        app.repository.markPomodoroScheduleTriggered(schedule.id, nowMillis)
        if (schedule.isRepeating) {
            scheduleAlarm(app, schedule, nowMillis + 60_000L)
        } else {
            app.repository.setPomodoroScheduleEnabled(schedule.id, false)
        }

        val profiles = app.repository.getAllProfiles()
        val matchedProfile = if (schedule.selectedProfileId > 0L) {
            profiles.firstOrNull { it.id == schedule.selectedProfileId }
        } else {
            null
        }
        val quickBlock = app.repository.getQuickBlockStateSnapshot()

        val resolvedProfileId = matchedProfile?.id ?: -1L
        val resolvedRuleName = matchedProfile?.name?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: schedule.ruleName.trim()
        val mode = matchedProfile?.parsedListMode ?: quickBlock.parsedListMode
        val packages = matchedProfile?.packageSet ?: quickBlock.selectedPackages

        if (mode == AppListMode.BLOCKLIST && packages.isEmpty()) {
            Log.w(TAG, "Scheduled Pomodoro #$scheduleId skipped: target rule has no apps to block")
            return false
        }

        val started = PomodoroCycleEngine.createStartedState(
            focusMinutes = schedule.focusMinutes,
            breakMinutes = schedule.breakMinutes,
            totalCycles = schedule.totalCycles,
            nowMillis = nowMillis,
            selectedProfileId = resolvedProfileId,
            ruleName = resolvedRuleName,
            rulePackagesCsv = packages.sorted().joinToString(","),
            ruleListMode = mode
        )
        app.repository.savePomodoroState(started)
        schedulePhaseTransition(app, started.phaseEndTimeMillis)

        val permStatus = app.usageStatsProvider.checkPermissionStatus()
        if (permStatus.usageAccessGranted) {
            FocusGuardForegroundService.start(app)
        }
        val endStr = SimpleDateFormat("HH:mm", Locale.KOREA)
            .format(Date(started.phaseEndTimeMillis))
        val ruleLabel = schedule.label.ifBlank { started.displayRuleName(isEnglish = false) }
        val cycleText = PomodoroCycleEngine.formatCycleProgress(1, started.totalCycles, isEnglish = false)
        app.notificationHelper.showQuickBlockActive(
            packages.size,
            mode,
            "$endStr (자동 뽀모도로 · $ruleLabel $cycleText)"
        )
        FocusStatusWidgetProvider.requestUpdate(app)
        FocusQuickTileService.requestTileRefresh(app)
        return true
    }

    /**
     * Advances an active Pomodoro session in the background when a FOCUS or BREAK phase expires.
     */
    suspend fun handlePhaseTick(
        app: FocusBlockApp,
        nowMillis: Long = System.currentTimeMillis()
    ): PomodoroTransitionKind {
        val current = app.repository.getPomodoroStateSnapshot()
        if (!current.isActive) return PomodoroTransitionKind.NONE

        val step = PomodoroCycleEngine.evaluateStep(current, nowMillis)
        if (step.transition == PomodoroTransitionKind.NONE) {
            if (current.phaseEndTimeMillis > nowMillis) {
                schedulePhaseTransition(app, current.phaseEndTimeMillis)
            }
            return PomodoroTransitionKind.NONE
        }

        app.repository.savePomodoroState(step.nextState)
        val quick = app.repository.getQuickBlockStateSnapshot()

        when (step.transition) {
            PomodoroTransitionKind.ENTERED_BREAK -> {
                schedulePhaseTransition(app, step.nextState.phaseEndTimeMillis)
                if (!quick.isCurrentlyRunning(nowMillis)) {
                    app.notificationHelper.cancelQuickBlockNotification()
                }
            }

            PomodoroTransitionKind.ENTERED_NEXT_FOCUS -> {
                schedulePhaseTransition(app, step.nextState.phaseEndTimeMillis)
                val permStatus = app.usageStatsProvider.checkPermissionStatus()
                if (permStatus.usageAccessGranted) {
                    FocusGuardForegroundService.start(app)
                }
                val endStr = SimpleDateFormat("HH:mm", Locale.KOREA)
                    .format(Date(step.nextState.phaseEndTimeMillis))
                val ruleLabel = step.nextState.displayRuleName(isEnglish = false)
                val cycleText = PomodoroCycleEngine.formatCycleProgress(
                    step.nextState.currentCycle,
                    step.nextState.totalCycles,
                    isEnglish = false
                )
                app.notificationHelper.showQuickBlockActive(
                    step.nextState.rulePackages.size,
                    step.nextState.parsedRuleListMode,
                    "$endStr (뽀모도로 · $ruleLabel $cycleText)"
                )
            }

            PomodoroTransitionKind.COMPLETED_ALL_CYCLES -> {
                cancelPhaseTransition(app)
                if (!quick.isCurrentlyRunning(nowMillis)) {
                    app.notificationHelper.cancelQuickBlockNotification()
                }
            }

            PomodoroTransitionKind.NONE -> Unit
        }

        FocusStatusWidgetProvider.requestUpdate(app)
        FocusQuickTileService.requestTileRefresh(app)
        return step.transition
    }

    private fun buildSchedulePendingIntent(context: Context, scheduleId: Long): PendingIntent {
        val intent = Intent(context, EarphoneAlarmReceiver::class.java).apply {
            action = ACTION_POMODORO_SCHEDULE_TRIGGER
            putExtra(EXTRA_POMODORO_SCHEDULE_ID, scheduleId)
        }
        return PendingIntent.getBroadcast(
            context,
            SCHEDULE_REQUEST_CODE_OFFSET + scheduleId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPhaseTickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, EarphoneAlarmReceiver::class.java).apply {
            action = ACTION_POMODORO_PHASE_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            PHASE_TICK_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
