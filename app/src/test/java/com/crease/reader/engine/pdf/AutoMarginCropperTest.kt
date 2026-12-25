package com.crease.reader.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoMarginCropperTest {

    @Test
    fun blankWhitePageFallsBackToFullBounds() {
        val width = 100
        val height = 100
        val whitePixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }

        val bounds = AutoMarginCropper.computeNormalizedBoundsFromArgb(whitePixels, width, height)

        assertEquals(NormalizedCropBounds.FULL, bounds)
    }

    @Test
    fun transparentPageFallsBackToFullBounds() {
        val width = 64
        val height = 64
        val transparentPixels = IntArray(width * height) { 0x00000000 }

        val bounds = AutoMarginCropper.computeNormalizedBoundsFromArgb(transparentPixels, width, height)

        assertEquals(NormalizedCropBounds.FULL, bounds)
    }

    @Test
    fun invalidDimensionsFallBackToFullBounds() {
        assertEquals(
            NormalizedCropBounds.FULL,
            AutoMarginCropper.computeNormalizedBoundsFromArgb(IntArray(10), 0, 10)
        )
        assertEquals(
            NormalizedCropBounds.FULL,
            AutoMarginCropper.computeNormalizedBoundsFromArgb(IntArray(10), 10, 10)
        )
    }

    @Test
    fun detectsCenteredContentWithTwoPercentPadding() {
        val width = 100
        val height = 100
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }

        for (y in 30 until 70) {
            for (x in 20 until 80) {
                pixels[y * width + x] = 0xFF202020.toInt()
            }
        }

        val bounds = AutoMarginCropper.computeNormalizedBoundsFromArgb(pixels, width, height)

        assertEquals(0.18f, bounds.left, 0.0001f)
        assertEquals(0.28f, bounds.top, 0.0001f)
        assertEquals(0.82f, bounds.right, 0.0001f)
        assertEquals(0.72f, bounds.bottom, 0.0001f)
    }

    @Test
    fun clampsPaddingAtImageEdges() {
        val width = 50
        val height = 50
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        pixels[0] = 0xFF000000.toInt()
        pixels[width * height - 1] = 0xFF000000.toInt()

        val bounds = AutoMarginCropper.computeNormalizedBoundsFromArgb(pixels, width, height)

        assertEquals(0f, bounds.left, 0.0001f)
        assertEquals(0f, bounds.top, 0.0001f)
        assertEquals(1f, bounds.right, 0.0001f)
        assertEquals(1f, bounds.bottom, 0.0001f)
        assertTrue(bounds.isFullPage)
    }

    @Test
    fun ignoresNearWhiteMarginNoiseAboveLuminanceThreshold() {
        val width = 100
        val height = 100
        // Luminance = 250 (>= 245 threshold) should be treated as white margin
        val pixels = IntArray(width * height) { 0xFFFAFAFA.toInt() }

        for (y in 40 until 60) {
            for (x in 25 until 75) {
                pixels[y * width + x] = 0xFF646464.toInt()
            }
        }

        val bounds = AutoMarginCropper.computeNormalizedBoundsFromArgb(pixels, width, height)

        assertEquals(0.23f, bounds.left, 0.0001f)
        assertEquals(0.38f, bounds.top, 0.0001f)
        assertEquals(0.77f, bounds.right, 0.0001f)
        assertEquals(0.62f, bounds.bottom, 0.0001f)
    }

    @Test
    fun jsonEncodeAndDecodeRoundTripPreservesBoundsMap() {
        val original = mapOf(
            0 to NormalizedCropBounds(0.05f, 0.10f, 0.95f, 0.90f),
            12 to NormalizedCropBounds(0f, 0f, 1f, 1f)
        )

        val encoded = AutoMarginCropper.encodeBoundsMap(original)
        val decoded = AutoMarginCropper.decodeBoundsMap(encoded)

        assertEquals(original, decoded)
    }
}
