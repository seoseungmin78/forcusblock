package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AlarmVibrationPattern
import com.example.data.local.EarphoneAlarmEntity
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.service.EarphoneAlarmPreviewPlayer
import com.example.service.SystemRingtoneOption
import com.example.ui.components.AlarmWheelTimePicker
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Standard Android / Galaxy Clock-style full-screen Earphone Alarm Editor.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditorScreen(
    existingAlarm: EarphoneAlarmEntity?,
    onBack: () -> Unit,
    onSave: (EarphoneAlarmEntity) -> Unit,
    onDelete: ((EarphoneAlarmEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    var isLabelFocused by remember { mutableStateOf(false) }
    var wasImeVisible by remember { mutableStateOf(false) }
    val previewPlayer = remember(context) { EarphoneAlarmPreviewPlayer(context) }

    var hour by rememberSaveable { mutableIntStateOf(existingAlarm?.hour ?: 7) }
    var minute by rememberSaveable { mutableIntStateOf(existingAlarm?.minute ?: 30) }
    var repeatDays by remember { mutableStateOf(existingAlarm?.repeatDays ?: emptySet()) }
    var label by rememberSaveable { mutableStateOf(existingAlarm?.label ?: "") }

    // Earphone & Silent/Vibrate Conditions
    var earphoneOnly by rememberSaveable { mutableStateOf(existingAlarm?.earphoneOnly ?: true) }
    var ringInSilentOrVibrate by rememberSaveable {
        mutableStateOf(existingAlarm?.ringInSilentOrVibrate ?: false)
    }
    var vibrateWhenSoundSuppressed by rememberSaveable {
        mutableStateOf(existingAlarm?.vibrateWhenSoundSuppressed ?: true)
    }

    // Sound / Song & Volume
    var soundUri by rememberSaveable { mutableStateOf(existingAlarm?.soundUri ?: "") }
    var soundTitle by rememberSaveable {
        mutableStateOf(existingAlarm?.soundTitle?.ifBlank { "기본 알람음" } ?: "기본 알람음")
    }
    var volumePercent by rememberSaveable { mutableIntStateOf(existingAlarm?.clampedVolumePercent ?: 80) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    // Vibration
    var vibrationEnabled by rememberSaveable { mutableStateOf(existingAlarm?.vibrationEnabled ?: true) }
    var vibrationIntensity by rememberSaveable {
        mutableIntStateOf(existingAlarm?.clampedVibrationIntensity ?: 3)
    }
    var vibrationPattern by rememberSaveable {
        mutableStateOf(existingAlarm?.parsedVibrationPattern ?: AlarmVibrationPattern.DEFAULT)
    }

    // Snooze
    var snoozeMinutes by rememberSaveable { mutableIntStateOf(existingAlarm?.snoozeMinutes ?: 5) }

    // System Ringtone Dialog
    var showRingtoneDialog by remember { mutableStateOf(false) }
    var systemRingtones by remember { mutableStateOf<List<SystemRingtoneOption>>(emptyList()) }

    LaunchedEffect(Unit) {
        systemRingtones = withContext(Dispatchers.IO) {
            EarphoneAlarmPreviewPlayer.loadSystemAlarmRingtones(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.stopAll() }
    }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isLabelFocused) {
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = isImeVisible
    }

    BackHandler {
        if (isImeVisible || isLabelFocused) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        } else {
            previewPlayer.stopAll()
            onBack()
        }
    }

    // Zero-permission SAF song picker (Play Policy compliant; supports MP3, M4A, WAV, FLAC, OGG)
    val songPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            soundUri = uri.toString()
            soundTitle = EarphoneAlarmPreviewPlayer.resolveDisplayNameForUri(context, uri)
            previewPlayer.stopSoundPreview()
            isPreviewPlaying = false
        }
    }

    val draftAlarm = EarphoneAlarmEntity(
        id = existingAlarm?.id ?: 0L,
        label = label.trim(),
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        daysOfWeekCsv = repeatDays.sorted().joinToString(","),
        isEnabled = true,
        earphoneOnly = earphoneOnly,
        ringInSilentOrVibrate = ringInSilentOrVibrate,
        vibrateWhenSoundSuppressed = vibrateWhenSoundSuppressed,
        soundUri = soundUri,
        soundTitle = soundTitle.ifBlank { "기본 알람음" },
        volumePercent = volumePercent.coerceIn(0, 100),
        vibrationEnabled = vibrationEnabled,
        vibrationIntensity = vibrationIntensity.coerceIn(1, 4),
        vibrationPattern = vibrationPattern.name,
        snoozeMinutes = snoozeMinutes,
        createdAt = existingAlarm?.createdAt ?: System.currentTimeMillis()
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingAlarm == null) "새 이어폰 알람" else "이어폰 알람 수정",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            previewPlayer.stopAll()
                            onBack()
                        },
                        modifier = Modifier.testTag("alarm_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "뒤로 가기"
                        )
                    }
                },
                actions = {
                    if (existingAlarm != null && onDelete != null) {
                        IconButton(
                            onClick = {
                                previewPlayer.stopAll()
                                onDelete(existingAlarm)
                            },
                            modifier = Modifier.testTag("alarm_editor_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "삭제"
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            previewPlayer.stopAll()
                            onSave(draftAlarm)
                        },
                        modifier = Modifier.testTag("alarm_editor_top_save_button")
                    ) {
                        Text("저장", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Standard Clock Time Picker + Weekday Repeat Card
                item {
                    ClockTimePickerHeroCard(
                        hour = hour,
                        minute = minute,
                        repeatDays = repeatDays,
                        onHourChange = { hour = ((it % 24) + 24) % 24 },
                        onMinuteChange = { minute = ((it % 60) + 60) % 60 },
                        onRepeatDaysChange = { repeatDays = it }
                    )
                }

                // 2. Alarm Name Card
                item {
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
                            Text(
                                text = "알람 이름",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = label,
                                onValueChange = { label = it },
                                placeholder = { Text("예: 지하철 환승 알람, 도서관 집중 끝") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        keyboardController?.hide()
                                        focusManager.clearFocus(force = true)
                                    }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isLabelFocused = it.isFocused }
                                    .testTag("alarm_editor_label_input")
                            )
                        }
                    }
                }

                // 3. Earphone & Silent/Vibrate Output Conditions Card
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                    text = "이어폰 · 소리 모드 조건",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            EditorToggleRow(
                                title = "이어폰 연결 시에만 소리 울림",
                                subtitle = "이어폰 연결 시에는 무음·진동 모드 상관없이 이어폰으로만 울립니다",
                                checked = earphoneOnly,
                                onCheckedChange = { earphoneOnly = it },
                                testTag = "alarm_toggle_earphone_only"
                            )

                            AnimatedVisibility(visible = !earphoneOnly) {
                                EditorToggleRow(
                                    title = "무음 · 진동 모드에서도 스피커 소리 울림",
                                    subtitle = "이어폰 미연결 시 무음·진동 모드에서도 스피커로 울립니다",
                                    checked = ringInSilentOrVibrate,
                                    onCheckedChange = { ringInSilentOrVibrate = it },
                                    testTag = "alarm_toggle_ring_in_silent"
                                )
                            }

                            AnimatedVisibility(visible = vibrationEnabled && (earphoneOnly || !ringInSilentOrVibrate)) {
                                EditorToggleRow(
                                    title = "소리가 차단될 때 진동으로 알림",
                                    subtitle = "이어폰 미연결이나 무음 모드로 스피커 소리가 꺼져도 진동만 울립니다",
                                    checked = vibrateWhenSoundSuppressed,
                                    onCheckedChange = { vibrateWhenSoundSuppressed = it },
                                    testTag = "alarm_toggle_vibrate_when_suppressed"
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = EarphoneAlarmDecisionEngine.describeConditionSummary(draftAlarm),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Sound / Song Picker & Volume Card
                item {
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
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "알람음 · 노래 & 음량",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "선택된 알람음",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = soundTitle.ifBlank { "기본 알람음" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            if (isPreviewPlaying) {
                                                previewPlayer.stopSoundPreview()
                                                isPreviewPlaying = false
                                            } else {
                                                isPreviewPlaying = previewPlayer.playSoundPreview(
                                                    soundUriString = soundUri,
                                                    volumePercent = volumePercent,
                                                    earphoneOnly = earphoneOnly
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("alarm_editor_preview_sound_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isPreviewPlaying) "정지" else "미리 듣기")
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showRingtoneDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("alarm_editor_pick_ringtone_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("기본 알람음", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = { songPickerLauncher.launch(arrayOf("audio/*")) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("alarm_editor_pick_song_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("노래 파일 선택", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            // Volume Slider
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                            text = "알람 음량",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Text(
                                        text = "${volumePercent}%",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = volumePercent.toFloat(),
                                    onValueChange = { volumePercent = ((it / 5f).roundToInt() * 5).coerceIn(0, 100) },
                                    onValueChangeFinished = {
                                        if (volumePercent > 0) {
                                            isPreviewPlaying = previewPlayer.playSoundPreview(
                                                soundUriString = soundUri,
                                                volumePercent = volumePercent,
                                                earphoneOnly = earphoneOnly,
                                                autoStopAfterMillis = 1_800L,
                                                onAutoStop = { isPreviewPlaying = false }
                                            )
                                        } else {
                                            previewPlayer.stopSoundPreview()
                                            isPreviewPlaying = false
                                        }
                                    },
                                    valueRange = 0f..100f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("alarm_editor_volume_slider")
                                )
                            }
                        }
                    }
                }

                // 5. Vibration Intensity & Pattern Card
                item {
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
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vibration,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "진동 세기 & 패턴",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Switch(
                                    checked = vibrationEnabled,
                                    onCheckedChange = { enabled ->
                                        vibrationEnabled = enabled
                                        if (enabled) {
                                            previewPlayer.previewVibration(vibrationPattern, vibrationIntensity)
                                        } else {
                                            previewPlayer.stopVibrationPreview()
                                        }
                                    },
                                    modifier = Modifier.testTag("alarm_toggle_vibration")
                                )
                            }

                            AnimatedVisibility(visible = vibrationEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "진동 세기",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        (1..4).forEach { level ->
                                            FilterChip(
                                                selected = vibrationIntensity == level,
                                                onClick = {
                                                    vibrationIntensity = level
                                                    previewPlayer.previewVibration(vibrationPattern, level)
                                                },
                                                label = {
                                                    Text(
                                                        text = EarphoneAlarmDecisionEngine.intensityLabel(level),
                                                        modifier = Modifier.fillMaxWidth(),
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("alarm_vib_intensity_$level")
                                            )
                                        }
                                    }

                                    Text(
                                        text = "진동 패턴",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(AlarmVibrationPattern.entries, key = { it.name }) { pat ->
                                            FilterChip(
                                                selected = vibrationPattern == pat,
                                                onClick = {
                                                    vibrationPattern = pat
                                                    previewPlayer.previewVibration(pat, vibrationIntensity)
                                                },
                                                label = { Text(pat.displayName) },
                                                modifier = Modifier.testTag("alarm_vib_pattern_${pat.name}")
                                            )
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            previewPlayer.previewVibration(vibrationPattern, vibrationIntensity)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("alarm_editor_test_vibration_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Vibration,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("선택한 세기·패턴 진동 테스트")
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Snooze Options Card
                item {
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Snooze,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "다시 울림 (스누즈)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(0 to "끄기", 5 to "5분", 10 to "10분", 15 to "15분").forEach { (mins, text) ->
                                    FilterChip(
                                        selected = snoozeMinutes == mins,
                                        onClick = { snoozeMinutes = mins },
                                        label = {
                                            Text(
                                                text = text,
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("alarm_snooze_$mins")
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Save Button
                item {
                    Button(
                        onClick = {
                            previewPlayer.stopAll()
                            onSave(draftAlarm)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("alarm_editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (existingAlarm == null) "이어폰 알람 저장" else "변경사항 저장",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Built-in System Alarm Ringtone Dialog
    if (showRingtoneDialog) {
        AlertDialog(
            onDismissRequest = {
                previewPlayer.stopSoundPreview()
                showRingtoneDialog = false
            },
            title = { Text("기본 알람음 선택") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(systemRingtones, key = { it.uri + it.title }) { option ->
                        val selected = option.uri == soundUri
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    soundUri = option.uri
                                    soundTitle = option.title
                                    previewPlayer.playSoundPreview(
                                        soundUriString = option.uri,
                                        volumePercent = volumePercent,
                                        earphoneOnly = earphoneOnly
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    soundUri = option.uri
                                    soundTitle = option.title
                                    previewPlayer.playSoundPreview(
                                        soundUriString = option.uri,
                                        volumePercent = volumePercent,
                                        earphoneOnly = earphoneOnly
                                    )
                                }
                            )
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        previewPlayer.stopSoundPreview()
                        isPreviewPlaying = false
                        showRingtoneDialog = false
                    }
                ) {
                    Text("확인")
                }
            }
        )
    }
}

@Composable
private fun ClockTimePickerHeroCard(
    hour: Int,
    minute: Int,
    repeatDays: Set<Int>,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
    onRepeatDaysChange: (Set<Int>) -> Unit
) {
    val dayItems = listOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
    val chrome = LocalFocusChromePalette.current

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = chrome.heroContainer),
        modifier = Modifier.fillMaxWidth()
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
            AlarmWheelTimePicker(
                hour24 = hour,
                minute = minute,
                onTimeChange = { newHour, newMinute ->
                    onHourChange(newHour)
                    onMinuteChange(newMinute)
                },
                darkHeroStyle = true,
                testTagPrefix = "alarm_picker"
            )

            // Weekday Circular Repeat Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = EarphoneAlarmDecisionEngine.formatRepeatDaysSummary(repeatDays),
                        style = MaterialTheme.typography.labelLarge,
                        color = MintAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickDayPresetText("평일") { onRepeatDaysChange(setOf(1, 2, 3, 4, 5)) }
                        QuickDayPresetText("매일") { onRepeatDaysChange(setOf(1, 2, 3, 4, 5, 6, 7)) }
                        QuickDayPresetText("해제") { onRepeatDaysChange(emptySet()) }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    dayItems.forEach { (dayNum, dayLabel) ->
                        val selected = dayNum in repeatDays
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onRepeatDaysChange(
                                        if (selected) repeatDays - dayNum else repeatDays + dayNum
                                    )
                                }
                                .testTag("alarm_day_$dayNum"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MintAccent else Color.White.copy(alpha = 0.09f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) MintAccent else Color.White.copy(alpha = 0.16f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color(0xFF061533) else Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmPmPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.07f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun TimeDigitStepper(
    valueText: String,
    contentDescPrefix: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    upTestTag: String,
    downTestTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.testTag(upTestTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "${contentDescPrefix} 증가",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(30.dp)
            )
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.displayLarge.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 48.sp
            ),
            color = Color.White
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.testTag(downTestTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "${contentDescPrefix} 감소",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun QuickDayPresetText(label: String, onClick: () -> Unit) {
    Surface(
        color = Color.White.copy(alpha = 0.1f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun EditorToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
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
                fontWeight = FontWeight.Medium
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
