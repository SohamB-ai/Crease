package com.crease.reader.engine.visual

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.crease.reader.domain.model.ReaderTheme
import kotlin.math.roundToInt

/**
 * Produces hardware-accelerated 4x5 [ColorMatrix] and [ColorFilter] presets for Crease's
 * 5 eye-comfort reading themes, plus matching letterbox canvas backgrounds and pure-Kotlin
 * RGB evaluation helpers for deterministic unit verification.
 */
object BlueLightMatrixFactory {

    private const val LUMA_RED = 0.299f
    private const val LUMA_GREEN = 0.587f
    private const val LUMA_BLUE = 0.114f
    private const val MATRIX_ELEMENT_COUNT = 20

    private val ORIGINAL_BG = Color(0xFFFFFFFF)
    private val WARM_CREAM_BG = Color(0xFFF4ECD8)
    private val SOFT_SEPIA_BG = Color(0xFFEFE3C8)
    private val MATTE_EINK_BG = Color(0xFFECECE8)
    private val OLED_CHARCOAL_BG = Color(0xFF141414)

    /**
     * Returns the 20-element 4x5 row-major [ColorMatrix] array for [theme], or `null` for
     * [ReaderTheme.ORIGINAL] (no color filtering required).
     */
    fun createMatrixValues(theme: ReaderTheme): FloatArray? = when (theme) {
        ReaderTheme.ORIGINAL -> null

        // Remap white (255,255,255) -> #F4ECD8 (244,236,216) and black (0,0,0) -> #231F1B (35,31,27)
        ReaderTheme.WARM_CREAM -> diagonalAffineMatrix(
            blackR = 35, blackG = 31, blackB = 27,
            whiteR = 244, whiteG = 236, whiteB = 216
        )

        // Remap white (255,255,255) -> #EFE3C8 (239,227,200) and black (0,0,0) -> #382B1D (56,43,29)
        ReaderTheme.SOFT_SEPIA -> diagonalAffineMatrix(
            blackR = 56, blackG = 43, blackB = 29,
            whiteR = 239, whiteG = 227, whiteB = 200
        )

        // Luminance grayscale (0.299R + 0.587G + 0.114B): black -> #1A1A1A (26,26,26), white -> #ECECE8 (236,236,232)
        ReaderTheme.MATTE_EINK -> luminanceMappedMatrix(
            blackR = 26, blackG = 26, blackB = 26,
            whiteR = 236, whiteG = 236, whiteB = 232
        )

        // Clean luminance inversion: white -> #141414 (20,20,20) bg, black -> #D6CFC2 (214,207,194) ink
        ReaderTheme.OLED_CHARCOAL -> luminanceMappedMatrix(
            blackR = 214, blackG = 207, blackB = 194,
            whiteR = 20, whiteG = 20, whiteB = 20
        )
    }

    /**
     * Returns the Compose [ColorMatrix] for [theme], or `null` for [ReaderTheme.ORIGINAL].
     */
    fun createColorMatrix(theme: ReaderTheme): ColorMatrix? =
        createMatrixValues(theme)?.let(::ColorMatrix)

    /**
     * Returns the Compose [ColorFilter] for [theme], or `null` for [ReaderTheme.ORIGINAL].
     */
    fun createColorFilter(theme: ReaderTheme): ColorFilter? =
        createColorMatrix(theme)?.let { ColorFilter.colorMatrix(it) }

    /**
     * Returns the letterbox/canvas background [Color] matching [theme]'s remapped paper tone.
     */
    fun canvasBackgroundColor(theme: ReaderTheme): Color = when (theme) {
        ReaderTheme.ORIGINAL -> ORIGINAL_BG
        ReaderTheme.WARM_CREAM -> WARM_CREAM_BG
        ReaderTheme.SOFT_SEPIA -> SOFT_SEPIA_BG
        ReaderTheme.MATTE_EINK -> MATTE_EINK_BG
        ReaderTheme.OLED_CHARCOAL -> OLED_CHARCOAL_BG
    }

    /**
     * Transforms an 8-bit `(r, g, b)` color using [theme]'s exact 4x5 [ColorMatrix] values.
     */
    fun transformRgb(theme: ReaderTheme, r: Int, g: Int, b: Int): Triple<Int, Int, Int> {
        val values = createMatrixValues(theme)
            ?: return Triple(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        return applyColorMatrixValues(values, r, g, b)
    }

    /**
     * Applies a 20-element 4x5 Android/Compose [ColorMatrix] array to `(r, g, b)` in `[0, 255]`
     * space (assuming full alpha `255`), rounding and clamping each output channel to `[0, 255]`.
     */
    fun applyColorMatrixValues(values: FloatArray, r: Int, g: Int, b: Int): Triple<Int, Int, Int> {
        require(values.size == MATRIX_ELEMENT_COUNT) {
            "Expected $MATRIX_ELEMENT_COUNT ColorMatrix elements, got ${values.size}"
        }
        val rf = r.coerceIn(0, 255).toFloat()
        val gf = g.coerceIn(0, 255).toFloat()
        val bf = b.coerceIn(0, 255).toFloat()
        val af = 255f

        val outR = (values[0] * rf + values[1] * gf + values[2] * bf + values[3] * af + values[4])
            .roundToInt().coerceIn(0, 255)
        val outG = (values[5] * rf + values[6] * gf + values[7] * bf + values[8] * af + values[9])
            .roundToInt().coerceIn(0, 255)
        val outB = (values[10] * rf + values[11] * gf + values[12] * bf + values[13] * af + values[14])
            .roundToInt().coerceIn(0, 255)

        return Triple(outR, outG, outB)
    }

    private fun diagonalAffineMatrix(
        blackR: Int,
        blackG: Int,
        blackB: Int,
        whiteR: Int,
        whiteG: Int,
        whiteB: Int
    ): FloatArray {
        val scaleR = (whiteR - blackR) / 255f
        val scaleG = (whiteG - blackG) / 255f
        val scaleB = (whiteB - blackB) / 255f
        return floatArrayOf(
            scaleR, 0f, 0f, 0f, blackR.toFloat(),
            0f, scaleG, 0f, 0f, blackG.toFloat(),
            0f, 0f, scaleB, 0f, blackB.toFloat(),
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun luminanceMappedMatrix(
        blackR: Int,
        blackG: Int,
        blackB: Int,
        whiteR: Int,
        whiteG: Int,
        whiteB: Int
    ): FloatArray {
        val scaleR = (whiteR - blackR) / 255f
        val scaleG = (whiteG - blackG) / 255f
        val scaleB = (whiteB - blackB) / 255f
        return floatArrayOf(
            scaleR * LUMA_RED, scaleR * LUMA_GREEN, scaleR * LUMA_BLUE, 0f, blackR.toFloat(),
            scaleG * LUMA_RED, scaleG * LUMA_GREEN, scaleG * LUMA_BLUE, 0f, blackG.toFloat(),
            scaleB * LUMA_RED, scaleB * LUMA_GREEN, scaleB * LUMA_BLUE, 0f, blackB.toFloat(),
            0f, 0f, 0f, 1f, 0f
        )
    }
}
