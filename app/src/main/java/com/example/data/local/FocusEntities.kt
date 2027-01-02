package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BlockTriggerType {
    SCHEDULE,
    DAILY_LIMIT;

    companion object {
        fun fromStored(value: String): BlockTriggerType =
            entries.firstOrNull { it.name == value } ?: SCHEDULE
    }
}

enum class AppListMode {
    BLOCKLIST,
    ALLOWLIST;

    companion object {
        fun fromStored(value: String): AppListMode =
            entries.firstOrNull { it.name == value } ?: BLOCKLIST
    }
}

@Entity(tableName = "block_profiles")
data class BlockProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val triggerType: String = BlockTriggerType.SCHEDULE.name,
    val listMode: String = AppListMode.BLOCKLIST.name,
    val isEnabled: Boolean = true,
    val packageNamesCsv: String = "",
    val daysOfWeekCsv: String = "1,2,3,4,5",
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val endHour: Int = 18,
    val endMinute: Int = 0,
    val dailyLimitMinutes: Int = 30,
    val createdAt: Long = System.currentTimeMillis()
) {
    val parsedTriggerType: BlockTriggerType
        get() = BlockTriggerType.fromStored(triggerType)

    val parsedListMode: AppListMode
        get() = AppListMode.fromStored(listMode)

    val packageSet: Set<String>
        get() = packageNamesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    /** ISO-style days: 1 = Mon .. 7 = Sun */
    val activeDays: Set<Int>
        get() = daysOfWeekCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
}

@Entity(tableName = "quick_block_state")
data class QuickBlockStateEntity(
    @PrimaryKey val id: Int = 1,
    val isActive: Boolean = false,
    val endTimeMillis: Long = 0L,
    val totalDurationMillis: Long = 0L,
    val selectedPackagesCsv: String = "",
    val listMode: String = AppListMode.BLOCKLIST.name
) {
    val parsedListMode: AppListMode
        get() = AppListMode.fromStored(listMode)

    val selectedPackages: Set<String>
        get() = selectedPackagesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun isCurrentlyRunning(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isActive && endTimeMillis > nowMillis
}

@Entity(tableName = "global_allowlist")
data class GlobalAllowlistEntity(
    @PrimaryKey val id: Int = 1,
    val allowedPackagesCsv: String = "",
    val defaultsInitialized: Boolean = false
) {
    val allowedPackages: Set<String>
        get() = allowedPackagesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
}

@Entity(tableName = "strict_mode_state")
data class StrictModeEntity(
    @PrimaryKey val id: Int = 1,
    val isActive: Boolean = false,
    val endTimeMillis: Long = 0L,
    val totalDurationMillis: Long = 0L,
    val lockProfiles: Boolean = true,
    val lockQuickBlock: Boolean = true,
    val enforceMindfulPause: Boolean = true,
    val preventTampering: Boolean = true
) {
    fun isCurrentlyLocked(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isActive && endTimeMillis > nowMillis
}

@Entity(tableName = "block_events")
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val ruleName: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class WebsiteRuleType {
    DOMAIN,
    KEYWORD;

    companion object {
        fun fromStored(value: String): WebsiteRuleType =
            entries.firstOrNull { it.name == value } ?: DOMAIN
    }
}

@Entity(tableName = "blocked_websites")
data class BlockedWebsiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val ruleType: String = WebsiteRuleType.DOMAIN.name,
    val label: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    val parsedRuleType: WebsiteRuleType
        get() = WebsiteRuleType.fromStored(ruleType)
}

@Entity(tableName = "website_guard_config")
data class WebsiteGuardConfigEntity(
    @PrimaryKey val id: Int = 1,
    val isEnabled: Boolean = false,
    val blockDohResolvers: Boolean = true,
    val blockBypassApps: Boolean = true,
    val blockBrowserUrlBar: Boolean = true
)

enum class AlarmVibrationPattern(val displayName: String) {
    DEFAULT("기본"),
    HEARTBEAT("심장박동"),
    RAPID("빠른 연속"),
    WAVE("부드러운 파동"),
    LONG("길게 울림");

    companion object {
        fun fromStored(value: String): AlarmVibrationPattern =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

@Entity(tableName = "earphone_alarms")
data class EarphoneAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val hour: Int = 7,
    val minute: Int = 30,
    val daysOfWeekCsv: String = "",
    val isEnabled: Boolean = true,
    val earphoneOnly: Boolean = true,
    val ringInSilentOrVibrate: Boolean = false,
    val vibrateWhenSoundSuppressed: Boolean = true,
    val soundUri: String = "",
    val soundTitle: String = "",
    val volumePercent: Int = 80,
    val vibrationEnabled: Boolean = true,
    val vibrationIntensity: Int = 3,
    val vibrationPattern: String = AlarmVibrationPattern.DEFAULT.name,
    val snoozeMinutes: Int = 5,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** ISO-style days: 1 = Mon .. 7 = Sun. Empty means one-shot alarm. */
    val repeatDays: Set<Int>
        get() = daysOfWeekCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

    val parsedVibrationPattern: AlarmVibrationPattern
        get() = AlarmVibrationPattern.fromStored(vibrationPattern)

    val clampedVolumePercent: Int
        get() = volumePercent.coerceIn(0, 100)

    val clampedVibrationIntensity: Int
        get() = vibrationIntensity.coerceIn(1, 4)
}

enum class AppThemeMode(val displayName: String) {
    SYSTEM("시스템 설정"),
    LIGHT("라이트 모드"),
    DARK("다크 모드");

    companion object {
        fun fromStored(value: String): AppThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

enum class AppLanguage(val tag: String, val koName: String, val enName: String) {
    SYSTEM("system", "시스템", "System"),
    KOREAN("ko", "한국어", "한국어"),
    ENGLISH("en", "English", "English");

    companion object {
        fun fromStored(value: String): AppLanguage =
            entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) || it.tag.equals(value, ignoreCase = true)
            } ?: SYSTEM
    }
}

enum class AppColorTheme(val displayName: String, val enDisplayName: String) {
    COBALT("코발트 블루", "Cobalt Blue"),
    SKY("스카이 블루", "Sky Blue"),
    EMERALD("민트 에메랄드", "Mint Emerald"),
    VIOLET("라벤더 바이올렛", "Lavender Violet"),
    AMBER("앰버 골드", "Amber Gold"),
    CORAL("코랄 오렌지", "Coral Orange"),
    ROSE("로즈 핑크", "Rose Pink"),
    SLATE("모노 슬레이트", "Mono Slate");

    companion object {
        fun fromStored(value: String): AppColorTheme =
            entries.firstOrNull { it.name == value } ?: COBALT
    }
}

enum class FocusHomeTheme(
    val displayName: String,
    val subtitle: String,
    val enDisplayName: String = displayName
) {
    MIDNIGHT("미드나잇 옵시디언", "깊고 차분한 야간 톤", "Midnight Obsidian"),
    CLEAN_LIGHT("클린 페이퍼", "밝은 미니멀 화이트", "Clean Paper"),
    AURORA("오로라 코발트", "블루·민트 그라데이션", "Aurora Cobalt"),
    FOREST("딥 포레스트", "차분한 숲속 그린", "Deep Forest"),
    WARM_SAND("웜 샌드", "따뜻한 베이지 페이퍼", "Warm Sand"),
    MONO_DARK("모노 리얼블랙", "순수 흑백 미니멀", "Mono Black");

    companion object {
        fun fromStored(value: String): FocusHomeTheme =
            entries.firstOrNull { it.name == value } ?: MIDNIGHT
    }
}

enum class HomeBackgroundMode(val displayName: String) {
    FOLLOW_APP_THEME("앱 전체 테마 따라가기"),
    PRESET_COLOR("배경 색상 / 프리셋"),
    CUSTOM_IMAGE("내 사진 배경화면");

    companion object {
        fun fromStored(value: String): HomeBackgroundMode =
            entries.firstOrNull { it.name == value } ?: FOLLOW_APP_THEME
    }
}

@Entity(tableName = "app_preferences")
data class AppPreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = AppThemeMode.SYSTEM.name,
    val colorTheme: String = AppColorTheme.COBALT.name,
    val lightColorTheme: String = "",
    val focusHomeTheme: String = FocusHomeTheme.MIDNIGHT.name,
    val showBlockedInHome: Boolean = false,
    val autoCategorizeNewApps: Boolean = false,
    val knownCategorizedPackagesCsv: String = "",
    val homeBackgroundMode: String = HomeBackgroundMode.FOLLOW_APP_THEME.name,
    val homeBackgroundImagePath: String = "",
    val homeBackgroundDimAlpha: Float = 0.35f,
    val customHomeColorHex: String = "",
    val appLanguage: String = AppLanguage.SYSTEM.name
) {
    val parsedLanguage: AppLanguage
        get() = AppLanguage.fromStored(appLanguage)

    val parsedThemeMode: AppThemeMode
        get() = AppThemeMode.fromStored(themeMode)

    val parsedColorTheme: AppColorTheme
        get() = AppColorTheme.fromStored(colorTheme)

    val parsedLightColorTheme: AppColorTheme
        get() = if (lightColorTheme.isBlank()) {
            parsedColorTheme
        } else {
            AppColorTheme.fromStored(lightColorTheme)
        }

    fun resolvedColorTheme(darkTheme: Boolean): AppColorTheme =
        if (darkTheme) parsedColorTheme else parsedLightColorTheme

    val parsedFocusHomeTheme: FocusHomeTheme
        get() = FocusHomeTheme.fromStored(focusHomeTheme)

    val parsedHomeBackgroundMode: HomeBackgroundMode
        get() = HomeBackgroundMode.fromStored(homeBackgroundMode)

    val knownCategorizedPackages: Set<String>
        get() = knownCategorizedPackagesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
}

@Entity(tableName = "home_folders")
data class HomeFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val packageNamesCsv: String = "",
    val colorHex: String = "#2558FF",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    val packageList: List<String>
        get() = packageNamesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    val packageSet: Set<String>
        get() = packageList.toSet()
}

enum class PomodoroPhase(val displayName: String, val enDisplayName: String) {
    FOCUS("집중 시간", "Focus"),
    BREAK("휴식 시간", "Break");

    companion object {
        fun fromStored(value: String): PomodoroPhase =
            entries.firstOrNull { it.name == value } ?: FOCUS
    }
}

@Entity(tableName = "pomodoro_state")
data class PomodoroStateEntity(
    @PrimaryKey val id: Int = 1,
    val isActive: Boolean = false,
    val phase: String = PomodoroPhase.FOCUS.name,
    val phaseEndTimeMillis: Long = 0L,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val currentCycle: Int = 1,
    val totalCycles: Int = 4,
    val selectedProfileId: Long = -1L,
    val ruleName: String = "",
    val rulePackagesCsv: String = "",
    val ruleListMode: String = AppListMode.BLOCKLIST.name
) {
    val parsedPhase: PomodoroPhase
        get() = PomodoroPhase.fromStored(phase)

    val rulePackages: Set<String>
        get() = rulePackagesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    val parsedRuleListMode: AppListMode
        get() = AppListMode.fromStored(ruleListMode)

    fun isCurrentlyRunning(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isActive && phaseEndTimeMillis > nowMillis

    fun isBlockingNow(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isCurrentlyRunning(nowMillis) &&
            parsedPhase == PomodoroPhase.FOCUS &&
            (parsedRuleListMode == AppListMode.ALLOWLIST || rulePackages.isNotEmpty())

    fun displayRuleName(isEnglish: Boolean = false): String =
        ruleName.ifBlank { if (isEnglish) "Quick Block" else "빠른 차단" }
}

@Entity(tableName = "pomodoro_schedules")
data class PomodoroScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val hour: Int = 9,
    val minute: Int = 0,
    val daysOfWeekCsv: String = "",
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val totalCycles: Int = 4,
    val selectedProfileId: Long = -1L,
    val ruleName: String = "",
    val isEnabled: Boolean = true,
    val lastTriggeredAtMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    val daysOfWeek: Set<Int>
        get() = daysOfWeekCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

    val isRepeating: Boolean
        get() = daysOfWeek.isNotEmpty()

    val formattedTime24h: String
        get() = String.format("%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun displayRuleName(isEnglish: Boolean = false): String =
        ruleName.ifBlank { if (isEnglish) "Quick Block" else "빠른 차단" }
}

@Entity(tableName = "context_trigger_config")
data class ContextTriggerConfigEntity(
    @PrimaryKey val id: Int = 1,
    val triggerOnChargingAtNight: Boolean = false,
    val chargingNightStartHour: Int = 22,
    val chargingNightEndHour: Int = 7,
    val triggerOnEarphoneConnected: Boolean = false,
    val triggerOnWifiConnected: Boolean = false,
    val autoFocusDurationMinutes: Int = 45,
    val lastTriggeredAtMillis: Long = 0L
) {
    val hasAnyTriggerEnabled: Boolean
        get() = triggerOnChargingAtNight || triggerOnEarphoneConnected || triggerOnWifiConnected
}

@Entity(tableName = "emergency_pass_state")
data class EmergencyPassEntity(
    @PrimaryKey val id: Int = 1,
    val activePackageName: String = "",
    val activeAppName: String = "",
    val passEndTimeMillis: Long = 0L,
    val cooldownEndTimeMillis: Long = 0L,
    val durationMinutes: Int = 2,
    val cooldownMinutes: Int = 60,
    val eligiblePackagesCsv: String = ""
) {
    val eligiblePackages: Set<String>
        get() = eligiblePackagesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun isEligibleForPass(packageName: String): Boolean =
        packageName.isNotBlank() && packageName in eligiblePackages

    fun isPassActiveFor(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        activePackageName.isNotBlank() &&
            activePackageName == packageName &&
            passEndTimeMillis > nowMillis

    fun isAnyPassActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        activePackageName.isNotBlank() && passEndTimeMillis > nowMillis

    fun isInCooldown(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !isAnyPassActive(nowMillis) && cooldownEndTimeMillis > nowMillis

    fun remainingPassMillis(nowMillis: Long = System.currentTimeMillis()): Long =
        if (isAnyPassActive(nowMillis)) (passEndTimeMillis - nowMillis).coerceAtLeast(0L) else 0L

    fun remainingCooldownMillis(nowMillis: Long = System.currentTimeMillis()): Long =
        if (isInCooldown(nowMillis)) (cooldownEndTimeMillis - nowMillis).coerceAtLeast(0L) else 0L
}

@Entity(tableName = "earphone_timer_state")
data class EarphoneTimerStateEntity(
    @PrimaryKey val id: Int = 1,
    val label: String = "",
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val totalDurationMillis: Long = 10 * 60_000L,
    val endTimeMillis: Long = 0L,
    val pausedRemainingMillis: Long = 0L,
    val earphoneOnly: Boolean = true,
    val ringInSilentOrVibrate: Boolean = false,
    val vibrateWhenSoundSuppressed: Boolean = true,
    val volumePercent: Int = 80,
    val vibrationEnabled: Boolean = true,
    val vibrationPattern: String = AlarmVibrationPattern.DEFAULT.name
) {
    fun isCurrentlyRunning(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isRunning && !isPaused && endTimeMillis > nowMillis

    val isActiveOrPaused: Boolean
        get() = isRunning || (isPaused && pausedRemainingMillis > 0L)

    fun remainingMillis(nowMillis: Long = System.currentTimeMillis()): Long = when {
        isPaused -> pausedRemainingMillis.coerceAtLeast(0L)
        isRunning -> (endTimeMillis - nowMillis).coerceAtLeast(0L)
        else -> 0L
    }

    fun progress(nowMillis: Long = System.currentTimeMillis()): Float {
        if (totalDurationMillis <= 0L) return 0f
        return (remainingMillis(nowMillis).toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Converts timer audio/vibration preferences into a synthetic [EarphoneAlarmEntity]
     * so the exact same earphone-safe routing & call/speaker transition engine handles timer ringing.
     */
    fun toSyntheticAlarmEntity(): EarphoneAlarmEntity = EarphoneAlarmEntity(
        id = SYNTHETIC_TIMER_ALARM_ID,
        label = label.ifBlank { "이어폰 타이머" },
        hour = 0,
        minute = 0,
        daysOfWeekCsv = "",
        isEnabled = true,
        earphoneOnly = earphoneOnly,
        ringInSilentOrVibrate = ringInSilentOrVibrate,
        vibrateWhenSoundSuppressed = vibrateWhenSoundSuppressed,
        soundUri = "",
        soundTitle = "기본 타이머음",
        volumePercent = volumePercent.coerceIn(0, 100),
        vibrationEnabled = vibrationEnabled,
        vibrationIntensity = 3,
        vibrationPattern = vibrationPattern,
        snoozeMinutes = 1
    )

    companion object {
        const val SYNTHETIC_TIMER_ALARM_ID = -777L
    }
}

@Entity(tableName = "app_launch_routines")
data class AppLaunchRoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val targetPackageName: String = "",
    val targetAppName: String = "",
    val targetUrl: String = "",
    val hour: Int = 8,
    val minute: Int = 30,
    val daysOfWeekCsv: String = "",
    val isEnabled: Boolean = true,
    val wakeScreenWhenLocked: Boolean = true,
    val lastExecutedAtMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    val daysOfWeek: Set<Int>
        get() = daysOfWeekCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

    val isRepeating: Boolean
        get() = daysOfWeek.isNotEmpty()

    val isLinkRoutine: Boolean
        get() = targetUrl.isNotBlank()

    val hasValidTarget: Boolean
        get() = targetUrl.isNotBlank() || targetPackageName.isNotBlank()

    val displayTargetTitle: String
        get() = when {
            isLinkRoutine -> targetAppName.ifBlank {
                targetUrl
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .substringBefore("/")
                    .ifBlank { targetUrl }
            }
            else -> targetAppName.ifBlank { targetPackageName }
        }
}



