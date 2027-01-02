package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppListMode
import com.example.data.local.PomodoroScheduleEntity
import com.example.service.PomodoroCycleEngine
import com.example.service.PomodoroScheduleScheduler
import com.example.ui.i18n.formatDurationLocalized
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.FocusUiState
import java.util.Calendar

private val POMODORO_SCHEDULE_DAYS = listOf(
    1 to ("월" to "M"),
    2 to ("화" to "T"),
    3 to ("수" to "W"),
    4 to ("목" to "T"),
    5 to ("금" to "F"),
    6 to ("토" to "S"),
    7 to ("일" to "S")
)

private val EDITOR_DURATION_PRESETS = listOf(
    25 to 5,
    50 to 10,
    45 to 10,
    15 to 3
)

/**
 * Bottom sheet editor for creating or editing a Scheduled Auto-Start Pomodoro Alarm.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PomodoroScheduleEditorSheet(
    uiState: FocusUiState,
    existing: PomodoroScheduleEntity?,
    defaultFocusMinutes: Int,
    defaultBreakMinutes: Int,
    defaultTotalCycles: Int,
    defaultProfileId: Long,
    onDismiss: () -> Unit,
    onSave: (PomodoroScheduleEntity) -> Unit,
    onDelete: ((PomodoroScheduleEntity) -> Unit)? = null
) {
    val isEn = isEnglishUi()
    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val defaultCal = remember {
        Calendar.getInstance().apply { add(Calendar.MINUTE, 10) }
    }
    var hour by remember(existing?.id) {
        mutableIntStateOf(existing?.hour ?: defaultCal.get(Calendar.HOUR_OF_DAY))
    }
    var minute by remember(existing?.id) {
        mutableIntStateOf(existing?.minute ?: defaultCal.get(Calendar.MINUTE))
    }
    var selectedDays by remember(existing?.id) {
        mutableStateOf(existing?.daysOfWeek ?: emptySet())
    }
    var focusMinutes by remember(existing?.id) {
        mutableIntStateOf((existing?.focusMinutes ?: defaultFocusMinutes).coerceIn(5, 120))
    }
    var breakMinutes by remember(existing?.id) {
        mutableIntStateOf((existing?.breakMinutes ?: defaultBreakMinutes).coerceIn(1, 60))
    }
    var totalCycles by remember(existing?.id) {
        mutableIntStateOf(PomodoroCycleEngine.sanitizeCycles(existing?.totalCycles ?: defaultTotalCycles))
    }
    var selectedProfileId by remember(existing?.id) {
        mutableLongStateOf(existing?.selectedProfileId ?: defaultProfileId)
    }
    var label by remember(existing?.id) {
        mutableStateOf(existing?.label.orEmpty())
    }
    var showCustomDurations by remember(existing?.id) {
        mutableStateOf(
            EDITOR_DURATION_PRESETS.none { it.first == focusMinutes && it.second == breakMinutes }
        )
    }

    val activeProfile = remember(selectedProfileId, uiState.profiles) {
        if (selectedProfileId > 0L) uiState.profiles.firstOrNull { it.id == selectedProfileId } else null
    }
    val effectiveProfileId = activeProfile?.id ?: -1L
    val matchedPresetIdx = remember(focusMinutes, breakMinutes) {
        EDITOR_DURATION_PRESETS.indexOfFirst { it.first == focusMinutes && it.second == breakMinutes }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (isImeVisible) {
                focusManager.clearFocus()
                keyboardController?.hide()
            } else {
                onDismiss()
            }
        },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)
    ) {
        BackHandler(enabled = true) {
            if (isImeVisible) {
                focusManager.clearFocus()
                keyboardController?.hide()
            } else {
                onDismiss()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (existing == null) {
                            tr("뽀모도로 자동 시작 예약", "Schedule Auto-Start Pomodoro")
                        } else {
                            tr("뽀모도로 예약 수정", "Edit Pomodoro Schedule")
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("pomodoro_schedule_editor_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("닫기", "Close")
                    )
                }
            }

            // Start Time Picker (AM/PM wheel + aligned digits + keypad toggle)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AlarmWheelTimePicker(
                        hour24 = hour,
                        minute = minute,
                        onTimeChange = { h, m ->
                            hour = h
                            minute = m
                        },
                        darkHeroStyle = false,
                        testTagPrefix = "pomodoro_schedule_time"
                    )

                    // Repeat Preset Pills (Once / Weekdays / Daily)
                    val repeatSummary = PomodoroScheduleScheduler.formatDaysShort(selectedDays, isEn)
                    Text(
                        text = if (selectedDays.isEmpty()) {
                            tr("일회성 (요일 선택 안 함)", "One-time (no repeat days)")
                        } else {
                            tr("반복 · $repeatSummary", "Repeat · $repeatSummary")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScheduleRepeatPresetChip(
                            label = tr("한 번", "Once"),
                            selected = selectedDays.isEmpty(),
                            onClick = { selectedDays = emptySet() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pomodoro_repeat_once")
                        )
                        ScheduleRepeatPresetChip(
                            label = tr("평일", "Weekdays"),
                            selected = selectedDays == setOf(1, 2, 3, 4, 5),
                            onClick = { selectedDays = setOf(1, 2, 3, 4, 5) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pomodoro_repeat_weekdays")
                        )
                        ScheduleRepeatPresetChip(
                            label = tr("매일", "Daily"),
                            selected = selectedDays.size == 7,
                            onClick = { selectedDays = setOf(1, 2, 3, 4, 5, 6, 7) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pomodoro_repeat_daily")
                        )
                    }

                    // Individual Day Circles (48.dp touch target)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        POMODORO_SCHEDULE_DAYS.forEach { (dayNum, labels) ->
                            val selected = dayNum in selectedDays
                            val dayText = if (isEn) labels.second else labels.first
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        selectedDays = if (selected) selectedDays - dayNum else selectedDays + dayNum
                                    }
                                    .testTag("pomodoro_schedule_day_$dayNum"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayText,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Blocking Rule Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tr("자동 적용할 차단 규칙", "Blocking Rule"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickCount = uiState.quickBlock.selectedPackages.size
                    val quickModeTag = if (uiState.quickBlock.parsedListMode == AppListMode.ALLOWLIST) {
                        tr("허용", "Allow")
                    } else {
                        tr("차단", "Block")
                    }
                    FilterChip(
                        selected = effectiveProfileId == -1L,
                        onClick = { selectedProfileId = -1L },
                        label = {
                            Text(
                                text = tr("빠른 차단 ($quickModeTag ${quickCount}개)", "Quick Block ($quickModeTag $quickCount)"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("pomodoro_schedule_rule_quick")
                    )
                    uiState.profiles.forEach { profile ->
                        val count = profile.packageSet.size
                        val modeTag = if (profile.parsedListMode == AppListMode.ALLOWLIST) {
                            tr("허용", "Allow")
                        } else {
                            tr("차단", "Block")
                        }
                        FilterChip(
                            selected = effectiveProfileId == profile.id,
                            onClick = { selectedProfileId = profile.id },
                            label = {
                                Text(
                                    text = "${profile.name} ($modeTag $count)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("pomodoro_schedule_rule_${profile.id}")
                        )
                    }
                }
            }

            // Focus / Break Timing
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tr("집중 / 휴식 시간", "Focus / Break Timing"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EDITOR_DURATION_PRESETS.forEachIndexed { idx, (f, b) ->
                        FilterChip(
                            selected = !showCustomDurations && matchedPresetIdx == idx,
                            onClick = {
                                focusMinutes = f
                                breakMinutes = b
                                showCustomDurations = false
                            },
                            label = {
                                Text(
                                    text = "$f/$b",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    )
                                )
                            },
                            modifier = Modifier.testTag("pomodoro_schedule_preset_$idx")
                        )
                    }
                    FilterChip(
                        selected = showCustomDurations || matchedPresetIdx == -1,
                        onClick = { showCustomDurations = !showCustomDurations },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(tr("직접", "Custom")) },
                        modifier = Modifier.testTag("pomodoro_schedule_preset_custom")
                    )
                }

                AnimatedVisibility(visible = showCustomDurations) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ScheduleStepperRow(
                                label = tr("집중 시간", "Focus"),
                                valueText = if (isEn) "${focusMinutes}m" else "${focusMinutes}분",
                                canDecrease = focusMinutes > 5,
                                canIncrease = focusMinutes < 120,
                                onDecrease = { focusMinutes = (focusMinutes - 5).coerceAtLeast(5) },
                                onIncrease = { focusMinutes = (focusMinutes + 5).coerceAtMost(120) },
                                decreaseTag = "pomodoro_schedule_focus_dec",
                                increaseTag = "pomodoro_schedule_focus_inc"
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            ScheduleStepperRow(
                                label = tr("휴식 시간", "Break"),
                                valueText = if (isEn) "${breakMinutes}m" else "${breakMinutes}분",
                                canDecrease = breakMinutes > 1,
                                canIncrease = breakMinutes < 60,
                                onDecrease = {
                                    val step = if (breakMinutes <= 10) 1 else 5
                                    breakMinutes = (breakMinutes - step).coerceAtLeast(1)
                                },
                                onIncrease = {
                                    val step = if (breakMinutes < 10) 1 else 5
                                    breakMinutes = (breakMinutes + step).coerceAtMost(60)
                                },
                                decreaseTag = "pomodoro_schedule_break_dec",
                                increaseTag = "pomodoro_schedule_break_inc"
                            )
                        }
                    }
                }
            }

            // Set Count Selector (1..96 sets or All Day continuous)
            val isUnlimited = PomodoroCycleEngine.isUnlimited(totalCycles)
            val totalSessionMinutes = if (isUnlimited) {
                0
            } else {
                focusMinutes * totalCycles + breakMinutes * (totalCycles - 1).coerceAtLeast(0)
            }
            val totalDurationLabel = formatDurationLocalized(totalSessionMinutes * 60_000L, isEn)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("반복 세트", "Sets"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isUnlimited) {
                                    tr("종료할 때까지 하루 종일 반복", "Repeats all day until stopped")
                                } else {
                                    tr("총 $totalDurationLabel 소요", "Total $totalDurationLabel")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    totalCycles = if (isUnlimited) {
                                        24
                                    } else {
                                        (totalCycles - 1).coerceAtLeast(1)
                                    }
                                },
                                enabled = isUnlimited || totalCycles > 1,
                                modifier = Modifier.testTag("pomodoro_schedule_sets_dec")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = tr("세트 줄이기", "Decrease sets")
                                )
                            }
                            Text(
                                text = PomodoroCycleEngine.formatCyclesShort(totalCycles, isEn),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = {
                                    if (!isUnlimited) {
                                        totalCycles = if (totalCycles >= PomodoroCycleEngine.MAX_FINITE_CYCLES) {
                                            PomodoroCycleEngine.UNLIMITED_CYCLES
                                        } else {
                                            totalCycles + 1
                                        }
                                    }
                                },
                                enabled = !isUnlimited,
                                modifier = Modifier.testTag("pomodoro_schedule_sets_inc")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = tr("세트 늘리기", "Increase sets")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val setPresets = listOf(4, 8, 16, 24, PomodoroCycleEngine.UNLIMITED_CYCLES)
                        setPresets.forEach { presetCount ->
                            val selected = totalCycles == presetCount
                            FilterChip(
                                selected = selected,
                                onClick = { totalCycles = presetCount },
                                label = {
                                    Text(
                                        text = PomodoroCycleEngine.formatCyclesShort(presetCount, isEn),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("pomodoro_schedule_sets_preset_$presetCount")
                            )
                        }
                    }
                }
            }

            // Optional Label Input
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 30) label = it },
                label = { Text(tr("예약 이름 (선택)", "Schedule Name (Optional)")) },
                placeholder = { Text(tr("예: 오전 집중 뽀모도로", "e.g., Morning Focus")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pomodoro_schedule_label_input")
            )

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existing != null && onDelete != null) {
                    OutlinedButton(
                        onClick = {
                            onDelete(existing)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pomodoro_schedule_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = tr("삭제", "Delete"),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("삭제", "Delete"))
                    }
                }
                Button(
                    onClick = {
                        val daysCsv = selectedDays.sorted().joinToString(",")
                        val entity = PomodoroScheduleEntity(
                            id = existing?.id ?: 0L,
                            label = label.trim(),
                            hour = hour,
                            minute = minute,
                            daysOfWeekCsv = daysCsv,
                            focusMinutes = focusMinutes,
                            breakMinutes = breakMinutes,
                            totalCycles = totalCycles,
                            selectedProfileId = effectiveProfileId,
                            ruleName = activeProfile?.name?.trim().orEmpty(),
                            isEnabled = true,
                            lastTriggeredAtMillis = existing?.lastTriggeredAtMillis ?: 0L,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis()
                        )
                        onSave(entity)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pomodoro_schedule_save_button")
                ) {
                    Text(
                        text = tr("예약 저장", "Save Schedule"),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ScheduleRepeatPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ScheduleStepperRow(
    label: String,
    valueText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseTag: String,
    increaseTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier.testTag(decreaseTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "$label -"
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                )
            )
            IconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier.testTag(increaseTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "$label +"
                )
            }
        }
    }
}
