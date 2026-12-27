package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = InkNavy,
    onPrimary = ParchmentSurface,
    primaryContainer = ParchmentVariant,
    onPrimaryContainer = InkNavy,
    secondary = RussianTerracotta,
    onSecondary = Color.White,
    secondaryContainer = RussianTint,
    onSecondaryContainer = RussianTerracottaDark,
    tertiary = FrenchCobalt,
    onTertiary = Color.White,
    tertiaryContainer = FrenchTint,
    onTertiaryContainer = FrenchCobaltDark,
    background = Parchment,
    onBackground = InkNavy,
    surface = ParchmentSurface,
    onSurface = InkNavy,
    surfaceVariant = ParchmentVariant,
    onSurfaceVariant = InkSlate,
    outline = ParchmentBorder,
    outlineVariant = ParchmentVariant,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorTint,
    onErrorContainer = ErrorCrimson
)

private val DarkColorScheme = darkColorScheme(
    primary = NightInk,
    onPrimary = NightLibraryBg,
    primaryContainer = NightLibraryVariant,
    onPrimaryContainer = NightInk,
    secondary = RussianNightAccent,
    onSecondary = NightLibraryBg,
    secondaryContainer = Color(0xFF43231D),
    onSecondaryContainer = Color(0xFFFFDAD2),
    tertiary = FrenchNightAccent,
    onTertiary = NightLibraryBg,
    tertiaryContainer = Color(0xFF1D3354),
    onTertiaryContainer = Color(0xFFD6E4FF),
    background = NightLibraryBg,
    onBackground = NightInk,
    surface = NightLibrarySurface,
    onSurface = NightInk,
    surfaceVariant = NightLibraryVariant,
    onSurfaceVariant = NightInkSecondary,
    outline = NightLibraryBorder,
    outlineVariant = NightLibraryVariant,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SlovoMotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
