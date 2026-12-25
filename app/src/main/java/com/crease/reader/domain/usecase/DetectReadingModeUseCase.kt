package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReadingMode
import javax.inject.Inject

/**
 * Lightweight visual summary extracted from sampled interior pages of an imported PDF.
 */
data class PageVisualSample(
    val width: Int,
    val height: Int,
    val nonWhiteCoverage: Float,
    val chromaticCoverage: Float,
    val emptyHorizontalRowRatio: Float,
    val midtoneRatio: Float
) {
    val aspectRatio: Float
        get() = if (width > 0) height.toFloat() / width.toFloat() else 1f
}

/**
 * Classifies an imported PDF as BOOK, MANGA, or MANHWA from interior-page visual signals.
 */
class DetectReadingModeUseCase @Inject constructor() {

    fun classify(samples: List<PageVisualSample>): ReadingMode =
        classify(samples = samples, fileFormat = FileFormat.PDF)

    fun classify(samples: List<PageVisualSample>, fileFormat: FileFormat): ReadingMode {
        if (fileFormat == FileFormat.EPUB) return ReadingMode.BOOK

        if (samples.isEmpty()) {
            return if (fileFormat == FileFormat.CBZ) ReadingMode.MANGA else ReadingMode.BOOK
        }

        val count = samples.size.toFloat()
        val avgAspectRatio = samples.sumOf { it.aspectRatio.toDouble() }.toFloat() / count
        val avgChromaticCoverage = samples.sumOf { it.chromaticCoverage.toDouble() }.toFloat() / count
        val avgNonWhiteCoverage = samples.sumOf { it.nonWhiteCoverage.toDouble() }.toFloat() / count
        val avgEmptyHorizontalRowRatio = samples.sumOf { it.emptyHorizontalRowRatio.toDouble() }.toFloat() / count
        val avgMidtoneRatio = samples.sumOf { it.midtoneRatio.toDouble() }.toFloat() / count

        // Vertical scroll strips or full-color image-dominant comics -> Manhwa
        if (
            avgAspectRatio > MANHWA_ASPECT_RATIO_THRESHOLD ||
            (avgChromaticCoverage > MANHWA_CHROMATIC_COVERAGE_THRESHOLD &&
                avgNonWhiteCoverage > MANHWA_NON_WHITE_COVERAGE_THRESHOLD)
        ) {
            return ReadingMode.MANHWA
        }

        if (fileFormat == FileFormat.CBZ) {
            return ReadingMode.MANGA
        }

        // Dense ink / screentone grayscale pages with continuous vertical panel fill -> Manga
        if (
            (avgNonWhiteCoverage >= MANGA_HIGH_INK_COVERAGE_THRESHOLD ||
                (avgNonWhiteCoverage >= MANGA_INK_WITH_MIDTONE_COVERAGE_THRESHOLD &&
                    avgMidtoneRatio >= MANGA_MIDTONE_RATIO_THRESHOLD)) &&
            avgEmptyHorizontalRowRatio < MANGA_MAX_EMPTY_ROW_RATIO
        ) {
            return ReadingMode.MANGA
        }

        return ReadingMode.BOOK
    }

    companion object {
        const val WHITE_LUMA_THRESHOLD = 230
        const val CHROMA_DIFF_THRESHOLD = 25
        const val MIDTONE_LUMA_MIN = 80
        const val MIDTONE_LUMA_MAX = 215
        const val EMPTY_ROW_WHITE_RATIO = 0.96f

        const val MANHWA_ASPECT_RATIO_THRESHOLD = 2.0f
        const val MANHWA_CHROMATIC_COVERAGE_THRESHOLD = 0.15f
        const val MANHWA_NON_WHITE_COVERAGE_THRESHOLD = 0.35f

        const val MANGA_HIGH_INK_COVERAGE_THRESHOLD = 0.24f
        const val MANGA_INK_WITH_MIDTONE_COVERAGE_THRESHOLD = 0.18f
        const val MANGA_MIDTONE_RATIO_THRESHOLD = 0.12f
        const val MANGA_MAX_EMPTY_ROW_RATIO = 0.18f

        /**
         * Pure-Kotlin pixel analyzer operating on ARGB_8888 pixel grids so both Android
         * PDF rendering and JVM unit tests execute the exact same signal extraction logic.
         */
        fun extractPageSample(
            pixels: IntArray,
            width: Int,
            height: Int,
            originalWidth: Int = width,
            originalHeight: Int = height
        ): PageVisualSample {
            if (width <= 0 || height <= 0 || pixels.size < width * height) {
                return PageVisualSample(
                    width = originalWidth,
                    height = originalHeight,
                    nonWhiteCoverage = 0f,
                    chromaticCoverage = 0f,
                    emptyHorizontalRowRatio = 1f,
                    midtoneRatio = 0f
                )
            }

            var nonWhiteCount = 0
            var chromaticCount = 0
            var midtoneCount = 0
            var firstNonWhiteRow = -1
            var lastNonWhiteRow = -1
            val rowWhiteCounts = IntArray(height)

            for (row in 0 until height) {
                val rowOffset = row * width
                var rowWhite = 0
                for (col in 0 until width) {
                    val argb = pixels[rowOffset + col]
                    val r = (argb ushr 16) and 0xFF
                    val g = (argb ushr 8) and 0xFF
                    val b = argb and 0xFF

                    val luma = (r * 299 + g * 587 + b * 114) / 1000
                    if (luma < WHITE_LUMA_THRESHOLD) {
                        nonWhiteCount++
                    } else {
                        rowWhite++
                    }

                    if (luma in MIDTONE_LUMA_MIN..MIDTONE_LUMA_MAX) {
                        midtoneCount++
                    }

                    val chroma = maxOf(r, g, b) - minOf(r, g, b)
                    if (chroma > CHROMA_DIFF_THRESHOLD) {
                        chromaticCount++
                    }
                }

                rowWhiteCounts[row] = rowWhite
                if (rowWhite < width) {
                    if (firstNonWhiteRow == -1) {
                        firstNonWhiteRow = row
                    }
                    lastNonWhiteRow = row
                }
            }

            val emptyHorizontalRowRatio = if (firstNonWhiteRow == -1) {
                1f
            } else {
                var emptyRows = 0
                val contentRowCount = (lastNonWhiteRow - firstNonWhiteRow + 1).coerceAtLeast(1)
                val widthFloat = width.toFloat()
                for (row in firstNonWhiteRow..lastNonWhiteRow) {
                    if (rowWhiteCounts[row].toFloat() / widthFloat > EMPTY_ROW_WHITE_RATIO) {
                        emptyRows++
                    }
                }
                emptyRows.toFloat() / contentRowCount.toFloat()
            }

            val totalPixels = (width * height).toFloat()
            return PageVisualSample(
                width = originalWidth,
                height = originalHeight,
                nonWhiteCoverage = nonWhiteCount.toFloat() / totalPixels,
                chromaticCoverage = chromaticCount.toFloat() / totalPixels,
                emptyHorizontalRowRatio = emptyHorizontalRowRatio,
                midtoneRatio = midtoneCount.toFloat() / totalPixels
            )
        }
    }
}
