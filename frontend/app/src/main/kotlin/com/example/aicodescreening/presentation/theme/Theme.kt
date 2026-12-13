package com.example.aicodescreening.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    background = Color(0xFFFDF7FF),
    surface = Color(0xFFFCF8FF),
    surfaceContainerLow = Color(0xFFF6F2FA),
    surfaceContainer = Color(0xFFF0ECF4),
    surfaceContainerHigh = Color(0xFFEAE7EF),
    surfaceContainerHighest = Color(0xFFE5E1E9),
    primary = Color(0xFF5B5992),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC1BDFE),
    onPrimaryContainer = Color(0xFF434078),
    secondaryContainer = Color(0xFFE0DDF6),
    onSecondaryContainer = Color(0xFF454559),
    onSurface = Color(0xFF1C1B21),
    onSurfaceVariant = Color(0xFF47464F),
    outline = Color(0xFF787680),
    outlineVariant = Color(0xFFC8C5D0),
    error = Color(0xFFBA1A1A),
    tertiary = Color(0xFF7446E8),
    tertiaryContainer = Color(0xFFEFE9FF),
    onBackground = Color(0xFF1C1B21),
    surfaceContainerLowest = Color(0xFFFCF8FF),
    onTertiary = Color(0xFFFFFFFF),
    onTertiaryContainer = Color(0xFF34236A),
)

private val DarkColors = darkColorScheme(
    background = Color(0xFF14131C),
    surface = Color(0xFF1C1B27),
    surfaceContainerLow = Color(0xFF201E2C),
    surfaceContainer = Color(0xFF262433),
    surfaceContainerHigh = Color(0xFF2E2B3D),
    surfaceContainerHighest = Color(0xFF373446),
    primary = Color(0xFFCBC1FF),
    onPrimary = Color(0xFF29224F),
    primaryContainer = Color(0xFF433C70),
    onPrimaryContainer = Color(0xFFEEE7FF),
    secondaryContainer = Color(0xFF3A384D),
    onSecondaryContainer = Color(0xFFE2DDF5),
    onSurface = Color(0xFFEAE5F1),
    onSurfaceVariant = Color(0xFFC9C1D5),
    outline = Color(0xFF9B92AA),
    outlineVariant = Color(0xFF514B61),
    error = Color(0xFFFFB4AB),
    tertiary = Color(0xFFD0B8FF),
    tertiaryContainer = Color(0xFF35284D),
    onBackground = Color(0xFFEAE5F1),
    surfaceContainerLowest = Color(0xFF100F17),
    onTertiary = Color(0xFF291C42),
    onTertiaryContainer = Color(0xFFEFE4FF),
)

@Composable
fun AICodeScreeningTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val appColors = if (darkTheme) DarkAppColors else LightAppColors
    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(colorScheme = colors, typography = Typography, content = content)
    }
}
