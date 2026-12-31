package com.example.update

import android.content.Context
import com.example.BuildConfig

/**
 * Persists app update metadata URL, active DownloadManager tracking ID, expected SHA-256,
 * and pending verified APK path across process restarts and in-place updates.
 */
class AppUpdatePreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    var metadataUrl: String
        get() = prefs.getString(KEY_METADATA_URL, "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: BuildConfig.DEFAULT_UPDATE_METADATA_URL
        set(value) {
            prefs.edit().putString(KEY_METADATA_URL, value.trim()).apply()
        }

    fun resetMetadataUrlToDefault(): String {
        prefs.edit().remove(KEY_METADATA_URL).apply()
        return BuildConfig.DEFAULT_UPDATE_METADATA_URL
    }

    var activeDownloadId: Long
        get() = prefs.getLong(KEY_ACTIVE_DOWNLOAD_ID, NO_DOWNLOAD_ID)
        set(value) {
            prefs.edit().putLong(KEY_ACTIVE_DOWNLOAD_ID, value).apply()
        }

    var activeDownloadFileName: String
        get() = prefs.getString(KEY_ACTIVE_FILE_NAME, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_FILE_NAME, value).apply()
        }

    var activeDownloadExpectedSha256: String
        get() = prefs.getString(KEY_ACTIVE_SHA256, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_SHA256, value).apply()
        }

    var activeDownloadVersionCode: Int
        get() = prefs.getInt(KEY_ACTIVE_VERSION_CODE, 0)
        set(value) {
            prefs.edit().putInt(KEY_ACTIVE_VERSION_CODE, value).apply()
        }

    var activeDownloadVersionName: String
        get() = prefs.getString(KEY_ACTIVE_VERSION_NAME, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_VERSION_NAME, value).apply()
        }

    var pendingVerifiedApkPath: String
        get() = prefs.getString(KEY_PENDING_APK_PATH, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_PENDING_APK_PATH, value).apply()
        }

    var lastCheckedAtMillis: Long
        get() = prefs.getLong(KEY_LAST_CHECKED_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_CHECKED_AT, value).apply()
        }

    var lastNotifiedVersionCode: Int
        get() = prefs.getInt(KEY_LAST_NOTIFIED_VERSION_CODE, 0)
        set(value) {
            prefs.edit().putInt(KEY_LAST_NOTIFIED_VERSION_CODE, value).apply()
        }

    fun saveActiveDownload(
        downloadId: Long,
        fileName: String,
        metadata: AppUpdateMetadata
    ) {
        prefs.edit()
            .putLong(KEY_ACTIVE_DOWNLOAD_ID, downloadId)
            .putString(KEY_ACTIVE_FILE_NAME, fileName)
            .putString(KEY_ACTIVE_SHA256, metadata.sha256.orEmpty())
            .putInt(KEY_ACTIVE_VERSION_CODE, metadata.versionCode)
            .putString(KEY_ACTIVE_VERSION_NAME, metadata.versionName)
            .apply()
    }

    fun clearActiveDownload() {
        prefs.edit()
            .putLong(KEY_ACTIVE_DOWNLOAD_ID, NO_DOWNLOAD_ID)
            .remove(KEY_ACTIVE_FILE_NAME)
            .remove(KEY_ACTIVE_SHA256)
            .remove(KEY_ACTIVE_VERSION_CODE)
            .remove(KEY_ACTIVE_VERSION_NAME)
            .apply()
    }

    fun clearPendingVerifiedApk() {
        prefs.edit().remove(KEY_PENDING_APK_PATH).apply()
    }

    companion object {
        const val PREFS_NAME = "focus_app_update_prefs"
        const val NO_DOWNLOAD_ID = -1L

        private const val KEY_METADATA_URL = "metadata_url"
        private const val KEY_ACTIVE_DOWNLOAD_ID = "active_download_id"
        private const val KEY_ACTIVE_FILE_NAME = "active_file_name"
        private const val KEY_ACTIVE_SHA256 = "active_sha256"
        private const val KEY_ACTIVE_VERSION_CODE = "active_version_code"
        private const val KEY_ACTIVE_VERSION_NAME = "active_version_name"
        private const val KEY_PENDING_APK_PATH = "pending_apk_path"
        private const val KEY_LAST_CHECKED_AT = "last_checked_at"
        private const val KEY_LAST_NOTIFIED_VERSION_CODE = "last_notified_version_code"
    }
}
