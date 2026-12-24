package com.voltikhealth.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalColors = staticCompositionLocalOf { LightColors }
private val LocalTypography = staticCompositionLocalOf { Typography }

/** The user's choice in Settings. */
enum class ThemeMode { System, Light, Dark }

/**
 * Wraps every screen. Our own tokens are read with `VoltikTheme.colors` and
 * `VoltikTheme.type`; the Material 3 colour scheme is derived from them so that
 * stock components (text fields, switches, dialogs, date pickers) match.
 */
@Composable
fun VoltikTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.actionPrimaryBg, onPrimary = colors.actionPrimaryFg,
            secondary = colors.interactive, onSecondary = colors.actionPrimaryFg,
            background = colors.background, onBackground = colors.textPrimary,
            surface = colors.surface, onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceMuted, onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.surfaceElevated, surfaceContainerHigh = colors.surfaceElevated,
            outline = colors.borderStrong, outlineVariant = colors.border,
            primaryContainer = colors.infoBg, onPrimaryContainer = colors.infoFg,
            secondaryContainer = colors.infoBg, onSecondaryContainer = colors.infoFg,
            tertiary = colors.interactive, onTertiary = colors.actionPrimaryFg, tertiaryContainer = colors.infoBg, onTertiaryContainer = colors.infoFg,
            surfaceContainerHighest = colors.surfaceMuted, surfaceContainerLow = colors.surface, surfaceContainerLowest = colors.surface,
            error = colors.low.fg, onError = colors.background,
        )
    } else {
        lightColorScheme(
            primary = colors.actionPrimaryBg, onPrimary = colors.actionPrimaryFg,
            secondary = colors.interactive, onSecondary = colors.actionPrimaryFg,
            background = colors.background, onBackground = colors.textPrimary,
            surface = colors.surface, onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceMuted, onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.surface,
            outline = colors.borderStrong, outlineVariant = colors.border,
            primaryContainer = colors.infoBg, onPrimaryContainer = colors.infoFg,
            secondaryContainer = colors.infoBg, onSecondaryContainer = colors.infoFg,
            tertiary = colors.interactive, onTertiary = colors.actionPrimaryFg, tertiaryContainer = colors.infoBg, onTertiaryContainer = colors.infoFg,
            surfaceContainerHighest = colors.surfaceMuted, surfaceContainerLow = colors.surface, surfaceContainerLowest = colors.surface,
            error = colors.low.fg, onError = colors.surface,
        )
    }
    CompositionLocalProvider(LocalColors provides colors, LocalTypography provides Typography) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

object VoltikTheme {
    val colors: VoltikColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: VoltikTypography
        @Composable @ReadOnlyComposable get() = LocalTypography.current
}
