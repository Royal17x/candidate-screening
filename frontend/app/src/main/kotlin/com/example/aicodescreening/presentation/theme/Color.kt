package com.example.aicodescreening.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Background: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background

val Surface: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface

val SurfaceContainerLow: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLow

val SurfaceContainer: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainer

val SurfaceContainerHigh: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh

val SurfaceContainerHighest: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHighest

val Primary: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

val OnPrimary: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimary

val PrimaryContainer: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer

val OnPrimaryContainer: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimaryContainer

val SecondaryContainer: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer

val OnSecondaryContainer: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSecondaryContainer

val OnSurface: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface

val OnSurfaceVariant: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant

val Outline: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outline

val OutlineVariant: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant

val ErrorColor: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error

val Accent: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary

val AccentContainer: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiaryContainer

internal data class AppColors(
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val heroGradientCenter: Color,
    val heroGradientEdge: Color,
    val cardShadow: Color,
    val iconTint: Color?,
)

internal val LightAppColors = AppColors(
    successContainer = Color(0xFFD5F5E7),
    onSuccessContainer = Color(0xFF1D6B4B),
    warningContainer = Color(0xFFFFE9C2),
    onWarningContainer = Color(0xFF8A5300),
    heroGradientCenter = Color(0xFFFFFFFF),
    heroGradientEdge = Color(0xFFEFE9FF),
    cardShadow = Color(0x122C2050),
    iconTint = null,
)
internal val DarkAppColors = AppColors(
    successContainer = Color(0xFF173C31),
    onSuccessContainer = Color(0xFFA0DFC1),
    warningContainer = Color(0xFF493319),
    onWarningContainer = Color(0xFFFFD598),
    heroGradientCenter = Color(0xFF272439),
    heroGradientEdge = Color(0xFF171522),
    cardShadow = Color(0x42000000),
    iconTint = Color(0xFFC9C1D5),
)

internal val LocalAppColors = staticCompositionLocalOf { LightAppColors }

val SuccessContainer: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.successContainer

val OnSuccessContainer: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.onSuccessContainer

val WarningContainer: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.warningContainer

val OnWarningContainer: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.onWarningContainer

val HeroGradientCenter: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.heroGradientCenter

val HeroGradientEdge: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.heroGradientEdge

val CardShadow: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.cardShadow

internal val DefaultIconTint: Color?
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.iconTint

// Блок кода использует контрастную палитру в обоих режимах.
val CodeBackground = Color(0xFF18162A)
val CodeText = Color(0xFFEEE9FF)
val CodeKeyword = Color(0xFFC8A6FF)
val CodeMuted = Color(0xFF9690B5)
val CodeHighlight = Color(0x1F7446E8)
