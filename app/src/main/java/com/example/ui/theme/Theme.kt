package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.AppColorTheme
import com.example.data.local.AppPreferencesEntity
import com.example.data.local.AppThemeMode
import com.example.data.local.FocusHomeTheme
import com.example.data.local.HomeBackgroundMode

/**
 * Shared chrome & dark-hero visual tokens driven by the active app theme so the
 * bottom NavigationBar, NavigationRail, and hero gradient cards match the selected
 * color & background theme across every screen.
 */
data class FocusChromePalette(
    val heroContainer: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val navBarContainer: Color,
    val navBarTopBorder: Color,
    val navIndicator: Color,
    val navSelectedIcon: Color,
    val navSelectedText: Color,
    val navUnselected: Color
)

val LocalFocusChromePalette = staticCompositionLocalOf {
    FocusChromePalette(
        heroContainer = ObsidianBg,
        heroGradientStart = Color(0xFF13223F),
        heroGradientEnd = ObsidianBg,
        navBarContainer = ObsidianSurface,
        navBarTopBorder = DarkOutline,
        navIndicator = CobaltContainerDark,
        navSelectedIcon = CobaltLight,
        navSelectedText = DarkInk,
        navUnselected = DarkInkMuted
    )
}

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

private data class SurfacePalette(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val heroContainer: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val navBarContainer: Color
)

private fun SurfacePalette.blendWith(other: SurfacePalette, fraction: Float): SurfacePalette = SurfacePalette(
    background = lerp(background, other.background, fraction),
    surface = lerp(surface, other.surface, fraction),
    surfaceVariant = lerp(surfaceVariant, other.surfaceVariant, fraction),
    surfaceContainerLowest = lerp(surfaceContainerLowest, other.surfaceContainerLowest, fraction),
    surfaceContainerLow = lerp(surfaceContainerLow, other.surfaceContainerLow, fraction),
    surfaceContainer = lerp(surfaceContainer, other.surfaceContainer, fraction),
    surfaceContainerHigh = lerp(surfaceContainerHigh, other.surfaceContainerHigh, fraction),
    surfaceContainerHighest = lerp(surfaceContainerHighest, other.surfaceContainerHighest, fraction),
    onBackground = lerp(onBackground, other.onBackground, fraction),
    onSurface = lerp(onSurface, other.onSurface, fraction),
    onSurfaceVariant = lerp(onSurfaceVariant, other.onSurfaceVariant, fraction),
    outline = lerp(outline, other.outline, fraction),
    outlineVariant = lerp(outlineVariant, other.outlineVariant, fraction),
    heroContainer = lerp(heroContainer, other.heroContainer, fraction),
    heroGradientStart = lerp(heroGradientStart, other.heroGradientStart, fraction),
    heroGradientEnd = lerp(heroGradientEnd, other.heroGradientEnd, fraction),
    navBarContainer = lerp(navBarContainer, other.navBarContainer, fraction)
)

fun defaultColorThemeFor(homeTheme: FocusHomeTheme): AppColorTheme = when (homeTheme) {
    FocusHomeTheme.MIDNIGHT -> AppColorTheme.COBALT
    FocusHomeTheme.CLEAN_LIGHT -> AppColorTheme.COBALT
    FocusHomeTheme.AURORA -> AppColorTheme.COBALT
    FocusHomeTheme.FOREST -> AppColorTheme.EMERALD
    FocusHomeTheme.WARM_SAND -> AppColorTheme.AMBER
    FocusHomeTheme.MONO_DARK -> AppColorTheme.SLATE
}

fun defaultThemeModeFor(homeTheme: FocusHomeTheme): AppThemeMode = when (homeTheme) {
    FocusHomeTheme.CLEAN_LIGHT, FocusHomeTheme.WARM_SAND -> AppThemeMode.LIGHT
    FocusHomeTheme.MIDNIGHT, FocusHomeTheme.AURORA, FocusHomeTheme.FOREST, FocusHomeTheme.MONO_DARK -> AppThemeMode.DARK
}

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

    AppColorTheme.SKY -> AccentPalette(
        lightPrimary = Color(0xFF0284C7),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFD9F0FF),
        lightOnPrimaryContainer = Color(0xFF083A5E),
        lightSecondary = Color(0xFF0EA5E9),
        lightSecondaryContainer = Color(0xFFE0F2FE),
        lightOnSecondaryContainer = Color(0xFF075985),
        darkPrimary = Color(0xFF38BDF8),
        darkOnPrimary = Color(0xFF042235),
        darkPrimaryContainer = Color(0xFF0C3C5E),
        darkOnPrimaryContainer = Color(0xFFD9F0FF),
        darkSecondary = Color(0xFF7DD3FC),
        darkSecondaryContainer = Color(0xFF0C334D),
        darkOnSecondaryContainer = Color(0xFFE0F2FE),
        previewSwatch = Color(0xFF0284C7)
    )

    AppColorTheme.EMERALD -> AccentPalette(
        lightPrimary = Color(0xFF0D9488),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFCCFBF1),
        lightOnPrimaryContainer = Color(0xFF064E3B),
        lightSecondary = Color(0xFF059669),
        lightSecondaryContainer = Color(0xFFD1FAE5),
        lightOnSecondaryContainer = Color(0xFF065F46),
        darkPrimary = Color(0xFF34D399),
        darkOnPrimary = Color(0xFF032A1F),
        darkPrimaryContainer = Color(0xFF124637),
        darkOnPrimaryContainer = Color(0xFFD1FAE5),
        darkSecondary = Color(0xFF2DD4BF),
        darkSecondaryContainer = Color(0xFF113F3A),
        darkOnSecondaryContainer = Color(0xFFCCFBF1),
        previewSwatch = Color(0xFF0D9488)
    )

    AppColorTheme.VIOLET -> AccentPalette(
        lightPrimary = Color(0xFF7C3AED),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFEDE9FE),
        lightOnPrimaryContainer = Color(0xFF3B0764),
        lightSecondary = Color(0xFF6D28D9),
        lightSecondaryContainer = Color(0xFFF3E8FF),
        lightOnSecondaryContainer = Color(0xFF4C1D95),
        darkPrimary = Color(0xFFA78BFA),
        darkOnPrimary = Color(0xFF230E4E),
        darkPrimaryContainer = Color(0xFF3B1E78),
        darkOnPrimaryContainer = Color(0xFFEDE9FE),
        darkSecondary = Color(0xFFC4B5FD),
        darkSecondaryContainer = Color(0xFF2E1A5C),
        darkOnSecondaryContainer = Color(0xFFF3E8FF),
        previewSwatch = Color(0xFF7C3AED)
    )

    AppColorTheme.AMBER -> AccentPalette(
        lightPrimary = Color(0xFFD97706),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFEF3C7),
        lightOnPrimaryContainer = Color(0xFF78350F),
        lightSecondary = Color(0xFFB45309),
        lightSecondaryContainer = Color(0xFFFDE68A),
        lightOnSecondaryContainer = Color(0xFF78350F),
        darkPrimary = Color(0xFFFBBF24),
        darkOnPrimary = Color(0xFF331D00),
        darkPrimaryContainer = Color(0xFF4C3209),
        darkOnPrimaryContainer = Color(0xFFFEF3C7),
        darkSecondary = Color(0xFFF59E0B),
        darkSecondaryContainer = Color(0xFF3E2908),
        darkOnSecondaryContainer = Color(0xFFFDE68A),
        previewSwatch = Color(0xFFD97706)
    )

    AppColorTheme.CORAL -> AccentPalette(
        lightPrimary = Color(0xFFEA580C),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFEDD5),
        lightOnPrimaryContainer = Color(0xFF7C2D12),
        lightSecondary = Color(0xFFC2410C),
        lightSecondaryContainer = Color(0xFFFED7AA),
        lightOnSecondaryContainer = Color(0xFF7C2D12),
        darkPrimary = Color(0xFFFB923C),
        darkOnPrimary = Color(0xFF3A1303),
        darkPrimaryContainer = Color(0xFF5C230B),
        darkOnPrimaryContainer = Color(0xFFFFEDD5),
        darkSecondary = Color(0xFFFDBA74),
        darkSecondaryContainer = Color(0xFF4A1D0A),
        darkOnSecondaryContainer = Color(0xFFFED7AA),
        previewSwatch = Color(0xFFEA580C)
    )

    AppColorTheme.ROSE -> AccentPalette(
        lightPrimary = Color(0xFFE11D48),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFE4E6),
        lightOnPrimaryContainer = Color(0xFF881337),
        lightSecondary = Color(0xFFBE185D),
        lightSecondaryContainer = Color(0xFFFCE7F3),
        lightOnSecondaryContainer = Color(0xFF831843),
        darkPrimary = Color(0xFFFB7185),
        darkOnPrimary = Color(0xFF4C0519),
        darkPrimaryContainer = Color(0xFF5C1427),
        darkOnPrimaryContainer = Color(0xFFFFE4E6),
        darkSecondary = Color(0xFFF472B6),
        darkSecondaryContainer = Color(0xFF4A1530),
        darkOnSecondaryContainer = Color(0xFFFCE7F3),
        previewSwatch = Color(0xFFE11D48)
    )

    AppColorTheme.SLATE -> AccentPalette(
        lightPrimary = Color(0xFF1E293B),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFE2E8F0),
        lightOnPrimaryContainer = Color(0xFF0F172A),
        lightSecondary = Color(0xFF475569),
        lightSecondaryContainer = Color(0xFFE2E8F0),
        lightOnSecondaryContainer = Color(0xFF1E293B),
        darkPrimary = Color(0xFFE4E4E7),
        darkOnPrimary = Color(0xFF09090B),
        darkPrimaryContainer = Color(0xFF27272A),
        darkOnPrimaryContainer = Color(0xFFFAFAFA),
        darkSecondary = Color(0xFFA1A1AA),
        darkSecondaryContainer = Color(0xFF1F1F23),
        darkOnSecondaryContainer = Color(0xFFE4E4E7),
        previewSwatch = Color(0xFF334155)
    )
}

fun appColorSwatch(theme: AppColorTheme): Color = accentPaletteFor(theme).previewSwatch

private fun darkSurfaceForHomeTheme(homeTheme: FocusHomeTheme): SurfacePalette = when (homeTheme) {
    FocusHomeTheme.MIDNIGHT, FocusHomeTheme.CLEAN_LIGHT -> SurfacePalette(
        background = ObsidianBg,
        surface = ObsidianSurface,
        surfaceVariant = ObsidianSurfaceVariant,
        surfaceContainerLowest = Color(0xFF080D18),
        surfaceContainerLow = Color(0xFF101829),
        surfaceContainer = ObsidianSurface,
        surfaceContainerHigh = Color(0xFF18243A),
        surfaceContainerHighest = Color(0xFF21304C),
        onBackground = DarkInk,
        onSurface = DarkInk,
        onSurfaceVariant = DarkInkMuted,
        outline = DarkOutline,
        outlineVariant = Color(0xFF1F2D45),
        heroContainer = Color(0xFF0B111E),
        heroGradientStart = Color(0xFF142544),
        heroGradientEnd = Color(0xFF0B111E),
        navBarContainer = Color(0xFF10192B)
    )

    FocusHomeTheme.AURORA -> SurfacePalette(
        background = Color(0xFF07162A),
        surface = Color(0xFF0C223D),
        surfaceVariant = Color(0xFF133154),
        surfaceContainerLowest = Color(0xFF051020),
        surfaceContainerLow = Color(0xFF091B33),
        surfaceContainer = Color(0xFF0D2442),
        surfaceContainerHigh = Color(0xFF133054),
        surfaceContainerHighest = Color(0xFF1A3E68),
        onBackground = Color(0xFFF0F9FF),
        onSurface = Color(0xFFF0F9FF),
        onSurfaceVariant = Color(0xFF93C5FD),
        outline = Color(0xFF25507D),
        outlineVariant = Color(0xFF19395C),
        heroContainer = Color(0xFF081B33),
        heroGradientStart = Color(0xFF0F345C),
        heroGradientEnd = Color(0xFF071A29),
        navBarContainer = Color(0xFF0A1F38)
    )

    FocusHomeTheme.FOREST -> SurfacePalette(
        background = Color(0xFF061511),
        surface = Color(0xFF0C221B),
        surfaceVariant = Color(0xFF143329),
        surfaceContainerLowest = Color(0xFF040F0C),
        surfaceContainerLow = Color(0xFF091B16),
        surfaceContainer = Color(0xFF0E261E),
        surfaceContainerHigh = Color(0xFF143329),
        surfaceContainerHighest = Color(0xFF1B4235),
        onBackground = Color(0xFFECFDF5),
        onSurface = Color(0xFFECFDF5),
        onSurfaceVariant = Color(0xFF86C5A9),
        outline = Color(0xFF235241),
        outlineVariant = Color(0xFF183B2E),
        heroContainer = Color(0xFF071B15),
        heroGradientStart = Color(0xFF11392B),
        heroGradientEnd = Color(0xFF061611),
        navBarContainer = Color(0xFF0A1E18)
    )

    FocusHomeTheme.WARM_SAND -> SurfacePalette(
        background = Color(0xFF14100B),
        surface = Color(0xFF201A12),
        surfaceVariant = Color(0xFF2F261A),
        surfaceContainerLowest = Color(0xFF0E0B08),
        surfaceContainerLow = Color(0xFF1A150E),
        surfaceContainer = Color(0xFF231C14),
        surfaceContainerHigh = Color(0xFF2E251A),
        surfaceContainerHighest = Color(0xFF3B3022),
        onBackground = Color(0xFFFAF3E8),
        onSurface = Color(0xFFFAF3E8),
        onSurfaceVariant = Color(0xFFCBBBA4),
        outline = Color(0xFF524332),
        outlineVariant = Color(0xFF3B3023),
        heroContainer = Color(0xFF1B150E),
        heroGradientStart = Color(0xFF342718),
        heroGradientEnd = Color(0xFF15100A),
        navBarContainer = Color(0xFF1C160F)
    )

    FocusHomeTheme.MONO_DARK -> SurfacePalette(
        background = Color(0xFF070708),
        surface = Color(0xFF121214),
        surfaceVariant = Color(0xFF1E1E22),
        surfaceContainerLowest = Color(0xFF040405),
        surfaceContainerLow = Color(0xFF0E0E10),
        surfaceContainer = Color(0xFF141417),
        surfaceContainerHigh = Color(0xFF1D1D21),
        surfaceContainerHighest = Color(0xFF27272C),
        onBackground = Color(0xFFFAFAFA),
        onSurface = Color(0xFFFAFAFA),
        onSurfaceVariant = Color(0xFFA1A1AA),
        outline = Color(0xFF333338),
        outlineVariant = Color(0xFF232328),
        heroContainer = Color(0xFF0A0A0C),
        heroGradientStart = Color(0xFF1B1B1F),
        heroGradientEnd = Color(0xFF08080A),
        navBarContainer = Color(0xFF101012)
    )
}

private fun darkSurfaceForColorTheme(colorTheme: AppColorTheme): SurfacePalette = when (colorTheme) {
    AppColorTheme.COBALT -> darkSurfaceForHomeTheme(FocusHomeTheme.MIDNIGHT)
    AppColorTheme.SKY -> darkSurfaceForHomeTheme(FocusHomeTheme.AURORA)
    AppColorTheme.EMERALD -> darkSurfaceForHomeTheme(FocusHomeTheme.FOREST)
    AppColorTheme.VIOLET -> SurfacePalette(
        background = Color(0xFF0F0A1D),
        surface = Color(0xFF18112D),
        surfaceVariant = Color(0xFF251B42),
        surfaceContainerLowest = Color(0xFF0A0614),
        surfaceContainerLow = Color(0xFF140E26),
        surfaceContainer = Color(0xFF1C1434),
        surfaceContainerHigh = Color(0xFF261C45),
        surfaceContainerHighest = Color(0xFF322559),
        onBackground = Color(0xFFF5F3FF),
        onSurface = Color(0xFFF5F3FF),
        onSurfaceVariant = Color(0xFFC4B5FD),
        outline = Color(0xFF4C397A),
        outlineVariant = Color(0xFF342659),
        heroContainer = Color(0xFF150E29),
        heroGradientStart = Color(0xFF301C61),
        heroGradientEnd = Color(0xFF110A21),
        navBarContainer = Color(0xFF150F28)
    )
    AppColorTheme.AMBER -> darkSurfaceForHomeTheme(FocusHomeTheme.WARM_SAND)
    AppColorTheme.CORAL -> SurfacePalette(
        background = Color(0xFF180E0A),
        surface = Color(0xFF261610),
        surfaceVariant = Color(0xFF382118),
        surfaceContainerLowest = Color(0xFF110906),
        surfaceContainerLow = Color(0xFF1F120D),
        surfaceContainer = Color(0xFF2A1811),
        surfaceContainerHigh = Color(0xFF382017),
        surfaceContainerHighest = Color(0xFF4A2B1F),
        onBackground = Color(0xFFFFF7ED),
        onSurface = Color(0xFFFFF7ED),
        onSurfaceVariant = Color(0xFFFDBA74),
        outline = Color(0xFF6B3923),
        outlineVariant = Color(0xFF4D2818),
        heroContainer = Color(0xFF22120C),
        heroGradientStart = Color(0xFF4C2211),
        heroGradientEnd = Color(0xFF1A0E09),
        navBarContainer = Color(0xFF21130E)
    )
    AppColorTheme.SLATE -> darkSurfaceForHomeTheme(FocusHomeTheme.MONO_DARK)
    AppColorTheme.ROSE -> SurfacePalette(
        background = Color(0xFF160B11),
        surface = Color(0xFF23111B),
        surfaceVariant = Color(0xFF331A28),
        surfaceContainerLowest = Color(0xFF10070C),
        surfaceContainerLow = Color(0xFF1C0E16),
        surfaceContainer = Color(0xFF26131E),
        surfaceContainerHigh = Color(0xFF331A28),
        surfaceContainerHighest = Color(0xFF422234),
        onBackground = Color(0xFFFFF1F2),
        onSurface = Color(0xFFFFF1F2),
        onSurfaceVariant = Color(0xFFD8A8B6),
        outline = Color(0xFF5A2B40),
        outlineVariant = Color(0xFF401E2E),
        heroContainer = Color(0xFF1C0C15),
        heroGradientStart = Color(0xFF3B1528),
        heroGradientEnd = Color(0xFF160A10),
        navBarContainer = Color(0xFF1F0F18)
    )
}

private fun lightSurfaceForHomeTheme(homeTheme: FocusHomeTheme): SurfacePalette = when (homeTheme) {
    FocusHomeTheme.CLEAN_LIGHT, FocusHomeTheme.MIDNIGHT -> SurfacePalette(
        background = LightCanvas,
        surface = LightSurface,
        surfaceVariant = LightSurfaceVariant,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8FAFE),
        surfaceContainer = Color(0xFFEEF3FA),
        surfaceContainerHigh = Color(0xFFE5EDF8),
        surfaceContainerHighest = Color(0xFFDAE4F3),
        onBackground = LightInk,
        onSurface = LightInk,
        onSurfaceVariant = LightInkMuted,
        outline = LightOutline,
        outlineVariant = Color(0xFFDCE5F2),
        heroContainer = Color(0xFF0E1B33),
        heroGradientStart = Color(0xFF1B3360),
        heroGradientEnd = Color(0xFF0D172B),
        navBarContainer = Color(0xFFFFFFFF)
    )

    FocusHomeTheme.AURORA -> SurfacePalette(
        background = Color(0xFFEEF7FD),
        surface = Color(0xFFF9FDFF),
        surfaceVariant = Color(0xFFDCEEFB),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF3FAFF),
        surfaceContainer = Color(0xFFE4F2FC),
        surfaceContainerHigh = Color(0xFFD7EBFA),
        surfaceContainerHighest = Color(0xFFC7E2F7),
        onBackground = Color(0xFF0B2239),
        onSurface = Color(0xFF0B2239),
        onSurfaceVariant = Color(0xFF3D6182),
        outline = Color(0xFFAED0EB),
        outlineVariant = Color(0xFFCDE3F5),
        heroContainer = Color(0xFF0A2442),
        heroGradientStart = Color(0xFF113E6E),
        heroGradientEnd = Color(0xFF082035),
        navBarContainer = Color(0xFFF4FAFF)
    )

    FocusHomeTheme.FOREST -> SurfacePalette(
        background = Color(0xFFEFF8F4),
        surface = Color(0xFFF9FEFB),
        surfaceVariant = Color(0xFFD9F0E6),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF2FBF7),
        surfaceContainer = Color(0xFFE2F4EC),
        surfaceContainerHigh = Color(0xFFD3ECE1),
        surfaceContainerHighest = Color(0xFFC3E4D5),
        onBackground = Color(0xFF0B241C),
        onSurface = Color(0xFF0B241C),
        onSurfaceVariant = Color(0xFF3D6657),
        outline = Color(0xFFA9D3C2),
        outlineVariant = Color(0xFFC7E4D8),
        heroContainer = Color(0xFF08221A),
        heroGradientStart = Color(0xFF124232),
        heroGradientEnd = Color(0xFF071C16),
        navBarContainer = Color(0xFFF3FBF7)
    )

    FocusHomeTheme.WARM_SAND -> SurfacePalette(
        background = Color(0xFFF6EFE4),
        surface = Color(0xFFFFFCF7),
        surfaceVariant = Color(0xFFEBE0CF),
        surfaceContainerLowest = Color(0xFFFFFEFB),
        surfaceContainerLow = Color(0xFFFAF4EB),
        surfaceContainer = Color(0xFFF0E6D7),
        surfaceContainerHigh = Color(0xFFE7DAC7),
        surfaceContainerHighest = Color(0xFFDDD0B9),
        onBackground = Color(0xFF281F16),
        onSurface = Color(0xFF281F16),
        onSurfaceVariant = Color(0xFF6A5846),
        outline = Color(0xFFD3C1AA),
        outlineVariant = Color(0xFFE3D5C1),
        heroContainer = Color(0xFF261C12),
        heroGradientStart = Color(0xFF42311F),
        heroGradientEnd = Color(0xFF1E160E),
        navBarContainer = Color(0xFFFCF7EE)
    )

    FocusHomeTheme.MONO_DARK -> SurfacePalette(
        background = Color(0xFFF4F4F5),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE4E4E7),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainer = Color(0xFFEEEEF0),
        surfaceContainerHigh = Color(0xFFE4E4E7),
        surfaceContainerHighest = Color(0xFFD4D4D8),
        onBackground = Color(0xFF111113),
        onSurface = Color(0xFF111113),
        onSurfaceVariant = Color(0xFF52525B),
        outline = Color(0xFFC8C8CE),
        outlineVariant = Color(0xFFDFDFE3),
        heroContainer = Color(0xFF111114),
        heroGradientStart = Color(0xFF232329),
        heroGradientEnd = Color(0xFF0E0E11),
        navBarContainer = Color(0xFFFAFAFA)
    )
}

private fun lightSurfaceForColorTheme(colorTheme: AppColorTheme): SurfacePalette = when (colorTheme) {
    AppColorTheme.COBALT -> lightSurfaceForHomeTheme(FocusHomeTheme.CLEAN_LIGHT).copy(
        heroContainer = Color(0xFF1D4ED8),
        heroGradientStart = Color(0xFF2558FF),
        heroGradientEnd = Color(0xFF17359E),
        navBarContainer = Color(0xFFF6F9FF)
    )

    AppColorTheme.SKY -> lightSurfaceForHomeTheme(FocusHomeTheme.AURORA).copy(
        heroContainer = Color(0xFF0369A1),
        heroGradientStart = Color(0xFF0284C7),
        heroGradientEnd = Color(0xFF075985),
        navBarContainer = Color(0xFFF2FAFF)
    )

    AppColorTheme.EMERALD -> lightSurfaceForHomeTheme(FocusHomeTheme.FOREST).copy(
        heroContainer = Color(0xFF0F766E),
        heroGradientStart = Color(0xFF0D9488),
        heroGradientEnd = Color(0xFF065F46),
        navBarContainer = Color(0xFFF1FCF8)
    )

    AppColorTheme.VIOLET -> SurfacePalette(
        background = Color(0xFFF5F1FF),
        surface = Color(0xFFFCFAFF),
        surfaceVariant = Color(0xFFE7DDFD),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8F4FF),
        surfaceContainer = Color(0xFFEEE7FE),
        surfaceContainerHigh = Color(0xFFE4DAFD),
        surfaceContainerHighest = Color(0xFFD8CBFC),
        onBackground = Color(0xFF1F1238),
        onSurface = Color(0xFF1F1238),
        onSurfaceVariant = Color(0xFF5B4782),
        outline = Color(0xFFCBB8F0),
        outlineVariant = Color(0xFFDFD2F7),
        heroContainer = Color(0xFF6D28D9),
        heroGradientStart = Color(0xFF7C3AED),
        heroGradientEnd = Color(0xFF4C1D95),
        navBarContainer = Color(0xFFFAF7FF)
    )

    AppColorTheme.AMBER -> lightSurfaceForHomeTheme(FocusHomeTheme.WARM_SAND).copy(
        heroContainer = Color(0xFFB45309),
        heroGradientStart = Color(0xFFD97706),
        heroGradientEnd = Color(0xFF92400E),
        navBarContainer = Color(0xFFFFFAF2)
    )

    AppColorTheme.CORAL -> SurfacePalette(
        background = Color(0xFFFFF4EE),
        surface = Color(0xFFFFFBF8),
        surfaceVariant = Color(0xFFFDE2D2),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFFF7F2),
        surfaceContainer = Color(0xFFFEECE2),
        surfaceContainerHigh = Color(0xFFFDDCC9),
        surfaceContainerHighest = Color(0xFFFBCBB0),
        onBackground = Color(0xFF2D1408),
        onSurface = Color(0xFF2D1408),
        onSurfaceVariant = Color(0xFF7A4B35),
        outline = Color(0xFFEBC0A8),
        outlineVariant = Color(0xFFF5D8C6),
        heroContainer = Color(0xFFC2410C),
        heroGradientStart = Color(0xFFEA580C),
        heroGradientEnd = Color(0xFF9A3412),
        navBarContainer = Color(0xFFFFF8F4)
    )

    AppColorTheme.SLATE -> lightSurfaceForHomeTheme(FocusHomeTheme.MONO_DARK).copy(
        heroContainer = Color(0xFF1E293B),
        heroGradientStart = Color(0xFF334155),
        heroGradientEnd = Color(0xFF0F172A),
        navBarContainer = Color(0xFFFAFAFC)
    )

    AppColorTheme.ROSE -> SurfacePalette(
        background = Color(0xFFFDF2F5),
        surface = Color(0xFFFFFAFB),
        surfaceVariant = Color(0xFFF9E0E7),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFFF5F7),
        surfaceContainer = Color(0xFFFCE8EE),
        surfaceContainerHigh = Color(0xFFF8DCE5),
        surfaceContainerHighest = Color(0xFFF2CED9),
        onBackground = Color(0xFF2A0F18),
        onSurface = Color(0xFF2A0F18),
        onSurfaceVariant = Color(0xFF734857),
        outline = Color(0xFFE5B8C6),
        outlineVariant = Color(0xFFF2D3DD),
        heroContainer = Color(0xFFBE123C),
        heroGradientStart = Color(0xFFE11D48),
        heroGradientEnd = Color(0xFF9F1239),
        navBarContainer = Color(0xFFFFF6F8)
    )
}

private fun resolveSurfacePalette(
    darkTheme: Boolean,
    colorTheme: AppColorTheme
): SurfacePalette {
    // Entire app chrome (background, cards, sheets, dialogs, bottom NavigationBar & hero cards)
    // follows the selected AppColorTheme + Light/Dark mode consistently without home-wallpaper bleed.
    return if (darkTheme) {
        darkSurfaceForColorTheme(colorTheme)
    } else {
        lightSurfaceForColorTheme(colorTheme)
    }
}

private fun buildDarkColorScheme(
    colorTheme: AppColorTheme,
    surfaces: SurfacePalette
): ColorScheme {
    val accent = accentPaletteFor(colorTheme)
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
        background = surfaces.background,
        onBackground = surfaces.onBackground,
        surface = surfaces.surface,
        onSurface = surfaces.onSurface,
        surfaceVariant = surfaces.surfaceVariant,
        onSurfaceVariant = surfaces.onSurfaceVariant,
        surfaceContainerLowest = surfaces.surfaceContainerLowest,
        surfaceContainerLow = surfaces.surfaceContainerLow,
        surfaceContainer = surfaces.surfaceContainer,
        surfaceContainerHigh = surfaces.surfaceContainerHigh,
        surfaceContainerHighest = surfaces.surfaceContainerHighest,
        outline = surfaces.outline,
        outlineVariant = surfaces.outlineVariant,
        error = DangerRedDark,
        onError = Color(0xFF3F0606)
    )
}

private fun buildLightColorScheme(
    colorTheme: AppColorTheme,
    surfaces: SurfacePalette
): ColorScheme {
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
        background = surfaces.background,
        onBackground = surfaces.onBackground,
        surface = surfaces.surface,
        onSurface = surfaces.onSurface,
        surfaceVariant = surfaces.surfaceVariant,
        onSurfaceVariant = surfaces.onSurfaceVariant,
        surfaceContainerLowest = surfaces.surfaceContainerLowest,
        surfaceContainerLow = surfaces.surfaceContainerLow,
        surfaceContainer = surfaces.surfaceContainer,
        surfaceContainerHigh = surfaces.surfaceContainerHigh,
        surfaceContainerHighest = surfaces.surfaceContainerHighest,
        outline = surfaces.outline,
        outlineVariant = surfaces.outlineVariant,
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

data class HomeCustomColorSwatch(
    val name: String,
    val hex: String,
    val previewColor: Color
)

val HOME_CUSTOM_COLOR_SWATCHES = listOf(
    HomeCustomColorSwatch("딥 네이비", "#0D1B3E", Color(0xFF0D1B3E)),
    HomeCustomColorSwatch("포레스트 그린", "#0A2A20", Color(0xFF0A2A20)),
    HomeCustomColorSwatch("로즈 와인", "#2E1020", Color(0xFF2E1020)),
    HomeCustomColorSwatch("딥 퍼플", "#1D1336", Color(0xFF1D1336)),
    HomeCustomColorSwatch("에스프레소", "#261B12", Color(0xFF261B12)),
    HomeCustomColorSwatch("퓨어 블랙", "#08080A", Color(0xFF08080A)),
    HomeCustomColorSwatch("스카이 블루", "#E6F3FF", Color(0xFFE6F3FF)),
    HomeCustomColorSwatch("소프트 민트", "#E5F7F0", Color(0xFFE5F7F0)),
    HomeCustomColorSwatch("웜 크림", "#F8F0E3", Color(0xFFF8F0E3)),
    HomeCustomColorSwatch("블러쉬 핑크", "#FCECF1", Color(0xFFFCECF1)),
    HomeCustomColorSwatch("라벤더", "#F1ECFC", Color(0xFFF1ECFC)),
    HomeCustomColorSwatch("클린 화이트", "#F7F9FC", Color(0xFFF7F9FC))
)

fun focusHomeThemeStyleForAppTheme(
    darkTheme: Boolean,
    colorTheme: AppColorTheme
): FocusHomeThemeStyle {
    val surfaces = resolveSurfacePalette(darkTheme, colorTheme)
    val accent = accentPaletteFor(colorTheme)
    val primaryAccent = if (darkTheme) accent.darkPrimary else accent.lightPrimary
    return if (darkTheme) {
        FocusHomeThemeStyle(
            gradientColors = listOf(
                surfaces.heroGradientStart,
                surfaces.background,
                surfaces.surfaceContainerLowest
            ),
            isDark = true,
            primaryText = surfaces.onBackground,
            secondaryText = surfaces.onSurfaceVariant,
            cardSurface = surfaces.surface.copy(alpha = 0.88f),
            cardBorder = primaryAccent.copy(alpha = 0.28f),
            folderSurface = primaryAccent.copy(alpha = 0.14f),
            folderBorder = primaryAccent.copy(alpha = 0.34f),
            accent = primaryAccent,
            chipSurface = surfaces.surfaceContainerHigh.copy(alpha = 0.78f),
            searchBarSurface = surfaces.surfaceContainerHigh.copy(alpha = 0.82f)
        )
    } else {
        FocusHomeThemeStyle(
            gradientColors = listOf(
                surfaces.surface,
                surfaces.background,
                surfaces.surfaceContainer
            ),
            isDark = false,
            primaryText = surfaces.onBackground,
            secondaryText = surfaces.onSurfaceVariant,
            cardSurface = surfaces.surface.copy(alpha = 0.94f),
            cardBorder = surfaces.outline,
            folderSurface = surfaces.surface.copy(alpha = 0.90f),
            folderBorder = surfaces.outline,
            accent = primaryAccent,
            chipSurface = surfaces.surfaceContainerHigh.copy(alpha = 0.75f),
            searchBarSurface = surfaces.surface.copy(alpha = 0.96f)
        )
    }
}

fun focusHomeThemeStyleForCustomColor(hex: String, accentFallback: Color): FocusHomeThemeStyle {
    val base = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(ObsidianBg)
    val luminance = (0.299f * base.red + 0.587f * base.green + 0.114f * base.blue)
    val isDark = luminance < 0.52f
    val top = if (isDark) lerp(base, Color.White, 0.08f) else lerp(base, Color.White, 0.35f)
    val bottom = if (isDark) lerp(base, Color.Black, 0.22f) else lerp(base, Color.Black, 0.06f)
    return if (isDark) {
        FocusHomeThemeStyle(
            gradientColors = listOf(top, base, bottom),
            isDark = true,
            primaryText = Color(0xFFF8FAFC),
            secondaryText = Color(0xFFCBD5E1),
            cardSurface = Color.Black.copy(alpha = 0.34f),
            cardBorder = Color.White.copy(alpha = 0.18f),
            folderSurface = Color.White.copy(alpha = 0.13f),
            folderBorder = Color.White.copy(alpha = 0.24f),
            accent = accentFallback,
            chipSurface = Color.White.copy(alpha = 0.12f),
            searchBarSurface = Color.White.copy(alpha = 0.14f)
        )
    } else {
        FocusHomeThemeStyle(
            gradientColors = listOf(top, base, bottom),
            isDark = false,
            primaryText = Color(0xFF0F172A),
            secondaryText = Color(0xFF475569),
            cardSurface = Color.White.copy(alpha = 0.88f),
            cardBorder = Color(0xFF94A3B8).copy(alpha = 0.45f),
            folderSurface = Color.White.copy(alpha = 0.82f),
            folderBorder = Color(0xFF94A3B8).copy(alpha = 0.5f),
            accent = accentFallback,
            chipSurface = Color.White.copy(alpha = 0.72f),
            searchBarSurface = Color.White.copy(alpha = 0.92f)
        )
    }
}

fun focusHomeThemeStyleForImage(accent: Color): FocusHomeThemeStyle = FocusHomeThemeStyle(
    gradientColors = listOf(Color(0xFF0B111E), Color(0xFF0B111E)),
    isDark = true,
    primaryText = Color(0xFFFFFFFF),
    secondaryText = Color(0xFFE2E8F0),
    cardSurface = Color(0xFF0B111E).copy(alpha = 0.52f),
    cardBorder = Color.White.copy(alpha = 0.24f),
    folderSurface = Color(0xFF0B111E).copy(alpha = 0.46f),
    folderBorder = Color.White.copy(alpha = 0.28f),
    accent = accent,
    chipSurface = Color(0xFF0B111E).copy(alpha = 0.48f),
    searchBarSurface = Color(0xFF0B111E).copy(alpha = 0.54f)
)

@Composable
fun resolveFocusHomeStyle(preferences: AppPreferencesEntity): FocusHomeThemeStyle {
    val isDark = resolveDarkTheme(preferences.parsedThemeMode)
    val activeColor = preferences.resolvedColorTheme(isDark)
    val accent = MaterialTheme.colorScheme.primary
    return when (preferences.parsedHomeBackgroundMode) {
        HomeBackgroundMode.FOLLOW_APP_THEME ->
            focusHomeThemeStyleForAppTheme(isDark, activeColor)
        HomeBackgroundMode.CUSTOM_IMAGE ->
            if (preferences.homeBackgroundImagePath.isNotBlank()) {
                focusHomeThemeStyleForImage(accent)
            } else {
                focusHomeThemeStyleForAppTheme(isDark, activeColor)
            }
        HomeBackgroundMode.PRESET_COLOR ->
            if (preferences.customHomeColorHex.isNotBlank()) {
                focusHomeThemeStyleForCustomColor(preferences.customHomeColorHex, accent)
            } else {
                focusHomeThemeStyle(preferences.parsedFocusHomeTheme)
            }
    }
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun FocusBlockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorTheme: AppColorTheme = AppColorTheme.COBALT,
    focusHomeTheme: FocusHomeTheme = FocusHomeTheme.MIDNIGHT,
    content: @Composable () -> Unit
) {
    val surfaces = resolveSurfacePalette(
        darkTheme = darkTheme,
        colorTheme = colorTheme
    )
    val colorScheme = if (darkTheme) {
        buildDarkColorScheme(colorTheme, surfaces)
    } else {
        buildLightColorScheme(colorTheme, surfaces)
    }
    val chromePalette = FocusChromePalette(
        heroContainer = surfaces.heroContainer,
        heroGradientStart = surfaces.heroGradientStart,
        heroGradientEnd = surfaces.heroGradientEnd,
        navBarContainer = surfaces.navBarContainer,
        navBarTopBorder = surfaces.outlineVariant,
        navIndicator = colorScheme.primaryContainer,
        navSelectedIcon = colorScheme.onPrimaryContainer,
        navSelectedText = colorScheme.primary,
        navUnselected = colorScheme.onSurfaceVariant
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                runCatching {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalFocusChromePalette provides chromePalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
