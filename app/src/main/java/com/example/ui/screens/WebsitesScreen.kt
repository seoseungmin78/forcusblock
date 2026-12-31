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
import androidx.compose.material.icons.rounded.GppGood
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
import androidx.compose.material3.ButtonDefaults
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
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.MintAccent
import com.example.ui.theme.LocalFocusChromePalette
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
                                contentDescription = "뒤로 가기"
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "웹사이트 · 우회 차단",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "로컬 DNS 방화벽과 브라우저 감시로 모든 브라우저·시크릿 탭·우회 접속을 막습니다",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                                            "로컬 DNS 웹 방화벽 작동 중"
                                        } else if (config.isEnabled) {
                                            "웹 차단 대기 중 (VPN 허용 필요)"
                                        } else {
                                            "웹사이트 차단 꺼짐"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "활성 웹 규칙 ${enabledCount}개 · 외부 서버 전송 없음(기기 내 처리)",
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
                                    "주소창 감시 ON"
                                } else {
                                    "주소창 감시 대기"
                                },
                                active = uiState.permissionStatus.accessibilityServiceConnected,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!uiState.lastBlockedDomain.isNullOrBlank()) {
                            Text(
                                text = "최근 차단된 도메인: ${uiState.lastBlockedDomain}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintAccent
                            )
                        }

                        if (!config.isEnabled) {
                            Button(
                                onClick = { onToggleWebsiteGuard(true) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MintAccent,
                                    contentColor = Color(0xFF061533)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("website_guard_enable_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GppGood,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "웹사이트 차단 · 우회 방지 켜기",
                                    fontWeight = FontWeight.Bold
                                )
                            }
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
                                    text = "비공개 DNS(Private DNS) 우회 주의",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = "휴대폰의 '프라이빗 DNS'가 켜져 있으면 로컬 DNS 방화벽을 우회할 수 있습니다. 프라이빗 DNS를 끄거나 접근성 주소창 감시를 함께 켜 두세요.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onOpenNetworkSettings,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("website_open_network_settings_button")
                                ) {
                                    Text("네트워크 설정 열기")
                                }
                                if (!uiState.permissionStatus.accessibilityServiceConnected) {
                                    OutlinedButton(
                                        onClick = onOpenAccessibilitySettings,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("website_open_accessibility_button")
                                    ) {
                                        Text("접근성 감시 켜기")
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                text = "우회 접속 차단 설정",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        AntiBypassToggleRow(
                            title = "보안 DNS (DoH) 우회 차단",
                            subtitle = "크롬·삼성 인터넷의 외부 보안 DNS(dns.google, cloudflare-dns 등) 우회를 막습니다",
                            checked = config.blockDohResolvers,
                            enabled = !isLockedByStrict,
                            testTag = "toggle_block_doh",
                            onCheckedChange = {
                                onUpdateWebsiteGuardConfig(config.copy(blockDohResolvers = it))
                            }
                        )
                        AntiBypassToggleRow(
                            title = "우회 VPN · 프록시 · Tor 앱 차단",
                            subtitle = "1.1.1.1, ProtonVPN, NordVPN, Tor, Opera Mini 등 우회 앱 실행을 차단합니다",
                            checked = config.blockBypassApps,
                            enabled = !isLockedByStrict,
                            testTag = "toggle_block_bypass_apps",
                            onCheckedChange = {
                                onUpdateWebsiteGuardConfig(config.copy(blockBypassApps = it))
                            }
                        )
                        AntiBypassToggleRow(
                            title = "브라우저 주소창 · 시크릿 탭 감지",
                            subtitle = "접근성으로 크롬·삼성 인터넷·웨일·파이어폭스 주소창과 키워드를 실시간 차단합니다",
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
                            text = "차단할 웹사이트 / 키워드 추가",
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
                                label = { Text("도메인 (하위 주소 포함)") },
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
                                label = { Text("키워드 포함 차단") },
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
                                            "예: youtube.com, instagram.com"
                                        } else {
                                            "예: shorts, webtoon, reels"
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
                                    contentDescription = "추가",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("추가")
                            }
                        }

                        Text(
                            text = if (selectedType == WebsiteRuleType.DOMAIN) {
                                "도메인을 추가하면 모바일(m.*), 서브도메인, 단축 주소(youtu.be 등)까지 함께 차단됩니다."
                            } else {
                                "키워드가 포함된 도메인이나 브라우저 주소(예: /shorts) 접속을 자동으로 막습니다."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                                        text = "기본 차단 추천 사이트 TOP 300",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "국내·글로벌 시간 낭비 인기 사이트 300선 (${top300RegisteredCount}/300 등록됨)",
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
                                        "핵심 추천 TOP 30"
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_add_top30_button")
                            ) {
                                Text("TOP 30 핵심 추가", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = {
                                    onAddTopWebsitesBatch(
                                        TopWebsitesCatalog.ALL_TOP_300,
                                        "추천 사이트 TOP 300 전체"
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("website_add_top300_all_button")
                            ) {
                                Text("TOP 300 전체 추가", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            Text("TOP 300 순위표 보면서 골라 담기", fontWeight = FontWeight.SemiBold)
                        }

                        Text(
                            text = "카테고리별 원터치 추가",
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
                        text = "상황별 빠른 차단 묶음",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(WebsiteRuleEvaluator.PRESET_BUNDLES, key = { it.id }) { bundle ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier.width(230.dp)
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
                                    Text(
                                        text = bundle.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    OutlinedButton(
                                        onClick = { onApplyPresetBundle(bundle) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("website_preset_${bundle.id}")
                                    ) {
                                        Text("묶음 추가 (${bundle.entries.size}개)")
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
                            text = "등록된 차단 웹사이트 (${websites.size})",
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
                                    text = "엄격 잠금 중",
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
                                Text("전체 삭제")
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
                                            contentDescription = "검색어 지우기"
                                        )
                                    }
                                }
                            },
                            placeholder = { Text("등록된 ${websites.size}개 사이트 중 검색") },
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
                            text = "아직 등록된 웹사이트가 없습니다. 위에서 TOP 30 / TOP 300 추천 목록을 추가하거나 도메인을 직접 입력해 보세요.",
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
                            text = "'$listSearchQuery'와 일치하는 등록 사이트가 없습니다.",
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
                                        "${site.pattern} · 하위 도메인 포함"
                                    } else {
                                        "키워드: ${site.pattern}"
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
                                    contentDescription = "삭제",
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
                onAddTopWebsitesBatch(picked, "TOP 300 선택 사이트")
                showTop300Sheet = false
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("등록된 웹사이트 전체 삭제") },
            text = {
                Text("등록된 ${websites.size}개의 차단 웹사이트 규칙을 모두 삭제할까요? 추천 TOP 300에서 언제든 다시 추가할 수 있습니다.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAllWebsites()
                    },
                    modifier = Modifier.testTag("website_clear_all_confirm")
                ) {
                    Text("모두 삭제")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("취소")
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
    subtitle: String,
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
