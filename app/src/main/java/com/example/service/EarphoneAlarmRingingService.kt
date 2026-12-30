package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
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
import kotlinx.coroutines.isActive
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
    val statusBadgeText: String,
    val isTimer: Boolean = false,
    val timerSummaryText: String = ""
)

/**
 * Foreground mediaPlayback service that rings Earphone Alarms according to
 * real-time earphone connection, active phone/VoIP call state, AudioFocus, and ringer mode rules.
 *
 * Dynamically handles ALL live transitions while ringing:
 * - Earphone unplugged mid-ring (earphone-only) -> immediate mute via ACTION_AUDIO_BECOMING_NOISY + AudioDeviceCallback
 * - Earphone plugged in mid-ring (was muted) -> immediately starts playback exclusively on earphones (USAGE_MEDIA)
 * - Earphone plugged/unplugged mid-ring (speaker allowed) -> seamlessly switches stream between USAGE_MEDIA & USAGE_ALARM
 * - Active phone/VoIP call or AudioFocus loss -> immediately pauses sound & vibration, then resumes when call ends
 * - Ringer mode changed mid-ring -> re-evaluates sound & vibration live
 */
class EarphoneAlarmRingingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioWatchJob: Job? = null
    private var legacyCallWatchJob: Job? = null
    private var autoStopJob: Job? = null
    private var currentAlarm: EarphoneAlarmEntity? = null
    private var savedStreamType: Int? = null
    private var savedStreamVolume: Int? = null
    private var currentUsingMediaStream: Boolean = false
    private var isAudioFocusLost: Boolean = false
    private var activeFocusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered: Boolean = false

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                isAudioFocusLost = true
                applyLiveEnvironmentUpdate(AudioDeviceMonitor.snapshot(this))
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                isAudioFocusLost = false
                applyLiveEnvironmentUpdate(AudioDeviceMonitor.snapshot(this))
            }
        }
    }

    /**
     * Zero-latency hardware unplug protection: fires the instant wired/BT audio is about to route
     * to the speaker, preventing even a split-second speaker leak on earphone-only alarms.
     */
    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioManager.ACTION_AUDIO_BECOMING_NOISY) return
            val alarm = currentAlarm ?: return
            if (alarm.earphoneOnly && mediaPlayer != null) {
                stopMediaPlayerOnly()
            }
            applyLiveEnvironmentUpdate(AudioDeviceMonitor.snapshot(this@EarphoneAlarmRingingService))
        }
    }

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

            ACTION_EXTEND_TIMER_1M -> {
                serviceScope.launch {
                    val app = applicationContext as FocusBlockApp
                    val current = app.repository.getEarphoneTimerStateSnapshot()
                    val now = System.currentTimeMillis()
                    val extraMs = 60_000L
                    val updated = current.copy(
                        isRunning = true,
                        isPaused = false,
                        totalDurationMillis = extraMs,
                        endTimeMillis = now + extraMs,
                        pausedRemainingMillis = 0L
                    )
                    app.repository.saveEarphoneTimerState(updated)
                    EarphoneAlarmScheduler.scheduleTimer(this@EarphoneAlarmRingingService, updated.endTimeMillis)
                    stopRingingAndSelf()
                }
                return START_NOT_STICKY
            }

            ACTION_START_TIMER_RINGING -> {
                ensureNotificationChannel()
                val bootstrapNotification = buildRingingNotification(
                    alarmId = com.example.data.local.EarphoneTimerStateEntity.SYNTHETIC_TIMER_ALARM_ID,
                    title = "포커스블록 이어폰 타이머",
                    body = "타이머 알림 조건을 확인하고 있습니다…",
                    snoozeMinutes = 1,
                    isTimer = true
                )
                startForegroundCompat(bootstrapNotification)
                serviceScope.launch {
                    handleTimerTrigger()
                }
            }

            else -> {
                val alarmId = intent?.getLongExtra(EarphoneAlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
                val isSnooze = intent?.getBooleanExtra(EarphoneAlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
                if (alarmId <= 0L) {
                    stopRingingAndSelf()
                    return START_NOT_STICKY
                }
                ensureNotificationChannel()
                val bootstrapNotification = buildRingingNotification(
                    alarmId = alarmId,
                    title = "포커스블록 이어폰 알람",
                    body = "알람 조건을 확인하고 있습니다…",
                    snoozeMinutes = 5,
                    isTimer = false
                )
                startForegroundCompat(bootstrapNotification)
                serviceScope.launch {
                    handleAlarmTrigger(alarmId, isSnooze)
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun handleTimerTrigger() {
        val app = applicationContext as FocusBlockApp
        val timer = app.repository.getEarphoneTimerStateSnapshot()
        // Mark timer completed in DB so UI returns to ready state cleanly
        if (timer.isRunning || timer.isPaused) {
            app.repository.saveEarphoneTimerState(
                timer.copy(
                    isRunning = false,
                    isPaused = false,
                    endTimeMillis = 0L,
                    pausedRemainingMillis = 0L
                )
            )
        }
        val syntheticAlarm = timer.toSyntheticAlarmEntity()
        val summary = FocusRuleEvaluator.formatKoreanDuration(timer.totalDurationMillis)
        startRingingWithAlarm(
            alarm = syntheticAlarm,
            isTimer = true,
            timerSummaryText = "$summary 타이머 완료"
        )
    }

    private suspend fun handleAlarmTrigger(alarmId: Long, isSnooze: Boolean) {
        val app = applicationContext as FocusBlockApp
        val alarm = app.repository.getEarphoneAlarmById(alarmId)
        if (alarm == null) {
            stopRingingAndSelf()
            return
        }
        if (!isSnooze) {
            if (alarm.repeatDays.isEmpty()) {
                app.repository.setEarphoneAlarmEnabled(alarm.id, false)
            } else {
                EarphoneAlarmScheduler.scheduleAlarm(this, alarm)
            }
        }
        startRingingWithAlarm(alarm = alarm, isTimer = false, timerSummaryText = "")
    }

    private fun startRingingWithAlarm(
        alarm: EarphoneAlarmEntity,
        isTimer: Boolean,
        timerSummaryText: String
    ) {
        currentAlarm = alarm
        isAudioFocusLost = false

        registerBecomingNoisyReceiver()

        val audioEnv = AudioDeviceMonitor.snapshot(this)
        val decision = EarphoneAlarmDecisionEngine.evaluateAlarmOutput(
            alarm = alarm,
            isEarphoneConnected = audioEnv.isEarphoneConnected,
            ringerMode = audioEnv.ringerMode,
            isInCall = audioEnv.isInCall
        )

        val displayLabel = alarm.label.ifBlank { if (isTimer) "이어폰 타이머" else "이어폰 알람" }
        val displaySound = alarm.soundTitle.ifBlank { if (isTimer) "기본 타이머음" else "기본 알람음" }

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
            statusBadgeText = decision.statusBadgeText,
            isTimer = isTimer,
            timerSummaryText = timerSummaryText
        )
        _activeAlarmStateFlow.value = activeState

        val notificationTitle = if (isTimer) {
            "$displayLabel · 종료됨"
        } else {
            "$displayLabel · ${EarphoneAlarmDecisionEngine.formatFullKoreanTime(alarm.hour, alarm.minute)}"
        }
        val liveNotification = buildRingingNotification(
            alarmId = alarm.id,
            title = notificationTitle,
            body = decision.statusBadgeText,
            snoozeMinutes = alarm.snoozeMinutes,
            isTimer = isTimer
        )
        startForegroundCompat(liveNotification)

        runCatching {
            val activityIntent = Intent(this, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(activityIntent)
        }

        // Real-time bidirectional monitor: earphone plug/unplug, call start/end, ringer mode changes
        audioWatchJob?.cancel()
        audioWatchJob = serviceScope.launch {
            AudioDeviceMonitor.observeStatus(this@EarphoneAlarmRingingService).collect { liveEnv ->
                applyLiveEnvironmentUpdate(liveEnv)
            }
        }

        // Fallback call-state check only on Android 7-11 (API 31+ uses event-driven OnModeChangedListener)
        legacyCallWatchJob?.cancel()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            legacyCallWatchJob = serviceScope.launch {
                var lastInCall = audioEnv.isInCall
                while (isActive) {
                    delay(1000L)
                    val snap = AudioDeviceMonitor.snapshot(this@EarphoneAlarmRingingService)
                    if (snap.isInCall != lastInCall) {
                        lastInCall = snap.isInCall
                        applyLiveEnvironmentUpdate(snap)
                    }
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

    private fun applyLiveEnvironmentUpdate(liveEnv: AudioEnvironmentStatus) {
        val alarm = currentAlarm ?: return
        val liveState = _activeAlarmStateFlow.value ?: return

        val transition = EarphoneAlarmDecisionEngine.computeLiveRingingTransition(
            alarm = alarm,
            isEarphoneConnected = liveEnv.isEarphoneConnected,
            ringerMode = liveEnv.ringerMode,
            isInCall = liveEnv.isInCall,
            isAudioFocusLost = isAudioFocusLost,
            wasSoundPlaying = liveState.isSoundPlaying,
            wasUsingMediaStream = currentUsingMediaStream,
            wasVibrating = liveState.isVibrating
        )

        var isSoundNowPlaying = liveState.isSoundPlaying
        when (transition.soundAction) {
            LiveSoundTransitionAction.KEEP -> Unit
            LiveSoundTransitionAction.STOP_SOUND -> {
                stopMediaPlayerOnly()
                isSoundNowPlaying = false
            }

            LiveSoundTransitionAction.START_OR_SWITCH_TO_EARPHONE_MEDIA -> {
                stopMediaPlayerOnly()
                isSoundNowPlaying = startAlarmSound(
                    alarm = alarm,
                    useEarphoneOnlyMediaStream = true
                )
            }

            LiveSoundTransitionAction.START_OR_SWITCH_TO_SPEAKER_ALARM -> {
                stopMediaPlayerOnly()
                isSoundNowPlaying = startAlarmSound(
                    alarm = alarm,
                    useEarphoneOnlyMediaStream = false
                )
            }
        }

        var isVibratingNow = liveState.isVibrating
        when (transition.vibrationAction) {
            LiveVibrationTransitionAction.KEEP -> Unit
            LiveVibrationTransitionAction.START_VIBRATION -> {
                startAlarmVibration(alarm)
                isVibratingNow = true
            }

            LiveVibrationTransitionAction.STOP_VIBRATION -> {
                stopVibrationOnly()
                isVibratingNow = false
            }
        }

        val updatedState = liveState.copy(
            isSoundPlaying = isSoundNowPlaying,
            isVibrating = isVibratingNow,
            statusBadgeText = transition.statusBadgeText
        )
        if (updatedState != liveState) {
            _activeAlarmStateFlow.value = updatedState
            val updatedNotif = buildRingingNotification(
                alarmId = alarm.id,
                title = "${liveState.label} · ${EarphoneAlarmDecisionEngine.formatFullKoreanTime(alarm.hour, alarm.minute)}",
                body = updatedState.statusBadgeText,
                snoozeMinutes = alarm.snoozeMinutes
            )
            getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, updatedNotif)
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
        val usage = if (useEarphoneOnlyMediaStream) {
            AudioAttributes.USAGE_MEDIA
        } else {
            AudioAttributes.USAGE_ALARM
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        if (!requestAudioFocus(audioManager, streamType, attrs)) {
            return false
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
            player.setAudioAttributes(attrs)
            player.setDataSource(this, uri)
            player.isLooping = true
            val volScalar = (alarm.clampedVolumePercent / 100f).coerceIn(0.05f, 1.0f)
            player.setVolume(volScalar, volScalar)
            player.prepare()
            player.start()
            mediaPlayer = player
            currentUsingMediaStream = useEarphoneOnlyMediaStream
            true
        }.onFailure { err ->
            Log.e(TAG, "Failed to play custom alarm URI; falling back to default alarm tone", err)
            if (alarm.soundUri.isNotBlank()) {
                val fallbackUri = EarphoneAlarmPreviewPlayer.resolveEffectiveAlarmUri("")
                if (fallbackUri != null) {
                    runCatching {
                        val fallbackPlayer = MediaPlayer()
                        fallbackPlayer.setAudioAttributes(attrs)
                        fallbackPlayer.setDataSource(this, fallbackUri)
                        fallbackPlayer.isLooping = true
                        val volScalar = (alarm.clampedVolumePercent / 100f).coerceIn(0.05f, 1.0f)
                        fallbackPlayer.setVolume(volScalar, volScalar)
                        fallbackPlayer.prepare()
                        fallbackPlayer.start()
                        mediaPlayer = fallbackPlayer
                        currentUsingMediaStream = useEarphoneOnlyMediaStream
                        return true
                    }
                }
            }
        }.getOrDefault(false)
    }

    private fun requestAudioFocus(
        audioManager: AudioManager?,
        streamType: Int,
        attributes: AudioAttributes
    ): Boolean {
        if (audioManager == null) return true
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attributes)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                activeFocusRequest = req
                audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    streamType,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }.getOrDefault(true)
    }

    private fun abandonAudioFocus() {
        val audioManager = getSystemService(AudioManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(audioFocusChangeListener)
            }
        }
    }

    private fun registerBecomingNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(becomingNoisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(becomingNoisyReceiver, filter)
            }
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterBecomingNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        noisyReceiverRegistered = false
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

    private fun stopVibrationOnly() {
        runCatching { vibrator?.cancel() }
        vibrator = null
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
        stopVibrationOnly()
        abandonAudioFocus()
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
        legacyCallWatchJob?.cancel()
        autoStopJob?.cancel()
        unregisterBecomingNoisyReceiver()
        stopPlaybackOnly()
        _activeAlarmStateFlow.value = null
        currentAlarm = null
        isAudioFocusLost = false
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
        snoozeMinutes: Int,
        isTimer: Boolean = false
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
            .addAction(0, if (isTimer) "타이머 끄기" else "알람 끄기", dismissPending)

        if (isTimer) {
            val extendPending = PendingIntent.getService(
                this,
                9004,
                Intent(this, EarphoneAlarmRingingService::class.java).apply {
                    action = ACTION_EXTEND_TIMER_1M
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "+1분 연장", extendPending)
        } else if (snoozeMinutes > 0) {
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
        unregisterBecomingNoisyReceiver()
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
        const val ACTION_START_TIMER_RINGING = "com.aistudio.focusblock.ACTION_TIMER_RINGING"
        const val ACTION_EXTEND_TIMER_1M = "com.aistudio.focusblock.ACTION_TIMER_EXTEND_1M"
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

        fun startTimerRinging(context: Context) {
            val intent = Intent(context, EarphoneAlarmRingingService::class.java).apply {
                action = ACTION_START_TIMER_RINGING
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun extendTimerOneMinute(context: Context) {
            val intent = Intent(context, EarphoneAlarmRingingService::class.java).apply {
                action = ACTION_EXTEND_TIMER_1M
            }
            runCatching { context.startService(intent) }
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
