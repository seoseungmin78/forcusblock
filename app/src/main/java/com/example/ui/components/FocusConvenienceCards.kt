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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import com.example.service.SmartAppCategorizer
import com.example.ui.i18n.formatDurationLocalized
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.localizedName
import com.example.ui.i18n.tr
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
                val isEn = isEnglishUi()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRunning) {
                            "${tr("뽀모도로", "Pomodoro")} ${phase.localizedName()} (${uiState.pomodoro.currentCycle}/${uiState.pomodoro.totalCycles})"
                        } else {
                            tr("뽀모도로", "Pomodoro")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isRunning) {
                        Text(
                            text = if (isBreak) {
                                tr("휴식 중 · 종료 후 자동 차단", "On break · auto-resumes")
                            } else {
                                tr("집중 종료 후 ${uiState.pomodoro.breakMinutes}분 휴식", "${uiState.pomodoro.breakMinutes}m break next")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val isEn = isEnglishUi()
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
                            text = if (isEn) {
                                "${uiState.pomodoro.focusMinutes}m focus · ${uiState.pomodoro.breakMinutes}m break"
                            } else {
                                "${uiState.pomodoro.focusMinutes}분 집중 · ${uiState.pomodoro.breakMinutes}분 휴식"
                            },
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
                        Text(if (isLockedByStrict) tr("잠금됨", "Locked") else tr("종료", "Stop"))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        POMODORO_PRESETS.take(2).forEachIndexed { idx, preset ->
                            val chipLabel = if (isEn) {
                                "${preset.focusMinutes}/${preset.breakMinutes} · ${preset.cycles}x"
                            } else {
                                preset.label
                            }
                            FilterChip(
                                selected = selectedPresetIdx == idx,
                                onClick = { selectedPresetIdx = idx },
                                label = {
                                    Text(
                                        text = chipLabel,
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
                            val chipLabel = if (isEn) {
                                "${preset.focusMinutes}/${preset.breakMinutes} · ${preset.cycles}x"
                            } else {
                                preset.label
                            }
                            FilterChip(
                                selected = selectedPresetIdx == idx,
                                onClick = { selectedPresetIdx = idx },
                                label = {
                                    Text(
                                        text = chipLabel,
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
                val activeLabel = if (isEn) {
                    "${activePreset.focusMinutes}/${activePreset.breakMinutes} · ${activePreset.cycles}x"
                } else {
                    activePreset.label
                }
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
                        text = tr("뽀모도로 시작 ($activeLabel)", "Start Pomodoro ($activeLabel)"),
                        fontWeight = FontWeight.Bold
                    )
                }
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
