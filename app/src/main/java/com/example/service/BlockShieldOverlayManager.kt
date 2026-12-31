package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.setPadding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Displays a full-screen blocking shield overlay using the strongest available window type:
 * 1. TYPE_APPLICATION_OVERLAY when SYSTEM_ALERT_WINDOW is granted (works from Foreground Service
 *    AND AccessibilityService, completely immune to Android 14-16 BAL restrictions).
 * 2. TYPE_ACCESSIBILITY_OVERLAY when invoked with an active AccessibilityService context.
 *
 * Always obtains WindowManager lazily at show() time so the window token is valid after
 * AccessibilityService.onServiceConnected().
 */
class BlockShieldOverlayManager(private val appContext: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayView: View? = null
    private var attachedWindowManager: WindowManager? = null
    private var countdownRunnable: Runnable? = null

    private val _lastErrorFlow = MutableStateFlow<String?>(null)
    val lastErrorFlow: StateFlow<String?> = _lastErrorFlow.asStateFlow()

    val isShowing: Boolean
        get() = overlayView != null

    fun show(
        appName: String,
        ruleName: String,
        detailText: String,
        remainingMillis: Long,
        enforceMindfulPause: Boolean,
        accessibilityContext: AccessibilityService? = null,
        onGoHome: () -> Unit,
        onOpenFocusBlock: () -> Unit
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post {
                show(
                    appName = appName,
                    ruleName = ruleName,
                    detailText = detailText,
                    remainingMillis = remainingMillis,
                    enforceMindfulPause = enforceMindfulPause,
                    accessibilityContext = accessibilityContext,
                    onGoHome = onGoHome,
                    onOpenFocusBlock = onOpenFocusBlock
                )
            }
            return true
        }

        dismiss()

        val canDrawAppOverlay = runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false)

        val appOverlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Build ordered attempts: prefer app overlay if granted (most reliable on One UI),
        // fall back to TYPE_ACCESSIBILITY_OVERLAY when an AccessibilityService context is available.
        val attempts = buildList {
            if (canDrawAppOverlay) {
                add(appContext to appOverlayType)
            }
            if (accessibilityContext != null) {
                add(accessibilityContext to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            }
            if (!canDrawAppOverlay && accessibilityContext == null) {
                // Best-effort attempt (also exercised in Robolectric where canDrawOverlays may default false)
                add(appContext to appOverlayType)
            }
        }

        var lastException: Throwable? = null
        for ((ctx, windowType) in attempts) {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: continue
            val view = buildShieldView(
                ctx = ctx,
                appName = appName,
                ruleName = ruleName,
                detailText = detailText,
                initialRemainingMillis = remainingMillis,
                enforceMindfulPause = enforceMindfulPause,
                onGoHome = {
                    dismiss()
                    onGoHome()
                },
                onOpenFocusBlock = {
                    dismiss()
                    onOpenFocusBlock()
                }
            )
            val params = buildLayoutParams(windowType)
            val added = runCatching {
                wm.addView(view, params)
                overlayView = view
                attachedWindowManager = wm
                _lastErrorFlow.value = null
            }
            if (added.isSuccess) {
                Log.i(TAG, "Attached blocking overlay (type=$windowType) for $appName")
                return true
            } else {
                lastException = added.exceptionOrNull()
                Log.w(TAG, "Overlay attach failed for type=$windowType: ${lastException?.message}")
            }
        }

        _lastErrorFlow.value = lastException?.message ?: "오버레이 표시 권한이 필요합니다"
        return false
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        countdownRunnable?.let { mainHandler.removeCallbacks(it) }
        countdownRunnable = null
        val current = overlayView ?: return
        val wm = attachedWindowManager
            ?: (appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
        overlayView = null
        attachedWindowManager = null
        if (wm != null) {
            runCatching {
                wm.removeViewImmediate(current)
            }.onFailure {
                runCatching { wm.removeView(current) }
            }
        }
    }

    private fun buildLayoutParams(windowType: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun buildShieldView(
        ctx: Context,
        appName: String,
        ruleName: String,
        detailText: String,
        initialRemainingMillis: Long,
        enforceMindfulPause: Boolean,
        onGoHome: () -> Unit,
        onOpenFocusBlock: () -> Unit
    ): View {
        val root = object : LinearLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    if (!enforceMindfulPause) {
                        onGoHome()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F50B111E"))
            setPadding(dp(ctx, 28))
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
        }

        // Top badge
        val badge = TextView(ctx).apply {
            text = "포커스블록 보호 중"
            setTextColor(Color.parseColor("#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2934D399"))
                setStroke(dp(ctx, 1), Color.parseColor("#6634D399"))
                cornerRadius = dp(ctx, 999).toFloat()
            }
        }
        root.addView(badge, wrapParams(bottomMargin = dp(ctx, 28)))

        // Headline
        val title = TextView(ctx).apply {
            text = "${appName} 차단됨"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        root.addView(title, wrapParams(bottomMargin = dp(ctx, 10)))

        val subtitle = TextView(ctx).apply {
            text = "지금은 집중하는 시간입니다"
            setTextColor(Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, wrapParams(bottomMargin = dp(ctx, 24)))

        // Info card
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(ctx, 22))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6131C2E"))
                setStroke(dp(ctx, 1), Color.parseColor("#29FFFFFF"))
                cornerRadius = dp(ctx, 20).toFloat()
            }
        }

        val ruleView = TextView(ctx).apply {
            text = "적용 규칙 · $ruleName"
            setTextColor(Color.parseColor("#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        card.addView(ruleView, wrapParams(bottomMargin = dp(ctx, 8)))

        val timerView = TextView(ctx).apply {
            text = if (initialRemainingMillis > 0L) {
                FocusRuleEvaluator.formatDurationHms(initialRemainingMillis)
            } else {
                ""
            }
            visibility = if (initialRemainingMillis > 0L) View.VISIBLE else View.GONE
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        card.addView(timerView, wrapParams(bottomMargin = dp(ctx, 8)))

        val detailView = TextView(ctx).apply {
            text = detailText
            setTextColor(Color.parseColor("#BFFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
        }
        card.addView(detailView, wrapParams())

        root.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(ctx, 28)
            }
        )

        var remainingMs = initialRemainingMillis
        var pauseSeconds = if (enforceMindfulPause) 10 else 0

        val homeButton = Button(ctx).apply {
            id = ID_GO_HOME_BUTTON
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            minHeight = dp(ctx, 54)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2558FF"))
                cornerRadius = dp(ctx, 16).toFloat()
            }
            isEnabled = pauseSeconds == 0
            text = if (pauseSeconds > 0) "심호흡 대기 중 (${pauseSeconds}초)" else "홈 화면으로 돌아가기"
            setOnClickListener { onGoHome() }
        }
        root.addView(
            homeButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(ctx, 12)
            }
        )

        val openAppButton = Button(ctx).apply {
            id = ID_OPEN_APP_BUTTON
            isAllCaps = false
            text = "포커스블록 열기"
            setTextColor(Color.parseColor("#E6FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minHeight = dp(ctx, 48)
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(ctx, 1), Color.parseColor("#55FFFFFF"))
                cornerRadius = dp(ctx, 16).toFloat()
            }
            setOnClickListener { onOpenFocusBlock() }
        }
        root.addView(
            openAppButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        if (remainingMs > 0L || pauseSeconds > 0) {
            val ticker = object : Runnable {
                override fun run() {
                    if (overlayView == null) return
                    if (remainingMs > 0L) {
                        remainingMs = (remainingMs - 1000L).coerceAtLeast(0L)
                        timerView.text = FocusRuleEvaluator.formatDurationHms(remainingMs)
                    }
                    if (pauseSeconds > 0) {
                        pauseSeconds -= 1
                        if (pauseSeconds == 0) {
                            homeButton.isEnabled = true
                            homeButton.text = "홈 화면으로 돌아가기"
                        } else {
                            homeButton.text = "심호흡 대기 중 (${pauseSeconds}초)"
                        }
                    }
                    if (remainingMs > 0L || pauseSeconds > 0) {
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
            }
            countdownRunnable = ticker
            mainHandler.postDelayed(ticker, 1000L)
        }

        return root
    }

    private fun wrapParams(bottomMargin: Int = 0): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            this.bottomMargin = bottomMargin
        }
    }

    private fun dp(ctx: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics
        ).toInt()
    }

    companion object {
        private const val TAG = "BlockShieldOverlay"
        const val ID_GO_HOME_BUTTON = 0x7F0A1001
        const val ID_OPEN_APP_BUTTON = 0x7F0A1002
    }
}
