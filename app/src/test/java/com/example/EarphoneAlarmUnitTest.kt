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
    fun decisionMatrix_silentAndVibrateMode_respectsRingInSilentToggle() {
        val mutedInSilent = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = false)
        val allowInSilent = sampleAlarm(earphoneOnly = true, ringInSilentOrVibrate = true)

        for (mode in listOf(RingerModeState.SILENT, RingerModeState.VIBRATE)) {
            val blocked = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
                alarm = mutedInSilent,
                isEarphoneConnected = true,
                ringerMode = mode
            )
            assertFalse("Sound must be muted in $mode when ringInSilentOrVibrate=false", blocked.shouldPlaySound)
            assertTrue(blocked.suppressedBySilentOrVibrateMode)
            assertTrue(blocked.shouldVibrate)

            val allowed = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
                alarm = allowInSilent,
                isEarphoneConnected = true,
                ringerMode = mode
            )
            assertTrue("Sound must ring in $mode when ringInSilentOrVibrate=true", allowed.shouldPlaySound)
            assertTrue("Must still stay earphone-only stream", allowed.useEarphoneOnlyMediaStream)
            assertFalse(allowed.suppressedBySilentOrVibrateMode)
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
}
