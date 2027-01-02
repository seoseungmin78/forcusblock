package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppListMode
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.PomodoroPhase
import com.example.service.PomodoroCycleEngine
import com.example.data.local.PomodoroScheduleEntity
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.service.PomodoroScheduleScheduler
import com.example.service.SmartAppCategorizer
import com.example.ui.i18n.formatDurationLocalized
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.localizedName
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.FocusUiState

private data class PomodoroDurationPreset(
    val focusMinutes: Int,
    val breakMinutes: Int
)

private val POMODORO_DURATION_PRESETS = listOf(
    PomodoroDurationPreset(25, 5),
    PomodoroDurationPreset(50, 10),
    PomodoroDurationPreset(45, 10),
    PomodoroDurationPreset(15, 3)
)

private val CONTEXT_TRIGGER_DURATIONS = listOf(25, 45, 60, 90)

/**
 * Pomodoro Focus -> Break -> Focus cycle card for the Quick Block screen.
 * Lets the user choose which blocking rule (Quick Block or any saved profile),
 * focus/break timing (presets or custom), and how many sets (1..12) to run.
 */
@Composable
fun PomodoroRoutineCard(
    uiState: FocusUiState,
    onStartPomodoro: (focusMinutes: Int, breakMinutes: Int, totalCycles: Int, selectedProfileId: Long) -> Unit,
    onStopPomodoro: () -> Unit,
    onSavePomodoroSchedule: (PomodoroScheduleEntity) -> Unit = {},
    onTogglePomodoroSchedule: (PomodoroScheduleEntity, Boolean) -> Unit = { _, _ -> },
    onDeletePomodoroSchedule: (PomodoroScheduleEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var focusMinutes by rememberSaveable { mutableIntStateOf(uiState.pomodoro.focusMinutes.coerceIn(5, 120)) }
    var breakMinutes by rememberSaveable { mutableIntStateOf(uiState.pomodoro.breakMinutes.coerceIn(1, 60)) }
    var totalCycles by rememberSaveable {
        mutableIntStateOf(PomodoroCycleEngine.sanitizeCycles(uiState.pomodoro.totalCycles))
    }
    var selectedProfileId by rememberSaveable { mutableLongStateOf(uiState.pomodoro.selectedProfileId) }
    var showCustomDurations by rememberSaveable { mutableStateOf(false) }
    var showScheduleEditor by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<PomodoroScheduleEntity?>(null) }

    val activeProfile = remember(selectedProfileId, uiState.profiles) {
        if (selectedProfileId > 0L) uiState.profiles.firstOrNull { it.id == selectedProfileId } else null
    }
    val effectiveProfileId = activeProfile?.id ?: -1L
    val isRunning = uiState.isPomodoroRunning
    val phase = uiState.pomodoro.parsedPhase
    val isBreak = isRunning && phase == PomodoroPhase.BREAK
    val isLockedByStrict = uiState.isStrictModeLocked && uiState.strictMode.lockQuickBlock
    val isEn = isEnglishUi()

    val matchedPresetIdx = remember(focusMinutes, breakMinutes) {
        POMODORO_DURATION_PRESETS.indexOfFirst {
            it.focusMinutes == focusMinutes && it.breakMinutes == breakMinutes
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isBreak -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                isRunning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pomodoro_routine_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isBreak) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isBreak) Icons.Rounded.Coffee else Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (isBreak) MaterialTheme.colorScheme.onSecondary
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRunning) {
                            val cycleProgress = PomodoroCycleEngine.formatCycleProgress(
                                uiState.pomodoro.currentCycle,
                                uiState.pomodoro.totalCycles,
                                isEn
                            )
                            "${tr("뽀모도로", "Pomodoro")} ${phase.localizedName()} ($cycleProgress)"
                        } else {
                            tr("뽀모도로", "Pomodoro")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isRunning) {
                        val runningRule = uiState.pomodoro.displayRuleName(isEn)
                        Text(
                            text = if (isBreak) {
                                tr("휴식 중 · 종료 후 '$runningRule' 자동 차단", "On break · '$runningRule' resumes next")
                            } else {
                                tr("규칙 · $runningRule · 다음 ${uiState.pomodoro.breakMinutes}분 휴식", "Rule · $runningRule · ${uiState.pomodoro.breakMinutes}m break next")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = FocusRuleEvaluator.formatDurationHms(uiState.pomodoroRemainingMillis),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isBreak) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        val cyclesShort = PomodoroCycleEngine.formatCyclesShort(uiState.pomodoro.totalCycles, isEn)
                        Text(
                            text = if (isEn) {
                                "${uiState.pomodoro.focusMinutes}m focus · ${uiState.pomodoro.breakMinutes}m break · $cyclesShort"
                            } else {
                                "${uiState.pomodoro.focusMinutes}분 집중 · ${uiState.pomodoro.breakMinutes}분 휴식 · $cyclesShort"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onStopPomodoro,
                        enabled = !isLockedByStrict,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pomodoro_stop_button")
                    ) {
                        Icon(
                            imageVector = if (isLockedByStrict) Icons.Rounded.Lock else Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isLockedByStrict) tr("잠금됨", "Locked") else tr("종료", "Stop"))
                    }
                }
            } else {
                // 1. Blocking Rule Selector (Quick Block or any saved Profile)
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
                            text = tr("적용할 차단 규칙", "Blocking Rule"),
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
                            modifier = Modifier.testTag("pomodoro_rule_quick")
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
                                modifier = Modifier.testTag("pomodoro_rule_${profile.id}")
                            )
                        }
                    }
                }

                // 2. Focus / Break Timing Presets + Custom Toggle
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
                        POMODORO_DURATION_PRESETS.forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = !showCustomDurations && matchedPresetIdx == idx,
                                onClick = {
                                    focusMinutes = preset.focusMinutes
                                    breakMinutes = preset.breakMinutes
                                    showCustomDurations = false
                                },
                                label = {
                                    Text(
                                        text = "${preset.focusMinutes}/${preset.breakMinutes}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("pomodoro_preset_$idx")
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
                            label = {
                                Text(tr("직접", "Custom"))
                            },
                            modifier = Modifier.testTag("pomodoro_preset_custom")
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
                                PomodoroStepperRow(
                                    label = tr("집중 시간", "Focus"),
                                    valueText = if (isEn) "${focusMinutes}m" else "${focusMinutes}분",
                                    canDecrease = focusMinutes > 5,
                                    canIncrease = focusMinutes < 120,
                                    onDecrease = { focusMinutes = (focusMinutes - 5).coerceAtLeast(5) },
                                    onIncrease = { focusMinutes = (focusMinutes + 5).coerceAtMost(120) },
                                    decreaseTag = "pomodoro_focus_decrease",
                                    increaseTag = "pomodoro_focus_increase"
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                PomodoroStepperRow(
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
                                    decreaseTag = "pomodoro_break_decrease",
                                    increaseTag = "pomodoro_break_increase"
                                )
                            }
                        }
                    }
                }

                // 3. Set Count Selector (1..96 sets or All Day continuous)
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
                                    modifier = Modifier.testTag("pomodoro_sets_decrease")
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
                                    modifier = Modifier.testTag("pomodoro_sets_increase")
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
                                    modifier = Modifier.testTag("pomodoro_sets_preset_$presetCount")
                                )
                            }
                        }
                    }
                }

                val selectedRuleTitle = activeProfile?.name ?: tr("빠른 차단", "Quick Block")
                val activeLabel = "$focusMinutes/$breakMinutes · ${PomodoroCycleEngine.formatCyclesShort(totalCycles, isEn)}"
                Button(
                    onClick = {
                        onStartPomodoro(
                            focusMinutes,
                            breakMinutes,
                            totalCycles,
                            effectiveProfileId
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pomodoro_start_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr(
                            "$selectedRuleTitle · $activeLabel 시작",
                            "Start $selectedRuleTitle ($activeLabel)"
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Scheduled Auto-Start Pomodoro Alarms Section
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tr("자동 시작 알람", "Auto-Start Alarms"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(
                    onClick = {
                        editingSchedule = null
                        showScheduleEditor = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pomodoro_add_schedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr("예약 추가", "Add"),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (uiState.pomodoroSchedules.isEmpty()) {
                Text(
                    text = tr(
                        "설정한 시간이 되면 뽀모도로가 자동으로 시작됩니다.",
                        "Pomodoro will start automatically at your scheduled time."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.pomodoroSchedules.forEach { schedule ->
                        PomodoroScheduleRowItem(
                            schedule = schedule,
                            isEnglish = isEn,
                            isLockedByStrict = uiState.isStrictModeLocked && uiState.strictMode.lockProfiles,
                            onEdit = {
                                editingSchedule = schedule
                                showScheduleEditor = true
                            },
                            onToggle = { enabled -> onTogglePomodoroSchedule(schedule, enabled) },
                            onDelete = { onDeletePomodoroSchedule(schedule) }
                        )
                    }
                }
            }
        }
    }

    if (showScheduleEditor) {
        PomodoroScheduleEditorSheet(
            uiState = uiState,
            existing = editingSchedule,
            defaultFocusMinutes = focusMinutes,
            defaultBreakMinutes = breakMinutes,
            defaultTotalCycles = totalCycles,
            defaultProfileId = effectiveProfileId,
            onDismiss = {
                showScheduleEditor = false
                editingSchedule = null
            },
            onSave = onSavePomodoroSchedule,
            onDelete = if (editingSchedule != null) onDeletePomodoroSchedule else null
        )
    }
}

@Composable
private fun PomodoroScheduleRowItem(
    schedule: PomodoroScheduleEntity,
    isEnglish: Boolean,
    isLockedByStrict: Boolean,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val isPm = schedule.hour >= 12
    val displayHour12 = when {
        schedule.hour == 0 -> 12
        schedule.hour > 12 -> schedule.hour - 12
        else -> schedule.hour
    }
    val timeText = if (isEnglish) {
        String.format("%02d:%02d %s", displayHour12, schedule.minute, if (isPm) "PM" else "AM")
    } else {
        String.format("%s %02d:%02d", if (isPm) "오후" else "오전", displayHour12, schedule.minute)
    }
    val repeatText = PomodoroScheduleScheduler.formatDaysShort(schedule.daysOfWeek, isEnglish)
    val ruleLabel = schedule.displayRuleName(isEnglish)
    val titlePrefix = schedule.label.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
    val cyclesLabel = PomodoroCycleEngine.formatCyclesShort(schedule.totalCycles, isEnglish)
    val detailText = "$titlePrefix$ruleLabel · ${schedule.focusMinutes}/${schedule.breakMinutes} · $cyclesLabel"

    Surface(
        onClick = onEdit,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(
            alpha = if (schedule.isEnabled) 0.55f else 0.28f
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pomodoro_schedule_item_${schedule.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (schedule.isEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(
                            alpha = if (schedule.isEnabled) 0.85f else 0.35f
                        ),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = repeatText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isLockedByStrict) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("pomodoro_schedule_delete_${schedule.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = tr("예약 삭제", "Delete schedule"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Switch(
                checked = schedule.isEnabled,
                onCheckedChange = onToggle,
                enabled = !isLockedByStrict || !schedule.isEnabled,
                modifier = Modifier.testTag("pomodoro_schedule_toggle_${schedule.id}")
            )
        }
    }
}

@Composable
private fun PomodoroStepperRow(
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
                ),
                color = MaterialTheme.colorScheme.onSurface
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

/**
 * 1-time Emergency Temporary Unlock Pass card (with cooldown).
 * Strictly restricted to pre-registered apps (e.g., finance/banking/auth apps) so tempting
 * distractions (YouTube/SNS/games) can never be unlocked easily during focus or Strict Mode.
 */
@Composable
fun EmergencyPassCard(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider,
    onActivateEmergencyPass: (packageName: String, appName: String, durationMinutes: Int) -> Unit,
    onUpdateEligiblePackages: (Set<String>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPickerDialog by remember { mutableStateOf(false) }
    var showManageDialog by remember { mutableStateOf(false) }

    val pass = uiState.emergencyPass
    val isPassActive = pass.isAnyPassActive(uiState.nowMillis)
    val isInCooldown = pass.isInCooldown(uiState.nowMillis)
    val eligiblePackages = pass.eligiblePackages
    val isStrictLocked = uiState.isStrictModeLocked

    val eligibleCurrentlyBlockedApps = remember(
        uiState.installedApps,
        uiState.quickBlock,
        uiState.profiles,
        uiState.globalAllowlist,
        uiState.emergencyPass,
        uiState.nowMillis,
        eligiblePackages
    ) {
        if (eligiblePackages.isEmpty()) {
            emptyList()
        } else {
            uiState.installedApps.filter {
                it.packageName in eligiblePackages && uiState.isPackageCurrentlyBlocked(it.packageName)
            }
        }
    }

    val recommendedFinanceApps = remember(uiState.installedApps) {
        SmartAppCategorizer.findRecommendedFinanceApps(uiState.installedApps)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPassActive) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("emergency_pass_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                isPassActive -> MaterialTheme.colorScheme.secondary
                                isInCooldown -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.tertiaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = when {
                            isPassActive -> MaterialTheme.colorScheme.onSecondary
                            isInCooldown -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                val isEn = isEnglishUi()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isPassActive ->
                                "${pass.activeAppName} · ${FocusRuleEvaluator.formatDurationHms(pass.remainingPassMillis(uiState.nowMillis))}"
                            isInCooldown ->
                                "${tr("쿨다운", "Cooldown")} · ${formatDurationLocalized(pass.remainingCooldownMillis(uiState.nowMillis), isEn)}"
                            else ->
                                tr("긴급 1회 해제권", "Emergency Pass")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isPassActive -> tr("만료 시 자동 재차단", "Auto re-blocks when done")
                            isInCooldown -> tr("쿨다운 종료 후 재사용 가능", "Available after cooldown")
                            eligiblePackages.isEmpty() -> tr("금융·필수 앱만 미리 등록", "Pre-register essential apps")
                            eligibleCurrentlyBlockedApps.isEmpty() -> tr("차단 중인 허용 앱 없음", "No allowed apps blocked")
                            else -> tr(
                                "차단 중 ${eligibleCurrentlyBlockedApps.size}개 해제 가능",
                                "${eligibleCurrentlyBlockedApps.size} eligible app(s) blocked"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showManageDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("emergency_pass_manage_button")
                ) {
                    if (isStrictLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = "${tr("허용 앱", "Allowed")} (${eligiblePackages.size})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { showPickerDialog = true },
                    enabled = !isPassActive && !isInCooldown && eligibleCurrentlyBlockedApps.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("emergency_pass_open_button")
                ) {
                    Text(
                        when {
                            isPassActive -> tr("사용 중", "Active")
                            isInCooldown -> tr("쿨다운", "Cooldown")
                            else -> tr("해제권 사용", "Use Pass")
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showPickerDialog) {
        EmergencyPassPickerDialog(
            blockedApps = eligibleCurrentlyBlockedApps,
            appsProvider = appsProvider,
            cooldownMinutes = pass.cooldownMinutes,
            onConfirm = { app, minutes ->
                showPickerDialog = false
                onActivateEmergencyPass(app.packageName, app.appName, minutes)
            },
            onDismiss = { showPickerDialog = false }
        )
    }

    if (showManageDialog) {
        EmergencyPassManageDialog(
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            recommendedFinanceApps = recommendedFinanceApps,
            initialEligiblePackages = eligiblePackages,
            isStrictLocked = isStrictLocked,
            appsProvider = appsProvider,
            onSave = { updated ->
                showManageDialog = false
                onUpdateEligiblePackages(updated)
            },
            onDismiss = { showManageDialog = false }
        )
    }
}

@Composable
private fun EmergencyPassManageDialog(
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    recommendedFinanceApps: List<InstalledAppInfo>,
    initialEligiblePackages: Set<String>,
    isStrictLocked: Boolean,
    appsProvider: InstalledAppsProvider,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPackages by remember(initialEligiblePackages) {
        mutableStateOf(initialEligiblePackages)
    }
    var showFullAppPicker by remember { mutableStateOf(false) }

    val financePkgSet = remember(recommendedFinanceApps) {
        recommendedFinanceApps.map { it.packageName }.toSet()
    }
    val allFinanceSelected = financePkgSet.isNotEmpty() && financePkgSet.all { it in selectedPackages }
    val customNonFinanceApps = remember(installedApps, selectedPackages, financePkgSet) {
        installedApps
            .filter { it.packageName in selectedPackages && it.packageName !in financePkgSet }
            .sortedBy { it.appName.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AccountBalance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        title = { Text("해제권 허용 앱 설정") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "여기에 미리 등록한 앱만 차단 중 긴급 해제권(1~3분)을 쓸 수 있습니다. 미등록 앱(유튜브·게임·SNS 등)은 해제권으로도 열리지 않습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isStrictLocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "엄격 모드 작동 중에는 허용 앱을 변경할 수 없습니다.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                // Finance & Payment Apps Recommendation Section
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "금융 · 결제 앱 추천 (${recommendedFinanceApps.size}개)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "은행·카드·페이·증권·인증 앱을 빠르게 등록하세요",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (recommendedFinanceApps.isEmpty()) {
                            Text(
                                text = "감지된 금융·결제 앱이 없습니다. 아래 버튼에서 직접 앱을 선택할 수 있습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            OutlinedButton(
                                onClick = {
                                    selectedPackages = if (allFinanceSelected) {
                                        selectedPackages - financePkgSet
                                    } else {
                                        selectedPackages + financePkgSet
                                    }
                                },
                                enabled = !isStrictLocked,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("emergency_pass_toggle_all_finance_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (allFinanceSelected) {
                                        "추천 금융 앱 전체 해제"
                                    } else {
                                        "추천 금융 앱 전체 등록 (${recommendedFinanceApps.size}개)"
                                    }
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                recommendedFinanceApps.forEach { app ->
                                    val isChecked = app.packageName in selectedPackages
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isChecked) {
                                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                                } else {
                                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                                }
                                            )
                                            .clickable(enabled = !isStrictLocked) {
                                                selectedPackages = if (isChecked) {
                                                    selectedPackages - app.packageName
                                                } else {
                                                    selectedPackages + app.packageName
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                            .testTag("emergency_finance_rec_${app.packageName}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AppIconView(
                                            packageName = app.packageName,
                                            appName = app.appName,
                                            appsProvider = appsProvider,
                                            size = 30.dp
                                        )
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (isChecked) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.RadioButtonUnchecked
                                            },
                                            contentDescription = if (isChecked) "등록됨" else "미등록",
                                            tint = if (isChecked) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Additional manually selected non-finance apps
                if (customNonFinanceApps.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "직접 추가한 기타 허용 앱 (${customNonFinanceApps.size}개)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        customNonFinanceApps.forEach { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .clickable(enabled = !isStrictLocked) {
                                        selectedPackages = selectedPackages - app.packageName
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppIconView(
                                    packageName = app.packageName,
                                    appName = app.appName,
                                    appsProvider = appsProvider,
                                    size = 28.dp
                                )
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "등록됨",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showFullAppPicker = true },
                    enabled = !isStrictLocked,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emergency_pass_pick_other_apps_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("전체 앱에서 직접 선택 · 편집")
                }
            }
        },
        confirmButton = {
            if (!isStrictLocked) {
                Button(
                    onClick = { onSave(selectedPackages) },
                    modifier = Modifier.testTag("emergency_pass_manage_save_button")
                ) {
                    Text("저장 (${selectedPackages.size}개)")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("확인")
                }
            }
        },
        dismissButton = {
            if (!isStrictLocked) {
                TextButton(onClick = onDismiss) {
                    Text("취소")
                }
            }
        }
    )

    if (showFullAppPicker) {
        AppPickerSheet(
            installedApps = installedApps,
            isLoadingApps = isLoadingApps,
            initialSelection = selectedPackages,
            appsProvider = appsProvider,
            mode = AppPickerMode.EMERGENCY_PASS_APPS,
            onDismiss = { showFullAppPicker = false },
            onConfirm = { picked ->
                selectedPackages = picked
                showFullAppPicker = false
            }
        )
    }
}

@Composable
private fun EmergencyPassPickerDialog(
    blockedApps: List<InstalledAppInfo>,
    appsProvider: InstalledAppsProvider,
    cooldownMinutes: Int,
    onConfirm: (InstalledAppInfo, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPkg by remember { mutableStateOf(blockedApps.firstOrNull()?.packageName) }
    var selectedMinutes by remember { mutableIntStateOf(2) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
        },
        title = { Text("긴급 1회 일시 해제권") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "미리 등록한 해제권 허용 앱 중 현재 차단 중인 앱만 표시됩니다. 1개만 잠시 해제하고 만료 즉시 다시 잠급니다. (사용 후 ${cooldownMinutes}분 쿨다운)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1, 2, 3).forEach { min ->
                        FilterChip(
                            selected = selectedMinutes == min,
                            onClick = { selectedMinutes = min },
                            label = { Text("${min}분") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("emergency_pass_min_$min")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(blockedApps, key = { it.packageName }) { app ->
                        val isSelected = selectedPkg == app.packageName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedPkg = app.packageName }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppIconView(
                                packageName = app.packageName,
                                appName = app.appName,
                                appsProvider = appsProvider,
                                size = 34.dp
                            )
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "선택됨",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val chosen = blockedApps.firstOrNull { it.packageName == selectedPkg }
            Button(
                onClick = { if (chosen != null) onConfirm(chosen, selectedMinutes) },
                enabled = chosen != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier.testTag("emergency_pass_confirm_button")
            ) {
                Text("${selectedMinutes}분 해제")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}

/**
 * 1-tap notification shade Quick Settings tile banner for HomeScreen.
 */
@Composable
fun QuickSettingsTileBannerCard(
    onRequestAddQuickTile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_settings_tile_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("빠른 설정 타일", "Quick Settings Tile"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tr("알림바에서 1탭으로 차단 전환", "1-tap focus toggle in shade"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onRequestAddQuickTile,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("quick_settings_tile_add_button")
            ) {
                Text(tr("추가", "Add"))
            }
        }
    }
}

/**
 * Context-Aware Auto-Focus Triggers card for SchedulesScreen.
 */
@Composable
fun ContextTriggersCard(
    config: ContextTriggerConfigEntity,
    onUpdateConfig: (ContextTriggerConfigEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEn = isEnglishUi()
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("context_triggers_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = tr("상황별 자동 집중", "Auto-Focus Triggers"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }

            ContextTriggerRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = tr(
                    "야간 충전 시 (${config.chargingNightStartHour}:00~0${config.chargingNightEndHour}:00)",
                    "Night Charging (${config.chargingNightStartHour}:00–0${config.chargingNightEndHour}:00)"
                ),
                checked = config.triggerOnChargingAtNight,
                testTag = "trigger_charging_switch",
                onCheckedChange = {
                    onUpdateConfig(config.copy(triggerOnChargingAtNight = it))
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            ContextTriggerRow(
                icon = Icons.Rounded.Headphones,
                title = tr("이어폰 · 블루투스 연결 시", "When Earphones Connect"),
                checked = config.triggerOnEarphoneConnected,
                testTag = "trigger_earphone_switch",
                onCheckedChange = {
                    onUpdateConfig(config.copy(triggerOnEarphoneConnected = it))
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            ContextTriggerRow(
                icon = Icons.Rounded.Wifi,
                title = tr("Wi-Fi 연결 시", "When Wi-Fi Connects"),
                checked = config.triggerOnWifiConnected,
                testTag = "trigger_wifi_switch",
                onCheckedChange = {
                    onUpdateConfig(config.copy(triggerOnWifiConnected = it))
                }
            )

            if (config.hasAnyTriggerEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("자동 집중 시간", "Auto-Focus Duration"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CONTEXT_TRIGGER_DURATIONS.forEach { minutes ->
                            FilterChip(
                                selected = config.autoFocusDurationMinutes == minutes,
                                onClick = {
                                    onUpdateConfig(config.copy(autoFocusDurationMinutes = minutes))
                                },
                                label = { Text(if (isEn) "${minutes}m" else "${minutes}분") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trigger_duration_$minutes")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextTriggerRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = if (checked) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape,
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
