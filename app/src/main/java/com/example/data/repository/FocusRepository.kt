package com.example.data.repository

import com.example.data.local.AppListMode
import com.example.data.local.BlockEventEntity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.local.FocusDao
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.StrictModeEntity
import com.example.data.local.WebsiteGuardConfigEntity
import com.example.data.local.WebsiteRuleType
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

    val blockedWebsites: Flow<List<BlockedWebsiteEntity>> = dao.observeBlockedWebsites()

    val websiteGuardConfig: Flow<WebsiteGuardConfigEntity> =
        dao.observeWebsiteGuardConfig().map { it ?: WebsiteGuardConfigEntity() }

    val earphoneAlarms: Flow<List<EarphoneAlarmEntity>> = dao.observeEarphoneAlarms()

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

    suspend fun getEnabledBlockedWebsites(): List<BlockedWebsiteEntity> =
        dao.getEnabledBlockedWebsites()

    suspend fun getWebsiteGuardConfigSnapshot(): WebsiteGuardConfigEntity =
        dao.getWebsiteGuardConfig() ?: WebsiteGuardConfigEntity()

    suspend fun saveWebsiteGuardConfig(config: WebsiteGuardConfigEntity) {
        dao.saveWebsiteGuardConfig(config.copy(id = 1))
    }

    suspend fun addBlockedWebsite(
        pattern: String,
        ruleType: WebsiteRuleType,
        label: String = ""
    ): Long {
        return dao.upsertBlockedWebsite(
            BlockedWebsiteEntity(
                pattern = pattern,
                ruleType = ruleType.name,
                label = label.ifBlank { pattern },
                isEnabled = true
            )
        )
    }

    suspend fun addBlockedWebsitesBatch(items: List<Pair<String, String>>): Int {
        if (items.isEmpty()) return 0
        val existingDomains = dao.getAllBlockedWebsites()
            .filter { it.parsedRuleType == WebsiteRuleType.DOMAIN }
            .map { it.pattern.lowercase() }
            .toMutableSet()
        val now = System.currentTimeMillis()
        val toInsert = mutableListOf<BlockedWebsiteEntity>()
        items.forEachIndexed { index, (domain, label) ->
            val clean = domain.trim().lowercase()
            if (clean.length >= 2 && existingDomains.add(clean)) {
                toInsert.add(
                    BlockedWebsiteEntity(
                        pattern = clean,
                        ruleType = WebsiteRuleType.DOMAIN.name,
                        label = label.ifBlank { clean },
                        isEnabled = true,
                        createdAt = now + index
                    )
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertBlockedWebsites(toInsert)
        }
        return toInsert.size
    }

    suspend fun setBlockedWebsiteEnabled(id: Long, enabled: Boolean) {
        dao.setBlockedWebsiteEnabled(id, enabled)
    }

    suspend fun deleteBlockedWebsite(id: Long) {
        dao.deleteBlockedWebsiteById(id)
    }

    suspend fun clearAllBlockedWebsites() {
        dao.clearAllBlockedWebsites()
    }

    suspend fun getEnabledEarphoneAlarms(): List<EarphoneAlarmEntity> =
        dao.getEnabledEarphoneAlarms()

    suspend fun getEarphoneAlarmById(id: Long): EarphoneAlarmEntity? =
        dao.getEarphoneAlarmById(id)

    suspend fun upsertEarphoneAlarm(alarm: EarphoneAlarmEntity): Long =
        dao.upsertEarphoneAlarm(alarm)

    suspend fun setEarphoneAlarmEnabled(id: Long, enabled: Boolean) {
        dao.setEarphoneAlarmEnabled(id, enabled)
    }

    suspend fun deleteEarphoneAlarm(id: Long) {
        dao.deleteEarphoneAlarmById(id)
    }
}
