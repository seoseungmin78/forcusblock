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
}
