package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.AlarmRingingActivity
import com.example.FocusBlockApp
import com.example.R
import com.example.data.local.EarphoneAlarmEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActiveRingingAlarmState(
    val alarmId: Long,
    val label: String,
    val hour: Int,
    val minute: Int,
    val soundTitle: String,
    val snoozeMinutes: Int,
    val isSoundPlaying: Boolean,
    val isVibrating: Boolean,
    val statusBadgeText: String
)

/**
 * Foreground mediaPlayback service that rings Earphone Alarms according to
 * real-time earphone connection & ringer mode rules, monitors live earphone unplugs
 * to prevent accidental speaker leaks, and triggers the full-screen lock-screen UI.
 */
class EarphoneAlarmRingingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioWatchJob: Job? = null
    private var autoStopJob: Job? = null
    private var currentAlarm: EarphoneAlarmEntity? = null
    private var savedStreamType: Int? = null
    private var savedStreamVolume: Int? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopRingingAndSelf()
                return START_NOT_STICKY
            }

            ACTION_SNOOZE -> {
                val alarm = currentAlarm
                val snoozeMins = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, alarm?.snoozeMinutes ?: 5)
                val alarmId = intent.getLongExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, alarm?.id ?: -1L)
                if (alarmId > 0L && snoozeMins > 0) {
                    EarphoneAlarmScheduler.scheduleSnooze(this, alarmId, snoozeMins)
                }
                stopRingingAndSelf()
                return START_NOT_STICKY
            }

            else -> {
                val alarmId = intent?.getLongExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
                val isSnooze = intent?.getBooleanExtra(EarphoneAlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
                if (alarmId <= 0L) {
                    stopRingingAndSelf()
                    return START_NOT_STICKY
                }
                ensureNotificationChannel()
                // Promote to foreground immediately within Android's 5s FGS budget
                val bootstrapNotification = buildRingingNotification(
                    alarmId = alarmId,
                    title = "포커스블록 이어폰 알람",
                    body = "알람 조건을 확인하고 있습니다…",
                    snoozeMinutes = 5
                )
                startForegroundCompat(bootstrapNotification)
                serviceScope.launch {
                    handleAlarmTrigger(alarmId, isSnooze)
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun handleAlarmTrigger(alarmId: Long, isSnooze: Boolean) {
        val app = applicationContext as FocusBlockApp
        val alarm = app.repository.getEarphoneAlarmById(alarmId)
        if (alarm == null) {
            stopRingingAndSelf()
            return
        }
        currentAlarm = alarm

        // Schedule next repeating day or disable one-shot alarm
        if (!isSnooze) {
            if (alarm.repeatDays.isEmpty()) {
                app.repository.setEarphoneAlarmEnabled(alarm.id, false)
            } else {
                EarphoneAlarmScheduler.scheduleAlarm(this, alarm)
            }
        }

        val audioEnv = AudioDeviceMonitor.snapshot(this)
        val decision = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = audioEnv.isEarphoneConnected,
            ringerMode = audioEnv.ringerMode
        )

        val displayLabel = alarm.label.ifBlank { "이어폰 알람" }
        val displaySound = alarm.soundTitle.ifBlank { "기본 알람음" }

        stopPlaybackOnly()
        var soundStarted = false
        if (decision.shouldPlaySound) {
            soundStarted = startAlarmSound(
                alarm = alarm,
                useEarphoneOnlyMediaStream = decision.useEarphoneOnlyMediaStream
            )
        }
        if (decision.shouldVibrate) {
            startAlarmVibration(alarm)
        }

        val activeState = ActiveRingingAlarmState(
            alarmId = alarm.id,
            label = displayLabel,
            hour = alarm.hour,
            minute = alarm.minute,
            soundTitle = displaySound,
            snoozeMinutes = alarm.snoozeMinutes,
            isSoundPlaying = soundStarted,
            isVibrating = decision.shouldVibrate,
            statusBadgeText = decision.statusBadgeText
        )
        _activeAlarmStateFlow.value = activeState

        val liveNotification = buildRingingNotification(
            alarmId = alarm.id,
            title = "$displayLabel · ${EarphoneAlarmDecisionEngine.formatFullKoreanTime(alarm.hour, alarm.minute)}",
            body = decision.statusBadgeText,
            snoozeMinutes = alarm.snoozeMinutes
        )
        startForegroundCompat(liveNotification)

        // Launch full-screen lock-screen UI directly (backed up by Notification fullScreenIntent)
        runCatching {
            val activityIntent = Intent(this, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(activityIntent)
        }

        // Real-time unplug safety monitor: if earphone is disconnected mid-ring on an earphone-only
        // alarm, mute audio IMMEDIATELY so sound never leaks out of the phone speaker!
        audioWatchJob?.cancel()
        audioWatchJob = serviceScope.launch {
            AudioDeviceMonitor.observeStatus(this@EarphoneAlarmRingingService).collect { liveEnv ->
                val cur = currentAlarm ?: return@collect
                val liveState = _activeAlarmStateFlow.value ?: return@collect
                if (cur.earphoneOnly && !liveEnv.isEarphoneConnected && liveState.isSoundPlaying) {
                    stopMediaPlayerOnly()
                    val updatedBadge = "이어폰 분리 감지 · 스피커 누출 방지됨"
                    _activeAlarmStateFlow.value = liveState.copy(
                        isSoundPlaying = false,
                        statusBadgeText = updatedBadge
                    )
                    val updatedNotif = buildRingingNotification(
                        alarmId = cur.id,
                        title = "${liveState.label} · ${EarphoneAlarmDecisionEngine.formatFullKoreanTime(cur.hour, cur.minute)}",
                        body = updatedBadge,
                        snoozeMinutes = cur.snoozeMinutes
                    )
                    getSystemService(NotificationManager::class.java)
                        ?.notify(NOTIFICATION_ID, updatedNotif)
                }
            }
        }

        // Safety auto-stop after 5 minutes
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(5 * 60_000L)
            stopRingingAndSelf()
        }
    }

    private fun startAlarmSound(
        alarm: EarphoneAlarmEntity,
        useEarphoneOnlyMediaStream: Boolean
    ): Boolean {
        val uri = EarphoneAlarmPreviewPlayer.resolveEffectiveAlarmUri(alarm.soundUri) ?: return false
        val audioManager = getSystemService(AudioManager::class.java)
        val streamType = if (useEarphoneOnlyMediaStream) {
            AudioManager.STREAM_MUSIC
        } else {
            AudioManager.STREAM_ALARM
        }

        // Ensure chosen audio stream matches user-configured volumePercent, and restore after dismiss
        if (audioManager != null) {
            runCatching {
                val maxVol = audioManager.getStreamMaxVolume(streamType).coerceAtLeast(1)
                savedStreamType = streamType
                savedStreamVolume = audioManager.getStreamVolume(streamType)
                val targetVol = ((alarm.clampedVolumePercent / 100f) * maxVol)
                    .toInt()
                    .coerceIn(1, maxVol)
                audioManager.setStreamVolume(streamType, targetVol, 0)
            }
        }

        return runCatching {
            val player = MediaPlayer()
            val usage = if (useEarphoneOnlyMediaStream) {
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
            player.setDataSource(this, uri)
            player.isLooping = true
            val volScalar = (alarm.clampedVolumePercent / 100f).coerceIn(0.05f, 1.0f)
            player.setVolume(volScalar, volScalar)
            player.prepare()
            player.start()
            mediaPlayer = player
            true
        }.onFailure { err ->
            Log.e(TAG, "Failed to play custom alarm URI; falling back to default alarm tone", err)
            // Fallback to default system alarm tone if SAF URI became unavailable
            if (alarm.soundUri.isNotBlank()) {
                val fallbackUri = EarphoneAlarmPreviewPlayer.resolveEffectiveAlarmUri("")
                if (fallbackUri != null) {
                    runCatching {
                        val fallbackPlayer = MediaPlayer()
                        val usage = if (useEarphoneOnlyMediaStream) {
                            AudioAttributes.USAGE_MEDIA
                        } else {
                            AudioAttributes.USAGE_ALARM
                        }
                        fallbackPlayer.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(usage)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        fallbackPlayer.setDataSource(this, fallbackUri)
                        fallbackPlayer.isLooping = true
                        val volScalar = (alarm.clampedVolumePercent / 100f).coerceIn(0.05f, 1.0f)
                        fallbackPlayer.setVolume(volScalar, volScalar)
                        fallbackPlayer.prepare()
                        fallbackPlayer.start()
                        mediaPlayer = fallbackPlayer
                        return true
                    }
                }
            }
        }.getOrDefault(false)
    }

    private fun startAlarmVibration(alarm: EarphoneAlarmEntity) {
        val vib = EarphoneAlarmPreviewPlayer.resolveVibrator(this) ?: return
        vibrator = vib
        val (timings, amplitudes) = EarphoneAlarmDecisionEngine.buildVibrationWaveform(
            pattern = alarm.parsedVibrationPattern,
            intensityLevel = alarm.clampedVibrationIntensity
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vib.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, 0)
                } else {
                    VibrationEffect.createWaveform(timings, 0)
                }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, 0)
            }
        }
    }

    private fun stopMediaPlayerOnly() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        restoreStreamVolume()
    }

    private fun stopPlaybackOnly() {
        stopMediaPlayerOnly()
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun restoreStreamVolume() {
        val st = savedStreamType
        val sv = savedStreamVolume
        if (st != null && sv != null) {
            runCatching {
                getSystemService(AudioManager::class.java)?.setStreamVolume(st, sv, 0)
            }
        }
        savedStreamType = null
        savedStreamVolume = null
    }

    private fun stopRingingAndSelf() {
        audioWatchJob?.cancel()
        autoStopJob?.cancel()
        stopPlaybackOnly()
        _activeAlarmStateFlow.value = null
        currentAlarm = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "이어폰 알람",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "이어폰 연결 상태 및 소리 모드에 따라 알람을 표시합니다"
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildRingingNotification(
        alarmId: Long,
        title: String,
        body: String,
        snoozeMinutes: Int
    ): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            9001,
            Intent(this, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPending = PendingIntent.getService(
            this,
            9002,
            Intent(this, EarphoneAlarmRingingService::class.java).apply {
                action = ACTION_DISMISS
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenIntent, true)
            .setContentIntent(fullScreenIntent)
            .addAction(0, "알람 끄기", dismissPending)

        if (snoozeMinutes > 0) {
            val snoozePending = PendingIntent.getService(
                this,
                9003,
                Intent(this, EarphoneAlarmRingingService::class.java).apply {
                    action = ACTION_SNOOZE
                    putExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "${snoozeMinutes}분 뒤 다시 울림", snoozePending)
        }

        return builder.build()
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        _activeAlarmStateFlow.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "EarphoneAlarmService"
        private const val CHANNEL_ID = "focus_earphone_alarm_channel"
        private const val NOTIFICATION_ID = 4301

        const val ACTION_DISMISS = "com.aistudio.focusblock.ACTION_ALARM_DISMISS"
        const val ACTION_SNOOZE = "com.aistudio.focusblock.ACTION_ALARM_SNOOZE"
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"

        private val _activeAlarmStateFlow = MutableStateFlow<ActiveRingingAlarmState?>(null)
        val activeAlarmStateFlow: StateFlow<ActiveRingingAlarmState?> = _activeAlarmStateFlow.asStateFlow()

        fun startRinging(context: Context, alarmId: Long, isSnooze: Boolean) {
            val intent = Intent(context, EarphoneAlarmRingingService::class.java).apply {
                putExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EarphoneAlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun dismiss(context: Context) {
            val intent = Intent(context, EarphoneAlarmRingingService::class.java).apply {
                action = ACTION_DISMISS
            }
            runCatching { context.startService(intent) }
        }

        fun snooze(context: Context, alarmId: Long, snoozeMinutes: Int) {
            val intent = Intent(context, EarphoneAlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            }
            runCatching { context.startService(intent) }
        }
    }
}
