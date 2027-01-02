package com.example.service

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Opt-in Device Administrator receiver used exclusively to prevent accidental or impulsive
 * uninstallation of FocusBlock while Strict Mode is active.
 *
 * Uses zero intrusive policies (`<uses-policies />` empty) and can be deactivated in one tap
 * inside the app whenever Strict Mode is unlocked.
 */
class FocusDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "엄격 모드 삭제 방지 보호를 해제하면 앱을 삭제할 수 있습니다."
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, FocusDeviceAdminReceiver::class.java)

        fun isDeviceAdminActive(context: Context): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
            return runCatching { dpm.isAdminActive(componentName(context)) }.getOrDefault(false)
        }

        fun createActivationIntent(context: Context): Intent {
            return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "엄격 모드가 켜진 동안 포커스블록 앱 삭제를 방지하기 위해 기기 관리자 보호를 활성화합니다. 엄격 모드가 꺼져 있을 때는 앱 안에서 언제든 바로 해제할 수 있습니다."
                )
            }
        }

        fun deactivateDeviceAdmin(context: Context): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
            val component = componentName(context)
            return runCatching {
                if (dpm.isAdminActive(component)) {
                    dpm.removeActiveAdmin(component)
                }
                true
            }.getOrDefault(false)
        }
    }
}
