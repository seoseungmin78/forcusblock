package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppListMode
import com.example.data.local.BlockProfileEntity
import com.example.data.local.BlockTriggerType
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.ui.components.AlarmWheelTimePicker
import com.example.ui.components.AppPickerMode
import com.example.ui.components.AppPickerSheet
import com.example.ui.components.DurationWheelTimePicker
import com.example.ui.components.formatKoreanAmPmTime
import com.example.ui.components.formatScheduleDurationSummary
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorSheet(
    initialProfile: BlockProfileEntity?,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    globalAllowedPackages: Set<String>,
    appsProvider: InstalledAppsProvider,
    onDismiss: () -> Unit,
    onSave: (BlockProfileEntity) -> Unit,
    onDelete: ((BlockProfileEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initialProfile) { mutableStateOf(initialProfile?.name ?: "") }
    var triggerType by remember(initialProfile) {
        mutableStateOf(initialProfile?.parsedTriggerType ?: BlockTriggerType.SCHEDULE)
    }
    var listMode by remember(initialProfile) {
        mutableStateOf(initialProfile?.parsedListMode ?: AppListMode.BLOCKLIST)
    }
    var selectedPackages by remember(initialProfile) {
        mutableStateOf(initialProfile?.packageSet ?: emptySet())
    }
    var activeDays by remember(initialProfile) {
        mutableStateOf(initialProfile?.activeDays ?: setOf(1, 2, 3, 4, 5))
    }
    var startHour by remember(initialProfile) { mutableIntStateOf(initialProfile?.startHour ?: 9) }
    var startMinute by remember(initialProfile) { mutableIntStateOf(initialProfile?.startMinute ?: 0) }
    var endHour by remember(initialProfile) { mutableIntStateOf(initialProfile?.endHour ?: 18) }
    var endMinute by remember(initialProfile) { mutableIntStateOf(initialProfile?.endMinute ?: 0) }
    var dailyLimitMinutes by remember(initialProfile) {
        mutableIntStateOf(initialProfile?.dailyLimitMinutes ?: 30)
    }
    var editingStartEndpoint by remember(initialProfile) { mutableStateOf(true) }
    var showAppPicker by remember { mutableStateOf(false) }

    val isEditing = initialProfile != null && initialProfile.id != 0L
    val isAllowlist = listMode == AppListMode.ALLOWLIST
    val hasValidApps = isAllowlist || selectedPackages.isNotEmpty()
    val canSave = name.isNotBlank() && hasValidApps &&
        (triggerType == BlockTriggerType.DAILY_LIMIT || activeDays.isNotEmpty())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val isImeVisible = WindowInsets.isImeVisible
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        var isNameFocused by remember { mutableStateOf(false) }
        var wasImeVisible by remember { mutableStateOf(false) }

        LaunchedEffect(isImeVisible) {
            if (wasImeVisible && !isImeVisible && isNameFocused) {
                focusManager.clearFocus(force = true)
            }
            wasImeVisible = isImeVisible
        }

        BackHandler(enabled = !showAppPicker) {
            if (isImeVisible || isNameFocused) {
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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) {
                        stringResource(R.string.profile_editor_edit_title)
                    } else {
                        stringResource(R.string.profile_editor_new_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (onDelete != null && initialProfile != null) {
                    IconButton(
                        onClick = { onDelete(initialProfile) },
                        modifier = Modifier.testTag("profile_editor_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.profile_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.profile_name_label)) },
                placeholder = { Text(stringResource(R.string.profile_name_placeholder)) },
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
                    .onFocusChanged { isNameFocused = it.isFocused }
                    .testTag("profile_name_input")
            )

            // Trigger Type Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = triggerType == BlockTriggerType.SCHEDULE,
                    onClick = { triggerType = BlockTriggerType.SCHEDULE },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.profile_type_schedule)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_type_schedule_chip")
                )
                FilterChip(
                    selected = triggerType == BlockTriggerType.DAILY_LIMIT,
                    onClick = { triggerType = BlockTriggerType.DAILY_LIMIT },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.profile_type_daily_limit)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_type_limit_chip")
                )
            }

            // Blocklist vs Allowlist Mode Toggle
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "차단 방식",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = !isAllowlist,
                        onClick = { listMode = AppListMode.BLOCKLIST },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.list_mode_blocklist)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_mode_blocklist_chip")
                    )
                    FilterChip(
                        selected = isAllowlist,
                        onClick = { listMode = AppListMode.ALLOWLIST },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.list_mode_allowlist)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_mode_allowlist_chip")
                    )
                }
            }

            if (triggerType == BlockTriggerType.SCHEDULE) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "차단 시간대",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = formatScheduleDurationSummary(
                                        startHour = startHour,
                                        startMinute = startMinute,
                                        endHour = endHour,
                                        endMinute = endMinute
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Start & End Time Selector Tabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScheduleTimeEndpointCard(
                                label = "시작 시간",
                                hour = startHour,
                                minute = startMinute,
                                selected = editingStartEndpoint,
                                onClick = { editingStartEndpoint = true },
                                testTag = "schedule_start_time_card",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            ScheduleTimeEndpointCard(
                                label = "종료 시간",
                                hour = endHour,
                                minute = endMinute,
                                selected = !editingStartEndpoint,
                                onClick = { editingStartEndpoint = false },
                                testTag = "schedule_end_time_card",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Alarm-style Wheel Time Picker for active endpoint (Start or End)
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (editingStartEndpoint) "시작 시간 설정 중" else "종료 시간 설정 중",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                AlarmWheelTimePicker(
                                    hour24 = if (editingStartEndpoint) startHour else endHour,
                                    minute = if (editingStartEndpoint) startMinute else endMinute,
                                    wheelKey = if (editingStartEndpoint) "start" else "end",
                                    onTimeChange = { newHour, newMin ->
                                        if (editingStartEndpoint) {
                                            startHour = newHour
                                            startMinute = newMin
                                        } else {
                                            endHour = newHour
                                            endMinute = newMin
                                        }
                                    },
                                    testTagPrefix = if (editingStartEndpoint) "schedule_start_wheel" else "schedule_end_wheel"
                                )
                            }
                        }

                        // Quick Schedule Range Presets (1-tap common windows)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val presets = listOf(
                                Triple("업무 09~18", 9 to 0, 18 to 0),
                                Triple("야간 23~07", 23 to 0, 7 to 0),
                                Triple("오전 06~12", 6 to 0, 12 to 0),
                                Triple("종일 24시간", 0 to 0, 0 to 0)
                            )
                            presets.forEach { (presetLabel, startPair, endPair) ->
                                val isPresetActive = startHour == startPair.first &&
                                    startMinute == startPair.second &&
                                    endHour == endPair.first &&
                                    endMinute == endPair.second
                                Surface(
                                    color = if (isPresetActive) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPresetActive) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            startHour = startPair.first
                                            startMinute = startPair.second
                                            endHour = endPair.first
                                            endMinute = endPair.second
                                        }
                                        .testTag("schedule_preset_$presetLabel")
                                ) {
                                    Text(
                                        text = presetLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isPresetActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetActive) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        val dayPairs = listOf(
                            1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            dayPairs.forEach { (dayNum, dayText) ->
                                val isOn = dayNum in activeDays
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            activeDays = if (isOn) activeDays - dayNum else activeDays + dayNum
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isOn) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surface
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayText,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isOn) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "하루 허용 사용 시간",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = FocusRuleEvaluator.formatKoreanDuration(dailyLimitMinutes * 60_000L),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        DurationWheelTimePicker(
                            hours = dailyLimitMinutes / 60,
                            minutes = dailyLimitMinutes % 60,
                            seconds = 0,
                            maxHours = 12,
                            showSeconds = false,
                            onDurationChange = { h, m, _ ->
                                dailyLimitMinutes = (h * 60 + m).coerceIn(5, 720)
                            },
                            darkHeroStyle = false,
                            testTagPrefix = "daily_limit_picker"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(15 to "15분", 30 to "30분", 60 to "1시간", 120 to "2시간").forEach { (mins, text) ->
                                FilterChip(
                                    selected = dailyLimitMinutes == mins,
                                    onClick = { dailyLimitMinutes = mins },
                                    label = {
                                        Text(
                                            text = text,
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("daily_limit_preset_$mins")
                                )
                            }
                        }

                        Text(
                            text = if (isAllowlist) {
                                "허용 목록과 공통 예외에 없는 각 앱이 오늘 설정한 사용 시간에 도달하면 자정까지 차단됩니다."
                            } else {
                                "선택한 앱의 오늘 사용 시간이 한도에 도달하면 자정까지 자동으로 차단됩니다."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // App Selection Trigger
            OutlinedButton(
                onClick = { showAppPicker = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("profile_pick_apps_button")
            ) {
                Icon(
                    imageVector = if (isAllowlist) Icons.Rounded.CheckCircle else Icons.Rounded.Apps,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = when {
                        isAllowlist && selectedPackages.isEmpty() ->
                            "허용할 앱 선택하기 (선택 · 미선택 시 예외 외 전체 차단)"
                        isAllowlist ->
                            "허용된 앱 ${selectedPackages.size}개 변경하기"
                        selectedPackages.isEmpty() ->
                            "차단할 앱 선택하기 (필수)"
                        else ->
                            "차단 대상 앱 ${selectedPackages.size}개 변경하기"
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.profile_cancel))
                }
                Button(
                    onClick = {
                        onSave(
                            BlockProfileEntity(
                                id = initialProfile?.id ?: 0L,
                                name = name.trim(),
                                triggerType = triggerType.name,
                                listMode = listMode.name,
                                isEnabled = initialProfile?.isEnabled ?: true,
                                packageNamesCsv = selectedPackages.sorted().joinToString(","),
                                daysOfWeekCsv = activeDays.sorted().joinToString(","),
                                startHour = startHour,
                                startMinute = startMinute,
                                endHour = endHour,
                                endMinute = endMinute,
                                dailyLimitMinutes = dailyLimitMinutes,
                                createdAt = initialProfile?.createdAt ?: System.currentTimeMillis()
                            )
                        )
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("profile_save_button")
                ) {
                    Text(
                        text = stringResource(R.string.profile_save),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showAppPicker) {
        AppPickerSheet(
            installedApps = installedApps,
            isLoadingApps = isLoadingApps,
            initialSelection = selectedPackages,
            appsProvider = appsProvider,
            mode = if (isAllowlist) AppPickerMode.ALLOWLIST else AppPickerMode.BLOCKLIST,
            globalAllowedPackages = globalAllowedPackages,
            onDismiss = { showAppPicker = false },
            onConfirm = {
                selectedPackages = it
                showAppPicker = false
            }
        )
    }
}

@Composable
private fun ScheduleTimeEndpointCard(
    label: String,
    hour: Int,
    minute: Int,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatKoreanAmPmTime(hour, minute),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = FocusRuleEvaluator.formatTime(hour, minute),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
