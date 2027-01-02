package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.local.EarphoneTimerStateEntity
import com.example.data.repository.InstalledAppsProvider
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.service.RingerModeState
import com.example.ui.components.AppLaunchRoutineCard
import com.example.ui.components.AppLaunchRoutineHeroCard
import com.example.ui.components.AppLaunchRoutinePermissionBanner
import com.example.ui.components.AppRoutineEditorSheet
import com.example.ui.components.EarphoneStopwatchSection
import com.example.ui.components.EarphoneTimerSection
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.theme.StrictAmberLight
import com.example.ui.viewmodel.FocusUiState
import com.example.ui.viewmodel.StopwatchUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EarphoneAlarmsScreen(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider? = null,
    onAddAlarm: () -> Unit,
    onEditAlarm: (EarphoneAlarmEntity) -> Unit,
    onToggleAlarm: (EarphoneAlarmEntity, Boolean) -> Unit,
    onDeleteAlarm: (EarphoneAlarmEntity) -> Unit,
    onTestRingAlarm: (EarphoneAlarmEntity) -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit = {},
    onSaveRoutine: (AppLaunchRoutineEntity) -> Unit = {},
    onToggleRoutine: (AppLaunchRoutineEntity, Boolean) -> Unit = { _, _ -> },
    onDeleteRoutine: (AppLaunchRoutineEntity) -> Unit = {},
    onTestRunRoutine: (AppLaunchRoutineEntity) -> Unit = {},
    stopwatchState: StopwatchUiState = StopwatchUiState(),
    onStartTimer: (Long, String) -> Unit = { _, _ -> },
    onPauseTimer: () -> Unit = {},
    onResumeTimer: () -> Unit = {},
    onAddTimerTime: (Long) -> Unit = {},
    onResetTimer: () -> Unit = {},
    onUpdateTimerPrefs: (EarphoneTimerStateEntity) -> Unit = {},
    onTestRingTimer: () -> Unit = {},
    onToggleStopwatch: () -> Unit = {},
    onRecordStopwatchLap: () -> Unit = {},
    onResetStopwatch: () -> Unit = {},
    showHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) } // 0=알람, 1=타이머, 2=스톱워치, 3=앱 루틴
    var editingRoutine by remember { mutableStateOf<AppLaunchRoutineEntity?>(null) }
    var isRoutineEditorOpen by remember { mutableStateOf(false) }

    val alarms = uiState.earphoneAlarms
    val routines = uiState.appLaunchRoutines
    val audioStatus = uiState.audioStatus
    val isTimerRunning = uiState.earphoneTimer.isCurrentlyRunning(uiState.nowMillis)
    val hasActiveRoutine = routines.any { it.isEnabled }
    val nextTriggerPair = remember(alarms, uiState.nowMillis) {
        alarms
            .filter { it.isEnabled }
            .map { it to EarphoneAlarmDecisionEngine.computeNextTriggerMillis(it, uiState.nowMillis) }
            .minByOrNull { it.second }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = if (showHeader) 16.dp else 8.dp,
                bottom = if (selectedSubTab == 0 || selectedSubTab == 3) 92.dp else 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            if (showHeader) {
                item {
                    Text(
                        text = tr("알람 · 타이머 · 앱 루틴", "Alarms · Timer · Routines"),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 4-Way Mode Switcher: 알람 | 타이머 | 스톱워치 | 앱 루틴
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedSubTab == 0,
                        onClick = { selectedSubTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 4),
                        icon = {},
                        modifier = Modifier.testTag("earphone_subtab_alarm")
                    ) {
                        Text(
                            text = tr("알람", "Alarm"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = selectedSubTab == 1,
                        onClick = { selectedSubTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 4),
                        icon = {},
                        modifier = Modifier.testTag("earphone_subtab_timer")
                    ) {
                        Text(
                            text = if (isTimerRunning) tr("타이머●", "Timer●") else tr("타이머", "Timer"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = selectedSubTab == 2,
                        onClick = { selectedSubTab = 2 },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 4),
                        icon = {},
                        modifier = Modifier.testTag("earphone_subtab_stopwatch")
                    ) {
                        Text(
                            text = if (stopwatchState.isRunning) {
                                tr("스톱워치●", "Watch●")
                            } else {
                                tr("스톱워치", "Watch")
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = selectedSubTab == 3,
                        onClick = { selectedSubTab = 3 },
                        shape = SegmentedButtonDefaults.itemShape(index = 3, count = 4),
                        icon = {},
                        modifier = Modifier.testTag("earphone_subtab_routines")
                    ) {
                        Text(
                            text = if (hasActiveRoutine) {
                                tr("앱 루틴●", "Routine●")
                            } else {
                                tr("앱 루틴", "Routine")
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (selectedSubTab == 1) {
                if (!uiState.canScheduleExactAlarms) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("정확한 알람 권한 필요", "Exact alarm permission"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = tr("정시 타이머 실행을 위해 허용하세요.", "Allow for on-time timers."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenExactAlarmSettings,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(tr("허용", "Allow"))
                                }
                            }
                        }
                    }
                }

                item {
                    EarphoneTimerSection(
                        uiState = uiState,
                        onStartTimer = onStartTimer,
                        onPauseTimer = onPauseTimer,
                        onResumeTimer = onResumeTimer,
                        onAddTimerTime = onAddTimerTime,
                        onResetTimer = onResetTimer,
                        onUpdateTimerPrefs = onUpdateTimerPrefs,
                        onTestRingTimer = onTestRingTimer
                    )
                }
            } else if (selectedSubTab == 2) {
                item {
                    EarphoneStopwatchSection(
                        stopwatch = stopwatchState,
                        onToggleStopwatch = onToggleStopwatch,
                        onRecordLap = onRecordStopwatchLap,
                        onResetStopwatch = onResetStopwatch
                    )
                }
            } else if (selectedSubTab == 3) {
                item {
                    AppLaunchRoutineHeroCard(uiState = uiState)
                }
                item {
                    AppLaunchRoutinePermissionBanner(
                        canScheduleExactAlarms = uiState.canScheduleExactAlarms,
                        overlayGranted = uiState.permissionStatus.overlayGranted,
                        onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                        onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings
                    )
                }
                if (routines.isNotEmpty() && appsProvider != null) {
                    items(routines, key = { it.id }) { routine ->
                        AppLaunchRoutineCard(
                            routine = routine,
                            appsProvider = appsProvider,
                            onEdit = {
                                editingRoutine = routine
                                isRoutineEditorOpen = true
                            },
                            onToggle = { enabled -> onToggleRoutine(routine, enabled) },
                            onDelete = { onDeleteRoutine(routine) },
                            onTestRun = { onTestRunRoutine(routine) }
                        )
                    }
                }
            } else {
            // Live Audio Environment Hero Card
            item {
                val connected = audioStatus.isEarphoneConnected
                val chrome = LocalFocusChromePalette.current
                Card(
                    shape = RoundedCornerShape(24.dp),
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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (connected) {
                                            MintAccent.copy(alpha = 0.2f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (connected) Icons.Rounded.Headphones else Icons.Rounded.HeadsetOff,
                                    contentDescription = null,
                                    tint = if (connected) MintAccent else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (connected) {
                                        tr(
                                            "이어폰 연결됨 · ${audioStatus.earphoneName ?: "이어폰"}",
                                            "Connected · ${audioStatus.earphoneName ?: "Earphones"}"
                                        )
                                    } else {
                                        tr("이어폰 미연결", "No Earphones")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (connected) {
                                        tr("이어폰으로만 출력", "Audio routes to earphones only")
                                    } else {
                                        tr("스피커 출력 자동 차단", "Speaker output automatically muted")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.74f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AudioStatusChip(
                                label = if (connected) tr("이어폰 ON", "Earphones ON") else tr("이어폰 OFF", "Earphones OFF"),
                                active = connected,
                                modifier = Modifier.weight(1f)
                            )
                            val ringerLabel = when (audioStatus.ringerMode) {
                                RingerModeState.NORMAL -> tr("벨소리 모드", "Sound")
                                RingerModeState.VIBRATE -> tr("진동 모드", "Vibrate")
                                RingerModeState.SILENT -> tr("무음 모드", "Silent")
                            }
                            AudioStatusChip(
                                label = ringerLabel,
                                active = audioStatus.ringerMode == RingerModeState.NORMAL,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Alarm,
                                    contentDescription = null,
                                    tint = if (nextTriggerPair != null) MintAccent else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (nextTriggerPair != null) {
                                        val (alarm, triggerMs) = nextTriggerPair
                                        val timeText = EarphoneAlarmDecisionEngine.formatFullKoreanTime(
                                            alarm.hour,
                                            alarm.minute
                                        )
                                        val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                                            triggerMs,
                                            uiState.nowMillis
                                        )
                                        tr("다음 알람: $timeText · $countdown", "Next: %02d:%02d".format(alarm.hour, alarm.minute))
                                    } else {
                                        tr("켜져 있는 알람이 없습니다", "No active alarms")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Exact Alarm Permission Banner (Android 12+)
            if (!uiState.canScheduleExactAlarms) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("정확한 알람 권한 필요", "Exact alarm permission"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = tr("정시 알람을 위해 허용하세요.", "Allow for on-time alarms."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenExactAlarmSettings,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("alarm_exact_permission_button")
                            ) {
                                Text(tr("허용", "Allow"))
                            }
                        }
                    }
                }
            }

            // Alarm List or Empty State
            if (alarms.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = tr("등록된 알람이 없습니다", "No alarms yet"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                items(alarms, key = { it.id }) { alarm ->
                    EarphoneAlarmCard(
                        alarm = alarm,
                        onEdit = { onEditAlarm(alarm) },
                        onToggle = { enabled -> onToggleAlarm(alarm, enabled) },
                        onDelete = { onDeleteAlarm(alarm) },
                        onTestRing = { onTestRingAlarm(alarm) }
                    )
                }
            }
            }
        }

        // Add Alarm or App Routine FAB
        if (selectedSubTab == 0) {
            ExtendedFloatingActionButton(
                onClick = onAddAlarm,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = tr("알람 추가", "Add Alarm")
                    )
                },
                text = { Text(tr("알람 추가", "Add Alarm"), fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("add_earphone_alarm_fab")
            )
        } else if (selectedSubTab == 3) {
            ExtendedFloatingActionButton(
                onClick = {
                    editingRoutine = null
                    isRoutineEditorOpen = true
                },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = tr("새 앱 루틴", "New Routine")
                    )
                },
                text = { Text(tr("새 앱 루틴", "New Routine"), fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("add_app_routine_fab")
            )
        }
    }

    if (isRoutineEditorOpen && appsProvider != null) {
        AppRoutineEditorSheet(
            initialRoutine = editingRoutine,
            installedApps = uiState.installedApps,
            appsProvider = appsProvider,
            onDismiss = { isRoutineEditorOpen = false },
            onSave = { saved ->
                onSaveRoutine(saved)
                isRoutineEditorOpen = false
            },
            onDelete = if (editingRoutine != null) {
                { target ->
                    onDeleteRoutine(target)
                    isRoutineEditorOpen = false
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EarphoneAlarmCard(
    alarm: EarphoneAlarmEntity,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onTestRing: () -> Unit
) {
    val contentAlpha = if (alarm.isEnabled) 1f else 0.56f
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (alarm.isEnabled) 2.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("earphone_alarm_card_${alarm.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .alpha(contentAlpha)
                ) {
                    Text(
                        text = EarphoneAlarmDecisionEngine.formatAmPm(alarm.hour),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = EarphoneAlarmDecisionEngine.formatTime12Digits(alarm.hour, alarm.minute),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp
                        )
                    )
                }

                Switch(
                    checked = alarm.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("earphone_alarm_switch_${alarm.id}")
                )
            }

            // Label & Repeat Days
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(contentAlpha),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = alarm.label.ifBlank { tr("이어폰 알람", "Earphone Alarm") },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = EarphoneAlarmDecisionEngine.formatRepeatDaysSummary(alarm.repeatDays),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Condition & Sound/Vibration Badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.alpha(contentAlpha)
            ) {
                AlarmInfoBadge(
                    icon = if (alarm.earphoneOnly) Icons.Rounded.Headphones else Icons.AutoMirrored.Rounded.VolumeUp,
                    text = if (alarm.earphoneOnly) tr("이어폰 전용", "Earphones only") else tr("스피커 허용", "Speaker allowed"),
                    containerColor = if (alarm.earphoneOnly) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    contentColor = if (alarm.earphoneOnly) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    }
                )
                AlarmInfoBadge(
                    icon = if (alarm.earphoneOnly || alarm.ringInSilentOrVibrate) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    text = when {
                        alarm.earphoneOnly -> tr("무음·진동 무관", "Ignores silent")
                        alarm.ringInSilentOrVibrate -> tr("무음에도 스피커", "Speaker in silent")
                        else -> tr("무음 시 스피커 끔", "Mute speaker in silent")
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AlarmInfoBadge(
                    icon = Icons.Rounded.MusicNote,
                    text = "${alarm.soundTitle.ifBlank { tr("기본 알람음", "Default tone") }} · ${alarm.clampedVolumePercent}%",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (alarm.vibrationEnabled) {
                    AlarmInfoBadge(
                        icon = Icons.Rounded.Vibration,
                        text = tr(
                            "진동 ${EarphoneAlarmDecisionEngine.intensityLabel(alarm.clampedVibrationIntensity)}",
                            "Vibrate ${alarm.clampedVibrationIntensity}%"
                        ),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Bottom quick action bar (Test Ring & Delete)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTestRing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("earphone_alarm_test_${alarm.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("미리 듣기", "Test"), style = MaterialTheme.typography.labelMedium)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("earphone_alarm_delete_${alarm.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = tr("알람 삭제", "Delete alarm"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmInfoBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AudioStatusChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (active) MintAccent else StrictAmberLight
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.4f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
