package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppListMode
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.ui.components.AppIconView
import com.example.ui.components.AppPickerMode
import com.example.ui.components.AppPickerSheet
import com.example.ui.components.CountdownArcGauge
import com.example.ui.components.DurationWheelTimePicker
import com.example.ui.components.EmergencyPassCard
import com.example.ui.components.PomodoroRoutineCard
import com.example.ui.components.QuickSettingsTileBannerCard
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.theme.StrictAmberLight
import com.example.ui.viewmodel.FocusUiState
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider,
    onUpdateQuickMode: (AppListMode) -> Unit,
    onUpdateQuickApps: (Set<String>) -> Unit,
    onUpdateGlobalAllowlist: (Set<String>) -> Unit,
    onStartQuickBlock: (Int) -> Unit,
    onStopQuickBlock: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenPermissionDialog: () -> Unit,
    onRunOverlaySelfTest: () -> Unit,
    onOpenFocusLauncher: () -> Unit,
    onToggleHomeLauncherAlias: (Boolean) -> Unit,
    onOpenHomeAppSettings: () -> Unit,
    onOpenStrictMode: () -> Unit,
    onOpenWebsiteSettings: () -> Unit,
    onToggleWebsiteGuard: (Boolean) -> Unit,
    onOpenThemeSheet: () -> Unit = {},
    onStartPomodoro: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onStopPomodoro: () -> Unit = {},
    onActivateEmergencyPass: (String, String, Int) -> Unit = { _, _, _ -> },
    onUpdateEmergencyPassEligiblePackages: (Set<String>) -> Unit = {},
    onRequestAddQuickTile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedMinutes by rememberSaveable { mutableIntStateOf(30) }
    var showQuickAppPicker by rememberSaveable { mutableStateOf(false) }
    var showGlobalAllowPicker by rememberSaveable { mutableStateOf(false) }

    val quickMode = uiState.quickBlock.parsedListMode
    val selectedPackages = uiState.quickBlock.selectedPackages
    val globalAllowedPackages = uiState.globalAllowlist.allowedPackages
    val isGlobalLocked = uiState.isStrictModeLocked && uiState.strictMode.lockProfiles

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val selectedAppModels = remember(selectedPackages, installedByPkg) {
        selectedPackages.map { pkg ->
            pkg to (installedByPkg[pkg]?.appName ?: appsProvider.getAppLabel(pkg))
        }
    }
    val globalAllowedModels = remember(globalAllowedPackages, installedByPkg) {
        globalAllowedPackages.map { pkg ->
            pkg to (installedByPkg[pkg]?.appName ?: appsProvider.getAppLabel(pkg))
        }
    }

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
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.isStrictModeLocked) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onOpenStrictMode)
                                    .testTag("home_header_strict_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "엄격 모드 활성",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "잠금",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onOpenThemeSheet,
                            modifier = Modifier.testTag("home_header_theme_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "앱 테마 및 다크 모드 설정",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenFocusLauncher)
                                .testTag("home_header_open_launcher_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GridView,
                                    contentDescription = "포커스 앱 런처 열기",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "앱 런처",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Top Permission Required Banner (shown above fold whenever blocking cannot run yet)
            if (!uiState.permissionStatus.canBlockReliably) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPermissionDialog)
                            .testTag("home_top_permission_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "차단 권한이 꺼져 있어 앱이 열립니다",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "사용 정보 접근과 다른 앱 위에 표시 권한을 허용해야 차단이 작동합니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                )
                            }
                            Button(
                                onClick = onOpenPermissionDialog,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("home_top_permission_button")
                            ) {
                                Text("권한 허용")
                            }
                        }
                    }
                }
            }

            // Hero Quick Block Card
            item {
                QuickBlockHeroCard(
                    uiState = uiState,
                    listMode = quickMode,
                    selectedMinutes = selectedMinutes,
                    selectedAppsCount = selectedPackages.size,
                    onSelectMinutes = { selectedMinutes = it },
                    onStart = { onStartQuickBlock(selectedMinutes) },
                    onStop = onStopQuickBlock,
                    onOpenAppPicker = { showQuickAppPicker = true }
                )
            }

            // Today Summary Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryMetricTile(
                        title = stringResource(R.string.summary_blocked_today),
                        value = "${uiState.todayBlockedAttempts}회",
                        icon = Icons.Rounded.Shield,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = stringResource(R.string.summary_active_rules),
                        value = "${uiState.activeRulesCount}개",
                        icon = Icons.Rounded.Bolt,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = stringResource(R.string.summary_screen_time),
                        value = if (uiState.permissionStatus.usageAccessGranted) {
                            FocusRuleEvaluator.formatKoreanDuration(uiState.totalTodayScreenTimeMillis)
                        } else {
                            stringResource(R.string.summary_permission_needed)
                        },
                        icon = Icons.Rounded.BarChart,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !uiState.permissionStatus.usageAccessGranted) {
                                onOpenUsageAccessSettings()
                            }
                    )
                }
            }

            // Pomodoro Focus-Break Cycle Card
            item {
                PomodoroRoutineCard(
                    uiState = uiState,
                    onStartPomodoro = onStartPomodoro,
                    onStopPomodoro = onStopPomodoro
                )
            }

            // Emergency 1-Time Temporary Unlock Pass Card (with Cooldown)
            item {
                EmergencyPassCard(
                    uiState = uiState,
                    appsProvider = appsProvider,
                    onActivateEmergencyPass = onActivateEmergencyPass,
                    onUpdateEligiblePackages = onUpdateEmergencyPassEligiblePackages
                )
            }

            // 1-Tap Notification Shade Quick Settings Tile Banner
            item {
                QuickSettingsTileBannerCard(
                    onRequestAddQuickTile = onRequestAddQuickTile
                )
            }

            // Strict Mode Integrated Card (moved into Home so Earphone Alarm has its own bottom tab)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (uiState.isStrictModeLocked) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenStrictMode)
                        .testTag("home_open_strict_mode_card")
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
                                    if (uiState.isStrictModeLocked) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (uiState.isStrictModeLocked) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.isStrictModeLocked) {
                                    "엄격 모드 잠금 중 · ${FocusRuleEvaluator.formatDurationHms(uiState.strictModeRemainingMillis)}"
                                } else {
                                    "엄격 모드 (중도 해제 잠금)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (uiState.isStrictModeLocked) {
                                    "타이머가 끝날 때까지 활성 차단 규칙과 빠른 차단을 해제할 수 없습니다"
                                } else {
                                    "유혹에 흔들리지 않도록 설정 변경과 중도 종료를 잠급니다"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenStrictMode,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("home_open_strict_mode_button")
                        ) {
                            Text(if (uiState.isStrictModeLocked) "상태" else "설정")
                        }
                    }
                }
            }

            // Optional One UI-style Focus Home Launcher Card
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GridView,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "포커스 홈 런처 (차단 앱 어둡게 보기)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "설치된 모든 앱을 홈 화면처럼 띄우고 차단 중인 앱은 절전 모드처럼 어둡게 잠금 표시합니다",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = onOpenFocusLauncher,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("home_open_focus_launcher_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "포커스 앱 런처 열기 (전체 앱 보기)",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "기본 홈 화면(런처)으로 선택 허용",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "켜면 휴대폰 홈 버튼의 기본 홈 앱으로 '포커스블록 홈'을 선택할 수 있습니다",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.isHomeLauncherAliasEnabled,
                                onCheckedChange = onToggleHomeLauncherAlias,
                                modifier = Modifier.testTag("home_launcher_alias_switch")
                            )
                        }

                        AnimatedVisibility(visible = uiState.isHomeLauncherAliasEnabled) {
                            OutlinedButton(
                                onClick = onOpenHomeAppSettings,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_open_default_home_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("기본 홈 앱 설정 열기 (One UI ↔ 포커스블록 홈)")
                            }
                        }
                    }
                }
            }

            // Selected Quick Block Apps & Mode Switcher Card
            item {
                val isAllowlist = quickMode == AppListMode.ALLOWLIST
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAllowlist) Icons.Rounded.CheckCircle else Icons.Rounded.Apps,
                                    contentDescription = null,
                                    tint = if (isAllowlist) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isAllowlist) {
                                        stringResource(R.string.quick_block_allowlist_title)
                                    } else {
                                        stringResource(R.string.quick_block_apps_title)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(
                                onClick = { showQuickAppPicker = true },
                                modifier = Modifier.testTag("home_edit_apps_button")
                            ) {
                                Text(
                                    text = if (selectedPackages.isEmpty()) {
                                        if (isAllowlist) {
                                            stringResource(R.string.quick_block_select_allowed_apps)
                                        } else {
                                            stringResource(R.string.quick_block_select_apps)
                                        }
                                    } else {
                                        "${stringResource(R.string.quick_block_edit_apps)} (${selectedPackages.size})"
                                    }
                                )
                            }
                        }

                        // Blocklist vs Allowlist Mode Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !isAllowlist,
                                onClick = { onUpdateQuickMode(AppListMode.BLOCKLIST) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.list_mode_blocklist),
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_mode_blocklist_chip")
                            )
                            FilterChip(
                                selected = isAllowlist,
                                onClick = { onUpdateQuickMode(AppListMode.ALLOWLIST) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.list_mode_allowlist),
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_mode_allowlist_chip")
                            )
                        }

                        if (selectedAppModels.isEmpty()) {
                            Surface(
                                color = if (isAllowlist) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showQuickAppPicker = true }
                                    .testTag("home_select_apps_empty_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = if (isAllowlist) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Text(
                                        text = if (isAllowlist) {
                                            stringResource(R.string.quick_block_allowlist_empty)
                                        } else {
                                            stringResource(R.string.quick_block_no_apps_selected)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(selectedAppModels, key = { it.first }) { (pkg, name) ->
                                    val activelyBlocked = uiState.isPackageCurrentlyBlocked(pkg)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.width(64.dp)
                                    ) {
                                        AppIconView(
                                            packageName = pkg,
                                            appName = name,
                                            appsProvider = appsProvider,
                                            size = 46.dp,
                                            isBlocked = activelyBlocked
                                        )
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (activelyBlocked) {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Global Always-Allowed Apps (Exceptions) Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.global_allowlist_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isGlobalLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "엄격 모드 잠김",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    if (isGlobalLocked) {
                                        onUpdateGlobalAllowlist(globalAllowedPackages)
                                    } else {
                                        showGlobalAllowPicker = true
                                    }
                                },
                                modifier = Modifier.testTag("home_edit_global_allowlist_button")
                            ) {
                                Text(
                                    text = "${stringResource(R.string.global_allowlist_edit)} (${globalAllowedPackages.size})"
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.global_allowlist_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (globalAllowedModels.isEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isGlobalLocked) {
                                            onUpdateGlobalAllowlist(globalAllowedPackages)
                                        } else {
                                            showGlobalAllowPicker = true
                                        }
                                    }
                            ) {
                                Text(
                                    text = stringResource(R.string.global_allowlist_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(globalAllowedModels, key = { it.first }) { (pkg, name) ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.width(64.dp)
                                    ) {
                                        AppIconView(
                                            packageName = pkg,
                                            appName = name,
                                            appsProvider = appsProvider,
                                            size = 42.dp
                                        )
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Website Blocking Settings Card (placed at bottom of Quick Block tab)
            item {
                val webConfig = uiState.websiteGuardConfig
                val enabledSitesCount = uiState.blockedWebsites.count { it.isEnabled }
                val totalSitesCount = uiState.blockedWebsites.size
                val isDnsRunning = uiState.permissionStatus.dnsVpnRunning
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (webConfig.isEnabled) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenWebsiteSettings)
                        .testTag("home_website_settings_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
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
                                        if (webConfig.isEnabled) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = if (webConfig.isEnabled) {
                                        MaterialTheme.colorScheme.onSecondary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "웹차단 기능 설정",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (webConfig.isEnabled) {
                                        val vpnLabel = if (isDnsRunning) "DNS 방화벽 가동 중" else "브라우저 감시 활성"
                                        "$vpnLabel · ${enabledSitesCount}개 사이트 차단 중"
                                    } else {
                                        "등록된 사이트 ${totalSitesCount}개 · TOP 300 목록 및 우회 접속 차단"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = webConfig.isEnabled,
                                onCheckedChange = onToggleWebsiteGuard,
                                modifier = Modifier.testTag("home_website_guard_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenWebsiteSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("home_open_website_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "웹차단 사이트 · 우회 차단 설정 열기",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Permissions & Dual-Engine Diagnostics Card
            item {
                PermissionReadinessCard(
                    accessibilityEnabled = uiState.permissionStatus.accessibilityEnabled,
                    accessibilityConnected = uiState.permissionStatus.accessibilityServiceConnected,
                    usageAccessGranted = uiState.permissionStatus.usageAccessGranted,
                    overlayGranted = uiState.permissionStatus.overlayGranted,
                    notificationsGranted = uiState.permissionStatus.notificationsGranted,
                    guardServiceRunning = uiState.permissionStatus.guardServiceRunning,
                    lastDetectedLabel = uiState.lastDetectedPackage?.let { appsProvider.getAppLabel(it) },
                    lastEngineSource = uiState.lastEngineSource,
                    lastOverlayError = uiState.lastOverlayError,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                    onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onOpenPermissionDialog = onOpenPermissionDialog,
                    onRunOverlaySelfTest = onRunOverlaySelfTest
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showQuickAppPicker) {
        AppPickerSheet(
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            initialSelection = selectedPackages,
            appsProvider = appsProvider,
            mode = if (quickMode == AppListMode.ALLOWLIST) {
                AppPickerMode.ALLOWLIST
            } else {
                AppPickerMode.BLOCKLIST
            },
            globalAllowedPackages = globalAllowedPackages,
            onDismiss = { showQuickAppPicker = false },
            onConfirm = { newSelection ->
                onUpdateQuickApps(newSelection)
                showQuickAppPicker = false
            }
        )
    }

    if (showGlobalAllowPicker) {
        AppPickerSheet(
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            initialSelection = globalAllowedPackages,
            appsProvider = appsProvider,
            mode = AppPickerMode.GLOBAL_EXCEPTIONS,
            onDismiss = { showGlobalAllowPicker = false },
            onConfirm = { newSelection ->
                onUpdateGlobalAllowlist(newSelection)
                showGlobalAllowPicker = false
            }
        )
    }
}

@Composable
private fun QuickBlockHeroCard(
    uiState: FocusUiState,
    listMode: AppListMode,
    selectedMinutes: Int,
    selectedAppsCount: Int,
    onSelectMinutes: (Int) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenAppPicker: () -> Unit
) {
    val isRunning = uiState.isQuickBlockRunning
    val isAllowlist = listMode == AppListMode.ALLOWLIST
    val lockedByStrict = isRunning && uiState.isStrictModeLocked && uiState.strictMode.lockQuickBlock
    val presets = listOf(15, 30, 60, 120)
    val chrome = LocalFocusChromePalette.current

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = chrome.heroContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_focus_shield_banner_1797210964887),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (isRunning) 0.55f else 0.35f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                chrome.heroGradientStart.copy(alpha = 0.62f),
                                chrome.heroGradientEnd.copy(alpha = 0.92f)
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
                // Status Pill
                Surface(
                    color = if (isRunning || isAllowlist) {
                        MintAccent.copy(alpha = 0.18f)
                    } else {
                        Color.White.copy(alpha = 0.1f)
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(
                        1.dp,
                        if (isRunning || isAllowlist) {
                            MintAccent.copy(alpha = 0.45f)
                        } else {
                            Color.White.copy(alpha = 0.15f)
                        },
                        RoundedCornerShape(999.dp)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isRunning || isAllowlist) MintAccent else MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = when {
                                isRunning && isAllowlist -> "허용 목록 집중 차단 실행 중"
                                isRunning -> stringResource(R.string.quick_block_active_badge)
                                isAllowlist -> "허용 목록 모드 · 예외 외 전체 차단"
                                else -> stringResource(R.string.quick_block_ready_badge)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isRunning || isAllowlist) MintAccent else Color.White
                        )
                    }
                }

                if (isRunning) {
                    CountdownArcGauge(
                        progress = uiState.quickBlockProgress,
                        accentStart = if (isAllowlist) MintAccent else MaterialTheme.colorScheme.primary,
                        accentEnd = if (isAllowlist) MaterialTheme.colorScheme.primary else MintAccent,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        size = 186.dp,
                        strokeWidth = 12.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = FocusRuleEvaluator.formatDurationHms(uiState.quickBlockRemainingMillis),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                            Text(
                                text = if (isAllowlist) {
                                    "허용 외 전체 차단 중"
                                } else {
                                    "${selectedAppsCount}개 앱 보호 중"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MintAccent
                            )
                        }
                    }

                    Button(
                        onClick = onStop,
                        enabled = !lockedByStrict,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("quick_block_stop_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White,
                            disabledContainerColor = StrictAmberLight.copy(alpha = 0.2f),
                            disabledContentColor = StrictAmberLight
                        )
                    ) {
                        Icon(
                            imageVector = if (lockedByStrict) Icons.Rounded.Lock else Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (lockedByStrict) {
                                stringResource(R.string.quick_block_locked_by_strict)
                            } else {
                                stringResource(R.string.quick_block_stop)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = FocusRuleEvaluator.formatKoreanDuration(selectedMinutes * 60_000L),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.quick_block_duration_title),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { mins ->
                            val isPicked = selectedMinutes == mins
                            val label = if (mins >= 60) "${mins / 60}시간" else "${mins}분"
                            FilterChip(
                                selected = isPicked,
                                onClick = { onSelectMinutes(mins) },
                                label = {
                                    Text(
                                        text = label,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.85f),
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isPicked,
                                    borderColor = Color.White.copy(alpha = 0.16f),
                                    selectedBorderColor = MintAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_preset_${mins}m")
                            )
                        }
                    }

                    DurationWheelTimePicker(
                        hours = selectedMinutes / 60,
                        minutes = selectedMinutes % 60,
                        seconds = 0,
                        maxHours = 12,
                        showSeconds = false,
                        onDurationChange = { h, m, _ ->
                            onSelectMinutes((h * 60 + m).coerceIn(1, 720))
                        },
                        darkHeroStyle = true,
                        testTagPrefix = "quick_block_duration"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isAllowlist && selectedAppsCount == 0) {
                            OutlinedButton(
                                onClick = onOpenAppPicker,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("quick_block_pick_first_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    MintAccent.copy(alpha = 0.7f)
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Apps,
                                    contentDescription = null,
                                    tint = MintAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.quick_block_select_apps),
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            val buttonLabel = if (isAllowlist) {
                                if (selectedAppsCount > 0) {
                                    "빠른 차단 시작 (허용 ${selectedAppsCount}개 외 전체)"
                                } else {
                                    "빠른 차단 시작 (공통 예외 외 전체)"
                                }
                            } else {
                                "${stringResource(R.string.quick_block_start)} (${selectedAppsCount}개 앱)"
                            }
                            Button(
                                onClick = onStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("quick_block_start_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAllowlist) MintAccent else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isAllowlist) Color(0xFF061533) else MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = buttonLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricTile(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionReadinessCard(
    accessibilityEnabled: Boolean,
    accessibilityConnected: Boolean,
    usageAccessGranted: Boolean,
    overlayGranted: Boolean,
    notificationsGranted: Boolean,
    guardServiceRunning: Boolean,
    lastDetectedLabel: String?,
    lastEngineSource: String?,
    lastOverlayError: String?,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenPermissionDialog: () -> Unit,
    onRunOverlaySelfTest: () -> Unit
) {
    val coreReady = (usageAccessGranted && overlayGranted) || accessibilityConnected
    val allGranted = usageAccessGranted && overlayGranted && notificationsGranted && accessibilityConnected

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (coreReady) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (coreReady) 0.dp else 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (coreReady) Icons.Rounded.CheckCircle else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (coreReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (coreReady) {
                                "실시간 차단 엔진 준비 완료"
                            } else {
                                stringResource(R.string.perm_section_title)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val engineSummary = buildString {
                            append(if (guardServiceRunning) "포그라운드 감시 ON" else "포그라운드 대기")
                            append(" · ")
                            append(if (accessibilityConnected) "접근성 ON" else "접근성 선택")
                            if (!lastDetectedLabel.isNullOrBlank()) {
                                append(" · 최근: $lastDetectedLabel")
                                if (!lastEngineSource.isNullOrBlank()) {
                                    append("($lastEngineSource)")
                                }
                            }
                        }
                        Text(
                            text = engineSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!lastOverlayError.isNullOrBlank()) {
                Text(
                    text = "오버레이 진단: $lastOverlayError",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRunOverlaySelfTest,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_self_test_overlay_button")
                ) {
                    Text("차단막 즉시 테스트", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenPermissionDialog,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_open_perm_dialog_button")
                ) {
                    Text("권한 마법사 열기", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            AnimatedVisibility(visible = !allGranted) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionRowItem(
                        icon = Icons.Rounded.BarChart,
                        title = "1. ${stringResource(R.string.perm_usage_title)} (필수)",
                        description = stringResource(R.string.perm_usage_desc),
                        granted = usageAccessGranted,
                        grantedLabel = stringResource(R.string.perm_granted),
                        actionLabel = stringResource(R.string.perm_action_enable),
                        testTag = "perm_usage_button",
                        onEnableClick = onOpenUsageAccessSettings
                    )
                    PermissionRowItem(
                        icon = Icons.Rounded.Layers,
                        title = "2. 다른 앱 위에 표시 (필수)",
                        description = "차단된 앱이 실행될 때 즉시 차단막 화면으로 덮어씁니다",
                        granted = overlayGranted,
                        grantedLabel = stringResource(R.string.perm_granted),
                        actionLabel = stringResource(R.string.perm_action_enable),
                        testTag = "perm_overlay_button",
                        onEnableClick = onOpenOverlayPermissionSettings
                    )
                    PermissionRowItem(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "3. ${stringResource(R.string.perm_notification_title)}",
                        description = stringResource(R.string.perm_notification_desc),
                        granted = notificationsGranted,
                        grantedLabel = stringResource(R.string.perm_granted),
                        actionLabel = stringResource(R.string.perm_action_enable),
                        testTag = "perm_notification_button",
                        onEnableClick = onRequestNotificationPermission
                    )
                    PermissionRowItem(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = "4. ${stringResource(R.string.perm_accessibility_title)} (속도 강화)",
                        description = when {
                            accessibilityConnected -> "초고속 감지 및 즉시 홈 복귀가 활성화되었습니다"
                            accessibilityEnabled -> "설정은 켜져 있으나 대기 중입니다. 접근성에서 껐다 다시 켜 주세요."
                            else -> "선택 사항 · 켜면 0.05초 내 즉시 차단합니다 (제한된 설정 시 앱 정보 → ⋮ → 제한된 설정 허용)"
                        },
                        granted = accessibilityConnected,
                        grantedLabel = "감시 중",
                        actionLabel = if (accessibilityEnabled) "재연결" else stringResource(R.string.perm_action_enable),
                        testTag = "perm_accessibility_button",
                        onEnableClick = onOpenAccessibilitySettings
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRowItem(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    testTag: String,
    onEnableClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = grantedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                Button(
                    onClick = onEnableClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
