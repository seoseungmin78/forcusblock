package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.AppRoutineScheduler
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.viewmodel.FocusUiState
import java.util.Calendar

private val DAY_OPTIONS = listOf(
    1 to "월",
    2 to "화",
    3 to "수",
    4 to "목",
    5 to "금",
    6 to "토",
    7 to "일"
)

@Composable
fun AppLaunchRoutineHeroCard(
    uiState: FocusUiState,
    onAddRoutine: () -> Unit
) {
    val chrome = LocalFocusChromePalette.current
    val nextPair = remember(uiState.appLaunchRoutines, uiState.nowMillis) {
        uiState.appLaunchRoutines
            .filter { it.isEnabled && it.targetPackageName.isNotBlank() }
            .map { it to AppRoutineScheduler.computeNextTriggerMillis(it, uiState.nowMillis) }
            .minByOrNull { it.second }
    }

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
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "예약 앱 자동 실행 루틴",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "지정한 시간에 화면이 잠겨 있어도 화면을 깨워 원하는 앱을 자동으로 실행합니다",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.76f)
                    )
                }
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
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (nextPair != null) MintAccent else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (nextPair != null) {
                            val (routine, triggerMs) = nextPair
                            val timeText = EarphoneAlarmDecisionEngine.formatFullKoreanTime(
                                routine.hour,
                                routine.minute
                            )
                            val countdown = EarphoneAlarmDecisionEngine.formatCountdownUntil(
                                triggerMs,
                                uiState.nowMillis
                            )
                            "다음 실행: ${routine.targetAppName} ($timeText · $countdown)"
                        } else {
                            "활성화된 자동 실행 루틴이 없습니다. 아래에서 새 루틴을 추가해 보세요."
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (uiState.appLaunchRoutines.isEmpty()) {
                Button(
                    onClick = onAddRoutine,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("routine_hero_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("첫 자동 실행 루틴 만들기", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AppLaunchRoutinePermissionBanner(
    canScheduleExactAlarms: Boolean,
    overlayGranted: Boolean,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit
) {
    if (canScheduleExactAlarms && overlayGranted) return

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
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
                        text = "잠금화면 자동 실행 권장 권한",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = "화면이 꺼져 있을 때도 백그라운드에서 앱을 즉시 열려면 아래 권한을 허용해 주세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!canScheduleExactAlarms) {
                    OutlinedButton(
                        onClick = onOpenExactAlarmSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("routine_exact_alarm_perm_btn")
                    ) {
                        Text("정확한 알람 허용")
                    }
                }
                if (!overlayGranted) {
                    OutlinedButton(
                        onClick = onOpenOverlayPermissionSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("routine_overlay_perm_btn")
                    ) {
                        Text("다른 앱 위에 표시 허용")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppLaunchRoutineCard(
    routine: AppLaunchRoutineEntity,
    appsProvider: InstalledAppsProvider,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onTestRun: () -> Unit
) {
    val contentAlpha = if (routine.isEnabled) 1f else 0.56f
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (routine.isEnabled) 2.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("app_routine_card_${routine.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        text = EarphoneAlarmDecisionEngine.formatAmPm(routine.hour),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = EarphoneAlarmDecisionEngine.formatTime12Digits(routine.hour, routine.minute),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp
                        )
                    )
                }

                Switch(
                    checked = routine.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("app_routine_switch_${routine.id}")
                )
            }

            // Target App Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(contentAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconView(
                    packageName = routine.targetPackageName,
                    appName = routine.targetAppName,
                    appsProvider = appsProvider,
                    size = 42.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = routine.label.ifBlank { routine.targetAppName },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (routine.label.isNotBlank() && routine.label != routine.targetAppName) {
                            "${routine.targetAppName} 자동 실행"
                        } else {
                            "지정 시각에 자동 실행"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = AppRoutineScheduler.formatDaysShort(routine.daysOfWeek),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.alpha(contentAlpha)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (routine.wakeScreenWhenLocked) "잠금화면 깨우고 실행" else "잠금 해제 후 실행",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (routine.isRepeating) "반복 루틴" else "1회 자동 실행",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTestRun,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("app_routine_test_${routine.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("지금 실행 테스트", style = MaterialTheme.typography.labelMedium)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("app_routine_delete_${routine.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "루틴 삭제",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppRoutineEditorSheet(
    initialRoutine: AppLaunchRoutineEntity?,
    installedApps: List<InstalledAppInfo>,
    appsProvider: InstalledAppsProvider,
    onDismiss: () -> Unit,
    onSave: (AppLaunchRoutineEntity) -> Unit,
    onDelete: ((AppLaunchRoutineEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultCal = remember {
        Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
    }

    var selectedPkg by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.targetPackageName ?: "")
    }
    var selectedAppName by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.targetAppName ?: "")
    }
    var label by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.label ?: "")
    }
    var hour by remember(initialRoutine) {
        mutableIntStateOf(initialRoutine?.hour ?: defaultCal.get(Calendar.HOUR_OF_DAY))
    }
    var minute by remember(initialRoutine) {
        mutableIntStateOf(initialRoutine?.minute ?: defaultCal.get(Calendar.MINUTE))
    }
    var selectedDays by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.daysOfWeek ?: emptySet())
    }
    var wakeScreenOnLock by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.wakeScreenWhenLocked ?: true)
    }
    var showAppPicker by remember { mutableStateOf(false) }

    val isPm = hour >= 12
    val displayHour12 = when (val h = hour % 12) {
        0 -> 12
        else -> h
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialRoutine == null) "새 앱 자동 실행 루틴" else "앱 자동 실행 루틴 편집",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "닫기")
                }
            }

            // 1. Target App Picker Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (selectedPkg.isNotBlank()) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { showAppPicker = true }
                    .testTag("routine_pick_app_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedPkg.isNotBlank()) {
                        AppIconView(
                            packageName = selectedPkg,
                            appName = selectedAppName,
                            appsProvider = appsProvider,
                            size = 44.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedPkg.isNotBlank()) selectedAppName else "자동 실행할 앱 선택",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (selectedPkg.isNotBlank()) {
                                "탭하여 다른 앱으로 변경"
                            } else {
                                "시간이 되면 자동으로 열릴 앱을 고르세요"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Time Picker Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !isPm,
                                onClick = { if (hour >= 12) hour -= 12 },
                                label = { Text("오전") },
                                modifier = Modifier.testTag("routine_time_am")
                            )
                            FilterChip(
                                selected = isPm,
                                onClick = { if (hour < 12) hour += 12 },
                                label = { Text("오후") },
                                modifier = Modifier.testTag("routine_time_pm")
                            )
                        }

                        // Hour Stepper
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { hour = (hour + 1) % 24 },
                                modifier = Modifier.testTag("routine_hour_up")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "시 증가")
                            }
                            Text(
                                text = "%02d".format(displayHour12),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            IconButton(
                                onClick = { hour = (hour + 23) % 24 },
                                modifier = Modifier.testTag("routine_hour_down")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "시 감소")
                            }
                        }

                        Text(
                            text = ":",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        // Minute Stepper
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { minute = (minute + 1) % 60 },
                                modifier = Modifier.testTag("routine_min_up")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "분 증가")
                            }
                            Text(
                                text = "%02d".format(minute),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            IconButton(
                                onClick = { minute = (minute + 59) % 60 },
                                modifier = Modifier.testTag("routine_min_down")
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "분 감소")
                            }
                        }
                    }

                    // Quick Time Presets
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            7 to 0,
                            8 to 30,
                            9 to 0,
                            12 to 0,
                            18 to 0,
                            22 to 0
                        ).forEach { (presetH, presetM) ->
                            FilterChip(
                                selected = hour == presetH && minute == presetM,
                                onClick = {
                                    hour = presetH
                                    minute = presetM
                                },
                                label = { Text("%02d:%02d".format(presetH, presetM)) }
                            )
                        }
                    }
                }
            }

            // 3. Repeat Days
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "반복 요일",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { selectedDays = emptySet() }) { Text("한 번") }
                        TextButton(onClick = { selectedDays = setOf(1, 2, 3, 4, 5) }) { Text("평일") }
                        TextButton(onClick = { selectedDays = setOf(1, 2, 3, 4, 5, 6, 7) }) { Text("매일") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DAY_OPTIONS.forEach { (dayInt, dayLabel) ->
                        val active = dayInt in selectedDays
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .clickable {
                                    selectedDays = if (active) selectedDays - dayInt else selectedDays + dayInt
                                }
                                .testTag("routine_day_$dayInt"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            // 4. Label Input
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("루틴 이름 (선택)") },
                placeholder = { Text("예: 출석 체크 앱 자동 열기, 아침 영어 공부") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("routine_label_input")
            )

            // 5. Lockscreen Wake Option
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "화면 잠겨 있을 때도 자동 실행",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "지정 시각에 화면을 자동으로 켜고 잠금 해제 즉시 대상 앱을 실행합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = wakeScreenOnLock,
                        onCheckedChange = { wakeScreenOnLock = it },
                        modifier = Modifier.testTag("routine_wake_lock_switch")
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialRoutine != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialRoutine) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("routine_editor_delete_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "삭제")
                    }
                }
                Button(
                    onClick = {
                        val resolvedName = selectedAppName.ifBlank { appsProvider.getAppLabel(selectedPkg) }
                        val saved = (initialRoutine ?: AppLaunchRoutineEntity(
                            targetPackageName = selectedPkg,
                            targetAppName = resolvedName
                        )).copy(
                            label = label.trim(),
                            targetPackageName = selectedPkg,
                            targetAppName = resolvedName,
                            hour = hour,
                            minute = minute,
                            daysOfWeekCsv = selectedDays.sorted().joinToString(","),
                            isEnabled = true,
                            wakeScreenWhenLocked = wakeScreenOnLock
                        )
                        onSave(saved)
                    },
                    enabled = selectedPkg.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("routine_editor_save_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("루틴 저장", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showAppPicker) {
        SingleAppPickerDialog(
            installedApps = installedApps,
            selectedPackage = selectedPkg,
            appsProvider = appsProvider,
            onSelect = { appInfo ->
                selectedPkg = appInfo.packageName
                selectedAppName = appInfo.appName
                if (label.isBlank()) {
                    label = "${appInfo.appName} 자동 실행"
                }
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false }
        )
    }
}

@Composable
private fun SingleAppPickerDialog(
    installedApps: List<InstalledAppInfo>,
    selectedPackage: String,
    appsProvider: InstalledAppsProvider,
    onSelect: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("자동 실행할 앱 선택") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("앱 이름 검색…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("routine_app_search_input")
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "검색된 앱이 없습니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { appInfo ->
                            val isSelected = appInfo.packageName == selectedPackage
                            Surface(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelect(appInfo) }
                                    .testTag("routine_pick_app_${appInfo.packageName}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AppIconView(
                                        packageName = appInfo.packageName,
                                        appName = appInfo.appName,
                                        appsProvider = appsProvider,
                                        size = 36.dp
                                    )
                                    Text(
                                        text = appInfo.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "선택됨",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}
