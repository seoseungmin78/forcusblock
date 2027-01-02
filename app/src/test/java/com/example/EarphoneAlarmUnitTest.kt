package com.example

import com.example.data.local.AlarmVibrationPattern
import com.example.data.local.EarphoneAlarmEntity
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.service.RingerModeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class EarphoneAlarmUnitTest {

    private fun sampleAlarm(
        hour: Int = 7,
        minute: Int = 30,
        repeatDaysCsv: String = "",
        earphoneOnly: Boolean = true,
        ringInSilentOrVibrate: Boolean = false,
        vibrateWhenSoundSuppressed: Boolean = true,
        volumePercent: Int = 80,
        vibrationEnabled: Boolean = true
    ): EarphoneAlarmEntity = EarphoneAlarmEntity(
        id = 1L,
        label = "아침 기상",
        hour = hour,
        minute = minute,
        daysOfWeekCsv = repeatDaysCsv,
        isEnabled = true,
        earphoneOnly = earphoneOnly,
        ringInSilentOrVibrate = ringInSilentOrVibrate,
        vibrateWhenSoundSuppressed = vibrateWhenSoundSuppressed,
        volumePercent = volumePercent,
        vibrationEnabled = vibrationEnabled
    )

    @Test
    fun decisionMatrix_defaultEarphoneOnly_normalMode() {
        val alarm = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = false)

        val connected = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.NORMAL
        )
        assertTrue("Sound must play when earphone is connected", connected.shouldPlaySound)
        assertTrue("Connected earphone must route exclusively via USAGE_MEDIA", connected.useEarphoneOnlyMediaStream)
        assertTrue("Vibration should run when enabled", connected.shouldVibrate)
        assertFalse(connected.suppressedByUnpluggedEarphone)
        assertFalse(connected.suppressedBySilentOrVibrateMode)

        val unplugged = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = false,
            ringerMode = RingerModeState.NORMAL
        )
        assertFalse("Sound must NOT play when earphoneOnly=true and unplugged", unplugged.shouldPlaySound)
        assertTrue(unplugged.suppressedByUnpluggedEarphone)
        assertTrue("Fallback vibration should run when vibrateWhenSoundSuppressed=true", unplugged.shouldVibrate)
    }

    @Test
    fun decisionMatrix_speakerAllowed_unpluggedNormalMode_usesAlarmStream() {
        val alarm = sampleAlarm(earphoneOnly = false, ringInSilentOrVibrate = false)

        val unplugged = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = false,
            ringerMode = RingerModeState.NORMAL
        )
        assertTrue("Speaker fallback must play when earphoneOnly=false", unplugged.shouldPlaySound)
        assertFalse("Unplugged speaker playback should use USAGE_ALARM", unplugged.useEarphoneOnlyMediaStream)
        assertTrue(unplugged.shouldVibrate)
    }

    @Test
    fun decisionMatrix_silentAndVibrateMode_earphoneAlwaysRingsAndSpeakerRespectsToggle() {
        val earphoneOnlyAlarm = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = false)
        val speakerMutedInSilent = sampleAlarm(earphoneOnly = false, ringInSilentOrVibrate = false)
        val speakerAllowedInSilent = sampleAlarm(earphoneOnly = false, ringInSilentOrVibrate = true)

        for (mode in listOf(RingerModeState.SILENT, RingerModeState.VIBRATE)) {
            // Earphone connected: ALWAYS rings through earphones regardless of Silent/Vibrate mode
            val onEarphone = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
                alarm = earphoneOnlyAlarm,
                isEarphoneConnected = true,
                ringerMode = mode
            )
            assertTrue("Earphone sound must ring in $mode regardless of toggle", onEarphone.shouldPlaySound)
            assertTrue("Must route exclusively via earphone media stream", onEarphone.useEarphoneOnlyMediaStream)
            assertFalse(onEarphone.suppressedBySilentOrVibrateMode)

            // Earphone unplugged + speaker allowed: respects ringInSilentOrVibrate toggle
            val speakerBlocked = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
                alarm = speakerMutedInSilent,
                isEarphoneConnected = false,
                ringerMode = mode
            )
            assertFalse("Speaker must be muted in $mode when ringInSilentOrVibrate=false", speakerBlocked.shouldPlaySound)
            assertTrue(speakerBlocked.suppressedBySilentOrVibrateMode)
            assertTrue(speakerBlocked.shouldVibrate)

            val speakerAllowed = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
                alarm = speakerAllowedInSilent,
                isEarphoneConnected = false,
                ringerMode = mode
            )
            assertTrue("Speaker must ring in $mode when ringInSilentOrVibrate=true", speakerAllowed.shouldPlaySound)
            assertFalse("Unplugged speaker uses USAGE_ALARM", speakerAllowed.useEarphoneOnlyMediaStream)
            assertFalse(speakerAllowed.suppressedBySilentOrVibrateMode)
        }
    }

    @Test
    fun decisionMatrix_vibrateWhenSoundSuppressedFalse_silencesBoth() {
        val alarm = sampleAlarm(
            earphoneOnly = true,
            vibrateWhenSoundSuppressed = false,
            vibrationEnabled = true
        )
        val decision = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = false,
            ringerMode = RingerModeState.NORMAL
        )
        assertFalse(decision.shouldPlaySound)
        assertFalse("Vibration must stay OFF when vibrateWhenSoundSuppressed=false", decision.shouldVibrate)
    }

    @Test
    fun computeNextTriggerMillis_oneShotAndRepeatingDays() {
        // Wednesday 2026-04-01 08:00:00
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 1, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = baseCal.timeInMillis

        // One-shot later today (09:15)
        val laterToday = EarphoneAlarmDecisionEngine.computeNextTriggerMillis(
            alarm = sampleAlarm(hour = 9, minute = 15, repeatDaysCsv = ""),
            nowMillis = now
        )
        val laterCal = Calendar.getInstance().apply { timeInMillis = laterToday }
        assertEquals(1, laterCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, laterCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, laterCal.get(Calendar.MINUTE))

        // One-shot earlier today (07:30) -> tomorrow (April 2)
        val tomorrow = EarphoneAlarmDecisionEngine.computeNextTriggerMillis(
            alarm = sampleAlarm(hour = 7, minute = 30, repeatDaysCsv = ""),
            nowMillis = now
        )
        val tomorrowCal = Calendar.getInstance().apply { timeInMillis = tomorrow }
        assertEquals(2, tomorrowCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, tomorrowCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, tomorrowCal.get(Calendar.MINUTE))

        // Repeating Fridays only (ISO 5) at 07:00 -> Friday April 3
        val friday = EarphoneAlarmDecisionEngine.computeNextTriggerMillis(
            alarm = sampleAlarm(hour = 7, minute = 0, repeatDaysCsv = "5"),
            nowMillis = now
        )
        val fridayCal = Calendar.getInstance().apply { timeInMillis = friday }
        assertEquals(Calendar.FRIDAY, fridayCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(3, fridayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, fridayCal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun buildVibrationWaveform_allPatternsAndIntensitiesAreValid() {
        for (pattern in AlarmVibrationPattern.entries) {
            for (level in 1..4) {
                val (timings, amplitudes) = EarphoneAlarmDecisionEngine.buildVibrationWaveform(pattern, level)
                assertEquals("Timings and amplitudes must have identical lengths", timings.size, amplitudes.size)
                assertTrue("Waveform must have at least 3 elements", timings.size >= 3)
                assertEquals("Initial delay must be 0ms", 0L, timings[0])
                assertEquals("Initial amplitude must be 0", 0, amplitudes[0])
                assertTrue(
                    "Peak amplitude must match intensity level",
                    amplitudes.max() == EarphoneAlarmDecisionEngine.intensityToAmplitude(level)
                )
            }
        }
    }

    @Test
    fun decisionMatrix_activeCall_suppressesSoundAndVibration() {
        val alarm = sampleAlarm(earphoneOnly = false, ringInSilentOrVibrate = true, vibrationEnabled = true)
        val decision = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.NORMAL,
            isInCall = true
        )
        assertFalse("Sound must NOT play during an active phone/VoIP call", decision.shouldPlaySound)
        assertFalse("Vibration must pause during an active call", decision.shouldVibrate)
        assertTrue(decision.suppressedByActiveCall)
        assertTrue(decision.statusBadgeText.contains("통화 중"))
    }

    @Test
    fun liveTransition_earphoneUnplugAndReplug_earphoneOnlyAlarm() {
        val alarm = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = false)

        // 1) Ringing on earphone -> earphone unplugged mid-ring -> immediate STOP_SOUND
        val unplugged = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = false,
            ringerMode = RingerModeState.NORMAL,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = true,
            wasUsingMediaStream = true,
            wasVibrating = true
        )
        assertEquals(
            com.example.service.LiveSoundTransitionAction.STOP_SOUND,
            unplugged.soundAction
        )
        assertFalse(unplugged.nextDecision.shouldPlaySound)

        // 2) Ringing silently (unplugged) -> earphone connected mid-ring -> starts on USAGE_MEDIA
        val pluggedIn = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.NORMAL,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = false,
            wasUsingMediaStream = false,
            wasVibrating = true
        )
        assertEquals(
            com.example.service.LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA,
            pluggedIn.soundAction
        )
        assertTrue(pluggedIn.nextDecision.shouldPlaySound)
        assertTrue(pluggedIn.nextDecision.useEarphoneOnlyMediaStream)
    }

    @Test
    fun liveTransition_speakerAllowed_switchesBetweenMediaAndAlarmStreams() {
        val alarm = sampleAlarm(earphoneOnly = false, ringInSilentOrVibrate = false)

        // 1) Playing on earphones (USAGE_MEDIA) -> unplugged -> switch to speaker (USAGE_ALARM)
        val toSpeaker = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = false,
            ringerMode = RingerModeState.NORMAL,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = true,
            wasUsingMediaStream = true,
            wasVibrating = true
        )
        assertEquals(
            com.example.service.LiveSoundTransitionAction.START_OR_SWITCH_TO_SPEAKER_ALARM,
            toSpeaker.soundAction
        )
        assertFalse(toSpeaker.nextDecision.useEarphoneOnlyMediaStream)

        // 2) Playing on speaker (USAGE_ALARM) -> earphones plugged in -> switch to earphone-only (USAGE_MEDIA)
        val toEarphone = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.NORMAL,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = true,
            wasUsingMediaStream = false,
            wasVibrating = true
        )
        assertEquals(
            com.example.service.LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA,
            toEarphone.soundAction
        )
        assertTrue(toEarphone.nextDecision.useEarphoneOnlyMediaStream)
    }

    @Test
    fun liveTransition_incomingCallAndEndCall_pausesAndResumesCleanly() {
        val alarm = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = true)

        // Call arrives while ringing on earphone -> stops both sound & vibration
        val callStarted = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.NORMAL,
            isInCall = true,
            isAudioFocusLost = false,
            wasSoundPlaying = true,
            wasUsingMediaStream = true,
            wasVibrating = true
        )
        assertEquals(com.example.service.LiveSoundTransitionAction.STOP_SOUND, callStarted.soundAction)
        assertEquals(com.example.service.LiveVibrationTransitionAction.STOP_VIBRATION, callStarted.vibrationAction)

        // Call ends while earphones still connected -> resumes sound on USAGE_MEDIA & vibration
        val callEnded = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.NORMAL,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = false,
            wasUsingMediaStream = true,
            wasVibrating = false
        )
        assertEquals(
            com.example.service.LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA,
            callEnded.soundAction
        )
        assertEquals(com.example.service.LiveVibrationTransitionAction.START_VIBRATION, callEnded.vibrationAction)
    }

    @Test
    fun liveTransition_ringerModeChangedMidRing_earphoneKeepsPlayingAndSpeakerRespectsPolicy() {
        val earphoneAlarm = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = false)

        // Connected on earphone -> switching to SILENT keeps playing on earphones
        val keptOnEarphone = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = earphoneAlarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.SILENT,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = true,
            wasUsingMediaStream = true,
            wasVibrating = true
        )
        assertEquals(com.example.service.LiveSoundTransitionAction.KEEP, keptOnEarphone.soundAction)
        assertTrue(keptOnEarphone.nextDecision.shouldPlaySound)

        // Unplugged on speaker -> switching to SILENT stops speaker sound when ringInSilentOrVibrate=false
        val speakerAlarm = sampleAlarm(earphoneOnly = false, ringInSilentOrVibrate = false)
        val mutedSpeaker = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = speakerAlarm,
            isEarphoneConnected = false,
            ringerMode = RingerModeState.SILENT,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = true,
            wasUsingMediaStream = false,
            wasVibrating = true
        )
        assertEquals(com.example.service.LiveSoundTransitionAction.STOP_SOUND, mutedSpeaker.soundAction)

        // Unplugged muted in SILENT -> earphone plugged in mid-ring -> immediately starts on earphones
        val pluggedInWhileSilent = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = speakerAlarm,
            isEarphoneConnected = true,
            ringerMode = RingerModeState.SILENT,
            isInCall = false,
            isAudioFocusLost = false,
            wasSoundPlaying = false,
            wasUsingMediaStream = false,
            wasVibrating = true
        )
        assertEquals(
            com.example.service.LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA,
            pluggedInWhileSilent.soundAction
        )
        assertTrue(pluggedInWhileSilent.nextDecision.shouldPlaySound)
    }
}
