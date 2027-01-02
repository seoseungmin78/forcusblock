package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppColorTheme
import com.example.data.local.AppLanguage
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.AppThemeMode
import com.example.data.local.FocusHomeTheme
import com.example.data.local.HomeBackgroundMode
import com.example.service.HomeWallpaperStorage
import com.example.ui.i18n.isEnglishUi
import com.example.ui.i18n.localizedName
import com.example.ui.i18n.localizedShortName
import com.example.ui.i18n.tr
import com.example.ui.theme.HOME_CUSTOM_COLOR_SWATCHES
import com.example.ui.theme.appColorSwatch
import com.example.ui.theme.focusHomeThemeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Clean bottom sheet for Language, App Display Mode, Light/Dark Theme Colors, and Focus Home Wallpaper.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppThemeSheet(
    preferences: AppPreferencesEntity,
    isImportingWallpaper: Boolean = false,
    wallpaperErrorMessage: String? = null,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectDarkColorTheme: (AppColorTheme) -> Unit,
    onSelectLightColorTheme: (AppColorTheme) -> Unit,
    onApplyColorThemeToBoth: (AppColorTheme) -> Unit,
    onSetHomeBackgroundFollowAppTheme: () -> Unit,
    onSelectFocusHomeTheme: (FocusHomeTheme) -> Unit,
    onSelectHomeCustomColor: (String) -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onActivateSavedWallpaperImage: () -> Unit,
    onClearHomeWallpaperImage: () -> Unit,
    onUpdateHomeDimAlpha: (Float) -> Unit,
    onDismiss: () -> Unit,
    initialFocusOnHomeThemes: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedLanguage = preferences.parsedLanguage
    val selectedMode = preferences.parsedThemeMode
    val selectedDarkColor = preferences.parsedColorTheme
    val selectedLightColor = preferences.parsedLightColorTheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = if (initialFocusOnHomeThemes) Icons.Rounded.Wallpaper else Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Text(
                    text = if (initialFocusOnHomeThemes) {
                        tr("홈 배경 · 테마 · 언어", "Home Wallpaper · Theme · Language")
                    } else {
                        tr("언어 · 테마 · 홈 배경", "Language · Theme · Wallpaper")
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (initialFocusOnHomeThemes) {
                HomeWallpaperSection(
                    preferences = preferences,
                    isImportingWallpaper = isImportingWallpaper,
                    wallpaperErrorMessage = wallpaperErrorMessage,
                    onFollowAppTheme = onSetHomeBackgroundFollowAppTheme,
                    onPickImage = onLaunchPhotoPicker,
                    onActivateSavedImage = onActivateSavedWallpaperImage,
                    onClearImage = onClearHomeWallpaperImage,
                    onUpdateDimAlpha = onUpdateHomeDimAlpha,
                    onSelectCustomColor = onSelectHomeCustomColor,
                    onSelectPreset = onSelectFocusHomeTheme
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AppLanguageSection(
                    selectedLanguage = selectedLanguage,
                    onSelectLanguage = onSelectLanguage
                )
                AppDisplayModeSection(
                    selectedMode = selectedMode,
                    onSelectMode = onSelectThemeMode
                )
                AppAccentColorSection(
                    selectedMode = selectedMode,
                    selectedLightColor = selectedLightColor,
                    selectedDarkColor = selectedDarkColor,
                    onSelectLightColor = onSelectLightColorTheme,
                    onSelectDarkColor = onSelectDarkColorTheme,
                    onApplyToBoth = onApplyColorThemeToBoth
                )
            } else {
                AppLanguageSection(
                    selectedLanguage = selectedLanguage,
                    onSelectLanguage = onSelectLanguage
                )
                AppDisplayModeSection(
                    selectedMode = selectedMode,
                    onSelectMode = onSelectThemeMode
                )
                AppAccentColorSection(
                    selectedMode = selectedMode,
                    selectedLightColor = selectedLightColor,
                    selectedDarkColor = selectedDarkColor,
                    onSelectLightColor = onSelectLightColorTheme,
                    onSelectDarkColor = onSelectDarkColorTheme,
                    onApplyToBoth = onApplyColorThemeToBoth
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                HomeWallpaperSection(
                    preferences = preferences,
                    isImportingWallpaper = isImportingWallpaper,
                    wallpaperErrorMessage = wallpaperErrorMessage,
                    onFollowAppTheme = onSetHomeBackgroundFollowAppTheme,
                    onPickImage = onLaunchPhotoPicker,
                    onActivateSavedImage = onActivateSavedWallpaperImage,
                    onClearImage = onClearHomeWallpaperImage,
                    onUpdateDimAlpha = onUpdateHomeDimAlpha,
                    onSelectCustomColor = onSelectHomeCustomColor,
                    onSelectPreset = onSelectFocusHomeTheme
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppLanguageSection(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val isEn = isEnglishUi()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = tr("언어", "Language"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AppLanguage.entries.forEachIndexed { index, lang ->
                SegmentedButton(
                    selected = selectedLanguage == lang,
                    onClick = { onSelectLanguage(lang) },
                    shape = SegmentedButtonDefaults.itemShape(index, AppLanguage.entries.size),
                    modifier = Modifier.testTag("language_option_${lang.name.lowercase()}")
                ) {
                    Text(
                        text = if (isEn) lang.enName else lang.koName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDisplayModeSection(
    selectedMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = tr("화면 모드", "Appearance"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AppThemeMode.entries.forEachIndexed { index, mode ->
                val icon = when (mode) {
                    AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                    AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                    AppThemeMode.DARK -> Icons.Rounded.DarkMode
                }
                SegmentedButton(
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, AppThemeMode.entries.size),
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = when (mode) {
                            AppThemeMode.SYSTEM -> tr("시스템", "System")
                            AppThemeMode.LIGHT -> tr("라이트", "Light")
                            AppThemeMode.DARK -> tr("다크", "Dark")
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppAccentColorSection(
    selectedMode: AppThemeMode,
    selectedLightColor: AppColorTheme,
    selectedDarkColor: AppColorTheme,
    onSelectLightColor: (AppColorTheme) -> Unit,
    onSelectDarkColor: (AppColorTheme) -> Unit,
    onApplyToBoth: (AppColorTheme) -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (selectedMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    var editingLightPalette by remember { mutableStateOf(!isCurrentlyDark) }

    LaunchedEffect(selectedMode, systemDark) {
        editingLightPalette = when (selectedMode) {
            AppThemeMode.LIGHT -> true
            AppThemeMode.DARK -> false
            AppThemeMode.SYSTEM -> !systemDark
        }
    }

    val activeSelectedColor = if (editingLightPalette) selectedLightColor else selectedDarkColor

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("앱 테마 색상", "Theme Color"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = { onApplyToBoth(activeSelectedColor) },
                modifier = Modifier.testTag("accent_sync_both_button")
            ) {
                Text(
                    text = tr("양쪽 동일 적용", "Apply to Both"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = editingLightPalette,
                onClick = { editingLightPalette = true },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.LightMode,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("accent_target_light")
            ) {
                Text(
                    text = tr("라이트 색상", "Light Color"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SegmentedButton(
                selected = !editingLightPalette,
                onClick = { editingLightPalette = false },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.DarkMode,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("accent_target_dark")
            ) {
                Text(
                    text = tr("다크 색상", "Dark Color"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Compact Light / Dark selection summary
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(appColorSwatch(selectedLightColor))
                    )
                    Text(
                        text = "${tr("라이트", "Light")}: ${selectedLightColor.localizedShortName()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (editingLightPalette) FontWeight.Bold else FontWeight.Medium,
                        color = if (editingLightPalette) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(appColorSwatch(selectedDarkColor))
                    )
                    Text(
                        text = "${tr("다크", "Dark")}: ${selectedDarkColor.localizedShortName()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (!editingLightPalette) FontWeight.Bold else FontWeight.Medium,
                        color = if (!editingLightPalette) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        // 4 x 2 swatch grid for all 8 color palettes
        AppColorTheme.entries.chunked(4).forEach { rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowEntries.forEach { accent ->
                    val swatch = appColorSwatch(accent)
                    val isSelected = activeSelectedColor == accent
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (editingLightPalette) {
                                    onSelectLightColor(accent)
                                } else {
                                    onSelectDarkColor(accent)
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("accent_theme_${accent.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = accent.localizedName(),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = accent.localizedShortName(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeWallpaperSection(
    preferences: AppPreferencesEntity,
    isImportingWallpaper: Boolean,
    wallpaperErrorMessage: String?,
    onFollowAppTheme: () -> Unit,
    onPickImage: () -> Unit,
    onActivateSavedImage: () -> Unit,
    onClearImage: () -> Unit,
    onUpdateDimAlpha: (Float) -> Unit,
    onSelectCustomColor: (String) -> Unit,
    onSelectPreset: (FocusHomeTheme) -> Unit
) {
    val bgMode = preferences.parsedHomeBackgroundMode
    val hasImage = preferences.homeBackgroundImagePath.isNotBlank()
    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = preferences.homeBackgroundImagePath
    ) {
        value = if (preferences.homeBackgroundImagePath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                HomeWallpaperStorage.loadWallpaperBitmap(preferences.homeBackgroundImagePath)
            }
        } else {
            null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("홈 화면 배경", "Home Wallpaper"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (bgMode != HomeBackgroundMode.FOLLOW_APP_THEME) {
                TextButton(
                    onClick = onFollowAppTheme,
                    modifier = Modifier.testTag("home_bg_reset_default_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("기본 복원", "Reset"), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = bgMode == HomeBackgroundMode.FOLLOW_APP_THEME,
                onClick = onFollowAppTheme,
                shape = SegmentedButtonDefaults.itemShape(0, 3),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("home_bg_mode_follow_app")
            ) {
                Text(tr("앱 테마", "Theme"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = bgMode == HomeBackgroundMode.CUSTOM_IMAGE,
                onClick = {
                    if (hasImage && bgMode != HomeBackgroundMode.CUSTOM_IMAGE) {
                        onActivateSavedImage()
                    } else {
                        onPickImage()
                    }
                },
                shape = SegmentedButtonDefaults.itemShape(1, 3),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("home_bg_mode_image")
            ) {
                Text(tr("내 사진", "Photo"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = bgMode == HomeBackgroundMode.PRESET_COLOR,
                onClick = {
                    if (bgMode != HomeBackgroundMode.PRESET_COLOR) {
                        onSelectPreset(preferences.parsedFocusHomeTheme)
                    }
                },
                shape = SegmentedButtonDefaults.itemShape(2, 3),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.ColorLens,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("home_bg_mode_color")
            ) {
                Text(tr("색상", "Color"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Gallery Image Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (bgMode == HomeBackgroundMode.CUSTOM_IMAGE) 2.dp else 1.dp,
                    color = if (bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isImportingWallpaper) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = tr("배경사진 적용 중…", "Applying photo…"),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else if (previewBitmap != null && bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
                    val dimAlpha = preferences.homeBackgroundDimAlpha.coerceIn(0f, 0.75f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = tr("홈 배경 이미지 미리보기", "Home wallpaper preview"),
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

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tr("배경 어둡기", "Dimming"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${(dimAlpha * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = dimAlpha,
                            onValueChange = onUpdateDimAlpha,
                            valueRange = 0f..0.75f,
                            modifier = Modifier.testTag("home_bg_dim_slider")
                        )
                    }
                }

                if (!wallpaperErrorMessage.isNullOrBlank()) {
                    Text(
                        text = wallpaperErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickImage,
                        enabled = !isImportingWallpaper,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_bg_pick_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasImage) {
                                tr("사진 변경", "Change Photo")
                            } else {
                                tr("배경 사진 선택", "Choose Photo")
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasImage || bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
                        OutlinedButton(
                            onClick = onClearImage,
                            enabled = !isImportingWallpaper,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_bg_clear_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = tr("배경사진 해제", "Remove"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Solid Background Color Swatches
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = tr("단색 배경", "Solid Colors"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                HOME_CUSTOM_COLOR_SWATCHES.forEach { swatch ->
                    val isSelected = bgMode == HomeBackgroundMode.PRESET_COLOR &&
                        preferences.customHomeColorHex.equals(swatch.hex, ignoreCase = true)
                    val luminance = 0.299f * swatch.previewColor.red +
                        0.587f * swatch.previewColor.green +
                        0.114f * swatch.previewColor.blue
                    val checkTint = if (luminance < 0.55f) Color.White else Color(0xFF0F172A)

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(swatch.previewColor)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape
                            )
                            .clickable { onSelectCustomColor(swatch.hex) }
                            .testTag("home_custom_color_${swatch.hex.removePrefix("#")}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = swatch.name,
                                tint = checkTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Curated Gradient Wallpaper Presets
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = tr("그라데이션 프리셋", "Gradients"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val rows = FocusHomeTheme.entries.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { theme ->
                        val style = focusHomeThemeStyle(theme)
                        val isSelected = bgMode == HomeBackgroundMode.PRESET_COLOR &&
                            preferences.customHomeColorHex.isBlank() &&
                            preferences.parsedFocusHomeTheme == theme
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(style.gradientColors))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) style.accent else style.cardBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSelectPreset(theme) }
                                .padding(12.dp)
                                .testTag("focus_home_theme_${theme.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = theme.localizedName(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = style.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(style.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = tr("선택됨", "Selected"),
                                            tint = if (style.isDark) Color(0xFF0A0F1C) else Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
