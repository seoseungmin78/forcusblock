package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.WebsiteGuardConfigEntity
import com.example.data.local.WebsiteRuleType
import com.example.service.RankedWebsiteItem
import com.example.service.TopWebsitesCatalog
import com.example.service.WebsiteCategory
import com.example.service.WebsitePresetBundle
import com.example.service.WebsiteRuleEvaluator
import com.example.ui.components.TopWebsitesBrowserSheet
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalFocusChromePalette
import com.example.ui.theme.MintAccent
import com.example.ui.viewmodel.FocusUiState

@Composable
fun WebsitesScreen(
    uiState: FocusUiState,
    onToggleWebsiteGuard: (Boolean) -> Unit,
    onUpdateWebsiteGuardConfig: (WebsiteGuardConfigEntity) -> Unit,
    onAddWebsiteRule: (String, WebsiteRuleType) -> Unit,
    onApplyPresetBundle: (WebsitePresetBundle) -> Unit,
    onAddTopWebsitesBatch: (List<RankedWebsiteItem>, String) -> Unit,
    onClearAllWebsites: () -> Unit,
    onToggleWebsiteRule: (BlockedWebsiteEntity, Boolean) -> Unit,
    onDeleteWebsiteRule: (BlockedWebsiteEntity) -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf(WebsiteRuleType.DOMAIN) }
    var listSearchQuery by rememberSaveable { mutableStateOf("") }
    var showTop300Sheet by rememberSaveable { mutableStateOf(false) }
    var showClearConfirmDialog by rememberSaveable { mutableStateOf(false) }

    val config = uiState.websiteGuardConfig
    val websites = uiState.blockedWebsites
    val enabledCount = websites.count { it.isEnabled }
    val isVpnActive = uiState.permissionStatus.dnsVpnRunning
    val isLockedByStrict = uiState.isStrictModeLocked && uiState.strictMode.lockProfiles
    val existingDomainSet = remember(websites) {
        websites
            .filter { it.parsedRuleType == WebsiteRuleType.DOMAIN }
            .map { it.pattern.lowercase() }
            .toSet()
    }
    val top300RegisteredCount = remember(existingDomainSet) {
        TopWebsitesCatalog.ALL_TOP_300.count { it.domain.lowercase() in existingDomainSet }
    }
    val filteredWebsites = remember(websites, listSearchQuery) {
        val q = listSearchQuery.trim().lowercase()
        if (q.isEmpty()) websites else websites.filter {
            it.label.lowercase().contains(q) || it.pattern.lowercase().contains(q)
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("websites_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("뒤로 가기", "Back")
                            )
                        }
                    }
                    Text(
                        text = tr("웹사이트 차단", "Website Blocking"),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Hero DNS Firewall + Anti-Bypass Master Card
            item {
                val chrome = LocalFocusChromePalette.current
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (config.isEnabled && isVpnActive) {
                                                MintAccent.copy(alpha = 0.2f)
                                            } else {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (config.isEnabled && isVpnActive) {
                                            Icons.Rounded.VpnLock
                                        } else {
                                            Icons.Rounded.PublicOff
                                        },
                                        contentDescription = null,
                                        tint = if (config.isEnabled && isVpnActive) MintAccent else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (config.isEnabled && isVpnActive) {
                                            tr("DNS 웹 방화벽 작동 중", "DNS Firewall Active")
                                        } else if (config.isEnabled) {
                                            tr("VPN 권한 필요", "VPN Permission Needed")
                                        } else {
                                            tr("웹사이트 차단 꺼짐", "Website Blocking Off")
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = tr("활성 규칙 ${enabledCount}개 · 로컬 처리", "$enabledCount active rules · On-device"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                }
                            }
                            Switch(
                                checked = config.isEnabled,
                                onCheckedChange = onToggleWebsiteGuard,
                                modifier = Modifier.testTag("website_guard_master_switch")
                            )
                        }

                        // Status Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                label = if (isVpnActive) "DNS VPN ON" else "DNS VPN OFF",
                                active = isVpnActive,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = if (uiState.permissionStatus.accessibilityServiceConnected) {
                                    tr("주소창 감시 ON", "URL Guard ON")
                                } else {
                                    tr("주소창 감시 OFF", "URL Guard OFF")
                                },
                                active = uiState.permissionStatus.accessibilityServiceConnected,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!uiState.lastBlockedDomain.isNullOrBlank()) {
                            Text(
                                text = tr(
                                    "최근 차단: ${uiState.lastBlockedDomain}",
                                    "Last blocked: ${uiState.lastBlockedDomain}"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MintAccent
                            )
                        }
                    }
                }
            }

            // Private DNS Anti-Bypass Warning Banner (if system Private DNS is enabled)
            if (uiState.permissionStatus.isPrivateDnsStrictOrAuto) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = tr("비공개 DNS 우회 주의", "Private DNS Warning"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = tr(
                                    "비공개 DNS를 끄거나 접근성 감시를 켜 두세요.",
                                    "Turn off Private DNS or keep Accessibility guard enabled."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onOpenNetworkSettings,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("website_open_network_settings_button")
                                ) {
                                    Text(tr("네트워크 설정", "Network Settings"))
                                }
                                if (!uiState.permissionStatus.accessibilityServiceConnected) {
                                    OutlinedButton(
                                        onClick = onOpenAccessibilitySettings,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("website_open_accessibility_button")
                                    ) {
                                        Text(tr("접근성 설정", "Accessibility"))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Anti-Bypass Options Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = tr("우회 차단", "Anti-Bypass"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        AntiBypassToggleRow(
                            title = tr("보안 DNS (DoH) 차단", "Block DNS-over-HTTPS (DoH)"),
                            checked = config.blockDohResolvers,
                            enabled = !isLockedByStrict,
                            testTag = "toggle_block_doh",
                            onCheckedChange = {
                                onUpdateWebsiteGuardConfig(config.copy(blockDohResolvers = it))
                            }
                        )
                        AntiBypassToggleRow(
                            title = tr("VPN · 프록시 · Tor 앱 차단", "Block VPN, Proxy & Tor apps"),
                            checked = config.blockBypassApps,
                            enabled = !isLockedByStrict,
                            testTag = "toggle_block_bypass_apps",
                            onCheckedChange = {
                                onUpdateWebsiteGuardConfig(config.copy(blockBypassApps = it))
                            }
                        )
                        AntiBypassToggleRow(
                            title = tr("브라우저 주소창 · 시크릿 탭 감지", "Browser URL bar & Incognito guard"),
                            checked = config.blockBrowserUrlBar,
                            enabled = !isLockedByStrict,
                            testTag = "toggle_block_browser_url",
                            onCheckedChange = {
                                onUpdateWebsiteGuardConfig(config.copy(blockBrowserUrlBar = it))
                            }
                        )
                    }
                }
            }

            // Add Website / Keyword Card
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
                        Text(
                            text = tr("사이트 · 키워드 추가", "Add Site or Keyword"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedType == WebsiteRuleType.DOMAIN,
                                onClick = { selectedType = WebsiteRuleType.DOMAIN },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(tr("도메인", "Domain")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_type_domain_chip")
                            )
                            FilterChip(
                                selected = selectedType == WebsiteRuleType.KEYWORD,
                                onClick = { selectedType = WebsiteRuleType.KEYWORD },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Tag,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(tr("키워드", "Keyword")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_type_keyword_chip")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(
                                        if (selectedType == WebsiteRuleType.DOMAIN) {
                                            "youtube.com"
                                        } else {
                                            "shorts, reels"
                                        }
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_pattern_input")
                            )
                            Button(
                                onClick = {
                                    if (inputText.isNotBlank()) {
                                        onAddWebsiteRule(inputText, selectedType)
                                        inputText = ""
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("website_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = tr("추가", "Add"),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("추가", "Add"))
                            }
                        }
                    }
                }
            }

            // Top 300 Curated Time-Sink Recommended Websites Card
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
                                    imageVector = Icons.Rounded.FormatListNumbered,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = tr("추천 차단 사이트 TOP 300", "Recommended Sites TOP 300"),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = tr(
                                            "${top300RegisteredCount}/300 등록됨",
                                            "${top300RegisteredCount}/300 added"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onAddTopWebsitesBatch(
                                        TopWebsitesCatalog.TOP_30_ESSENTIALS,
                                        "TOP 30"
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_add_top30_button")
                            ) {
                                Text(tr("TOP 30 추가", "Add TOP 30"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = {
                                    onAddTopWebsitesBatch(
                                        TopWebsitesCatalog.ALL_TOP_300,
                                        "TOP 300"
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_add_top300_all_button")
                            ) {
                                Text(tr("TOP 300 전체", "Add All 300"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        OutlinedButton(
                            onClick = { showTop300Sheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("website_browse_top300_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("TOP 300 직접 선택", "Browse TOP 300"), fontWeight = FontWeight.SemiBold)
                        }

                        Text(
                            text = tr("카테고리별 추가", "By Category"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(WebsiteCategory.entries, key = { it.name }) { category ->
                                val catItems = remember(category) {
                                    TopWebsitesCatalog.byCategory(category)
                                }
                                val addedInCat = remember(catItems, existingDomainSet) {
                                    catItems.count { it.domain.lowercase() in existingDomainSet }
                                }
                                FilterChip(
                                    selected = addedInCat == catItems.size && catItems.isNotEmpty(),
                                    onClick = {
                                        onAddTopWebsitesBatch(catItems, category.displayName)
                                    },
                                    label = {
                                        Text("${category.displayName} (${addedInCat}/${catItems.size})")
                                    },
                                    modifier = Modifier.testTag("website_cat_add_${category.name}")
                                )
                            }
                        }
                    }
                }
            }

            // Quick Preset Bundles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("빠른 차단 묶음", "Quick Bundles"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(WebsiteRuleEvaluator.PRESET_BUNDLES, key = { it.id }) { bundle ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier.width(210.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = bundle.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedButton(
                                        onClick = { onApplyPresetBundle(bundle) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("website_preset_${bundle.id}")
                                    ) {
                                        Text(tr("추가 (${bundle.entries.size})", "Add (${bundle.entries.size})"))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Configured Website Rules List Header + Search + Clear All
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("차단 목록 (${websites.size})", "Blocked Sites (${websites.size})"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isLockedByStrict) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = tr("잠금 중", "Locked"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (websites.isNotEmpty()) {
                            TextButton(
                                onClick = { showClearConfirmDialog = true },
                                modifier = Modifier.testTag("website_clear_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("전체 삭제", "Clear All"))
                            }
                        }
                    }

                    if (websites.size > 6) {
                        OutlinedTextField(
                            value = listSearchQuery,
                            onValueChange = { listSearchQuery = it },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                if (listSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { listSearchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = tr("검색어 지우기", "Clear")
                                        )
                                    }
                                }
                            },
                            placeholder = { Text(tr("등록된 사이트 검색", "Search blocked sites")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("website_registered_search_input")
                        )
                    }
                }
            }

            if (websites.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("등록된 웹사이트가 없습니다.", "No blocked websites yet."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else if (filteredWebsites.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("검색 결과가 없습니다.", "No matching sites."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredWebsites, key = { it.id }) { site ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (site.isEnabled && config.isEnabled) {
                                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (site.parsedRuleType == WebsiteRuleType.DOMAIN) {
                                        Icons.Rounded.Language
                                    } else {
                                        Icons.Rounded.Tag
                                    },
                                    contentDescription = null,
                                    tint = if (site.isEnabled && config.isEnabled) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = site.label.ifBlank { site.pattern },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (site.parsedRuleType == WebsiteRuleType.DOMAIN) {
                                        site.pattern
                                    } else {
                                        tr("키워드: ${site.pattern}", "Keyword: ${site.pattern}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Switch(
                                checked = site.isEnabled,
                                onCheckedChange = { onToggleWebsiteRule(site, it) },
                                modifier = Modifier.testTag("website_toggle_${site.id}")
                            )

                            IconButton(
                                onClick = { onDeleteWebsiteRule(site) },
                                modifier = Modifier.testTag("website_delete_${site.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = tr("삭제", "Delete"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showTop300Sheet) {
        TopWebsitesBrowserSheet(
            alreadyBlockedDomains = existingDomainSet,
            onDismiss = { showTop300Sheet = false },
            onConfirmAdd = { picked ->
                onAddTopWebsitesBatch(picked, "TOP 300")
                showTop300Sheet = false
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(tr("전체 삭제", "Clear All Sites")) },
            text = {
                Text(
                    tr(
                        "등록된 ${websites.size}개 사이트를 모두 삭제할까요?",
                        "Delete all ${websites.size} blocked websites?"
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAllWebsites()
                    },
                    modifier = Modifier.testTag("website_clear_all_confirm")
                ) {
                    Text(tr("삭제", "Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text(tr("취소", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun StatusPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (active) MintAccent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f)
            )
            .border(
                width = 1.dp,
                color = if (active) MintAccent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (active) MintAccent else Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AntiBypassToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
