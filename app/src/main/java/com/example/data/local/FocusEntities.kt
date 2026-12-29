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
