package com.crease.reader.engine.visual

import androidx.compose.ui.graphics.Color
import com.crease.reader.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class BlueLightMatrixFactoryTest {

    @Test
    fun originalReturnsNullMatrixAndFilterWithPureWhiteBackground() {
        assertNull(BlueLightMatrixFactory.createMatrixValues(ReaderTheme.ORIGINAL))
        assertNull(BlueLightMatrixFactory.createColorMatrix(ReaderTheme.ORIGINAL))
        assertNull(BlueLightMatrixFactory.createColorFilter(ReaderTheme.ORIGINAL))
        assertEquals(Color(0xFFFFFFFF), BlueLightMatrixFactory.canvasBackgroundColor(ReaderTheme.ORIGINAL))

        assertEquals(Triple(255, 255, 255), BlueLightMatrixFactory.transformRgb(ReaderTheme.ORIGINAL, 255, 255, 255))
        assertEquals(Triple(0, 0, 0), BlueLightMatrixFactory.transformRgb(ReaderTheme.ORIGINAL, 0, 0, 0))
        assertEquals(Triple(128, 128, 128), BlueLightMatrixFactory.transformRgb(ReaderTheme.ORIGINAL, 128, 128, 128))
        assertEquals(Triple(64, 128, 192), BlueLightMatrixFactory.transformRgb(ReaderTheme.ORIGINAL, 64, 128, 192))
    }

    @Test
    fun warmCreamRemapsWhiteBlackGrayAndPreservesHueOrderOnChromatic() {
        assertNotNull(BlueLightMatrixFactory.createColorMatrix(ReaderTheme.WARM_CREAM))
        assertNotNull(BlueLightMatrixFactory.createColorFilter(ReaderTheme.WARM_CREAM))
        assertEquals(Color(0xFFF4ECD8), BlueLightMatrixFactory.canvasBackgroundColor(ReaderTheme.WARM_CREAM))

        // #FFFFFF -> #F4ECD8 (244, 236, 216)
        assertEquals(Triple(244, 236, 216), BlueLightMatrixFactory.transformRgb(ReaderTheme.WARM_CREAM, 255, 255, 255))
        // #000000 -> #231F1B (35, 31, 27)
        assertEquals(Triple(35, 31, 27), BlueLightMatrixFactory.transformRgb(ReaderTheme.WARM_CREAM, 0, 0, 0))
        // #808080 -> warm midtone
        assertEquals(Triple(140, 134, 122), BlueLightMatrixFactory.transformRgb(ReaderTheme.WARM_CREAM, 128, 128, 128))
        // #4080C0 -> warmer blue-attenuated color preserving B > G > R
        val chromatic = BlueLightMatrixFactory.transformRgb(ReaderTheme.WARM_CREAM, 64, 128, 192)
        assertEquals(Triple(87, 134, 169), chromatic)
        assertTrue(chromatic.third > chromatic.second && chromatic.second > chromatic.first)
    }

    @Test
    fun softSepiaRemapsWhiteBlackGrayAndWarmsChromatic() {
        assertNotNull(BlueLightMatrixFactory.createColorMatrix(ReaderTheme.SOFT_SEPIA))
        assertNotNull(BlueLightMatrixFactory.createColorFilter(ReaderTheme.SOFT_SEPIA))
        assertEquals(Color(0xFFEFE3C8), BlueLightMatrixFactory.canvasBackgroundColor(ReaderTheme.SOFT_SEPIA))

        // #FFFFFF -> #EFE3C8 (239, 227, 200)
        assertEquals(Triple(239, 227, 200), BlueLightMatrixFactory.transformRgb(ReaderTheme.SOFT_SEPIA, 255, 255, 255))
        // #000000 -> #382B1D (56, 43, 29)
        assertEquals(Triple(56, 43, 29), BlueLightMatrixFactory.transformRgb(ReaderTheme.SOFT_SEPIA, 0, 0, 0))
        // #808080 -> sepia midtone
        assertEquals(Triple(148, 135, 115), BlueLightMatrixFactory.transformRgb(ReaderTheme.SOFT_SEPIA, 128, 128, 128))
        // #4080C0 -> sepia-tinted mid-color
        assertEquals(Triple(102, 135, 158), BlueLightMatrixFactory.transformRgb(ReaderTheme.SOFT_SEPIA, 64, 128, 192))
    }

    @Test
    fun matteEinkProducesLuminanceGrayscaleWithSoftWhiteAndLiftedBlack() {
        assertNotNull(BlueLightMatrixFactory.createColorMatrix(ReaderTheme.MATTE_EINK))
        assertNotNull(BlueLightMatrixFactory.createColorFilter(ReaderTheme.MATTE_EINK))
        assertEquals(Color(0xFFECECE8), BlueLightMatrixFactory.canvasBackgroundColor(ReaderTheme.MATTE_EINK))

        // #FFFFFF -> #ECECE8 (236, 236, 232)
        assertEquals(Triple(236, 236, 232), BlueLightMatrixFactory.transformRgb(ReaderTheme.MATTE_EINK, 255, 255, 255))
        // #000000 -> #1A1A1A (26, 26, 26)
        assertEquals(Triple(26, 26, 26), BlueLightMatrixFactory.transformRgb(ReaderTheme.MATTE_EINK, 0, 0, 0))
        // #808080 -> neutral e-ink gray
        assertEquals(Triple(131, 131, 129), BlueLightMatrixFactory.transformRgb(ReaderTheme.MATTE_EINK, 128, 128, 128))

        // #4080C0 (input spread 128) desaturates cleanly to luminance grayscale (spread <= 2)
        val chromatic = BlueLightMatrixFactory.transformRgb(ReaderTheme.MATTE_EINK, 64, 128, 192)
        assertEquals(Triple(122, 122, 120), chromatic)
        assertTrue(channelSpread(chromatic) <= 2)
    }

    @Test
    fun oledCharcoalInvertsLuminanceCleanlyWithoutChromaticColorInversion() {
        assertNotNull(BlueLightMatrixFactory.createColorMatrix(ReaderTheme.OLED_CHARCOAL))
        assertNotNull(BlueLightMatrixFactory.createColorFilter(ReaderTheme.OLED_CHARCOAL))
        assertEquals(Color(0xFF141414), BlueLightMatrixFactory.canvasBackgroundColor(ReaderTheme.OLED_CHARCOAL))

        // #FFFFFF -> #141414 (20, 20, 20)
        assertEquals(Triple(20, 20, 20), BlueLightMatrixFactory.transformRgb(ReaderTheme.OLED_CHARCOAL, 255, 255, 255))
        // #000000 -> #D6CFC2 (214, 207, 194)
        assertEquals(Triple(214, 207, 194), BlueLightMatrixFactory.transformRgb(ReaderTheme.OLED_CHARCOAL, 0, 0, 0))
        // #808080 -> inverted warm charcoal midtone
        assertEquals(Triple(117, 113, 107), BlueLightMatrixFactory.transformRgb(ReaderTheme.OLED_CHARCOAL, 128, 128, 128))

        // #4080C0 (input spread 128) desaturates along the warm charcoal->ink ramp instead of turning orange
        val chromatic = BlueLightMatrixFactory.transformRgb(ReaderTheme.OLED_CHARCOAL, 64, 128, 192)
        assertEquals(Triple(126, 122, 115), chromatic)
        assertTrue(channelSpread(chromatic) <= 12)
        assertTrue(chromatic.first >= chromatic.second && chromatic.second >= chromatic.third)
    }

    @Test
    fun createColorMatrixMatchesApplyColorMatrixValues() {
        for (theme in ReaderTheme.entries) {
            val matrix = BlueLightMatrixFactory.createColorMatrix(theme)
            val values = BlueLightMatrixFactory.createMatrixValues(theme)
            if (theme == ReaderTheme.ORIGINAL) {
                assertNull(matrix)
                assertNull(values)
            } else {
                assertNotNull(matrix)
                assertNotNull(values)
                assertEquals(20, values!!.size)
                assertEquals(
                    BlueLightMatrixFactory.transformRgb(theme, 64, 128, 192),
                    BlueLightMatrixFactory.applyColorMatrixValues(matrix!!.values, 64, 128, 192)
                )
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun applyColorMatrixValuesRejectsInvalidArrayLength() {
        BlueLightMatrixFactory.applyColorMatrixValues(FloatArray(16), 128, 128, 128)
    }

    private fun channelSpread(rgb: Triple<Int, Int, Int>): Int {
        val maxChannel = max(rgb.first, max(rgb.second, rgb.third))
        val minChannel = min(rgb.first, min(rgb.second, rgb.third))
        return maxChannel - minChannel
    }
}
