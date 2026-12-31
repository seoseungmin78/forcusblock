package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.local.AppListMode
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.EarphoneAlarmEntity
import com.example.data.local.EarphoneTimerStateEntity
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.ui.components.AppIconView
import com.example.ui.components.ContextTriggersCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.FocusUiState
import com.example.ui.viewmodel.StopwatchUiState

private data class ProfileStarterTemplate(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val draft: BlockProfileEntity
)

@Composable
fun SchedulesScreen(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider,
    onSaveProfile: (BlockProfileEntity) -> Unit,
    onToggleProfile: (BlockProfileEntity, Boolean) -> Unit,
    onDeleteProfile: (BlockProfileEntity) -> Unit,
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
    onUpdateContextTriggers: (ContextTriggerConfigEntity) -> Unit = {},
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
    modifier: Modifier = Modifier
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    var editingProfile by remember { mutableStateOf<BlockProfileEntity?>(null) }
    var isEditorOpen by remember { mutableStateOf(false) }

    val templates = remember {
        listOf(
            ProfileStarterTemplate(
                title = "시험 집중",
                subtitle = "허용 앱 외 전체 차단",
                icon = Icons.Rounded.CheckCircle,
                draft = BlockProfileEntity(
                    name = "시험 집중",
                    triggerType = BlockTriggerType.SCHEDULE.name,
                    listMode = AppListMode.ALLOWLIST.name,
                    daysOfWeekCsv = "1,2,3,4,5,6,7",
                    startHour = 9,
                    startMinute = 0,
                    endHour = 22,
                    endMinute = 0
                )
            ),
            ProfileStarterTemplate(
                title = "오전 딥워크",
                subtitle = "평일 09:00 ~ 12:00",
                icon = Icons.Rounded.WorkOutline,
                draft = BlockProfileEntity(
                    name = "오전 딥워크",
                    triggerType = BlockTriggerType.SCHEDULE.name,
                    listMode = AppListMode.BLOCKLIST.name,
                    daysOfWeekCsv = "1,2,3,4,5",
                    startHour = 9,
                    startMinute = 0,
                    endHour = 12,
                    endMinute = 0
                )
            ),
            ProfileStarterTemplate(
                title = "수면 보호",
                subtitle = "매일 23:00 ~ 07:00",
                icon = Icons.Rounded.Bedtime,
                draft = BlockProfileEntity(
                    name = "수면 보호",
                    triggerType = BlockTriggerType.SCHEDULE.name,
                    listMode = AppListMode.BLOCKLIST.name,
                    daysOfWeekCsv = "1,2,3,4,5,6,7",
                    startHour = 23,
                    startMinute = 0,
                    endHour = 7,
                    endMinute = 0
                )
            ),
            ProfileStarterTemplate(
                title = "SNS 하루 30분",
                subtitle = "일일 사용 한도 30분",
                icon = Icons.Rounded.HourglassTop,
                draft = BlockProfileEntity(
                    name = "SNS 하루 30분",
                    triggerType = BlockTriggerType.DAILY_LIMIT.name,
                    listMode = AppListMode.BLOCKLIST.name,
                    dailyLimitMinutes = 30
                )
            )
        )
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Shared Header + Feature Switcher (차단 일정·제한 | 이어폰 알람)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (selectedSection == 0) {
                        stringResource(R.string.schedules_title)
                    } else {
                        "알람 · 타이머 · 앱 루틴"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (selectedSection == 0) {
                        stringResource(R.string.schedules_subtitle)
                    } else {
                        "이어폰 알람·타이머·스톱워치와 정시 자동 앱 실행 루틴을 한곳에서 관리합니다"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                SegmentedButton(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        SegmentedButtonDefaults.Icon(active = selectedSection == 0) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    modifier = Modifier.testTag("schedules_segment_rules")
                ) {
                    Text(
                        text = "차단 일정 (${uiState.profiles.size})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SegmentedButton(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        SegmentedButtonDefaults.Icon(active = selectedSection == 1) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    modifier = Modifier.testTag("schedules_segment_alarms")
                ) {
                    val hasActiveTimer = uiState.earphoneTimer.isCurrentlyRunning(uiState.nowMillis)
                    Text(
                        text = if (hasActiveTimer) {
                            "이어폰 알람·타이머 ●"
                        } else {
                            "이어폰 알람·타이머"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (selectedSection == 1) {
            EarphoneAlarmsScreen(
                uiState = uiState,
                appsProvider = appsProvider,
                onAddAlarm = onAddAlarm,
                onEditAlarm = onEditAlarm,
                onToggleAlarm = onToggleAlarm,
                onDeleteAlarm = onDeleteAlarm,
                onTestRingAlarm = onTestRingAlarm,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                onSaveRoutine = onSaveRoutine,
                onToggleRoutine = onToggleRoutine,
                onDeleteRoutine = onDeleteRoutine,
                onTestRunRoutine = onTestRunRoutine,
                stopwatchState = stopwatchState,
                onStartTimer = onStartTimer,
                onPauseTimer = onPauseTimer,
                onResumeTimer = onResumeTimer,
                onAddTimerTime = onAddTimerTime,
                onResetTimer = onResetTimer,
                onUpdateTimerPrefs = onUpdateTimerPrefs,
                onTestRingTimer = onTestRingTimer,
                onToggleStopwatch = onToggleStopwatch,
                onRecordStopwatchLap = onRecordStopwatchLap,
                onResetStopwatch = onResetStopwatch,
                showHeader = false,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 8.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
            // Context-Aware Auto-Focus Triggers Card (Zero Location Permission)
            item {
                ContextTriggersCard(
                    config = uiState.contextTriggers,
                    onUpdateConfig = onUpdateContextTriggers
                )
            }

            // Starter Templates Strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.schedules_templates_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(templates) { tpl ->
                            val isAllowTpl = tpl.draft.parsedListMode == AppListMode.ALLOWLIST
                            Surface(
                                color = if (isAllowTpl) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .clickable {
                                        editingProfile = tpl.draft
                                        isEditorOpen = true
                                    }
                                    .testTag("template_card_${tpl.title}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = tpl.icon,
                                        contentDescription = null,
                                        tint = if (isAllowTpl) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = tpl.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = tpl.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.profiles.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = stringResource(R.string.schedules_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.schedules_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(uiState.profiles, key = { it.id }) { profile ->
                    val isCurrentlyActive = FocusRuleEvaluator.isProfileCurrentlyActive(
                        profile,
                        uiState.nowMillis
                    )
                    val lockedByStrict = profile.isEnabled &&
                        uiState.isStrictModeLocked &&
                        uiState.strictMode.lockProfiles

                    ProfileItemCard(
                        profile = profile,
                        isCurrentlyActive = isCurrentlyActive,
                        lockedByStrict = lockedByStrict,
                        appsProvider = appsProvider,
                        onToggle = { enabled -> onToggleProfile(profile, enabled) },
                        onClick = {
                            editingProfile = profile
                            isEditorOpen = true
                        }
                    )
                }
            }
        }

                ExtendedFloatingActionButton(
                    onClick = {
                        editingProfile = null
                        isEditorOpen = true
                    },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.schedules_add)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                        .testTag("add_profile_fab")
                )
            }
        }
    }

    if (isEditorOpen) {
        ProfileEditorSheet(
            initialProfile = editingProfile,
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            globalAllowedPackages = uiState.globalAllowlist.allowedPackages,
            appsProvider = appsProvider,
            onDismiss = { isEditorOpen = false },
            onSave = { updated ->
                onSaveProfile(updated)
                isEditorOpen = false
            },
            onDelete = { target ->
                onDeleteProfile(target)
                isEditorOpen = false
            }
        )
    }
}

@Composable
private fun ProfileItemCard(
    profile: BlockProfileEntity,
    isCurrentlyActive: Boolean,
    lockedByStrict: Boolean,
    appsProvider: InstalledAppsProvider,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val packages = remember(profile.packageNamesCsv) { profile.packageSet.toList() }
    val daySummary = remember(profile.daysOfWeekCsv) { formatDaysSummary(profile.activeDays) }
    val isAllowlist = profile.parsedListMode == AppListMode.ALLOWLIST

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("profile_card_${profile.id}")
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (profile.parsedTriggerType == BlockTriggerType.SCHEDULE) {
                                    stringResource(R.string.profile_type_schedule)
                                } else {
                                    stringResource(R.string.profile_type_daily_limit)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            color = if (isAllowlist) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isAllowlist) {
                                    stringResource(R.string.list_mode_allowlist_badge)
                                } else {
                                    stringResource(R.string.list_mode_blocklist_badge)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isAllowlist) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (isCurrentlyActive) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "적용 중",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (lockedByStrict) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "엄격 모드 잠김",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (profile.parsedTriggerType == BlockTriggerType.SCHEDULE) {
                            "${FocusRuleEvaluator.formatTime(profile.startHour, profile.startMinute)} ~ ${
                                FocusRuleEvaluator.formatTime(profile.endHour, profile.endMinute)
                            } · $daySummary"
                        } else {
                            "일일 허용 ${FocusRuleEvaluator.formatKoreanDuration(profile.dailyLimitMinutes * 60_000L)} 초과 시 차단"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = profile.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("profile_switch_${profile.id}")
                )
            }

            if (packages.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isAllowlist) "허용" else "차단",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isAllowlist) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        fontWeight = FontWeight.Bold
                    )
                    packages.take(6).forEach { pkg ->
                        AppIconView(
                            packageName = pkg,
                            appName = appsProvider.getAppLabel(pkg),
                            appsProvider = appsProvider,
                            size = 30.dp
                        )
                    }
                    if (packages.size > 6) {
                        Text(
                            text = "+${packages.size - 6}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (isAllowlist) {
                Text(
                    text = "공통 예외 앱을 제외한 모든 앱 차단",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

private fun formatDaysSummary(days: Set<Int>): String {
    if (days.size == 7) return "매일"
    if (days == setOf(1, 2, 3, 4, 5)) return "평일"
    if (days == setOf(6, 7)) return "주말"
    val labels = mapOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
    return days.sorted().mapNotNull { labels[it] }.joinToString(" ")
}
