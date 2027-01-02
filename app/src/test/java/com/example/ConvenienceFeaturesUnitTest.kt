package com.example

import com.example.data.local.AppListMode
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.HomeFolderEntity
import com.example.data.local.PomodoroPhase
import com.example.data.local.QuickBlockStateEntity
import com.example.data.repository.InstalledAppInfo
import com.example.service.ContextTriggerKind
import com.example.service.FocusContextTriggerManager
import com.example.service.FocusRuleEvaluator
import com.example.service.PomodoroCycleEngine
import com.example.service.PomodoroTransitionKind
import com.example.service.SmartAppCategorizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ConvenienceFeaturesUnitTest {

    @Test
    fun pomodoroCycleEngine_runsFullFocusBreakFocusCompletionLifecycle() {
        val t0 = 1_700_000_000_000L
        val started = PomodoroCycleEngine.createStartedState(
            focusMinutes = 25,
            breakMinutes = 5,
            totalCycles = 2,
            nowMillis = t0
        )
        assertTrue(started.isActive)
        assertEquals(PomodoroPhase.FOCUS, started.parsedPhase)
        assertEquals(1, started.currentCycle)
        assertEquals(2, started.totalCycles)
        assertEquals(t0 + 25 * 60_000L, started.phaseEndTimeMillis)

        // Mid-focus: no transition
        val midFocus = PomodoroCycleEngine.evaluateStep(started, t0 + 10 * 60_000L)
        assertEquals(PomodoroTransitionKind.NONE, midFocus.transition)

        // Focus 1 expires -> enters Break 1 and stops quick block
        val tFocus1End = t0 + 25 * 60_000L
        val toBreak = PomodoroCycleEngine.evaluateStep(started, tFocus1End)
        assertEquals(PomodoroTransitionKind.ENTERED_BREAK, toBreak.transition)
        assertTrue(toBreak.shouldStopQuickBlock)
        assertEquals(PomodoroPhase.BREAK, toBreak.nextState.parsedPhase)
        assertEquals(1, toBreak.nextState.currentCycle)
        assertEquals(tFocus1End + 5 * 60_000L, toBreak.nextState.phaseEndTimeMillis)

        // Break 1 expires -> enters Focus 2 and re-starts quick block
        val tBreak1End = tFocus1End + 5 * 60_000L
        val toFocus2 = PomodoroCycleEngine.evaluateStep(toBreak.nextState, tBreak1End)
        assertEquals(PomodoroTransitionKind.ENTERED_NEXT_FOCUS, toFocus2.transition)
        assertEquals(25 * 60_000L, toFocus2.shouldStartQuickBlockForMillis)
        assertEquals(PomodoroPhase.FOCUS, toFocus2.nextState.parsedPhase)
        assertEquals(2, toFocus2.nextState.currentCycle)

        // Focus 2 (final cycle) expires -> completes all cycles
        val tFocus2End = tBreak1End + 25 * 60_000L
        val completed = PomodoroCycleEngine.evaluateStep(toFocus2.nextState, tFocus2End)
        assertEquals(PomodoroTransitionKind.COMPLETED_ALL_CYCLES, completed.transition)
        assertFalse(completed.nextState.isActive)
        assertTrue(completed.shouldStopQuickBlock)
    }

    @Test
    fun pomodoroCycleEngine_supportsUpTo96SetsAndUnlimitedAllDayRepetition() {
        val t0 = 1_700_000_000_000L

        // 48 sets (24 hours on 25/5) must NOT be clamped to 12
        val fullDay48 = PomodoroCycleEngine.createStartedState(
            focusMinutes = 25,
            breakMinutes = 5,
            totalCycles = 48,
            nowMillis = t0
        )
        assertEquals(48, fullDay48.totalCycles)
        assertFalse(PomodoroCycleEngine.isUnlimited(fullDay48.totalCycles))

        // Unlimited / All-day mode (0) repeats continuously past 12+ cycles without completing
        var state = PomodoroCycleEngine.createStartedState(
            focusMinutes = 25,
            breakMinutes = 5,
            totalCycles = PomodoroCycleEngine.UNLIMITED_CYCLES,
            nowMillis = t0
        )
        assertEquals(PomodoroCycleEngine.UNLIMITED_CYCLES, state.totalCycles)
        assertTrue(PomodoroCycleEngine.isUnlimited(state.totalCycles))

        var cursor = t0
        for (cycle in 1..20) {
            cursor += 25 * 60_000L
            val toBreak = PomodoroCycleEngine.evaluateStep(state, cursor)
            assertEquals(PomodoroTransitionKind.ENTERED_BREAK, toBreak.transition)
            assertTrue(toBreak.nextState.isActive)

            cursor += 5 * 60_000L
            val toNext = PomodoroCycleEngine.evaluateStep(toBreak.nextState, cursor)
            assertEquals(PomodoroTransitionKind.ENTERED_NEXT_FOCUS, toNext.transition)
            assertEquals(cycle + 1, toNext.nextState.currentCycle)
            state = toNext.nextState
        }
        assertEquals("하루 종일", PomodoroCycleEngine.formatCyclesShort(PomodoroCycleEngine.UNLIMITED_CYCLES, isEnglish = false))
        assertEquals("21세트 · 하루 종일", PomodoroCycleEngine.formatCycleProgress(state.currentCycle, state.totalCycles, isEnglish = false))
    }

    @Test
    fun contextTrigger_evaluatesOvernightChargingWindowAndCooldown() {
        val quickBlockReady = QuickBlockStateEntity(
            isActive = false,
            endTimeMillis = 0L,
            selectedPackagesCsv = "com.google.android.youtube",
            listMode = AppListMode.BLOCKLIST.name
        )
        val config = ContextTriggerConfigEntity(
            triggerOnChargingAtNight = true,
            chargingNightStartHour = 22,
            chargingNightEndHour = 7,
            triggerOnEarphoneConnected = true,
            triggerOnWifiConnected = true,
            autoFocusDurationMinutes = 45,
            lastTriggeredAtMillis = 0L
        )

        // 23:30 should trigger night charging
        val calLateNight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
        }.timeInMillis
        assertTrue(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.CHARGING_NIGHT,
                config = config,
                quickBlock = quickBlockReady,
                nowMillis = calLateNight
            )
        )

        // 03:00 (after midnight, before 07:00) should also trigger
        val calEarlyMorning = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 3)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis
        assertTrue(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.CHARGING_NIGHT,
                config = config,
                quickBlock = quickBlockReady,
                nowMillis = calEarlyMorning
            )
        )

        // 14:00 daytime must NOT trigger night charging
        val calAfternoon = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis
        assertFalse(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.CHARGING_NIGHT,
                config = config,
                quickBlock = quickBlockReady,
                nowMillis = calAfternoon
            )
        )

        // Earphone & Wi-Fi triggers fire during daytime
        assertTrue(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.EARPHONE_CONNECTED,
                config = config,
                quickBlock = quickBlockReady,
                nowMillis = calAfternoon
            )
        )
        assertTrue(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.WIFI_CONNECTED,
                config = config,
                quickBlock = quickBlockReady,
                nowMillis = calAfternoon
            )
        )

        // 15-minute cooldown suppresses re-triggering
        val inCooldown = config.copy(lastTriggeredAtMillis = calAfternoon - 5 * 60_000L)
        assertFalse(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.WIFI_CONNECTED,
                config = inCooldown,
                quickBlock = quickBlockReady,
                nowMillis = calAfternoon
            )
        )

        // Already running Quick Block is never interrupted
        val alreadyRunning = quickBlockReady.copy(
            isActive = true,
            endTimeMillis = calAfternoon + 30 * 60_000L
        )
        assertFalse(
            FocusContextTriggerManager.shouldFireContextTrigger(
                kind = ContextTriggerKind.EARPHONE_CONNECTED,
                config = config,
                quickBlock = alreadyRunning,
                nowMillis = calAfternoon
            )
        )
    }

    @Test
    fun emergencyPassExempt_bypassesOnlyExemptPackageDuringBlock() {
        val now = 1_700_000_000_000L
        val quickBlock = QuickBlockStateEntity(
            isActive = true,
            endTimeMillis = now + 30 * 60_000L,
            totalDurationMillis = 30 * 60_000L,
            selectedPackagesCsv = "viva.republica.toss,com.google.android.youtube",
            listMode = AppListMode.BLOCKLIST.name
        )

        // Toss is exempted via active emergency pass -> NOT blocked
        val tossDecision = FocusRuleEvaluator.evaluate(
            packageName = "viva.republica.toss",
            quickBlock = quickBlock,
            enabledProfiles = emptyList(),
            todayUsageMillisForPackage = 0L,
            nowMillis = now,
            globalAllowedPackages = emptySet(),
            emergencyPassExemptPackage = "viva.republica.toss"
        )
        assertFalse("Exempt package must not be blocked", tossDecision.isBlocked)

        // YouTube is NOT exempted -> MUST remain blocked
        val youtubeDecision = FocusRuleEvaluator.evaluate(
            packageName = "com.google.android.youtube",
            quickBlock = quickBlock,
            enabledProfiles = emptyList(),
            todayUsageMillisForPackage = 0L,
            nowMillis = now,
            globalAllowedPackages = emptySet(),
            emergencyPassExemptPackage = "viva.republica.toss"
        )
        assertTrue("Non-exempt package must still be blocked", youtubeDecision.isBlocked)
    }

    @Test
    fun emergencyPass_restrictsToEligibleAppsAndRecommendsFinanceApps() {
        val installed = listOf(
            InstalledAppInfo("viva.republica.toss", "토스", isSystemApp = false),
            InstalledAppInfo("com.kakaobank.channel", "카카오뱅크", isSystemApp = false),
            InstalledAppInfo("com.shinhan.sbanking", "신한 SOL뱅크", isSystemApp = false),
            InstalledAppInfo("com.google.android.youtube", "YouTube", isSystemApp = false),
            InstalledAppInfo("com.instagram.android", "Instagram", isSystemApp = false),
            InstalledAppInfo("com.supercell.brawlstars", "브롤스타즈", isSystemApp = false, isGameFlag = true)
        )

        val recommended = SmartAppCategorizer.findRecommendedFinanceApps(installed)
        val recommendedPkgs = recommended.map { it.packageName }.toSet()
        assertEquals(
            setOf("viva.republica.toss", "com.kakaobank.channel", "com.shinhan.sbanking"),
            recommendedPkgs
        )

        val passState = com.example.data.local.EmergencyPassEntity(
            eligiblePackagesCsv = recommendedPkgs.sorted().joinToString(",")
        )
        assertTrue(passState.isEligibleForPass("viva.republica.toss"))
        assertTrue(passState.isEligibleForPass("com.kakaobank.channel"))
        assertFalse("YouTube must NOT be eligible unless explicitly registered", passState.isEligibleForPass("com.google.android.youtube"))
        assertFalse("Instagram must NOT be eligible unless explicitly registered", passState.isEligibleForPass("com.instagram.android"))
        assertFalse("Games must NOT be eligible unless explicitly registered", passState.isEligibleForPass("com.supercell.brawlstars"))

        val emptyPassState = com.example.data.local.EmergencyPassEntity()
        assertFalse("Empty eligible list must allow zero apps", emptyPassState.isEligibleForPass("viva.republica.toss"))
    }

    @Test
    fun smartAppCategorizer_groupsAllPlayStoreAndSystemAppsWithZeroLeftovers() {
        val installed = listOf(
            InstalledAppInfo("viva.republica.toss", "토스", isSystemApp = false),
            InstalledAppInfo("com.kakaobank.channel", "카카오뱅크", isSystemApp = false),
            InstalledAppInfo("com.Slack", "Slack", isSystemApp = false),
            InstalledAppInfo("com.kakao.talk", "카카오톡", isSystemApp = false),
            InstalledAppInfo("com.nhn.android.nmap", "네이버 지도", isSystemApp = false),
            InstalledAppInfo("com.android.chrome", "Chrome", isSystemApp = false),
            InstalledAppInfo(
                packageName = "com.unknown.indie.dungeon",
                appName = "어드벤처 퀘스트",
                isSystemApp = false,
                appCategory = android.content.pm.ApplicationInfo.CATEGORY_GAME,
                isGameFlag = true
            ),
            InstalledAppInfo(
                packageName = "com.unknown.playstore.musicbox",
                appName = "MeloBox",
                isSystemApp = false,
                appCategory = android.content.pm.ApplicationInfo.CATEGORY_AUDIO
            ),
            InstalledAppInfo("com.coupang.mobile", "쿠팡", isSystemApp = false),
            InstalledAppInfo("com.instagram.android", "Instagram", isSystemApp = false),
            InstalledAppInfo("com.sec.android.app.camera", "카메라", isSystemApp = true, isPreinstalled = true),
            InstalledAppInfo("com.sec.android.app.shealth", "삼성 헬스", isSystemApp = false, isPreinstalled = true),
            InstalledAppInfo("com.duolingo", "Duolingo", isSystemApp = false),
            InstalledAppInfo("com.android.settings", "설정", isSystemApp = true, isPreinstalled = true),
            InstalledAppInfo("com.samsung.android.voc", "Samsung Members", isSystemApp = false, isPreinstalled = true),
            InstalledAppInfo("com.custom.niche.helper", "우리동네 공구함", isSystemApp = false)
        )

        val existing = listOf(
            HomeFolderEntity(
                id = 1,
                name = "직접 만든 폴더",
                packageNamesCsv = "com.android.chrome"
            )
        )

        // Incremental mode skips Chrome (already in existing folder) and classifies every other app
        val incremental = SmartAppCategorizer.suggestFolders(installed, existing, includeAllApps = false)
        val incByName = incremental.associateBy { it.name }
        assertEquals(installed.size - 1, incremental.sumOf { it.apps.size })
        assertEquals(2, incByName[SmartAppCategorizer.CATEGORY_FINANCE]?.apps?.size)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_PRODUCTIVITY]?.apps?.any { it.packageName == "com.Slack" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_MESSENGER]?.apps?.any { it.packageName == "com.kakao.talk" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_TRANSPORT]?.apps?.any { it.packageName == "com.nhn.android.nmap" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_GAME]?.apps?.any { it.packageName == "com.unknown.indie.dungeon" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_MEDIA]?.apps?.any { it.packageName == "com.unknown.playstore.musicbox" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_SHOPPING]?.apps?.any { it.packageName == "com.coupang.mobile" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_SNS]?.apps?.any { it.packageName == "com.instagram.android" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_PHOTO]?.apps?.any { it.packageName == "com.sec.android.app.camera" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_HEALTH]?.apps?.any { it.packageName == "com.sec.android.app.shealth" } == true)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_EDUCATION]?.apps?.any { it.packageName == "com.duolingo" } == true)
        assertEquals(2, incByName[SmartAppCategorizer.CATEGORY_SYSTEM]?.apps?.size)
        assertTrue(incByName[SmartAppCategorizer.CATEGORY_OTHER]?.apps?.any { it.packageName == "com.custom.niche.helper" } == true)
        assertNull("Chrome is already folderized so Utility folder should not be suggested", incByName[SmartAppCategorizer.CATEGORY_UTILITY])

        // Full fresh mode covers 100% of installed apps including Chrome
        val full = SmartAppCategorizer.suggestFolders(installed, existing, includeAllApps = true)
        assertEquals(installed.size, full.sumOf { it.apps.size })
        assertTrue(
            full.first { it.name == SmartAppCategorizer.CATEGORY_UTILITY }
                .apps.any { it.packageName == "com.android.chrome" }
        )
    }

    @Test
    fun earphoneTimer_stateMathAndDecisionEngine_workCorrectly() {
        val t0 = 1_700_000_000_000L
        val timer = com.example.data.local.EarphoneTimerStateEntity(
            label = "독서실 낮잠",
            totalDurationMillis = 15 * 60_000L,
            endTimeMillis = t0 + 15 * 60_000L,
            isRunning = true,
            earphoneOnly = true,
            ringInSilentOrVibrate = true,
            vibrateWhenSoundSuppressed = true,
            volumePercent = 80,
            vibrationEnabled = true
        )

        assertTrue(timer.isCurrentlyRunning(t0 + 5 * 60_000L))
        assertEquals(10 * 60_000L, timer.remainingMillis(t0 + 5 * 60_000L))
        assertEquals(10f / 15f, timer.progress(t0 + 5 * 60_000L), 0.001f)
        assertFalse(timer.isCurrentlyRunning(t0 + 15 * 60_000L))

        val synthetic = timer.toSyntheticAlarmEntity()
        // Connected earphones in silent mode -> plays through earphone-only media stream
        val withEarphone = com.example.service.EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = synthetic,
            isEarphoneConnected = true,
            ringerMode = com.example.service.RingerModeState.SILENT,
            isInCall = false
        )
        assertTrue(withEarphone.shouldPlaySound)
        assertTrue(withEarphone.useEarphoneOnlyMediaStream)
        assertTrue(withEarphone.shouldVibrate)

        // Unplugged earphones -> sound suppressed, fallback vibration active
        val unplugged = com.example.service.EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = synthetic,
            isEarphoneConnected = false,
            ringerMode = com.example.service.RingerModeState.NORMAL,
            isInCall = false
        )
        assertFalse(unplugged.shouldPlaySound)
        assertTrue(unplugged.suppressedByUnpluggedEarphone)
        assertTrue(unplugged.shouldVibrate)

        // Active phone call -> both sound & vibration paused
        val inCall = com.example.service.EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = synthetic,
            isEarphoneConnected = true,
            ringerMode = com.example.service.RingerModeState.NORMAL,
            isInCall = true
        )
        assertFalse(inCall.shouldPlaySound)
        assertFalse(inCall.shouldVibrate)
        assertTrue(inCall.suppressedByActiveCall)
    }

    @Test
    fun stopwatchFormat_formatsCentisecondsCleanly() {
        assertEquals("00:00.00", com.example.ui.components.formatStopwatchMillis(0L))
        assertEquals("01:05.37", com.example.ui.components.formatStopwatchMillis(65_374L))
        assertEquals("12:34.99", com.example.ui.components.formatStopwatchMillis((12 * 60 + 34) * 1000L + 995L))
    }

    @Test
    fun smartAppCategorizer_classifiesSchoolUniversityAndLmsAppsIntoSchoolFolder() {
        val schoolApps = listOf(
            InstalledAppInfo("com.everytime.v2", "에브리타임", isSystemApp = false),
            InstalledAppInfo("kr.ac.snu.portal", "서울대 마이스누", isSystemApp = false),
            InstalledAppInfo("kr.ac.yonsei.learnus", "LearnUs", isSystemApp = false),
            InstalledAppInfo("com.nhncorp.iam.school", "아이엠스쿨", isSystemApp = false),
            InstalledAppInfo("com.classting.app", "클래스팅", isSystemApp = false),
            InstalledAppInfo("com.google.android.apps.classroom", "Google Classroom", isSystemApp = false),
            InstalledAppInfo("com.instructure.candroid", "Canvas Student", isSystemApp = false),
            InstalledAppInfo("com.custom.campus.helper", "한양대 전자출결", isSystemApp = false)
        )

        val folders = SmartAppCategorizer.suggestFolders(
            apps = schoolApps,
            existingFolders = emptyList(),
            includeAllApps = true
        )
        assertEquals(1, folders.size)
        assertEquals(SmartAppCategorizer.CATEGORY_SCHOOL, folders.first().name)
        assertEquals(schoolApps.size, folders.first().apps.size)
    }

    @Test
    fun appRoutineScheduler_computesNextTriggerForOneTimeAndRepeatingRoutines() {
        // Fixed base: Wednesday 2026-04-15 10:00:00
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val baseMs = baseCal.timeInMillis

        // 1) One-time routine later today (14:30) -> fires same day
        val laterToday = com.example.data.local.AppLaunchRoutineEntity(
            id = 1,
            targetPackageName = "com.everytime.v2",
            targetAppName = "에브리타임",
            hour = 14,
            minute = 30,
            daysOfWeekCsv = ""
        )
        val laterTrigger = com.example.service.AppRoutineScheduler.computeNextTriggerMillis(laterToday, baseMs)
        val laterCal = Calendar.getInstance().apply { timeInMillis = laterTrigger }
        assertEquals(15, laterCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(14, laterCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, laterCal.get(Calendar.MINUTE))

        // 2) One-time routine earlier today (08:00) -> rolls over to tomorrow (16th)
        val earlierToday = laterToday.copy(hour = 8, minute = 0)
        val tomorrowTrigger = com.example.service.AppRoutineScheduler.computeNextTriggerMillis(earlierToday, baseMs)
        val tomorrowCal = Calendar.getInstance().apply { timeInMillis = tomorrowTrigger }
        assertEquals(16, tomorrowCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, tomorrowCal.get(Calendar.HOUR_OF_DAY))

        // 3) Repeating routine on Fridays only (day=5) -> advances from Wed 15th to Fri 17th
        val fridayOnly = laterToday.copy(hour = 9, minute = 0, daysOfWeekCsv = "5")
        val fridayTrigger = com.example.service.AppRoutineScheduler.computeNextTriggerMillis(fridayOnly, baseMs)
        val fridayCal = Calendar.getInstance().apply { timeInMillis = fridayTrigger }
        assertEquals(17, fridayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.FRIDAY, fridayCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, fridayCal.get(Calendar.HOUR_OF_DAY))
    }
}
