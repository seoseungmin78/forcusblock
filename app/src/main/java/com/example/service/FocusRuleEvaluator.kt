package com.example.service

import com.example.data.local.AppListMode
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.local.PomodoroStateEntity
import com.example.data.local.QuickBlockStateEntity
import java.util.Calendar

data class BlockDecision(
    val isBlocked: Boolean,
    val ruleName: String = "",
    val detailText: String = "",
    val remainingMillis: Long = 0L
)

object FocusRuleEvaluator {

    /**
     * Evaluates whether [packageName] should be blocked right now.
     * Priority: Global Always-Allowed -> Quick Block -> Active Time Schedule / Daily Usage Limit.
     */
    fun evaluate(
        packageName: String,
        quickBlock: QuickBlockStateEntity,
        enabledProfiles: List<BlockProfileEntity>,
        todayUsageMillisForPackage: Long,
        nowMillis: Long = System.currentTimeMillis(),
        globalAllowedPackages: Set<String> = emptySet(),
        emergencyPassExemptPackage: String? = null,
        pomodoro: PomodoroStateEntity? = null
    ): BlockDecision {
        // 0. Highest-priority exemption: Global Always-Allowed apps or active Emergency Pass
        if (packageName in globalAllowedPackages) {
            return BlockDecision(isBlocked = false)
        }
        if (!emergencyPassExemptPackage.isNullOrBlank() && packageName == emergencyPassExemptPackage) {
            return BlockDecision(isBlocked = false)
        }

        // 1. Active Pomodoro Focus Phase (uses the specific rule selected for this Pomodoro)
        if (pomodoro != null &&
            pomodoro.isBlockingNow(nowMillis) &&
            isPackageTargetedByPomodoro(packageName, pomodoro)
        ) {
            val remaining = (pomodoro.phaseEndTimeMillis - nowMillis).coerceAtLeast(0L)
            val ruleLabel = pomodoro.displayRuleName(isEnglish = false)
            val detail = if (pomodoro.parsedRuleListMode == AppListMode.ALLOWLIST) {
                "뽀모도로 ${pomodoro.currentCycle}/${pomodoro.totalCycles}세트 · 허용 목록 외 앱입니다"
            } else {
                "뽀모도로 ${pomodoro.currentCycle}/${pomodoro.totalCycles}세트 집중 중입니다"
            }
            return BlockDecision(
                isBlocked = true,
                ruleName = "뽀모도로 · $ruleLabel",
                detailText = detail,
                remainingMillis = remaining
            )
        }

        // 2. Quick Block (supports both BLOCKLIST and ALLOWLIST)
        if (quickBlock.isCurrentlyRunning(nowMillis) &&
            isPackageTargetedByQuickBlock(packageName, quickBlock)
        ) {
            val remaining = (quickBlock.endTimeMillis - nowMillis).coerceAtLeast(0L)
            val detail = if (quickBlock.parsedListMode == AppListMode.ALLOWLIST) {
                "허용 목록에 포함되지 않은 앱입니다"
            } else {
                "집중 타이머 종료까지 잠시 쉬어가세요"
            }
            return BlockDecision(
                isBlocked = true,
                ruleName = "빠른 차단",
                detailText = detail,
                remainingMillis = remaining
            )
        }

        // 2. Time Schedules & Daily Limits (per-profile BLOCKLIST or ALLOWLIST)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isoDay = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val prevIsoDay = if (isoDay == 1) 7 else isoDay - 1
        val currentMinuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        for (profile in enabledProfiles) {
            if (!profile.isEnabled) continue
            if (!isPackageTargetedByProfile(packageName, profile)) continue

            when (profile.parsedTriggerType) {
                BlockTriggerType.SCHEDULE -> {
                    if (isScheduleActiveNow(profile, isoDay, prevIsoDay, currentMinuteOfDay)) {
                        val endLabel = formatTime(profile.endHour, profile.endMinute)
                        val remainingMs = computeRemainingScheduleMillis(
                            cal = cal,
                            endHour = profile.endHour,
                            endMinute = profile.endMinute
                        )
                        val detail = if (profile.parsedListMode == AppListMode.ALLOWLIST) {
                            "${endLabel}까지 허용 목록 외 앱이 차단됩니다"
                        } else {
                            "${endLabel}까지 예약된 집중 시간입니다"
                        }
                        return BlockDecision(
                            isBlocked = true,
                            ruleName = profile.name,
                            detailText = detail,
                            remainingMillis = remainingMs
                        )
                    }
                }

                BlockTriggerType.DAILY_LIMIT -> {
                    val limitMillis = profile.dailyLimitMinutes * 60_000L
                    if (limitMillis > 0 && todayUsageMillisForPackage >= limitMillis) {
                        val detail = if (profile.parsedListMode == AppListMode.ALLOWLIST) {
                            "허용 외 앱 일일 한도(${profile.dailyLimitMinutes}분)에 도달했어요"
                        } else {
                            "오늘 일일 한도(${profile.dailyLimitMinutes}분)를 모두 사용했어요"
                        }
                        return BlockDecision(
                            isBlocked = true,
                            ruleName = profile.name,
                            detailText = detail,
                            remainingMillis = 0L
                        )
                    }
                }
            }
        }

        return BlockDecision(isBlocked = false)
    }

    fun isPackageTargetedByQuickBlock(
        packageName: String,
        quickBlock: QuickBlockStateEntity
    ): Boolean {
        return when (quickBlock.parsedListMode) {
            AppListMode.BLOCKLIST -> packageName in quickBlock.selectedPackages
            AppListMode.ALLOWLIST -> packageName !in quickBlock.selectedPackages
        }
    }

    fun isPackageTargetedByPomodoro(
        packageName: String,
        pomodoro: PomodoroStateEntity
    ): Boolean {
        return when (pomodoro.parsedRuleListMode) {
            AppListMode.BLOCKLIST -> packageName in pomodoro.rulePackages
            AppListMode.ALLOWLIST -> packageName !in pomodoro.rulePackages
        }
    }

    fun isPackageTargetedByProfile(
        packageName: String,
        profile: BlockProfileEntity
    ): Boolean {
        return when (profile.parsedListMode) {
            AppListMode.BLOCKLIST -> packageName in profile.packageSet
            AppListMode.ALLOWLIST -> packageName !in profile.packageSet
        }
    }

    fun isScheduleActiveNow(
        profile: BlockProfileEntity,
        isoDay: Int,
        prevIsoDay: Int,
        currentMinuteOfDay: Int
    ): Boolean {
        val days = profile.activeDays
        if (days.isEmpty()) return false
        val startMin = profile.startHour * 60 + profile.startMinute
        val endMin = profile.endHour * 60 + profile.endMinute

        return if (startMin < endMin) {
            isoDay in days && currentMinuteOfDay in startMin until endMin
        } else if (startMin > endMin) {
            (isoDay in days && currentMinuteOfDay >= startMin) ||
                (prevIsoDay in days && currentMinuteOfDay < endMin)
        } else {
            isoDay in days
        }
    }

    fun isProfileCurrentlyActive(
        profile: BlockProfileEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!profile.isEnabled) return false
        if (profile.parsedTriggerType == BlockTriggerType.DAILY_LIMIT) return true
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isoDay = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val prevIsoDay = if (isoDay == 1) 7 else isoDay - 1
        val currentMinuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isScheduleActiveNow(profile, isoDay, prevIsoDay, currentMinuteOfDay)
    }

    private fun computeRemainingScheduleMillis(
        cal: Calendar,
        endHour: Int,
        endMinute: Int
    ): Long {
        val endCal = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, endHour)
            set(Calendar.MINUTE, endMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (endCal.timeInMillis <= cal.timeInMillis) {
            endCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (endCal.timeInMillis - cal.timeInMillis).coerceAtLeast(0L)
    }

    private fun calendarDayToIso(calendarDayOfWeek: Int): Int {
        return when (calendarDayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun formatTime(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

    fun formatDurationHms(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun formatKoreanDuration(millis: Long): String {
        val totalMinutes = (millis / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}시간 ${minutes}분"
            hours > 0 -> "${hours}시간"
            minutes > 0 -> "${minutes}분"
            millis > 0 -> "1분 미만"
            else -> "0분"
        }
    }
}
