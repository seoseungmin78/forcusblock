package com.example.data.repository

import com.example.data.local.AppListMode
import com.example.data.local.BlockEventEntity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.FocusDao
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.StrictModeEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar

class FocusRepository(private val dao: FocusDao) {
    private val allowlistMutex = Mutex()
    val profiles: Flow<List<BlockProfileEntity>> = dao.observeProfiles()

    val quickBlockState: Flow<QuickBlockStateEntity> =
        dao.observeQuickBlockState().map { it ?: QuickBlockStateEntity() }

    val globalAllowlist: Flow<GlobalAllowlistEntity> =
        dao.observeGlobalAllowlist().map { it ?: GlobalAllowlistEntity() }

    val strictModeState: Flow<StrictModeEntity> =
        dao.observeStrictModeState().map { it ?: StrictModeEntity() }

    val recentBlockEvents: Flow<List<BlockEventEntity>> = dao.observeRecentBlockEvents()

    fun observeLastSevenDaysEvents(): Flow<List<BlockEventEntity>> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        return dao.observeBlockEventsSince(cal.timeInMillis)
    }

    suspend fun getEnabledProfiles(): List<BlockProfileEntity> = dao.getEnabledProfiles()

    suspend fun getQuickBlockStateSnapshot(): QuickBlockStateEntity =
        dao.getQuickBlockState() ?: QuickBlockStateEntity()

    suspend fun getGlobalAllowlistSnapshot(): GlobalAllowlistEntity =
        dao.getGlobalAllowlist() ?: GlobalAllowlistEntity()

    suspend fun getStrictModeStateSnapshot(): StrictModeEntity =
        dao.getStrictModeState() ?: StrictModeEntity()

    suspend fun seedGlobalAllowlistDefaultsIfNeeded(defaultPackages: Set<String>) {
        allowlistMutex.withLock {
            val existing = dao.getGlobalAllowlist()
            if (existing == null || !existing.defaultsInitialized) {
                val merged = (existing?.allowedPackages ?: emptySet()) + defaultPackages
                dao.saveGlobalAllowlist(
                    GlobalAllowlistEntity(
                        id = 1,
                        allowedPackagesCsv = merged.sorted().joinToString(","),
                        defaultsInitialized = true
                    )
                )
            }
        }
    }

    suspend fun saveGlobalAllowlist(packages: Set<String>) {
        allowlistMutex.withLock {
            dao.saveGlobalAllowlist(
                GlobalAllowlistEntity(
                    id = 1,
                    allowedPackagesCsv = packages.sorted().joinToString(","),
                    defaultsInitialized = true
                )
            )
        }
    }

    suspend fun upsertProfile(profile: BlockProfileEntity): Long = dao.upsertProfile(profile)

    suspend fun setProfileEnabled(id: Long, enabled: Boolean) = dao.setProfileEnabled(id, enabled)

    suspend fun deleteProfile(id: Long) = dao.deleteProfileById(id)

    suspend fun saveQuickBlockPackages(packages: Set<String>) {
        val current = getQuickBlockStateSnapshot()
        dao.saveQuickBlockState(
            current.copy(selectedPackagesCsv = packages.sorted().joinToString(","))
        )
    }

    suspend fun saveQuickBlockListMode(mode: AppListMode) {
        val current = getQuickBlockStateSnapshot()
        dao.saveQuickBlockState(
            current.copy(listMode = mode.name)
        )
    }

    suspend fun startQuickBlock(
        durationMillis: Long,
        packages: Set<String>,
        listMode: AppListMode
    ) {
        val now = System.currentTimeMillis()
        dao.saveQuickBlockState(
            QuickBlockStateEntity(
                id = 1,
                isActive = true,
                endTimeMillis = now + durationMillis,
                totalDurationMillis = durationMillis,
                selectedPackagesCsv = packages.sorted().joinToString(","),
                listMode = listMode.name
            )
        )
    }

    suspend fun stopQuickBlock() {
        val current = getQuickBlockStateSnapshot()
        dao.saveQuickBlockState(
            current.copy(
                isActive = false,
                endTimeMillis = 0L,
                totalDurationMillis = 0L
            )
        )
    }

    suspend fun activateStrictMode(
        durationMillis: Long,
        lockProfiles: Boolean,
        lockQuickBlock: Boolean,
        enforceMindfulPause: Boolean
    ) {
        val now = System.currentTimeMillis()
        dao.saveStrictModeState(
            StrictModeEntity(
                id = 1,
                isActive = true,
                endTimeMillis = now + durationMillis,
                totalDurationMillis = durationMillis,
                lockProfiles = lockProfiles,
                lockQuickBlock = lockQuickBlock,
                enforceMindfulPause = enforceMindfulPause
            )
        )
    }

    suspend fun expireStrictModeIfNeeded(nowMillis: Long = System.currentTimeMillis()) {
        val current = getStrictModeStateSnapshot()
        if (current.isActive && current.endTimeMillis <= nowMillis) {
            dao.saveStrictModeState(current.copy(isActive = false, endTimeMillis = 0L))
        }
    }

    suspend fun expireQuickBlockIfNeeded(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val current = getQuickBlockStateSnapshot()
        if (current.isActive && current.endTimeMillis <= nowMillis) {
            dao.saveQuickBlockState(current.copy(isActive = false, endTimeMillis = 0L))
            return true
        }
        return false
    }

    suspend fun recordBlockEvent(packageName: String, appName: String, ruleName: String) {
        dao.insertBlockEvent(
            BlockEventEntity(
                packageName = packageName,
                appName = appName,
                ruleName = ruleName,
                timestamp = System.currentTimeMillis()
            )
        )
    }
}
