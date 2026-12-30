package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.example.FocusBlockApp
import com.example.data.local.AppListMode
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.QuickBlockStateEntity
import com.example.widget.FocusStatusWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ContextTriggerKind(val displayName: String) {
    CHARGING_NIGHT("취침 충전 시작"),
    EARPHONE_CONNECTED("이어폰 연결"),
    WIFI_CONNECTED("Wi-Fi 연결")
}

/**
 * Event-driven, battery-friendly context automation manager.
 * Observes ONLY the triggers the user explicitly turns on (zero polling, zero location permission):
 * - Night charging plugged in (ACTION_POWER_CONNECTED)
 * - Wired/Bluetooth earphone connected (AudioDeviceMonitor)
 * - Wi-Fi network connected (ConnectivityManager.NetworkCallback via ACCESS_NETWORK_STATE)
 */
class FocusContextTriggerManager(private val app: FocusBlockApp) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var configWatchJob: Job? = null
    private var earphoneJob: Job? = null
    private var powerReceiverRegistered = false
    private var wifiCallback: ConnectivityManager.NetworkCallback? = null

    private val powerConnectedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_POWER_CONNECTED) {
                scope.launch { handleTriggerEvent(ContextTriggerKind.CHARGING_NIGHT) }
            }
        }
    }

    fun start() {
        if (configWatchJob?.isActive == true) return
        configWatchJob = scope.launch {
            app.repository.contextTriggerConfig
                .distinctUntilChanged { old, new ->
                    old.triggerOnChargingAtNight == new.triggerOnChargingAtNight &&
                        old.triggerOnEarphoneConnected == new.triggerOnEarphoneConnected &&
                        old.triggerOnWifiConnected == new.triggerOnWifiConnected
                }
                .collect { cfg ->
                    updatePowerReceiver(cfg.triggerOnChargingAtNight)
                    updateEarphoneObserver(cfg.triggerOnEarphoneConnected)
                    updateWifiCallback(cfg.triggerOnWifiConnected)
                }
        }
    }

    private fun updatePowerReceiver(enable: Boolean) {
        if (enable && !powerReceiverRegistered) {
            runCatching {
                val filter = IntentFilter(Intent.ACTION_POWER_CONNECTED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    app.registerReceiver(powerConnectedReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    app.registerReceiver(powerConnectedReceiver, filter)
                }
                powerReceiverRegistered = true
            }
        } else if (!enable && powerReceiverRegistered) {
            runCatching { app.unregisterReceiver(powerConnectedReceiver) }
            powerReceiverRegistered = false
        }
    }

    private fun updateEarphoneObserver(enable: Boolean) {
        if (enable) {
            if (earphoneJob?.isActive == true) return
            earphoneJob = scope.launch {
                var wasConnected = AudioDeviceMonitor.isEarphoneConnected(app)
                AudioDeviceMonitor.observeStatus(app)
                    .drop(1)
                    .collect { status ->
                        if (!wasConnected && status.isEarphoneConnected) {
                            handleTriggerEvent(ContextTriggerKind.EARPHONE_CONNECTED)
                        }
                        wasConnected = status.isEarphoneConnected
                    }
            }
        } else {
            earphoneJob?.cancel()
            earphoneJob = null
        }
    }

    private fun updateWifiCallback(enable: Boolean) {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        if (enable) {
            if (wifiCallback != null) return
            val callback = object : ConnectivityManager.NetworkCallback() {
                private var seenInitial = false
                override fun onAvailable(network: Network) {
                    if (!seenInitial) {
                        seenInitial = true
                        return
                    }
                    scope.launch { handleTriggerEvent(ContextTriggerKind.WIFI_CONNECTED) }
                }
            }
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            runCatching {
                cm.registerNetworkCallback(request, callback)
                wifiCallback = callback
            }.onFailure { err ->
                Log.w(TAG, "Unable to register Wi-Fi callback: ${err.message}")
            }
        } else {
            wifiCallback?.let { cb ->
                runCatching { cm.unregisterNetworkCallback(cb) }
            }
            wifiCallback = null
        }
    }

    private suspend fun handleTriggerEvent(kind: ContextTriggerKind) {
        val now = System.currentTimeMillis()
        val cfg = app.repository.getContextTriggerConfigSnapshot()
        val quick = app.repository.getQuickBlockStateSnapshot()
        val perms = app.usageStatsProvider.checkPermissionStatus()
        if (!perms.canBlockReliably) return

        val shouldFire = shouldFireContextTrigger(
            kind = kind,
            config = cfg,
            quickBlock = quick,
            nowMillis = now
        )
        if (!shouldFire) return

        val durationMin = cfg.autoFocusDurationMinutes.coerceIn(5, 240)
        val durationMs = durationMin * 60_000L
        app.repository.startQuickBlock(durationMs, quick.selectedPackages, quick.parsedListMode)
        app.repository.saveContextTriggerConfig(cfg.copy(lastTriggeredAtMillis = now))
        if (perms.usageAccessGranted) {
            FocusGuardForegroundService.start(app)
        }
        val endStr = SimpleDateFormat("HH:mm", Locale.KOREA)
            .format(Date(now + durationMs))
        app.notificationHelper.showQuickBlockActive(
            quick.selectedPackages.size,
            quick.parsedListMode,
            "$endStr (${kind.displayName} 자동 시작)"
        )
        FocusStatusWidgetProvider.requestUpdate(app)
        FocusQuickTileService.requestTileRefresh(app)
        Log.i(TAG, "Auto-started ${durationMin}m focus session via ${kind.name}")
    }

    companion object {
        private const val TAG = "FocusContextTriggers"
        internal const val TRIGGER_COOLDOWN_MS = 15 * 60_000L

        /**
         * Pure, unit-testable trigger evaluation logic.
         */
        fun shouldFireContextTrigger(
            kind: ContextTriggerKind,
            config: ContextTriggerConfigEntity,
            quickBlock: QuickBlockStateEntity,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            // Never interrupt an already running Quick Block
            if (quickBlock.isCurrentlyRunning(nowMillis)) return false
            // Must have valid targets (blocklist needs >=1 app; allowlist works even with 0)
            if (quickBlock.parsedListMode == AppListMode.BLOCKLIST && quickBlock.selectedPackages.isEmpty()) {
                return false
            }
            // Enforce 15-minute cooldown between automatic triggers
            if (config.lastTriggeredAtMillis > 0L && (nowMillis - config.lastTriggeredAtMillis) < TRIGGER_COOLDOWN_MS) {
                return false
            }

            return when (kind) {
                ContextTriggerKind.CHARGING_NIGHT -> {
                    if (!config.triggerOnChargingAtNight) return false
                    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
                    val hour = cal.get(Calendar.HOUR_OF_DAY)
                    isHourWithinWindow(hour, config.chargingNightStartHour, config.chargingNightEndHour)
                }

                ContextTriggerKind.EARPHONE_CONNECTED -> config.triggerOnEarphoneConnected
                ContextTriggerKind.WIFI_CONNECTED -> config.triggerOnWifiConnected
            }
        }

        internal fun isHourWithinWindow(hour: Int, startHour: Int, endHour: Int): Boolean {
            val h = hour.coerceIn(0, 23)
            val s = startHour.coerceIn(0, 23)
            val e = endHour.coerceIn(0, 23)
            return if (s < e) {
                h in s until e
            } else if (s > e) {
                h >= s || h < e
            } else {
                true
            }
        }
    }
}
