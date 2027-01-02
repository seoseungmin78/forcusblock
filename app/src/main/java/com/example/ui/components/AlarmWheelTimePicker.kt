package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private val WHEEL_ITEM_HEIGHT = 52.dp
private val WHEEL_TOTAL_HEIGHT = WHEEL_ITEM_HEIGHT * 3 // 156.dp (top + center highlight + bottom)

private val CENTERED_LINE_HEIGHT_STYLE = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both
)

@Suppress("DEPRECATION")
private val NO_FONT_PADDING_PLATFORM_STYLE = PlatformTextStyle(
    includeFontPadding = false
)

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
 * Galaxy Clock-style wheel time picker (snapping AM/PM wheel + Hour 1..12 + Minute 00..59)
 * with pixel-aligned center slot, haptic ticks, and instant keyboard entry on tapping centered digits.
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
        Color.White.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val highlightBandColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.11f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.46f)
    }
    val highlightBorderColor = if (darkHeroStyle) {
        accentColor.copy(alpha = 0.34f)
    } else {
        accentColor.copy(alpha = 0.24f)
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
            hintWheel = tr("휠 스크롤 · 숫자 탭 입력", "Scroll wheel · tap digit"),
            hintKeyboard = tr("완료 또는 뒤로가기로 적용", "Done or Back to apply"),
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
                        .height(WHEEL_TOTAL_HEIGHT)
                        .nestedScroll(consumeVerticalScroll),
                    contentAlignment = Alignment.Center
                ) {
                    // Centered highlight band aligned identically to the middle row of every wheel
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(WHEEL_ITEM_HEIGHT)
                            .clip(RoundedCornerShape(16.dp))
                            .background(highlightBandColor)
                            .border(1.dp, highlightBorderColor, RoundedCornerShape(16.dp))
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AmPmWheel(
                            isPm = isPm,
                            wheelKey = wheelKey,
                            primaryTextColor = primaryTextColor,
                            mutedTextColor = mutedTextColor,
                            onPmChange = { newIsPm ->
                                if (newIsPm != latestIsPm) {
                                    val nextHour24 = if (newIsPm) {
                                        (latestHour24 % 12) + 12
                                    } else {
                                        latestHour24 % 12
                                    }
                                    latestOnTimeChange(nextHour24, latestMinute)
                                }
                            },
                            testTagPrefix = testTagPrefix,
                            modifier = Modifier
                                .width(76.dp)
                                .height(WHEEL_TOTAL_HEIGHT)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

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
                                .width(80.dp)
                                .height(WHEEL_TOTAL_HEIGHT)
                                .testTag("${testTagPrefix}_hour_wheel")
                        )

                        WheelColonSeparator(
                            color = accentColor,
                            modifier = Modifier.width(20.dp)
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
                                .width(80.dp)
                                .height(WHEEL_TOTAL_HEIGHT)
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
            val quickLabels = listOf(
                0 to tr("00분", ":00"),
                15 to tr("15분", ":15"),
                30 to tr("30분", ":30"),
                45 to tr("45분", ":45")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                quickLabels.forEach { (targetMin, label) ->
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
                            style = MaterialTheme.typography.labelMedium.copy(
                                platformStyle = NO_FONT_PADDING_PLATFORM_STYLE,
                                lineHeightStyle = CENTERED_LINE_HEIGHT_STYLE
                            ),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                if (darkHeroStyle) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                chipTextColor
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
        Color.White.copy(alpha = 0.40f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.46f)
    }
    val headerLabelColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val highlightBandColor = if (darkHeroStyle) {
        Color.White.copy(alpha = 0.11f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.46f)
    }
    val highlightBorderColor = if (darkHeroStyle) {
        accentColor.copy(alpha = 0.34f)
    } else {
        accentColor.copy(alpha = 0.24f)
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
            hintWheel = tr("휠 스크롤 · 숫자 탭 입력", "Scroll wheel · tap digit"),
            hintKeyboard = tr("완료 또는 뒤로가기로 적용", "Done or Back to apply"),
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
                val colWidth = if (showSeconds) 80.dp else 96.dp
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
                        Text(
                            text = tr("시간", "Hr"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = headerLabelColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(colWidth)
                        )
                        Spacer(modifier = Modifier.width(20.dp))
                        Text(
                            text = tr("분", "Min"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = headerLabelColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(colWidth)
                        )
                        if (showSeconds) {
                            Spacer(modifier = Modifier.width(20.dp))
                            Text(
                                text = tr("초", "Sec"),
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
                            .height(WHEEL_TOTAL_HEIGHT)
                            .nestedScroll(consumeVerticalScroll),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(WHEEL_ITEM_HEIGHT)
                                .clip(RoundedCornerShape(16.dp))
                                .background(highlightBandColor)
                                .border(1.dp, highlightBorderColor, RoundedCornerShape(16.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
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
                                    .height(WHEEL_TOTAL_HEIGHT)
                                    .testTag("${testTagPrefix}_hours_wheel")
                            )

                            WheelColonSeparator(
                                color = accentColor,
                                modifier = Modifier.width(20.dp)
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
                                    .height(WHEEL_TOTAL_HEIGHT)
                                    .testTag("${testTagPrefix}_minutes_wheel")
                            )

                            if (showSeconds) {
                                WheelColonSeparator(
                                    color = accentColor,
                                    modifier = Modifier.width(20.dp)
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
                                        .height(WHEEL_TOTAL_HEIGHT)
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

/**
 * Geometrically centered colon separator (two circular dots) so the colon never suffers from
 * font-baseline offset relative to tabular wheel numerals.
 */
@Composable
private fun WheelColonSeparator(
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.height(WHEEL_ITEM_HEIGHT),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(color)
            )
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
                    text = if (useKeyboardInput) tr("완료", "Done") else tr("키보드 입력", "Keyboard"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (darkHeroStyle) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * 2-item snapping wheel column for AM/PM ("오전" / "오후"), aligned dead-center inside the
 * exact same [WHEEL_ITEM_HEIGHT] center highlight slot as the hour and minute wheels.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AmPmWheel(
    isPm: Boolean,
    wheelKey: Any,
    primaryTextColor: Color,
    mutedTextColor: Color,
    onPmChange: (Boolean) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val amLabel = tr("오전", "AM")
    val pmLabel = tr("오후", "PM")
    val labels = remember(amLabel, pmLabel) { listOf(amLabel, pmLabel) }
    val targetIndex = if (isPm) 1 else 0

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = targetIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current

    val latestIsPm by rememberUpdatedState(isPm)
    val latestOnPmChange by rememberUpdatedState(onPmChange)

    val centeredIndex by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) {
                listState.firstVisibleItemIndex.coerceIn(0, 1)
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                layoutInfo.visibleItemsInfo.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index?.coerceIn(0, 1) ?: listState.firstVisibleItemIndex.coerceIn(0, 1)
            }
        }
    }

    var lastWheelKey by remember { mutableStateOf(wheelKey) }
    var isSyncingProgrammatically by remember { mutableStateOf(false) }

    LaunchedEffect(targetIndex, wheelKey) {
        val keyChanged = wheelKey != lastWheelKey
        lastWheelKey = wheelKey
        if (centeredIndex != targetIndex || keyChanged) {
            isSyncingProgrammatically = true
            try {
                if (keyChanged) {
                    listState.scrollToItem(targetIndex)
                } else {
                    listState.animateScrollToItem(targetIndex)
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
                    val newPm = idx == 1
                    if (newPm != latestIsPm) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnPmChange(newPm)
                    }
                }
            }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = WHEEL_ITEM_HEIGHT),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        items(count = 2) { index ->
            val isCentered = centeredIndex == index
            val tag = if (index == 0) "${testTagPrefix}_am" else "${testTagPrefix}_pm"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WHEEL_ITEM_HEIGHT)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        val newPm = index == 1
                        if (newPm != latestIsPm) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnPmChange(newPm)
                        }
                    }
                    .testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labels[index],
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (isCentered) 20.sp else 15.sp,
                        lineHeight = if (isCentered) 20.sp else 15.sp,
                        platformStyle = NO_FONT_PADDING_PLATFORM_STYLE,
                        lineHeightStyle = CENTERED_LINE_HEIGHT_STYLE
                    ),
                    color = if (isCentered) primaryTextColor else mutedTextColor,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(if (isCentered) 1f else 0.65f)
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
        selected -> MaterialTheme.colorScheme.primary
        darkHeroStyle -> Color.White.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when {
        selected && darkHeroStyle -> Color.White
        selected -> MaterialTheme.colorScheme.onPrimary
        darkHeroStyle -> Color.White.copy(alpha = 0.68f)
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    platformStyle = NO_FONT_PADDING_PLATFORM_STYLE,
                    lineHeightStyle = CENTERED_LINE_HEIGHT_STYLE
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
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
        contentPadding = PaddingValues(vertical = WHEEL_ITEM_HEIGHT),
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
                    .height(WHEEL_ITEM_HEIGHT)
                    .clip(RoundedCornerShape(12.dp))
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
                        fontSize = if (isCentered) 28.sp else 19.sp,
                        lineHeight = if (isCentered) 28.sp else 19.sp,
                        fontFeatureSettings = "tnum",
                        platformStyle = NO_FONT_PADDING_PLATFORM_STYLE,
                        lineHeightStyle = CENTERED_LINE_HEIGHT_STYLE
                    ),
                    color = if (isCentered) primaryTextColor else mutedTextColor,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(if (isCentered) 1f else 0.62f)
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
            .height(WHEEL_TOTAL_HEIGHT)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .width(68.dp)
                .padding(top = 6.dp)
        ) {
            WheelAmPmButton(
                label = tr("오전", "AM"),
                selected = !isPm,
                darkHeroStyle = darkHeroStyle,
                onClick = { if (isPm) onTimeChange(hour24 - 12, minute) },
                testTag = "${testTagPrefix}_kb_am"
            )
            WheelAmPmButton(
                label = tr("오후", "PM"),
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
            label = { Text(tr("시", "Hr")) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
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
                .width(86.dp)
                .focusRequester(hourFocusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        hourField = hourField.copy(selection = TextRange(0, hourField.text.length))
                    }
                }
                .testTag("${testTagPrefix}_hour_input")
        )

        WheelColonSeparator(
            color = accentColor,
            modifier = Modifier
                .padding(top = 6.dp)
                .width(20.dp)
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
            label = { Text(tr("분", "Min")) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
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
                .width(86.dp)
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
            .height(WHEEL_TOTAL_HEIGHT),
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
            label = { Text(tr("시간", "Hr")) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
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

        WheelColonSeparator(
            color = accentColor,
            modifier = Modifier
                .padding(top = 6.dp)
                .width(18.dp)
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
            label = { Text(tr("분", "Min")) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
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
            WheelColonSeparator(
                color = accentColor,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .width(18.dp)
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
                label = { Text(tr("초", "Sec")) },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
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
