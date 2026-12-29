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
        BlockEventEntity::class
    ],
    version = 2,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "focus_block.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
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
