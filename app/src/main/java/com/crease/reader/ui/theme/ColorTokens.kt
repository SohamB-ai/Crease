package com.crease.reader.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Editorial color tokens for Crease light and dark themes.
 */
object CreaseColorTokens {
    // Light — Warm Paper & Charcoal Ink
    val CreamPaper = Color(0xFFF6F1E7)
    val PaperSheetElevated = Color(0xFFFAF7F0)
    val PaperSurfaceLow = Color(0xFFEFE8DA)
    val PaperSurfaceContainer = Color(0xFFE8DFCE)
    val PaperSurfaceHigh = Color(0xFFDFD4C1)
    val InkCharcoal = Color(0xFF1E1C1A)
    val InkSecondary = Color(0xFF5C554E)
    val InkMuted = Color(0xFF8A8076)
    val TerracottaAccent = Color(0xFFB5654B)
    val TerracottaOnAccent = Color(0xFFFFF8F5)
    val TerracottaTint = Color(0xFFEEDAD1)
    val TerracottaInk = Color(0xFF4A2316)
    val WarmUmber = Color(0xFF7D6E5D)
    val WarmUmberTint = Color(0xFFE7DDD0)
    val SoftStoneBorder = Color(0xFFDDD3C3)
    val EditorialError = Color(0xFFA64438)
    val EditorialErrorContainer = Color(0xFFF5DDD9)

    // Dark — Night Charcoal & Warm Bone Ink
    val NightPaper = Color(0xFF141311)
    val NightSurface = Color(0xFF1B1917)
    val NightSurfaceContainer = Color(0xFF23201D)
    val NightSurfaceHigh = Color(0xFF2C2824)
    val NightInk = Color(0xFFEDE6D8)
    val NightInkSecondary = Color(0xFFB0A699)
    val NightInkMuted = Color(0xFF7C7368)
    val NightTerracotta = Color(0xFFD68368)
    val NightOnTerracotta = Color(0xFF2C160E)
    val NightTerracottaContainer = Color(0xFF593022)
    val NightOnTerracottaContainer = Color(0xFFF7DDD3)
    val NightWarmUmber = Color(0xFFA69684)
    val NightWarmUmberContainer = Color(0xFF332D26)
    val NightStoneBorder = Color(0xFF38322C)
    val NightError = Color(0xFFE07A6E)
    val NightErrorContainer = Color(0xFF5C241E)
}

/**
 * Extended editorial semantic colors not covered directly by Material 3 slots.
 */
@Immutable
data class CreaseExtendedColors(
    val paperElevated: Color,
    val subtleBorder: Color,
    val inkMuted: Color,
    val spineRule: Color,
    val warmHighlight: Color
)

val LightCreaseExtendedColors = CreaseExtendedColors(
    paperElevated = CreaseColorTokens.PaperSheetElevated,
    subtleBorder = CreaseColorTokens.SoftStoneBorder,
    inkMuted = CreaseColorTokens.InkMuted,
    spineRule = CreaseColorTokens.PaperSurfaceHigh,
    warmHighlight = CreaseColorTokens.TerracottaTint
)

val DarkCreaseExtendedColors = CreaseExtendedColors(
    paperElevated = CreaseColorTokens.NightSurface,
    subtleBorder = CreaseColorTokens.NightStoneBorder,
    inkMuted = CreaseColorTokens.NightInkMuted,
    spineRule = CreaseColorTokens.NightSurfaceHigh,
    warmHighlight = CreaseColorTokens.NightTerracottaContainer
)

val LocalCreaseColors = staticCompositionLocalOf { LightCreaseExtendedColors }
