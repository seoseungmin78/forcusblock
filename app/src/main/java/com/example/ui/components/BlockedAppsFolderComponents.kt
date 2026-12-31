package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.ui.theme.FocusHomeThemeStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.FocusUiState

private val BLOCKED_FOLDER_TINT = Color(0xFFE11D48)

/**
 * Android-style 2x2 smart folder tile that collects all currently blocked apps on Focus Home.
 */
@Composable
fun BlockedAppsFolderTileView(
    blockedApps: List<InstalledAppInfo>,
    themeStyle: FocusHomeThemeStyle,
    appsProvider: InstalledAppsProvider,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewApps = remember(blockedApps) { blockedApps.take(4) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("focus_home_blocked_folder_tile"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.size(58.dp)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(BLOCKED_FOLDER_TINT.copy(alpha = if (themeStyle.isDark) 0.22f else 0.12f))
                    .background(themeStyle.folderSurface)
                    .border(
                        width = 1.25.dp,
                        color = BLOCKED_FOLDER_TINT.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (previewApps.isEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = BLOCKED_FOLDER_TINT,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            BlockedMiniSlot(previewApps.getOrNull(0), appsProvider)
                            BlockedMiniSlot(previewApps.getOrNull(1), appsProvider)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            BlockedMiniSlot(previewApps.getOrNull(2), appsProvider)
                            BlockedMiniSlot(previewApps.getOrNull(3), appsProvider)
                        }
                    }
                }
            }

            // Crisp lock badge on bottom-right corner
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(BLOCKED_FOLDER_TINT)
                    .border(1.5.dp, themeStyle.cardSurface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "차단 잠금 폴더",
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        Text(
            text = "차단 중 (${blockedApps.size})",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = themeStyle.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BlockedMiniSlot(
    appInfo: InstalledAppInfo?,
    appsProvider: InstalledAppsProvider
) {
    if (appInfo == null) {
        Spacer(modifier = Modifier.size(20.dp))
    } else {
        AppIconView(
            packageName = appInfo.packageName,
            appName = appInfo.appName,
            appsProvider = appsProvider,
            size = 20.dp,
            isBlocked = true
        )
    }
}

/**
 * Floating Android-style expanded folder modal showing all currently blocked apps,
 * with built-in 1-tap Emergency Temporary Unlock support.
 */
@Composable
fun ExpandedBlockedAppsFolderDialog(
    blockedApps: List<InstalledAppInfo>,
    uiState: FocusUiState,
    themeStyle: FocusHomeThemeStyle,
    appsProvider: InstalledAppsProvider,
    onActivateEmergencyPass: (packageName: String, appName: String, durationMinutes: Int) -> Unit,
    onOpenQuickBlockTab: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedApp by remember(blockedApps) { mutableStateOf<InstalledAppInfo?>(null) }
    var selectedMinutes by remember { mutableIntStateOf(2) }

    val pass = uiState.emergencyPass
    val isPassActive = pass.isAnyPassActive(uiState.nowMillis)
    val isInCooldown = pass.isInCooldown(uiState.nowMillis)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = themeStyle.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .border(1.25.dp, BLOCKED_FOLDER_TINT.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                .testTag("expanded_blocked_folder_dialog")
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
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BLOCKED_FOLDER_TINT.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = BLOCKED_FOLDER_TINT,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "차단 중인 앱",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = themeStyle.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${blockedApps.size}개 잠금 중")
                                    if (uiState.isQuickBlockRunning) {
                                        append(" · ")
                                        append(FocusRuleEvaluator.formatDurationHms(uiState.quickBlockRemainingMillis))
                                        append(" 남음")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = if (uiState.isQuickBlockRunning) {
                                        JetBrainsMonoFamily
                                    } else {
                                        MaterialTheme.typography.labelSmall.fontFamily
                                    }
                                ),
                                color = themeStyle.secondaryText
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("blocked_folder_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "닫기",
                            tint = themeStyle.secondaryText
                        )
                    }
                }

                if (blockedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "현재 차단 중인 앱이 없습니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = themeStyle.secondaryText
                        )
                    }
                } else {
                    Text(
                        text = "열쇠 표시가 있는 미리 등록된 앱(금융·필수 앱)만 긴급 1회 일시 해제(1~3분)를 사용할 수 있습니다.",
                        style = MaterialTheme.typography.labelSmall,
                        color = themeStyle.secondaryText
                    )

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(blockedApps, key = { it.packageName }) { appInfo ->
                            val isSelected = selectedApp?.packageName == appInfo.packageName
                            val isEligible = pass.isEligibleForPass(appInfo.packageName)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) BLOCKED_FOLDER_TINT.copy(alpha = 0.16f)
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = if (isSelected) 1.25.dp else 0.dp,
                                        color = if (isSelected) BLOCKED_FOLDER_TINT else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        selectedApp = if (isSelected) null else appInfo
                                    }
                                    .padding(vertical = 6.dp, horizontal = 2.dp)
                                    .testTag("blocked_folder_app_${appInfo.packageName}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box {
                                    AppIconView(
                                        packageName = appInfo.packageName,
                                        appName = appInfo.appName,
                                        appsProvider = appsProvider,
                                        size = 52.dp,
                                        isBlocked = true
                                    )
                                    if (isEligible) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondary)
                                                .border(1.5.dp, themeStyle.cardSurface, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Key,
                                                contentDescription = "해제권 허용 앱",
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = appInfo.appName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = themeStyle.primaryText.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Inline 1-tap Emergency Pass panel when a blocked app is tapped
                val tapped = selectedApp
                if (tapped != null) {
                    val isTappedEligible = pass.isEligibleForPass(tapped.packageName)
                    Surface(
                        color = themeStyle.chipSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, themeStyle.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isTappedEligible) Icons.Rounded.Key else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = BLOCKED_FOLDER_TINT,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isTappedEligible) {
                                        "'${tapped.appName}' 긴급 1회 해제"
                                    } else {
                                        "'${tapped.appName}' 해제권 미등록 앱"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = themeStyle.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            when {
                                !isTappedEligible -> {
                                    Text(
                                        text = "미리 등록된 해제권 허용 앱만 임시 해제할 수 있습니다. 금융·필수 앱이라면 '빠른 차단 → 긴급 해제권 → 허용 앱'에서 미리 등록해 두세요.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = themeStyle.secondaryText
                                    )
                                }

                                isPassActive -> {
                                    Text(
                                        text = "현재 '${pass.activeAppName}' 긴급 해제 사용 중 (${FocusRuleEvaluator.formatDurationHms(pass.remainingPassMillis(uiState.nowMillis))} 남음)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = themeStyle.secondaryText
                                    )
                                }

                                isInCooldown -> {
                                    Text(
                                        text = "긴급 해제권 쿨다운 중입니다 (${FocusRuleEvaluator.formatKoreanDuration(pass.remainingCooldownMillis(uiState.nowMillis))} 후 재사용 가능)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = themeStyle.secondaryText
                                    )
                                }

                                else -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(1, 2, 3).forEach { min ->
                                            FilterChip(
                                                selected = selectedMinutes == min,
                                                onClick = { selectedMinutes = min },
                                                label = { Text("${min}분") },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = BLOCKED_FOLDER_TINT.copy(alpha = 0.2f),
                                                    selectedLabelColor = themeStyle.primaryText
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("blocked_folder_pass_min_$min")
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            onActivateEmergencyPass(tapped.packageName, tapped.appName, selectedMinutes)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = BLOCKED_FOLDER_TINT,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("blocked_folder_emergency_unlock_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("${selectedMinutes}분간 긴급 해제 (${pass.cooldownMinutes}분 쿨다운)")
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenQuickBlockTab()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocked_folder_manage_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("빠른 차단 관리")
                }
            }
        }
    }
}
