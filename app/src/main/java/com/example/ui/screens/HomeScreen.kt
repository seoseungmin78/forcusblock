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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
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
import com.example.data.local.AppLanguage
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
import com.example.ui.i18n.formatDurationLocalized
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.lStr
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.theme.StrictAmberLight
import com.example.ui.viewmodel.FocusUiState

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
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onStartPomodoro: (Int, Int, Int, Long) -> Unit = { _, _, _, _ -> },
    onStopPomodoro: () -> Unit = {},
    onSavePomodoroSchedule: (com.example.data.local.PomodoroScheduleEntity) -> Unit = {},
    onTogglePomodoroSchedule: (com.example.data.local.PomodoroScheduleEntity, Boolean) -> Unit = { _, _ -> },
    onDeletePomodoroSchedule: (com.example.data.local.PomodoroScheduleEntity) -> Unit = {},
    onActivateEmergencyPass: (String, String, Int) -> Unit = { _, _, _ -> },
    onUpdateEmergencyPassEligiblePackages: (Set<String>) -> Unit = {},
    onRequestAddQuickTile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedMinutes by rememberSaveable { mutableIntStateOf(30) }
    var showQuickAppPicker by rememberSaveable { mutableStateOf(false) }
    var showGlobalAllowPicker by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    val isEn = isEnglishUi()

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
                    Text(
                        text = lStr(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                        contentDescription = tr("엄격 모드 활성", "Strict Mode Active"),
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = tr("잠금", "Locked"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showLanguageDialog = true },
                            modifier = Modifier.testTag("home_header_language_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = tr("언어 선택", "Select Language"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenThemeSheet,
                            modifier = Modifier.testTag("home_header_theme_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = tr("테마 및 배경 설정", "Theme & Wallpaper"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Top Permission Required Banner (shown only when blocking cannot run yet)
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
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = tr("차단 권한이 필요합니다", "Blocking permissions required"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = onOpenPermissionDialog,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("home_top_permission_button")
                            ) {
                                Text(tr("허용", "Allow"))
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
                        title = lStr(R.string.summary_blocked_today),
                        value = if (isEn) "${uiState.todayBlockedAttempts}" else "${uiState.todayBlockedAttempts}회",
                        icon = Icons.Rounded.Shield,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = lStr(R.string.summary_active_rules),
                        value = if (isEn) "${uiState.activeRulesCount}" else "${uiState.activeRulesCount}개",
                        icon = Icons.Rounded.Bolt,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = lStr(R.string.summary_screen_time),
                        value = if (uiState.permissionStatus.usageAccessGranted) {
                            formatDurationLocalized(uiState.totalTodayScreenTimeMillis, isEn)
                        } else {
                            lStr(R.string.summary_permission_needed)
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
                    onStopPomodoro = onStopPomodoro,
                    onSavePomodoroSchedule = onSavePomodoroSchedule,
                    onTogglePomodoroSchedule = onTogglePomodoroSchedule,
                    onDeletePomodoroSchedule = onDeletePomodoroSchedule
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

            // Strict Mode Card (clean clickable row, no redundant nested button)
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
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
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
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.isStrictModeLocked) {
                                    "${lStr(R.string.strict_title)} · ${FocusRuleEvaluator.formatDurationHms(uiState.strictModeRemainingMillis)}"
                                } else {
                                    lStr(R.string.strict_title)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (uiState.isStrictModeLocked) {
                                Text(
                                    text = tr("잠금 해제 전까지 변경 불가", "Locked until timer ends"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Default Home Launcher Opt-In Card (compact, no redundant launcher button)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = tr("기본 홈 화면(런처)으로 사용", "Use as Default Home Launcher"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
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
                                Text(tr("기본 홈 앱 설정 열기", "Open Default Home Settings"))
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
                                        lStr(R.string.quick_block_allowlist_title)
                                    } else {
                                        lStr(R.string.quick_block_apps_title)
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
                                            lStr(R.string.quick_block_select_allowed_apps)
                                        } else {
                                            lStr(R.string.quick_block_select_apps)
                                        }
                                    } else {
                                        "${lStr(R.string.quick_block_edit_apps)} (${selectedPackages.size})"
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
                                        text = lStr(R.string.list_mode_blocklist),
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
                                        text = lStr(R.string.list_mode_allowlist),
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
                                            lStr(R.string.quick_block_allowlist_empty)
                                        } else {
                                            lStr(R.string.quick_block_no_apps_selected)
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
                                    text = lStr(R.string.global_allowlist_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isGlobalLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = tr("엄격 모드 잠김", "Locked by Strict Mode"),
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
                                    text = "${lStr(R.string.global_allowlist_edit)} (${globalAllowedPackages.size})"
                                )
                            }
                        }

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
                                    text = lStr(R.string.global_allowlist_empty),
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

            // Website Blocking Settings Card (clean clickable card + toggle, no redundant giant button)
            item {
                val webConfig = uiState.websiteGuardConfig
                val enabledSitesCount = uiState.blockedWebsites.count { it.isEnabled }
                val totalSitesCount = uiState.blockedWebsites.size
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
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
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("웹사이트 차단", "Website Blocking"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (webConfig.isEnabled) {
                                    tr("${enabledSitesCount}개 차단 중", "$enabledSitesCount active")
                                } else {
                                    tr("등록 ${totalSitesCount}개", "$totalSitesCount sites")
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
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Show Permissions Card ONLY when at least one permission is missing (no debug buttons!)
            val allPermsGranted = uiState.permissionStatus.usageAccessGranted &&
                uiState.permissionStatus.overlayGranted &&
                uiState.permissionStatus.notificationsGranted &&
                uiState.permissionStatus.accessibilityServiceConnected
            if (!allPermsGranted) {
                item {
                    PermissionReadinessCard(
                        accessibilityEnabled = uiState.permissionStatus.accessibilityEnabled,
                        accessibilityConnected = uiState.permissionStatus.accessibilityServiceConnected,
                        usageAccessGranted = uiState.permissionStatus.usageAccessGranted,
                        overlayGranted = uiState.permissionStatus.overlayGranted,
                        notificationsGranted = uiState.permissionStatus.notificationsGranted,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                        onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                        onRequestNotificationPermission = onRequestNotificationPermission
                    )
                }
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

    if (showLanguageDialog) {
        val currentLang = uiState.appPreferences.parsedLanguage
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(tr("언어 선택", "Select Language"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        val selected = currentLang == lang
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectLanguage(lang)
                                    showLanguageDialog = false
                                }
                                .testTag("language_dialog_${lang.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (lang == AppLanguage.SYSTEM) {
                                        tr("시스템 기본", "System Default")
                                    } else {
                                        lang.koName
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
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
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(tr("닫기", "Close"))
                }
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
                                isRunning && isAllowlist -> tr("허용 목록 집중 중", "Allowlist Active")
                                isRunning -> lStr(R.string.quick_block_active_badge)
                                isAllowlist -> tr("허용 외 전체 차단", "Allowlist Mode")
                                else -> lStr(R.string.quick_block_ready_badge)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isRunning || isAllowlist) MintAccent else Color.White
                        )
                    }
                }

                val isEn = isEnglishUi()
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
                                    tr("허용 외 전체 차단 중", "Blocking non-allowed apps")
                                } else {
                                    tr("${selectedAppsCount}개 앱 차단 중", "$selectedAppsCount apps blocked")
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
                                lStr(R.string.quick_block_locked_by_strict)
                            } else {
                                lStr(R.string.quick_block_stop)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = formatDurationLocalized(selectedMinutes * 60_000L, isEn),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = lStr(R.string.quick_block_duration_title),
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
                            val label = if (isEn) {
                                if (mins >= 60) "${mins / 60}h" else "${mins}m"
                            } else {
                                if (mins >= 60) "${mins / 60}시간" else "${mins}분"
                            }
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
                                    text = lStr(R.string.quick_block_select_apps),
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            val buttonLabel = if (isAllowlist) {
                                if (selectedAppsCount > 0) {
                                    tr(
                                        "빠른 차단 시작 (허용 ${selectedAppsCount}개 외)",
                                        "Start Block (Allow $selectedAppsCount)"
                                    )
                                } else {
                                    tr("빠른 차단 시작 (예외 외 전체)", "Start Block (Exceptions Only)")
                                }
                            } else {
                                "${lStr(R.string.quick_block_start)} (${if (isEn) "$selectedAppsCount" else "${selectedAppsCount}개"})"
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
    onOpenAccessibilitySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = lStr(R.string.perm_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!usageAccessGranted) {
                PermissionRowItem(
                    icon = Icons.Rounded.BarChart,
                    title = lStr(R.string.perm_usage_title),
                    description = lStr(R.string.perm_usage_desc),
                    granted = false,
                    grantedLabel = lStr(R.string.perm_granted),
                    actionLabel = lStr(R.string.perm_action_enable),
                    testTag = "perm_usage_button",
                    onEnableClick = onOpenUsageAccessSettings
                )
            }
            if (!overlayGranted) {
                PermissionRowItem(
                    icon = Icons.Rounded.Layers,
                    title = tr("다른 앱 위에 표시", "Display Over Other Apps"),
                    description = tr("차단 화면 표시에 필요", "Required to show block screen"),
                    granted = false,
                    grantedLabel = lStr(R.string.perm_granted),
                    actionLabel = lStr(R.string.perm_action_enable),
                    testTag = "perm_overlay_button",
                    onEnableClick = onOpenOverlayPermissionSettings
                )
            }
            if (!notificationsGranted) {
                PermissionRowItem(
                    icon = Icons.Rounded.NotificationsActive,
                    title = lStr(R.string.perm_notification_title),
                    description = lStr(R.string.perm_notification_desc),
                    granted = false,
                    grantedLabel = lStr(R.string.perm_granted),
                    actionLabel = lStr(R.string.perm_action_enable),
                    testTag = "perm_notification_button",
                    onEnableClick = onRequestNotificationPermission
                )
            }
            if (!accessibilityConnected) {
                PermissionRowItem(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = lStr(R.string.perm_accessibility_title),
                    description = if (accessibilityEnabled) {
                        tr("접근성에서 껐다 다시 켜 주세요", "Toggle off and back on in Accessibility")
                    } else {
                        lStr(R.string.perm_accessibility_desc)
                    },
                    granted = false,
                    grantedLabel = lStr(R.string.perm_granted),
                    actionLabel = if (accessibilityEnabled) tr("재연결", "Retry") else lStr(R.string.perm_action_enable),
                    testTag = "perm_accessibility_button",
                    onEnableClick = onOpenAccessibilitySettings
                )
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
