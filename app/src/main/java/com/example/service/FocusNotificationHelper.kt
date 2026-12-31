package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppListMode

class FocusNotificationHelper(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val statusChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val alertChannel = NotificationChannel(
                CHANNEL_BLOCK_ALERT,
                "앱 차단 알림",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "차단된 앱이 실행되어 보호 화면으로 전환되었을 때 알립니다"
                setShowBadge(false)
            }
            manager.createNotificationChannel(statusChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    private fun hasPostNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun showQuickBlockActive(
        selectedCount: Int,
        listMode: AppListMode,
        endTimeFormatted: String
    ) {
        if (!hasPostNotificationPermission()) return

        ensureChannel()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when (listMode) {
            AppListMode.BLOCKLIST ->
                "${selectedCount}개 앱 차단 중 · ${endTimeFormatted}까지"
            AppListMode.ALLOWLIST ->
                if (selectedCount > 0) {
                    "허용 ${selectedCount}개 외 전체 차단 중 · ${endTimeFormatted}까지"
                } else {
                    "공통 예외 외 전체 차단 중 · ${endTimeFormatted}까지"
                }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notif_quick_block_title))
            .setContentText(statusText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_QUICK_BLOCK, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked concurrently
        }
    }

    fun showAppBlockedAlert(appName: String, ruleName: String) {
        if (!hasPostNotificationPermission()) return

        ensureChannel()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BLOCK_ALERT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${appName} 차단됨")
            .setContentText("적용 규칙: $ruleName · 지금은 집중하는 시간입니다")
            .setAutoCancel(true)
            .setTimeoutAfter(4000L)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_BLOCK_ALERT, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked concurrently
        }
    }

    fun buildGuardServiceNotification(statusDetail: String): android.app.Notification {
        ensureChannel()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("포커스블록 실시간 감시 중")
            .setContentText(statusDetail)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun cancelQuickBlockNotification() {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_QUICK_BLOCK)
    }

    companion object {
        private const val CHANNEL_ID = "focus_block_status"
        private const val CHANNEL_BLOCK_ALERT = "focus_block_alerts"
        private const val NOTIF_ID_QUICK_BLOCK = 1001
        private const val NOTIF_ID_BLOCK_ALERT = 1002
        const val NOTIF_ID_GUARD_SERVICE = 1003
        const val NOTIF_ID_DNS_VPN = 1004
    }
}
