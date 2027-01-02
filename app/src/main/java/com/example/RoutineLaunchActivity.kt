package com.example

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferencesEntity
import com.example.data.repository.InstalledAppsProvider
import com.example.service.AppRoutineScheduler
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.ui.components.AppIconView
import com.example.ui.i18n.ProvideAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.FocusBlockTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.resolveDarkTheme

/**
 * Lockscreen-capable trampoline & handoff activity for scheduled App Launch Routines.
 *
 * - Wakes the screen and shows over the lockscreen (`showWhenLocked` + `turnScreenOn`).
 * - If unlocked, launches the target app immediately and finishes.
 * - If locked, requests keyguard dismissal (immediately unlocks swipe-only lockscreens, or prompts
 *   PIN/biometric on secure lockscreens and auto-launches the target app the instant the user unlocks).
 */
class RoutineLaunchActivity : ComponentActivity() {

    private var targetPackageName by mutableStateOf("")
    private var targetAppName by mutableStateOf("")
    private var targetUrl by mutableStateOf("")
    private var routineLabel by mutableStateOf("")
    private var scheduledHour by mutableStateOf(8)
    private var scheduledMinute by mutableStateOf(0)
    private var routineId: Long = -1L
    private var hasLaunchedTarget = false
    private var statusMessage by mutableStateOf("자동 실행을 준비하고 있습니다…")
    private var userPresentReceiver: BroadcastReceiver? = null

    private val hasValidTarget: Boolean
        get() = targetUrl.isNotBlank() || targetPackageName.isNotBlank()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyWakeFlags(intent)
        enableEdgeToEdge()
        val isPreview = applyLaunchIntent(intent)

        val app = applicationContext as FocusBlockApp

        setContent {
            val prefs by app.repository.appPreferences.collectAsStateWithLifecycle(
                initialValue = AppPreferencesEntity()
            )
            val isDark = resolveDarkTheme(prefs.parsedThemeMode)
            ProvideAppLanguage(language = prefs.parsedLanguage) {
                FocusBlockTheme(
                    darkTheme = isDark,
                    colorTheme = prefs.resolvedColorTheme(isDark)
                ) {
                    RoutineLaunchOverlayScreen(
                        routineLabel = routineLabel.ifBlank { targetAppName },
                        targetPackageName = targetPackageName,
                        targetAppName = targetAppName,
                        targetUrl = targetUrl,
                        scheduledTimeText = EarphoneAlarmDecisionEngine.formatFullKoreanTime(
                            scheduledHour,
                            scheduledMinute
                        ),
                        statusMessage = statusMessage,
                        appsProvider = app.appsProvider,
                        onLaunchNow = { attemptUnlockAndLaunch() },
                        onDismiss = { finish() }
                    )
                }
            }
        }

        if (!isPreview && hasValidTarget) {
            registerUnlockListener()
            attemptUnlockAndLaunch()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyWakeFlags(intent)
        val isPreview = applyLaunchIntent(intent)
        if (!isPreview && hasValidTarget) {
            registerUnlockListener()
            attemptUnlockAndLaunch()
        }
    }

    private fun applyWakeFlags(sourceIntent: Intent?) {
        val wakeWhenLocked = sourceIntent?.getBooleanExtra(EXTRA_WAKE_WHEN_LOCKED, true) ?: true
        if (wakeWhenLocked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun applyLaunchIntent(sourceIntent: Intent?): Boolean {
        hasLaunchedTarget = false
        statusMessage = "자동 실행을 준비하고 있습니다…"
        routineId = sourceIntent?.getLongExtra(EXTRA_ROUTINE_ID, -1L) ?: -1L
        routineLabel = sourceIntent?.getStringExtra(EXTRA_ROUTINE_LABEL).orEmpty()
        targetPackageName = sourceIntent?.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty().trim()
        targetUrl = sourceIntent?.getStringExtra(EXTRA_TARGET_URL).orEmpty().trim()
        targetAppName = sourceIntent?.getStringExtra(EXTRA_TARGET_APP_NAME).orEmpty().ifBlank {
            if (targetUrl.isNotBlank()) {
                AppRoutineScheduler.extractDisplayHost(targetUrl)
            } else {
                targetPackageName
            }
        }
        scheduledHour = sourceIntent?.getIntExtra(EXTRA_HOUR, 8) ?: 8
        scheduledMinute = sourceIntent?.getIntExtra(EXTRA_MINUTE, 0) ?: 0
        val isPreview = sourceIntent?.getBooleanExtra(EXTRA_PREVIEW_MODE, false) ?: false

        if (routineId > 0L) {
            AppRoutineScheduler.cancelRoutineNotification(this, routineId)
        }
        return isPreview
    }

    private fun registerUnlockListener() {
        if (userPresentReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_USER_PRESENT && !hasLaunchedTarget) {
                    launchTargetAppAndFinish()
                }
            }
        }
        userPresentReceiver = receiver
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
    }

    private fun attemptUnlockAndLaunch() {
        if (hasLaunchedTarget || !hasValidTarget) return
        val km = getSystemService(KeyguardManager::class.java)
        val isLocked = km?.isKeyguardLocked == true

        if (!isLocked) {
            launchTargetAppAndFinish()
            return
        }

        val targetDesc = if (targetUrl.isNotBlank()) "'$targetAppName' 링크" else "'$targetAppName' 앱"
        statusMessage = "잠금을 해제하면 ${targetDesc}이(가) 바로 실행됩니다."
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && km != null) {
            runCatching {
                km.requestDismissKeyguard(
                    this,
                    object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            runOnUiThread { launchTargetAppAndFinish() }
                        }

                        override fun onDismissCancelled() {
                            runOnUiThread {
                                statusMessage = "잠금 해제가 취소되었습니다. 아래 버튼을 눌러 '$targetAppName'을(를) 실행하세요."
                            }
                        }

                        override fun onDismissError() {
                            runOnUiThread {
                                statusMessage = "잠금을 해제한 뒤 아래 '지금 실행' 버튼을 눌러 주세요."
                            }
                        }
                    }
                )
            }
        }
    }

    private fun launchTargetAppAndFinish() {
        if (hasLaunchedTarget || !hasValidTarget) return

        val launchIntent: Intent? = if (targetUrl.isNotBlank()) {
            val safeUrl = AppRoutineScheduler.normalizeRoutineUrl(targetUrl)
            if (safeUrl == null) {
                statusMessage = "유효하지 않은 링크 주소입니다."
                return
            }
            Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
        } else {
            packageManager.getLaunchIntentForPackage(targetPackageName)?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
            }
        }

        if (launchIntent == null) {
            statusMessage = "'${targetAppName}' 앱을 기기에서 찾을 수 없습니다."
            return
        }
        val started = runCatching {
            startActivity(launchIntent)
        }.isSuccess
        if (started) {
            hasLaunchedTarget = true
            finish()
        } else {
            statusMessage = if (targetUrl.isNotBlank()) {
                "링크를 열 수 있는 브라우저를 찾지 못했습니다. 아래 버튼을 다시 눌러 주세요."
            } else {
                "앱 실행에 실패했습니다. 아래 버튼을 다시 눌러 주세요."
            }
        }
    }

    override fun onDestroy() {
        userPresentReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        userPresentReceiver = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ROUTINE_ID = "extra_routine_id"
        const val EXTRA_ROUTINE_LABEL = "extra_routine_label"
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_TARGET_APP_NAME = "extra_target_app_name"
        const val EXTRA_TARGET_URL = "extra_target_url"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_WAKE_WHEN_LOCKED = "extra_wake_when_locked"
        const val EXTRA_PREVIEW_MODE = "extra_preview_mode"
    }
}

@Composable
private fun RoutineLaunchOverlayScreen(
    routineLabel: String,
    targetPackageName: String,
    targetAppName: String,
    targetUrl: String,
    scheduledTimeText: String,
    statusMessage: String,
    appsProvider: InstalledAppsProvider,
    onLaunchNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val chrome = LocalFocusChromePalette.current
    val isLinkRoutine = targetUrl.isNotBlank()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        chrome.heroGradientStart,
                        chrome.heroGradientEnd
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isLinkRoutine) {
                            tr("링크 자동 실행 · $scheduledTimeText", "Link Routine · $scheduledTimeText")
                        } else {
                            tr("앱 자동 실행 · $scheduledTimeText", "App Routine · $scheduledTimeText")
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isLinkRoutine) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(46.dp)
                    )
                } else {
                    AppIconView(
                        packageName = targetPackageName,
                        appName = targetAppName,
                        appsProvider = appsProvider,
                        size = 62.dp
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = routineLabel,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isLinkRoutine) targetUrl else targetAppName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Surface(
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onLaunchNow,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("routine_launch_now_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr("${targetAppName} 지금 실행", "Open $targetAppName"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("routine_launch_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr("닫기", "Close"),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
