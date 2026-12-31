package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.AppThemeMode
import com.example.data.local.FocusHomeTheme
import com.example.data.local.HomeBackgroundMode
import com.example.service.HomeWallpaperStorage
import com.example.ui.theme.HOME_CUSTOM_COLOR_SWATCHES
import com.example.ui.theme.appColorSwatch
import com.example.ui.theme.focusHomeThemeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Bottom sheet for configuring two cleanly separated layers:
 * 1) App-wide display mode (System / Light / Dark) & App-wide color palette (updates entire app)
 * 2) Independent Focus Home wallpaper (Follow App Theme / Custom Gallery Image / Color or Gradient)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppThemeSheet(
    preferences: AppPreferencesEntity,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectColorTheme: (AppColorTheme) -> Unit,
    onSetHomeBackgroundFollowAppTheme: () -> Unit,
    onSelectFocusHomeTheme: (FocusHomeTheme) -> Unit,
    onSelectHomeCustomColor: (String) -> Unit,
    onPickHomeWallpaperImage: (Uri) -> Unit,
    onClearHomeWallpaperImage: () -> Unit,
    onUpdateHomeDimAlpha: (Float) -> Unit,
    onDismiss: () -> Unit,
    initialFocusOnHomeThemes: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedMode = preferences.parsedThemeMode
    val selectedColor = preferences.parsedColorTheme

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickHomeWallpaperImage(uri)
        }
    }

    val launchPhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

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
                Column {
                    Text(
                        text = if (initialFocusOnHomeThemes) "홈 배경화면 · 앱 테마" else "앱 전체 테마 · 홈 배경화면",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "앱 전체 색상과 홈 화면 배경(사진·색상)을 각각 자유롭게 설정하세요",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (initialFocusOnHomeThemes) {
                HomeWallpaperSection(
                    preferences = preferences,
                    onFollowAppTheme = onSetHomeBackgroundFollowAppTheme,
                    onPickImage = launchPhotoPicker,
                    onClearImage = onClearHomeWallpaperImage,
                    onUpdateDimAlpha = onUpdateHomeDimAlpha,
                    onSelectCustomColor = onSelectHomeCustomColor,
                    onSelectPreset = onSelectFocusHomeTheme
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AppDisplayModeSection(
                    selectedMode = selectedMode,
                    onSelectMode = onSelectThemeMode
                )
                AppAccentColorSection(
                    selectedColor = selectedColor,
                    onSelectColor = onSelectColorTheme
                )
            } else {
                AppDisplayModeSection(
                    selectedMode = selectedMode,
                    onSelectMode = onSelectThemeMode
                )
                AppAccentColorSection(
                    selectedColor = selectedColor,
                    onSelectColor = onSelectColorTheme
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                HomeWallpaperSection(
                    preferences = preferences,
                    onFollowAppTheme = onSetHomeBackgroundFollowAppTheme,
                    onPickImage = launchPhotoPicker,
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
private fun AppDisplayModeSection(
    selectedMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "앱 전체 화면 모드",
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
                            AppThemeMode.SYSTEM -> "시스템"
                            AppThemeMode.LIGHT -> "라이트"
                            AppThemeMode.DARK -> "다크"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AppAccentColorSection(
    selectedColor: AppColorTheme,
    onSelectColor: (AppColorTheme) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "앱 전체 테마 색상",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "하단 탭, 버튼, 카드, 상단바 등 앱 전체 색상이 함께 바뀝니다",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AppColorTheme.entries.forEach { accent ->
                val swatch = appColorSwatch(accent)
                val isSelected = selectedColor == accent
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectColor(accent) }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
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
                                contentDescription = "${accent.displayName} 선택됨",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = accent.displayName.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeWallpaperSection(
    preferences: AppPreferencesEntity,
    onFollowAppTheme: () -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onUpdateDimAlpha: (Float) -> Unit,
    onSelectCustomColor: (String) -> Unit,
    onSelectPreset: (FocusHomeTheme) -> Unit
) {
    val bgMode = preferences.parsedHomeBackgroundMode
    val hasImage = preferences.homeBackgroundImagePath.isNotBlank()
    val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = preferences.homeBackgroundImagePath) {
        value = if (preferences.homeBackgroundImagePath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                HomeWallpaperStorage.loadWallpaperBitmap(preferences.homeBackgroundImagePath)
            }
        } else {
            null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "홈 화면 배경화면 (별도 설정)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "앱 전체 테마와 별개로 포커스 홈 배경에 원하는 사진이나 색상을 지정할 수 있습니다",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                Text("앱 테마", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = bgMode == HomeBackgroundMode.CUSTOM_IMAGE,
                onClick = {
                    if (hasImage) {
                        // Already has image; let user re-pick or adjust below
                        onPickImage()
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
                Text("내 사진", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                Text("색상 지정", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Gallery Image Card (always accessible for quick 1-tap photo selection)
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
                if (previewBitmap != null && bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "선택된 홈 배경 이미지 미리보기",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Color.Black.copy(
                                        alpha = preferences.homeBackgroundDimAlpha.coerceIn(0.10f, 0.75f)
                                    )
                                )
                        )
                        Text(
                            text = "아이콘 가독성 미리보기",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "배경 어둡기 (아이콘 가독성)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${(preferences.homeBackgroundDimAlpha * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = preferences.homeBackgroundDimAlpha.coerceIn(0.10f, 0.75f),
                            onValueChange = onUpdateDimAlpha,
                            valueRange = 0.10f..0.75f,
                            modifier = Modifier.testTag("home_bg_dim_slider")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickImage,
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
                            text = if (hasImage && bgMode == HomeBackgroundMode.CUSTOM_IMAGE) "다른 사진 선택" else "갤러리에서 배경 사진 선택",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasImage && bgMode == HomeBackgroundMode.CUSTOM_IMAGE) {
                        OutlinedButton(
                            onClick = onClearImage,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_bg_clear_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "배경 사진 제거",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Custom Solid Background Color Swatches
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "홈 배경 단색 선택",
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
                                contentDescription = "${swatch.name} 선택됨",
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
                text = "홈 배경 그라데이션 프리셋",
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
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = theme.displayName,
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
                                                contentDescription = "선택됨",
                                                tint = if (style.isDark) Color(0xFF0A0F1C) else Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = theme.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = style.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    repeat(3) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(style.folderSurface)
                                                .border(0.75.dp, style.folderBorder, RoundedCornerShape(4.dp))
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
