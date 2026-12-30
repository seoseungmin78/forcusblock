package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import com.example.data.local.AlarmVibrationPattern

data class SystemRingtoneOption(
    val uri: String,
    val title: String
)

/**
 * Helper for loading system alarm sounds, resolving SAF song names, and
 * previewing sound/vibration safely inside the Alarm & Timer Editors.
 */
class EarphoneAlarmPreviewPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null

    fun playSoundPreview(
        soundUriString: String,
        volumePercent: Int,
        earphoneOnly: Boolean,
        autoStopAfterMillis: Long = 0L,
        onAutoStop: (() -> Unit)? = null
    ): Boolean {
        stopSoundPreview()
        val clampedVol = volumePercent.coerceIn(0, 100)
        if (clampedVol == 0) {
            onAutoStop?.invoke()
            return false
        }
        val isEarphone = AudioDeviceMonitor.isEarphoneConnected(context)
        val uri = resolveEffectiveAlarmUri(soundUriString) ?: return false
        val vol = clampedVol / 100f

        return runCatching {
            val player = MediaPlayer()
            val usage = if (isEarphone || earphoneOnly) {
                AudioAttributes.USAGE_MEDIA
            } else {
                AudioAttributes.USAGE_ALARM
            }
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(context, uri)
            player.isLooping = false
            player.setVolume(vol, vol)
            player.setOnCompletionListener {
                stopSoundPreview()
                onAutoStop?.invoke()
            }
            player.prepare()
            player.start()
            mediaPlayer = player
            if (autoStopAfterMillis > 0L) {
                val runnable = Runnable {
                    stopSoundPreview()
                    onAutoStop?.invoke()
                }
                autoStopRunnable = runnable
                mainHandler.postDelayed(runnable, autoStopAfterMillis)
            }
            true
        }.getOrElse {
            stopSoundPreview()
            false
        }
    }

    fun stopSoundPreview() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    fun stopVibrationPreview() {
        runCatching { resolveVibrator(context)?.cancel() }
    }

    fun previewVibration(pattern: AlarmVibrationPattern, intensityLevel: Int) {
        val vibrator = resolveVibrator(context) ?: return
        vibrator.cancel()
        val (timings, amplitudes) = EarphoneAlarmDecisionEngine.buildVibrationWaveform(
            pattern = pattern,
            intensityLevel = intensityLevel
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(timings, -1)
        }
    }

    fun stopAll() {
        stopSoundPreview()
        stopVibrationPreview()
    }

    companion object {
        fun resolveEffectiveAlarmUri(soundUriString: String): Uri? {
            if (soundUriString.isNotBlank()) {
                return runCatching { Uri.parse(soundUriString) }.getOrNull()
            }
            return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }

        fun loadSystemAlarmRingtones(context: Context): List<SystemRingtoneOption> {
            val results = mutableListOf(
                SystemRingtoneOption(uri = "", title = "기본 알람음")
            )
            runCatching {
                val manager = RingtoneManager(context).apply {
                    setType(RingtoneManager.TYPE_ALARM)
                }
                val cursor = manager.cursor
                cursor?.use { c ->
                    var count = 0
                    while (c.moveToNext() && count < 20) {
                        val title = c.getString(RingtoneManager.TITLE_COLUMN_INDEX)?.trim().orEmpty()
                        val uri = manager.getRingtoneUri(c.position)?.toString().orEmpty()
                        if (title.isNotEmpty() && uri.isNotEmpty()) {
                            results.add(SystemRingtoneOption(uri = uri, title = title))
                            count++
                        }
                    }
                }
            }
            return results
        }

        fun resolveDisplayNameForUri(context: Context, uri: Uri): String {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)?.trim().orEmpty()
                            if (name.isNotEmpty()) return name
                        }
                    }
                }
            }
            return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "선택한 노래" } ?: "선택한 노래"
        }

        fun resolveVibrator(context: Context): Vibrator? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }
    }
}
