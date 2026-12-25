package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.ReadingMode
import javax.inject.Inject

/**
 * Lightweight visual summary extracted from pages 1-3 of an imported PDF.
 */
data class PageVisualSample(
    val width: Int,
    val height: Int,
    val meanSaturation: Float,
    val edgeDensity: Float,
    val nonWhiteRatio: Float
) {
    val aspectRatio: Float
        get() = if (width > 0) height.toFloat() / width.toFloat() else 1f
}

/**
 * Classifies an imported PDF as BOOK, MANGA, or MANHWA based on TRD 2.3.E heuristics.
 */
class DetectReadingModeUseCase @Inject constructor() {

    fun classify(samples: List<PageVisualSample>): ReadingMode {
        if (samples.isEmpty()) return ReadingMode.BOOK

        val avgAspectRatio = samples.map { it.aspectRatio }.average().toFloat()
        if (avgAspectRatio > MANHWA_TALL_ASPECT_THRESHOLD) {
            return ReadingMode.MANHWA
        }

        val contentSamples = if (samples.size > 1) samples.drop(1) else samples
        val avgSaturation = contentSamples.map { it.meanSaturation }.average().toFloat()
        val avgEdgeDensity = contentSamples.map { it.edgeDensity }.average().toFloat()
        val avgNonWhiteRatio = contentSamples.map { it.nonWhiteRatio }.average().toFloat()

        // Full-color image-dominant tall/borderless panels -> Manhwa
        if (
            avgSaturation >= COLOR_SATURATION_THRESHOLD &&
            avgNonWhiteRatio >= IMAGE_DOMINANCE_THRESHOLD &&
            avgAspectRatio >= MANHWA_COLOR_PANEL_ASPECT_MIN
        ) {
            return ReadingMode.MANHWA
        }

        // Grayscale image-dominant / high-edge-density comic linework -> Manga
        if (
            avgSaturation < GRAYSCALE_SATURATION_MAX &&
            (avgEdgeDensity >= MANGA_EDGE_DENSITY_THRESHOLD || avgNonWhiteRatio >= MANGA_INK_COVERAGE_THRESHOLD)
        ) {
            return ReadingMode.MANGA
        }

        return ReadingMode.BOOK
    }

    companion object {
        const val MANHWA_TALL_ASPECT_THRESHOLD = 2.2f
        const val MANHWA_COLOR_PANEL_ASPECT_MIN = 1.45f
        const val COLOR_SATURATION_THRESHOLD = 0.18f
        const val IMAGE_DOMINANCE_THRESHOLD = 0.35f
        const val GRAYSCALE_SATURATION_MAX = 0.12f
        const val MANGA_EDGE_DENSITY_THRESHOLD = 0.11f
        const val MANGA_INK_COVERAGE_THRESHOLD = 0.42f
    }
}
