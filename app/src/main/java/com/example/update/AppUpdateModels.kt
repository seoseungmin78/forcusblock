package com.example.update

import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

data class AppUpdateMetadata(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String? = null
)

sealed class AppUpdateCheckResult {
    data class UpdateAvailable(val metadata: AppUpdateMetadata) : AppUpdateCheckResult()
    data class UpToDate(val serverVersionCode: Int, val serverVersionName: String) : AppUpdateCheckResult()
    data object NotConfigured : AppUpdateCheckResult()
    data class Error(val message: String) : AppUpdateCheckResult()
}

sealed class AppUpdateDownloadResult {
    data class Started(val downloadId: Long, val fileName: String) : AppUpdateDownloadResult()
    data class AlreadyInProgress(val downloadId: Long) : AppUpdateDownloadResult()
    data class InvalidUrl(val message: String) : AppUpdateDownloadResult()
    data class Failed(val message: String) : AppUpdateDownloadResult()
}

sealed class AppUpdateInstallResult {
    data class LaunchedInstaller(val filePath: String) : AppUpdateInstallResult()
    data class PermissionRequired(val filePath: String) : AppUpdateInstallResult()
    data object IgnoredUnrelatedDownload : AppUpdateInstallResult()
    data class HashMismatch(val expected: String, val actual: String) : AppUpdateInstallResult()
    data class Failed(val message: String) : AppUpdateInstallResult()
}

data class AppUpdateUiState(
    val metadataUrl: String = "",
    val currentVersionCode: Int = 1,
    val currentVersionName: String = "1.0",
    val availableUpdate: AppUpdateMetadata? = null,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val pendingVerifiedApkPath: String? = null,
    val statusMessage: String? = null,
    val canInstallPackages: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val showInstallPermissionDialog: Boolean = false,
    val showUpdateAvailableDialog: Boolean = false
)

/**
 * Pure validation, JSON parsing, HTTPS enforcement, and SHA-256 verification helpers
 * for self-hosted Android APK updates.
 */
object AppUpdateValidator {

    private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return false
        }
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun isNewerVersion(serverVersionCode: Int, currentVersionCode: Int): Boolean {
        return serverVersionCode > currentVersionCode
    }

    fun parseMetadataJson(rawJson: String): Result<AppUpdateMetadata> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "업데이트 메타데이터 응답이 비어 있습니다." }

            val obj = JSONObject(trimmed)
            require(obj.has("versionCode") && !obj.isNull("versionCode")) {
                "메타데이터에 versionCode 필드가 없습니다."
            }
            val versionCode = obj.optInt("versionCode", -1)
            require(versionCode > 0) { "유효하지 않은 versionCode 값입니다." }

            val versionName = obj.optString("versionName", "").trim()
            require(versionName.isNotEmpty()) { "메타데이터에 versionName 필드가 없습니다." }

            val apkUrl = obj.optString("apkUrl", "").trim()
            require(isValidHttpsUrl(apkUrl)) {
                "보안을 위해 HTTPS 형식의 apkUrl만 허용됩니다."
            }

            val rawSha = if (obj.isNull("sha256")) "" else obj.optString("sha256", "").trim()
            val normalizedSha = if (rawSha.isEmpty()) {
                null
            } else {
                val clean = rawSha.replace(":", "").replace(" ", "").lowercase(Locale.US)
                require(SHA256_HEX_REGEX.matches(clean)) {
                    "sha256 형식이 올바르지 않습니다(64자리 16진수 필요)."
                }
                clean
            }

            AppUpdateMetadata(
                versionCode = versionCode,
                versionName = versionName,
                apkUrl = apkUrl,
                sha256 = normalizedSha
            )
        }
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            var bytesRead = input.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = input.read(buffer)
            }
        }
        return digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(Locale.US, byte)
        }
    }

    /**
     * Returns true when [expectedSha256] is null/blank (optional hash omitted)
     * or when the file's actual SHA-256 matches [expectedSha256] case-insensitively.
     */
    fun verifySha256(file: File, expectedSha256: String?): Boolean {
        val normalizedExpected = expectedSha256
            ?.trim()
            ?.replace(":", "")
            ?.replace(" ", "")
            ?.lowercase(Locale.US)
            .orEmpty()
        if (normalizedExpected.isEmpty()) return true
        if (!SHA256_HEX_REGEX.matches(normalizedExpected)) return false
        if (!file.exists() || !file.isFile) return false
        val actual = computeSha256Hex(file)
        return actual.equals(normalizedExpected, ignoreCase = true)
    }
}
