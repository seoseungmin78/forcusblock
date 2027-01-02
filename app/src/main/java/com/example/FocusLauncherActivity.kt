package com.example

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.GlobalAllowlistEntity
import com.example.data.local.HomeBackgroundMode
import com.example.data.local.QuickBlockStateEntity
import com.example.data.repository.InstalledAppInfo
import com.example.service.FocusRuleEvaluator
import com.example.service.HomeWallpaperStorage
import com.example.ui.components.AppIconView
import com.example.ui.i18n.ProvideAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.FocusBlockTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MintAccent
import com.example.ui.theme.StrictAmberLight
import com.example.ui.theme.resolveDarkTheme
import com.example.ui.theme.resolveFocusHomeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LauncherFilter(val koLabel: String, val enLabel: String) {
    ALL("전체", "All"),
    ALLOWED("사용 가능", "Available"),
    BLOCKED("차단 중", "Blocked")
}

/**
 * Optional One UI-style Focus Home Launcher screen.
 * Displays all installed apps in a clean 5-column grid where actively blocked apps
 * visibly dim & desaturate with a lock badge (like Samsung Power Saving mode), while
 * allowed apps launch directly on tap.
 *
 * Can be opened anytime from inside FocusBlock OR optionally enabled as an Android
 * Default Home Launcher via the opt-in `.FocusHomeLauncherAlias` component.
 */
class FocusLauncherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as FocusBlockApp
        setContent {
            val prefs by app.repository.appPreferences.collectAsStateWithLifecycle(
                initialValue = AppPreferencesEntity()
            )
            val isDark = resolveDarkTheme(prefs.parsedThemeMode)
            ProvideAppLanguage(language = prefs.parsedLanguage) {
                FocusBlockTheme(
                    darkTheme = isDark,
                    colorTheme = prefs.resolvedColorTheme(isDark),
                    focusHomeTheme = prefs.parsedFocusHomeTheme
                ) {
                    FocusLauncherScreen(
                        preferences = prefs,
                        onOpenFocusSettings = {
                            val intent = Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            }
                            startActivity(intent)
                        },
                        onOpenHomeAppChooser = {
                            runCatching {
                                startActivity(
                                    Intent(Settings.ACTION_HOME_SETTINGS).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusLauncherScreen(
    preferences: AppPreferencesEntity,
    onOpenFocusSettings: () -> Unit,
    onOpenHomeAppChooser: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    var isSearchFocused by remember { mutableStateOf(false) }
    var wasImeVisible by remember { mutableStateOf(false) }
    val app = context.applicationContext as FocusBlockApp

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isSearchFocused) {
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = isImeVisible
    }

    BackHandler(enabled = isImeVisible || isSearchFocused) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val bgMode = preferences.parsedHomeBackgroundMode
    val themeStyle = resolveFocusHomeStyle(preferences)
    val wallpaperBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = bgMode,
        key2 = preferences.homeBackgroundImagePath
    ) {
        value = if (bgMode == HomeBackgroundMode.CUSTOM_IMAGE && preferences.homeBackgroundImagePath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                HomeWallpaperStorage.loadWallpaperBitmap(preferences.homeBackgroundImagePath)
            }
        } else {
            null
        }
    }

    val quickBlock by app.repository.quickBlockState.collectAsStateWithLifecycle(
        initialValue = QuickBlockStateEntity()
    )
    val profiles by app.repository.profiles.collectAsStateWithLifecycle(initialValue = emptyList())
    val globalAllowlist by app.repository.globalAllowlist.collectAsStateWithLifecycle(
        initialValue = GlobalAllowlistEntity()
    )

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(LauncherFilter.ALLOWED) }

    // Battery-friendly adaptive ticker: 1s only when countdown running, else 15s
    LaunchedEffect(quickBlock.isActive, quickBlock.endTimeMillis) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now
            delay(if (quickBlock.isCurrentlyRunning(now)) 1000L else 15_000L)
        }
    }

    // Load installed apps initially and whenever resuming back to the launcher
    LaunchedEffect(Unit) {
        isLoadingApps = true
        installedApps = app.appsProvider.loadLaunchableApps()
        isLoadingApps = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    installedApps = app.appsProvider.loadLaunchableApps()
                    isLoadingApps = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isQuickRunning = quickBlock.isCurrentlyRunning(nowMillis)
    val remainingMillis = if (isQuickRunning) (quickBlock.endTimeMillis - nowMillis).coerceAtLeast(0L) else 0L
    val activeProfiles = remember(profiles, nowMillis) {
        profiles.filter { FocusRuleEvaluator.isProfileCurrentlyActive(it, nowMillis) }
    }

    val blockedPackageSet = remember(installedApps, quickBlock, activeProfiles, globalAllowlist, isQuickRunning) {
        val allowed = globalAllowlist.allowedPackages
        installedApps
            .asSequence()
            .map { it.packageName }
            .filter { pkg ->
                if (pkg in allowed) return@filter false
                if (isQuickRunning && FocusRuleEvaluator.isPackageTargetedByQuickBlock(pkg, quickBlock)) {
                    return@filter true
                }
                activeProfiles.any { profile ->
                    FocusRuleEvaluator.isPackageTargetedByProfile(pkg, profile)
                }
            }
            .toSet()
    }

    val filteredApps = remember(installedApps, blockedPackageSet, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        installedApps.filter { item ->
            val isBlocked = item.packageName in blockedPackageSet
            val matchesFilter = when (selectedFilter) {
                LauncherFilter.ALL -> true
                LauncherFilter.ALLOWED -> !isBlocked
                LauncherFilter.BLOCKED -> isBlocked
            }
            val matchesQuery = q.isEmpty() ||
                item.appName.lowercase().contains(q) ||
                item.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val totalCount = installedApps.size
    val blockedCount = blockedPackageSet.size
    val allowedCount = (totalCount - blockedCount).coerceAtLeast(0)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(themeStyle.gradientColors))
        ) {
            if (wallpaperBitmap != null && bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
                val dimAlpha = preferences.homeBackgroundDimAlpha.coerceIn(0f, 0.75f)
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
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                // Top Bar: Status Pill + FocusBlock Settings + Default Home Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (blockedCount > 0) {
                            themeStyle.accent.copy(alpha = 0.18f)
                        } else {
                            themeStyle.chipSurface
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(
                                width = 1.dp,
                                color = if (blockedCount > 0) {
                                    themeStyle.accent.copy(alpha = 0.50f)
                                } else {
                                    themeStyle.cardBorder
                                },
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenFocusSettings)
                            .testTag("launcher_status_pill")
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
                                    .background(if (blockedCount > 0) themeStyle.accent else MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = when {
                                    isQuickRunning -> tr(
                                        "집중 중 · ${FocusRuleEvaluator.formatDurationHms(remainingMillis)}",
                                        "Focus · ${FocusRuleEvaluator.formatDurationHms(remainingMillis)}"
                                    )
                                    blockedCount > 0 -> tr(
                                        "차단 · ${blockedCount}개 잠김",
                                        "Blocked · $blockedCount"
                                    )
                                    else -> tr("포커스 홈", "Focus Home")
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = if (isQuickRunning) JetBrainsMonoFamily else MaterialTheme.typography.labelLarge.fontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = themeStyle.primaryText,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onOpenHomeAppChooser,
                            modifier = Modifier.testTag("launcher_home_chooser_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = tr("기본 홈 앱 변경", "Change default launcher"),
                                tint = themeStyle.primaryText
                            )
                        }
                        Surface(
                            color = themeStyle.chipSurface,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenFocusSettings)
                                .testTag("launcher_open_settings_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = tr("포커스블록 설정", "FocusBlock Settings"),
                                    tint = themeStyle.primaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tr("차단 설정", "Settings"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = themeStyle.primaryText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Filter Chips Row (All / Allowed / Blocked)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LauncherFilterPill(
                        label = "${tr(LauncherFilter.ALL.koLabel, LauncherFilter.ALL.enLabel)} $totalCount",
                        selected = selectedFilter == LauncherFilter.ALL,
                        accent = MaterialTheme.colorScheme.primary,
                        primaryText = themeStyle.primaryText,
                        secondaryText = themeStyle.secondaryText,
                        chipSurface = themeStyle.chipSurface,
                        cardBorder = themeStyle.cardBorder,
                        onClick = { selectedFilter = LauncherFilter.ALL },
                        testTag = "launcher_filter_all"
                    )
                    LauncherFilterPill(
                        label = "${tr(LauncherFilter.ALLOWED.koLabel, LauncherFilter.ALLOWED.enLabel)} $allowedCount",
                        selected = selectedFilter == LauncherFilter.ALLOWED,
                        accent = MintAccent,
                        primaryText = themeStyle.primaryText,
                        secondaryText = themeStyle.secondaryText,
                        chipSurface = themeStyle.chipSurface,
                        cardBorder = themeStyle.cardBorder,
                        onClick = { selectedFilter = LauncherFilter.ALLOWED },
                        testTag = "launcher_filter_allowed"
                    )
                    LauncherFilterPill(
                        label = "${tr(LauncherFilter.BLOCKED.koLabel, LauncherFilter.BLOCKED.enLabel)} $blockedCount",
                        selected = selectedFilter == LauncherFilter.BLOCKED,
                        accent = StrictAmberLight,
                        primaryText = themeStyle.primaryText,
                        secondaryText = themeStyle.secondaryText,
                        chipSurface = themeStyle.chipSurface,
                        cardBorder = themeStyle.cardBorder,
                        onClick = { selectedFilter = LauncherFilter.BLOCKED },
                        testTag = "launcher_filter_blocked"
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Main One UI-style 5-column App Grid
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val columns = when {
                        maxWidth >= 840.dp -> 8
                        maxWidth >= 600.dp -> 6
                        else -> 5
                    }

                    when {
                        isLoadingApps -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MintAccent)
                            }
                        }

                        filteredApps.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = themeStyle.secondaryText.copy(alpha = 0.65f),
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Text(
                                        text = if (selectedFilter == LauncherFilter.BLOCKED && blockedCount == 0) {
                                            tr("현재 차단 중인 앱이 없습니다", "No blocked apps")
                                        } else {
                                            tr("표시할 앱이 없습니다", "No apps found")
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = themeStyle.secondaryText
                                    )
                                }
                            }
                        }

                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("launcher_apps_grid"),
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 8.dp,
                                    bottom = 18.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(filteredApps, key = { it.packageName }) { appInfo ->
                                    val isBlocked = appInfo.packageName in blockedPackageSet
                                    LauncherAppTile(
                                        appInfo = appInfo,
                                        isBlocked = isBlocked,
                                        textColor = themeStyle.primaryText,
                                        appsProvider = app.appsProvider,
                                        onClick = {
                                            if (isBlocked) {
                                                scope.launch {
                                                    snackbarHostState.currentSnackbarData?.dismiss()
                                                    snackbarHostState.showSnackbar(
                                                        "'${appInfo.appName}' 차단 중"
                                                    )
                                                }
                                            } else {
                                                val launchIntent = context.packageManager
                                                    .getLaunchIntentForPackage(appInfo.packageName)
                                                if (launchIntent != null) {
                                                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    runCatching { context.startActivity(launchIntent) }
                                                } else {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            "'${appInfo.appName}' 실행 불가"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Floating One UI-Style Search Pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(themeStyle.searchBarSurface)
                            .border(
                                width = 1.dp,
                                color = themeStyle.cardBorder,
                                shape = RoundedCornerShape(999.dp)
                            )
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
                                    text = tr("검색", "Search"),
                                    color = themeStyle.secondaryText,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = themeStyle.primaryText,
                                    fontSize = 16.sp
                                ),
                                cursorBrush = SolidColor(themeStyle.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isSearchFocused = it.isFocused }
                                    .testTag("launcher_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("launcher_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("검색어 지우기", "Clear search"),
                                    tint = themeStyle.secondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else if (blockedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = StrictAmberLight,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${blockedCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StrictAmberLight,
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
private fun LauncherFilterPill(
    label: String,
    selected: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    chipSurface: Color,
    cardBorder: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.22f) else chipSurface,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.65f) else cardBorder,
                shape = RoundedCornerShape(999.dp)
            )
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primaryText else secondaryText,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun LauncherAppTile(
    appInfo: InstalledAppInfo,
    isBlocked: Boolean,
    textColor: Color,
    appsProvider: com.example.data.repository.InstalledAppsProvider,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("launcher_app_${appInfo.packageName}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppIconView(
            packageName = appInfo.packageName,
            appName = appInfo.appName,
            appsProvider = appsProvider,
            size = 54.dp,
            isBlocked = isBlocked
        )
        Text(
            text = appInfo.appName,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (isBlocked) {
                textColor.copy(alpha = 0.42f)
            } else {
                textColor.copy(alpha = 0.94f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
