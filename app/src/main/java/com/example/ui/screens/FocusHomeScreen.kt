package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.HomeBackgroundMode
import com.example.data.local.HomeFolderEntity
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider
import com.example.service.FocusRuleEvaluator
import com.example.service.HomeWallpaperStorage
import com.example.service.SmartAppCategorizer
import com.example.ui.components.AppIconView
import com.example.ui.components.AppPickerMode
import com.example.ui.components.AppPickerSheet
import com.example.ui.components.BlockedAppsFolderTileView
import com.example.ui.components.ExpandedBlockedAppsFolderDialog
import com.example.ui.i18n.localizedName
import com.example.ui.i18n.localizedShortName
import com.example.ui.i18n.tr
import com.example.ui.theme.FocusHomeThemeStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.resolveFocusHomeStyle
import com.example.ui.viewmodel.FocusUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val FOLDER_COLOR_SWATCHES = listOf(
    "#2558FF" to Color(0xFF2558FF),
    "#0D9488" to Color(0xFF0D9488),
    "#D97706" to Color(0xFFD97706),
    "#E11D48" to Color(0xFFE11D48),
    "#7C3AED" to Color(0xFF7C3AED),
    "#16A34A" to Color(0xFF16A34A),
    "#0284C7" to Color(0xFF0284C7),
    "#EC4899" to Color(0xFFEC4899),
    "#F97316" to Color(0xFFF97316),
    "#475569" to Color(0xFF475569)
)

private fun parseFolderTint(hex: String, fallback: Color): Color {
    return FOLDER_COLOR_SWATCHES.firstOrNull { it.first.equals(hex, ignoreCase = true) }?.second
        ?: runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

private sealed interface FocusHomeGridItem {
    val stableKey: String

    data class FolderTile(
        val folder: HomeFolderEntity,
        val usableApps: List<InstalledAppInfo>,
        val blockedCountInFolder: Int
    ) : FocusHomeGridItem {
        override val stableKey: String = "folder_${folder.id}"
    }

    data class BlockedAppsFolderTile(
        val blockedApps: List<InstalledAppInfo>
    ) : FocusHomeGridItem {
        override val stableKey: String = "blocked_apps_smart_folder"
    }

    data class AppTile(
        val app: InstalledAppInfo
    ) : FocusHomeGridItem {
        override val stableKey: String = "app_${app.packageName}"
    }
}

/**
 * In-App Focus Home tab:
 * - Shows ONLY currently usable (unblocked) apps so actively blocked distractions stay out of sight.
 * - Supports Android-style app folders with 2x2 mini-icon previews and a floating expanded folder modal.
 * - Supports customizable Focus Home themes independently from the main app theme.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusHomeScreen(
    uiState: FocusUiState,
    appsProvider: InstalledAppsProvider,
    onOpenHomeThemeSheet: () -> Unit,
    onOpenQuickBlockTab: () -> Unit,
    onSaveFolder: (HomeFolderEntity) -> Unit,
    onDeleteFolder: (HomeFolderEntity) -> Unit,
    onAutoOrganizeFolders: (Boolean) -> Unit = {},
    onToggleAutoCategorizeNewApps: (Boolean) -> Unit = {},
    onActivateEmergencyPass: (String, String, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible

    val prefs = uiState.appPreferences
    val homeTheme = prefs.parsedFocusHomeTheme
    val bgMode = prefs.parsedHomeBackgroundMode
    val themeStyle = resolveFocusHomeStyle(prefs)
    val wallpaperBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = bgMode,
        key2 = prefs.homeBackgroundImagePath
    ) {
        value = if (bgMode == HomeBackgroundMode.CUSTOM_IMAGE && prefs.homeBackgroundImagePath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                HomeWallpaperStorage.loadWallpaperBitmap(prefs.homeBackgroundImagePath)
            }
        } else {
            null
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var wasImeVisible by remember { mutableStateOf(false) }

    var openedFolderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isBlockedFolderOpen by rememberSaveable { mutableStateOf(false) }
    var editingFolderMeta by remember { mutableStateOf<HomeFolderEntity?>(null) }
    var isCreatingNewFolder by remember { mutableStateOf(false) }
    var pickingAppsForFolder by remember { mutableStateOf<HomeFolderEntity?>(null) }
    var pendingNewFolderName by remember { mutableStateOf("") }
    var pendingNewFolderColor by remember { mutableStateOf("#2558FF") }
    var isPickingAppsForNewFolder by remember { mutableStateOf(false) }
    var showAutoFolderPreview by remember { mutableStateOf(false) }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isSearchFocused) {
            focusManager.clearFocus()
        }
        wasImeVisible = isImeVisible
    }

    // Back dismisses IME first if search keyboard is open
    BackHandler(enabled = isImeVisible || isSearchFocused) {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }

    // Split installed apps into currently usable (unblocked) and currently blocked lists
    val (usableApps, blockedApps) = remember(
        uiState.installedApps,
        uiState.quickBlock,
        uiState.profiles,
        uiState.globalAllowlist,
        uiState.emergencyPass,
        uiState.nowMillis
    ) {
        val usable = mutableListOf<InstalledAppInfo>()
        val blocked = mutableListOf<InstalledAppInfo>()
        for (app in uiState.installedApps) {
            if (uiState.isPackageCurrentlyBlocked(app.packageName)) {
                blocked.add(app)
            } else {
                usable.add(app)
            }
        }
        usable to blocked
    }
    val blockedAppsCount = blockedApps.size

    val incrementalSuggestedFolders = remember(uiState.installedApps, uiState.homeFolders) {
        SmartAppCategorizer.suggestFolders(
            apps = uiState.installedApps,
            existingFolders = uiState.homeFolders,
            includeAllApps = false
        )
    }
    val fullSuggestedFolders = remember(uiState.installedApps) {
        SmartAppCategorizer.suggestFolders(
            apps = uiState.installedApps,
            existingFolders = emptyList(),
            includeAllApps = true
        )
    }

    val usableByPkg = remember(usableApps) {
        usableApps.associateBy { it.packageName }
    }

    val folderizedPackages = remember(uiState.homeFolders) {
        uiState.homeFolders.flatMap { it.packageList }.toSet()
    }

    val gridItems: List<FocusHomeGridItem> = remember(
        uiState.homeFolders,
        usableApps,
        blockedApps,
        usableByPkg,
        installedByPkg,
        folderizedPackages,
        searchQuery
    ) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            usableApps
                .filter {
                    it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
                .map { FocusHomeGridItem.AppTile(it) }
        } else {
            val result = mutableListOf<FocusHomeGridItem>()
            for (folder in uiState.homeFolders) {
                val pkgs = folder.packageList
                val usableInFolder = pkgs.mapNotNull { usableByPkg[it] }
                val installedInFolderCount = pkgs.count { it in installedByPkg }
                val blockedInFolder = (installedInFolderCount - usableInFolder.size).coerceAtLeast(0)
                result.add(
                    FocusHomeGridItem.FolderTile(
                        folder = folder,
                        usableApps = usableInFolder,
                        blockedCountInFolder = blockedInFolder
                    )
                )
            }
            if (blockedApps.isNotEmpty()) {
                result.add(FocusHomeGridItem.BlockedAppsFolderTile(blockedApps = blockedApps))
            }
            for (app in usableApps) {
                if (app.packageName !in folderizedPackages) {
                    result.add(FocusHomeGridItem.AppTile(app))
                }
            }
            result
        }
    }

    val launchApp: (InstalledAppInfo) -> Unit = { appInfo ->
        val launchIntent = context.packageManager.getLaunchIntentForPackage(appInfo.packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launchIntent) }
        }
    }

    val openedFolder = remember(openedFolderId, uiState.homeFolders) {
        openedFolderId?.let { id -> uiState.homeFolders.firstOrNull { it.id == id } }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(themeStyle.gradientColors)),
        contentAlignment = Alignment.TopCenter
    ) {
        if (wallpaperBitmap != null && bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
            val dimAlpha = prefs.homeBackgroundDimAlpha.coerceIn(0f, 0.75f)
            Image(
                bitmap = wallpaperBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (dimAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimAlpha))
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            // Top Bar: Status Pill + New Folder + Home Theme Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = themeStyle.chipSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .minimumInteractiveComponentSize()
                        .border(1.dp, themeStyle.cardBorder, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenQuickBlockTab)
                        .testTag("focus_home_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(themeStyle.accent)
                        )
                        Text(
                            text = when {
                                uiState.isQuickBlockRunning ->
                                    "${tr("집중 중", "Focusing")} · ${FocusRuleEvaluator.formatDurationHms(uiState.quickBlockRemainingMillis)}"
                                blockedAppsCount > 0 ->
                                    tr("차단 숨김 ${blockedAppsCount}개", "$blockedAppsCount hidden")
                                bgMode == HomeBackgroundMode.CUSTOM_IMAGE && wallpaperBitmap != null ->
                                    tr("포커스 홈 · 배경사진", "Focus Home · Photo")
                                bgMode == HomeBackgroundMode.PRESET_COLOR && prefs.customHomeColorHex.isNotBlank() ->
                                    tr("포커스 홈 · 색상", "Focus Home · Color")
                                bgMode == HomeBackgroundMode.PRESET_COLOR ->
                                    "${tr("포커스 홈", "Focus Home")} · ${homeTheme.localizedName()}"
                                else ->
                                    "${tr("포커스 홈", "Focus Home")} · ${prefs.resolvedColorTheme(themeStyle.isDark).localizedShortName()}"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = if (uiState.isQuickBlockRunning) JetBrainsMonoFamily else MaterialTheme.typography.labelLarge.fontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = themeStyle.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { showAutoFolderPreview = true },
                        modifier = Modifier.testTag("focus_home_auto_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = tr("자동 폴더 정리", "Auto Organize Folders"),
                            tint = themeStyle.accent
                        )
                    }
                    IconButton(
                        onClick = {
                            pendingNewFolderName = ""
                            pendingNewFolderColor = "#2558FF"
                            isCreatingNewFolder = true
                        },
                        modifier = Modifier.testTag("focus_home_new_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = tr("새 폴더", "New Folder"),
                            tint = themeStyle.primaryText
                        )
                    }
                    IconButton(
                        onClick = onOpenHomeThemeSheet,
                        modifier = Modifier.testTag("focus_home_theme_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = tr("배경 · 테마 · 언어", "Wallpaper · Theme · Language"),
                            tint = themeStyle.primaryText
                        )
                    }
                }
            }

            // Summary strip: Usable count & Folder count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(
                        "사용 가능 ${usableApps.size}개" + if (uiState.homeFolders.isNotEmpty()) " · 폴더 ${uiState.homeFolders.size}개" else "",
                        "${usableApps.size} apps" + if (uiState.homeFolders.isNotEmpty()) " · ${uiState.homeFolders.size} folders" else ""
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = themeStyle.secondaryText
                )
                if (blockedAppsCount > 0) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { isBlockedFolderOpen = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("focus_home_blocked_summary_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = themeStyle.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = tr("차단 ${blockedAppsCount}개", "$blockedAppsCount blocked"),
                            style = MaterialTheme.typography.labelSmall,
                            color = themeStyle.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (uiState.homeFolders.isEmpty() && fullSuggestedFolders.isNotEmpty() && searchQuery.isBlank()) {
                Surface(
                    color = themeStyle.chipSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(1.dp, themeStyle.cardBorder, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showAutoFolderPreview = true }
                        .testTag("focus_home_auto_folder_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = themeStyle.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr(
                                "분야별 자동 정리 (${fullSuggestedFolders.size}개 폴더)",
                                "Auto-Organize (${fullSuggestedFolders.size} folders)"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = themeStyle.primaryText,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main Android-style Folder + Usable App Grid
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val columns = when {
                    maxWidth >= 840.dp -> 7
                    maxWidth >= 600.dp -> 6
                    else -> 4
                }

                when {
                    uiState.isLoadingApps -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = themeStyle.accent)
                        }
                    }

                    gridItems.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = themeStyle.secondaryText.copy(alpha = 0.65f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        tr("검색 결과가 없습니다", "No matching apps")
                                    } else {
                                        tr("사용 가능한 앱이 없습니다", "No available apps")
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = themeStyle.primaryText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("focus_home_grid"),
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 4.dp,
                                bottom = 14.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(gridItems, key = { it.stableKey }) { item ->
                                when (item) {
                                    is FocusHomeGridItem.FolderTile -> {
                                        AndroidStyleFolderTile(
                                            folder = item.folder,
                                            usableApps = item.usableApps,
                                            blockedCount = item.blockedCountInFolder,
                                            themeStyle = themeStyle,
                                            appsProvider = appsProvider,
                                            onClick = { openedFolderId = item.folder.id }
                                        )
                                    }

                                    is FocusHomeGridItem.BlockedAppsFolderTile -> {
                                        BlockedAppsFolderTileView(
                                            blockedApps = item.blockedApps,
                                            themeStyle = themeStyle,
                                            appsProvider = appsProvider,
                                            onClick = { isBlockedFolderOpen = true }
                                        )
                                    }

                                    is FocusHomeGridItem.AppTile -> {
                                        FocusHomeAppTile(
                                            appInfo = item.app,
                                            themeStyle = themeStyle,
                                            appsProvider = appsProvider,
                                            onClick = { launchApp(item.app) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Floating Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(themeStyle.searchBarSurface)
                        .border(1.dp, themeStyle.cardBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = themeStyle.secondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = tr("앱 검색…", "Search apps…"),
                                color = themeStyle.secondaryText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = themeStyle.primaryText,
                                fontSize = 15.sp
                            ),
                            cursorBrush = SolidColor(themeStyle.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isSearchFocused = it.isFocused }
                                .testTag("focus_home_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("focus_home_search_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = tr("지우기", "Clear"),
                                tint = themeStyle.secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Expanded Android-style Floating Folder Overlay
    if (openedFolder != null) {
        val usableInFolder = remember(openedFolder, usableByPkg) {
            openedFolder.packageList.mapNotNull { usableByPkg[it] }
        }
        val blockedInFolder = remember(openedFolder, installedByPkg, usableInFolder) {
            (openedFolder.packageList.count { it in installedByPkg } - usableInFolder.size).coerceAtLeast(0)
        }
        ExpandedFolderDialog(
            folder = openedFolder,
            usableApps = usableInFolder,
            blockedCount = blockedInFolder,
            themeStyle = themeStyle,
            appsProvider = appsProvider,
            onLaunchApp = { appInfo ->
                openedFolderId = null
                launchApp(appInfo)
            },
            onEditApps = {
                pickingAppsForFolder = openedFolder
            },
            onRenameFolder = {
                editingFolderMeta = openedFolder
            },
            onDeleteFolder = {
                openedFolderId = null
                onDeleteFolder(openedFolder)
            },
            onDismiss = { openedFolderId = null }
        )
    }

    // Expanded Blocked Apps Collection Folder Overlay
    if (isBlockedFolderOpen) {
        ExpandedBlockedAppsFolderDialog(
            blockedApps = blockedApps,
            uiState = uiState,
            themeStyle = themeStyle,
            appsProvider = appsProvider,
            onActivateEmergencyPass = onActivateEmergencyPass,
            onOpenQuickBlockTab = onOpenQuickBlockTab,
            onDismiss = { isBlockedFolderOpen = false }
        )
    }

    // Smart Auto-Folder Preview Dialog (100% coverage: Play Store + System Apps)
    if (showAutoFolderPreview) {
        var replaceExistingFolders by remember(uiState.homeFolders.isEmpty()) {
            mutableStateOf(true)
        }
        val effectiveReplace = uiState.homeFolders.isEmpty() || replaceExistingFolders
        val previewFolders = if (effectiveReplace) fullSuggestedFolders else incrementalSuggestedFolders
        val totalPreviewApps = previewFolders.sumOf { it.apps.size }
        val unassignedCount = incrementalSuggestedFolders.sumOf { it.apps.size }

        AlertDialog(
            onDismissRequest = { showAutoFolderPreview = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(tr("분야별 자동 분류", "Auto-Organize Apps")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = tr("새 앱 자동 분류", "Auto-sort new apps"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = uiState.appPreferences.autoCategorizeNewApps,
                                onCheckedChange = onToggleAutoCategorizeNewApps,
                                modifier = Modifier.testTag("focus_home_auto_categorize_new_switch")
                            )
                        }
                    }

                    if (uiState.homeFolders.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (replaceExistingFolders) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { replaceExistingFolders = true }
                                    .testTag("focus_home_auto_mode_replace")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "전체 새로 분류",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (replaceExistingFolders) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Text(
                                        text = "${uiState.installedApps.size}개 전체",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (replaceExistingFolders) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        }
                                    )
                                }
                            }
                            Surface(
                                color = if (!replaceExistingFolders) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { replaceExistingFolders = false }
                                    .testTag("focus_home_auto_mode_append")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "미분류만 추가",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!replaceExistingFolders) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Text(
                                        text = "${unassignedCount}개 추가",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!replaceExistingFolders) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (previewFolders.isEmpty()) {
                        Text(
                            text = "현재 미분류된 앱이 없습니다. '전체 새로 분류'를 선택하면 기존 폴더를 포함해 전체 앱을 다시 분류할 수 있습니다.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            text = if (effectiveReplace && uiState.homeFolders.isNotEmpty()) {
                                "기존 폴더를 새로 구성해 총 ${totalPreviewApps}개 앱을 ${previewFolders.size}개 폴더로 정리합니다."
                            } else {
                                "총 ${totalPreviewApps}개 앱을 ${previewFolders.size}개 분야별 폴더로 정리합니다."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            previewFolders.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(
                                                parseFolderTint(
                                                    folder.colorHex,
                                                    MaterialTheme.colorScheme.primary
                                                )
                                            )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${folder.name} (${folder.apps.size}개)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = folder.apps.take(4).joinToString(", ") { it.appName } +
                                                if (folder.apps.size > 4) " 외 ${folder.apps.size - 4}개" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (previewFolders.isNotEmpty()) {
                    Button(
                        onClick = {
                            showAutoFolderPreview = false
                            onAutoOrganizeFolders(effectiveReplace)
                        },
                        modifier = Modifier.testTag("focus_home_auto_folder_confirm")
                    ) {
                        Text(if (effectiveReplace) "전체 자동 분류 적용" else "미분류 앱 추가")
                    }
                } else {
                    TextButton(onClick = { showAutoFolderPreview = false }) {
                        Text("확인")
                    }
                }
            },
            dismissButton = {
                if (previewFolders.isNotEmpty()) {
                    TextButton(onClick = { showAutoFolderPreview = false }) {
                        Text("취소")
                    }
                }
            }
        )
    }

    // Create New Folder Metadata Dialog
    if (isCreatingNewFolder) {
        FolderMetaDialog(
            title = "새 앱 폴더 만들기",
            initialName = pendingNewFolderName,
            initialColorHex = pendingNewFolderColor,
            confirmLabel = "앱 선택하기",
            onDismiss = { isCreatingNewFolder = false },
            onConfirm = { name, colorHex ->
                pendingNewFolderName = name
                pendingNewFolderColor = colorHex
                isCreatingNewFolder = false
                isPickingAppsForNewFolder = true
            }
        )
    }

    // Rename / Recolor Existing Folder Dialog
    val folderToRename = editingFolderMeta
    if (folderToRename != null) {
        FolderMetaDialog(
            title = "폴더 이름 · 색상 변경",
            initialName = folderToRename.name,
            initialColorHex = folderToRename.colorHex,
            confirmLabel = "저장",
            onDismiss = { editingFolderMeta = null },
            onConfirm = { newName, newColorHex ->
                onSaveFolder(folderToRename.copy(name = newName, colorHex = newColorHex))
                editingFolderMeta = null
            }
        )
    }

    // App Picker for New Folder
    if (isPickingAppsForNewFolder) {
        AppPickerSheet(
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            initialSelection = emptySet(),
            appsProvider = appsProvider,
            mode = AppPickerMode.FOLDER_APPS,
            onDismiss = { isPickingAppsForNewFolder = false },
            onConfirm = { selectedPkgs ->
                onSaveFolder(
                    HomeFolderEntity(
                        name = pendingNewFolderName,
                        packageNamesCsv = selectedPkgs.sorted().joinToString(","),
                        colorHex = pendingNewFolderColor
                    )
                )
                isPickingAppsForNewFolder = false
            }
        )
    }

    // App Picker for Editing Existing Folder's Apps
    val folderEditingApps = pickingAppsForFolder
    if (folderEditingApps != null) {
        AppPickerSheet(
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            initialSelection = folderEditingApps.packageSet,
            appsProvider = appsProvider,
            mode = AppPickerMode.FOLDER_APPS,
            onDismiss = { pickingAppsForFolder = null },
            onConfirm = { selectedPkgs ->
                onSaveFolder(
                    folderEditingApps.copy(
                        packageNamesCsv = selectedPkgs.sorted().joinToString(",")
                    )
                )
                pickingAppsForFolder = null
            }
        )
    }
}

@Composable
private fun AndroidStyleFolderTile(
    folder: HomeFolderEntity,
    usableApps: List<InstalledAppInfo>,
    blockedCount: Int,
    themeStyle: FocusHomeThemeStyle,
    appsProvider: InstalledAppsProvider,
    onClick: () -> Unit
) {
    val folderTint = parseFolderTint(folder.colorHex, themeStyle.accent)
    val previewApps = remember(usableApps) { usableApps.take(4) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("focus_home_folder_${folder.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Android One UI / Pixel style 2x2 translucent folder container
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(folderTint.copy(alpha = if (themeStyle.isDark) 0.22f else 0.14f))
                .background(themeStyle.folderSurface)
                .border(
                    width = 1.25.dp,
                    color = folderTint.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (previewApps.isEmpty()) {
                Icon(
                    imageVector = if (blockedCount > 0) Icons.Rounded.Lock else Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = folderTint,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        MiniFolderAppSlot(previewApps.getOrNull(0), appsProvider)
                        MiniFolderAppSlot(previewApps.getOrNull(1), appsProvider)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        MiniFolderAppSlot(previewApps.getOrNull(2), appsProvider)
                        MiniFolderAppSlot(previewApps.getOrNull(3), appsProvider)
                    }
                }
            }
        }

        Text(
            text = folder.name,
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
private fun MiniFolderAppSlot(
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
            isBlocked = false
        )
    }
}

@Composable
private fun FocusHomeAppTile(
    appInfo: InstalledAppInfo,
    themeStyle: FocusHomeThemeStyle,
    appsProvider: InstalledAppsProvider,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("focus_home_app_${appInfo.packageName}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppIconView(
            packageName = appInfo.packageName,
            appName = appInfo.appName,
            appsProvider = appsProvider,
            size = 54.dp,
            isBlocked = false
        )
        Text(
            text = appInfo.appName,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = themeStyle.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ExpandedFolderDialog(
    folder: HomeFolderEntity,
    usableApps: List<InstalledAppInfo>,
    blockedCount: Int,
    themeStyle: FocusHomeThemeStyle,
    appsProvider: InstalledAppsProvider,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onEditApps: () -> Unit,
    onRenameFolder: () -> Unit,
    onDeleteFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    val folderTint = parseFolderTint(folder.colorHex, themeStyle.accent)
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
                .border(1.25.dp, folderTint.copy(alpha = 0.48f), RoundedCornerShape(28.dp))
                .testTag("expanded_folder_dialog")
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = themeStyle.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "사용 가능 ${usableApps.size}개" +
                                if (blockedCount > 0) " · 차단 숨김 ${blockedCount}개" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = themeStyle.secondaryText
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRenameFolder,
                            modifier = Modifier.testTag("folder_rename_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "폴더 이름 변경",
                                tint = themeStyle.primaryText
                            )
                        }
                        IconButton(
                            onClick = onDeleteFolder,
                            modifier = Modifier.testTag("folder_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "폴더 해제",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("folder_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "폴더 닫기",
                                tint = themeStyle.secondaryText
                            )
                        }
                    }
                }

                if (usableApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (blockedCount > 0) {
                                "이 폴더의 앱 ${blockedCount}개가 현재 차단 중입니다"
                            } else {
                                "폴더에 담긴 앱이 없습니다.\n아래 '앱 추가·편집'을 눌러 앱을 담아보세요."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = themeStyle.secondaryText,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(usableApps, key = { it.packageName }) { appInfo ->
                            FocusHomeAppTile(
                                appInfo = appInfo,
                                themeStyle = themeStyle,
                                appsProvider = appsProvider,
                                onClick = { onLaunchApp(appInfo) }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onEditApps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("folder_edit_apps_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("앱 추가 · 편집")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderMetaDialog(
    title: String,
    initialName: String,
    initialColorHex: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedHex by remember(initialColorHex) { mutableStateOf(initialColorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = false),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null
            )
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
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

            BackHandler {
                if (isImeVisible || isNameFocused) {
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                } else {
                    onDismiss()
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("폴더 이름") },
                    placeholder = { Text("예: 업무, 금융, 메신저") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isNameFocused = it.isFocused }
                        .testTag("folder_name_input")
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "폴더 색상",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FOLDER_COLOR_SWATCHES.forEach { (hex, color) ->
                            val selected = selectedHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            Color.Transparent
                                        },
                                        shape = CircleShape
                                    )
                                    .clickable { selectedHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "색상 선택됨",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), selectedHex) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("folder_meta_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}
