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
 * End-to-end virtual Android (Robolectric API 36) verification suite for FocusBlock's
 * real AccessibilityService, Room persistence, TYPE_ACCESSIBILITY_OVERLAY shield,
 * and GLOBAL_ACTION_HOME enforcement.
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

        // Invoke onServiceConnected via reflection (protected AccessibilityService lifecycle callback)
        val connectMethod = FocusBlockAccessibilityService::class.java.getDeclaredMethod("onServiceConnected")
        connectMethod.isAccessible = true
        connectMethod.invoke(service)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        service.onDestroy()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        AppDatabase.resetForTesting()
    }

    @Test(timeout = 15_000)
    fun quickBlock_blocklist_blocksTargetApp_showsOverlay_ejectsHome_andLogsEvent() = runBlocking {
        // 1. Configure Quick Block (Blocklist) targeting YouTube
        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("com.google.android.youtube"),
            listMode = AppListMode.BLOCKLIST
        )

        // 2. Simulate opening an allowed app (Calculator) -> must NOT block
        val allowedBlocked = service.evaluateAndEnforce("com.android.calculator2")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Unselected app should not be blocked", allowedBlocked)
        assertFalse("Overlay should not appear for allowed app", service.overlayManager.isShowing)

        // 3. Simulate opening YouTube via real AccessibilityEvent -> MUST block
        val blocked = service.evaluateAndEnforce("com.google.android.youtube")
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("Selected app must be blocked", blocked)
        assertTrue(
            "TYPE_ACCESSIBILITY_OVERLAY shield must be attached to WindowManager",
            service.overlayManager.isShowing
        )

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

        // 4. Dismiss overlay cleanly
        service.overlayManager.dismiss()
        assertFalse("Overlay should detach cleanly after dismiss", service.overlayManager.isShowing)
    }

    @Test(timeout = 15_000)
    fun quickBlock_allowlist_blocksUnlisted_andRespectsGlobalAlwaysAllowed() = runBlocking {
        // Save global always-allowed Dialer + Allowlist Quick Block allowing Keep only
        app.repository.saveGlobalAllowlist(setOf("com.android.dialer"))
        app.repository.startQuickBlock(
            durationMillis = 30 * 60_000L,
            packages = setOf("com.google.android.keep"),
            listMode = AppListMode.ALLOWLIST
        )

        // Wait briefly for Flow snapshots to sync
        Thread.sleep(100)

        // Listed allowlist app -> NOT blocked
        assertFalse(service.evaluateAndEnforce("com.google.android.keep"))
        // Global always-allowed app -> NOT blocked
        assertFalse(service.evaluateAndEnforce("com.android.dialer"))
        // Unlisted app (Instagram) -> MUST be blocked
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
        Thread.sleep(100)

        // Fire real AccessibilityEvent for TikTok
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
        assertEquals("com.zhiliaoapp.musically", FocusBlockAccessibilityService.lastDetectedPackageFlow.value)

        // Returning to FocusBlock resets debounce so immediate re-open is blocked again
        val returnEvent = AccessibilityEvent().apply {
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            packageName = app.packageName
        }
        service.onAccessibilityEvent(returnEvent)
        service.overlayManager.dismiss()

        val reBlocked = service.evaluateAndEnforce("com.zhiliaoapp.musically")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Re-opening blocked app immediately after returning must be blocked again", reBlocked)
        assertTrue(service.overlayManager.isShowing)
    }

    @Test(timeout = 15_000)
    fun overlayManager_homeButtonDismissesShieldAndTriggersCallback() {
        var homeClicked = false
        val manager = BlockShieldOverlayManager(service)
        manager.show(
            appName = "YouTube",
            ruleName = "빠른 차단",
            detailText = "집중 시간입니다",
            remainingMillis = 60_000L,
            enforceMindfulPause = false,
            onGoHome = { homeClicked = true },
            onOpenFocusBlock = {}
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(manager.isShowing)

        // Simulate tapping Go Home button on the overlay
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
}
