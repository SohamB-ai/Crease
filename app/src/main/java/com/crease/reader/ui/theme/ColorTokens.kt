package com.crease.reader.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.crease.reader.domain.model.ReadingMode

/**
 * Editorial & tactile stationery color tokens for Crease light and dark themes.
 */
object CreaseColorTokens {
    // Light — Airy Paper Stationery & Soft Light-Purple Accents
    val CreamPaper = Color(0xFFFCF9FF)
    val PaperSheetElevated = Color(0xFFFFFFFF)
    val PaperSurfaceLow = Color(0xFFF7F2FF)
    val PaperSurfaceContainer = Color(0xFFF1EAFF)
    val PaperSurfaceHigh = Color(0xFFE7DBFF)
    val InkCharcoal = Color(0xFF1E172A)
    val InkSecondary = Color(0xFF5D5370)
    val InkMuted = Color(0xFF847A96)
    val PurplePrimary = Color(0xFFC2A8FF)
    val PurpleOnPrimary = Color(0xFF1E172A)
    val LavenderTint = Color(0xFFEFE6FF)
    val LavenderInk = Color(0xFF28194D)
    val HeroLavender = Color(0xFFEFE6FF)
    val PlumMuted = Color(0xFF7B6F94)
    val PlumTint = Color(0xFFEDE6FA)
    val SoftStoneBorder = Color(0xFFDDD2F2)
    val ProgressTrackLight = Color(0xFFF0E9FF)
    val RibbonRed = Color(0xFFE63946)

    // Format Accent Colors (Light)
    val BookMarigold = Color(0xFFFFB703)
    val BookBgLight = Color(0xFFFFF3CD)
    val MangaBerry = Color(0xFFFF4D79)
    val MangaBgLight = Color(0xFFFFE3EB)
    val ManhwaMint = Color(0xFF1FC28B)
    val ManhwaBgLight = Color(0xFFDCF8EE)
    val PeriwinkleAccent = Color(0xFF8C7DFF)
    val PeriwinkleBgLight = Color(0xFFF0EDFF)

    val EditorialError = Color(0xFFB83A2E)
    val EditorialErrorContainer = Color(0xFFFADCD9)

    // Dark — Neutral Charcoal Paper & Soft Light-Purple Accents
    val NightPaper = Color(0xFF141318)
    val NightSurface = Color(0xFF1D1B22)
    val NightSurfaceContainer = Color(0xFF26232D)
    val NightSurfaceHigh = Color(0xFF312D3A)
    val NightInk = Color(0xFFF0ECF7)
    val NightInkSecondary = Color(0xFFB9B0CC)
    val NightInkMuted = Color(0xFF847B99)
    val NightPurple = Color(0xFFD0BCFF)
    val NightOnPurple = Color(0xFF21153D)
    val NightLavenderContainer = Color(0xFF3D3259)
    val NightOnLavenderContainer = Color(0xFFF2EAFF)
    val NightHeroLavender = Color(0xFF282138)
    val NightPlumMuted = Color(0xFFA79BC2)
    val NightPlumContainer = Color(0xFF342E45)
    val NightStoneBorder = Color(0xFF453E57)
    val ProgressTrackDark = Color(0xFF363047)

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
    warmHighlight = CreaseColorTokens.LavenderTint,
    heroApricot = CreaseColorTokens.HeroLavender,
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
    warmHighlight = CreaseColorTokens.NightLavenderContainer,
    heroApricot = CreaseColorTokens.NightHeroLavender,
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
