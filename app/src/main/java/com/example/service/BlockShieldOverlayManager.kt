package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.setPadding

/**
 * Displays a full-screen blocking shield using [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY].
 *
 * Unlike background startActivity(), TYPE_ACCESSIBILITY_OVERLAY:
 * - Requires NO extra SYSTEM_ALERT_WINDOW permission (built into AccessibilityService).
 * - Is completely immune to Android 14/15/16 Background Activity Launch (BAL) restrictions.
 * - Covers the blocked app immediately (<50ms) on Samsung One UI and stock Android alike.
 */
class BlockShieldOverlayManager(private val serviceContext: Context) {

    private val windowManager =
        serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayView: View? = null
    private var countdownRunnable: Runnable? = null

    val isShowing: Boolean
        get() = overlayView != null

    fun show(
        appName: String,
        ruleName: String,
        detailText: String,
        remainingMillis: Long,
        enforceMindfulPause: Boolean,
        onGoHome: () -> Unit,
        onOpenFocusBlock: () -> Unit
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post {
                show(
                    appName,
                    ruleName,
                    detailText,
                    remainingMillis,
                    enforceMindfulPause,
                    onGoHome,
                    onOpenFocusBlock
                )
            }
            return
        }

        dismiss()

        val view = buildShieldView(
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

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        runCatching {
            windowManager.addView(view, params)
            overlayView = view
        }.onFailure { err ->
            Log.e(TAG, "Failed to attach TYPE_ACCESSIBILITY_OVERLAY shield", err)
        }
    }

    fun dismiss() {
        countdownRunnable?.let { mainHandler.removeCallbacks(it) }
        countdownRunnable = null
        val current = overlayView ?: return
        overlayView = null
        runCatching {
            windowManager.removeViewImmediate(current)
        }.onFailure {
            runCatching { windowManager.removeView(current) }
        }
    }

    private fun buildShieldView(
        appName: String,
        ruleName: String,
        detailText: String,
        initialRemainingMillis: Long,
        enforceMindfulPause: Boolean,
        onGoHome: () -> Unit,
        onOpenFocusBlock: () -> Unit
    ): View {
        val ctx = serviceContext
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F50B111E"))
            setPadding(dp(28))
            isClickable = true
            isFocusable = true
        }

        // Top badge
        val badge = TextView(ctx).apply {
            text = "포커스블록 보호 중"
            setTextColor(Color.parseColor("#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2934D399"))
                setStroke(dp(1), Color.parseColor("#6634D399"))
                cornerRadius = dp(999).toFloat()
            }
        }
        root.addView(badge, wrapParams(bottomMargin = dp(28)))

        // Headline
        val title = TextView(ctx).apply {
            text = "${appName} 차단됨"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        root.addView(title, wrapParams(bottomMargin = dp(10)))

        val subtitle = TextView(ctx).apply {
            text = "지금은 집중하는 시간입니다"
            setTextColor(Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, wrapParams(bottomMargin = dp(24)))

        // Info card
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6131C2E"))
                setStroke(dp(1), Color.parseColor("#29FFFFFF"))
                cornerRadius = dp(20).toFloat()
            }
        }

        val ruleView = TextView(ctx).apply {
            text = "적용 규칙 · $ruleName"
            setTextColor(Color.parseColor("#34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        card.addView(ruleView, wrapParams(bottomMargin = dp(8)))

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
        card.addView(timerView, wrapParams(bottomMargin = dp(8)))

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
                bottomMargin = dp(28)
            }
        )

        // Primary Home CTA button
        var remainingMs = initialRemainingMillis
        var pauseSeconds = if (enforceMindfulPause) 10 else 0

        val homeButton = Button(ctx).apply {
            id = ID_GO_HOME_BUTTON
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            minHeight = dp(54)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2558FF"))
                cornerRadius = dp(16).toFloat()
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
                bottomMargin = dp(12)
            }
        )

        val openAppButton = Button(ctx).apply {
            id = ID_OPEN_APP_BUTTON
            isAllCaps = false
            text = "포커스블록 열기"
            setTextColor(Color.parseColor("#E6FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minHeight = dp(48)
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), Color.parseColor("#55FFFFFF"))
                cornerRadius = dp(16).toFloat()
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

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            serviceContext.resources.displayMetrics
        ).toInt()
    }

    companion object {
        private const val TAG = "BlockShieldOverlay"
        const val ID_GO_HOME_BUTTON = 0x7F0A1001
        const val ID_OPEN_APP_BUTTON = 0x7F0A1002
    }
}
