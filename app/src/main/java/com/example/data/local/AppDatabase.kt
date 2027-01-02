package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BlockProfileEntity::class,
        QuickBlockStateEntity::class,
        GlobalAllowlistEntity::class,
        StrictModeEntity::class,
        BlockEventEntity::class,
        BlockedWebsiteEntity::class,
        WebsiteGuardConfigEntity::class,
        EarphoneAlarmEntity::class,
        AppPreferencesEntity::class,
        HomeFolderEntity::class,
        PomodoroStateEntity::class,
        ContextTriggerConfigEntity::class,
        EmergencyPassEntity::class,
        EarphoneTimerStateEntity::class,
        AppLaunchRoutineEntity::class,
        PomodoroScheduleEntity::class
    ],
    version = 15,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun focusDao(): FocusDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE block_profiles ADD COLUMN listMode TEXT NOT NULL DEFAULT 'BLOCKLIST'"
                )
                db.execSQL(
                    "ALTER TABLE quick_block_state ADD COLUMN listMode TEXT NOT NULL DEFAULT 'BLOCKLIST'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS global_allowlist (
                        id INTEGER NOT NULL PRIMARY KEY,
                        allowedPackagesCsv TEXT NOT NULL DEFAULT '',
                        defaultsInitialized INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS blocked_websites (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        pattern TEXT NOT NULL,
                        ruleType TEXT NOT NULL DEFAULT 'DOMAIN',
                        label TEXT NOT NULL DEFAULT '',
                        isEnabled INTEGER NOT NULL DEFAULT 1,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS website_guard_config (
                        id INTEGER NOT NULL PRIMARY KEY,
                        isEnabled INTEGER NOT NULL DEFAULT 0,
                        blockDohResolvers INTEGER NOT NULL DEFAULT 1,
                        blockBypassApps INTEGER NOT NULL DEFAULT 1,
                        blockBrowserUrlBar INTEGER NOT NULL DEFAULT 1
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS earphone_alarms (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL DEFAULT '',
                        hour INTEGER NOT NULL DEFAULT 7,
                        minute INTEGER NOT NULL DEFAULT 30,
                        daysOfWeekCsv TEXT NOT NULL DEFAULT '',
                        isEnabled INTEGER NOT NULL DEFAULT 1,
                        earphoneOnly INTEGER NOT NULL DEFAULT 1,
                        ringInSilentOrVibrate INTEGER NOT NULL DEFAULT 0,
                        vibrateWhenSoundSuppressed INTEGER NOT NULL DEFAULT 1,
                        soundUri TEXT NOT NULL DEFAULT '',
                        soundTitle TEXT NOT NULL DEFAULT '',
                        volumePercent INTEGER NOT NULL DEFAULT 80,
                        vibrationEnabled INTEGER NOT NULL DEFAULT 1,
                        vibrationIntensity INTEGER NOT NULL DEFAULT 3,
                        vibrationPattern TEXT NOT NULL DEFAULT 'DEFAULT',
                        snoozeMinutes INTEGER NOT NULL DEFAULT 5,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_preferences (
                        id INTEGER NOT NULL PRIMARY KEY,
                        themeMode TEXT NOT NULL DEFAULT 'SYSTEM',
                        colorTheme TEXT NOT NULL DEFAULT 'COBALT',
                        focusHomeTheme TEXT NOT NULL DEFAULT 'MIDNIGHT',
                        showBlockedInHome INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS home_folders (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        packageNamesCsv TEXT NOT NULL DEFAULT '',
                        colorHex TEXT NOT NULL DEFAULT '#2558FF',
                        sortOrder INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pomodoro_state (
                        id INTEGER NOT NULL PRIMARY KEY,
                        isActive INTEGER NOT NULL DEFAULT 0,
                        phase TEXT NOT NULL DEFAULT 'FOCUS',
                        phaseEndTimeMillis INTEGER NOT NULL DEFAULT 0,
                        focusMinutes INTEGER NOT NULL DEFAULT 25,
                        breakMinutes INTEGER NOT NULL DEFAULT 5,
                        currentCycle INTEGER NOT NULL DEFAULT 1,
                        totalCycles INTEGER NOT NULL DEFAULT 4
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS context_trigger_config (
                        id INTEGER NOT NULL PRIMARY KEY,
                        triggerOnChargingAtNight INTEGER NOT NULL DEFAULT 0,
                        chargingNightStartHour INTEGER NOT NULL DEFAULT 22,
                        chargingNightEndHour INTEGER NOT NULL DEFAULT 7,
                        triggerOnEarphoneConnected INTEGER NOT NULL DEFAULT 0,
                        triggerOnWifiConnected INTEGER NOT NULL DEFAULT 0,
                        autoFocusDurationMinutes INTEGER NOT NULL DEFAULT 45,
                        lastTriggeredAtMillis INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS emergency_pass_state (
                        id INTEGER NOT NULL PRIMARY KEY,
                        activePackageName TEXT NOT NULL DEFAULT '',
                        activeAppName TEXT NOT NULL DEFAULT '',
                        passEndTimeMillis INTEGER NOT NULL DEFAULT 0,
                        cooldownEndTimeMillis INTEGER NOT NULL DEFAULT 0,
                        durationMinutes INTEGER NOT NULL DEFAULT 2,
                        cooldownMinutes INTEGER NOT NULL DEFAULT 60
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS earphone_timer_state (
                        id INTEGER NOT NULL PRIMARY KEY,
                        label TEXT NOT NULL DEFAULT '',
                        isRunning INTEGER NOT NULL DEFAULT 0,
                        isPaused INTEGER NOT NULL DEFAULT 0,
                        totalDurationMillis INTEGER NOT NULL DEFAULT 600000,
                        endTimeMillis INTEGER NOT NULL DEFAULT 0,
                        pausedRemainingMillis INTEGER NOT NULL DEFAULT 0,
                        earphoneOnly INTEGER NOT NULL DEFAULT 1,
                        ringInSilentOrVibrate INTEGER NOT NULL DEFAULT 0,
                        vibrateWhenSoundSuppressed INTEGER NOT NULL DEFAULT 1,
                        volumePercent INTEGER NOT NULL DEFAULT 80,
                        vibrationEnabled INTEGER NOT NULL DEFAULT 1,
                        vibrationPattern TEXT NOT NULL DEFAULT 'DEFAULT'
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN autoCategorizeNewApps INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN knownCategorizedPackagesCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE emergency_pass_state ADD COLUMN eligiblePackagesCsv TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN homeBackgroundMode TEXT NOT NULL DEFAULT 'FOLLOW_APP_THEME'"
                )
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN homeBackgroundImagePath TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN homeBackgroundDimAlpha REAL NOT NULL DEFAULT 0.35"
                )
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN customHomeColorHex TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_launch_routines (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL DEFAULT '',
                        targetPackageName TEXT NOT NULL DEFAULT '',
                        targetAppName TEXT NOT NULL DEFAULT '',
                        hour INTEGER NOT NULL DEFAULT 8,
                        minute INTEGER NOT NULL DEFAULT 30,
                        daysOfWeekCsv TEXT NOT NULL DEFAULT '',
                        isEnabled INTEGER NOT NULL DEFAULT 1,
                        wakeScreenWhenLocked INTEGER NOT NULL DEFAULT 1,
                        lastExecutedAtMillis INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN lightColorTheme TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_preferences ADD COLUMN appLanguage TEXT NOT NULL DEFAULT 'SYSTEM'"
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_launch_routines ADD COLUMN targetUrl TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE strict_mode_state ADD COLUMN preventTampering INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE pomodoro_state ADD COLUMN selectedProfileId INTEGER NOT NULL DEFAULT -1"
                )
                db.execSQL(
                    "ALTER TABLE pomodoro_state ADD COLUMN ruleName TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE pomodoro_state ADD COLUMN rulePackagesCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE pomodoro_state ADD COLUMN ruleListMode TEXT NOT NULL DEFAULT 'BLOCKLIST'"
                )
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pomodoro_schedules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL DEFAULT '',
                        hour INTEGER NOT NULL DEFAULT 9,
                        minute INTEGER NOT NULL DEFAULT 0,
                        daysOfWeekCsv TEXT NOT NULL DEFAULT '',
                        focusMinutes INTEGER NOT NULL DEFAULT 25,
                        breakMinutes INTEGER NOT NULL DEFAULT 5,
                        totalCycles INTEGER NOT NULL DEFAULT 4,
                        selectedProfileId INTEGER NOT NULL DEFAULT -1,
                        ruleName TEXT NOT NULL DEFAULT '',
                        isEnabled INTEGER NOT NULL DEFAULT 1,
                        lastTriggeredAtMillis INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "focus_block.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15
                    )
                    .fallbackToDestructiveMigrationOnDowngrade(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        internal fun resetForTesting() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
