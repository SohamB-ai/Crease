package com.crease.reader.engine.visual.craft

import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperCraftTest {

    @Test
    fun effectiveOpacityGuardsZeroNegativeAndNaN() {
        for (theme in ReaderTheme.entries) {
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(0f, theme, ReadingMode.BOOK), 0.0001f)
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(-0.05f, theme, ReadingMode.BOOK), 0.0001f)
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(Float.NEGATIVE_INFINITY, theme, ReadingMode.MANGA), 0.0001f)
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(Float.NaN, theme, ReadingMode.BOOK), 0.0001f)
        }
    }

    @Test
    fun effectiveOpacityClampsLightThemesWithinRange() {
        val lightThemes = listOf(
            ReaderTheme.ORIGINAL,
            ReaderTheme.WARM_CREAM,
            ReaderTheme.SOFT_SEPIA,
            ReaderTheme.MATTE_EINK
        )
        for (theme in lightThemes) {
            assertEquals(
                0.04f,
                PaperGrainSpec.effectiveOpacity(0.04f, theme, ReadingMode.BOOK),
                0.0001f
            )
            assertEquals(
                PaperGrainSpec.MAX_OPACITY,
                PaperGrainSpec.effectiveOpacity(0.08f, theme, ReadingMode.MANGA),
                0.0001f
            )
            assertEquals(
                PaperGrainSpec.MAX_OPACITY,
                PaperGrainSpec.effectiveOpacity(0.45f, theme, ReadingMode.BOOK),
                0.0001f
            )
            assertEquals(
                PaperGrainSpec.MAX_OPACITY,
                PaperGrainSpec.effectiveOpacity(Float.POSITIVE_INFINITY, theme, ReadingMode.MANGA),
                0.0001f
            )
        }
    }

    @Test
    fun effectiveOpacitySoftensInOledCharcoal() {
        val light = PaperGrainSpec.effectiveOpacity(0.04f, ReaderTheme.WARM_CREAM, ReadingMode.BOOK)
        val dark = PaperGrainSpec.effectiveOpacity(0.04f, ReaderTheme.OLED_CHARCOAL, ReadingMode.BOOK)
        assertTrue("Expected softened grain > 0f in OLED_CHARCOAL, was $dark", dark > 0f)
        assertTrue("Expected softened grain < light grain ($light), was $dark", dark < light)
        assertEquals(0.04f * PaperGrainSpec.OLED_CHARCOAL_SCALE, dark, 0.0001f)

        val clampedDark = PaperGrainSpec.effectiveOpacity(0.30f, ReaderTheme.OLED_CHARCOAL, ReadingMode.MANGA)
        assertEquals(
            PaperGrainSpec.MAX_OPACITY * PaperGrainSpec.OLED_CHARCOAL_SCALE,
            clampedDark,
            0.0001f
        )
    }

    @Test
    fun effectiveOpacitySuppressesManhwaModeAcrossAllThemes() {
        for (theme in ReaderTheme.entries) {
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(0.04f, theme, ReadingMode.MANHWA), 0.0001f)
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(0.08f, theme, ReadingMode.MANHWA), 0.0001f)
            assertEquals(0f, PaperGrainSpec.effectiveOpacity(0.50f, theme, ReadingMode.MANHWA), 0.0001f)
        }
    }

    @Test
    fun generateTilePixelsReturnsExpectedSizeAndDeterminism() {
        val tileA = PaperGrainSpec.generateTilePixels()
        val tileB = PaperGrainSpec.generateTilePixels()
        val tileOtherSeed = PaperGrainSpec.generateTilePixels(seed = 4242)

        assertEquals(PaperGrainSpec.TILE_SIZE_PX * PaperGrainSpec.TILE_SIZE_PX, tileA.size)
        assertArrayEquals(tileA, tileB)
        assertNotEquals(tileA.toList(), tileOtherSeed.toList())

        val smallTile = PaperGrainSpec.generateTilePixels(sizePx = 64, seed = 99)
        assertEquals(64 * 64, smallTile.size)
    }

    @Test
    fun generateTilePixelsProducesNonUniformWarmGrainWithVaryingAlpha() {
        val pixels = PaperGrainSpec.generateTilePixels()
        val uniqueColors = HashSet<Int>(4096)
        var minAlpha = 255
        var maxAlpha = 0

        for (argb in pixels) {
            uniqueColors.add(argb)
            val a = (argb ushr 24) and 0xFF
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF

            if (a < minAlpha) minAlpha = a
            if (a > maxAlpha) maxAlpha = a

            assertTrue("Expected non-zero alpha for grain pixel, was $a", a > 0)
            assertTrue("Expected warm paper fiber R >= G >= B, got ($r, $g, $b)", r >= g && g >= b)
        }

        assertTrue("Expected non-uniform paper grain pixels, found ${uniqueColors.size}", uniqueColors.size > 100)
        assertTrue("Expected varying alpha across pixels ($minAlpha..$maxAlpha)", maxAlpha > minAlpha)
    }

    @Test(expected = IllegalArgumentException::class)
    fun generateTilePixelsRejectsNonPositiveSize() {
        PaperGrainSpec.generateTilePixels(sizePx = 0)
    }

    @Test
    fun resolveSpineEdgeMatchesReadingModes() {
        assertEquals(SpineEdge.LEFT, SpineShadowSpec.resolveSpineEdge(ReadingMode.BOOK))
        assertEquals(SpineEdge.RIGHT, SpineShadowSpec.resolveSpineEdge(ReadingMode.MANGA))
        assertEquals(SpineEdge.NONE, SpineShadowSpec.resolveSpineEdge(ReadingMode.MANHWA))
    }

    @Test
    fun spineShadowStopsMirrorBetweenLeftAndRightAndAdaptForDarkTheme() {
        val leftLight = SpineShadowSpec.buildColorStops(SpineEdge.LEFT, ReaderTheme.WARM_CREAM)
        val rightLight = SpineShadowSpec.buildColorStops(SpineEdge.RIGHT, ReaderTheme.WARM_CREAM)
        val leftDark = SpineShadowSpec.buildColorStops(SpineEdge.LEFT, ReaderTheme.OLED_CHARCOAL)

        assertTrue(leftLight.isNotEmpty())
        assertEquals(leftLight.size, rightLight.size)
        assertTrue(leftLight.first().second.alpha > 0f)
        assertEquals(0f, leftLight.last().second.alpha, 0.0001f)
        assertEquals(0f, rightLight.first().second.alpha, 0.0001f)
        assertTrue(rightLight.last().second.alpha > 0f)
        assertTrue(leftDark.first().second.alpha > leftLight.first().second.alpha)
        assertEquals(0, SpineShadowSpec.buildColorStops(SpineEdge.NONE, ReaderTheme.WARM_CREAM).size)
    }
}
