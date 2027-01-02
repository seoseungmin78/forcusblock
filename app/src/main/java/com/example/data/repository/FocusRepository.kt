package com.example.data.repository

import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.local.AppListMode
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.BlockEventEntity
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.local.EarphoneTimerStateEntity
import com.example.data.local.EmergencyPassEntity
import com.example.data.local.FocusDao
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.HomeFolderEntity
import com.example.data.local.PomodoroScheduleEntity
import com.example.data.local.PomodoroStateEntity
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

    val appPreferences: Flow<AppPreferencesEntity> =
        dao.observeAppPreferences().map { it ?: AppPreferencesEntity() }

    val homeFolders: Flow<List<HomeFolderEntity>> = dao.observeHomeFolders()

    val pomodoroState: Flow<PomodoroStateEntity> =
        dao.observePomodoroState().map { it ?: PomodoroStateEntity() }

    val contextTriggerConfig: Flow<ContextTriggerConfigEntity> =
        dao.observeContextTriggerConfig().map { it ?: ContextTriggerConfigEntity() }

    val emergencyPassState: Flow<EmergencyPassEntity> =
        dao.observeEmergencyPassState().map { it ?: EmergencyPassEntity() }

    val earphoneTimerState: Flow<EarphoneTimerStateEntity> =
        dao.observeEarphoneTimerState().map { it ?: EarphoneTimerStateEntity() }

    val appLaunchRoutines: Flow<List<AppLaunchRoutineEntity>> = dao.observeAppLaunchRoutines()

    val pomodoroSchedules: Flow<List<PomodoroScheduleEntity>> = dao.observePomodoroSchedules()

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
        enforceMindfulPause: Boolean,
        preventTampering: Boolean = true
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
                enforceMindfulPause = enforceMindfulPause,
                preventTampering = preventTampering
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

    suspend fun getAllProfiles(): List<BlockProfileEntity> = dao.getAllProfiles()

    suspend fun getAllBlockedWebsites(): List<BlockedWebsiteEntity> = dao.getAllBlockedWebsites()

    suspend fun getAllEarphoneAlarms(): List<EarphoneAlarmEntity> = dao.getAllEarphoneAlarms()

    suspend fun getAppPreferencesSnapshot(): AppPreferencesEntity =
        dao.getAppPreferences() ?: AppPreferencesEntity()

    suspend fun saveAppPreferences(prefs: AppPreferencesEntity) {
        dao.saveAppPreferences(prefs.copy(id = 1))
    }

    suspend fun getAllHomeFolders(): List<HomeFolderEntity> = dao.getAllHomeFolders()

    suspend fun upsertHomeFolder(folder: HomeFolderEntity): Long = dao.upsertHomeFolder(folder)

    suspend fun deleteHomeFolder(id: Long) = dao.deleteHomeFolderById(id)

    suspend fun clearAllHomeFolders() = dao.clearAllHomeFolders()

    suspend fun getPomodoroStateSnapshot(): PomodoroStateEntity =
        dao.getPomodoroState() ?: PomodoroStateEntity()

    suspend fun savePomodoroState(state: PomodoroStateEntity) {
        dao.savePomodoroState(state.copy(id = 1))
    }

    suspend fun getContextTriggerConfigSnapshot(): ContextTriggerConfigEntity =
        dao.getContextTriggerConfig() ?: ContextTriggerConfigEntity()

    suspend fun saveContextTriggerConfig(config: ContextTriggerConfigEntity) {
        dao.saveContextTriggerConfig(config.copy(id = 1))
    }

    suspend fun getEmergencyPassStateSnapshot(): EmergencyPassEntity =
        dao.getEmergencyPassState() ?: EmergencyPassEntity()

    suspend fun saveEmergencyPassState(state: EmergencyPassEntity) {
        dao.saveEmergencyPassState(state.copy(id = 1))
    }

    suspend fun getEarphoneTimerStateSnapshot(): EarphoneTimerStateEntity =
        dao.getEarphoneTimerState() ?: EarphoneTimerStateEntity()

    suspend fun saveEarphoneTimerState(state: EarphoneTimerStateEntity) {
        dao.saveEarphoneTimerState(state.copy(id = 1))
    }

    suspend fun getAllAppLaunchRoutines(): List<AppLaunchRoutineEntity> =
        dao.getAllAppLaunchRoutines()

    suspend fun getEnabledAppLaunchRoutines(): List<AppLaunchRoutineEntity> =
        dao.getEnabledAppLaunchRoutines()

    suspend fun getAppLaunchRoutineById(id: Long): AppLaunchRoutineEntity? =
        dao.getAppLaunchRoutineById(id)

    suspend fun upsertAppLaunchRoutine(routine: AppLaunchRoutineEntity): Long =
        dao.upsertAppLaunchRoutine(routine)

    suspend fun setAppLaunchRoutineEnabled(id: Long, enabled: Boolean) {
        dao.setAppLaunchRoutineEnabled(id, enabled)
    }

    suspend fun markAppLaunchRoutineExecuted(id: Long, timestamp: Long) {
        dao.markAppLaunchRoutineExecuted(id, timestamp)
    }

    suspend fun deleteAppLaunchRoutine(id: Long) {
        dao.deleteAppLaunchRoutineById(id)
    }

    suspend fun getAllPomodoroSchedules(): List<PomodoroScheduleEntity> =
        dao.getAllPomodoroSchedules()

    suspend fun getEnabledPomodoroSchedules(): List<PomodoroScheduleEntity> =
        dao.getEnabledPomodoroSchedules()

    suspend fun getPomodoroScheduleById(id: Long): PomodoroScheduleEntity? =
        dao.getPomodoroScheduleById(id)

    suspend fun upsertPomodoroSchedule(schedule: PomodoroScheduleEntity): Long =
        dao.upsertPomodoroSchedule(schedule)

    suspend fun setPomodoroScheduleEnabled(id: Long, enabled: Boolean) {
        dao.setPomodoroScheduleEnabled(id, enabled)
    }

    suspend fun markPomodoroScheduleTriggered(id: Long, timestamp: Long) {
        dao.markPomodoroScheduleTriggered(id, timestamp)
    }

    suspend fun deletePomodoroSchedule(id: Long) {
        dao.deletePomodoroScheduleById(id)
    }

    suspend fun restoreAllFromBackup(
        quickBlock: QuickBlockStateEntity,
        globalAllowlist: GlobalAllowlistEntity,
        profiles: List<BlockProfileEntity>,
        websiteGuardConfig: WebsiteGuardConfigEntity,
        blockedWebsites: List<BlockedWebsiteEntity>,
        earphoneAlarms: List<EarphoneAlarmEntity>,
        appPreferences: AppPreferencesEntity? = null,
        homeFolders: List<HomeFolderEntity>? = null,
        contextTriggerConfig: ContextTriggerConfigEntity? = null,
        earphoneTimerState: EarphoneTimerStateEntity? = null,
        emergencyPassEligiblePackagesCsv: String? = null,
        appLaunchRoutines: List<AppLaunchRoutineEntity>? = null,
        pomodoroSchedules: List<PomodoroScheduleEntity>? = null
    ) {
        dao.saveQuickBlockState(quickBlock.copy(id = 1))
        dao.saveGlobalAllowlist(globalAllowlist.copy(id = 1, defaultsInitialized = true))

        dao.clearAllProfiles()
        val restoredProfileIdsByName = HashMap<String, Long>()
        for (profile in profiles) {
            val newId = dao.upsertProfile(profile.copy(id = 0))
            if (profile.name.isNotBlank()) {
                restoredProfileIdsByName[profile.name.trim()] = newId
            }
        }

        dao.saveWebsiteGuardConfig(websiteGuardConfig.copy(id = 1))
        dao.clearAllBlockedWebsites()
        if (blockedWebsites.isNotEmpty()) {
            dao.upsertBlockedWebsites(blockedWebsites.map { it.copy(id = 0) })
        }

        dao.clearAllEarphoneAlarms()
        for (alarm in earphoneAlarms) {
            dao.upsertEarphoneAlarm(alarm.copy(id = 0))
        }

        if (appPreferences != null) {
            dao.saveAppPreferences(appPreferences.copy(id = 1))
        }

        if (homeFolders != null) {
            dao.clearAllHomeFolders()
            for (folder in homeFolders) {
                dao.upsertHomeFolder(folder.copy(id = 0))
            }
        }

        if (contextTriggerConfig != null) {
            dao.saveContextTriggerConfig(contextTriggerConfig.copy(id = 1))
        }

        if (earphoneTimerState != null) {
            dao.saveEarphoneTimerState(earphoneTimerState.copy(id = 1))
        }

        if (emergencyPassEligiblePackagesCsv != null) {
            val existingPass = dao.getEmergencyPassState() ?: EmergencyPassEntity()
            dao.saveEmergencyPassState(
                existingPass.copy(id = 1, eligiblePackagesCsv = emergencyPassEligiblePackagesCsv)
            )
        }

        if (appLaunchRoutines != null) {
            dao.clearAllAppLaunchRoutines()
            for (routine in appLaunchRoutines) {
                dao.upsertAppLaunchRoutine(routine.copy(id = 0))
            }
        }

        if (pomodoroSchedules != null) {
            dao.clearAllPomodoroSchedules()
            for (schedule in pomodoroSchedules) {
                val remappedProfileId = if (schedule.ruleName.isNotBlank()) {
                    restoredProfileIdsByName[schedule.ruleName.trim()] ?: -1L
                } else {
                    -1L
                }
                dao.upsertPomodoroSchedule(
                    schedule.copy(
                        id = 0,
                        selectedProfileId = remappedProfileId
                    )
                )
            }
        }
    }
}
