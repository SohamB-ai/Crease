package com.crease.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

internal val CreaseLightColorScheme = lightColorScheme(
    primary = CreaseColorTokens.TangerinePrimary,
    onPrimary = CreaseColorTokens.TangerineOnPrimary,
    primaryContainer = CreaseColorTokens.TerracottaTint,
    onPrimaryContainer = CreaseColorTokens.TerracottaInk,
    secondary = CreaseColorTokens.WarmUmber,
    onSecondary = CreaseColorTokens.PaperSheetElevated,
    secondaryContainer = CreaseColorTokens.WarmUmberTint,
    onSecondaryContainer = CreaseColorTokens.InkCharcoal,
    tertiary = CreaseColorTokens.BookMarigold,
    onTertiary = CreaseColorTokens.InkCharcoal,
    background = CreaseColorTokens.CreamPaper,
    onBackground = CreaseColorTokens.InkCharcoal,
    surface = CreaseColorTokens.CreamPaper,
    onSurface = CreaseColorTokens.InkCharcoal,
    surfaceVariant = CreaseColorTokens.PaperSurfaceContainer,
    onSurfaceVariant = CreaseColorTokens.InkSecondary,
    surfaceContainerLowest = CreaseColorTokens.PaperSheetElevated,
    surfaceContainerLow = CreaseColorTokens.PaperSurfaceLow,
    surfaceContainer = CreaseColorTokens.PaperSurfaceContainer,
    surfaceContainerHigh = CreaseColorTokens.PaperSurfaceHigh,
    surfaceContainerHighest = CreaseColorTokens.PaperSurfaceHigh,
    outline = CreaseColorTokens.InkCharcoal,
    outlineVariant = CreaseColorTokens.SoftStoneBorder,
    error = CreaseColorTokens.EditorialError,
    onError = CreaseColorTokens.PaperSheetElevated,
    errorContainer = CreaseColorTokens.EditorialErrorContainer,
    onErrorContainer = CreaseColorTokens.InkCharcoal
)

internal val CreaseDarkColorScheme = darkColorScheme(
    primary = CreaseColorTokens.NightTangerine,
    onPrimary = CreaseColorTokens.NightOnTangerine,
    primaryContainer = CreaseColorTokens.NightTerracottaContainer,
    onPrimaryContainer = CreaseColorTokens.NightOnTerracottaContainer,
    secondary = CreaseColorTokens.NightWarmUmber,
    onSecondary = CreaseColorTokens.NightPaper,
    secondaryContainer = CreaseColorTokens.NightWarmUmberContainer,
    onSecondaryContainer = CreaseColorTokens.NightInk,
    tertiary = CreaseColorTokens.BookMarigoldDark,
    onTertiary = CreaseColorTokens.NightPaper,
    background = CreaseColorTokens.NightPaper,
    onBackground = CreaseColorTokens.NightInk,
    surface = CreaseColorTokens.NightPaper,
    onSurface = CreaseColorTokens.NightInk,
    surfaceVariant = CreaseColorTokens.NightSurfaceContainer,
    onSurfaceVariant = CreaseColorTokens.NightInkSecondary,
    surfaceContainerLowest = CreaseColorTokens.NightPaper,
    surfaceContainerLow = CreaseColorTokens.NightSurface,
    surfaceContainer = CreaseColorTokens.NightSurfaceContainer,
    surfaceContainerHigh = CreaseColorTokens.NightSurfaceHigh,
    surfaceContainerHighest = CreaseColorTokens.NightSurfaceHigh,
    outline = CreaseColorTokens.NightStoneBorder,
    outlineVariant = CreaseColorTokens.NightStoneBorder,
    error = CreaseColorTokens.NightError,
    onError = CreaseColorTokens.NightPaper,
    errorContainer = CreaseColorTokens.NightErrorContainer,
    onErrorContainer = CreaseColorTokens.NightInk
)

/**
 * Convenience accessor for Crease-specific editorial color tokens.
 */
object CreaseTheme {
    val colors: CreaseExtendedColors
        @Composable
        get() = LocalCreaseColors.current
}

/**
 * Root theme for Crease, preserving the warm stationery palette without dynamic color overrides.
 */
@Composable
fun CreaseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CreaseDarkColorScheme else CreaseLightColorScheme
    val extendedColors = if (darkTheme) DarkCreaseExtendedColors else LightCreaseExtendedColors

    CompositionLocalProvider(LocalCreaseColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CreaseTypography,
            content = content
        )
    }
}
