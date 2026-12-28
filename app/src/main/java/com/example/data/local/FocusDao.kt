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

    @Query("DELETE FROM block_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)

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
}
