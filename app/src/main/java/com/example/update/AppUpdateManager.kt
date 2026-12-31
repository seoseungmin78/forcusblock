package com.example.update

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateEvent(
    val timestampMillis: Long = System.currentTimeMillis(),
    val isDownloading: Boolean = false,
    val pendingVerifiedApkPath: String? = null,
    val requiresInstallPermission: Boolean = false,
    val message: String? = null
)

/**
 * End-to-end self-hosted Android APK update manager:
 * 1) Fetches HTTPS latest.json metadata and posts update notification only when server versionCode > current.
 * 2) Enqueues DownloadManager APK download to app-private external Downloads dir with duplicate-download guard.
 * 3) On DOWNLOAD_COMPLETE, verifies optional SHA-256 hash and launches system package installer via FileProvider.
 */
object AppUpdateManager {

    private const val TAG = "AppUpdateManager"

    const val CHANNEL_ID = "focus_block_app_update"
    const val NOTIF_ID_UPDATE_AVAILABLE = 4101
    const val NOTIF_ID_UPDATE_STATUS = 4102

    const val ACTION_START_UPDATE_DOWNLOAD = "com.aistudio.focusblock.ACTION_START_UPDATE_DOWNLOAD"
    const val EXTRA_VERSION_CODE = "extra_version_code"
    const val EXTRA_VERSION_NAME = "extra_version_name"
    const val EXTRA_APK_URL = "extra_apk_url"
    const val EXTRA_SHA256 = "extra_sha256"

    const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    const val AUTO_CHECK_COOLDOWN_MS = 15 * 60_000L

    private const val MAX_METADATA_BYTES = 64 * 1024
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_HTTPS_REDIRECTS = 6

    private val _events = MutableStateFlow(AppUpdateEvent())
    val events: StateFlow<AppUpdateEvent> = _events.asStateFlow()

    /** Optional test hook for unit/Robolectric verification without live network calls. */
    @Volatile
    internal var metadataFetcherOverride: (suspend (String) -> Result<String>)? = null

    fun ensureUpdateChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.update_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun isDownloadCurrentlyActive(context: Context): Boolean {
        val prefs = AppUpdatePreferences(context)
        val activeId = prefs.activeDownloadId
        if (activeId == AppUpdatePreferences.NO_DOWNLOAD_ID) return false
        val dm = context.getSystemService(DownloadManager::class.java) ?: return false
        val query = DownloadManager.Query().setFilterById(activeId)
        return runCatching {
            dm.query(query)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use false
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                if (statusIdx < 0) return@use false
                val status = cursor.getInt(statusIdx)
                status == DownloadManager.STATUS_PENDING ||
                    status == DownloadManager.STATUS_RUNNING ||
                    status == DownloadManager.STATUS_PAUSED
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun fetchMetadataJsonOverHttps(metadataUrl: String): Result<String> {
        if (!AppUpdateValidator.isValidHttpsUrl(metadataUrl)) {
            return Result.failure(IllegalArgumentException("HTTPS 형식의 메타데이터 URL만 허용됩니다."))
        }
        metadataFetcherOverride?.let { override ->
            return override(metadataUrl)
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                var currentUrl = metadataUrl.trim()
                var redirects = 0
                while (true) {
                    require(AppUpdateValidator.isValidHttpsUrl(currentUrl)) {
                        "리다이렉트 주소도 HTTPS만 허용됩니다."
                    }
                    val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        instanceFollowRedirects = false
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("Cache-Control", "no-cache")
                        setRequestProperty("User-Agent", "FocusBlock/${BuildConfig.VERSION_NAME}")
                    }
                    try {
                        val code = connection.responseCode
                        if (code in 300..399) {
                            val location = connection.getHeaderField("Location").orEmpty().trim()
                            require(location.isNotEmpty() && redirects < MAX_HTTPS_REDIRECTS) {
                                "업데이트 서버 리다이렉트를 처리할 수 없습니다."
                            }
                            currentUrl = URL(URL(currentUrl), location).toString()
                            redirects++
                            continue
                        }
                        if (code == 404) {
                            throw IllegalStateException(
                                "latest.json을 찾을 수 없습니다 (HTTP 404). GitHub Releases 배포 완료 여부와 저장소 공개(Public) 설정을 확인해 주세요."
                            )
                        }
                        require(code in 200..299) {
                            "업데이트 서버 응답 오류 (HTTP $code)"
                        }
                        BufferedInputStream(connection.inputStream).use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(4096)
                            var total = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                total += read
                                require(total <= MAX_METADATA_BYTES) {
                                    "메타데이터 크기가 허용 한도를 초과했습니다."
                                }
                                output.write(buffer, 0, read)
                            }
                            return@runCatching output.toString(Charsets.UTF_8.name())
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                error("Unreachable")
            }
        }
    }

    suspend fun checkForUpdate(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        metadataUrlOverride: String? = null,
        forceNotify: Boolean = false
    ): AppUpdateCheckResult {
        val appContext = context.applicationContext
        val prefs = AppUpdatePreferences(appContext)
        val url = (metadataUrlOverride ?: prefs.metadataUrl).trim()
        if (url.isEmpty()) {
            return AppUpdateCheckResult.NotConfigured
        }
        if (!AppUpdateValidator.isValidHttpsUrl(url)) {
            return AppUpdateCheckResult.Error("HTTPS 형식의 latest.json 주소만 사용할 수 있습니다.")
        }

        prefs.lastCheckedAtMillis = System.currentTimeMillis()
        val rawResult = fetchMetadataJsonOverHttps(url)
        val rawJson = rawResult.getOrElse { err ->
            Log.w(TAG, "Update check network failure: ${err.message}")
            return AppUpdateCheckResult.Error(err.message ?: "업데이트 서버에 연결할 수 없습니다.")
        }

        val metadata = AppUpdateValidator.parseMetadataJson(rawJson).getOrElse { err ->
            Log.w(TAG, "Update metadata parse error: ${err.message}")
            return AppUpdateCheckResult.Error(err.message ?: "업데이트 JSON 형식이 올바르지 않습니다.")
        }

        if (!AppUpdateValidator.isNewerVersion(metadata.versionCode, currentVersionCode)) {
            // If current installed app is already up-to-date, clean up any stale pending APK
            cleanupPendingApkIfPresent(appContext)
            return AppUpdateCheckResult.UpToDate(
                serverVersionCode = metadata.versionCode,
                serverVersionName = metadata.versionName
            )
        }

        val shouldNotify = forceNotify || prefs.lastNotifiedVersionCode < metadata.versionCode
        if (shouldNotify) {
            showUpdateAvailableNotification(appContext, metadata)
            prefs.lastNotifiedVersionCode = metadata.versionCode
        }
        return AppUpdateCheckResult.UpdateAvailable(metadata)
    }

    fun showUpdateAvailableNotification(context: Context, metadata: AppUpdateMetadata) {
        val appContext = context.applicationContext
        ensureUpdateChannel(appContext)
        if (!hasNotificationPermission(appContext)) {
            Log.i(TAG, "POST_NOTIFICATIONS not granted; skipping update notification")
            return
        }

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            metadata.versionCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val actionIntent = Intent(appContext, AppUpdateActionReceiver::class.java).apply {
            action = ACTION_START_UPDATE_DOWNLOAD
            putExtra(EXTRA_VERSION_CODE, metadata.versionCode)
            putExtra(EXTRA_VERSION_NAME, metadata.versionName)
            putExtra(EXTRA_APK_URL, metadata.apkUrl)
            putExtra(EXTRA_SHA256, metadata.sha256.orEmpty())
        }

        val downloadPendingIntent = PendingIntent.getBroadcast(
            appContext,
            metadata.versionCode,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("새 버전 업데이트 (v${metadata.versionName})")
            .setContentText("지금 다운로드 버튼을 눌러 APK를 받고 설치할 수 있습니다.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "포커스블록 v${metadata.versionName} (빌드 ${metadata.versionCode})이 출시되었습니다. " +
                        "아래 '지금 다운로드'를 누르거나 앱을 열어 업데이트를 진행하세요."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "지금 다운로드", downloadPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        try {
            NotificationManagerCompat.from(appContext).notify(NOTIF_ID_UPDATE_AVAILABLE, notification)
        } catch (err: SecurityException) {
            Log.w(TAG, "Missing permission to post update notification: ${err.message}")
        } catch (err: Exception) {
            Log.w(TAG, "Failed to post update notification: ${err.message}")
        }
    }

    fun startApkDownload(context: Context, metadata: AppUpdateMetadata): AppUpdateDownloadResult {
        val appContext = context.applicationContext
        if (!AppUpdateValidator.isValidHttpsUrl(metadata.apkUrl)) {
            return AppUpdateDownloadResult.InvalidUrl("HTTPS 형식의 APK 주소만 다운로드할 수 있습니다.")
        }

        val prefs = AppUpdatePreferences(appContext)
        if (isDownloadCurrentlyActive(appContext)) {
            val activeId = prefs.activeDownloadId
            emitEvent(
                isDownloading = true,
                message = "이미 업데이트 APK 다운로드가 진행 중입니다."
            )
            return AppUpdateDownloadResult.AlreadyInProgress(activeId)
        }

        val downloadDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: return AppUpdateDownloadResult.Failed("앱 전용 다운로드 저장소에 접근할 수 없습니다.")

        val downloadManager = appContext.getSystemService(DownloadManager::class.java)
            ?: return AppUpdateDownloadResult.Failed("시스템 DownloadManager를 사용할 수 없습니다.")

        val fileName = "FocusBlock-update-v${metadata.versionCode}.apk"
        val targetFile = File(downloadDir, fileName)
        if (targetFile.exists()) {
            runCatching { targetFile.delete() }
        }

        return runCatching {
            val request = DownloadManager.Request(Uri.parse(metadata.apkUrl))
                .setTitle("포커스블록 v${metadata.versionName} 업데이트")
                .setDescription("새 버전 APK 다운로드 중...")
                .setMimeType(APK_MIME_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_DOWNLOADS,
                    fileName
                )

            val downloadId = downloadManager.enqueue(request)
            prefs.saveActiveDownload(
                downloadId = downloadId,
                fileName = fileName,
                metadata = metadata
            )
            prefs.clearPendingVerifiedApk()

            // Dismiss the "new version available" prompt now that DownloadManager progress bar is visible
            NotificationManagerCompat.from(appContext).cancel(NOTIF_ID_UPDATE_AVAILABLE)

            emitEvent(
                isDownloading = true,
                message = "v${metadata.versionName} APK 다운로드를 시작했습니다. 상단 알림바에서 진행률을 확인하세요."
            )
            AppUpdateDownloadResult.Started(downloadId = downloadId, fileName = fileName)
        }.getOrElse { err ->
            Log.e(TAG, "DownloadManager enqueue failed: ${err.message}", err)
            emitEvent(
                isDownloading = false,
                message = "다운로드를 시작하지 못했습니다: ${err.message ?: "알 수 없는 오류"}"
            )
            AppUpdateDownloadResult.Failed(err.message ?: "다운로드를 시작하지 못했습니다.")
        }
    }

    fun handleDownloadCompleted(context: Context, completedDownloadId: Long): AppUpdateInstallResult {
        val appContext = context.applicationContext
        val prefs = AppUpdatePreferences(appContext)
        val trackedId = prefs.activeDownloadId
        if (completedDownloadId == AppUpdatePreferences.NO_DOWNLOAD_ID || completedDownloadId != trackedId) {
            return AppUpdateInstallResult.IgnoredUnrelatedDownload
        }

        val expectedFileName = prefs.activeDownloadFileName
        val expectedSha256 = prefs.activeDownloadExpectedSha256
        val versionName = prefs.activeDownloadVersionName.ifBlank { "새 버전" }

        val downloadManager = appContext.getSystemService(DownloadManager::class.java)
        if (downloadManager == null) {
            prefs.clearActiveDownload()
            return AppUpdateInstallResult.Failed("DownloadManager를 사용할 수 없습니다.")
        }

        val query = DownloadManager.Query().setFilterById(completedDownloadId)
        val statusAndUri: Pair<Int, String?>? = runCatching {
            downloadManager.query(query)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val uriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_FAILED
                val localUri = if (uriIdx >= 0) cursor.getString(uriIdx) else null
                status to localUri
            }
        }.getOrNull()

        prefs.clearActiveDownload()

        if (statusAndUri == null) {
            val msg = "업데이트 다운로드가 취소되었거나 중단되었습니다."
            showStatusNotification(appContext, "업데이트 다운로드 취소됨", msg, null)
            emitEvent(isDownloading = false, message = msg)
            return AppUpdateInstallResult.Failed(msg)
        }

        val (status, localUriString) = statusAndUri
        if (status != DownloadManager.STATUS_SUCCESSFUL) {
            val msg = "업데이트 APK 다운로드에 실패했습니다. 네트워크 상태를 확인 후 다시 시도해 주세요."
            showStatusNotification(appContext, "업데이트 다운로드 실패", msg, null)
            emitEvent(isDownloading = false, message = msg)
            return AppUpdateInstallResult.Failed(msg)
        }

        val apkFile = resolveDownloadedApkFile(appContext, expectedFileName, localUriString)
        if (apkFile == null || !apkFile.exists() || !apkFile.isFile || apkFile.length() == 0L) {
            val msg = "다운로드된 APK 파일을 찾을 수 없습니다."
            showStatusNotification(appContext, "업데이트 파일 오류", msg, null)
            emitEvent(isDownloading = false, message = msg)
            return AppUpdateInstallResult.Failed(msg)
        }

        // Verify SHA-256 hash when provided in latest.json
        if (expectedSha256.isNotBlank()) {
            val actualHash = runCatching { AppUpdateValidator.computeSha256Hex(apkFile) }.getOrNull()
            if (actualHash == null || !actualHash.equals(expectedSha256, ignoreCase = true)) {
                runCatching { apkFile.delete() }
                val msg = "APK 무결성(SHA-256) 검증에 실패하여 보안상 설치를 중단하고 파일을 삭제했습니다."
                showStatusNotification(appContext, "업데이트 파일 보안 검증 실패", msg, null)
                emitEvent(isDownloading = false, message = msg)
                return AppUpdateInstallResult.HashMismatch(
                    expected = expectedSha256,
                    actual = actualHash.orEmpty()
                )
            }
        }

        prefs.pendingVerifiedApkPath = apkFile.absolutePath
        return launchApkInstaller(appContext, apkFile, versionName)
    }

    fun launchPendingVerifiedApk(context: Context): AppUpdateInstallResult {
        val appContext = context.applicationContext
        val prefs = AppUpdatePreferences(appContext)
        val path = prefs.pendingVerifiedApkPath
        if (path.isBlank()) {
            return AppUpdateInstallResult.Failed("설치 대기 중인 APK 파일이 없습니다.")
        }
        val file = File(path)
        if (!file.exists() || !isInsideAppDownloadsDir(appContext, file)) {
            prefs.clearPendingVerifiedApk()
            return AppUpdateInstallResult.Failed("설치 대기 중인 APK 파일이 삭제되었거나 유효하지 않습니다.")
        }
        return launchApkInstaller(appContext, file, versionName = "업데이트")
    }

    fun launchApkInstaller(
        context: Context,
        apkFile: File,
        versionName: String = "업데이트"
    ): AppUpdateInstallResult {
        val appContext = context.applicationContext
        if (!apkFile.exists() || !apkFile.isFile || !isInsideAppDownloadsDir(appContext, apkFile)) {
            return AppUpdateInstallResult.Failed("유효한 APK 파일을 찾을 수 없습니다.")
        }

        if (!canInstallPackages(appContext)) {
            val settingsIntent = createUnknownSourcesSettingsIntent(appContext)
            val pendingSettingsIntent = PendingIntent.getActivity(
                appContext,
                4103,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val msg = "앱 설치를 진행하려면 '알 수 없는 앱 설치' 권한을 허용해 주세요."
            showStatusNotification(
                context = appContext,
                title = "설치 권한 허용 필요",
                body = msg,
                contentIntent = pendingSettingsIntent
            )
            emitEvent(
                isDownloading = false,
                pendingVerifiedApkPath = apkFile.absolutePath,
                requiresInstallPermission = true,
                message = msg
            )
            return AppUpdateInstallResult.PermissionRequired(apkFile.absolutePath)
        }

        return runCatching {
            val authority = "${appContext.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(appContext, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            // Also post a tap-to-install notification as a reliable fallback on Android 10-16 BAL restrictions
            val installPendingIntent = PendingIntent.getActivity(
                appContext,
                4104,
                installIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            showStatusNotification(
                context = appContext,
                title = "포커스블록 $versionName 설치 준비 완료",
                body = "설치 화면이 자동으로 열리지 않으면 이 알림을 눌러 업데이트를 설치하세요.",
                contentIntent = installPendingIntent
            )

            runCatching {
                appContext.startActivity(installIntent)
            }.onFailure { err ->
                Log.w(TAG, "Direct installer launch deferred to notification: ${err.message}")
            }

            emitEvent(
                isDownloading = false,
                pendingVerifiedApkPath = apkFile.absolutePath,
                requiresInstallPermission = false,
                message = "APK 검증을 완료하고 시스템 설치 화면을 열었습니다."
            )
            AppUpdateInstallResult.LaunchedInstaller(apkFile.absolutePath)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to launch APK installer: ${err.message}", err)
            val msg = "설치 화면을 여는 중 오류가 발생했습니다: ${err.message ?: "알 수 없는 오류"}"
            emitEvent(isDownloading = false, message = msg)
            AppUpdateInstallResult.Failed(msg)
        }
    }

    private fun resolveDownloadedApkFile(
        context: Context,
        expectedFileName: String,
        localUriString: String?
    ): File? {
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
        if (expectedFileName.isNotBlank()) {
            val expected = File(downloadsDir, expectedFileName)
            if (expected.exists() && isInsideAppDownloadsDir(context, expected)) {
                return expected
            }
        }
        if (!localUriString.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(localUriString) }.getOrNull()
            if (uri != null && uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val fromUri = File(uri.path!!)
                if (fromUri.exists() && isInsideAppDownloadsDir(context, fromUri)) {
                    return fromUri
                }
            }
        }
        return null
    }

    internal fun isInsideAppDownloadsDir(context: Context, file: File): Boolean {
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return false
        return runCatching {
            val canonicalDir = downloadsDir.canonicalFile
            val canonicalFile = file.canonicalFile
            canonicalFile.path.startsWith(canonicalDir.path + File.separator)
        }.getOrDefault(false)
    }

    private fun cleanupPendingApkIfPresent(context: Context) {
        val prefs = AppUpdatePreferences(context)
        val path = prefs.pendingVerifiedApkPath
        if (path.isNotBlank()) {
            val file = File(path)
            if (isInsideAppDownloadsDir(context, file) && file.exists()) {
                runCatching { file.delete() }
            }
            prefs.clearPendingVerifiedApk()
        }
    }

    private fun showStatusNotification(
        context: Context,
        title: String,
        body: String,
        contentIntent: PendingIntent?
    ) {
        ensureUpdateChannel(context)
        if (!hasNotificationPermission(context)) return

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_UPDATE_STATUS, builder.build())
        } catch (err: SecurityException) {
            Log.w(TAG, "Missing permission to post update status notification: ${err.message}")
        } catch (err: Exception) {
            Log.w(TAG, "Failed to post update status notification: ${err.message}")
        }
    }

    private fun emitEvent(
        isDownloading: Boolean,
        pendingVerifiedApkPath: String? = null,
        requiresInstallPermission: Boolean = false,
        message: String? = null
    ) {
        _events.value = AppUpdateEvent(
            timestampMillis = System.currentTimeMillis(),
            isDownloading = isDownloading,
            pendingVerifiedApkPath = pendingVerifiedApkPath,
            requiresInstallPermission = requiresInstallPermission,
            message = message
        )
    }
}
