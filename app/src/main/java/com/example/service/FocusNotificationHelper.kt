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

class FocusNotificationHelper(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun showQuickBlockActive(
        selectedCount: Int,
        listMode: com.example.data.local.AppListMode,
        endTimeFormatted: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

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
            com.example.data.local.AppListMode.BLOCKLIST ->
                "${selectedCount}개 앱 차단 중 · ${endTimeFormatted}까지"
            com.example.data.local.AppListMode.ALLOWLIST ->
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

        NotificationManagerCompat.from(context).notify(NOTIF_ID_QUICK_BLOCK, notification)
    }

    fun cancelQuickBlockNotification() {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_QUICK_BLOCK)
    }

    companion object {
        private const val CHANNEL_ID = "focus_block_status"
        private const val NOTIF_ID_QUICK_BLOCK = 1001
    }
}
