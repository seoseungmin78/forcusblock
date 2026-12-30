package com.example.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.FocusBlockApp
import com.example.data.local.BlockProfileEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.data.local.WebsiteGuardConfigEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Battery-optimized Android 14-16 foreground watchdog service (foregroundServiceType="specialUse").
 *
 * Battery optimizations:
 * 1) Screen-OFF Deep Sleep: listens to ACTION_SCREEN_OFF / ACTION_SCREEN_ON and suspends the
 *    coroutine completely (0 CPU wakeups, 0 UsageStats calls, 0 SQLite queries) while screen is OFF.
 * 2) Reactive In-Memory Rule Cache: observes Room Flows once instead of querying SQLite on every tick.
 * 3) Adaptive Interval: when AccessibilityService is connected (event-driven instant blocking),
 *    backs off to a 4000ms safety-net heartbeat (>90% wakeup reduction); when Accessibility is OFF,
 *    polls every 500ms for responsive UsageStats enforcement.
 */
class FocusGuardForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null
    private var ruleCacheJob: Job? = null

    @Volatile
    private var cachedQuickState: QuickBlockStateEntity? = null

    @Volatile
    private var cachedEnabledProfiles: List<BlockProfileEntity>? = null

    @Volatile
    private var cachedWebConfig: WebsiteGuardConfigEntity? = null

    private val isScreenInteractiveFlow = MutableStateFlow(true)
    private var screenReceiverRegistered = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenInteractiveFlow.value = false
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> isScreenInteractiveFlow.value = true
            }
        }
    }

    /** Test hook allowing Robolectric virtual Android tests to inject synthetic foreground apps. */
    internal var foregroundPackageProviderOverride: (suspend () -> String?)? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        _isRunningFlow.value = true
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractiveFlow.value = pm?.isInteractive ?: true
        registerScreenReceiver()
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
            "배터리 최적화 모드로 차단 규칙을 감시하고 있습니다"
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
        startRuleCacheObserver(app)
        startWatchingLoop(app)
        return START_STICKY
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenStateReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        screenReceiverRegistered = false
    }

    private fun startRuleCacheObserver(app: FocusBlockApp) {
        if (ruleCacheJob?.isActive == true) return
        ruleCacheJob = serviceScope.launch {
            combine(
                app.repository.quickBlockState,
                app.repository.profiles,
                app.repository.websiteGuardConfig
            ) { quick, profiles, webCfg ->
                Triple(quick, profiles.filter { it.isEnabled }, webCfg)
            }.collect { (quick, enabledProfiles, webCfg) ->
                cachedQuickState = quick
                cachedEnabledProfiles = enabledProfiles
                cachedWebConfig = webCfg
            }
        }
    }

    private fun startWatchingLoop(app: FocusBlockApp) {
        if (watchJob?.isActive == true) return
        watchJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            while (isActive) {
                // Deep sleep with zero CPU/DB wakeups while the screen is OFF
                if (!isScreenInteractiveFlow.value || (powerManager != null && !powerManager.isInteractive)) {
                    isScreenInteractiveFlow.value = false
                    isScreenInteractiveFlow.first { it }
                    continue
                }

                runCatching {
                    val shouldContinue = pollOnce(app, powerManager)
                    if (!shouldContinue) {
                        stopSelf()
                        return@launch
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Watchdog poll error: ${err.message}")
                }

                val intervalMs = computeNextPollIntervalMs(
                    isAccessibilityConnected = FocusBlockAccessibilityService.isConnectedFlow.value
                )
                delay(intervalMs)
            }
        }
    }

    internal suspend fun pollOnce(
        app: FocusBlockApp = application as FocusBlockApp,
        powerManager: PowerManager? = getSystemService(Context.POWER_SERVICE) as? PowerManager
    ): Boolean {
        val now = System.currentTimeMillis()
        val quickState = cachedQuickState ?: app.repository.getQuickBlockStateSnapshot()
        val enabledProfiles = cachedEnabledProfiles ?: app.repository.getEnabledProfiles()
        val webCfg = cachedWebConfig ?: app.repository.getWebsiteGuardConfigSnapshot()

        val hasActiveRule = quickState.isCurrentlyRunning(now) ||
            enabledProfiles.isNotEmpty() ||
            (webCfg.isEnabled && webCfg.blockBypassApps)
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
        unregisterScreenReceiver()
        watchJob?.cancel()
        ruleCacheJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusGuardService"
        internal const val POLL_INTERVAL_USAGE_ONLY_MS = 500L
        internal const val POLL_INTERVAL_ACCESSIBILITY_SAFETY_NET_MS = 4000L
        const val ACTION_START = "com.example.action.START_GUARD"
        const val ACTION_STOP = "com.example.action.STOP_GUARD"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        internal fun computeNextPollIntervalMs(isAccessibilityConnected: Boolean): Long {
            return if (isAccessibilityConnected) {
                POLL_INTERVAL_ACCESSIBILITY_SAFETY_NET_MS
            } else {
                POLL_INTERVAL_USAGE_ONLY_MS
            }
        }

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
