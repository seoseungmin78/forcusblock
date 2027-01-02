package com.example.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RoutineLaunchActivity
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.repository.FocusRepository
import java.util.Calendar

/**
 * Exact scheduler and lockscreen-capable launcher for scheduled App Launch Routines.
 *
 * Uses AlarmManager.setAlarmClock (exempt from Doze and grants BAL exemption) plus a
 * high-priority FullScreenIntent notification + RoutineLaunchActivity (showWhenLocked +
 * turnScreenOn + KeyguardManager.requestDismissKeyguard) so scheduled routines wake the
 * screen and launch the target app reliably even when the screen is locked.
 */
object AppRoutineScheduler {

    private const val TAG = "AppRoutineScheduler"

    const val ACTION_APP_ROUTINE_TRIGGER = "com.aistudio.focusblock.ACTION_APP_ROUTINE_TRIGGER"
    const val EXTRA_ROUTINE_ID = "extra_routine_id"

    const val CHANNEL_ID = "focus_block_app_routines"
    private const val ROUTINE_REQUEST_CODE_OFFSET = 300_000
    private const val ROUTINE_NOTIF_ID_OFFSET = 5200

    /**
     * Validates and normalizes a user-entered URL for scheduled link auto-launch.
     * Automatically prepends `https://` when no scheme is provided, and strictly restricts
     * schemes to `http` / `https` with a valid host to prevent unsafe intent/javascript URIs.
     */
    fun normalizeRoutineUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

        val lower = trimmed.lowercase()
        val hasScheme = lower.contains("://")
        val hasColonBeforeSlash = lower.substringBefore("/").contains(":")
        if (!hasScheme && hasColonBeforeSlash) {
            // Reject schemes like javascript:, file:, data:, mailto:, tel:
            val beforeColon = lower.substringBefore(":")
            if (beforeColon.all { it.isLetter() || it == '+' || it == '-' || it == '.' } &&
                !beforeColon.contains(".")
            ) {
                return null
            }
        }

        val withScheme = when {
            lower.startsWith("https://") -> "https://" + trimmed.substring(8)
            lower.startsWith("http://") -> "http://" + trimmed.substring(7)
            hasScheme -> return null
            else -> "https://$trimmed"
        }

        val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty()) return null
        val validHost = host.equals("localhost", ignoreCase = true) ||
            (host.contains(".") && !host.startsWith(".") && !host.endsWith(".") && !host.contains(".."))
        if (!validHost) return null

        return withScheme
    }

    fun extractDisplayHost(url: String): String {
        val parsedHost = runCatching { Uri.parse(url).host }.getOrNull()
        val candidate = parsedHost
            ?.removePrefix("www.")
            ?.trim()
            .orEmpty()
        if (candidate.isNotEmpty()) return candidate
        return url
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .ifBlank { url }
    }

    fun computeNextTriggerMillis(
        routine: AppLaunchRoutineEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val repeatDays = routine.daysOfWeek
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, routine.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, routine.minute.coerceIn(0, 59))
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

    fun formatDaysShort(days: Set<Int>): String {
        if (days.isEmpty()) return "1회 실행"
        if (days.size == 7) return "매일"
        if (days == setOf(1, 2, 3, 4, 5)) return "평일"
        if (days == setOf(6, 7)) return "주말"
        val labels = mapOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
        return days.sorted().mapNotNull { labels[it] }.joinToString("·")
    }

    fun scheduleRoutine(
        context: Context,
        routine: AppLaunchRoutineEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        cancelRoutine(context, routine.id)
        if (!routine.isEnabled || !routine.hasValidTarget) return null

        val triggerAtMillis = computeNextTriggerMillis(routine, nowMillis)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return null
        val triggerPi = buildTriggerPendingIntent(context, routine.id)
        val showIntent = PendingIntent.getActivity(
            context,
            ROUTINE_REQUEST_CODE_OFFSET + routine.id.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (EarphoneAlarmScheduler.canScheduleExactAlarms(context)) {
            runCatching {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    triggerPi
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    triggerPi
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                triggerPi
            )
        }
        return triggerAtMillis
    }

    fun cancelRoutine(context: Context, routineId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(buildTriggerPendingIntent(context, routineId))
    }

    suspend fun rescheduleAllEnabled(context: Context, repository: FocusRepository) {
        val enabled = repository.getEnabledAppLaunchRoutines()
        val now = System.currentTimeMillis()
        for (routine in enabled) {
            scheduleRoutine(context, routine, now)
        }
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "자동 앱 실행 루틴",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "지정한 시간에 잠금 화면을 깨우고 선택한 앱을 자동으로 실행합니다"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun notificationIdFor(routineId: Long): Int =
        ROUTINE_NOTIF_ID_OFFSET + (routineId.toInt() and 0x3FF)

    fun cancelRoutineNotification(context: Context, routineId: Long) {
        runCatching {
            NotificationManagerCompat.from(context.applicationContext)
                .cancel(notificationIdFor(routineId))
        }
    }

    /**
     * Wakes the screen if locked and launches [RoutineLaunchActivity] via both direct activity
     * start and high-priority FullScreenIntent notification so lockscreen execution works across
     * Android 7–16.
     */
    fun triggerRoutineExecution(context: Context, routine: AppLaunchRoutineEntity) {
        val appContext = context.applicationContext
        if (!routine.hasValidTarget) return

        ensureNotificationChannel(appContext)

        // Acquire a brief CPU/screen wake lock while RoutineLaunchActivity initializes
        val pm = appContext.getSystemService(PowerManager::class.java)
        val wakeLock = runCatching {
            @Suppress("DEPRECATION")
            val flags = if (routine.wakeScreenWhenLocked) {
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE
            } else {
                PowerManager.PARTIAL_WAKE_LOCK
            }
            pm?.newWakeLock(flags, "FocusBlock:AppRoutineWake")?.apply {
                setReferenceCounted(false)
                acquire(8_000L)
            }
        }.getOrNull()

        val launchIntent = Intent(appContext, RoutineLaunchActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(RoutineLaunchActivity.EXTRA_ROUTINE_ID, routine.id)
            putExtra(RoutineLaunchActivity.EXTRA_ROUTINE_LABEL, routine.label)
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_PACKAGE, routine.targetPackageName)
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_APP_NAME, routine.displayTargetTitle)
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_URL, routine.targetUrl)
            putExtra(RoutineLaunchActivity.EXTRA_HOUR, routine.hour)
            putExtra(RoutineLaunchActivity.EXTRA_MINUTE, routine.minute)
            putExtra(RoutineLaunchActivity.EXTRA_WAKE_WHEN_LOCKED, routine.wakeScreenWhenLocked)
        }

        val fullScreenPi = PendingIntent.getActivity(
            appContext,
            notificationIdFor(routine.id),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val targetDisplay = routine.displayTargetTitle
        val actionVerb = if (routine.isLinkRoutine) "링크 열기" else "자동 실행"
        val title = routine.label.ifBlank { "$targetDisplay $actionVerb" }
        val timeText = EarphoneAlarmDecisionEngine.formatFullKoreanTime(routine.hour, routine.minute)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("$timeText 루틴 · $targetDisplay 실행 중")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(30_000L)
            .setContentIntent(fullScreenPi)
            .apply {
                if (routine.wakeScreenWhenLocked) {
                    setFullScreenIntent(fullScreenPi, true)
                }
            }
            .build()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                NotificationManagerCompat.from(appContext)
                    .notify(notificationIdFor(routine.id), notification)
            } catch (err: SecurityException) {
                Log.w(TAG, "Routine notification skipped due to missing permission: ${err.message}")
            }
        }

        // Direct launch attempt (succeeds immediately when unlocked or with Overlay/Accessibility/AlarmClock exemption)
        runCatching {
            appContext.startActivity(launchIntent)
        }.onFailure { err ->
            Log.w(TAG, "Direct RoutineLaunchActivity start deferred to FullScreenIntent: ${err.message}")
        }

        // Release wakeLock safely if still held after handoff
        runCatching {
            if (wakeLock?.isHeld == true && !routine.wakeScreenWhenLocked) {
                wakeLock.release()
            }
        }
    }

    private fun buildTriggerPendingIntent(context: Context, routineId: Long): PendingIntent {
        val intent = Intent(context, EarphoneAlarmReceiver::class.java).apply {
            action = ACTION_APP_ROUTINE_TRIGGER
            putExtra(EXTRA_ROUTINE_ID, routineId)
        }
        return PendingIntent.getBroadcast(
            context,
            ROUTINE_REQUEST_CODE_OFFSET + routineId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
