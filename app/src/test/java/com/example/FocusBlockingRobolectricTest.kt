package com.example

import android.accessibilityservice.AccessibilityService
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AppListMode
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.service.BlockShieldOverlayManager
import com.example.service.FocusBlockAccessibilityService
import com.example.service.FocusGuardForegroundService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * End-to-end virtual Android 16 (Robolectric API 36) verification suite covering BOTH engines:
 * - Engine 1: FocusBlockAccessibilityService (instant window events + GLOBAL_ACTION_HOME)
 * - Engine 2: FocusGuardForegroundService (UsageStats polling + TYPE_APPLICATION_OVERLAY without Accessibility)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusBlockingRobolectricTest {

    private lateinit var app: FocusBlockApp
    private lateinit var service: FocusBlockAccessibilityService

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        val controller = Robolectric.buildService(FocusBlockAccessibilityService::class.java).create()
        service = controller.get()

        val connectMethod = FocusBlockAccessibilityService::class.java.getDeclaredMethod("onServiceConnected")
        connectMethod.isAccessible = true
        connectMethod.invoke(service)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        service.onDestroy()
        app.enforcementEngine.overlayManager.dismiss()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        AppDatabase.resetForTesting()
    }

    @Test(timeout = 15_000)
    fun quickBlock_blocklist_blocksTargetApp_showsOverlay_ejectsHome_andLogsEvent() = runBlocking {
        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("com.google.android.youtube"),
            listMode = AppListMode.BLOCKLIST
        )

        val allowedBlocked = service.evaluateAndEnforce("com.android.calculator2")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Unselected app should not be blocked", allowedBlocked)
        assertFalse("Overlay should not appear for allowed app", service.overlayManager.isShowing)

        val blocked = service.evaluateAndEnforce("com.google.android.youtube")
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Selected app must be blocked", blocked)
        assertTrue("Blocking overlay must be attached", service.overlayManager.isShowing)

        val performedActions = Shadows.shadowOf(service).globalActionsPerformed
        assertTrue(
            "GLOBAL_ACTION_HOME must be performed to kick blocked app to background",
            performedActions.contains(AccessibilityService.GLOBAL_ACTION_HOME)
        )

        val events = app.repository.recentBlockEvents.first()
        assertTrue(
            "Blocked attempt must be persisted in Room block_events",
            events.any { it.packageName == "com.google.android.youtube" && it.ruleName == "빠른 차단" }
        )

        service.overlayManager.dismiss()
        assertFalse("Overlay should detach cleanly after dismiss", service.overlayManager.isShowing)
    }

    @Test(timeout = 15_000)
    fun quickBlock_allowlist_blocksUnlisted_andRespectsGlobalAlwaysAllowed() = runBlocking {
        app.repository.saveGlobalAllowlist(setOf("com.android.dialer"))
        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("com.google.android.keep"),
            listMode = AppListMode.ALLOWLIST
        )

        assertFalse(service.evaluateAndEnforce("com.google.android.keep"))
        assertFalse(service.evaluateAndEnforce("com.android.dialer"))
        // Samsung One UI Home launcher must NEVER be blocked even in ALLOWLIST mode
        assertFalse(service.evaluateAndEnforce("com.sec.android.app.launcher"))

        val blocked = service.evaluateAndEnforce("com.instagram.android")
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Unlisted app in ALLOWLIST mode must be blocked", blocked)
        assertTrue("Overlay must be visible for blocked Instagram", service.overlayManager.isShowing)
    }

    @Test(timeout = 15_000)
    fun activeScheduleProfile_blocksViaRealAccessibilityEvent_andResetsDebounceOnHome() = runBlocking {
        app.repository.stopQuickBlock()
        app.repository.upsertProfile(
            BlockProfileEntity(
                name = "상시 집중 테스트",
                triggerType = BlockTriggerType.SCHEDULE.name,
                listMode = AppListMode.BLOCKLIST.name,
                isEnabled = true,
                packageNamesCsv = "com.zhiliaoapp.musically",
                daysOfWeekCsv = "1,2,3,4,5,6,7",
                startHour = 0,
                startMinute = 0,
                endHour = 23,
                endMinute = 59
            )
        )

        val openEvent = AccessibilityEvent().apply {
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            packageName = "com.zhiliaoapp.musically"
        }
        service.onAccessibilityEvent(openEvent)
        repeat(40) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (service.overlayManager.isShowing) return@repeat
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Overlay must appear after real TYPE_WINDOW_STATE_CHANGED event", service.overlayManager.isShowing)
        assertEquals("com.zhiliaoapp.musically", app.enforcementEngine.lastDetectedPackageFlow.value)

        // Returning to Samsung Launcher resets debounce so immediate re-open is blocked again
        val returnEvent = AccessibilityEvent().apply {
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            packageName = "com.sec.android.app.launcher"
        }
        service.onAccessibilityEvent(returnEvent)
        service.overlayManager.dismiss()

        val reBlocked = service.evaluateAndEnforce("com.zhiliaoapp.musically")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Re-opening blocked app immediately after Home must be blocked again", reBlocked)
        assertTrue(service.overlayManager.isShowing)
    }

    @Test(timeout = 15_000)
    fun foregroundWatchdogService_blocksAppEvenWhenAccessibilityIsCompletelyOff() = runBlocking {
        // Disconnect AccessibilityService completely to simulate sideloaded Restricted Settings state
        service.onDestroy()
        assertFalse(FocusBlockAccessibilityService.isConnectedFlow.value)

        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("com.google.android.youtube"),
            listMode = AppListMode.BLOCKLIST
        )

        val guardController = Robolectric.buildService(FocusGuardForegroundService::class.java).create()
        val guardService = guardController.get()
        guardService.foregroundPackageProviderOverride = { "com.google.android.youtube" }

        val shouldKeepRunning = guardService.pollOnce(app = app, powerManager = null)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Watchdog must keep running while Quick Block is active", shouldKeepRunning)
        assertTrue(
            "Overlay shield MUST attach via Foreground Watchdog even when Accessibility is OFF",
            app.enforcementEngine.overlayManager.isShowing
        )
        assertEquals("포그라운드 감시", app.enforcementEngine.lastEngineSourceFlow.value)

        val events = app.repository.recentBlockEvents.first()
        assertTrue(
            "Watchdog block event must be logged in Room DB",
            events.any { it.packageName == "com.google.android.youtube" }
        )

        guardService.onDestroy()
    }

    @Test(timeout = 15_000)
    fun overlayManager_homeButtonDismissesShieldAndTriggersCallback() {
        var homeClicked = false
        val manager = BlockShieldOverlayManager(app)
        manager.show(
            appName = "YouTube",
            ruleName = "빠른 차단",
            detailText = "집중 시간입니다",
            remainingMillis = 60_000L,
            enforceMindfulPause = false,
            accessibilityContext = service,
            onGoHome = { homeClicked = true },
            onOpenFocusBlock = {}
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(manager.isShowing)

        val field = BlockShieldOverlayManager::class.java.getDeclaredField("overlayView")
        field.isAccessible = true
        val rootView = field.get(manager) as android.view.View
        val homeBtn = rootView.findViewById<android.view.View>(BlockShieldOverlayManager.ID_GO_HOME_BUTTON)
        homeBtn.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Home callback must fire", homeClicked)
        assertFalse("Overlay must dismiss after tapping Home", manager.isShowing)
    }

    @Test(timeout = 15_000)
    fun strictMode_mindfulPause_locksHomeButtonInitiallyWhenBlocking() = runBlocking {
        app.repository.activateStrictMode(
            durationMillis = 60 * 60_000L,
            lockProfiles = true,
            lockQuickBlock = true,
            enforceMindfulPause = true
        )
        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("com.twitter.android"),
            listMode = AppListMode.BLOCKLIST
        )

        val blocked = service.evaluateAndEnforce("com.twitter.android")
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("App must be blocked under Strict Mode", blocked)
        assertTrue("Overlay must be visible", service.overlayManager.isShowing)

        val field = BlockShieldOverlayManager::class.java.getDeclaredField("overlayView")
        field.isAccessible = true
        val rootView = field.get(service.overlayManager) as android.view.View
        val homeBtn = rootView.findViewById<android.view.View>(BlockShieldOverlayManager.ID_GO_HOME_BUTTON)
        assertFalse("Home button must be disabled during 10s Strict Mode mindful pause", homeBtn.isEnabled)
    }

    @Test(timeout = 15_000)
    fun websiteGuard_browserUrlInspection_blocksDomainAndKeywordBypass() = runBlocking {
        app.repository.saveWebsiteGuardConfig(
            com.example.data.local.WebsiteGuardConfigEntity(
                isEnabled = true,
                blockDohResolvers = true,
                blockBypassApps = true,
                blockBrowserUrlBar = true
            )
        )
        app.repository.addBlockedWebsite(
            pattern = "youtube.com",
            ruleType = com.example.data.local.WebsiteRuleType.DOMAIN,
            label = "유튜브"
        )

        val blocked = service.evaluateBrowserUrlAndEnforce(
            app = app,
            rawUrl = "https://m.youtube.com/shorts/bypass123"
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Browser URL inspection must block m.youtube.com even if DoH/Private DNS is active", blocked)
        assertTrue("Website shield overlay must be attached", service.overlayManager.isShowing)

        val events = app.repository.recentBlockEvents.first()
        assertTrue(
            "Website block event must be logged in Room v3 database",
            events.any { it.packageName == "web:m.youtube.com" && it.ruleName == "웹사이트 차단" }
        )
    }

    @Test(timeout = 15_000)
    fun websiteGuard_antiBypass_blocksThirdPartyVpnAndTorApps() = runBlocking {
        app.repository.stopQuickBlock()
        app.repository.saveWebsiteGuardConfig(
            com.example.data.local.WebsiteGuardConfigEntity(
                isEnabled = true,
                blockDohResolvers = true,
                blockBypassApps = true,
                blockBrowserUrlBar = true
            )
        )

        val blockedVpn = service.evaluateAndEnforce("ch.protonvpn.android")
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Third-party VPN bypass app must be blocked when anti-bypass is enabled", blockedVpn)
        assertTrue("Shield overlay must appear for blocked VPN app", service.overlayManager.isShowing)
    }

    @Test(timeout = 15_000)
    fun blockedAppIconState_andWidgetBitmapRenderer_workCleanly() {
        val quickState = com.example.data.local.QuickBlockStateEntity(
            isActive = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L,
            totalDurationMillis = 60_000L,
            selectedPackagesCsv = "com.google.android.youtube",
            listMode = AppListMode.BLOCKLIST.name
        )
        val uiState = com.example.ui.viewmodel.FocusUiState(
            nowMillis = System.currentTimeMillis(),
            quickBlock = quickState,
            globalAllowlist = com.example.data.local.GlobalAllowlistEntity(
                allowedPackagesCsv = "com.android.dialer",
                defaultsInitialized = true
            )
        )

        assertTrue(
            "Actively blocked app must switch icon to dimmed+locked state",
            uiState.isPackageCurrentlyBlocked("com.google.android.youtube")
        )
        assertFalse(
            "Unblocked app must keep normal vibrant icon state",
            uiState.isPackageCurrentlyBlocked("com.android.calculator2")
        )
        assertFalse(
            "Global always-allowed app must never show as blocked",
            uiState.isPackageCurrentlyBlocked("com.android.dialer")
        )

        val blockedBmp = com.example.widget.FocusStatusWidgetProvider.renderStyledAppIconBitmap(
            app = app,
            pkg = "com.google.android.youtube",
            isBlocked = true
        )
        assertEquals(112, blockedBmp.width)
        assertEquals(112, blockedBmp.height)
        assertEquals(android.graphics.Bitmap.Config.ARGB_8888, blockedBmp.config)
    }

    @Test(timeout = 15_000)
    fun top300Websites_batchInsertDeduplicateAndClearAll_workInRoom() = runBlocking {
        val pairs = com.example.service.TopWebsitesCatalog.ALL_TOP_300.map { it.domain to it.label }
        val firstInserted = app.repository.addBlockedWebsitesBatch(pairs)
        assertEquals("First batch import should insert all 300 sites", 300, firstInserted)

        val secondInserted = app.repository.addBlockedWebsitesBatch(pairs)
        assertEquals("Re-importing same 300 sites should add 0 duplicates", 0, secondInserted)

        val stored = app.repository.blockedWebsites.first()
        assertEquals(300, stored.size)

        app.repository.clearAllBlockedWebsites()
        assertEquals(0, app.repository.blockedWebsites.first().size)
    }

    @Test(timeout = 15_000)
    fun focusLauncherActivity_launchesCleanly_andHomeAliasStartsDisabled() {
        val aliasComponent = android.content.ComponentName(
            app,
            com.example.ui.viewmodel.FocusViewModel.HOME_LAUNCHER_ALIAS_CLASS
        )
        val initialState = app.packageManager.getComponentEnabledSetting(aliasComponent)
        assertFalse(
            "Opt-in Default Home Launcher alias must NOT be enabled by default",
            initialState == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        )

        val controller = Robolectric.buildActivity(FocusLauncherActivity::class.java)
            .create()
            .start()
            .resume()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("FocusLauncherActivity must remain active and not finish on launch", controller.get().isFinishing)
        controller.pause().stop().destroy()
    }

    @Test(timeout = 15_000)
    fun earphoneAlarm_roomCrudAndScheduler_workOnApi36() = runBlocking {
        val alarm = com.example.data.local.EarphoneAlarmEntity(
            label = "독서실 이어폰 알람",
            hour = 6,
            minute = 45,
            daysOfWeekCsv = "1,2,3,4,5",
            isEnabled = true,
            earphoneOnly = true,
            ringInSilentOrVibrate = true,
            vibrateWhenSoundSuppressed = true,
            soundTitle = "기본 알람음",
            volumePercent = 75,
            vibrationEnabled = true,
            vibrationIntensity = 3,
            vibrationPattern = com.example.data.local.AlarmVibrationPattern.HEARTBEAT.name,
            snoozeMinutes = 5
        )
        val savedId = app.repository.upsertEarphoneAlarm(alarm)
        assertTrue("Inserted alarm id must be positive", savedId > 0L)

        val stored = app.repository.getEarphoneAlarmById(savedId)
        assertEquals("독서실 이어폰 알람", stored?.label)
        assertEquals(75, stored?.volumePercent)
        assertTrue(stored?.earphoneOnly == true)

        val triggerAt = com.example.service.EarphoneAlarmScheduler.scheduleAlarm(app, stored!!)
        assertTrue("Scheduled trigger must be in the future", (triggerAt ?: 0L) > System.currentTimeMillis())

        app.repository.setEarphoneAlarmEnabled(savedId, false)
        assertEquals(false, app.repository.getEarphoneAlarmById(savedId)?.isEnabled)

        com.example.service.EarphoneAlarmScheduler.cancelAlarm(app, savedId)
        app.repository.deleteEarphoneAlarm(savedId)
        assertEquals(null, app.repository.getEarphoneAlarmById(savedId))
    }

    @Test(timeout = 15_000)
    fun alarmRingingActivity_launchesCleanlyInPreviewModeOnApi36() {
        val intent = android.content.Intent(app, AlarmRingingActivity::class.java).apply {
            putExtra(AlarmRingingActivity.EXTRA_PREVIEW_MODE, true)
        }
        val controller = Robolectric.buildActivity(AlarmRingingActivity::class.java, intent)
            .create()
            .start()
            .resume()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertFalse("AlarmRingingActivity must stay open in preview mode", controller.get().isFinishing)
        controller.pause().stop().destroy()
    }

    @Test(timeout = 15_000)
    fun databaseUpgrade_v1ToV4_and_v3ToV4_preserveAllManualUserSettings() = runBlocking {
        // 1) Simulate an existing v3 installation upgrading in-place to v4
        app.stopBackgroundPreservationForTesting()
        AppDatabase.resetForTesting()
        val dbFile = app.getDatabasePath("focus_block.db")
        dbFile.parentFile?.mkdirs()
        app.deleteDatabase("focus_block.db")
        if (dbFile.exists()) dbFile.delete()

        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL(
                """
                CREATE TABLE block_profiles (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    triggerType TEXT NOT NULL,
                    listMode TEXT NOT NULL,
                    isEnabled INTEGER NOT NULL,
                    packageNamesCsv TEXT NOT NULL,
                    daysOfWeekCsv TEXT NOT NULL,
                    startHour INTEGER NOT NULL,
                    startMinute INTEGER NOT NULL,
                    endHour INTEGER NOT NULL,
                    endMinute INTEGER NOT NULL,
                    dailyLimitMinutes INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE quick_block_state (
                    id INTEGER NOT NULL PRIMARY KEY,
                    isActive INTEGER NOT NULL,
                    endTimeMillis INTEGER NOT NULL,
                    totalDurationMillis INTEGER NOT NULL,
                    selectedPackagesCsv TEXT NOT NULL,
                    listMode TEXT NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE global_allowlist (
                    id INTEGER NOT NULL PRIMARY KEY,
                    allowedPackagesCsv TEXT NOT NULL,
                    defaultsInitialized INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE strict_mode_state (
                    id INTEGER NOT NULL PRIMARY KEY,
                    isActive INTEGER NOT NULL,
                    endTimeMillis INTEGER NOT NULL,
                    totalDurationMillis INTEGER NOT NULL,
                    lockProfiles INTEGER NOT NULL,
                    lockQuickBlock INTEGER NOT NULL,
                    enforceMindfulPause INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE block_events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    packageName TEXT NOT NULL,
                    appName TEXT NOT NULL,
                    ruleName TEXT NOT NULL,
                    timestamp INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE blocked_websites (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    pattern TEXT NOT NULL,
                    ruleType TEXT NOT NULL,
                    label TEXT NOT NULL,
                    isEnabled INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE website_guard_config (
                    id INTEGER NOT NULL PRIMARY KEY,
                    isEnabled INTEGER NOT NULL,
                    blockDohResolvers INTEGER NOT NULL,
                    blockBypassApps INTEGER NOT NULL,
                    blockBrowserUrlBar INTEGER NOT NULL
                )
                """.trimIndent()
            )

            sqlite.execSQL(
                """
                INSERT INTO block_profiles VALUES
                (7, '내 수동 야간집중', 'SCHEDULE', 'ALLOWLIST', 1, 'com.kakao.talk,com.nhn.android.search', '1,2,3,4,5', 22, 0, 7, 0, 30, 1700000000000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO quick_block_state VALUES
                (1, 0, 0, 0, 'com.google.android.youtube,com.instagram.android', 'BLOCKLIST')
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO global_allowlist VALUES (1, 'com.custom.phone', 1)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO blocked_websites VALUES (11, 'dcinside.com', 'DOMAIN', '디시인사이드', 1, 1700000000000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO website_guard_config VALUES (1, 1, 1, 1, 1)
                """.trimIndent()
            )
            sqlite.version = 3
        }

        val upgradedDb = AppDatabase.getInstance(app)
        val repo = com.example.data.repository.FocusRepository(upgradedDb.focusDao())

        val profiles = repo.getEnabledProfiles()
        assertEquals(1, profiles.size)
        assertEquals("내 수동 야간집중", profiles.first().name)
        assertEquals(AppListMode.ALLOWLIST, profiles.first().parsedListMode)

        val quick = repo.getQuickBlockStateSnapshot()
        assertEquals(setOf("com.google.android.youtube", "com.instagram.android"), quick.selectedPackages)

        // Seeding defaults on update must NEVER overwrite user's manual allowlist
        repo.seedGlobalAllowlistDefaultsIfNeeded(setOf("com.android.settings", "com.android.dialer"))
        val allowlist = repo.getGlobalAllowlistSnapshot()
        assertEquals(setOf("com.custom.phone"), allowlist.allowedPackages)

        val websites = repo.getEnabledBlockedWebsites()
        assertEquals(1, websites.size)
        assertEquals("dcinside.com", websites.first().pattern)
        assertTrue(repo.getWebsiteGuardConfigSnapshot().isEnabled)

        // New v4 table must be immediately usable
        val alarmId = repo.upsertEarphoneAlarm(com.example.data.local.EarphoneAlarmEntity(label = "업데이트 후 알람"))
        assertTrue(alarmId > 0L)

        // 2) Also verify v1 -> v2 -> v3 -> v4 chained lossless migration
        AppDatabase.resetForTesting()
        if (dbFile.exists()) dbFile.delete()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL(
                """
                CREATE TABLE block_profiles (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    triggerType TEXT NOT NULL,
                    isEnabled INTEGER NOT NULL,
                    packageNamesCsv TEXT NOT NULL,
                    daysOfWeekCsv TEXT NOT NULL,
                    startHour INTEGER NOT NULL,
                    startMinute INTEGER NOT NULL,
                    endHour INTEGER NOT NULL,
                    endMinute INTEGER NOT NULL,
                    dailyLimitMinutes INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE quick_block_state (
                    id INTEGER NOT NULL PRIMARY KEY,
                    isActive INTEGER NOT NULL,
                    endTimeMillis INTEGER NOT NULL,
                    totalDurationMillis INTEGER NOT NULL,
                    selectedPackagesCsv TEXT NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE strict_mode_state (
                    id INTEGER NOT NULL PRIMARY KEY,
                    isActive INTEGER NOT NULL,
                    endTimeMillis INTEGER NOT NULL,
                    totalDurationMillis INTEGER NOT NULL,
                    lockProfiles INTEGER NOT NULL,
                    lockQuickBlock INTEGER NOT NULL,
                    enforceMindfulPause INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE block_events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    packageName TEXT NOT NULL,
                    appName TEXT NOT NULL,
                    ruleName TEXT NOT NULL,
                    timestamp INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO block_profiles VALUES
                (3, 'v1 수동 규칙', 'SCHEDULE', 1, 'com.google.android.youtube', '1,2,3,4,5', 9, 0, 18, 0, 30, 1700000000000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO quick_block_state VALUES (1, 0, 0, 0, 'com.zhiliaoapp.musically')
                """.trimIndent()
            )
            sqlite.version = 1
        }

        val v1UpgradedRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        assertEquals("v1 수동 규칙", v1UpgradedRepo.getEnabledProfiles().first().name)
        assertEquals(setOf("com.zhiliaoapp.musically"), v1UpgradedRepo.getQuickBlockStateSnapshot().selectedPackages)
    }

    @Test(timeout = 15_000)
    fun settingsBackupAndRestore_roundTripPreservesAllManualSettings() = runBlocking {
        app.repository.saveQuickBlockPackages(setOf("com.google.android.youtube", "com.instagram.android"))
        app.repository.saveQuickBlockListMode(AppListMode.ALLOWLIST)
        app.repository.saveGlobalAllowlist(setOf("com.android.dialer", "com.custom.bank"))
        app.repository.upsertProfile(
            BlockProfileEntity(
                name = "도서관 집중",
                triggerType = BlockTriggerType.SCHEDULE.name,
                listMode = AppListMode.BLOCKLIST.name,
                isEnabled = true,
                packageNamesCsv = "com.twitter.android",
                daysOfWeekCsv = "1,2,3,4,5"
            )
        )
        app.repository.saveWebsiteGuardConfig(
            com.example.data.local.WebsiteGuardConfigEntity(
                isEnabled = true,
                blockDohResolvers = true,
                blockBypassApps = true,
                blockBrowserUrlBar = true
            )
        )
        app.repository.addBlockedWebsite("dcinside.com", com.example.data.local.WebsiteRuleType.DOMAIN, "디시")
        app.repository.upsertEarphoneAlarm(
            com.example.data.local.EarphoneAlarmEntity(
                label = "도서관 이어폰 알람",
                hour = 14,
                minute = 20,
                daysOfWeekCsv = "1,3,5",
                earphoneOnly = true,
                ringInSilentOrVibrate = true,
                volumePercent = 65,
                vibrationIntensity = 4
            )
        )

        val snapshotSummary = com.example.service.FocusSettingsBackupManager.saveAutoSnapshot(app, app.repository)
        assertEquals(2, snapshotSummary?.quickBlockAppsCount)
        assertEquals(2, snapshotSummary?.globalAllowlistCount)
        assertEquals(1, snapshotSummary?.profilesCount)
        assertEquals(1, snapshotSummary?.websitesCount)
        assertEquals(1, snapshotSummary?.alarmsCount)
        assertTrue(
            "Automatic snapshot file must exist in internal filesDir",
            com.example.service.FocusSettingsBackupManager.getSnapshotFile(app).exists()
        )

        // When DB already has settings, verifyAndAutoRestoreIfNeeded must NOT overwrite them
        val didOverwriteExisting = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(
            context = app,
            repository = app.repository
        )
        assertFalse("Existing DB settings must be kept untouched", didOverwriteExisting)

        // Simulate empty DB while snapshot file survived (e.g., update/cloud restore)
        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()
        val freshRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        assertEquals(0, freshRepo.getAllProfiles().size)
        assertEquals(0, freshRepo.getAllEarphoneAlarms().size)

        val autoRestored = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(
            context = app,
            repository = freshRepo
        )
        assertTrue("Empty DB must automatically restore from existing snapshot file", autoRestored)
        assertEquals(AppListMode.ALLOWLIST, freshRepo.getQuickBlockStateSnapshot().parsedListMode)
        assertEquals(setOf("com.google.android.youtube", "com.instagram.android"), freshRepo.getQuickBlockStateSnapshot().selectedPackages)
        assertEquals(setOf("com.android.dialer", "com.custom.bank"), freshRepo.getGlobalAllowlistSnapshot().allowedPackages)
        assertEquals("도서관 집중", freshRepo.getAllProfiles().first().name)
        assertEquals("dcinside.com", freshRepo.getAllBlockedWebsites().first().pattern)
        assertEquals("도서관 이어폰 알람", freshRepo.getAllEarphoneAlarms().first().label)
        assertEquals(65, freshRepo.getAllEarphoneAlarms().first().volumePercent)
    }

    @Test(timeout = 15_000)
    fun appThemesAndHomeFolders_persistAndAutoRecoverAcrossUpdate() = runBlocking {
        app.repository.saveAppPreferences(
            com.example.data.local.AppPreferencesEntity(
                id = 1,
                themeMode = com.example.data.local.AppThemeMode.DARK.name,
                colorTheme = com.example.data.local.AppColorTheme.EMERALD.name,
                focusHomeTheme = com.example.data.local.FocusHomeTheme.FOREST.name
            )
        )
        val folderId = app.repository.upsertHomeFolder(
            com.example.data.local.HomeFolderEntity(
                name = "업무 필수",
                packageNamesCsv = "com.slack,com.google.android.gm,com.notion.id",
                colorHex = "#0D9488",
                sortOrder = 0
            )
        )
        assertTrue(folderId > 0L)

        val summary = com.example.service.FocusSettingsBackupManager.saveAutoSnapshot(app, app.repository)
        assertEquals(1, summary?.homeFoldersCount)

        // Simulate clean DB recovery from snapshot
        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()
        val freshRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        val restored = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(app, freshRepo)
        assertTrue("Themes and folders must auto-restore from snapshot", restored)

        val prefs = freshRepo.getAppPreferencesSnapshot()
        assertEquals(com.example.data.local.AppThemeMode.DARK, prefs.parsedThemeMode)
        assertEquals(com.example.data.local.AppColorTheme.EMERALD, prefs.parsedColorTheme)
        assertEquals(com.example.data.local.FocusHomeTheme.FOREST, prefs.parsedFocusHomeTheme)

        val folders = freshRepo.getAllHomeFolders()
        assertEquals(1, folders.size)
        assertEquals("업무 필수", folders.first().name)
        assertEquals(setOf("com.slack", "com.google.android.gm", "com.notion.id"), folders.first().packageSet)
    }

    @Test(timeout = 15_000)
    fun batteryOptimization_guardServiceUsesAdaptivePollingInterval() {
        assertEquals(
            "When AccessibilityService is connected, watchdog must back off to 4000ms safety net",
            4000L,
            FocusGuardForegroundService.computeNextPollIntervalMs(isAccessibilityConnected = true)
        )
        assertEquals(
            "When AccessibilityService is OFF, watchdog must poll every 500ms",
            500L,
            FocusGuardForegroundService.computeNextPollIntervalMs(isAccessibilityConnected = false)
        )
    }

    @Test(timeout = 15_000)
    fun emergencyPass_temporarilyExemptsBlockedAppAndReblocksOnExpiry() = runBlocking {
        val now = System.currentTimeMillis()
        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("viva.republica.toss", "com.google.android.youtube"),
            listMode = AppListMode.BLOCKLIST
        )

        // Activate a 2-minute emergency pass for Toss
        app.repository.saveEmergencyPassState(
            com.example.data.local.EmergencyPassEntity(
                id = 1,
                activePackageName = "viva.republica.toss",
                activeAppName = "토스",
                passEndTimeMillis = now + 2 * 60_000L,
                cooldownEndTimeMillis = now + 62 * 60_000L,
                durationMinutes = 2,
                cooldownMinutes = 60
            )
        )

        val tossBlockedDuringPass = service.evaluateAndEnforce("viva.republica.toss")
        assertFalse("Toss must NOT be blocked while Emergency Pass is active", tossBlockedDuringPass)

        val youtubeBlockedDuringPass = service.evaluateAndEnforce("com.google.android.youtube")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Other blocked apps must still be blocked during Toss emergency pass", youtubeBlockedDuringPass)
        service.overlayManager.dismiss()

        // Expire emergency pass -> Toss must immediately be blocked again
        app.repository.saveEmergencyPassState(
            com.example.data.local.EmergencyPassEntity(
                id = 1,
                activePackageName = "viva.republica.toss",
                activeAppName = "토스",
                passEndTimeMillis = now - 5_000L,
                cooldownEndTimeMillis = now + 55 * 60_000L,
                durationMinutes = 2,
                cooldownMinutes = 60
            )
        )
        val tossBlockedAfterExpiry = service.evaluateAndEnforce("viva.republica.toss")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Toss must be re-blocked immediately after Emergency Pass expires", tossBlockedAfterExpiry)
    }

    @Test(timeout = 15_000)
    fun contextTriggers_persistInRoomV6AndAutoRecoverFromSnapshot() = runBlocking {
        app.repository.saveContextTriggerConfig(
            com.example.data.local.ContextTriggerConfigEntity(
                id = 1,
                triggerOnChargingAtNight = true,
                chargingNightStartHour = 23,
                chargingNightEndHour = 6,
                triggerOnEarphoneConnected = true,
                triggerOnWifiConnected = false,
                autoFocusDurationMinutes = 60
            )
        )
        com.example.service.FocusSettingsBackupManager.saveAutoSnapshot(app, app.repository)

        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()
        val freshRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        val restored = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(app, freshRepo)
        assertTrue("Context triggers must auto-restore from snapshot", restored)

        val restoredCfg = freshRepo.getContextTriggerConfigSnapshot()
        assertTrue(restoredCfg.triggerOnChargingAtNight)
        assertTrue(restoredCfg.triggerOnEarphoneConnected)
        assertFalse(restoredCfg.triggerOnWifiConnected)
        assertEquals(23, restoredCfg.chargingNightStartHour)
        assertEquals(6, restoredCfg.chargingNightEndHour)
        assertEquals(60, restoredCfg.autoFocusDurationMinutes)
    }

    @Test(timeout = 15_000)
    fun earphoneTimer_roomV7PersistenceAutoRestoreAndScheduler_workOnApi36() = runBlocking {
        val now = System.currentTimeMillis()
        val endAt = now + 20 * 60_000L
        val timer = com.example.data.local.EarphoneTimerStateEntity(
            id = 1,
            label = "시험 대비 집중 타이머",
            totalDurationMillis = 20 * 60_000L,
            endTimeMillis = endAt,
            pausedRemainingMillis = 0L,
            isRunning = true,
            isPaused = false,
            earphoneOnly = true,
            ringInSilentOrVibrate = true,
            vibrateWhenSoundSuppressed = false,
            volumePercent = 65,
            vibrationEnabled = true,
            vibrationPattern = com.example.data.local.AlarmVibrationPattern.HEARTBEAT.name
        )
        app.repository.saveEarphoneTimerState(timer)
        com.example.service.EarphoneAlarmScheduler.scheduleTimer(app, endAt)

        val stored = app.repository.getEarphoneTimerStateSnapshot()
        assertEquals("시험 대비 집중 타이머", stored.label)
        assertTrue(stored.isCurrentlyRunning(now + 1000L))
        assertEquals(65, stored.volumePercent)
        assertFalse(stored.vibrateWhenSoundSuppressed)

        // Save automatic snapshot & simulate clean DB recovery on update
        com.example.service.FocusSettingsBackupManager.saveAutoSnapshot(app, app.repository)
        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()

        val freshRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        val restored = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(app, freshRepo)
        assertTrue("Snapshot containing Earphone Timer prefs must auto-restore", restored)

        val restoredTimer = freshRepo.getEarphoneTimerStateSnapshot()
        assertEquals("시험 대비 집중 타이머", restoredTimer.label)
        assertEquals(20 * 60_000L, restoredTimer.totalDurationMillis)
        assertEquals(65, restoredTimer.volumePercent)
        assertFalse(restoredTimer.vibrateWhenSoundSuppressed)
        assertEquals(com.example.data.local.AlarmVibrationPattern.HEARTBEAT.name, restoredTimer.vibrationPattern)

        com.example.service.EarphoneAlarmScheduler.cancelTimer(app)
    }

    @Test(timeout = 15_000)
    fun appLaunchRoutineAndHomeWallpaper_persistInRoomV9AndAutoRecoverFromSnapshot() = runBlocking {
        // Save independent home wallpaper color + app-wide color theme
        app.repository.saveAppPreferences(
            com.example.data.local.AppPreferencesEntity(
                id = 1,
                themeMode = com.example.data.local.AppThemeMode.DARK.name,
                colorTheme = com.example.data.local.AppColorTheme.EMERALD.name,
                lightColorTheme = com.example.data.local.AppColorTheme.VIOLET.name,
                focusHomeTheme = com.example.data.local.FocusHomeTheme.AURORA.name,
                homeBackgroundMode = com.example.data.local.HomeBackgroundMode.PRESET_COLOR.name,
                customHomeColorHex = "#1D1336",
                homeBackgroundDimAlpha = 0.45f,
                appLanguage = com.example.data.local.AppLanguage.ENGLISH.name
            )
        )

        val routine = com.example.data.local.AppLaunchRoutineEntity(
            label = "아침 학교 출석체크",
            targetPackageName = "com.everytime.v2",
            targetAppName = "에브리타임",
            hour = 8,
            minute = 50,
            daysOfWeekCsv = "1,2,3,4,5",
            isEnabled = true,
            wakeScreenWhenLocked = true
        )
        val savedId = app.repository.upsertAppLaunchRoutine(routine)
        assertTrue("Inserted routine ID must be positive", savedId > 0L)

        val storedRoutine = app.repository.getAppLaunchRoutineById(savedId)
        assertEquals("아침 학교 출석체크", storedRoutine?.label)
        assertEquals("com.everytime.v2", storedRoutine?.targetPackageName)
        assertTrue(storedRoutine?.wakeScreenWhenLocked == true)

        val scheduledAt = com.example.service.AppRoutineScheduler.scheduleRoutine(app, storedRoutine!!)
        assertTrue("Scheduled routine trigger must be in the future", (scheduledAt ?: 0L) > System.currentTimeMillis())

        // Save snapshot, wipe DB, and verify seamless auto-recovery
        com.example.service.FocusSettingsBackupManager.saveAutoSnapshot(app, app.repository)
        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()

        val freshRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        val restored = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(app, freshRepo)
        assertTrue("Snapshot containing routines & wallpaper prefs must auto-restore", restored)

        val restoredPrefs = freshRepo.getAppPreferencesSnapshot()
        assertEquals(com.example.data.local.AppColorTheme.EMERALD.name, restoredPrefs.colorTheme)
        assertEquals(com.example.data.local.AppColorTheme.VIOLET.name, restoredPrefs.lightColorTheme)
        assertEquals(com.example.data.local.AppColorTheme.VIOLET, restoredPrefs.resolvedColorTheme(darkTheme = false))
        assertEquals(com.example.data.local.AppColorTheme.EMERALD, restoredPrefs.resolvedColorTheme(darkTheme = true))
        assertEquals(com.example.data.local.HomeBackgroundMode.PRESET_COLOR.name, restoredPrefs.homeBackgroundMode)
        assertEquals("#1D1336", restoredPrefs.customHomeColorHex)
        assertEquals(0.45f, restoredPrefs.homeBackgroundDimAlpha, 0.01f)
        assertEquals(com.example.data.local.AppLanguage.ENGLISH, restoredPrefs.parsedLanguage)

        val restoredRoutines = freshRepo.getAllAppLaunchRoutines()
        assertEquals(1, restoredRoutines.size)
        assertEquals("com.everytime.v2", restoredRoutines.first().targetPackageName)
        assertEquals("아침 학교 출석체크", restoredRoutines.first().label)
        assertEquals("1,2,3,4,5", restoredRoutines.first().daysOfWeekCsv)

        com.example.service.AppRoutineScheduler.cancelRoutine(app, savedId)
    }

    @Test(timeout = 15_000)
    fun routineLaunchActivity_handlesMissingPackageGracefullyOnApi36() {
        val intent = android.content.Intent(app, RoutineLaunchActivity::class.java).apply {
            putExtra(RoutineLaunchActivity.EXTRA_ROUTINE_ID, 42L)
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_PACKAGE, "com.example.nonexistent.campus")
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_APP_NAME, "캠퍼스 앱")
            putExtra(RoutineLaunchActivity.EXTRA_ROUTINE_LABEL, "수업 출석 체크")
            putExtra(RoutineLaunchActivity.EXTRA_WAKE_WHEN_LOCKED, true)
            putExtra(RoutineLaunchActivity.EXTRA_PREVIEW_MODE, true)
        }
        val controller = Robolectric.buildActivity(RoutineLaunchActivity::class.java, intent)
            .create()
            .start()
            .resume()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertFalse("RoutineLaunchActivity should stay visible with fallback handoff UI if target app isn't launched immediately", controller.get().isFinishing)
        controller.pause().stop().destroy()
    }

    @Test(timeout = 15_000)
    fun linkRoutine_normalizesUrlsPersistsInRoomV12AndRecoversFromSnapshot() = runBlocking {
        assertEquals(
            "https://portal.korea.ac.kr/login",
            com.example.service.AppRoutineScheduler.normalizeRoutineUrl("portal.korea.ac.kr/login")
        )
        assertEquals(
            "https://example.com",
            com.example.service.AppRoutineScheduler.normalizeRoutineUrl("  HTTPS://example.com  ")
        )
        assertEquals(
            "http://localhost:8080/check",
            com.example.service.AppRoutineScheduler.normalizeRoutineUrl("http://localhost:8080/check")
        )
        assertEquals(null, com.example.service.AppRoutineScheduler.normalizeRoutineUrl(""))
        assertEquals(null, com.example.service.AppRoutineScheduler.normalizeRoutineUrl("not a url"))
        assertEquals(null, com.example.service.AppRoutineScheduler.normalizeRoutineUrl("javascript:alert(1)"))
        assertEquals(null, com.example.service.AppRoutineScheduler.normalizeRoutineUrl("file:///etc/passwd"))
        assertEquals(null, com.example.service.AppRoutineScheduler.normalizeRoutineUrl("intent://scan"))

        val linkRoutine = com.example.data.local.AppLaunchRoutineEntity(
            label = "학교 LMS 출석",
            targetPackageName = "",
            targetAppName = "lms.univ.ac.kr",
            targetUrl = "https://lms.univ.ac.kr/attendance",
            hour = 9,
            minute = 0,
            daysOfWeekCsv = "1,3,5",
            isEnabled = true,
            wakeScreenWhenLocked = true
        )
        assertTrue(linkRoutine.isLinkRoutine)
        assertTrue(linkRoutine.hasValidTarget)
        assertEquals("lms.univ.ac.kr", linkRoutine.displayTargetTitle)

        val savedId = app.repository.upsertAppLaunchRoutine(linkRoutine)
        assertTrue(savedId > 0L)
        val stored = app.repository.getAppLaunchRoutineById(savedId)!!
        assertEquals("https://lms.univ.ac.kr/attendance", stored.targetUrl)
        assertTrue(stored.isLinkRoutine)

        val triggerAt = com.example.service.AppRoutineScheduler.scheduleRoutine(app, stored)
        assertTrue("Link routine must schedule in the future", (triggerAt ?: 0L) > System.currentTimeMillis())

        com.example.service.FocusSettingsBackupManager.saveAutoSnapshot(app, app.repository)
        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()

        val freshRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())
        val restored = com.example.service.FocusSettingsBackupManager.verifyAndAutoRestoreIfNeeded(app, freshRepo)
        assertTrue("Snapshot containing link routine must auto-restore", restored)

        val restoredRoutines = freshRepo.getAllAppLaunchRoutines()
        assertEquals(1, restoredRoutines.size)
        assertEquals("https://lms.univ.ac.kr/attendance", restoredRoutines.first().targetUrl)
        assertTrue(restoredRoutines.first().isLinkRoutine)
        assertEquals("학교 LMS 출석", restoredRoutines.first().label)

        com.example.service.AppRoutineScheduler.cancelRoutine(app, savedId)
    }

    @Test(timeout = 15_000)
    fun routineLaunchActivity_rendersLinkRoutinePreviewCleanly() {
        val intent = android.content.Intent(app, RoutineLaunchActivity::class.java).apply {
            putExtra(RoutineLaunchActivity.EXTRA_ROUTINE_ID, 77L)
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_URL, "https://lms.univ.ac.kr/attendance")
            putExtra(RoutineLaunchActivity.EXTRA_TARGET_APP_NAME, "lms.univ.ac.kr")
            putExtra(RoutineLaunchActivity.EXTRA_ROUTINE_LABEL, "출석 페이지 열기")
            putExtra(RoutineLaunchActivity.EXTRA_WAKE_WHEN_LOCKED, true)
            putExtra(RoutineLaunchActivity.EXTRA_PREVIEW_MODE, true)
        }
        val controller = Robolectric.buildActivity(RoutineLaunchActivity::class.java, intent)
            .create()
            .start()
            .resume()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertFalse(controller.get().isFinishing)
        controller.pause().stop().destroy()
    }

    @Test(timeout = 15_000)
    fun strictTamperDetector_detectsUninstallForceStopAccessibilityAndAdminRevokeOnlyForFocusBlock() {
        val myPkg = app.packageName

        // 1. Uninstall attempt in Package Installer
        assertEquals(
            com.example.service.StrictTamperDetector.TamperReason.UNINSTALL,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.google.android.packageinstaller",
                visibleTexts = listOf("포커스블록", "이 앱을 제거하시겠습니까?", "제거", "취소"),
                selfPackageName = myPkg
            )
        )

        // 2. Force stop in Android Settings App Info for FocusBlock
        assertEquals(
            com.example.service.StrictTamperDetector.TamperReason.FORCE_STOP,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.android.settings",
                visibleTexts = listOf("애플리케이션 정보", "포커스블록", "강제 중지", "저장공간"),
                selfPackageName = myPkg
            )
        )

        // 3. Accessibility service toggle screen for FocusBlock
        assertEquals(
            com.example.service.StrictTamperDetector.TamperReason.ACCESSIBILITY_REVOKE,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.android.settings",
                visibleTexts = listOf("접근성", "포커스블록", "사용 안 함"),
                selfPackageName = myPkg
            )
        )

        // 4. Device Admin deactivation screen for FocusBlock
        assertEquals(
            com.example.service.StrictTamperDetector.TamperReason.DEVICE_ADMIN_REVOKE,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.android.settings",
                visibleTexts = listOf("기기 관리자 앱", "FocusBlock", "비활성화"),
                selfPackageName = myPkg
            )
        )

        // 5. Unrelated Settings screen (Wi-Fi / Sound) must NOT trigger
        assertEquals(
            null,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.android.settings",
                visibleTexts = listOf("Wi-Fi", "연결됨", "소리 및 진동"),
                selfPackageName = myPkg
            )
        )

        // 6. Uninstalling another app (not FocusBlock) must NOT trigger
        assertEquals(
            null,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.google.android.packageinstaller",
                visibleTexts = listOf("YouTube", "이 앱을 제거하시겠습니까?", "제거"),
                selfPackageName = myPkg
            )
        )

        // 7. Non-settings app mentioning FocusBlock must NOT trigger
        assertEquals(
            null,
            com.example.service.StrictTamperDetector.detectTamperReason(
                packageName = "com.kakao.talk",
                visibleTexts = listOf("포커스블록", "강제 중지", "삭제"),
                selfPackageName = myPkg
            )
        )
    }

    @Test(timeout = 15_000)
    fun strictModePreventTampering_persistsInRoomV13AndEnforcesOnlyWhenLockedAndEnabled() = runBlocking {
        // Unlocked by default -> must NOT trigger
        val blockedWhileUnlocked = service.evaluateStrictTamperAndEnforce(
            candidatePkg = "com.android.settings",
            visibleTexts = listOf("애플리케이션 정보", "포커스블록", "강제 중지")
        )
        assertFalse("Tamper guard must not trigger while Strict Mode is unlocked", blockedWhileUnlocked)

        // Activate Strict Mode with preventTampering = true
        app.repository.activateStrictMode(
            durationMillis = 60 * 60_000L,
            lockProfiles = true,
            lockQuickBlock = true,
            enforceMindfulPause = true,
            preventTampering = true
        )
        val storedStrict = app.repository.getStrictModeStateSnapshot()
        assertTrue(storedStrict.preventTampering)
        assertTrue(storedStrict.isCurrentlyLocked(System.currentTimeMillis()))

        val blockedWhileLocked = service.evaluateStrictTamperAndEnforce(
            candidatePkg = "com.android.settings",
            visibleTexts = listOf("애플리케이션 정보", "포커스블록", "강제 중지")
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Tamper guard must block FocusBlock force-stop while Strict Mode is locked", blockedWhileLocked)
        service.overlayManager.dismiss()

        // Activate Strict Mode with preventTampering = false -> must NOT trigger
        app.repository.activateStrictMode(
            durationMillis = 60 * 60_000L,
            lockProfiles = true,
            lockQuickBlock = true,
            enforceMindfulPause = true,
            preventTampering = false
        )
        val blockedWhenDisabled = service.evaluateStrictTamperAndEnforce(
            candidatePkg = "com.android.settings",
            visibleTexts = listOf("애플리케이션 정보", "포커스블록", "강제 중지")
        )
        assertFalse("Tamper guard must respect preventTampering = false", blockedWhenDisabled)
    }

    @Test(timeout = 15_000)
    fun settingsBackup_previewValidationAndFullRestoreRoundTripWithReschedule() = runBlocking {
        // Invalid files must fail preview validation cleanly
        var rejectedInvalid = false
        try {
            com.example.service.FocusSettingsBackupManager.parseBackupPreview("{not valid json")
        } catch (_: IllegalArgumentException) {
            rejectedInvalid = true
        }
        assertTrue("Corrupt JSON must be rejected", rejectedInvalid)

        var rejectedForeign = false
        try {
            com.example.service.FocusSettingsBackupManager.parseBackupPreview("""{"hello":"world"}""")
        } catch (_: IllegalArgumentException) {
            rejectedForeign = true
        }
        assertTrue("Non-FocusBlock JSON must be rejected", rejectedForeign)

        // Populate rich settings across folders, schedules, alarms, link routines, websites, theme
        app.repository.upsertHomeFolder(
            com.example.data.local.HomeFolderEntity(
                name = "집중 도구",
                packageNamesCsv = "com.notion.id,com.slack",
                colorHex = "#0D9488",
                sortOrder = 0
            )
        )
        app.repository.upsertProfile(
            com.example.data.local.BlockProfileEntity(
                name = "평일 공부 집중",
                triggerType = com.example.data.local.BlockTriggerType.SCHEDULE.name,
                listMode = AppListMode.BLOCKLIST.name,
                isEnabled = true,
                packageNamesCsv = "com.google.android.youtube",
                daysOfWeekCsv = "1,2,3,4,5",
                startHour = 9,
                startMinute = 0,
                endHour = 18,
                endMinute = 0
            )
        )
        app.repository.upsertEarphoneAlarm(
            com.example.data.local.EarphoneAlarmEntity(
                label = "도서관 기상",
                hour = 7,
                minute = 30,
                daysOfWeekCsv = "1,2,3,4,5",
                isEnabled = true
            )
        )
        app.repository.upsertAppLaunchRoutine(
            com.example.data.local.AppLaunchRoutineEntity(
                label = "수업 출석 링크",
                targetPackageName = "",
                targetAppName = "portal.univ.ac.kr",
                targetUrl = "https://portal.univ.ac.kr/check",
                hour = 8,
                minute = 55,
                daysOfWeekCsv = "1,3,5",
                isEnabled = true
            )
        )

        val (exportedJson, exportedSummary) = com.example.service.FocusSettingsBackupManager.exportToJson(app.repository)
        val preview = com.example.service.FocusSettingsBackupManager.parseBackupPreview(exportedJson)
        assertEquals(1, preview.homeFoldersCount)
        assertEquals(1, preview.profilesCount)
        assertEquals(1, preview.alarmsCount)
        assertEquals(1, preview.appLaunchRoutinesCount)
        assertEquals(exportedSummary.homeFoldersCount, preview.homeFoldersCount)

        // Wipe DB to simulate moving to a new phone, then restore & reschedule
        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()
        val newPhoneRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())

        val restoredSummary = com.example.service.FocusSettingsBackupManager.restoreFromJsonAndReschedule(
            context = app,
            repository = newPhoneRepo,
            jsonText = exportedJson
        )
        assertEquals(1, restoredSummary.homeFoldersCount)
        assertEquals(1, restoredSummary.profilesCount)
        assertEquals(1, restoredSummary.alarmsCount)
        assertEquals(1, restoredSummary.appLaunchRoutinesCount)

        assertEquals("집중 도구", newPhoneRepo.getAllHomeFolders().single().name)
        assertEquals("평일 공부 집중", newPhoneRepo.getAllProfiles().single().name)
        assertEquals("도서관 기상", newPhoneRepo.getAllEarphoneAlarms().single().label)
        assertEquals("https://portal.univ.ac.kr/check", newPhoneRepo.getAllAppLaunchRoutines().single().targetUrl)

        val suggestedName = com.example.service.FocusSettingsBackupManager.buildSuggestedBackupFileName()
        assertTrue(suggestedName.startsWith("FocusBlock_Backup_") && suggestedName.endsWith(".json"))
    }

    @Test(timeout = 15_000)
    fun pomodoroCustomRule_enforcesSelectedRuleDuringFocusAndPausesDuringBreak() = runBlocking {
        val now = System.currentTimeMillis()
        // Quick Block has Instagram, while chosen Pomodoro rule ("공부 모드") blocks YouTube & TikTok
        app.repository.saveQuickBlockPackages(setOf("com.instagram.android"))
        app.repository.saveQuickBlockListMode(AppListMode.BLOCKLIST)

        val pomodoroFocus = com.example.service.PomodoroCycleEngine.createStartedState(
            focusMinutes = 40,
            breakMinutes = 8,
            totalCycles = 6,
            nowMillis = now,
            selectedProfileId = 99L,
            ruleName = "공부 모드",
            rulePackagesCsv = "com.google.android.youtube,com.zhiliaoapp.musically",
            ruleListMode = AppListMode.BLOCKLIST
        )
        app.repository.savePomodoroState(pomodoroFocus)

        // Verify Room v14 persistence of rule & cycle fields
        val stored = app.repository.getPomodoroStateSnapshot()
        assertEquals(99L, stored.selectedProfileId)
        assertEquals("공부 모드", stored.ruleName)
        assertEquals(6, stored.totalCycles)
        assertEquals(40, stored.focusMinutes)
        assertEquals(8, stored.breakMinutes)
        assertTrue(stored.isBlockingNow(now + 1000L))

        // During FOCUS: YouTube (in Pomodoro rule) must be blocked, Instagram (only in idle Quick Block) must NOT
        val youtubeBlocked = service.evaluateAndEnforce("com.google.android.youtube")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Selected Pomodoro rule package must be blocked during focus", youtubeBlocked)
        service.overlayManager.dismiss()

        val instaBlocked = service.evaluateAndEnforce("com.instagram.android")
        assertFalse("Unrelated Quick Block selection must not be overwritten or blocked", instaBlocked)

        // Transition to BREAK: Pomodoro rule must pause blocking while preserving rule fields
        val toBreak = com.example.service.PomodoroCycleEngine.evaluateStep(
            stored,
            now + 40 * 60_000L
        )
        assertEquals(com.example.service.PomodoroTransitionKind.ENTERED_BREAK, toBreak.transition)
        assertEquals("공부 모드", toBreak.nextState.ruleName)
        assertEquals(6, toBreak.nextState.totalCycles)
        app.repository.savePomodoroState(toBreak.nextState)

        val youtubeDuringBreak = service.evaluateAndEnforce("com.google.android.youtube")
        assertFalse("Pomodoro rule must pause during break phase", youtubeDuringBreak)

        // Verify Quick Block selection remained completely untouched
        assertEquals(setOf("com.instagram.android"), app.repository.getQuickBlockStateSnapshot().selectedPackages)
    }

    @Test(timeout = 15_000)
    fun pomodoroSchedule_autoStartsAtScheduledTimeTransitionsInBackgroundAndSurvivesBackupRestore() = runBlocking {
        val now = System.currentTimeMillis()
        val profileId = app.repository.upsertProfile(
            BlockProfileEntity(
                name = "오전 집중",
                packageNamesCsv = "com.google.android.youtube",
                listMode = AppListMode.BLOCKLIST.name,
                isEnabled = true,
                daysOfWeekCsv = "1,2,3,4,5",
                startHour = 23,
                startMinute = 0,
                endHour = 23,
                endMinute = 5
            )
        )
        val scheduleId = app.repository.upsertPomodoroSchedule(
            com.example.data.local.PomodoroScheduleEntity(
                label = "아침 공부",
                hour = 9,
                minute = 0,
                daysOfWeekCsv = "",
                focusMinutes = 30,
                breakMinutes = 5,
                totalCycles = 2,
                selectedProfileId = profileId,
                ruleName = "오전 집중",
                isEnabled = true
            )
        )
        val savedSchedule = app.repository.getPomodoroScheduleById(scheduleId)!!

        // Verify next trigger computation & AlarmManager scheduling
        val nextTrigger = com.example.service.PomodoroScheduleScheduler.computeNextTriggerMillis(savedSchedule, now)
        assertTrue("Next trigger must be strictly in the future", nextTrigger > now)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nextTrigger }
        assertEquals(9, cal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(java.util.Calendar.MINUTE))
        org.junit.Assert.assertNotNull(com.example.service.PomodoroScheduleScheduler.scheduleAlarm(app, savedSchedule, now))

        // Execute scheduled auto-start Pomodoro
        val started = com.example.service.PomodoroScheduleScheduler.executeScheduledPomodoro(
            app = app,
            scheduleId = scheduleId,
            nowMillis = now
        )
        assertTrue("Scheduled Pomodoro alarm must start automatically", started)

        // One-shot schedule must automatically disable after firing
        assertFalse(app.repository.getPomodoroScheduleById(scheduleId)!!.isEnabled)

        // Active Pomodoro state must reflect scheduled rule, durations, and cycles
        val activeState = app.repository.getPomodoroStateSnapshot()
        assertTrue(activeState.isActive)
        assertEquals("오전 집중", activeState.ruleName)
        assertEquals(profileId, activeState.selectedProfileId)
        assertEquals(30, activeState.focusMinutes)
        assertEquals(5, activeState.breakMinutes)
        assertEquals(2, activeState.totalCycles)
        assertEquals(1, activeState.currentCycle)

        // Enforcement during auto-started FOCUS phase must block YouTube
        val blockedDuringFocus = service.evaluateAndEnforce("com.google.android.youtube")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Auto-started Pomodoro must enforce selected rule immediately", blockedDuringFocus)
        service.overlayManager.dismiss()

        // Background phase tick -> BREAK pauses blocking
        val toBreak = com.example.service.PomodoroScheduleScheduler.handlePhaseTick(
            app = app,
            nowMillis = now + 30 * 60_000L
        )
        assertEquals(com.example.service.PomodoroTransitionKind.ENTERED_BREAK, toBreak)
        val blockedDuringBreak = service.evaluateAndEnforce("com.google.android.youtube")
        assertFalse("Background break transition must pause blocking", blockedDuringBreak)

        // Background phase tick -> NEXT FOCUS resumes blocking on cycle 2
        val toNextFocus = com.example.service.PomodoroScheduleScheduler.handlePhaseTick(
            app = app,
            nowMillis = now + 35 * 60_000L
        )
        assertEquals(com.example.service.PomodoroTransitionKind.ENTERED_NEXT_FOCUS, toNextFocus)
        assertEquals(2, app.repository.getPomodoroStateSnapshot().currentCycle)

        // Re-enable schedule and verify backup export/restore preserves it & remaps profile ID
        app.repository.setPomodoroScheduleEnabled(scheduleId, true)
        val (exportedJson, _) = com.example.service.FocusSettingsBackupManager.exportToJson(app.repository)
        val preview = com.example.service.FocusSettingsBackupManager.parseBackupPreview(exportedJson)
        assertEquals(1, preview.pomodoroSchedulesCount)

        AppDatabase.resetForTesting()
        app.getDatabasePath("focus_block.db").delete()
        val restoredRepo = com.example.data.repository.FocusRepository(AppDatabase.getInstance(app).focusDao())

        val restoredSummary = com.example.service.FocusSettingsBackupManager.restoreFromJsonAndReschedule(
            context = app,
            repository = restoredRepo,
            jsonText = exportedJson
        )
        assertEquals(1, restoredSummary.pomodoroSchedulesCount)
        val restoredProfile = restoredRepo.getAllProfiles().single()
        val restoredSchedule = restoredRepo.getAllPomodoroSchedules().single()
        assertEquals("아침 공부", restoredSchedule.label)
        assertEquals(9, restoredSchedule.hour)
        assertEquals(0, restoredSchedule.minute)
        assertEquals(30, restoredSchedule.focusMinutes)
        assertEquals(5, restoredSchedule.breakMinutes)
        assertEquals(2, restoredSchedule.totalCycles)
        assertEquals(restoredProfile.id, restoredSchedule.selectedProfileId)
        assertEquals("오전 집중", restoredSchedule.ruleName)
    }
}

