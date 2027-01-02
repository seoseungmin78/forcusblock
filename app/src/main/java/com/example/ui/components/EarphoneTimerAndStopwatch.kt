package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AlarmVibrationPattern
import com.example.data.local.EarphoneTimerStateEntity
import com.example.service.EarphoneAlarmPreviewPlayer
import com.example.service.FocusRuleEvaluator
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.theme.StrictAmberLight
import com.example.ui.viewmodel.FocusUiState
import com.example.ui.viewmodel.StopwatchUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class TimerPreset(
    val label: String,
    val hours: Int,
    val minutes: Int,
    val seconds: Int
)

private val TIMER_PRESETS = listOf(
    TimerPreset("3분", 0, 3, 0),
    TimerPreset("5분", 0, 5, 0),
    TimerPreset("10분", 0, 10, 0),
    TimerPreset("15분 · 낮잠", 0, 15, 0),
    TimerPreset("25분 · 집중", 0, 25, 0),
    TimerPreset("30분", 0, 30, 0),
    TimerPreset("45분", 0, 45, 0),
    TimerPreset("1시간", 1, 0, 0)
)

/**
 * Earphone-safe Countdown Timer tab content with presets, H/M/S steppers, live arc gauge,
 * +1/+5/+10m quick add, pause/resume, and full earphone/silent/vibration routing controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EarphoneTimerSection(
    uiState: FocusUiState,
    onStartTimer: (durationMillis: Long, label: String) -> Unit,
    onPauseTimer: () -> Unit,
    onResumeTimer: () -> Unit,
    onAddTimerTime: (extraMillis: Long) -> Unit,
    onResetTimer: () -> Unit,
    onUpdateTimerPrefs: (EarphoneTimerStateEntity) -> Unit,
    onTestRingTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewPlayer = remember(context) { EarphoneAlarmPreviewPlayer(context) }
    DisposableEffect(Unit) {
        onDispose { previewPlayer.stopAll() }
    }

    val timer = uiState.earphoneTimer
    val isActiveOrPaused = timer.isActiveOrPaused
    val isRunningFlag = timer.isRunning && !timer.isPaused && timer.endTimeMillis > 0L

    // High-frequency local countdown ticker (100ms) while timer is running so both digits and arc gauge
    // smoothly shrink in real time from the exact moment "타이머 시작" is pressed.
    var liveNowMillis by remember(timer.endTimeMillis, isRunningFlag) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(isRunningFlag, timer.endTimeMillis) {
        if (isRunningFlag) {
            while (true) {
                val currentNow = System.currentTimeMillis()
                liveNowMillis = currentNow
                if (currentNow >= timer.endTimeMillis) break
                delay(100L)
            }
        }
    }

    val effectiveNowMillis = if (isRunningFlag) liveNowMillis else uiState.nowMillis
    val isRunning = timer.isCurrentlyRunning(effectiveNowMillis)

    val initialSecTotal = (timer.totalDurationMillis / 1000L).coerceIn(60L, 359_999L).toInt()
    var pickedHours by rememberSaveable { mutableIntStateOf(initialSecTotal / 3600) }
    var pickedMinutes by rememberSaveable { mutableIntStateOf((initialSecTotal % 3600) / 60) }
    var pickedSeconds by rememberSaveable { mutableIntStateOf(initialSecTotal % 60) }
    var timerLabel by rememberSaveable { mutableStateOf(timer.label) }
    var sliderVolume by remember(timer.volumePercent) { mutableIntStateOf(timer.volumePercent) }

    val configuredMillis = ((pickedHours * 3600L) + (pickedMinutes * 60L) + pickedSeconds) * 1000L

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val chrome = LocalFocusChromePalette.current
        // Hero Timer Card
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = chrome.heroContainer),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("earphone_timer_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                chrome.heroGradientStart,
                                chrome.heroGradientEnd
                            )
                        )
                    )
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isActiveOrPaused) {
                    val remainingMs = timer.remainingMillis(effectiveNowMillis)
                    val progress = timer.progress(effectiveNowMillis)
                    val finishTimeStr = remember(timer.endTimeMillis, isRunning) {
                        if (isRunning && timer.endTimeMillis > 0L) {
                            SimpleDateFormat("a h:mm", Locale.KOREA).format(Date(timer.endTimeMillis))
                        } else null
                    }

                    if (timer.label.isNotBlank()) {
                        Surface(
                            color = Color.White.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = timer.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    CountdownArcGauge(
                        progress = progress,
                        accentStart = if (isRunning) MintAccent else StrictAmberLight,
                        accentEnd = if (isRunning) MaterialTheme.colorScheme.primary else StrictAmberLight,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        size = 204.dp,
                        strokeWidth = 12.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = FocusRuleEvaluator.formatDurationHms(remainingMs),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 36.sp
                                ),
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isRunning && finishTimeStr != null) {
                                    "$finishTimeStr 종료 예정"
                                } else {
                                    "일시정지됨"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRunning) MintAccent else StrictAmberLight
                            )
                        }
                    }

                    // Quick +1m / +5m / +10m time extension chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1 to "+1분", 5 to "+5분", 10 to "+10분").forEach { (mins, text) ->
                            OutlinedButton(
                                onClick = { onAddTimerTime(mins * 60_000L) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    Color.White.copy(alpha = 0.22f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("earphone_timer_add_${mins}m")
                            ) {
                                Text(text = text, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Primary Pause/Resume + Reset row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetTimer,
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("earphone_timer_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("초기화", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = { if (isRunning) onPauseTimer() else onResumeTimer() },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRunning) StrictAmberLight else MintAccent,
                                contentColor = Color(0xFF061533)
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(52.dp)
                                .testTag("earphone_timer_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRunning) "일시정지" else "다시 시작",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    // Idle Timer Picker (Samsung Clock-style H : M : S wheel + tap-for-keypad)
                    DurationWheelTimePicker(
                        hours = pickedHours,
                        minutes = pickedMinutes,
                        seconds = pickedSeconds,
                        maxHours = 99,
                        showSeconds = true,
                        darkHeroStyle = true,
                        onDurationChange = { h, m, s ->
                            pickedHours = h
                            pickedMinutes = m
                            pickedSeconds = s
                        },
                        testTagPrefix = "earphone_timer_wheel"
                    )

                    // Quick Preset Chips
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TIMER_PRESETS.forEach { preset ->
                            val selected = pickedHours == preset.hours &&
                                pickedMinutes == preset.minutes &&
                                pickedSeconds == preset.seconds
                            Surface(
                                color = if (selected) MintAccent.copy(alpha = 0.22f)
                                else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) MintAccent else Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("timer_preset_${preset.label}"),
                                onClick = {
                                    pickedHours = preset.hours
                                    pickedMinutes = preset.minutes
                                    pickedSeconds = preset.seconds
                                }
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MintAccent else Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Start + Test Ring Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onStartTimer(configuredMillis, timerLabel) },
                            enabled = configuredMillis >= 1_000L,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MintAccent,
                                contentColor = Color(0xFF061533)
                            ),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(54.dp)
                                .testTag("earphone_timer_start_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "타이머 시작",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onTestRingTimer,
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("earphone_timer_test_button")
                        ) {
                            Text("미리 울림", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Optional Timer Label Card (when idle)
        if (!isActiveOrPaused) {
            OutlinedTextField(
                value = timerLabel,
                onValueChange = { timerLabel = it },
                label = { Text("타이머 메모 (선택)") },
                placeholder = { Text("예: 파워 낮잠, 도서관 휴식, 스트레칭") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("earphone_timer_label_input")
            )
        }

        // Earphone Timer Output & Vibration Preferences Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "이어폰 타이머 소리 · 진동 설정",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                TimerSettingSwitchRow(
                    title = "이어폰 연결 시에만 소리 울림",
                    subtitle = "이어폰 연결 시 무음·진동 모드 상관없이 이어폰으로만 울립니다",
                    checked = timer.earphoneOnly,
                    testTag = "timer_earphone_only_switch",
                    onCheckedChange = { onUpdateTimerPrefs(timer.copy(earphoneOnly = it)) }
                )

                if (!timer.earphoneOnly) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    TimerSettingSwitchRow(
                        title = "무음 · 진동 모드에서도 스피커 소리 울림",
                        subtitle = "이어폰 미연결 시 무음·진동 모드에서도 스피커로 울립니다",
                        checked = timer.ringInSilentOrVibrate,
                        testTag = "timer_silent_mode_switch",
                        onCheckedChange = { onUpdateTimerPrefs(timer.copy(ringInSilentOrVibrate = it)) }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                TimerSettingSwitchRow(
                    title = "소리 차단 시 진동으로 알림",
                    subtitle = "이어폰 미연결이나 무음으로 스피커 소리가 안 날 때 진동으로 알립니다",
                    checked = timer.vibrateWhenSoundSuppressed,
                    testTag = "timer_vibrate_fallback_switch",
                    onCheckedChange = { onUpdateTimerPrefs(timer.copy(vibrateWhenSoundSuppressed = it)) }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Volume Slider (instant short sound preview on release / tap)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "타이머 음량",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "${sliderVolume}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = sliderVolume.toFloat(),
                        onValueChange = { value ->
                            sliderVolume = ((value / 5f).roundToInt() * 5).coerceIn(0, 100)
                        },
                        onValueChangeFinished = {
                            onUpdateTimerPrefs(timer.copy(volumePercent = sliderVolume))
                            if (sliderVolume > 0) {
                                previewPlayer.playSoundPreview(
                                    soundUriString = "",
                                    volumePercent = sliderVolume,
                                    earphoneOnly = timer.earphoneOnly,
                                    autoStopAfterMillis = 1800L
                                )
                            } else {
                                previewPlayer.stopSoundPreview()
                            }
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.testTag("timer_volume_slider")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                val activePattern = AlarmVibrationPattern.fromStored(timer.vibrationPattern)
                TimerSettingSwitchRow(
                    title = "진동 사용",
                    subtitle = "타이머 종료 시 선택한 진동 패턴으로 함께 알립니다",
                    checked = timer.vibrationEnabled,
                    testTag = "timer_vibration_switch",
                    onCheckedChange = { enabled ->
                        onUpdateTimerPrefs(timer.copy(vibrationEnabled = enabled))
                        if (enabled) {
                            previewPlayer.previewVibration(activePattern, intensityLevel = 3)
                        } else {
                            previewPlayer.stopVibrationPreview()
                        }
                    }
                )

                if (timer.vibrationEnabled) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlarmVibrationPattern.entries.forEach { pattern ->
                            FilterChip(
                                selected = activePattern == pattern,
                                onClick = {
                                    onUpdateTimerPrefs(timer.copy(vibrationPattern = pattern.name))
                                    previewPlayer.previewVibration(pattern, intensityLevel = 3)
                                },
                                label = { Text(pattern.displayName) },
                                leadingIcon = if (activePattern == pattern) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Vibration,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("timer_vib_pattern_${pattern.name}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerSettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

/**
 * Stopwatch tab with lap split tracking and fastest/slowest lap badges.
 */
@Composable
fun EarphoneStopwatchSection(
    stopwatch: StopwatchUiState,
    onToggleStopwatch: () -> Unit,
    onRecordLap: () -> Unit,
    onResetStopwatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fastestLapNum = remember(stopwatch.laps) {
        if (stopwatch.laps.size >= 2) stopwatch.laps.minByOrNull { it.splitMillis }?.lapNumber else null
    }
    val slowestLapNum = remember(stopwatch.laps) {
        if (stopwatch.laps.size >= 2) stopwatch.laps.maxByOrNull { it.splitMillis }?.lapNumber else null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val chrome = LocalFocusChromePalette.current
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = chrome.heroContainer),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("earphone_stopwatch_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                chrome.heroGradientStart,
                                chrome.heroGradientEnd
                            )
                        )
                    )
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = formatStopwatchMillis(stopwatch.elapsedMillis),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 48.sp
                    ),
                    color = Color.White
                )

                val currentLapElapsed = if (stopwatch.laps.isNotEmpty()) {
                    (stopwatch.elapsedMillis - stopwatch.laps.first().totalMillis).coerceAtLeast(0L)
                } else {
                    stopwatch.elapsedMillis
                }
                Text(
                    text = if (stopwatch.laps.isNotEmpty()) {
                        "현재 구간: ${formatStopwatchMillis(currentLapElapsed)}"
                    } else {
                        "공부 · 운동 구간 시간을 정확하게 기록하세요"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = if (stopwatch.laps.isNotEmpty()) JetBrainsMonoFamily else MaterialTheme.typography.labelLarge.fontFamily
                    ),
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (stopwatch.isRunning) onRecordLap() else onResetStopwatch()
                        },
                        enabled = stopwatch.isRunning || stopwatch.elapsedMillis > 0L,
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("stopwatch_lap_or_reset_button")
                    ) {
                        Icon(
                            imageVector = if (stopwatch.isRunning) Icons.Rounded.Flag else Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (stopwatch.isRunning) "랩 기록" else "초기화",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = onToggleStopwatch,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (stopwatch.isRunning) StrictAmberLight else MintAccent,
                            contentColor = Color(0xFF061533)
                        ),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(52.dp)
                            .testTag("stopwatch_start_pause_button")
                    ) {
                        Icon(
                            imageVector = if (stopwatch.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                stopwatch.isRunning -> "일시정지"
                                stopwatch.elapsedMillis > 0L -> "계속"
                                else -> "시작"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (stopwatch.laps.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "랩 기록 (${stopwatch.laps.size}회)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "구간 / 누적",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    stopwatch.laps.forEach { lap ->
                        val isFastest = lap.lapNumber == fastestLapNum
                        val isSlowest = lap.lapNumber == slowestLapNum
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "랩 ${lap.lapNumber}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (isFastest) {
                                    Surface(
                                        color = MintAccent.copy(alpha = 0.18f),
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "최단",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (isSlowest) {
                                    Surface(
                                        color = StrictAmberLight.copy(alpha = 0.2f),
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "최장",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatStopwatchMillis(lap.splitMillis),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatStopwatchMillis(lap.totalMillis),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatStopwatchMillis(millis: Long): String {
    val clean = millis.coerceAtLeast(0L)
    val totalSeconds = clean / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val centis = (clean % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
}
