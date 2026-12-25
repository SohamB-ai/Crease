package com.crease.reader.engine.visual

import androidx.compose.ui.graphics.Color
import com.crease.reader.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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

    @Test
    fun kelvin6500MapsToExactIdentityAndClampsBounds() {
        assertEquals(2700, BlueLightMatrixFactory.clampKelvin(1200))
        assertEquals(2700, BlueLightMatrixFactory.clampKelvin(2700))
        assertEquals(6500, BlueLightMatrixFactory.clampKelvin(6500))
        assertEquals(6500, BlueLightMatrixFactory.clampKelvin(9800))

        assertEquals(Triple(1f, 1f, 1f), BlueLightMatrixFactory.kelvinToRgbScales(6500))
        assertEquals(Triple(1f, 1f, 1f), BlueLightMatrixFactory.kelvinToRgbScales(9000))
        assertNull(BlueLightMatrixFactory.createKelvinMatrixValues(6500))
        assertNull(BlueLightMatrixFactory.createKelvinMatrixValues(8000))

        assertNull(BlueLightMatrixFactory.createMatrixValues(ReaderTheme.ORIGINAL, 6500))
        assertNull(BlueLightMatrixFactory.createColorMatrix(ReaderTheme.ORIGINAL, 6500))
        assertNull(BlueLightMatrixFactory.createColorFilter(ReaderTheme.ORIGINAL, 6500))

        for (theme in ReaderTheme.entries) {
            val oneArg = BlueLightMatrixFactory.createMatrixValues(theme)
            val twoArg = BlueLightMatrixFactory.createMatrixValues(theme, 6500)
            if (oneArg == null) {
                assertNull(twoArg)
            } else {
                assertNotNull(twoArg)
                assertTrue(oneArg.contentEquals(twoArg!!))
            }
            assertEquals(
                BlueLightMatrixFactory.canvasBackgroundColor(theme),
                BlueLightMatrixFactory.canvasBackgroundColor(theme, 6500)
            )
        }
    }

    @Test
    fun kelvinScalesDecreaseGreenAndBlueMonotonicallyWhilePreservingRedAndContrast() {
        var prevG = 0f
        var prevB = 0f
        for (kelvin in 2700..6500 step 100) {
            val (r, g, b) = BlueLightMatrixFactory.kelvinToRgbScales(kelvin)
            assertEquals("Red scale must remain 1.0 at ${kelvin}K", 1f, r, 0.0001f)
            assertTrue("Green scale must increase monotonically at ${kelvin}K", g > prevG)
            assertTrue("Blue scale must increase monotonically at ${kelvin}K", b > prevB)
            assertTrue("Blue must attenuate at least as strongly as green at ${kelvin}K", b <= g + 0.0001f)
            prevG = g
            prevB = b
        }

        // At 2700K, blue is strongly attenuated while full-color Manhwa channels stay distinct
        val (r2700, g2700, b2700) = BlueLightMatrixFactory.kelvinToRgbScales(2700)
        assertEquals(1f, r2700, 0.0001f)
        assertTrue(g2700 in 0.60f..0.72f)
        assertTrue(b2700 in 0.30f..0.42f)

        val warmBlue = BlueLightMatrixFactory.transformRgb(ReaderTheme.ORIGINAL, 2700, 64, 128, 220)
        val warmRed = BlueLightMatrixFactory.transformRgb(ReaderTheme.ORIGINAL, 2700, 220, 64, 64)
        assertTrue(warmRed.first > warmRed.second && warmRed.second > warmRed.third)
        assertTrue(warmBlue.third < 100)
    }

    @Test(expected = IllegalArgumentException::class)
    fun multiplyColorMatricesRejectsInvalidOuterSize() {
        BlueLightMatrixFactory.multiplyColorMatrices(FloatArray(16), FloatArray(20))
    }

    @Test(expected = IllegalArgumentException::class)
    fun multiplyColorMatricesRejectsInvalidInnerSize() {
        BlueLightMatrixFactory.multiplyColorMatrices(FloatArray(20), FloatArray(19))
    }

    @Test
    fun kelvinMatrixComposesAccuratelyAcrossAllPresetsIncludingOledCharcoal() {
        val sampleInputs = listOf(
            Triple(0, 0, 0),
            Triple(255, 255, 255),
            Triple(128, 128, 128),
            Triple(64, 128, 192),
            Triple(220, 90, 45)
        )
        val testKelvins = listOf(2700, 3800, 5000)

        for (kelvin in testKelvins) {
            val kelvinMatrix = BlueLightMatrixFactory.createKelvinMatrixValues(kelvin)!!
            for (theme in ReaderTheme.entries) {
                val composed = BlueLightMatrixFactory.createMatrixValues(theme, kelvin)!!
                assertNotNull(BlueLightMatrixFactory.createColorMatrix(theme, kelvin))
                assertNotNull(BlueLightMatrixFactory.createColorFilter(theme, kelvin))

                for ((r, g, b) in sampleInputs) {
                    val themeOut = BlueLightMatrixFactory.transformRgb(theme, r, g, b)
                    val sequentialOut = BlueLightMatrixFactory.applyColorMatrixValues(
                        kelvinMatrix,
                        themeOut.first,
                        themeOut.second,
                        themeOut.third
                    )
                    val composedOut = BlueLightMatrixFactory.transformRgb(theme, kelvin, r, g, b)

                    assertTrue(
                        "Mismatch for $theme at ${kelvin}K on ($r,$g,$b): $composedOut vs $sequentialOut",
                        abs(composedOut.first - sequentialOut.first) <= 1 &&
                            abs(composedOut.second - sequentialOut.second) <= 1 &&
                            abs(composedOut.third - sequentialOut.third) <= 1
                    )
                    assertEquals(
                        composedOut,
                        BlueLightMatrixFactory.applyColorMatrixValues(composed, r, g, b)
                    )
                }
            }
        }

        // OLED Charcoal at 2700K preserves dark inverted background while warming both bg & ink
        val oledBg = BlueLightMatrixFactory.transformRgb(ReaderTheme.OLED_CHARCOAL, 2700, 255, 255, 255)
        val oledInk = BlueLightMatrixFactory.transformRgb(ReaderTheme.OLED_CHARCOAL, 2700, 0, 0, 0)
        assertTrue(oledBg.first <= 25 && oledBg.third < oledBg.first)
        assertTrue(oledInk.first >= 200 && oledInk.first > oledInk.second && oledInk.second > oledInk.third)
    }

    @Test
    fun canvasBackgroundColorMatchesFilteredPageWhiteAcrossThemesAndKelvins() {
        val kelvins = listOf(2700, 3800, 5000, 6500)
        for (theme in ReaderTheme.entries) {
            for (kelvin in kelvins) {
                val bg = BlueLightMatrixFactory.canvasBackgroundColor(theme, kelvin)
                val whiteMapped = BlueLightMatrixFactory.transformRgb(theme, kelvin, 255, 255, 255)

                val bgR = (bg.red * 255f).roundToInt()
                val bgG = (bg.green * 255f).roundToInt()
                val bgB = (bg.blue * 255f).roundToInt()

                assertTrue(abs(bgR - whiteMapped.first) <= 1)
                assertTrue(abs(bgG - whiteMapped.second) <= 1)
                assertTrue(abs(bgB - whiteMapped.third) <= 1)
                assertEquals(1f, bg.alpha, 0.0001f)
            }
        }
    }

    private fun channelSpread(rgb: Triple<Int, Int, Int>): Int {
        val maxChannel = max(rgb.first, max(rgb.second, rgb.third))
        val minChannel = min(rgb.first, min(rgb.second, rgb.third))
        return maxChannel - minChannel
    }
}
