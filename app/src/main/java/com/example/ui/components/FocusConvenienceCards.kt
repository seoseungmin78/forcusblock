package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.local.ContextTriggerConfigEntity
import com.example.data.local.PomodoroPhase
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.FocusUiState

private data class PomodoroPreset(
    val label: String,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val cycles: Int
)

private val POMODORO_PRESETS = listOf(
    PomodoroPreset("25/5 · 4세트", 25, 5, 4),
    PomodoroPreset("50/10 · 2세트", 50, 10, 2),
    PomodoroPreset("45/10 · 3세트", 45, 10, 3),
    PomodoroPreset("15/3 · 4세트", 15, 3, 4)
)

private val CONTEXT_TRIGGER_DURATIONS = listOf(25, 45, 60, 90)

/**
 * Pomodoro Focus -> Break -> Focus cycle card for the Quick Block screen.
 */
@Composable
fun PomodoroRoutineCard(
    uiState: FocusUiState,
    onStartPomodoro: (focusMinutes: Int, breakMinutes: Int, totalCycles: Int) -> Unit,
    onStopPomodoro: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPresetIdx by rememberSaveable { mutableIntStateOf(0) }
    val isRunning = uiState.isPomodoroRunning
    val phase = uiState.pomodoro.parsedPhase
    val isBreak = isRunning && phase == PomodoroPhase.BREAK
    val isLockedByStrict = uiState.isStrictModeLocked && uiState.strictMode.lockQuickBlock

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
                            "뽀모도로 ${phase.displayName} (${uiState.pomodoro.currentCycle}/${uiState.pomodoro.totalCycles}세트)"
                        } else {
                            "뽀모도로 집중·휴식 사이클"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            isBreak -> "휴식 중에는 앱 차단이 잠시 풀리고 끝나면 자동으로 다시 차단됩니다"
                            isRunning -> "집중 시간이 끝나면 자동으로 ${uiState.pomodoro.breakMinutes}분 휴식으로 전환됩니다"
                            else -> "집중과 자동 휴식을 반복해 무리 없이 긴 작업을 완주하세요"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                        Text(
                            text = "${uiState.pomodoro.focusMinutes}분 집중 · ${uiState.pomodoro.breakMinutes}분 휴식",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onStopPomodoro,
                        enabled = !isLockedByStrict,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("pomodoro_stop_button")
                    ) {
                        Icon(
                            imageVector = if (isLockedByStrict) Icons.Rounded.Lock else Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isLockedByStrict) "잠금됨" else "루틴 종료")
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        POMODORO_PRESETS.take(2).forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = selectedPresetIdx == idx,
                                onClick = { selectedPresetIdx = idx },
                                label = {
                                    Text(
                                        text = preset.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pomodoro_preset_$idx")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        POMODORO_PRESETS.drop(2).forEachIndexed { offset, preset ->
                            val idx = offset + 2
                            FilterChip(
                                selected = selectedPresetIdx == idx,
                                onClick = { selectedPresetIdx = idx },
                                label = {
                                    Text(
                                        text = preset.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pomodoro_preset_$idx")
                            )
                        }
                    }
                }

                val activePreset = POMODORO_PRESETS[selectedPresetIdx]
                Button(
                    onClick = {
                        onStartPomodoro(
                            activePreset.focusMinutes,
                            activePreset.breakMinutes,
                            activePreset.cycles
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pomodoro_start_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "뽀모도로 시작 (${activePreset.label})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * 1-time Emergency Temporary Unlock Pass card (with cooldown) for bank/auth/urgent apps.
 */
@Composable
fun EmergencyPassCard(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider,
    onActivateEmergencyPass: (packageName: String, appName: String, durationMinutes: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPickerDialog by remember { mutableStateOf(false) }

    val pass = uiState.emergencyPass
    val isPassActive = pass.isAnyPassActive(uiState.nowMillis)
    val isInCooldown = pass.isInCooldown(uiState.nowMillis)

    val currentlyBlockedApps = remember(
        uiState.installedApps,
        uiState.quickBlock,
        uiState.profiles,
        uiState.globalAllowlist,
        uiState.emergencyPass,
        uiState.nowMillis
    ) {
        uiState.installedApps.filter { uiState.isPackageCurrentlyBlocked(it.packageName) }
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

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isPassActive ->
                            "'${pass.activeAppName}' 긴급 해제 중 · ${FocusRuleEvaluator.formatDurationHms(pass.remainingPassMillis(uiState.nowMillis))}"
                        isInCooldown ->
                            "긴급 해제권 쿨다운 · ${FocusRuleEvaluator.formatKoreanDuration(pass.remainingCooldownMillis(uiState.nowMillis))} 남음"
                        else ->
                            "긴급 1회 일시 해제권"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        isPassActive -> "시간이 끝나면 자동으로 다시 차단되며 ${pass.cooldownMinutes}분 쿨다운이 적용됩니다"
                        isInCooldown -> "남용 방지를 위해 쿨다운이 끝나면 다시 사용할 수 있습니다"
                        currentlyBlockedApps.isEmpty() -> "차단 중인 앱이 있을 때 결제·인증 앱 1개만 1~3분간 임시 허용합니다"
                        else -> "현재 차단 중인 ${currentlyBlockedApps.size}개 앱 중 1개만 1~3분간 안전하게 잠금 해제"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = { showPickerDialog = true },
                enabled = !isPassActive && !isInCooldown && currentlyBlockedApps.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("emergency_pass_open_button")
            ) {
                Text(
                    when {
                        isPassActive -> "사용 중"
                        isInCooldown -> "대기"
                        else -> "해제권"
                    }
                )
            }
        }
    }

    if (showPickerDialog) {
        EmergencyPassPickerDialog(
            blockedApps = currentlyBlockedApps,
            appsProvider = appsProvider,
            cooldownMinutes = pass.cooldownMinutes,
            onConfirm = { app, minutes ->
                showPickerDialog = false
                onActivateEmergencyPass(app.packageName, app.appName, minutes)
            },
            onDismiss = { showPickerDialog = false }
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
                    text = "선택한 앱 1개만 잠시 차단을 해제하고 만료 즉시 다시 잠급니다. (사용 후 ${cooldownMinutes}분 쿨다운)",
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
                    text = "상단 빠른 설정 타일 (1탭 시작)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "앱을 열지 않고 상단 알림바를 내려 '포커스 집중' 버튼 한 번으로 차단을 켜고 끕니다",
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
                Text("타일 추가")
            }
        }
    }
}

/**
 * Zero-location-permission Context-Aware Auto-Focus Triggers card for SchedulesScreen.
 */
@Composable
fun ContextTriggersCard(
    config: ContextTriggerConfigEntity,
    onUpdateConfig: (ContextTriggerConfigEntity) -> Unit,
    modifier: Modifier = Modifier
) {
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
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "상황별 자동 집중 트리거",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "위치 권한 없이 충전·이어폰·Wi-Fi 신호만으로 배터리를 아끼며 자동 시작합니다",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ContextTriggerRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "취침 충전 시작 시 (${config.chargingNightStartHour}:00~0${config.chargingNightEndHour}:00)",
                subtitle = "야간에 충전기를 꽂으면 빠른 집중 모드를 자동 시작",
                checked = config.triggerOnChargingAtNight,
                testTag = "trigger_charging_switch",
                onCheckedChange = {
                    onUpdateConfig(config.copy(triggerOnChargingAtNight = it))
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            ContextTriggerRow(
                icon = Icons.Rounded.Headphones,
                title = "이어폰 · 블루투스 연결 시",
                subtitle = "공부·출근길 이어폰을 꽂는 순간 자동 집중 시작",
                checked = config.triggerOnEarphoneConnected,
                testTag = "trigger_earphone_switch",
                onCheckedChange = {
                    onUpdateConfig(config.copy(triggerOnEarphoneConnected = it))
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            ContextTriggerRow(
                icon = Icons.Rounded.Wifi,
                title = "Wi-Fi 연결 시",
                subtitle = "도서관·사무실 등 Wi-Fi에 연결되면 자동으로 집중 시작",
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
                        text = "자동 집중 유지 시간 (15분 재트리거 방지 쿨다운 포함)",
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
                                label = { Text("${minutes}분") },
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
    subtitle: String,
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
            modifier = Modifier.size(36.dp)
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
