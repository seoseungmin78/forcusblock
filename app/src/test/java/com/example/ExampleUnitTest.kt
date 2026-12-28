package com.example

import com.example.data.local.AppListMode
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.local.QuickBlockStateEntity
import com.example.service.FocusRuleEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {

    @Test
    fun quickBlock_blocklist_interceptsSelectedPackageOnly() {
        val now = 1_700_000_000_000L
        val quickState = QuickBlockStateEntity(
            isActive = true,
            endTimeMillis = now + 600_000L,
            totalDurationMillis = 600_000L,
            selectedPackagesCsv = "com.instagram.android,com.google.android.youtube",
            listMode = AppListMode.BLOCKLIST.name
        )

        val blocked = FocusRuleEvaluator.evaluate(
            packageName = "com.instagram.android",
            quickBlock = quickState,
            enabledProfiles = emptyList(),
            todayUsageMillisForPackage = 0L,
            nowMillis = now
        )
        assertTrue(blocked.isBlocked)
        assertEquals("빠른 차단", blocked.ruleName)

        val allowed = FocusRuleEvaluator.evaluate(
            packageName = "com.android.calculator2",
            quickBlock = quickState,
            enabledProfiles = emptyList(),
            todayUsageMillisForPackage = 0L,
            nowMillis = now
        )
        assertFalse(allowed.isBlocked)
    }

    @Test
    fun quickBlock_allowlist_blocksUnlistedAndAllowsListedAndGlobalExceptions() {
        val now = 1_700_000_000_000L
        val quickState = QuickBlockStateEntity(
            isActive = true,
            endTimeMillis = now + 600_000L,
            totalDurationMillis = 600_000L,
            selectedPackagesCsv = "com.google.android.keep",
            listMode = AppListMode.ALLOWLIST.name
        )
        val globalExceptions = setOf("com.android.dialer", "com.android.settings")

        // Selected in allowlist -> allowed
        assertFalse(
            FocusRuleEvaluator.evaluate(
                packageName = "com.google.android.keep",
                quickBlock = quickState,
                enabledProfiles = emptyList(),
                todayUsageMillisForPackage = 0L,
                nowMillis = now,
                globalAllowedPackages = globalExceptions
            ).isBlocked
        )

        // In global always-allowed exceptions -> allowed
        assertFalse(
            FocusRuleEvaluator.evaluate(
                packageName = "com.android.dialer",
                quickBlock = quickState,
                enabledProfiles = emptyList(),
                todayUsageMillisForPackage = 0L,
                nowMillis = now,
                globalAllowedPackages = globalExceptions
            ).isBlocked
        )

        // Unlisted app -> blocked
        val unlisted = FocusRuleEvaluator.evaluate(
            packageName = "com.instagram.android",
            quickBlock = quickState,
            enabledProfiles = emptyList(),
            todayUsageMillisForPackage = 0L,
            nowMillis = now,
            globalAllowedPackages = globalExceptions
        )
        assertTrue(unlisted.isBlocked)
        assertEquals("빠른 차단", unlisted.ruleName)
    }

    @Test
    fun globalAlwaysAllowed_overridesExplicitBlocklistProfile() {
        val profile = BlockProfileEntity(
            id = 5L,
            name = "전체 차단 테스트",
            triggerType = BlockTriggerType.SCHEDULE.name,
            listMode = AppListMode.BLOCKLIST.name,
            isEnabled = true,
            packageNamesCsv = "com.android.dialer,com.instagram.android",
            daysOfWeekCsv = "1,2,3,4,5,6,7",
            startHour = 0,
            startMinute = 0,
            endHour = 23,
            endMinute = 59
        )
        val globalExceptions = setOf("com.android.dialer")

        assertFalse(
            FocusRuleEvaluator.evaluate(
                packageName = "com.android.dialer",
                quickBlock = QuickBlockStateEntity(),
                enabledProfiles = listOf(profile),
                todayUsageMillisForPackage = 0L,
                globalAllowedPackages = globalExceptions
            ).isBlocked
        )
        assertTrue(
            FocusRuleEvaluator.evaluate(
                packageName = "com.instagram.android",
                quickBlock = QuickBlockStateEntity(),
                enabledProfiles = listOf(profile),
                todayUsageMillisForPackage = 0L,
                globalAllowedPackages = globalExceptions
            ).isBlocked
        )
    }

    @Test
    fun overnightSchedule_blocksAcrossMidnight() {
        val sleepProfile = BlockProfileEntity(
            id = 1L,
            name = "수면 보호",
            triggerType = BlockTriggerType.SCHEDULE.name,
            listMode = AppListMode.BLOCKLIST.name,
            isEnabled = true,
            packageNamesCsv = "com.instagram.android",
            daysOfWeekCsv = "1,2,3,4,5,6,7",
            startHour = 23,
            startMinute = 0,
            endHour = 7,
            endMinute = 0
        )

        val nightCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 11, 23, 30, 0)
        }
        val earlyMorningCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 12, 6, 15, 0)
        }
        val afternoonCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 12, 14, 0, 0)
        }

        assertTrue(
            FocusRuleEvaluator.evaluate(
                "com.instagram.android",
                QuickBlockStateEntity(),
                listOf(sleepProfile),
                0L,
                nightCal.timeInMillis
            ).isBlocked
        )
        assertTrue(
            FocusRuleEvaluator.evaluate(
                "com.instagram.android",
                QuickBlockStateEntity(),
                listOf(sleepProfile),
                0L,
                earlyMorningCal.timeInMillis
            ).isBlocked
        )
        assertFalse(
            FocusRuleEvaluator.evaluate(
                "com.instagram.android",
                QuickBlockStateEntity(),
                listOf(sleepProfile),
                0L,
                afternoonCal.timeInMillis
            ).isBlocked
        )
    }

    @Test
    fun scheduleAllowlist_blocksEverythingExceptAllowedAppsDuringWindow() {
        val examProfile = BlockProfileEntity(
            id = 3L,
            name = "시험 집중",
            triggerType = BlockTriggerType.SCHEDULE.name,
            listMode = AppListMode.ALLOWLIST.name,
            isEnabled = true,
            packageNamesCsv = "com.dictionary.app",
            daysOfWeekCsv = "1,2,3,4,5,6,7",
            startHour = 9,
            startMinute = 0,
            endHour = 18,
            endMinute = 0
        )
        val midday = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 12, 13, 0, 0)
        }.timeInMillis

        assertFalse(
            FocusRuleEvaluator.evaluate(
                packageName = "com.dictionary.app",
                quickBlock = QuickBlockStateEntity(),
                enabledProfiles = listOf(examProfile),
                todayUsageMillisForPackage = 0L,
                nowMillis = midday
            ).isBlocked
        )
        assertTrue(
            FocusRuleEvaluator.evaluate(
                packageName = "com.google.android.youtube",
                quickBlock = QuickBlockStateEntity(),
                enabledProfiles = listOf(examProfile),
                todayUsageMillisForPackage = 0L,
                nowMillis = midday
            ).isBlocked
        )
    }

    @Test
    fun dailyLimit_allowlist_blocksUnlistedOverCapAndAllowsListedOverCap() {
        val limitProfile = BlockProfileEntity(
            id = 4L,
            name = "필수 외 30분 제한",
            triggerType = BlockTriggerType.DAILY_LIMIT.name,
            listMode = AppListMode.ALLOWLIST.name,
            isEnabled = true,
            packageNamesCsv = "com.work.slack",
            dailyLimitMinutes = 30
        )

        // Listed allowed app is never blocked even at 90 min usage
        assertFalse(
            FocusRuleEvaluator.evaluate(
                packageName = "com.work.slack",
                quickBlock = QuickBlockStateEntity(),
                enabledProfiles = listOf(limitProfile),
                todayUsageMillisForPackage = 90 * 60_000L
            ).isBlocked
        )

        // Unlisted app under cap -> allowed
        assertFalse(
            FocusRuleEvaluator.evaluate(
                packageName = "com.instagram.android",
                quickBlock = QuickBlockStateEntity(),
                enabledProfiles = listOf(limitProfile),
                todayUsageMillisForPackage = 25 * 60_000L
            ).isBlocked
        )

        // Unlisted app at cap -> blocked
        val blocked = FocusRuleEvaluator.evaluate(
            packageName = "com.instagram.android",
            quickBlock = QuickBlockStateEntity(),
            enabledProfiles = listOf(limitProfile),
            todayUsageMillisForPackage = 30 * 60_000L
        )
        assertTrue(blocked.isBlocked)
        assertEquals("필수 외 30분 제한", blocked.ruleName)
    }
}
