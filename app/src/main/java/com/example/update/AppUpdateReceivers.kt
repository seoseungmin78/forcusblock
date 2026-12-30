package com.example.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles clicks on the "New version available" notification and starts DownloadManager download
 * with duplicate-download protection.
 */
class AppUpdateActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AppUpdateManager.ACTION_START_UPDATE_DOWNLOAD) return

        val versionCode = intent.getIntExtra(AppUpdateManager.EXTRA_VERSION_CODE, -1)
        val versionName = intent.getStringExtra(AppUpdateManager.EXTRA_VERSION_NAME).orEmpty().trim()
        val apkUrl = intent.getStringExtra(AppUpdateManager.EXTRA_APK_URL).orEmpty().trim()
        val sha256 = intent.getStringExtra(AppUpdateManager.EXTRA_SHA256).orEmpty().trim().ifEmpty { null }

        if (versionCode <= 0 || versionName.isEmpty() || !AppUpdateValidator.isValidHttpsUrl(apkUrl)) {
            Log.w(TAG, "Ignored invalid update action intent")
            return
        }

        val metadata = AppUpdateMetadata(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            sha256 = sha256
        )
        AppUpdateManager.startApkDownload(context.applicationContext, metadata)
    }

    companion object {
        private const val TAG = "AppUpdateActionReceiver"
    }
}

/**
 * Receives DownloadManager.ACTION_DOWNLOAD_COMPLETE, verifies SHA-256 off the main thread via
 * goAsync(), and opens the Android package installer via FileProvider URI.
 */
class AppUpdateDownloadReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return

        val downloadId = intent.getLongExtra(
            DownloadManager.EXTRA_DOWNLOAD_ID,
            AppUpdatePreferences.NO_DOWNLOAD_ID
        )
        if (downloadId == AppUpdatePreferences.NO_DOWNLOAD_ID) return

        val appContext = context.applicationContext
        val prefs = AppUpdatePreferences(appContext)
        if (downloadId != prefs.activeDownloadId) {
            return
        }

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                AppUpdateManager.handleDownloadCompleted(appContext, downloadId)
            } catch (t: Throwable) {
                Log.e(TAG, "Unhandled error processing update download: ${t.message}", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AppUpdateDownloadReceiver"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
