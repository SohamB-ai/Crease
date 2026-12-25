package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Test

class DetectReadingModeUseCaseTest {

    private val useCase = DetectReadingModeUseCase()

    @Test
    fun defaultsToBookWhenEmpty() {
        assertEquals(ReadingMode.BOOK, useCase.classify(emptyList()))
    }

    @Test
    fun detectsTallStripAsManhwa() {
        val samples = listOf(
            PageVisualSample(width = 800, height = 2400, meanSaturation = 0.05f, edgeDensity = 0.08f, nonWhiteRatio = 0.30f),
            PageVisualSample(width = 800, height = 2600, meanSaturation = 0.05f, edgeDensity = 0.08f, nonWhiteRatio = 0.30f)
        )
        assertEquals(ReadingMode.MANHWA, useCase.classify(samples))
    }

    @Test
    fun detectsFullColorTallPanelsAsManhwa() {
        val samples = listOf(
            PageVisualSample(width = 720, height = 1150, meanSaturation = 0.32f, edgeDensity = 0.14f, nonWhiteRatio = 0.65f),
            PageVisualSample(width = 720, height = 1150, meanSaturation = 0.35f, edgeDensity = 0.15f, nonWhiteRatio = 0.70f),
            PageVisualSample(width = 720, height = 1150, meanSaturation = 0.28f, edgeDensity = 0.13f, nonWhiteRatio = 0.62f)
        )
        assertEquals(ReadingMode.MANHWA, useCase.classify(samples))
    }

    @Test
    fun detectsGrayscaleLineworkAsManga() {
        val samples = listOf(
            PageVisualSample(width = 900, height = 1300, meanSaturation = 0.40f, edgeDensity = 0.18f, nonWhiteRatio = 0.70f),
            PageVisualSample(width = 900, height = 1300, meanSaturation = 0.02f, edgeDensity = 0.18f, nonWhiteRatio = 0.48f),
            PageVisualSample(width = 900, height = 1300, meanSaturation = 0.03f, edgeDensity = 0.16f, nonWhiteRatio = 0.45f)
        )
        assertEquals(ReadingMode.MANGA, useCase.classify(samples))
    }

    @Test
    fun detectsStandardProsePagesAsBook() {
        val samples = listOf(
            PageVisualSample(width = 600, height = 900, meanSaturation = 0.20f, edgeDensity = 0.10f, nonWhiteRatio = 0.40f),
            PageVisualSample(width = 600, height = 900, meanSaturation = 0.01f, edgeDensity = 0.05f, nonWhiteRatio = 0.16f),
            PageVisualSample(width = 600, height = 900, meanSaturation = 0.01f, edgeDensity = 0.06f, nonWhiteRatio = 0.18f)
        )
        assertEquals(ReadingMode.BOOK, useCase.classify(samples))
    }
}
