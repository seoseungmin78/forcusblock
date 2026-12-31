package com.example.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.FocusBlockApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppListMode
import com.example.widget.FocusStatusWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android Quick Settings Tile allowing 1-tap toggle of Quick Block directly from the notification shade.
 */
class FocusQuickTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as? FocusBlockApp ?: return
        tileScope.launch {
            val now = System.currentTimeMillis()
            val quick = app.repository.getQuickBlockStateSnapshot()
            val strict = app.repository.getStrictModeStateSnapshot()

            if (quick.isCurrentlyRunning(now)) {
                if (strict.isCurrentlyLocked(now) && strict.lockQuickBlock) {
                    launchMainApp()
                    refreshTileState()
                    return@launch
                }
                app.repository.stopQuickBlock()
                app.notificationHelper.cancelQuickBlockNotification()
                val enabledProfiles = app.repository.getEnabledProfiles()
                val webCfg = app.repository.getWebsiteGuardConfigSnapshot()
                if (enabledProfiles.isEmpty() && !(webCfg.isEnabled && webCfg.blockBypassApps)) {
                    FocusGuardForegroundService.stop(app)
                }
                FocusStatusWidgetProvider.requestUpdate(app)
                refreshTileState()
            } else {
                val perms = app.usageStatsProvider.checkPermissionStatus()
                val mode = quick.parsedListMode
                val packages = quick.selectedPackages
                if (!perms.canBlockReliably || (mode == AppListMode.BLOCKLIST && packages.isEmpty())) {
                    launchMainApp()
                    return@launch
                }
                val durationMs = DEFAULT_TILE_DURATION_MINUTES * 60_000L
                app.repository.startQuickBlock(durationMs, packages, mode)
                if (perms.usageAccessGranted) {
                    FocusGuardForegroundService.start(app)
                }
                val endStr = SimpleDateFormat("HH:mm", Locale.KOREA)
                    .format(Date(System.currentTimeMillis() + durationMs))
                app.notificationHelper.showQuickBlockActive(packages.size, mode, endStr)
                FocusStatusWidgetProvider.requestUpdate(app)
                refreshTileState()
            }
        }
    }

    private fun refreshTileState() {
        val app = applicationContext as? FocusBlockApp ?: return
        tileScope.launch {
            val now = System.currentTimeMillis()
            val quick = app.repository.getQuickBlockStateSnapshot()
            val isRunning = quick.isCurrentlyRunning(now)
            val remaining = if (isRunning) (quick.endTimeMillis - now).coerceAtLeast(0L) else 0L
            val tile = qsTile ?: return@launch
            tile.state = if (isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = getString(R.string.qs_tile_label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (isRunning) {
                    "집중 중 · ${FocusRuleEvaluator.formatDurationHms(remaining)}"
                } else {
                    "탭하여 ${DEFAULT_TILE_DURATION_MINUTES}분 집중"
                }
            }
            tile.updateTile()
        }
    }

    private fun launchMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    4101,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                startActivityAndCollapseLegacy(intent)
            }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun startActivityAndCollapseLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_TILE_DURATION_MINUTES = 30

        fun requestTileRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, FocusQuickTileService::class.java)
                )
            }
        }

        /**
         * On Android 13+, opens the native system dialog to add the FocusBlock Quick Settings Tile
         * directly to the user's notification shade in 1 tap.
         */
        fun requestAddTileToShade(context: Context, onResult: (String) -> Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val sbm = context.getSystemService(StatusBarManager::class.java)
                if (sbm != null) {
                    runCatching {
                        sbm.requestAddTileService(
                            ComponentName(context, FocusQuickTileService::class.java),
                            context.getString(R.string.qs_tile_label),
                            Icon.createWithResource(context, R.drawable.ic_qs_focus),
                            context.mainExecutor
                        ) { resultCode ->
                            val msg = when (resultCode) {
                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                    "상단 빠른 설정 타일에 '포커스 집중'이 추가되었습니다."
                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                    "이미 상단 빠른 설정 타일에 추가되어 있습니다."
                                else ->
                                    "빠른 설정 타일 추가가 취소되었습니다."
                            }
                            onResult(msg)
                        }
                        return
                    }
                }
            }
            onResult("상단 알림창을 두 번 내려 편집(연필) 버튼에서 '포커스 집중' 타일을 추가해 주세요.")
        }
    }
}
