package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.InstalledAppInfo
import com.example.data.repository.InstalledAppsProvider

enum class AppPickerMode {
    BLOCKLIST,
    ALLOWLIST,
    GLOBAL_EXCEPTIONS,
    FOLDER_APPS,
    EMERGENCY_PASS_APPS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppPickerSheet(
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    initialSelection: Set<String>,
    appsProvider: InstalledAppsProvider,
    mode: AppPickerMode = AppPickerMode.BLOCKLIST,
    globalAllowedPackages: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selected by remember(initialSelection) { mutableStateOf(initialSelection) }
    var searchQuery by remember { mutableStateOf("") }
    var showSystemApps by remember(mode) {
        mutableStateOf(mode == AppPickerMode.GLOBAL_EXCEPTIONS)
    }
    var showSelectedOnly by remember { mutableStateOf(false) }

    // Freeze the initial-selection sort anchor while the user toggles items so unchecking an app
    // at the top NEVER teleports the row down or causes LazyColumn to jump away from the top.
    val sortAnchorSelection = remember(initialSelection, showSelectedOnly) {
        if (showSelectedOnly) selected else initialSelection
    }
    val listState = rememberLazyListState()

    val isAllowStyle = mode == AppPickerMode.ALLOWLIST || mode == AppPickerMode.GLOBAL_EXCEPTIONS
    val accentColor = if (isAllowStyle) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    val titleRes = when (mode) {
        AppPickerMode.BLOCKLIST -> R.string.app_picker_title
        AppPickerMode.ALLOWLIST -> R.string.app_picker_allowlist_title
        AppPickerMode.GLOBAL_EXCEPTIONS -> R.string.app_picker_global_title
        AppPickerMode.FOLDER_APPS -> R.string.app_picker_folder_title
        AppPickerMode.EMERGENCY_PASS_APPS -> R.string.app_picker_emergency_title
    }
    val subtitleRes = when (mode) {
        AppPickerMode.BLOCKLIST -> R.string.app_picker_blocklist_subtitle
        AppPickerMode.ALLOWLIST -> R.string.app_picker_allowlist_subtitle
        AppPickerMode.GLOBAL_EXCEPTIONS -> R.string.app_picker_global_subtitle
        AppPickerMode.FOLDER_APPS -> R.string.app_picker_folder_subtitle
        AppPickerMode.EMERGENCY_PASS_APPS -> R.string.app_picker_emergency_subtitle
    }

    // Notice `selected` is deliberately NOT a sort key here — toggling keeps exact row positions!
    val filteredApps = remember(installedApps, searchQuery, showSystemApps, showSelectedOnly, sortAnchorSelection) {
        val q = searchQuery.trim().lowercase()
        installedApps.filter { app ->
            val inAnchor = app.packageName in sortAnchorSelection
            val passesTab = if (showSelectedOnly) {
                inAnchor
            } else {
                showSystemApps || !app.isSystemApp || inAnchor
            }
            passesTab && (
                q.isEmpty() ||
                    app.appName.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
                )
        }.sortedWith(
            compareByDescending<InstalledAppInfo> { it.packageName in sortAnchorSelection }
                .thenBy { it.appName.lowercase() }
        )
    }

    LaunchedEffect(searchQuery, showSystemApps, showSelectedOnly) {
        listState.scrollToItem(0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val isImeVisible = WindowInsets.isImeVisible
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        var isSearchFocused by remember { mutableStateOf(false) }
        var wasImeVisible by remember { mutableStateOf(false) }

        // If the user dismisses the keyboard via system keyboard-down arrow, clear focus too
        // so the next Back press immediately closes the sheet cleanly.
        LaunchedEffect(isImeVisible) {
            if (wasImeVisible && !isImeVisible && isSearchFocused) {
                focusManager.clearFocus(force = true)
            }
            wasImeVisible = isImeVisible
        }

        // Pressing Back while the keyboard is open or search box is focused ONLY hides the
        // keyboard and keeps the App Picker open. Pressing Back again closes the picker.
        BackHandler(enabled = true) {
            if (isImeVisible || isSearchFocused) {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
            } else {
                onDismiss()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(subtitleRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${selected.size}개 앱 선택됨",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
                if (selected.isNotEmpty()) {
                    TextButton(
                        onClick = { selected = emptySet() },
                        modifier = Modifier.testTag("app_picker_clear_button")
                    ) {
                        Text(stringResource(R.string.app_picker_clear))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.app_picker_search_hint)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(imageVector = Icons.Rounded.Close, contentDescription = "검색어 지우기")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isSearchFocused = it.isFocused }
                    .testTag("app_picker_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = !showSelectedOnly && !showSystemApps,
                        onClick = {
                            showSelectedOnly = false
                            showSystemApps = false
                        },
                        label = { Text("설치된 앱") },
                        modifier = Modifier.testTag("app_picker_filter_installed")
                    )
                }
                item {
                    FilterChip(
                        selected = showSelectedOnly,
                        onClick = { showSelectedOnly = !showSelectedOnly },
                        label = { Text("선택됨 (${selected.size})") },
                        modifier = Modifier.testTag("app_picker_filter_selected")
                    )
                }
                item {
                    FilterChip(
                        selected = !showSelectedOnly && showSystemApps,
                        onClick = {
                            showSelectedOnly = false
                            showSystemApps = true
                        },
                        label = { Text("시스템 앱 포함") },
                        modifier = Modifier.testTag("app_picker_filter_system")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isLoadingApps) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showSelectedOnly) "선택된 앱이 없습니다." else "표시할 앱이 없습니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val isSelected = app.packageName in selected
                        val isGloballyAllowed = mode != AppPickerMode.GLOBAL_EXCEPTIONS &&
                            app.packageName in globalAllowedPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (isSelected) {
                                        selected - app.packageName
                                    } else {
                                        selected + app.packageName
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 10.dp)
                                .testTag("app_picker_row_${app.packageName}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconView(
                                packageName = app.packageName,
                                appName = app.appName,
                                appsProvider = appsProvider,
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isGloballyAllowed) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.app_picker_always_allowed_tag),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isSelected) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.RadioButtonUnchecked
                                },
                                contentDescription = if (isSelected) "선택됨" else "선택 안 됨",
                                tint = if (isSelected) accentColor else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { onConfirm(selected) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = if (isAllowStyle) {
                        MaterialTheme.colorScheme.onSecondary
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("app_picker_confirm_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = "${stringResource(R.string.app_picker_done)} (${selected.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
