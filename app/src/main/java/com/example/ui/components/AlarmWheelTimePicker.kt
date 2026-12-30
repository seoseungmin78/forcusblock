package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private enum class WheelFocusField {
    HOUR,
    MINUTE,
    SECOND
}

/**
 * Converts a 12-hour clock value (1..12) + AM/PM flag into a 24-hour clock value (0..23).
 */
fun toHour24(hour12: Int, isPm: Boolean): Int {
    val normalized = ((hour12 - 1) % 12 + 12) % 12 + 1
    return when {
        !isPm && normalized == 12 -> 0
        !isPm -> normalized
        isPm && normalized == 12 -> 12
        else -> normalized + 12
    }
}

/**
 * Converts a 24-hour value (0..23) to a 12-hour display value (1..12).
 */
fun toHour12(hour24: Int): Int {
    val normalized = ((hour24 % 24) + 24) % 24
    return when (val h = normalized % 12) {
        0 -> 12
        else -> h
    }
}

/**
 * Formats a 24-hour time into Korean AM/PM display, e.g. "오전 09:00" or "오후 11:30".
 */
fun formatKoreanAmPmTime(hour24: Int, minute: Int): String {
    val normalizedHour = ((hour24 % 24) + 24) % 24
    val normalizedMinute = ((minute % 60) + 60) % 60
    val period = if (normalizedHour >= 12) "오후" else "오전"
    val hour12 = toHour12(normalizedHour)
    return String.format(Locale.US, "%s %02d:%02d", period, hour12, normalizedMinute)
}

/**
 * Formats the schedule duration between start and end times, supporting overnight and 24-hour windows.
 */
fun formatScheduleDurationSummary(
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int
): String {
    val startTotal = startHour * 60 + startMinute
    val endTotal = endHour * 60 + endMinute
    if (startTotal == endTotal) {
        return "하루 종일 · 24시간"
    }
    val overnight = endTotal < startTotal
    val durationMinutes = if (overnight) (1440 - startTotal) + endTotal else endTotal - startTotal
    val hours = durationMinutes / 60
    val mins = durationMinutes % 60
    val durationText = when {
        hours > 0 && mins > 0 -> "${hours}시간 ${mins}분"
        hours > 0 -> "${hours}시간"
        else -> "${mins}분"
    }
    return if (overnight) "자정 넘김 · $durationText" else "총 $durationText"
}

/**
 * Galaxy Clock-style infinite-scrolling wheel time picker (AM/PM + Hour 1..12 + Minute 00..59)
 * with haptic ticks. Tapping the centered hour/minute opens numeric keyboard input immediately;
 * pressing Back or Done closes the keyboard and returns cleanly to the wheel state.
 */
@Composable
fun AlarmWheelTimePicker(
    hour24: Int,
    minute: Int,
    onTimeChange: (hour24: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
    wheelKey: Any = Unit,
    darkHeroStyle: Boolean = false,
    showQuickMinuteChips: Boolean = true,
    testTagPrefix: String = "time_wheel"
) {
    val normalizedHour24 = ((hour24 % 24) + 24) % 24
    val normalizedMinute = ((minute % 60) + 60) % 60
    val isPm = normalizedHour24 >= 12
    val hour12 = toHour12(normalizedHour24)

    val latestHour24 by rememberUpdatedState(normalizedHour24)
    val latestMinute by rememberUpdatedState(normalizedMinute)
    val latestIsPm by rememberUpdatedState(isPm)
    val latestOnTimeChange by rememberUpdatedState(onTimeChange)

    var useKeyboardInput by remember { mutableStateOf(false) }
    var focusedField by remember { mutableStateOf(WheelFocusField.HOUR) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val primaryTextColor = if (darkHeroStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedTextColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.40f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val highlightBandColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
    }
    val chipContainerColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val chipTextColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val consumeVerticalScroll = rememberWheelNestedScrollConsumer()

    val openKeyboard: (WheelFocusField) -> Unit = { field ->
        focusedField = field
        useKeyboardInput = true
    }

    val closeKeyboardAndReturnToWheel: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        useKeyboardInput = false
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PickerModeHeaderRow(
            useKeyboardInput = useKeyboardInput,
            hintWheel = "휠로 돌리거나 숫자를 눌러 키보드 입력",
            hintKeyboard = "입력 후 완료 또는 뒤로가기를 누르면 휠로 돌아갑니다",
            darkHeroStyle = darkHeroStyle,
            accentColor = accentColor,
            chipContainerColor = chipContainerColor,
            onToggleMode = {
                if (useKeyboardInput) {
                    closeKeyboardAndReturnToWheel()
                } else {
                    openKeyboard(WheelFocusField.HOUR)
                }
            },
            testTag = "${testTagPrefix}_toggle_keyboard"
        )

        AnimatedContent(
            targetState = useKeyboardInput,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "alarm_time_picker_mode"
        ) { keyboardMode ->
            if (!keyboardMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                        .nestedScroll(consumeVerticalScroll),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(highlightBandColor)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(68.dp)
                        ) {
                            WheelAmPmButton(
                                label = "오전",
                                selected = !isPm,
                                darkHeroStyle = darkHeroStyle,
                                onClick = {
                                    if (latestIsPm) {
                                        latestOnTimeChange(latestHour24 - 12, latestMinute)
                                    }
                                },
                                testTag = "${testTagPrefix}_am"
                            )
                            WheelAmPmButton(
                                label = "오후",
                                selected = isPm,
                                darkHeroStyle = darkHeroStyle,
                                onClick = {
                                    if (!latestIsPm) {
                                        latestOnTimeChange(latestHour24 + 12, latestMinute)
                                    }
                                },
                                testTag = "${testTagPrefix}_pm"
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        CircularNumberWheel(
                            values = remember { (1..12).toList() },
                            selectedValue = hour12,
                            wheelKey = wheelKey,
                            primaryTextColor = primaryTextColor,
                            mutedTextColor = mutedTextColor,
                            onCenterClick = { openKeyboard(WheelFocusField.HOUR) },
                            onValueSelected = { newHour12 ->
                                val nextHour24 = toHour24(newHour12, latestIsPm)
                                if (nextHour24 != latestHour24) {
                                    latestOnTimeChange(nextHour24, latestMinute)
                                }
                            },
                            modifier = Modifier
                                .width(78.dp)
                                .height(144.dp)
                                .testTag("${testTagPrefix}_hour_wheel")
                        )

                        Text(
                            text = ":",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 32.sp
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        CircularNumberWheel(
                            values = remember { (0..59).toList() },
                            selectedValue = normalizedMinute,
                            wheelKey = wheelKey,
                            primaryTextColor = primaryTextColor,
                            mutedTextColor = mutedTextColor,
                            onCenterClick = { openKeyboard(WheelFocusField.MINUTE) },
                            onValueSelected = { newMinute ->
                                if (newMinute != latestMinute) {
                                    latestOnTimeChange(latestHour24, newMinute)
                                }
                            },
                            modifier = Modifier
                                .width(78.dp)
                                .height(144.dp)
                                .testTag("${testTagPrefix}_minute_wheel")
                        )
                    }
                }
            } else {
                DirectKeyboardTimeInputRow(
                    hour24 = normalizedHour24,
                    minute = normalizedMinute,
                    wheelKey = wheelKey,
                    initialFocusField = focusedField,
                    darkHeroStyle = darkHeroStyle,
                    accentColor = accentColor,
                    onTimeChange = { h, m -> latestOnTimeChange(h, m) },
                    onFinishKeyboard = closeKeyboardAndReturnToWheel,
                    testTagPrefix = testTagPrefix
                )
            }
        }

        if (showQuickMinuteChips) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                listOf(0 to "00분", 15 to "15분", 30 to "30분", 45 to "45분").forEach { (targetMin, label) ->
                    val selected = normalizedMinute == targetMin
                    Surface(
                        color = if (selected) {
                            if (darkHeroStyle) MaterialTheme.colorScheme.primary.copy(alpha = 0.32f) else MaterialTheme.colorScheme.primaryContainer
                        } else {
                            chipContainerColor
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) accentColor else Color.Transparent
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                latestOnTimeChange(latestHour24, targetMin)
                                if (useKeyboardInput) {
                                    closeKeyboardAndReturnToWheel()
                                }
                            }
                            .testTag("${testTagPrefix}_quick_min_$targetMin")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                if (darkHeroStyle) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                chipTextColor
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Samsung Clock Timer-style infinite-scrolling duration drum wheel (시간 : 분 [: 초]).
 * Tapping any centered digit opens numeric keyboard input immediately; pressing Back or Done
 * closes the keyboard and returns cleanly to the wheel state.
 */
@Composable
fun DurationWheelTimePicker(
    hours: Int,
    minutes: Int,
    seconds: Int = 0,
    maxHours: Int = 99,
    showSeconds: Boolean = true,
    onDurationChange: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    modifier: Modifier = Modifier,
    darkHeroStyle: Boolean = false,
    testTagPrefix: String = "duration_wheel"
) {
    val safeMaxHours = maxHours.coerceIn(1, 99)
    val clampedHours = hours.coerceIn(0, safeMaxHours)
    val clampedMinutes = minutes.coerceIn(0, 59)
    val clampedSeconds = if (showSeconds) seconds.coerceIn(0, 59) else 0

    val latestHours by rememberUpdatedState(clampedHours)
    val latestMinutes by rememberUpdatedState(clampedMinutes)
    val latestSeconds by rememberUpdatedState(clampedSeconds)
    val latestOnChange by rememberUpdatedState(onDurationChange)

    var useKeyboardInput by remember { mutableStateOf(false) }
    var focusedField by remember { mutableStateOf(WheelFocusField.MINUTE) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val primaryTextColor = if (darkHeroStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedTextColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.36f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    }
    val headerLabelColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val highlightBandColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    }
    val chipContainerColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    val consumeVerticalScroll = rememberWheelNestedScrollConsumer()
    val hourValues = remember(safeMaxHours) { (0..safeMaxHours).toList() }
    val sixtyValues = remember { (0..59).toList() }

    val openKeyboard: (WheelFocusField) -> Unit = { field ->
        focusedField = field
        useKeyboardInput = true
    }

    val closeKeyboardAndReturnToWheel: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        useKeyboardInput = false
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PickerModeHeaderRow(
            useKeyboardInput = useKeyboardInput,
            hintWheel = "휠로 돌리거나 숫자를 눌러 키보드 입력",
            hintKeyboard = "입력 후 완료 또는 뒤로가기를 누르면 휠로 돌아갑니다",
            darkHeroStyle = darkHeroStyle,
            accentColor = accentColor,
            chipContainerColor = chipContainerColor,
            onToggleMode = {
                if (useKeyboardInput) {
                    closeKeyboardAndReturnToWheel()
                } else {
                    openKeyboard(WheelFocusField.MINUTE)
                }
            },
            testTag = "${testTagPrefix}_toggle_keyboard"
        )

        AnimatedContent(
            targetState = useKeyboardInput,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "duration_wheel_mode"
        ) { keyboardMode ->
            if (!keyboardMode) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Column Headers (시간 | 분 | 초)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val colWidth = if (showSeconds) 80.dp else 96.dp
                        Text(
                            text = "시간",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = headerLabelColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(colWidth)
                        )
                        Spacer(modifier = Modifier.width(18.dp))
                        Text(
                            text = "분",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = headerLabelColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(colWidth)
                        )
                        if (showSeconds) {
                            Spacer(modifier = Modifier.width(18.dp))
                            Text(
                                text = "초",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = headerLabelColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(colWidth)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                            .nestedScroll(consumeVerticalScroll),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(highlightBandColor)
                        )

                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val colWidth = if (showSeconds) 80.dp else 96.dp
                            CircularNumberWheel(
                                values = hourValues,
                                selectedValue = clampedHours,
                                wheelKey = safeMaxHours,
                                primaryTextColor = primaryTextColor,
                                mutedTextColor = mutedTextColor,
                                onCenterClick = { openKeyboard(WheelFocusField.HOUR) },
                                onValueSelected = { newH ->
                                    if (newH != latestHours) {
                                        latestOnChange(newH, latestMinutes, latestSeconds)
                                    }
                                },
                                modifier = Modifier
                                    .width(colWidth)
                                    .height(144.dp)
                                    .testTag("${testTagPrefix}_hours_wheel")
                            )

                            Text(
                                text = ":",
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 30.sp
                                ),
                                color = accentColor,
                                modifier = Modifier.width(18.dp),
                                textAlign = TextAlign.Center
                            )

                            CircularNumberWheel(
                                values = sixtyValues,
                                selectedValue = clampedMinutes,
                                wheelKey = "mins",
                                primaryTextColor = primaryTextColor,
                                mutedTextColor = mutedTextColor,
                                onCenterClick = { openKeyboard(WheelFocusField.MINUTE) },
                                onValueSelected = { newM ->
                                    if (newM != latestMinutes) {
                                        latestOnChange(latestHours, newM, latestSeconds)
                                    }
                                },
                                modifier = Modifier
                                    .width(colWidth)
                                    .height(144.dp)
                                    .testTag("${testTagPrefix}_minutes_wheel")
                            )

                            if (showSeconds) {
                                Text(
                                    text = ":",
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 30.sp
                                    ),
                                    color = accentColor,
                                    modifier = Modifier.width(18.dp),
                                    textAlign = TextAlign.Center
                                )

                                CircularNumberWheel(
                                    values = sixtyValues,
                                    selectedValue = clampedSeconds,
                                    wheelKey = "secs",
                                    primaryTextColor = primaryTextColor,
                                    mutedTextColor = mutedTextColor,
                                    onCenterClick = { openKeyboard(WheelFocusField.SECOND) },
                                    onValueSelected = { newS ->
                                        if (newS != latestSeconds) {
                                            latestOnChange(latestHours, latestMinutes, newS)
                                        }
                                    },
                                    modifier = Modifier
                                        .width(colWidth)
                                        .height(144.dp)
                                        .testTag("${testTagPrefix}_seconds_wheel")
                                )
                            }
                        }
                    }
                }
            } else {
                DirectKeyboardDurationInputRow(
                    hours = clampedHours,
                    minutes = clampedMinutes,
                    seconds = clampedSeconds,
                    maxHours = safeMaxHours,
                    showSeconds = showSeconds,
                    initialFocusField = focusedField,
                    darkHeroStyle = darkHeroStyle,
                    accentColor = accentColor,
                    onDurationChange = { h, m, s -> latestOnChange(h, m, s) },
                    onFinishKeyboard = closeKeyboardAndReturnToWheel,
                    testTagPrefix = testTagPrefix
                )
            }
        }
    }
}

@Composable
private fun rememberWheelNestedScrollConsumer(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset = Offset(0f, available.y)

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
            Velocity(0f, available.y)
    }
}

@Composable
private fun PickerModeHeaderRow(
    useKeyboardInput: Boolean,
    hintWheel: String,
    hintKeyboard: String,
    darkHeroStyle: Boolean,
    accentColor: Color,
    chipContainerColor: Color,
    onToggleMode: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (useKeyboardInput) hintKeyboard else hintWheel,
            style = MaterialTheme.typography.labelSmall,
            color = if (darkHeroStyle) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            color = if (useKeyboardInput) {
                accentColor.copy(alpha = if (darkHeroStyle) 0.25f else 0.14f)
            } else {
                chipContainerColor
            },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(
                1.dp,
                if (useKeyboardInput) {
                    accentColor
                } else if (darkHeroStyle) {
                    Color.White.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onToggleMode)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (useKeyboardInput) Icons.Rounded.Check else Icons.Rounded.Dialpad,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (useKeyboardInput) "완료" else "키보드 입력",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (darkHeroStyle) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun WheelAmPmButton(
    label: String,
    selected: Boolean,
    darkHeroStyle: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = when {
        selected && darkHeroStyle -> MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
        selected -> MaterialTheme.colorScheme.primary
        darkHeroStyle -> Color.White.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        selected && darkHeroStyle -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primary
        darkHeroStyle -> Color.White.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when {
        selected && darkHeroStyle -> Color.White
        selected -> MaterialTheme.colorScheme.onPrimary
        darkHeroStyle -> Color.White.copy(alpha = 0.62f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CircularNumberWheel(
    values: List<Int>,
    selectedValue: Int,
    wheelKey: Any,
    primaryTextColor: Color,
    mutedTextColor: Color,
    onCenterClick: () -> Unit,
    onValueSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = values.size
    val cycles = 400
    val totalCount = count * cycles
    val middleBase = (cycles / 2) * count

    val initialOffset = remember(values, selectedValue) {
        values.indexOf(selectedValue).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = middleBase + initialOffset)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val latestSelectedValue by rememberUpdatedState(selectedValue)
    val latestOnValueSelected by rememberUpdatedState(onValueSelected)

    val centeredIndex by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                layoutInfo.visibleItemsInfo.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    var lastWheelKey by remember { mutableStateOf(wheelKey) }
    var isSyncingProgrammatically by remember { mutableStateOf(false) }

    LaunchedEffect(selectedValue, wheelKey) {
        val currentIdx = centeredIndex
        val currentVal = values[currentIdx % count]
        val keyChanged = wheelKey != lastWheelKey
        lastWheelKey = wheelKey

        if (currentVal != selectedValue || keyChanged) {
            val targetPosInCycle = values.indexOf(selectedValue).coerceAtLeast(0)
            val currentPosInCycle = currentIdx % count
            var delta = targetPosInCycle - currentPosInCycle
            if (delta > count / 2) delta -= count
            if (delta < -count / 2) delta += count
            val targetIdx = (currentIdx + delta).coerceIn(count, totalCount - count - 1)

            isSyncingProgrammatically = true
            try {
                if (keyChanged || abs(delta) > 8) {
                    listState.scrollToItem(targetIdx)
                } else if (delta != 0) {
                    listState.animateScrollToItem(targetIdx)
                }
            } finally {
                isSyncingProgrammatically = false
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { centeredIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { idx ->
                if (!isSyncingProgrammatically) {
                    val newValue = values[idx % count]
                    if (newValue != latestSelectedValue) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnValueSelected(newValue)
                    }
                }
            }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        items(count = totalCount) { index ->
            val value = values[index % count]
            val distance = abs(index - centeredIndex)
            val isCentered = distance == 0
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        if (isCentered) {
                            onCenterClick()
                        } else {
                            scope.launch {
                                listState.animateScrollToItem(index)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = String.format(Locale.US, "%02d", value),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (isCentered) 30.sp else 20.sp
                    ),
                    color = if (isCentered) primaryTextColor else mutedTextColor,
                    modifier = Modifier.alpha(if (isCentered) 1f else 0.72f)
                )
            }
        }
    }
}

/**
 * Monitors IME visibility and intercepts Back so pressing Back or dismissing the soft keyboard
 * automatically commits and returns the picker to wheel mode.
 */
@Composable
private fun AutoReturnToWheelOnImeClose(
    onCommitAndClose: () -> Unit
) {
    val latestCommitAndClose by rememberUpdatedState(onCommitAndClose)
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var imeHasOpened by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        latestCommitAndClose()
    }

    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            imeHasOpened = true
        } else if (imeHasOpened) {
            latestCommitAndClose()
        }
    }
}

@Composable
private fun DirectKeyboardTimeInputRow(
    hour24: Int,
    minute: Int,
    wheelKey: Any,
    initialFocusField: WheelFocusField,
    darkHeroStyle: Boolean,
    accentColor: Color,
    onTimeChange: (hour24: Int, minute: Int) -> Unit,
    onFinishKeyboard: () -> Unit,
    testTagPrefix: String
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val hourFocusRequester = remember { FocusRequester() }
    val minuteFocusRequester = remember { FocusRequester() }

    val isPm = hour24 >= 12
    val hour12 = toHour12(hour24)

    var hourField by remember(wheelKey) {
        val t = String.format(Locale.US, "%02d", hour12)
        mutableStateOf(TextFieldValue(t, TextRange(0, t.length)))
    }
    var minuteField by remember(wheelKey) {
        val t = String.format(Locale.US, "%02d", minute)
        mutableStateOf(TextFieldValue(t, TextRange(0, t.length)))
    }

    val commitAndFinish: () -> Unit = {
        val parsedHour = hourField.text.toIntOrNull()
        val finalHour24 = when {
            parsedHour == null -> hour24
            parsedHour in 1..12 -> toHour24(parsedHour, isPm)
            parsedHour == 0 -> toHour24(12, false)
            parsedHour in 13..23 -> parsedHour
            else -> hour24
        }
        val finalMinute = minuteField.text.toIntOrNull()?.coerceIn(0, 59) ?: minute
        onTimeChange(finalHour24, finalMinute)
        onFinishKeyboard()
    }

    AutoReturnToWheelOnImeClose(onCommitAndClose = commitAndFinish)

    LaunchedEffect(Unit) {
        // Brief yield so AnimatedContent attaches the field before requesting IME focus
        delay(60L)
        runCatching {
            when (initialFocusField) {
                WheelFocusField.MINUTE -> minuteFocusRequester.requestFocus()
                else -> hourFocusRequester.requestFocus()
            }
        }
        keyboardController?.show()
    }

    val fieldColors = if (darkHeroStyle) {
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = accentColor,
            unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
            focusedLabelColor = accentColor,
            unfocusedLabelColor = Color.White.copy(alpha = 0.65f)
        )
    } else {
        OutlinedTextFieldDefaults.colors()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(144.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.width(68.dp)
        ) {
            WheelAmPmButton(
                label = "오전",
                selected = !isPm,
                darkHeroStyle = darkHeroStyle,
                onClick = { if (isPm) onTimeChange(hour24 - 12, minute) },
                testTag = "${testTagPrefix}_kb_am"
            )
            WheelAmPmButton(
                label = "오후",
                selected = isPm,
                darkHeroStyle = darkHeroStyle,
                onClick = { if (!isPm) onTimeChange(hour24 + 12, minute) },
                testTag = "${testTagPrefix}_kb_pm"
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        OutlinedTextField(
            value = hourField,
            onValueChange = { incoming ->
                val digits = incoming.text.filter { it.isDigit() }.take(2)
                hourField = incoming.copy(
                    text = digits,
                    selection = TextRange(digits.length)
                )
                val parsed = digits.toIntOrNull()
                if (parsed != null) {
                    when {
                        parsed in 1..12 -> onTimeChange(toHour24(parsed, isPm), minute)
                        parsed in 13..23 -> onTimeChange(parsed, minute)
                    }
                }
            },
            label = { Text("시") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = {
                    runCatching { minuteFocusRequester.requestFocus() }
                },
                onDone = { commitAndFinish() }
            ),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .width(88.dp)
                .focusRequester(hourFocusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        hourField = hourField.copy(selection = TextRange(0, hourField.text.length))
                    }
                }
                .testTag("${testTagPrefix}_hour_input")
        )

        Text(
            text = ":",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            ),
            color = accentColor,
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        OutlinedTextField(
            value = minuteField,
            onValueChange = { incoming ->
                val digits = incoming.text.filter { it.isDigit() }.take(2)
                minuteField = incoming.copy(
                    text = digits,
                    selection = TextRange(digits.length)
                )
                val parsed = digits.toIntOrNull()
                if (parsed != null && parsed in 0..59) {
                    onTimeChange(hour24, parsed)
                }
            },
            label = { Text("분") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { commitAndFinish() }
            ),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .width(88.dp)
                .focusRequester(minuteFocusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        minuteField = minuteField.copy(selection = TextRange(0, minuteField.text.length))
                    }
                }
                .testTag("${testTagPrefix}_minute_input")
        )
    }
}

@Composable
private fun DirectKeyboardDurationInputRow(
    hours: Int,
    minutes: Int,
    seconds: Int,
    maxHours: Int,
    showSeconds: Boolean,
    initialFocusField: WheelFocusField,
    darkHeroStyle: Boolean,
    accentColor: Color,
    onDurationChange: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    onFinishKeyboard: () -> Unit,
    testTagPrefix: String
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val hourFocusRequester = remember { FocusRequester() }
    val minuteFocusRequester = remember { FocusRequester() }
    val secondFocusRequester = remember { FocusRequester() }

    var hourField by remember {
        val t = String.format(Locale.US, "%02d", hours)
        mutableStateOf(TextFieldValue(t, TextRange(0, t.length)))
    }
    var minuteField by remember {
        val t = String.format(Locale.US, "%02d", minutes)
        mutableStateOf(TextFieldValue(t, TextRange(0, t.length)))
    }
    var secondField by remember {
        val t = String.format(Locale.US, "%02d", seconds)
        mutableStateOf(TextFieldValue(t, TextRange(0, t.length)))
    }

    val commitAndFinish: () -> Unit = {
        val finalH = hourField.text.toIntOrNull()?.coerceIn(0, maxHours) ?: 0
        val finalM = minuteField.text.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val finalS = if (showSeconds) (secondField.text.toIntOrNull()?.coerceIn(0, 59) ?: 0) else 0
        onDurationChange(finalH, finalM, finalS)
        onFinishKeyboard()
    }

    AutoReturnToWheelOnImeClose(onCommitAndClose = commitAndFinish)

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching {
            when (initialFocusField) {
                WheelFocusField.HOUR -> hourFocusRequester.requestFocus()
                WheelFocusField.SECOND -> if (showSeconds) secondFocusRequester.requestFocus() else minuteFocusRequester.requestFocus()
                WheelFocusField.MINUTE -> minuteFocusRequester.requestFocus()
            }
        }
        keyboardController?.show()
    }

    val fieldColors = if (darkHeroStyle) {
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = accentColor,
            unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
            focusedLabelColor = accentColor,
            unfocusedLabelColor = Color.White.copy(alpha = 0.65f)
        )
    } else {
        OutlinedTextFieldDefaults.colors()
    }

    val fieldWidth = if (showSeconds) 82.dp else 100.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(144.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        OutlinedTextField(
            value = hourField,
            onValueChange = { incoming ->
                val digits = incoming.text.filter { it.isDigit() }.take(2)
                hourField = incoming.copy(
                    text = digits,
                    selection = TextRange(digits.length)
                )
                val parsed = digits.toIntOrNull()
                if (parsed != null) {
                    onDurationChange(parsed.coerceIn(0, maxHours), minutes, seconds)
                }
            },
            label = { Text("시간") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { runCatching { minuteFocusRequester.requestFocus() } },
                onDone = { commitAndFinish() }
            ),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .width(fieldWidth)
                .focusRequester(hourFocusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        hourField = hourField.copy(selection = TextRange(0, hourField.text.length))
                    }
                }
                .testTag("${testTagPrefix}_kb_hours")
        )

        Text(
            text = ":",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            ),
            color = accentColor,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        OutlinedTextField(
            value = minuteField,
            onValueChange = { incoming ->
                val digits = incoming.text.filter { it.isDigit() }.take(2)
                minuteField = incoming.copy(
                    text = digits,
                    selection = TextRange(digits.length)
                )
                val parsed = digits.toIntOrNull()
                if (parsed != null) {
                    onDurationChange(hours, parsed.coerceIn(0, 59), seconds)
                }
            },
            label = { Text("분") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = if (showSeconds) ImeAction.Next else ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onNext = {
                    if (showSeconds) {
                        runCatching { secondFocusRequester.requestFocus() }
                    } else {
                        commitAndFinish()
                    }
                },
                onDone = { commitAndFinish() }
            ),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .width(fieldWidth)
                .focusRequester(minuteFocusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        minuteField = minuteField.copy(selection = TextRange(0, minuteField.text.length))
                    }
                }
                .testTag("${testTagPrefix}_kb_minutes")
        )

        if (showSeconds) {
            Text(
                text = ":",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            OutlinedTextField(
                value = secondField,
                onValueChange = { incoming ->
                    val digits = incoming.text.filter { it.isDigit() }.take(2)
                    secondField = incoming.copy(
                        text = digits,
                        selection = TextRange(digits.length)
                    )
                    val parsed = digits.toIntOrNull()
                    if (parsed != null) {
                        onDurationChange(hours, minutes, parsed.coerceIn(0, 59))
                    }
                },
                label = { Text("초") },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { commitAndFinish() }
                ),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .width(fieldWidth)
                    .focusRequester(secondFocusRequester)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            secondField = secondField.copy(selection = TextRange(0, secondField.text.length))
                        }
                    }
                    .testTag("${testTagPrefix}_kb_seconds")
            )
        }
    }
}
