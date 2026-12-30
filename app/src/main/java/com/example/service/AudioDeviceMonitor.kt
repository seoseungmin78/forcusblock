package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

data class AudioEnvironmentStatus(
    val isEarphoneConnected: Boolean = false,
    val earphoneName: String? = null,
    val ringerMode: RingerModeState = RingerModeState.NORMAL,
    val isInCall: Boolean = false
)

/**
 * Detects real-time wired (3.5mm / USB-C) and Bluetooth (A2DP / SCO / BLE Audio / Hearing Aid)
 * earphone connections, device ringer mode (Normal / Vibrate / Silent), and active phone/VoIP call state.
 */
object AudioDeviceMonitor {

    fun snapshot(context: Context): AudioEnvironmentStatus {
        val audioManager = context.getSystemService(AudioManager::class.java)
            ?: return AudioEnvironmentStatus()
        val connectedDevice = findConnectedEarphoneDevice(audioManager)
        val ringerMode = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerModeState.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerModeState.VIBRATE
            else -> RingerModeState.NORMAL
        }
        val deviceLabel = connectedDevice?.let { device ->
            val product = device.productName?.toString()?.trim().orEmpty()
            if (product.isNotEmpty()) product else fallbackTypeLabel(device.type)
        }
        return AudioEnvironmentStatus(
            isEarphoneConnected = connectedDevice != null,
            earphoneName = deviceLabel,
            ringerMode = ringerMode,
            isInCall = isCallAudioMode(audioManager.mode)
        )
    }

    fun isEarphoneConnected(context: Context): Boolean = snapshot(context).isEarphoneConnected

    internal fun isCallAudioMode(mode: Int): Boolean {
        if (mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            mode == AudioManager.MODE_CALL_SCREENING
        ) {
            return true
        }
        return false
    }

    fun observeStatus(context: Context): Flow<AudioEnvironmentStatus> = callbackFlow {
        val appContext = context.applicationContext
        val audioManager = appContext.getSystemService(AudioManager::class.java)
        trySend(snapshot(appContext))

        if (audioManager == null) {
            awaitClose { }
            return@callbackFlow
        }

        val deviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                trySend(snapshot(appContext))
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                trySend(snapshot(appContext))
            }
        }
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))

        val ringerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(snapshot(appContext))
            }
        }
        val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(ringerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(ringerReceiver, filter)
        }

        var modeChangedListener: AudioManager.OnModeChangedListener? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = AudioManager.OnModeChangedListener {
                trySend(snapshot(appContext))
            }
            modeChangedListener = listener
            runCatching {
                audioManager.addOnModeChangedListener(appContext.mainExecutor, listener)
            }
        }

        awaitClose {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            runCatching { appContext.unregisterReceiver(ringerReceiver) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                modeChangedListener?.let { listener ->
                    runCatching { audioManager.removeOnModeChangedListener(listener) }
                }
            }
        }
    }.distinctUntilChanged()

    private fun findConnectedEarphoneDevice(audioManager: AudioManager): AudioDeviceInfo? {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.firstOrNull { device -> isEarphoneOutputType(device.type) }
    }

    internal fun isEarphoneOutputType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            type == AudioDeviceInfo.TYPE_USB_HEADSET
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            type == AudioDeviceInfo.TYPE_HEARING_AID
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            type == AudioDeviceInfo.TYPE_BLE_HEADSET
        ) {
            return true
        }
        return false
    }

    private fun fallbackTypeLabel(type: Int): String = when {
        type == AudioDeviceInfo.TYPE_WIRED_HEADSET || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
            "유선 이어폰"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET ->
            "USB-C 이어폰"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET ->
            "블루투스 LE 이어폰"
        type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ->
            "블루투스 이어폰"
        else -> "이어폰"
    }
}
