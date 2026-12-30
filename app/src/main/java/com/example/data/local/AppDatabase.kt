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
        EarphoneAlarmEntity::class
    ],
    version = 4,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "focus_block.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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
