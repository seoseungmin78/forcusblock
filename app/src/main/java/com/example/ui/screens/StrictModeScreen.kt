package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.ui.components.CountdownArcGauge
import com.example.ui.components.DurationWheelTimePicker
import com.example.ui.components.EmergencyPassCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.StrictAmber
import com.example.ui.theme.StrictAmberLight
import com.example.ui.viewmodel.FocusUiState
import java.util.Calendar

private data class StrictDurationOption(
    val label: String,
    val hours: Int // 0 means "until midnight"
)

@Composable
fun StrictModeScreen(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider,
    onActivateStrictMode: (Long, Boolean, Boolean, Boolean) -> Unit,
    onActivateEmergencyPass: (String, String, Int) -> Unit = { _, _, _ -> },
    onUpdateEmergencyPassEligiblePackages: (Set<String>) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val options = remember {
        listOf(
            StrictDurationOption("1시간", 1),
            StrictDurationOption("3시간", 3),
            StrictDurationOption("오늘 자정", 0),
            StrictDurationOption("24시간", 24)
        )
    }

    var selectedOptionIndex by rememberSaveable { mutableIntStateOf(0) } // -1 means custom wheel/keypad duration
    var customDurationMinutes by rememberSaveable { mutableIntStateOf(60) }
    var lockProfiles by rememberSaveable { mutableStateOf(true) }
    var lockQuickBlock by rememberSaveable { mutableStateOf(true) }
    var enforceMindfulPause by rememberSaveable { mutableStateOf(true) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val isLocked = uiState.isStrictModeLocked
    val chrome = LocalFocusChromePalette.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("strict_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "뒤로 가기"
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.strict_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.strict_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Vault Hero Card
            item {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = chrome.heroContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_strict_vault_1797210965862),
                            contentDescription = "엄격 모드 잠금 금고",
                            contentScale = ContentScale.Crop,
                            alpha = if (isLocked) 0.45f else 0.55f,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            chrome.heroGradientStart.copy(alpha = 0.52f),
                                            chrome.heroGradientEnd.copy(alpha = 0.90f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Surface(
                                color = if (isLocked) {
                                    StrictAmberLight.copy(alpha = 0.2f)
                                } else {
                                    Color.White.copy(alpha = 0.12f)
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.border(
                                    1.dp,
                                    if (isLocked) StrictAmberLight.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.2f),
                                    RoundedCornerShape(999.dp)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = null,
                                        tint = if (isLocked) StrictAmberLight else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isLocked) {
                                            stringResource(R.string.strict_active_label)
                                        } else {
                                            stringResource(R.string.strict_inactive_label)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isLocked) StrictAmberLight else Color.White
                                    )
                                }
                            }

                            if (isLocked) {
                                CountdownArcGauge(
                                    progress = uiState.strictModeProgress,
                                    accentStart = StrictAmberLight,
                                    accentEnd = StrictAmber,
                                    trackColor = Color.White.copy(alpha = 0.12f),
                                    size = 186.dp,
                                    strokeWidth = 12.dp
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = FocusRuleEvaluator.formatDurationHms(uiState.strictModeRemainingMillis),
                                            style = MaterialTheme.typography.displaySmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                        Text(
                                            text = "잠금 해제까지",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = StrictAmberLight
                                        )
                                    }
                                }
                                Text(
                                    text = "타이머가 만료될 때까지 설정 변경과 중도 해제가 안전하게 잠겨 있습니다.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.8f),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            } else {
                                Spacer(modifier = Modifier.height(72.dp))
                                Text(
                                    text = "의지력이 흔들릴 때 스스로를 지켜주는 잠금 장치",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Text(
                                    text = "엄격 모드를 켜면 지정한 시간이 끝날 때까지 차단 규칙을 끄거나 삭제할 수 없습니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.75f),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // 1-Time Emergency Temporary Unlock Pass (safe escape hatch for bank/auth during Strict Mode)
            item {
                EmergencyPassCard(
                    uiState = uiState,
                    appsProvider = appsProvider,
                    onActivateEmergencyPass = onActivateEmergencyPass,
                    onUpdateEligiblePackages = onUpdateEmergencyPassEligiblePackages
                )
            }

            // Protection Rules Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "잠금 보호 항목",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        StrictRuleSwitchRow(
                            title = stringResource(R.string.strict_opt_lock_profiles),
                            checked = if (isLocked) uiState.strictMode.lockProfiles else lockProfiles,
                            enabled = !isLocked,
                            onCheckedChange = { lockProfiles = it }
                        )
                        StrictRuleSwitchRow(
                            title = stringResource(R.string.strict_opt_lock_quick),
                            checked = if (isLocked) uiState.strictMode.lockQuickBlock else lockQuickBlock,
                            enabled = !isLocked,
                            onCheckedChange = { lockQuickBlock = it }
                        )
                        StrictRuleSwitchRow(
                            title = stringResource(R.string.strict_opt_mindful_pause),
                            checked = if (isLocked) uiState.strictMode.enforceMindfulPause else enforceMindfulPause,
                            enabled = !isLocked,
                            onCheckedChange = { enforceMindfulPause = it }
                        )
                    }
                }
            }

            // Duration Picker & Activate Button (only when unlocked)
            if (!isLocked) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "잠금 유지 시간",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (selectedOptionIndex == 2) {
                                        "오늘 자정까지"
                                    } else {
                                        FocusRuleEvaluator.formatKoreanDuration(customDurationMinutes * 60_000L)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                options.forEachIndexed { idx, opt ->
                                    FilterChip(
                                        selected = selectedOptionIndex == idx,
                                        onClick = {
                                            selectedOptionIndex = idx
                                            if (opt.hours > 0) {
                                                customDurationMinutes = opt.hours * 60
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = opt.label,
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("strict_duration_$idx")
                                    )
                                }
                            }

                            DurationWheelTimePicker(
                                hours = customDurationMinutes / 60,
                                minutes = customDurationMinutes % 60,
                                seconds = 0,
                                maxHours = 24,
                                showSeconds = false,
                                onDurationChange = { h, m, _ ->
                                    val total = (h * 60 + m).coerceIn(5, 24 * 60)
                                    customDurationMinutes = total
                                    selectedOptionIndex = when (total) {
                                        60 -> 0
                                        180 -> 1
                                        24 * 60 -> 3
                                        else -> -1
                                    }
                                },
                                darkHeroStyle = false,
                                testTagPrefix = "strict_duration_picker"
                            )

                            Button(
                                onClick = { showConfirmDialog = true },
                                enabled = lockProfiles || lockQuickBlock || enforceMindfulPause,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("strict_activate_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.strict_activate_btn),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            },
            title = { Text(stringResource(R.string.strict_confirm_title)) },
            text = { Text(stringResource(R.string.strict_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        val durationMs = if (selectedOptionIndex in options.indices && options[selectedOptionIndex].hours == 0) {
                            computeStrictDurationMillis(0)
                        } else {
                            customDurationMinutes.coerceAtLeast(5) * 60_000L
                        }
                        onActivateStrictMode(
                            durationMs,
                            lockProfiles,
                            lockQuickBlock,
                            enforceMindfulPause
                        )
                        showConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier.testTag("strict_confirm_dialog_button")
                ) {
                    Text(stringResource(R.string.strict_confirm_positive))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource(R.string.profile_cancel))
                }
            }
        )
    }
}

@Composable
private fun StrictRuleSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

private fun computeStrictDurationMillis(hours: Int): Long {
    if (hours > 0) return hours * 3_600_000L
    val now = System.currentTimeMillis()
    val midnight = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return (midnight - now).coerceAtLeast(30 * 60_000L)
}
