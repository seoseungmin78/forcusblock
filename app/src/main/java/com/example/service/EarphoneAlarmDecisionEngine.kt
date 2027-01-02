package com.example.service

import com.example.data.local.AlarmVibrationPattern
import com.example.data.local.EarphoneAlarmEntity
import java.util.Calendar
import java.util.Locale

enum class RingerModeState(val displayName: String) {
    NORMAL("벨소리 모드"),
    VIBRATE("진동 모드"),
    SILENT("무음 모드")
}

data class AlarmOutputDecision(
    val shouldPlaySound: Boolean,
    val useEarphoneOnlyMediaStream: Boolean,
    val shouldVibrate: Boolean,
    val suppressedByUnpluggedEarphone: Boolean,
    val suppressedBySilentOrVibrateMode: Boolean,
    val suppressedByActiveCall: Boolean = false,
    val statusBadgeText: String
)

enum class LiveSoundTransitionAction {
    KEEP,
    STOP_SOUND,
    START_OR_SWITCH_TO_EARPHONE_MEDIA,
    START_OR_SWITCH_TO_SPEAKER_ALARM
}

enum class LiveVibrationTransitionAction {
    KEEP,
    START_VIBRATION,
    STOP_VIBRATION
}

data class LiveRingingTransition(
    val soundAction: LiveSoundTransitionAction,
    val vibrationAction: LiveVibrationTransitionAction,
    val nextDecision: AlarmOutputDecision,
    val statusBadgeText: String
)

/**
 * Pure, framework-independent decision, dynamic call/earphone/speaker transition, and
 * scheduling math for Earphone Alarms.
 */
object EarphoneAlarmDecisionEngine {

    fun evaluateAlarmOutput(
        alarm: EarphoneAlarmEntity,
        isEarphoneConnected: Boolean,
        ringerMode: RingerModeState,
        isInCall: Boolean = false
    ): AlarmOutputDecision {
        if (isInCall) {
            return AlarmOutputDecision(
                shouldPlaySound = false,
                useEarphoneOnlyMediaStream = isEarphoneConnected,
                shouldVibrate = false,
                suppressedByUnpluggedEarphone = false,
                suppressedBySilentOrVibrateMode = false,
                suppressedByActiveCall = true,
                statusBadgeText = "통화 중 · 알람 소리·진동 일시 정지"
            )
        }

        val blockedByUnplugged = alarm.earphoneOnly && !isEarphoneConnected
        // When earphones are connected, alarm audio routes exclusively to earphones (USAGE_MEDIA)
        // and always plays regardless of Silent or Vibrate mode. The silent/vibrate suppression
        // toggle applies only when ringing through the phone speaker (unplugged).
        val blockedByRingerMode = !isEarphoneConnected &&
            ringerMode != RingerModeState.NORMAL &&
            !alarm.ringInSilentOrVibrate
        val shouldPlaySound = !blockedByUnplugged && !blockedByRingerMode && alarm.clampedVolumePercent > 0

        // CRITICAL: On Android, USAGE_ALARM intentionally plays out of BOTH the phone speaker
        // and headphones simultaneously. When earphones are connected, we route via USAGE_MEDIA
        // so sound plays EXCLUSIVELY through the earphones with zero speaker leak.
        val useEarphoneOnlyMediaStream = isEarphoneConnected

        val shouldVibrate = when {
            !alarm.vibrationEnabled -> false
            shouldPlaySound -> true
            else -> alarm.vibrateWhenSoundSuppressed
        }

        val statusBadgeText = when {
            shouldPlaySound && isEarphoneConnected -> "이어폰으로 단독 재생 중"
            shouldPlaySound && !isEarphoneConnected -> "스피커로 알람 재생 중"
            blockedByUnplugged && shouldVibrate -> "이어폰 미연결 · 소리 차단 (진동만 울림)"
            blockedByUnplugged -> "이어폰 미연결 · 소리 완전 차단됨"
            blockedByRingerMode && shouldVibrate -> "${ringerMode.displayName} · 소리 차단 (진동만 울림)"
            blockedByRingerMode -> "${ringerMode.displayName} · 소리 차단됨"
            alarm.clampedVolumePercent == 0 && shouldVibrate -> "음량 0% · 진동만 울림"
            else -> "무음 알림 표시 중"
        }

        return AlarmOutputDecision(
            shouldPlaySound = shouldPlaySound,
            useEarphoneOnlyMediaStream = useEarphoneOnlyMediaStream,
            shouldVibrate = shouldVibrate,
            suppressedByUnpluggedEarphone = blockedByUnplugged,
            suppressedBySilentOrVibrateMode = blockedByRingerMode,
            suppressedByActiveCall = false,
            statusBadgeText = statusBadgeText
        )
    }

    /**
     * Computes exact audio/vibration actions whenever earphone connection, phone call state,
     * audio focus, or ringer mode changes WHILE an alarm is actively ringing:
     *
     * 1) Call starts (or AudioFocus lost) -> immediately stops sound & vibration.
     * 2) Call ends -> automatically resumes sound/vibration if conditions allow.
     * 3) Earphone unplugged while ringing (earphoneOnly=true) -> immediately stops sound (zero speaker leak).
     * 4) Earphone plugged in while ringing silently (earphoneOnly=true) -> starts sound exclusively on earphones.
     * 5) Earphone unplugged while ringing (earphoneOnly=false) -> switches stream from USAGE_MEDIA to USAGE_ALARM.
     * 6) Earphone plugged in while ringing on speaker (earphoneOnly=false) -> switches stream from USAGE_ALARM to USAGE_MEDIA.
     * 7) Ringer mode toggled mid-ring -> affects speaker playback according to alarm.ringInSilentOrVibrate;
     *    earphone playback always continues regardless of Silent/Vibrate mode.
     */
    fun computeLiveRingingTransition(
        alarm: EarphoneAlarmEntity,
        isEarphoneConnected: Boolean,
        ringerMode: RingerModeState,
        isInCall: Boolean,
        isAudioFocusLost: Boolean,
        wasSoundPlaying: Boolean,
        wasUsingMediaStream: Boolean,
        wasVibrating: Boolean
    ): LiveRingingTransition {
        val callOrFocusBlocked = isInCall || isAudioFocusLost
        val next = evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = isEarphoneConnected,
            ringerMode = ringerMode,
            isInCall = callOrFocusBlocked
        )

        val soundAction = when {
            !next.shouldPlaySound && wasSoundPlaying -> LiveSoundTransitionAction.STOP_SOUND
            !next.shouldPlaySound -> LiveSoundTransitionAction.KEEP
            !wasSoundPlaying -> {
                if (next.useEarphoneOnlyMediaStream) {
                    LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA
                } else {
                    LiveSoundTransitionAction.START_OR_SWITCH_TO_SPEAKER_ALARM
                }
            }
            next.useEarphoneOnlyMediaStream != wasUsingMediaStream -> {
                if (next.useEarphoneOnlyMediaStream) {
                    LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA
                } else {
                    LiveSoundTransitionAction.START_OR_SWITCH_TO_SPEAKER_ALARM
                }
            }
            else -> LiveSoundTransitionAction.KEEP
        }

        val vibrationAction = when {
            next.shouldVibrate && !wasVibrating -> LiveVibrationTransitionAction.START_VIBRATION
            !next.shouldVibrate && wasVibrating -> LiveVibrationTransitionAction.STOP_VIBRATION
            else -> LiveVibrationTransitionAction.KEEP
        }

        val badge = when {
            next.suppressedByActiveCall && isInCall -> "통화 중 · 알람 소리·진동 일시 정지"
            next.suppressedByActiveCall && isAudioFocusLost -> "다른 오디오/통화 감지 · 알람 일시 정지"
            soundAction == LiveSoundTransitionAction.STOP_SOUND && next.suppressedByUnpluggedEarphone ->
                "이어폰 분리 감지 · 스피커 누출 방지됨"
            soundAction == LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA && !wasSoundPlaying ->
                "이어폰 연결 감지 · 이어폰으로 재생 시작"
            soundAction == LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA && wasSoundPlaying ->
                "이어폰 연결 감지 · 이어폰 단독 재생 전환"
            soundAction == LiveSoundTransitionAction.START_OR_SWITCH_TO_SPEAKER_ALARM && wasSoundPlaying ->
                "이어폰 분리 · 스피커로 알람 전환"
            else -> next.statusBadgeText
        }

        return LiveRingingTransition(
            soundAction = soundAction,
            vibrationAction = vibrationAction,
            nextDecision = next,
            statusBadgeText = badge
        )
    }

    /**
     * Computes the exact next trigger timestamp in epoch millis strictly after [nowMillis].
     */
    fun computeNextTriggerMillis(
        alarm: EarphoneAlarmEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val repeatDays = alarm.repeatDays
        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, alarm.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, alarm.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDays.isEmpty()) {
            if (candidate.timeInMillis <= nowMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (dayOffset in 0..7) {
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            if (check.timeInMillis <= nowMillis) continue
            val isoDay = calendarDayToIso(check.get(Calendar.DAY_OF_WEEK))
            if (isoDay in repeatDays) {
                return check.timeInMillis
            }
        }

        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    fun calendarDayToIso(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    fun intensityLabel(level: Int): String = when (level.coerceIn(1, 4)) {
        1 -> "약하게"
        2 -> "보통"
        3 -> "강하게"
        else -> "최대"
    }

    fun intensityToAmplitude(level: Int): Int = when (level.coerceIn(1, 4)) {
        1 -> 65
        2 -> 130
        3 -> 195
        else -> 255
    }

    /**
     * Returns (timings, amplitudes) suitable for VibrationEffect.createWaveform(..., repeatIndex = 0).
     */
    fun buildVibrationWaveform(
        pattern: AlarmVibrationPattern,
        intensityLevel: Int
    ): Pair<LongArray, IntArray> {
        val amp = intensityToAmplitude(intensityLevel)
        val softAmp = (amp * 0.55f).toInt().coerceIn(30, 255)
        return when (pattern) {
            AlarmVibrationPattern.DEFAULT ->
                longArrayOf(0L, 450L, 450L) to intArrayOf(0, amp, 0)

            AlarmVibrationPattern.HEARTBEAT ->
                longArrayOf(0L, 160L, 110L, 260L, 700L) to intArrayOf(0, softAmp, 0, amp, 0)

            AlarmVibrationPattern.RAPID ->
                longArrayOf(0L, 140L, 100L, 140L, 100L, 140L, 520L) to intArrayOf(0, amp, 0, amp, 0, amp, 0)

            AlarmVibrationPattern.WAVE ->
                longArrayOf(0L, 220L, 80L, 380L, 80L, 220L, 550L) to intArrayOf(0, softAmp, 0, amp, 0, softAmp, 0)

            AlarmVibrationPattern.LONG ->
                longArrayOf(0L, 950L, 550L) to intArrayOf(0, amp, 0)
        }
    }

    fun formatAmPm(hour24: Int): String = if (hour24 < 12) "오전" else "오후"

    fun formatHour12(hour24: Int): Int {
        val mod = hour24.coerceIn(0, 23) % 12
        return if (mod == 0) 12 else mod
    }

    fun formatTime12Digits(hour24: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", formatHour12(hour24), minute.coerceIn(0, 59))

    fun formatFullKoreanTime(hour24: Int, minute: Int): String =
        "${formatAmPm(hour24)} ${formatTime12Digits(hour24, minute)}"

    fun formatRepeatDaysSummary(repeatDays: Set<Int>): String {
        if (repeatDays.isEmpty()) return "한 번만"
        if (repeatDays.size == 7) return "매일"
        if (repeatDays == setOf(1, 2, 3, 4, 5)) return "평일 (월~금)"
        if (repeatDays == setOf(6, 7)) return "주말 (토·일)"
        val labels = mapOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
        return repeatDays.sorted().mapNotNull { labels[it] }.joinToString(" · ")
    }

    fun formatCountdownUntil(targetMillis: Long, nowMillis: Long): String {
        val diff = (targetMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = ((diff + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60
        return when {
            days > 0 && hours > 0 -> "${days}일 ${hours}시간 후 울림"
            days > 0 -> "${days}일 후 울림"
            hours > 0 && mins > 0 -> "${hours}시간 ${mins}분 후 울림"
            hours > 0 -> "${hours}시간 후 울림"
            else -> "${mins}분 후 울림"
        }
    }

    fun describeConditionSummary(alarm: EarphoneAlarmEntity): String {
        return if (alarm.earphoneOnly) {
            "이어폰 연결 시 무음·진동 모드와 무관하게 이어폰으로만 울림 · 미연결 시 소리 차단"
        } else if (alarm.ringInSilentOrVibrate) {
            "이어폰 연결 시 이어폰 단독 재생 · 미연결 시 무음·진동에서도 스피커 울림"
        } else {
            "이어폰 연결 시 무음·진동 무관 단독 재생 · 미연결 시 무음·진동에서는 스피커 끔"
        }
    }
}
