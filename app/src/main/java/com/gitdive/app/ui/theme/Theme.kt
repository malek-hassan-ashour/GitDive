package com.gitdive.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.gitdive.app.data.local.ThemeMode

private val LightScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueSoft,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = BrandNavy,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F5),
    onSecondaryContainer = BrandNavy,
    tertiary = Green,
    onTertiary = Color.White,
    tertiaryContainer = GreenSoft,
    onTertiaryContainer = Color(0xFF14532D),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onError = Color.White,
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = Color(0xFFDEE5F0),
    inverseSurface = BrandNavy,
    inverseOnSurface = Color.White,
    surfaceTint = BrandBlue
)

private val DarkScheme = darkColorScheme(
    primary = BrandBlueDim,
    onPrimary = Color(0xFF0A1B47),
    primaryContainer = Color(0xFF1D3E8A),
    onPrimaryContainer = BrandBlueSoft,
    secondary = Color(0xFFB9C8E8),
    onSecondary = Color(0xFF16264A),
    secondaryContainer = Color(0xFF1A2745),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = GreenSoft,
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF7F1D1D),
    onError = Color.White,
    onErrorContainer = Color(0xFFFEE2E2),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF2A3852),
    inverseSurface = Color(0xFFE4E9F5),
    inverseOnSurface = Color(0xFF0F1B33),
    surfaceTint = BrandBlueDim
)

@Composable
fun GitDiveTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = GitDiveTypography,
        content = content
    )
}
