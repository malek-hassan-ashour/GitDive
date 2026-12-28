package com.gitdive.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.ThemeMode

val LocalIsDarkTheme = staticCompositionLocalOf { false }

private data class AccentSpec(
    val lightPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color
)

private fun accentSpec(palette: AccentPalette): AccentSpec = when (palette) {
    AccentPalette.OCEAN -> AccentSpec(
        lightPrimary = BrandBlue,
        lightContainer = BrandBlueSoft,
        lightOnContainer = Color(0xFF1E3A8A),
        darkPrimary = BrandBlueDim,
        darkOnPrimary = Color(0xFF07173D),
        darkContainer = Color(0xFF17306B),
        darkOnContainer = Color(0xFFDCEAFF)
    )
    AccentPalette.EMERALD -> AccentSpec(
        lightPrimary = Color(0xFF059669),
        lightContainer = Color(0xFFD1FAE5),
        lightOnContainer = Color(0xFF064E3B),
        darkPrimary = Color(0xFF34D399),
        darkOnPrimary = Color(0xFF022C22),
        darkContainer = Color(0xFF0C4A38),
        darkOnContainer = Color(0xFFD1FAE5)
    )
    AccentPalette.INDIGO -> AccentSpec(
        lightPrimary = Color(0xFF4F46E5),
        lightContainer = Color(0xFFE0E7FF),
        lightOnContainer = Color(0xFF312E81),
        darkPrimary = Color(0xFF818CF8),
        darkOnPrimary = Color(0xFF1E1B4B),
        darkContainer = Color(0xFF2B2778),
        darkOnContainer = Color(0xFFE0E7FF)
    )
    AccentPalette.AMBER -> AccentSpec(
        lightPrimary = Color(0xFFD97706),
        lightContainer = Color(0xFFFEF3C7),
        lightOnContainer = Color(0xFF78350F),
        darkPrimary = Color(0xFFFBBF24),
        darkOnPrimary = Color(0xFF451A03),
        darkContainer = Color(0xFF5C320D),
        darkOnContainer = Color(0xFFFEF3C7)
    )
    AccentPalette.ROSE -> AccentSpec(
        lightPrimary = Color(0xFFE11D48),
        lightContainer = Color(0xFFFFE4E6),
        lightOnContainer = Color(0xFF881337),
        darkPrimary = Color(0xFFFB7185),
        darkOnPrimary = Color(0xFF4C0519),
        darkContainer = Color(0xFF63172C),
        darkOnContainer = Color(0xFFFFE4E6)
    )
}

fun accentSwatchColor(palette: AccentPalette): Color = accentSpec(palette).lightPrimary

private fun lightSchemeFor(palette: AccentPalette): ColorScheme {
    val a = accentSpec(palette)
    return lightColorScheme(
        primary = a.lightPrimary,
        onPrimary = Color.White,
        primaryContainer = a.lightContainer,
        onPrimaryContainer = a.lightOnContainer,
        secondary = BrandNavy,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE6ECF7),
        onSecondaryContainer = BrandNavy,
        tertiary = Green,
        onTertiary = Color.White,
        tertiaryContainer = GreenSoft,
        onTertiaryContainer = Color(0xFF14532D),
        error = RedError,
        errorContainer = RedSoft,
        onError = Color.White,
        onErrorContainer = Color(0xFF7F1D1D),
        background = LightBackground,
        onBackground = LightOnBackground,
        surface = LightSurface,
        onSurface = LightOnBackground,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = LightSurfaceLow,
        surfaceContainer = LightSurface,
        surfaceContainerHigh = LightSurfaceVariant,
        surfaceContainerHighest = Color(0xFFE0E7F5),
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightOnSurfaceVariant,
        outline = LightOutline,
        outlineVariant = LightOutlineVariant,
        inverseSurface = BrandNavy,
        inverseOnSurface = Color.White,
        surfaceTint = a.lightPrimary
    )
}

private fun darkSchemeFor(palette: AccentPalette): ColorScheme {
    val a = accentSpec(palette)
    return darkColorScheme(
        primary = a.darkPrimary,
        onPrimary = a.darkOnPrimary,
        primaryContainer = a.darkContainer,
        onPrimaryContainer = a.darkOnContainer,
        secondary = Color(0xFFB9C8E8),
        onSecondary = Color(0xFF16264A),
        secondaryContainer = Color(0xFF1A2742),
        onSecondaryContainer = Color(0xFFDCE7FB),
        tertiary = GreenDarkFg,
        onTertiary = Color(0xFF052E16),
        tertiaryContainer = GreenDarkBg,
        onTertiaryContainer = GreenDarkFg,
        error = RedDarkFg,
        errorContainer = RedDarkBg,
        onError = Color.White,
        onErrorContainer = RedDarkFg,
        background = DarkBackground,
        onBackground = DarkOnBackground,
        surface = DarkSurface,
        onSurface = DarkOnBackground,
        surfaceContainerLowest = Color(0xFF060A13),
        surfaceContainerLow = DarkSurfaceLow,
        surfaceContainer = DarkSurface,
        surfaceContainerHigh = DarkSurfaceVariant,
        surfaceContainerHighest = Color(0xFF21304E),
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkOnSurfaceVariant,
        outline = DarkOutline,
        outlineVariant = DarkOutlineVariant,
        inverseSurface = Color(0xFFE4E9F5),
        inverseOnSurface = Color(0xFF0F1B33),
        surfaceTint = a.darkPrimary
    )
}

val GitDiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun GitDiveTheme(
    mode: ThemeMode,
    accentPalette: AccentPalette = AccentPalette.OCEAN,
    language: AppLanguage = AppLanguage.ARABIC,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalIsDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) darkSchemeFor(accentPalette) else lightSchemeFor(accentPalette),
            typography = typographyFor(language),
            shapes = GitDiveShapes,
            content = content
        )
    }
}
