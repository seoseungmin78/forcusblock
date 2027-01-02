package com.example

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferencesEntity
import com.example.service.ActiveRingingAlarmState
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.service.EarphoneAlarmRingingService
import com.example.ui.i18n.ProvideAppLanguage
import com.example.ui.theme.FocusBlockTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.theme.StrictAmberLight

/**
 * Full-screen lock-screen Alarm UI with dismiss & snooze actions and live earphone routing badge.
 */
class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        enableEdgeToEdge()
        val app = applicationContext as FocusBlockApp

        setContent {
            val prefs by app.repository.appPreferences.collectAsStateWithLifecycle(
                initialValue = AppPreferencesEntity()
            )
            ProvideAppLanguage(language = prefs.parsedLanguage) {
                FocusBlockTheme(
                    darkTheme = true,
                    colorTheme = prefs.parsedColorTheme
                ) {
                val activeState by EarphoneAlarmRingingService.activeAlarmStateFlow.collectAsStateWithLifecycle()

                // Auto-close if dismissed from notification bar
                LaunchedEffect(activeState) {
                    if (activeState == null && !isFinishing) {
                        // Only auto-close after service clears an active alarm; keep open if previewed standalone
                        val isPreview = intent?.getBooleanExtra(EXTRA_PREVIEW_MODE, false) ?: false
                        if (!isPreview) {
                            finish()
                        }
                    }
                }

                val displayState = activeState ?: ActiveRingingAlarmState(
                    alarmId = -1L,
                    label = "이어폰 알람 미리보기",
                    hour = 7,
                    minute = 30,
                    soundTitle = "기본 알람음",
                    snoozeMinutes = 5,
                    isSoundPlaying = true,
                    isVibrating = true,
                    statusBadgeText = "이어폰으로 단독 재생 중"
                )

                AlarmRingingScreen(
                    state = displayState,
                    onDismiss = {
                        EarphoneAlarmRingingService.dismiss(this)
                        finish()
                    },
                    onSnooze = {
                        if (displayState.isTimer) {
                            EarphoneAlarmRingingService.extendTimerOneMinute(this)
                        } else if (displayState.alarmId > 0L && displayState.snoozeMinutes > 0) {
                            EarphoneAlarmRingingService.snooze(
                                context = this,
                                alarmId = displayState.alarmId,
                                snoozeMinutes = displayState.snoozeMinutes
                            )
                        } else {
                            EarphoneAlarmRingingService.dismiss(this)
                        }
                        finish()
                    }
                )
                }
            }
        }
    }

    companion object {
        const val EXTRA_PREVIEW_MODE = "extra_preview_mode"
    }
}

@Composable
private fun AlarmRingingScreen(
    state: ActiveRingingAlarmState,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val accent = if (state.isSoundPlaying) MintAccent else StrictAmberLight
    val chrome = LocalFocusChromePalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        chrome.heroGradientStart,
                        MaterialTheme.colorScheme.background,
                        chrome.heroGradientEnd
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Output Status Pill
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    width = 1.dp,
                    color = accent.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (state.isSoundPlaying) Icons.Rounded.Headphones else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = state.statusBadgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Center Clock & Pulsing Emblem
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f))
                        .border(2.dp, accent.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isTimer) Icons.Rounded.Timer else Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(46.dp)
                    )
                }

                Text(
                    text = if (state.isTimer) {
                        state.timerSummaryText.ifBlank { "타이머 종료" }
                    } else {
                        EarphoneAlarmDecisionEngine.formatAmPm(state.hour)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (state.isTimer) {
                        "00:00"
                    } else {
                        EarphoneAlarmDecisionEngine.formatTime12Digits(state.hour, state.minute)
                    },
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 68.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = state.label,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = state.soundTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // Bottom Dismiss & Snooze Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintAccent,
                        contentColor = Color(0xFF061533)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("alarm_ringing_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AlarmOff,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isTimer) "타이머 끄기" else "알람 끄기",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isTimer || state.snoozeMinutes > 0) {
                    OutlinedButton(
                        onClick = onSnooze,
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("alarm_ringing_snooze_button")
                    ) {
                        Icon(
                            imageVector = if (state.isTimer) Icons.Rounded.Timer else Icons.Rounded.Snooze,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isTimer) "+1분 추가 연장" else "${state.snoozeMinutes}분 뒤 다시 울림",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
