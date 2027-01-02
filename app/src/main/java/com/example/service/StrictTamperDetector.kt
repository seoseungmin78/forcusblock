package com.example.service

/**
 * Pure-Kotlin detector that identifies attempts to tamper with FocusBlock in Android Settings
 * or Package Installer while Strict Mode anti-tamper protection is active.
 */
object StrictTamperDetector {

    enum class TamperReason(val koTitle: String, val koDetail: String) {
        UNINSTALL(
            koTitle = "엄격 모드 · 앱 삭제 차단",
            koDetail = "엄격 모드가 끝날 때까지 포커스블록을 삭제할 수 없습니다."
        ),
        FORCE_STOP(
            koTitle = "엄격 모드 · 강제 종료 차단",
            koDetail = "엄격 모드가 끝날 때까지 앱 정보 변경 및 강제 종료가 잠겨 있습니다."
        ),
        ACCESSIBILITY_REVOKE(
            koTitle = "엄격 모드 · 접근성 해제 차단",
            koDetail = "엄격 모드가 끝날 때까지 포커스블록 접근성 보호를 끌 수 없습니다."
        ),
        DEVICE_ADMIN_REVOKE(
            koTitle = "엄격 모드 · 삭제 방지 해제 차단",
            koDetail = "엄격 모드가 끝날 때까지 기기 관리자 보호를 해제할 수 없습니다."
        )
    }

    private val SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.huawei.systemmanager",
        "com.iqoo.secure",
        "com.vivo.permissionmanager"
    )

    private val INSTALLER_PACKAGES = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller"
    )

    private val UNINSTALL_KEYWORDS = listOf(
        "제거",
        "삭제",
        "uninstall",
        "remove app"
    )

    private val FORCE_STOP_KEYWORDS = listOf(
        "강제 중지",
        "강제 종료",
        "사용 중지",
        "앱 정보",
        "force stop",
        "app info",
        "disable"
    )

    private val ACCESSIBILITY_KEYWORDS = listOf(
        "접근성",
        "설치된 앱",
        "설치된 서비스",
        "accessibility",
        "installed apps",
        "installed services"
    )

    private val DEVICE_ADMIN_KEYWORDS = listOf(
        "기기 관리자",
        "기기 관리 앱",
        "디바이스 관리",
        "비활성화",
        "device admin",
        "deactivate"
    )

    fun isProtectedSettingsOrInstallerPackage(packageName: String): Boolean {
        return packageName in SETTINGS_PACKAGES || packageName in INSTALLER_PACKAGES
    }

    /**
     * Evaluates visible accessibility text from Settings or Package Installer to detect
     * tampering targeted at FocusBlock while allowing unrelated Settings screens (e.g., Wi-Fi, Sound).
     */
    fun detectTamperReason(
        packageName: String,
        visibleTexts: Collection<String>,
        selfPackageName: String = "com.aistudio.focusblock.kxzqmv"
    ): TamperReason? {
        if (!isProtectedSettingsOrInstallerPackage(packageName)) return null
        if (visibleTexts.isEmpty()) return null

        val normalized = visibleTexts
            .asSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toList()
        if (normalized.isEmpty()) return null

        val selfPkgLower = selfPackageName.lowercase()
        val mentionsSelf = normalized.any { text ->
            text.contains("포커스블록") ||
                text.contains("focusblock") ||
                text.contains("focus block") ||
                (selfPkgLower.isNotEmpty() && text.contains(selfPkgLower))
        }
        if (!mentionsSelf) return null

        val isInstaller = packageName in INSTALLER_PACKAGES
        if (isInstaller || normalized.any { text -> UNINSTALL_KEYWORDS.any { kw -> text.contains(kw) } }) {
            // Distinguish App Info screen (which also has an Uninstall button) vs pure installer dialog
            val hasForceStop = normalized.any { text -> FORCE_STOP_KEYWORDS.any { kw -> text.contains(kw) } }
            return if (!isInstaller && hasForceStop) {
                TamperReason.FORCE_STOP
            } else {
                TamperReason.UNINSTALL
            }
        }

        if (normalized.any { text -> DEVICE_ADMIN_KEYWORDS.any { kw -> text.contains(kw) } }) {
            return TamperReason.DEVICE_ADMIN_REVOKE
        }

        if (normalized.any { text -> ACCESSIBILITY_KEYWORDS.any { kw -> text.contains(kw) } }) {
            return TamperReason.ACCESSIBILITY_REVOKE
        }

        if (normalized.any { text -> FORCE_STOP_KEYWORDS.any { kw -> text.contains(kw) } }) {
            return TamperReason.FORCE_STOP
        }

        return null
    }
}
