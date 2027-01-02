package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLaunchRoutineEntity
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.AppRoutineScheduler
import com.example.service.EarphoneAlarmDecisionEngine
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.tr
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
    uiState: FocusUiState
) {
    val chrome = LocalFocusChromePalette.current
    val nextPair = remember(uiState.appLaunchRoutines, uiState.nowMillis) {
        uiState.appLaunchRoutines
            .filter { it.isEnabled && it.hasValidTarget }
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
                        text = tr("예약 자동 실행 루틴", "Scheduled Routines"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = tr(
                            "잠금화면에서도 지정 시각에 앱·링크 실행",
                            "Auto-launch apps & links on schedule"
                        ),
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
                            val targetTitle = routine.displayTargetTitle
                            tr(
                                "다음 실행: $targetTitle ($timeText · $countdown)",
                                "Next: $targetTitle (%02d:%02d)".format(routine.hour, routine.minute)
                            )
                        } else {
                            tr("활성화된 루틴이 없습니다", "No active routines")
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
                        text = tr("잠금화면 실행 권한 필요", "Lock-screen permissions"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = tr("잠금 상태에서 자동 실행하려면 허용하세요.", "Allow to launch apps while locked."),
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
                        Text(tr("정확한 알람", "Exact Alarm"))
                    }
                }
                if (!overlayGranted) {
                    OutlinedButton(
                        onClick = onOpenOverlayPermissionSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("routine_overlay_perm_btn")
                    ) {
                        Text(tr("다른 앱 위에 표시", "Overlay"))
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

            // Target App or Link Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(contentAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (routine.isLinkRoutine) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    AppIconView(
                        packageName = routine.targetPackageName,
                        appName = routine.targetAppName,
                        appsProvider = appsProvider,
                        size = 42.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    val primaryTitle = routine.label.ifBlank { routine.displayTargetTitle }
                    val subtitle = if (routine.isLinkRoutine) {
                        routine.targetUrl
                    } else if (routine.label.isNotBlank() && routine.label != routine.displayTargetTitle) {
                        routine.displayTargetTitle
                    } else {
                        tr("자동 실행", "Auto-launch")
                    }
                    Text(
                        text = primaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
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
                if (routine.isLinkRoutine) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = tr("링크", "Link"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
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
                            text = if (routine.wakeScreenWhenLocked) {
                                tr("잠금화면 깨우고 실행", "Wake on lock")
                            } else {
                                tr("잠금 해제 후 실행", "After unlock")
                            },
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
                        text = if (routine.isRepeating) tr("반복", "Repeat") else tr("1회", "Once"),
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
                    Text(tr("지금 실행", "Run Now"), style = MaterialTheme.typography.labelMedium)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("app_routine_delete_${routine.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = tr("루틴 삭제", "Delete routine"),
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
    val chrome = LocalFocusChromePalette.current
    val defaultCal = remember {
        Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
    }

    var targetMode by remember(initialRoutine) {
        mutableStateOf(if (initialRoutine?.isLinkRoutine == true) 1 else 0) // 0 = App, 1 = Link
    }
    var selectedPkg by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.targetPackageName ?: "")
    }
    var selectedAppName by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.targetAppName ?: "")
    }
    var targetUrlInput by remember(initialRoutine) {
        mutableStateOf(initialRoutine?.targetUrl ?: "")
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

    val normalizedUrl = remember(targetUrlInput) {
        AppRoutineScheduler.normalizeRoutineUrl(targetUrlInput)
    }
    val showUrlError = targetMode == 1 && targetUrlInput.isNotBlank() && normalizedUrl == null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val isImeVisible = WindowInsets.isImeVisible
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        var isLabelFocused by remember { mutableStateOf(false) }
        var isUrlFocused by remember { mutableStateOf(false) }
        var wasImeVisible by remember { mutableStateOf(false) }
        val isAnyTextFieldFocused = isLabelFocused || isUrlFocused

        LaunchedEffect(isImeVisible) {
            if (wasImeVisible && !isImeVisible && isAnyTextFieldFocused) {
                focusManager.clearFocus(force = true)
            }
            wasImeVisible = isImeVisible
        }

        // Pressing Back while typing ONLY closes the keyboard & clears focus without closing the sheet.
        BackHandler(enabled = !showAppPicker) {
            if (isImeVisible || isAnyTextFieldFocused) {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialRoutine == null) {
                        tr("새 자동 실행 루틴", "New Routine")
                    } else {
                        tr("자동 실행 루틴 편집", "Edit Routine")
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("닫기", "Close"))
                }
            }

            // 0. Target Type Switcher (App vs Link)
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                SegmentedButton(
                    selected = targetMode == 0,
                    onClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                        targetMode = 0
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("routine_mode_app")
                ) {
                    Text(tr("앱 실행", "App"), fontWeight = FontWeight.SemiBold)
                }
                SegmentedButton(
                    selected = targetMode == 1,
                    onClick = {
                        targetMode = 1
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("routine_mode_link")
                ) {
                    Text(tr("링크 열기", "Link"), fontWeight = FontWeight.SemiBold)
                }
            }

            // 1. Target Picker (App or Link URL)
            if (targetMode == 0) {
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
                        .clickable {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            showAppPicker = true
                        }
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
                                text = if (selectedPkg.isNotBlank()) selectedAppName else tr("실행할 앱 선택", "Select App"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr("전체 ${installedApps.size}개 앱", "${installedApps.size} apps"),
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
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = targetUrlInput,
                        onValueChange = { targetUrlInput = it },
                        label = { Text(tr("자동 실행할 링크 (URL)", "URL to open")) },
                        placeholder = { Text("https://example.com") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (targetUrlInput.isNotEmpty()) {
                                IconButton(onClick = { targetUrlInput = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = tr("지우기", "Clear")
                                    )
                                }
                            }
                        },
                        isError = showUrlError,
                        supportingText = {
                            when {
                                showUrlError -> Text(
                                    tr("올바른 웹 주소를 입력하세요 (예: naver.com)", "Enter a valid web address (e.g. example.com)")
                                )
                                normalizedUrl != null -> Text(
                                    normalizedUrl,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isUrlFocused = it.isFocused }
                            .testTag("routine_url_input")
                    )
                }
            }

            // 2. Galaxy Clock-Style Wheel Time Picker + Repeat Days Card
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
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AlarmWheelTimePicker(
                        hour24 = hour,
                        minute = minute,
                        onTimeChange = { newHour, newMinute ->
                            hour = ((newHour % 24) + 24) % 24
                            minute = ((newMinute % 60) + 60) % 60
                        },
                        wheelKey = initialRoutine?.id ?: -1L,
                        darkHeroStyle = true,
                        testTagPrefix = "routine_picker"
                    )

                    // 3. Repeat Days (No days selected = One-time execution)
                    val isOneTime = selectedDays.isEmpty()
                    val isWeekdays = selectedDays == setOf(1, 2, 3, 4, 5)
                    val isEveryDay = selectedDays.size == 7
                    val isEn = isEnglishUi()
                    val repeatSummary = when {
                        isOneTime -> tr("일회성", "One-time")
                        isWeekdays -> tr("평일 반복", "Weekdays")
                        isEveryDay -> tr("매일 반복", "Every day")
                        else -> tr("매주 ${AppRoutineScheduler.formatDaysShort(selectedDays)}", "Weekly")
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = repeatSummary,
                                style = MaterialTheme.typography.labelLarge,
                                color = MintAccent,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RoutineRepeatPresetPill(
                                    label = tr("한 번", "Once"),
                                    selected = isOneTime,
                                    onClick = { selectedDays = emptySet() },
                                    testTag = "routine_repeat_once",
                                    modifier = Modifier.weight(1f)
                                )
                                RoutineRepeatPresetPill(
                                    label = tr("평일", "Weekdays"),
                                    selected = isWeekdays,
                                    onClick = { selectedDays = setOf(1, 2, 3, 4, 5) },
                                    testTag = "routine_repeat_weekdays",
                                    modifier = Modifier.weight(0.85f)
                                )
                                RoutineRepeatPresetPill(
                                    label = tr("매일", "Daily"),
                                    selected = isEveryDay,
                                    onClick = { selectedDays = setOf(1, 2, 3, 4, 5, 6, 7) },
                                    testTag = "routine_repeat_everyday",
                                    modifier = Modifier.weight(0.85f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val enDayLabels = mapOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")
                            DAY_OPTIONS.forEach { (dayInt, dayLabel) ->
                                val active = dayInt in selectedDays
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            selectedDays = if (active) {
                                                selectedDays - dayInt
                                            } else {
                                                selectedDays + dayInt
                                            }
                                        }
                                        .testTag("routine_day_$dayInt"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (active) MintAccent else Color.White.copy(alpha = 0.10f)
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (active) MintAccent else Color.White.copy(alpha = 0.20f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isEn) (enDayLabels[dayInt] ?: dayLabel) else dayLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color(0xFF061533) else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Label Input
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(tr("루틴 이름 (선택)", "Label (Optional)")) },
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
                    Text(
                        text = tr("화면 잠겨 있을 때도 실행", "Wake screen when locked"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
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
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("삭제", "Delete"))
                    }
                }
                val canSave = if (targetMode == 1) {
                    normalizedUrl != null
                } else {
                    selectedPkg.isNotBlank()
                }
                Button(
                    onClick = {
                        val saved = if (targetMode == 1) {
                            val validUrl = normalizedUrl ?: return@Button
                            val displayHost = AppRoutineScheduler.extractDisplayHost(validUrl)
                            (initialRoutine ?: AppLaunchRoutineEntity(
                                targetPackageName = "",
                                targetAppName = displayHost,
                                targetUrl = validUrl
                            )).copy(
                                label = label.trim(),
                                targetPackageName = "",
                                targetAppName = displayHost,
                                targetUrl = validUrl,
                                hour = hour,
                                minute = minute,
                                daysOfWeekCsv = selectedDays.sorted().joinToString(","),
                                isEnabled = true,
                                wakeScreenWhenLocked = wakeScreenOnLock
                            )
                        } else {
                            val resolvedName = selectedAppName.ifBlank { appsProvider.getAppLabel(selectedPkg) }
                            (initialRoutine ?: AppLaunchRoutineEntity(
                                targetPackageName = selectedPkg,
                                targetAppName = resolvedName,
                                targetUrl = ""
                            )).copy(
                                label = label.trim(),
                                targetPackageName = selectedPkg,
                                targetAppName = resolvedName,
                                targetUrl = "",
                                hour = hour,
                                minute = minute,
                                daysOfWeekCsv = selectedDays.sorted().joinToString(","),
                                isEnabled = true,
                                wakeScreenWhenLocked = wakeScreenOnLock
                            )
                        }
                        onSave(saved)
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("routine_editor_save_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("저장", "Save"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showAppPicker) {
        RoutineAppPickerSheet(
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
private fun RoutineRepeatPresetPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MintAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(48.dp)
            .border(
                width = 1.dp,
                color = if (selected) MintAccent else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MintAccent else Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private enum class RoutineAppFilterTab {
    ALL,
    DOWNLOADED,
    SYSTEM
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RoutineAppPickerSheet(
    installedApps: List<InstalledAppInfo>,
    selectedPackage: String,
    appsProvider: InstalledAppsProvider,
    onSelect: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(RoutineAppFilterTab.ALL) }

    val filtered = remember(installedApps, query, filterTab, selectedPackage) {
        val q = query.trim().lowercase()
        installedApps.filter { app ->
            val matchesTab = when (filterTab) {
                RoutineAppFilterTab.ALL -> true
                RoutineAppFilterTab.DOWNLOADED -> !app.isSystemApp
                RoutineAppFilterTab.SYSTEM -> app.isSystemApp
            }
            matchesTab && (
                q.isEmpty() ||
                    app.appName.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
                )
        }.sortedWith(
            compareByDescending<InstalledAppInfo> { it.packageName == selectedPackage }
                .thenBy { it.appName.lowercase() }
        )
    }

    LaunchedEffect(query, filterTab) {
        listState.scrollToItem(0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val isImeVisible = WindowInsets.isImeVisible
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        var isSearchFocused by remember { mutableStateOf(false) }
        var wasImeVisible by remember { mutableStateOf(false) }

        LaunchedEffect(isImeVisible) {
            if (wasImeVisible && !isImeVisible && isSearchFocused) {
                focusManager.clearFocus(force = true)
            }
            wasImeVisible = isImeVisible
        }

        BackHandler(enabled = true) {
            if (isImeVisible || isSearchFocused) {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
            } else {
                onDismiss()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("자동 실행할 앱 선택", "Select App"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "표시 중 ${filtered.size}개 / 전체 ${installedApps.size}개 앱",
                            "${filtered.size} of ${installedApps.size} apps"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("닫기", "Close"))
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(tr("앱 이름 또는 패키지명 검색…", "Search app name or package…")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("검색어 지우기", "Clear search"))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isSearchFocused = it.isFocused }
                    .testTag("routine_app_search_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterTab == RoutineAppFilterTab.ALL,
                        onClick = { filterTab = RoutineAppFilterTab.ALL },
                        label = { Text(tr("전체 (${installedApps.size})", "All (${installedApps.size})")) },
                        modifier = Modifier.testTag("routine_app_filter_all")
                    )
                }
                item {
                    val downloadedCount = remember(installedApps) { installedApps.count { !it.isSystemApp } }
                    FilterChip(
                        selected = filterTab == RoutineAppFilterTab.DOWNLOADED,
                        onClick = { filterTab = RoutineAppFilterTab.DOWNLOADED },
                        label = { Text(tr("다운로드 앱 ($downloadedCount)", "Downloaded ($downloadedCount)")) },
                        modifier = Modifier.testTag("routine_app_filter_downloaded")
                    )
                }
                item {
                    val systemCount = remember(installedApps) { installedApps.count { it.isSystemApp } }
                    FilterChip(
                        selected = filterTab == RoutineAppFilterTab.SYSTEM,
                        onClick = { filterTab = RoutineAppFilterTab.SYSTEM },
                        label = { Text(tr("기본 · 시스템 ($systemCount)", "System ($systemCount)")) },
                        modifier = Modifier.testTag("routine_app_filter_system")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tr("검색된 앱이 없습니다.", "No apps found."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    onSelect(appInfo)
                                }
                                .testTag("routine_pick_app_${appInfo.packageName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AppIconView(
                                    packageName = appInfo.packageName,
                                    appName = appInfo.appName,
                                    appsProvider = appsProvider,
                                    size = 40.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appInfo.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = appInfo.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "선택됨",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
