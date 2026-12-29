package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.FocusBlockApp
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

/**
 * Persistent Android 14-16 foreground watchdog service (foregroundServiceType="specialUse").
 *
 * Monitors the active foreground app every 350ms using UsageStatsManager.queryEvents() while
 * Quick Block or any Schedule/Daily Limit profile is active. This guarantees reliable app
 * blocking on Samsung One UI / Android 14-16 even when sideloaded AccessibilityService is
 * blocked by Restricted Settings or killed in the background.
 */
class FocusGuardForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null

    /** Test hook allowing Robolectric virtual Android tests to inject synthetic foreground apps. */
    internal var foregroundPackageProviderOverride: (suspend () -> String?)? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        _isRunningFlow.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = application as? FocusBlockApp
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = app.notificationHelper.buildGuardServiceNotification(
            "차단 규칙이 활성화되어 실시간으로 앱을 감시하고 있습니다"
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FocusNotificationHelper.NOTIF_ID_GUARD_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FocusNotificationHelper.NOTIF_ID_GUARD_SERVICE, notification)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to enter foreground state", err)
        }

        _isRunningFlow.value = true
        startWatchingLoop(app)
        return START_STICKY
    }

    private fun startWatchingLoop(app: FocusBlockApp) {
        if (watchJob?.isActive == true) return
        watchJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            while (isActive) {
                runCatching {
                    val shouldContinue = pollOnce(app, powerManager)
                    if (!shouldContinue) {
                        stopSelf()
                        return@launch
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Watchdog poll error: ${err.message}")
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    internal suspend fun pollOnce(
        app: FocusBlockApp = application as FocusBlockApp,
        powerManager: PowerManager? = getSystemService(Context.POWER_SERVICE) as? PowerManager
    ): Boolean {
        val now = System.currentTimeMillis()
        val quickState = app.repository.getQuickBlockStateSnapshot()
        val enabledProfiles = app.repository.getEnabledProfiles()

        val hasActiveRule = quickState.isCurrentlyRunning(now) || enabledProfiles.isNotEmpty()
        if (!hasActiveRule) {
            return false
        }

        if (powerManager != null && !powerManager.isInteractive) {
            return true
        }

        val activePkg = foregroundPackageProviderOverride?.invoke()
            ?: app.usageStatsProvider.getCurrentForegroundPackage()
        if (!activePkg.isNullOrBlank()) {
            app.enforcementEngine.evaluateAndEnforce(
                pkg = activePkg,
                sourceLabel = "포그라운드 감시",
                accessibilityService = FocusBlockAccessibilityService.activeInstance
            )
        }
        return true
    }

    override fun onDestroy() {
        _isRunningFlow.value = false
        watchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusGuardService"
        private const val POLL_INTERVAL_MS = 350L
        const val ACTION_START = "com.example.action.START_GUARD"
        const val ACTION_STOP = "com.example.action.STOP_GUARD"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, FocusGuardForegroundService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start FocusGuardForegroundService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FocusGuardForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
