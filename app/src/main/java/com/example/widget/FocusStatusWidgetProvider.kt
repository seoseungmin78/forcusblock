package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import com.example.FocusBlockApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppListMode
import com.example.service.FocusRuleEvaluator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Android Home Screen Widget displaying the user's monitored apps.
 * When blocking is active, blocked app icons are rendered with a Power-Saving-style
 * desaturated dark tint and a crisp lock badge overlay so status is unmistakable on Home.
 */
class FocusStatusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateAllWidgetsInternal(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val ICON_SLOT_IDS = intArrayOf(
            R.id.widget_icon_0,
            R.id.widget_icon_1,
            R.id.widget_icon_2,
            R.id.widget_icon_3,
            R.id.widget_icon_4
        )

        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, FocusStatusWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching {
                    updateAllWidgetsInternal(context, manager, ids)
                }
            }
        }

        private suspend fun updateAllWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? FocusBlockApp ?: return
            val now = System.currentTimeMillis()
            val quick = app.repository.getQuickBlockStateSnapshot()
            val profiles = app.repository.getEnabledProfiles()
            val webConfig = app.repository.getWebsiteGuardConfigSnapshot()
            val enabledWebsites = app.repository.getEnabledBlockedWebsites()

            val quickRunning = quick.isCurrentlyRunning(now)
            val activeProfiles = profiles.filter { FocusRuleEvaluator.isProfileCurrentlyActive(it, now) }

            val candidatePackages = linkedSetOf<String>()
            if (quick.parsedListMode == AppListMode.BLOCKLIST) {
                candidatePackages.addAll(quick.selectedPackages)
            }
            for (p in profiles) {
                if (p.parsedListMode == AppListMode.BLOCKLIST) {
                    candidatePackages.addAll(p.packageSet)
                }
            }

            val activelyBlockedPackages = mutableSetOf<String>()
            if (quickRunning && quick.parsedListMode == AppListMode.BLOCKLIST) {
                activelyBlockedPackages.addAll(quick.selectedPackages)
            }
            for (p in activeProfiles) {
                if (p.parsedListMode == AppListMode.BLOCKLIST) {
                    activelyBlockedPackages.addAll(p.packageSet)
                }
            }

            val isAnyActive = quickRunning || activeProfiles.isNotEmpty() || (webConfig.isEnabled && enabledWebsites.isNotEmpty())
            val statusBadge = when {
                quickRunning -> "차단 중 · ${FocusRuleEvaluator.formatDurationHms((quick.endTimeMillis - now).coerceAtLeast(0L))}"
                activeProfiles.isNotEmpty() -> "일정 차단 중 (${activeProfiles.size})"
                webConfig.isEnabled && enabledWebsites.isNotEmpty() -> "웹 차단 중 (${enabledWebsites.size})"
                else -> "대기 중"
            }

            val subtitleText = when {
                activelyBlockedPackages.isNotEmpty() ->
                    "차단 중인 앱 ${activelyBlockedPackages.size}개가 어둡게 잠겨 있습니다"
                webConfig.isEnabled && enabledWebsites.isNotEmpty() ->
                    "웹사이트 ${enabledWebsites.size}개 우회 차단 보호 중"
                else -> "탭하여 집중 차단을 시작하세요"
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                40,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val displayPackages = candidatePackages.take(ICON_SLOT_IDS.size)

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_focus_status)
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                views.setTextViewText(R.id.widget_status_badge, statusBadge)
                views.setTextColor(
                    R.id.widget_status_badge,
                    if (isAnyActive) Color.parseColor("#FFFBBF24") else Color.parseColor("#FF34D399")
                )
                views.setTextViewText(R.id.widget_subtitle, subtitleText)

                if (displayPackages.isEmpty()) {
                    views.setViewVisibility(R.id.widget_empty_hint, View.VISIBLE)
                    for (slotId in ICON_SLOT_IDS) {
                        views.setViewVisibility(slotId, View.GONE)
                    }
                } else {
                    views.setViewVisibility(R.id.widget_empty_hint, View.GONE)
                    for (index in ICON_SLOT_IDS.indices) {
                        val slotId = ICON_SLOT_IDS[index]
                        if (index < displayPackages.size) {
                            val pkg = displayPackages[index]
                            val isBlocked = pkg in activelyBlockedPackages
                            val bmp = renderStyledAppIconBitmap(app, pkg, isBlocked)
                            views.setViewVisibility(slotId, View.VISIBLE)
                            views.setImageViewBitmap(slotId, bmp)
                        } else {
                            views.setViewVisibility(slotId, View.GONE)
                        }
                    }
                }

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        internal fun renderStyledAppIconBitmap(
            app: FocusBlockApp,
            pkg: String,
            isBlocked: Boolean
        ): Bitmap {
            val sizePx = 112
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)

            val rawDrawable = app.appsProvider.getAppIcon(pkg)
            val iconBitmap = if (rawDrawable != null) {
                runCatching { rawDrawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888) }.getOrNull()
            } else {
                null
            }

            if (iconBitmap != null) {
                val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                if (isBlocked) {
                    val matrix = ColorMatrix().apply { setSaturation(0.14f) }
                    iconPaint.colorFilter = ColorMatrixColorFilter(matrix)
                    iconPaint.alpha = 148
                }
                canvas.drawBitmap(iconBitmap, 0f, 0f, iconPaint)
            } else {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isBlocked) Color.parseColor("#FF252D3F") else Color.parseColor("#FF2558FF")
                }
                canvas.drawRoundRect(RectF(4f, 4f, sizePx - 4f, sizePx - 4f), 26f, 26f, bgPaint)
            }

            if (isBlocked) {
                // Dark veil matching One UI Power Saving icon dimming
                val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#4D000000")
                }
                canvas.drawRoundRect(RectF(2f, 2f, sizePx - 2f, sizePx - 2f), 26f, 26f, veilPaint)

                // Crisp amber-rimmed lock badge in bottom-right corner
                val cx = sizePx * 0.77f
                val cy = sizePx * 0.77f
                val radius = sizePx * 0.20f

                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF0E1628")
                }
                val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3.5f
                    color = Color.parseColor("#FFF59E0B")
                }
                canvas.drawCircle(cx, cy, radius, badgeBg)
                canvas.drawCircle(cx, cy, radius, badgeBorder)

                // Minimal geometric padlock glyph
                val lockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FFFBBF24")
                }
                val shacklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3.2f
                    color = Color.parseColor("#FFFBBF24")
                }
                canvas.drawArc(
                    RectF(cx - 7f, cy - 13f, cx + 7f, cy - 1f),
                    180f,
                    180f,
                    false,
                    shacklePaint
                )
                canvas.drawRoundRect(
                    RectF(cx - 9.5f, cy - 4f, cx + 9.5f, cy + 10f),
                    3.5f,
                    3.5f,
                    lockPaint
                )
            }

            return out
        }
    }
}
