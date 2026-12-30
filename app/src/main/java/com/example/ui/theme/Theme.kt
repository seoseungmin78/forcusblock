package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.AppColorTheme
import com.example.data.local.AppThemeMode
import com.example.data.local.FocusHomeTheme

private data class AccentPalette(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondary: Color,
    val lightSecondaryContainer: Color,
    val lightOnSecondaryContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondary: Color,
    val darkSecondaryContainer: Color,
    val darkOnSecondaryContainer: Color,
    val previewSwatch: Color
)

private fun accentPaletteFor(theme: AppColorTheme): AccentPalette = when (theme) {
    AppColorTheme.COBALT -> AccentPalette(
        lightPrimary = CobaltPrimary,
        lightOnPrimary = Color.White,
        lightPrimaryContainer = CobaltContainerLight,
        lightOnPrimaryContainer = Color(0xFF0A2472),
        lightSecondary = EmeraldSecondary,
        lightSecondaryContainer = EmeraldContainerLight,
        lightOnSecondaryContainer = Color(0xFF064E3B),
        darkPrimary = CobaltLight,
        darkOnPrimary = Color(0xFF071636),
        darkPrimaryContainer = CobaltContainerDark,
        darkOnPrimaryContainer = Color(0xFFD8E4FF),
        darkSecondary = MintAccent,
        darkSecondaryContainer = EmeraldContainerDark,
        darkOnSecondaryContainer = Color(0xFFBDF5DE),
        previewSwatch = CobaltPrimary
    )

    AppColorTheme.EMERALD -> AccentPalette(
        lightPrimary = Color(0xFF0D9488),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFCCFBF1),
        lightOnPrimaryContainer = Color(0xFF064E3B),
        lightSecondary = Color(0xFF2563EB),
        lightSecondaryContainer = Color(0xFFDBEAFE),
        lightOnSecondaryContainer = Color(0xFF1E3A8A),
        darkPrimary = Color(0xFF2DD4BF),
        darkOnPrimary = Color(0xFF042F2E),
        darkPrimaryContainer = Color(0xFF114B46),
        darkOnPrimaryContainer = Color(0xFFCCFBF1),
        darkSecondary = Color(0xFF60A5FA),
        darkSecondaryContainer = Color(0xFF1E3A5F),
        darkOnSecondaryContainer = Color(0xFFDBEAFE),
        previewSwatch = Color(0xFF0D9488)
    )

    AppColorTheme.AMBER -> AccentPalette(
        lightPrimary = Color(0xFFD97706),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFEF3C7),
        lightOnPrimaryContainer = Color(0xFF78350F),
        lightSecondary = Color(0xFF0F766E),
        lightSecondaryContainer = Color(0xFFCCFBF1),
        lightOnSecondaryContainer = Color(0xFF134E4A),
        darkPrimary = Color(0xFFFBBF24),
        darkOnPrimary = Color(0xFF331D00),
        darkPrimaryContainer = Color(0xFF4C3209),
        darkOnPrimaryContainer = Color(0xFFFEF3C7),
        darkSecondary = Color(0xFF34D399),
        darkSecondaryContainer = Color(0xFF10382C),
        darkOnSecondaryContainer = Color(0xFFD1FAE5),
        previewSwatch = Color(0xFFD97706)
    )

    AppColorTheme.ROSE -> AccentPalette(
        lightPrimary = Color(0xFFE11D48),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFE4E6),
        lightOnPrimaryContainer = Color(0xFF881337),
        lightSecondary = Color(0xFF2563EB),
        lightSecondaryContainer = Color(0xFFDBEAFE),
        lightOnSecondaryContainer = Color(0xFF1E3A8A),
        darkPrimary = Color(0xFFFB7185),
        darkOnPrimary = Color(0xFF4C0519),
        darkPrimaryContainer = Color(0xFF5C1427),
        darkOnPrimaryContainer = Color(0xFFFFE4E6),
        darkSecondary = Color(0xFF34D399),
        darkSecondaryContainer = Color(0xFF10382C),
        darkOnSecondaryContainer = Color(0xFFD1FAE5),
        previewSwatch = Color(0xFFE11D48)
    )

    AppColorTheme.SLATE -> AccentPalette(
        lightPrimary = Color(0xFF1E293B),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFE2E8F0),
        lightOnPrimaryContainer = Color(0xFF0F172A),
        lightSecondary = Color(0xFF0F766E),
        lightSecondaryContainer = Color(0xFFCCFBF1),
        lightOnSecondaryContainer = Color(0xFF115E59),
        darkPrimary = Color(0xFFE2E8F0),
        darkOnPrimary = Color(0xFF0F172A),
        darkPrimaryContainer = Color(0xFF2A3649),
        darkOnPrimaryContainer = Color(0xFFF1F5F9),
        darkSecondary = Color(0xFF34D399),
        darkSecondaryContainer = Color(0xFF10382C),
        darkOnSecondaryContainer = Color(0xFFD1FAE5),
        previewSwatch = Color(0xFF334155)
    )
}

fun appColorSwatch(theme: AppColorTheme): Color = accentPaletteFor(theme).previewSwatch

private fun buildDarkColorScheme(colorTheme: AppColorTheme): ColorScheme {
    val accent = accentPaletteFor(colorTheme)
    val bg = if (colorTheme == AppColorTheme.SLATE) Color(0xFF090B0E) else ObsidianBg
    val surface = if (colorTheme == AppColorTheme.SLATE) Color(0xFF12151B) else ObsidianSurface
    val surfaceVar = if (colorTheme == AppColorTheme.SLATE) Color(0xFF1D222B) else ObsidianSurfaceVariant
    return darkColorScheme(
        primary = accent.darkPrimary,
        onPrimary = accent.darkOnPrimary,
        primaryContainer = accent.darkPrimaryContainer,
        onPrimaryContainer = accent.darkOnPrimaryContainer,
        secondary = accent.darkSecondary,
        onSecondary = Color(0xFF05291D),
        secondaryContainer = accent.darkSecondaryContainer,
        onSecondaryContainer = accent.darkOnSecondaryContainer,
        tertiary = StrictAmberLight,
        onTertiary = Color(0xFF2B1800),
        tertiaryContainer = StrictAmberContainerDark,
        onTertiaryContainer = Color(0xFFFDE6A2),
        background = bg,
        onBackground = DarkInk,
        surface = surface,
        onSurface = DarkInk,
        surfaceVariant = surfaceVar,
        onSurfaceVariant = DarkInkMuted,
        outline = DarkOutline,
        outlineVariant = Color(0xFF1F2D45),
        error = DangerRedDark,
        onError = Color(0xFF3F0606)
    )
}

private fun buildLightColorScheme(colorTheme: AppColorTheme): ColorScheme {
    val accent = accentPaletteFor(colorTheme)
    return lightColorScheme(
        primary = accent.lightPrimary,
        onPrimary = accent.lightOnPrimary,
        primaryContainer = accent.lightPrimaryContainer,
        onPrimaryContainer = accent.lightOnPrimaryContainer,
        secondary = accent.lightSecondary,
        onSecondary = Color.White,
        secondaryContainer = accent.lightSecondaryContainer,
        onSecondaryContainer = accent.lightOnSecondaryContainer,
        tertiary = StrictAmber,
        onTertiary = Color.White,
        tertiaryContainer = StrictAmberContainerLight,
        onTertiaryContainer = Color(0xFF78350F),
        background = LightCanvas,
        onBackground = LightInk,
        surface = LightSurface,
        onSurface = LightInk,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightInkMuted,
        outline = LightOutline,
        outlineVariant = Color(0xFFDCE5F2),
        error = DangerRed,
        onError = Color.White
    )
}

/**
 * Rich visual specification for the Focus Home tab & Focus Launcher screen themes.
 */
data class FocusHomeThemeStyle(
    val gradientColors: List<Color>,
    val isDark: Boolean,
    val primaryText: Color,
    val secondaryText: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val folderSurface: Color,
    val folderBorder: Color,
    val accent: Color,
    val chipSurface: Color,
    val searchBarSurface: Color
)

fun focusHomeThemeStyle(theme: FocusHomeTheme): FocusHomeThemeStyle = when (theme) {
    FocusHomeTheme.MIDNIGHT -> FocusHomeThemeStyle(
        gradientColors = listOf(Color(0xFF0A1020), ObsidianBg, Color(0xFF060911)),
        isDark = true,
        primaryText = Color(0xFFF8FAFC),
        secondaryText = Color(0xFF94A3B8),
        cardSurface = Color(0xFF141E33).copy(alpha = 0.85f),
        cardBorder = Color.White.copy(alpha = 0.12f),
        folderSurface = Color.White.copy(alpha = 0.11f),
        folderBorder = Color.White.copy(alpha = 0.18f),
        accent = MintAccent,
        chipSurface = Color.White.copy(alpha = 0.08f),
        searchBarSurface = Color.White.copy(alpha = 0.10f)
    )

    FocusHomeTheme.CLEAN_LIGHT -> FocusHomeThemeStyle(
        gradientColors = listOf(Color(0xFFF8FAFD), Color(0xFFEEF3FA), Color(0xFFE7EEF8)),
        isDark = false,
        primaryText = Color(0xFF0F172A),
        secondaryText = Color(0xFF475569),
        cardSurface = Color.White.copy(alpha = 0.92f),
        cardBorder = Color(0xFFCBD5E1),
        folderSurface = Color.White.copy(alpha = 0.88f),
        folderBorder = Color(0xFFCBD5E1),
        accent = CobaltPrimary,
        chipSurface = Color(0xFFE2E8F0).copy(alpha = 0.72f),
        searchBarSurface = Color.White.copy(alpha = 0.95f)
    )

    FocusHomeTheme.AURORA -> FocusHomeThemeStyle(
        gradientColors = listOf(Color(0xFF0A1B3D), Color(0xFF0D2B4C), Color(0xFF08222B)),
        isDark = true,
        primaryText = Color(0xFFF0F9FF),
        secondaryText = Color(0xFF93C5FD),
        cardSurface = Color(0xFF102A4C).copy(alpha = 0.82f),
        cardBorder = Color(0xFF38BDF8).copy(alpha = 0.28f),
        folderSurface = Color(0xFF38BDF8).copy(alpha = 0.16f),
        folderBorder = Color(0xFF38BDF8).copy(alpha = 0.34f),
        accent = Color(0xFF38BDF8),
        chipSurface = Color(0xFF38BDF8).copy(alpha = 0.14f),
        searchBarSurface = Color.White.copy(alpha = 0.12f)
    )

    FocusHomeTheme.FOREST -> FocusHomeThemeStyle(
        gradientColors = listOf(Color(0xFF071B16), Color(0xFF0D2920), Color(0xFF081713)),
        isDark = true,
        primaryText = Color(0xFFECFDF5),
        secondaryText = Color(0xFF86EFAC),
        cardSurface = Color(0xFF123429).copy(alpha = 0.84f),
        cardBorder = Color(0xFF34D399).copy(alpha = 0.26f),
        folderSurface = Color(0xFF34D399).copy(alpha = 0.14f),
        folderBorder = Color(0xFF34D399).copy(alpha = 0.30f),
        accent = Color(0xFF34D399),
        chipSurface = Color(0xFF34D399).copy(alpha = 0.13f),
        searchBarSurface = Color.White.copy(alpha = 0.10f)
    )

    FocusHomeTheme.WARM_SAND -> FocusHomeThemeStyle(
        gradientColors = listOf(Color(0xFFFAF6F0), Color(0xFFF4ECE0), Color(0xFFEDE2D2)),
        isDark = false,
        primaryText = Color(0xFF292018),
        secondaryText = Color(0xFF6B5B4B),
        cardSurface = Color(0xFFFFFCF7).copy(alpha = 0.94f),
        cardBorder = Color(0xFFD9CBB8),
        folderSurface = Color(0xFFFFFAF2).copy(alpha = 0.92f),
        folderBorder = Color(0xFFD6C4AC),
        accent = Color(0xFFB45309),
        chipSurface = Color(0xFFE7DAC8).copy(alpha = 0.75f),
        searchBarSurface = Color(0xFFFFFCF7).copy(alpha = 0.96f)
    )

    FocusHomeTheme.MONO_DARK -> FocusHomeThemeStyle(
        gradientColors = listOf(Color(0xFF080808), Color(0xFF0F0F10), Color(0xFF050505)),
        isDark = true,
        primaryText = Color(0xFFFAFAFA),
        secondaryText = Color(0xFFA1A1AA),
        cardSurface = Color(0xFF18181B).copy(alpha = 0.92f),
        cardBorder = Color.White.copy(alpha = 0.14f),
        folderSurface = Color.White.copy(alpha = 0.09f),
        folderBorder = Color.White.copy(alpha = 0.18f),
        accent = Color(0xFFE4E4E7),
        chipSurface = Color.White.copy(alpha = 0.08f),
        searchBarSurface = Color.White.copy(alpha = 0.09f)
    )
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun resolveDarkTheme(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
}

@Composable
fun FocusBlockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorTheme: AppColorTheme = AppColorTheme.COBALT,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        buildDarkColorScheme(colorTheme)
    } else {
        buildLightColorScheme(colorTheme)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
