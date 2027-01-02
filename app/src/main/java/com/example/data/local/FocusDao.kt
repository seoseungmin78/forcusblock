package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusDao {
    // Profiles
    @Query("SELECT * FROM block_profiles ORDER BY createdAt DESC")
    fun observeProfiles(): Flow<List<BlockProfileEntity>>

    @Query("SELECT * FROM block_profiles WHERE isEnabled = 1")
    suspend fun getEnabledProfiles(): List<BlockProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: BlockProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: BlockProfileEntity)

    @Query("UPDATE block_profiles SET isEnabled = :enabled WHERE id = :id")
    suspend fun setProfileEnabled(id: Long, enabled: Boolean)

    @Query("SELECT * FROM block_profiles ORDER BY createdAt DESC")
    suspend fun getAllProfiles(): List<BlockProfileEntity>

    @Query("DELETE FROM block_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)

    @Query("DELETE FROM block_profiles")
    suspend fun clearAllProfiles()

    // Quick Block
    @Query("SELECT * FROM quick_block_state WHERE id = 1")
    fun observeQuickBlockState(): Flow<QuickBlockStateEntity?>

    @Query("SELECT * FROM quick_block_state WHERE id = 1")
    suspend fun getQuickBlockState(): QuickBlockStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveQuickBlockState(state: QuickBlockStateEntity)

    // Strict Mode
    @Query("SELECT * FROM strict_mode_state WHERE id = 1")
    fun observeStrictModeState(): Flow<StrictModeEntity?>

    @Query("SELECT * FROM strict_mode_state WHERE id = 1")
    suspend fun getStrictModeState(): StrictModeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveStrictModeState(state: StrictModeEntity)

    // Global Always-Allowed Apps
    @Query("SELECT * FROM global_allowlist WHERE id = 1")
    fun observeGlobalAllowlist(): Flow<GlobalAllowlistEntity?>

    @Query("SELECT * FROM global_allowlist WHERE id = 1")
    suspend fun getGlobalAllowlist(): GlobalAllowlistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGlobalAllowlist(state: GlobalAllowlistEntity)

    // Block Events
    @Query("SELECT * FROM block_events ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentBlockEvents(): Flow<List<BlockEventEntity>>

    @Query("SELECT * FROM block_events WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    fun observeBlockEventsSince(sinceMillis: Long): Flow<List<BlockEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockEvent(event: BlockEventEntity)

    // Blocked Websites
    @Query("SELECT * FROM blocked_websites ORDER BY createdAt DESC")
    fun observeBlockedWebsites(): Flow<List<BlockedWebsiteEntity>>

    @Query("SELECT * FROM blocked_websites")
    suspend fun getAllBlockedWebsites(): List<BlockedWebsiteEntity>

    @Query("SELECT * FROM blocked_websites WHERE isEnabled = 1")
    suspend fun getEnabledBlockedWebsites(): List<BlockedWebsiteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedWebsite(site: BlockedWebsiteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedWebsites(sites: List<BlockedWebsiteEntity>)

    @Query("UPDATE blocked_websites SET isEnabled = :enabled WHERE id = :id")
    suspend fun setBlockedWebsiteEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM blocked_websites WHERE id = :id")
    suspend fun deleteBlockedWebsiteById(id: Long)

    @Query("DELETE FROM blocked_websites")
    suspend fun clearAllBlockedWebsites()

    // Website Guard Config
    @Query("SELECT * FROM website_guard_config WHERE id = 1")
    fun observeWebsiteGuardConfig(): Flow<WebsiteGuardConfigEntity?>

    @Query("SELECT * FROM website_guard_config WHERE id = 1")
    suspend fun getWebsiteGuardConfig(): WebsiteGuardConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWebsiteGuardConfig(config: WebsiteGuardConfigEntity)

    // Earphone Alarms
    @Query("SELECT * FROM earphone_alarms ORDER BY hour ASC, minute ASC, id ASC")
    fun observeEarphoneAlarms(): Flow<List<EarphoneAlarmEntity>>

    @Query("SELECT * FROM earphone_alarms WHERE isEnabled = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getEnabledEarphoneAlarms(): List<EarphoneAlarmEntity>

    @Query("SELECT * FROM earphone_alarms WHERE id = :id LIMIT 1")
    suspend fun getEarphoneAlarmById(id: Long): EarphoneAlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEarphoneAlarm(alarm: EarphoneAlarmEntity): Long

    @Query("UPDATE earphone_alarms SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEarphoneAlarmEnabled(id: Long, enabled: Boolean)

    @Query("SELECT * FROM earphone_alarms ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun getAllEarphoneAlarms(): List<EarphoneAlarmEntity>

    @Query("DELETE FROM earphone_alarms WHERE id = :id")
    suspend fun deleteEarphoneAlarmById(id: Long)

    @Query("DELETE FROM earphone_alarms")
    suspend fun clearAllEarphoneAlarms()

    // App Preferences (Theme, Dark Mode, Focus Home Theme)
    @Query("SELECT * FROM app_preferences WHERE id = 1")
    fun observeAppPreferences(): Flow<AppPreferencesEntity?>

    @Query("SELECT * FROM app_preferences WHERE id = 1")
    suspend fun getAppPreferences(): AppPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAppPreferences(prefs: AppPreferencesEntity)

    // Focus Home App Folders
    @Query("SELECT * FROM home_folders ORDER BY sortOrder ASC, createdAt ASC")
    fun observeHomeFolders(): Flow<List<HomeFolderEntity>>

    @Query("SELECT * FROM home_folders ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAllHomeFolders(): List<HomeFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHomeFolder(folder: HomeFolderEntity): Long

    @Query("DELETE FROM home_folders WHERE id = :id")
    suspend fun deleteHomeFolderById(id: Long)

    @Query("DELETE FROM home_folders")
    suspend fun clearAllHomeFolders()

    // Pomodoro Cycle State
    @Query("SELECT * FROM pomodoro_state WHERE id = 1")
    fun observePomodoroState(): Flow<PomodoroStateEntity?>

    @Query("SELECT * FROM pomodoro_state WHERE id = 1")
    suspend fun getPomodoroState(): PomodoroStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePomodoroState(state: PomodoroStateEntity)

    // Context-Aware Automation Triggers
    @Query("SELECT * FROM context_trigger_config WHERE id = 1")
    fun observeContextTriggerConfig(): Flow<ContextTriggerConfigEntity?>

    @Query("SELECT * FROM context_trigger_config WHERE id = 1")
    suspend fun getContextTriggerConfig(): ContextTriggerConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveContextTriggerConfig(config: ContextTriggerConfigEntity)

    // Emergency Temporary Unlock Pass
    @Query("SELECT * FROM emergency_pass_state WHERE id = 1")
    fun observeEmergencyPassState(): Flow<EmergencyPassEntity?>

    @Query("SELECT * FROM emergency_pass_state WHERE id = 1")
    suspend fun getEmergencyPassState(): EmergencyPassEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEmergencyPassState(state: EmergencyPassEntity)

    // Earphone Timer State & Preferences
    @Query("SELECT * FROM earphone_timer_state WHERE id = 1")
    fun observeEarphoneTimerState(): Flow<EarphoneTimerStateEntity?>

    @Query("SELECT * FROM earphone_timer_state WHERE id = 1")
    suspend fun getEarphoneTimerState(): EarphoneTimerStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEarphoneTimerState(state: EarphoneTimerStateEntity)

    // Scheduled App Launch Routines
    @Query("SELECT * FROM app_launch_routines ORDER BY hour ASC, minute ASC, id ASC")
    fun observeAppLaunchRoutines(): Flow<List<AppLaunchRoutineEntity>>

    @Query("SELECT * FROM app_launch_routines ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun getAllAppLaunchRoutines(): List<AppLaunchRoutineEntity>

    @Query("SELECT * FROM app_launch_routines WHERE isEnabled = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getEnabledAppLaunchRoutines(): List<AppLaunchRoutineEntity>

    @Query("SELECT * FROM app_launch_routines WHERE id = :id LIMIT 1")
    suspend fun getAppLaunchRoutineById(id: Long): AppLaunchRoutineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppLaunchRoutine(routine: AppLaunchRoutineEntity): Long

    @Query("UPDATE app_launch_routines SET isEnabled = :enabled WHERE id = :id")
    suspend fun setAppLaunchRoutineEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE app_launch_routines SET lastExecutedAtMillis = :timestamp WHERE id = :id")
    suspend fun markAppLaunchRoutineExecuted(id: Long, timestamp: Long)

    @Query("DELETE FROM app_launch_routines WHERE id = :id")
    suspend fun deleteAppLaunchRoutineById(id: Long)

    @Query("DELETE FROM app_launch_routines")
    suspend fun clearAllAppLaunchRoutines()

    // Scheduled Auto-Start Pomodoro Alarms
    @Query("SELECT * FROM pomodoro_schedules ORDER BY hour ASC, minute ASC, id ASC")
    fun observePomodoroSchedules(): Flow<List<PomodoroScheduleEntity>>

    @Query("SELECT * FROM pomodoro_schedules ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun getAllPomodoroSchedules(): List<PomodoroScheduleEntity>

    @Query("SELECT * FROM pomodoro_schedules WHERE isEnabled = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getEnabledPomodoroSchedules(): List<PomodoroScheduleEntity>

    @Query("SELECT * FROM pomodoro_schedules WHERE id = :id LIMIT 1")
    suspend fun getPomodoroScheduleById(id: Long): PomodoroScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPomodoroSchedule(schedule: PomodoroScheduleEntity): Long

    @Query("UPDATE pomodoro_schedules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setPomodoroScheduleEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE pomodoro_schedules SET lastTriggeredAtMillis = :timestamp WHERE id = :id")
    suspend fun markPomodoroScheduleTriggered(id: Long, timestamp: Long)

    @Query("DELETE FROM pomodoro_schedules WHERE id = :id")
    suspend fun deletePomodoroScheduleById(id: Long)

    @Query("DELETE FROM pomodoro_schedules")
    suspend fun clearAllPomodoroSchedules()
}
