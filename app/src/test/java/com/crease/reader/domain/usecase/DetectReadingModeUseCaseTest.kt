package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectReadingModeUseCaseTest {

    private val useCase = DetectReadingModeUseCase()

    @Test
    fun defaultsToBookWhenEmpty() {
        assertEquals(ReadingMode.BOOK, useCase.classify(emptyList()))
    }

    @Test
    fun detectsNovelPagesWithTextLinesAndMarginsAsBook() {
        val page1 = createNovelPageGrid(width = 200, height = 300)
        val page2 = createNovelPageGrid(width = 200, height = 300)
        val samples = listOf(
            DetectReadingModeUseCase.extractPageSample(page1, width = 200, height = 300),
            DetectReadingModeUseCase.extractPageSample(page2, width = 200, height = 300)
        )

        assertTrue(samples.all { it.emptyHorizontalRowRatio >= 0.18f })
        assertEquals(ReadingMode.BOOK, useCase.classify(samples))
    }

    @Test
    fun detectsNovelPageWithTinyColoredHeaderAndDropCapAsBook() {
        val width = 200
        val height = 300
        val pixels = createNovelPageGrid(width = width, height = height)

        // Small red running header (8x40) + decorative teal drop-cap (16x16)
        fillRect(pixels, width, left = 80, top = 16, right = 120, bottom = 24, color = argb(190, 45, 40))
        fillRect(pixels, width, left = 28, top = 40, right = 44, bottom = 56, color = argb(25, 130, 145))

        val sample = DetectReadingModeUseCase.extractPageSample(pixels, width = width, height = height)
        assertTrue(sample.chromaticCoverage > 0f)
        assertTrue(sample.chromaticCoverage <= 0.15f)
        assertEquals(ReadingMode.BOOK, useCase.classify(listOf(sample)))
    }

    @Test
    fun detectsMangaPagesWithScreentoneAndContinuousPanelsAsManga() {
        val width = 200
        val height = 280
        val samples = List(3) {
            val pixels = createMangaPageGrid(width = width, height = height)
            DetectReadingModeUseCase.extractPageSample(pixels, width = width, height = height)
        }

        val first = samples.first()
        assertTrue(first.nonWhiteCoverage >= 0.24f)
        assertTrue(first.midtoneRatio >= 0.12f)
        assertTrue(first.emptyHorizontalRowRatio < 0.18f)
        assertTrue(first.chromaticCoverage <= 0.15f)
        assertEquals(ReadingMode.MANGA, useCase.classify(samples))
    }

    @Test
    fun detectsTallStripAsManhwa() {
        val width = 200
        val height = 460 // aspectRatio = 2.3 > 2.0
        val pixels = createNovelPageGrid(width = width, height = height)
        val sample = DetectReadingModeUseCase.extractPageSample(
            pixels = pixels,
            width = width,
            height = height,
            originalWidth = 800,
            originalHeight = 1840
        )

        assertEquals(ReadingMode.MANHWA, useCase.classify(listOf(sample)))
    }

    @Test
    fun detectsFullColorComicPanelArtAsManhwa() {
        val width = 200
        val height = 280
        val pixels = IntArray(width * height) { WHITE }

        // Large colorful sky, character cloak, and warm ground panels covering > 35% of page
        fillRect(pixels, width, left = 12, top = 14, right = 188, bottom = 120, color = argb(65, 145, 220))
        fillRect(pixels, width, left = 12, top = 126, right = 188, bottom = 266, color = argb(215, 95, 65))
        fillRect(pixels, width, left = 50, top = 140, right = 150, bottom = 240, color = argb(60, 170, 95))

        val sample = DetectReadingModeUseCase.extractPageSample(pixels, width = width, height = height)
        assertTrue(sample.chromaticCoverage > 0.15f)
        assertTrue(sample.nonWhiteCoverage > 0.35f)
        assertEquals(ReadingMode.MANHWA, useCase.classify(listOf(sample)))
    }

    @Test
    fun blankPageFallsBackToEmptyRowRatioOneAndBook() {
        val width = 200
        val height = 280
        val blankPixels = IntArray(width * height) { WHITE }
        val sample = DetectReadingModeUseCase.extractPageSample(blankPixels, width = width, height = height)

        assertEquals(0f, sample.nonWhiteCoverage, 0.0001f)
        assertEquals(0f, sample.chromaticCoverage, 0.0001f)
        assertEquals(1f, sample.emptyHorizontalRowRatio, 0.0001f)
        assertEquals(0f, sample.midtoneRatio, 0.0001f)
        assertEquals(ReadingMode.BOOK, useCase.classify(listOf(sample)))
    }

    private fun createNovelPageGrid(width: Int, height: Int): IntArray {
        val pixels = IntArray(width * height) { WHITE }
        val leftMargin = (width * 0.14f).toInt()
        val rightMargin = (width * 0.86f).toInt()
        val topMargin = (height * 0.12f).toInt()
        val bottomMargin = (height * 0.88f).toInt()

        var y = topMargin
        while (y + 4 < bottomMargin) {
            // 4px tall text line with slight word-gap breaks, followed by 5px blank line spacing
            for (row in y until (y + 4)) {
                for (col in leftMargin until rightMargin) {
                    if ((col - leftMargin) % 15 < 11) {
                        pixels[row * width + col] = BLACK
                    }
                }
            }
            y += 9
        }
        return pixels
    }

    private fun createMangaPageGrid(width: Int, height: Int): IntArray {
        val pixels = IntArray(width * height) { WHITE }
        val panelLeft = 10
        val panelRight = width - 10
        val midY = height / 2

        // Upper panel: heavy screentone gray fill + dark frame border
        fillRect(pixels, width, panelLeft, 12, panelRight, midY - 4, color = argb(150, 150, 150))
        drawRectBorder(pixels, width, panelLeft, 12, panelRight, midY - 4, thickness = 3, color = BLACK)
        // Dark ink subject inside upper panel
        fillRect(pixels, width, left = 45, top = 30, right = 125, bottom = midY - 14, color = argb(30, 30, 30))

        // Lower panel: screentone + dense ink hatchwork, separated only by a 6px white gutter
        fillRect(pixels, width, panelLeft, midY + 4, panelRight, height - 12, color = argb(175, 175, 175))
        drawRectBorder(pixels, width, panelLeft, midY + 4, panelRight, height - 12, thickness = 3, color = BLACK)
        fillRect(pixels, width, left = 70, top = midY + 18, right = 165, bottom = height - 24, color = argb(25, 25, 25))

        return pixels
    }

    private fun fillRect(
        pixels: IntArray,
        stride: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        color: Int
    ) {
        val height = pixels.size / stride
        val clampedTop = top.coerceIn(0, height)
        val clampedBottom = bottom.coerceIn(0, height)
        val clampedLeft = left.coerceIn(0, stride)
        val clampedRight = right.coerceIn(0, stride)
        for (row in clampedTop until clampedBottom) {
            val rowOffset = row * stride
            for (col in clampedLeft until clampedRight) {
                pixels[rowOffset + col] = color
            }
        }
    }

    private fun drawRectBorder(
        pixels: IntArray,
        stride: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        thickness: Int,
        color: Int
    ) {
        fillRect(pixels, stride, left, top, right, top + thickness, color)
        fillRect(pixels, stride, left, bottom - thickness, right, bottom, color)
        fillRect(pixels, stride, left, top, left + thickness, bottom, color)
        fillRect(pixels, stride, right - thickness, top, right, bottom, color)
    }

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    companion object {
        private const val WHITE = -0x1
        private const val BLACK = -0x1000000
    }
}
