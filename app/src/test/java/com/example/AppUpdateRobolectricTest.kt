package com.example

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.update.AppUpdateCheckResult
import com.example.update.AppUpdateDownloadResult
import com.example.update.AppUpdateInstallResult
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateMetadata
import com.example.update.AppUpdatePreferences
import com.example.update.AppUpdateValidator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateRobolectricTest {

    private lateinit var app: FocusBlockApp
    private lateinit var prefs: AppUpdatePreferences

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        prefs = AppUpdatePreferences(app)
        prefs.metadataUrl = ""
        prefs.clearActiveDownload()
        prefs.clearPendingVerifiedApk()
        prefs.lastCheckedAtMillis = 0L
        prefs.lastNotifiedVersionCode = 0
        AppUpdateManager.metadataFetcherOverride = null
    }

    @After
    fun tearDown() {
        AppUpdateManager.metadataFetcherOverride = null
        prefs.clearActiveDownload()
        prefs.clearPendingVerifiedApk()
        com.example.data.local.AppDatabase.resetForTesting()
    }

    @Test
    fun validator_enforcesHttpsOnlyAndParsesMetadataSafely() {
        assertEquals(BuildConfig.DEFAULT_UPDATE_METADATA_URL, prefs.metadataUrl)
        assertTrue(AppUpdateValidator.isValidHttpsUrl(prefs.metadataUrl))
        assertTrue(AppUpdateValidator.isValidHttpsUrl("https://example.com/focusblock/latest.json"))
        assertFalse(AppUpdateValidator.isValidHttpsUrl("http://example.com/focusblock/latest.json"))
        assertFalse(AppUpdateValidator.isValidHttpsUrl("file:///sdcard/app.apk"))
        assertFalse(AppUpdateValidator.isValidHttpsUrl("https://example.com/has space.apk"))

        val validJson = """
            {
              "versionCode": 20,
              "versionName": "2.3.0",
              "apkUrl": "https://example.com/releases/FocusBlock-v2.3.0.apk",
              "sha256": "E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855"
            }
        """.trimIndent()
        val parsed = AppUpdateValidator.parseMetadataJson(validJson).getOrThrow()
        assertEquals(20, parsed.versionCode)
        assertEquals("2.3.0", parsed.versionName)
        assertEquals("https://example.com/releases/FocusBlock-v2.3.0.apk", parsed.apkUrl)
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            parsed.sha256
        )

        // Optional sha256 omitted -> valid
        val noHashJson = """
            {
              "versionCode": 21,
              "versionName": "2.3.1",
              "apkUrl": "https://example.com/releases/FocusBlock-v2.3.1.apk"
            }
        """.trimIndent()
        assertEquals(null, AppUpdateValidator.parseMetadataJson(noHashJson).getOrThrow().sha256)

        // Insecure HTTP apkUrl -> rejected
        val httpApkJson = """
            {
              "versionCode": 21,
              "versionName": "2.3.1",
              "apkUrl": "http://example.com/FocusBlock.apk"
            }
        """.trimIndent()
        assertTrue(AppUpdateValidator.parseMetadataJson(httpApkJson).isFailure)

        // Malformed JSON -> failure without crash
        assertTrue(AppUpdateValidator.parseMetadataJson("{broken json").isFailure)
    }

    @Test
    fun checkForUpdate_notifiesOnlyWhenServerVersionCodeIsStrictlyGreater() = runBlocking {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = app.getSystemService(NotificationManager::class.java)
        val shadowNotif = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()

        // Same version -> UpToDate, zero notifications
        AppUpdateManager.metadataFetcherOverride = {
            Result.success(
                """{"versionCode":16,"versionName":"2.2","apkUrl":"https://example.com/v16.apk"}"""
            )
        }
        val upToDate = AppUpdateManager.checkForUpdate(
            context = app,
            currentVersionCode = 16,
            metadataUrlOverride = "https://example.com/latest.json",
            forceNotify = true
        )
        assertTrue(upToDate is AppUpdateCheckResult.UpToDate)
        assertEquals(0, shadowNotif.allNotifications.size)

        // Newer version -> UpdateAvailable + notification posted
        AppUpdateManager.metadataFetcherOverride = {
            Result.success(
                """{"versionCode":17,"versionName":"2.3","apkUrl":"https://example.com/v17.apk"}"""
            )
        }
        val available = AppUpdateManager.checkForUpdate(
            context = app,
            currentVersionCode = 16,
            metadataUrlOverride = "https://example.com/latest.json",
            forceNotify = true
        )
        assertTrue(available is AppUpdateCheckResult.UpdateAvailable)
        assertNotNull(shadowNotif.getNotification(AppUpdateManager.NOTIF_ID_UPDATE_AVAILABLE))

        // Network error -> graceful Error without crash
        AppUpdateManager.metadataFetcherOverride = { Result.failure(RuntimeException("timeout")) }
        val err = AppUpdateManager.checkForUpdate(
            context = app,
            currentVersionCode = 16,
            metadataUrlOverride = "https://example.com/latest.json"
        )
        assertTrue(err is AppUpdateCheckResult.Error)
    }

    @Test
    fun startApkDownload_preventsDuplicateDownloadsAndHandlesCompletedSha256AndInstall() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val downloadsDir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
        downloadsDir.mkdirs()

        val fakeApk = File(downloadsDir, "FocusBlock-update-v17.apk").apply {
            writeBytes("mock-apk-payload-v17".toByteArray())
        }
        val validSha = AppUpdateValidator.computeSha256Hex(fakeApk)
        assertTrue(AppUpdateValidator.verifySha256(fakeApk, validSha))
        assertFalse(AppUpdateValidator.verifySha256(fakeApk, "0".repeat(64)))

        val metadata = AppUpdateMetadata(
            versionCode = 17,
            versionName = "2.3",
            apkUrl = "https://example.com/releases/FocusBlock-v2.3.apk",
            sha256 = validSha
        )

        // 1) Start download & check duplicate guard
        val firstStart = AppUpdateManager.startApkDownload(app, metadata)
        assertTrue("First download should enqueue cleanly", firstStart is AppUpdateDownloadResult.Started)
        val downloadId = (firstStart as AppUpdateDownloadResult.Started).downloadId
        assertEquals(downloadId, prefs.activeDownloadId)

        val dm = app.getSystemService(DownloadManager::class.java)
        val shadowDm = Shadows.shadowOf(dm)
        val enqueuedReq = shadowDm.getRequest(downloadId)
        assertNotNull("Enqueued DownloadManager.Request must exist", enqueuedReq)
        Shadows.shadowOf(enqueuedReq).setStatus(DownloadManager.STATUS_RUNNING)

        val secondStart = AppUpdateManager.startApkDownload(app, metadata)
        assertTrue(
            "Duplicate download while first is pending/running must be blocked",
            secondStart is AppUpdateDownloadResult.AlreadyInProgress
        )

        // 2) Re-write fake APK payload at expected destination (startApkDownload cleans old file)
        fakeApk.writeBytes("mock-apk-payload-v17".toByteArray())

        // Test launchApkInstaller when canRequestPackageInstalls() is FALSE -> PermissionRequired
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(false)
        val permRequired = AppUpdateManager.launchApkInstaller(app, fakeApk, "v2.3")
        assertTrue(
            "Missing unknown-app-sources permission must return PermissionRequired",
            permRequired is AppUpdateInstallResult.PermissionRequired
        )
        val settingsIntent = AppUpdateManager.createUnknownSourcesSettingsIntent(app)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settingsIntent.action)
        assertEquals(Uri.parse("package:${app.packageName}"), settingsIntent.data)

        // Test launchApkInstaller when canRequestPackageInstalls() is TRUE -> FileProvider ACTION_VIEW
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        val launched = AppUpdateManager.launchApkInstaller(app, fakeApk, "v2.3")
        assertTrue(
            "Granted install permission must launch FileProvider ACTION_VIEW installer",
            launched is AppUpdateInstallResult.LaunchedInstaller
        )
        val nextIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull("Installer activity intent must be started", nextIntent)
        assertEquals(Intent.ACTION_VIEW, nextIntent.action)
        assertEquals(AppUpdateManager.APK_MIME_TYPE, nextIntent.type)
        assertTrue(
            "FileProvider URI must use app fileprovider authority",
            nextIntent.data?.toString()?.startsWith("content://${app.packageName}.fileprovider/apk_downloads/") == true
        )
        assertTrue(
            "Intent must grant read URI permission",
            (nextIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
        )

        // 3) Verify SHA-256 mismatch is rejected cleanly
        val tamperedApk = File(downloadsDir, "FocusBlock-update-v18.apk").apply {
            writeBytes("tampered-apk-bytes".toByteArray())
        }
        val wrongHash = "a".repeat(64)
        assertFalse(AppUpdateValidator.verifySha256(tamperedApk, wrongHash))
        tamperedApk.delete()
        fakeApk.delete()
    }
}
