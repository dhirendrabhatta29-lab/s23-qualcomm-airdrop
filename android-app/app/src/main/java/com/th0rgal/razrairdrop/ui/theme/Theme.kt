package com.th0rgal.razrairdrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class OrbPalette(
    val bg: Color,
    val surface: Color,
    val surfaceHover: Color,
    val border: Color,
    val fgStrong: Color,
    val fgMuted: Color,
    val fgSubtle: Color,
    val green: Color,
    val blue: Color,
    val amber: Color,
    val red: Color,
    val isDark: Boolean,
)

val DarkOrbPalette = OrbPalette(
    bg = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceHover = Color(0xFF2C2C2E),
    border = Color(0xFF323236),
    fgStrong = Color(0xFFF5F5F7),
    fgMuted = Color(0xFF98989D),
    fgSubtle = Color(0xFF636366),
    green = Color(0xFF30D158),
    blue = Color(0xFF0A84FF),
    amber = Color(0xFFFF9F0A),
    red = Color(0xFFFF453A),
    isDark = true,
)

val LightOrbPalette = OrbPalette(
    bg = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceHover = Color(0xFFE5E5EA),
    border = Color(0xFFD1D1D6),
    fgStrong = Color(0xFF1C1C1E),
    fgMuted = Color(0xFF636366),
    fgSubtle = Color(0xFF8E8E93),
    green = Color(0xFF34C759),
    blue = Color(0xFF007AFF),
    amber = Color(0xFFFF9500),
    red = Color(0xFFFF3B30),
    isDark = false,
)

val LocalOrbPalette = staticCompositionLocalOf { DarkOrbPalette }

private val DarkColorScheme = darkColorScheme(
    primary = DarkOrbPalette.fgStrong,
    onPrimary = DarkOrbPalette.bg,
    secondary = DarkOrbPalette.blue,
    onSecondary = DarkOrbPalette.bg,
    background = DarkOrbPalette.bg,
    onBackground = DarkOrbPalette.fgStrong,
    surface = DarkOrbPalette.surface,
    onSurface = DarkOrbPalette.fgStrong,
    surfaceVariant = DarkOrbPalette.surfaceHover,
    onSurfaceVariant = DarkOrbPalette.fgMuted,
    outline = DarkOrbPalette.border,
    error = DarkOrbPalette.red,
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = LightOrbPalette.fgStrong,
    onPrimary = Color.White,
    secondary = LightOrbPalette.blue,
    onSecondary = Color.White,
    background = LightOrbPalette.bg,
    onBackground = LightOrbPalette.fgStrong,
    surface = LightOrbPalette.surface,
    onSurface = LightOrbPalette.fgStrong,
    surfaceVariant = LightOrbPalette.surfaceHover,
    onSurfaceVariant = LightOrbPalette.fgMuted,
    outline = LightOrbPalette.border,
    error = LightOrbPalette.red,
    onError = Color.White,
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
    ),
)

@Composable
fun RazrAirDropTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkOrbPalette else LightOrbPalette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalOrbPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
