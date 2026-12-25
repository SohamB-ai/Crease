package com.crease.reader.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.crease.reader.domain.model.ReadingMode

/**
 * Editorial & tactile stationery color tokens for Crease light and dark themes.
 */
object CreaseColorTokens {
    // Light — Warm Cream Stationery & Tactile Accents (aligned with Stitch mockups)
    val CreamPaper = Color(0xFFFFFBF2)
    val PaperSheetElevated = Color(0xFFFFFFFF)
    val PaperSurfaceLow = Color(0xFFF7EFE0)
    val PaperSurfaceContainer = Color(0xFFF2E8D5)
    val PaperSurfaceHigh = Color(0xFFE7DAC2)
    val InkCharcoal = Color(0xFF231D1A)
    val InkSecondary = Color(0xFF6B5E57)
    val InkMuted = Color(0xFF8C7E75)
    val TangerinePrimary = Color(0xFFFF6B4A)
    val TangerineOnPrimary = Color(0xFF231D1A)
    val TerracottaTint = Color(0xFFFFE9CC)
    val TerracottaInk = Color(0xFF4A2316)
    val HeroApricot = Color(0xFFFFE9CC)
    val WarmUmber = Color(0xFF7D6E5D)
    val WarmUmberTint = Color(0xFFEBE1D2)
    val SoftStoneBorder = Color(0xFFDCD0BE)
    val ProgressTrackLight = Color(0xFFF2E8D5)
    val RibbonRed = Color(0xFFE63946)

    // Format Accent Colors (Light)
    val BookMarigold = Color(0xFFFFB703)
    val BookBgLight = Color(0xFFFFF3CD)
    val MangaBerry = Color(0xFFFF4D79)
    val MangaBgLight = Color(0xFFFFE3EB)
    val ManhwaMint = Color(0xFF1FC28B)
    val ManhwaBgLight = Color(0xFFDCF8EE)
    val PeriwinkleAccent = Color(0xFF6C63FF)
    val PeriwinkleBgLight = Color(0xFFEAE8FF)

    val EditorialError = Color(0xFFB83A2E)
    val EditorialErrorContainer = Color(0xFFFADCD9)

    // Dark — Night Charcoal & Muted Tactile Paper
    val NightPaper = Color(0xFF141311)
    val NightSurface = Color(0xFF1D1A17)
    val NightSurfaceContainer = Color(0xFF26221E)
    val NightSurfaceHigh = Color(0xFF302B26)
    val NightInk = Color(0xFFEDE6D8)
    val NightInkSecondary = Color(0xFFB5ABA0)
    val NightInkMuted = Color(0xFF7F766C)
    val NightTangerine = Color(0xFFFF7F62)
    val NightOnTangerine = Color(0xFF1D120E)
    val NightTerracottaContainer = Color(0xFF4B2B1F)
    val NightOnTerracottaContainer = Color(0xFFFFE2D8)
    val NightHeroApricot = Color(0xFF2E2419)
    val NightWarmUmber = Color(0xFFA69684)
    val NightWarmUmberContainer = Color(0xFF332D26)
    val NightStoneBorder = Color(0xFF423B34)
    val ProgressTrackDark = Color(0xFF352F29)

    // Format Accent Colors (Dark)
    val BookMarigoldDark = Color(0xFFFFC436)
    val BookBgDark = Color(0xFF3A3018)
    val MangaBerryDark = Color(0xFFFF6B90)
    val MangaBgDark = Color(0xFF3D1E29)
    val ManhwaMintDark = Color(0xFF2FD49D)
    val ManhwaBgDark = Color(0xFF17362B)
    val PeriwinkleAccentDark = Color(0xFF8B84FF)
    val PeriwinkleBgDark = Color(0xFF262340)

    val NightError = Color(0xFFE57B70)
    val NightErrorContainer = Color(0xFF5C241E)
}

@Immutable
data class FormatColorPair(
    val accent: Color,
    val container: Color,
    val onContainer: Color
)

/**
 * Extended semantic colors for Crease cards, tactile borders, shadows, and reading-mode badges.
 */
@Immutable
data class CreaseExtendedColors(
    val paperElevated: Color,
    val subtleBorder: Color,
    val tactileInk: Color,
    val inkMuted: Color,
    val spineRule: Color,
    val warmHighlight: Color,
    val heroApricot: Color,
    val progressTrack: Color,
    val ribbonRed: Color,
    val bookFormat: FormatColorPair,
    val mangaFormat: FormatColorPair,
    val manhwaFormat: FormatColorPair,
    val periwinkleFormat: FormatColorPair
) {
    fun formatColors(mode: ReadingMode): FormatColorPair = when (mode) {
        ReadingMode.BOOK -> bookFormat
        ReadingMode.MANGA -> mangaFormat
        ReadingMode.MANHWA -> manhwaFormat
    }
}

val LightCreaseExtendedColors = CreaseExtendedColors(
    paperElevated = CreaseColorTokens.PaperSheetElevated,
    subtleBorder = CreaseColorTokens.SoftStoneBorder,
    tactileInk = CreaseColorTokens.InkCharcoal,
    inkMuted = CreaseColorTokens.InkMuted,
    spineRule = CreaseColorTokens.PaperSurfaceHigh,
    warmHighlight = CreaseColorTokens.TerracottaTint,
    heroApricot = CreaseColorTokens.HeroApricot,
    progressTrack = CreaseColorTokens.ProgressTrackLight,
    ribbonRed = CreaseColorTokens.RibbonRed,
    bookFormat = FormatColorPair(
        accent = CreaseColorTokens.BookMarigold,
        container = CreaseColorTokens.BookBgLight,
        onContainer = CreaseColorTokens.InkCharcoal
    ),
    mangaFormat = FormatColorPair(
        accent = CreaseColorTokens.MangaBerry,
        container = CreaseColorTokens.MangaBgLight,
        onContainer = CreaseColorTokens.InkCharcoal
    ),
    manhwaFormat = FormatColorPair(
        accent = CreaseColorTokens.ManhwaMint,
        container = CreaseColorTokens.ManhwaBgLight,
        onContainer = CreaseColorTokens.InkCharcoal
    ),
    periwinkleFormat = FormatColorPair(
        accent = CreaseColorTokens.PeriwinkleAccent,
        container = CreaseColorTokens.PeriwinkleBgLight,
        onContainer = CreaseColorTokens.InkCharcoal
    )
)

val DarkCreaseExtendedColors = CreaseExtendedColors(
    paperElevated = CreaseColorTokens.NightSurface,
    subtleBorder = CreaseColorTokens.NightStoneBorder,
    tactileInk = CreaseColorTokens.NightStoneBorder,
    inkMuted = CreaseColorTokens.NightInkMuted,
    spineRule = CreaseColorTokens.NightSurfaceHigh,
    warmHighlight = CreaseColorTokens.NightTerracottaContainer,
    heroApricot = CreaseColorTokens.NightHeroApricot,
    progressTrack = CreaseColorTokens.ProgressTrackDark,
    ribbonRed = CreaseColorTokens.RibbonRed,
    bookFormat = FormatColorPair(
        accent = CreaseColorTokens.BookMarigoldDark,
        container = CreaseColorTokens.BookBgDark,
        onContainer = CreaseColorTokens.NightInk
    ),
    mangaFormat = FormatColorPair(
        accent = CreaseColorTokens.MangaBerryDark,
        container = CreaseColorTokens.MangaBgDark,
        onContainer = CreaseColorTokens.NightInk
    ),
    manhwaFormat = FormatColorPair(
        accent = CreaseColorTokens.ManhwaMintDark,
        container = CreaseColorTokens.ManhwaBgDark,
        onContainer = CreaseColorTokens.NightInk
    ),
    periwinkleFormat = FormatColorPair(
        accent = CreaseColorTokens.PeriwinkleAccentDark,
        container = CreaseColorTokens.PeriwinkleBgDark,
        onContainer = CreaseColorTokens.NightInk
    )
)

val LocalCreaseColors = staticCompositionLocalOf { LightCreaseExtendedColors }
