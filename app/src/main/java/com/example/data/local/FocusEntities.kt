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
    val enforceMindfulPause: Boolean = true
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
