package com.crease.reader.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import com.crease.reader.domain.usecase.PageVisualSample
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Extracted Page 1 WebP thumbnail and pages 1-3 visual samples for auto-detection.
 */
data class PdfExtractionResult(
    val totalPages: Int,
    val coverImagePath: String?,
    val pageSamples: List<PageVisualSample>
)

/**
 * Extracts compressed 360px-wide WebP cover art into `filesDir/covers/{book_id}.webp`
 * and samples pages 1-3 for reading-mode auto-detection, closing PdfRenderer safely on completion.
 */
@Singleton
class CoverCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safPermissionManager: SafPermissionManager
) {
    private val pdfExtractDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val coversDir: File
        get() = File(context.filesDir, "covers").apply { mkdirs() }

    suspend fun extractCoverAndSamples(
        uri: Uri,
        bookId: String
    ): PdfExtractionResult = withContext(pdfExtractDispatcher) {
        val pfd = safPermissionManager.openReadDescriptor(uri)
            ?: error("Unable to open PDF descriptor for $uri")

        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val totalPages = renderer.pageCount
                if (totalPages <= 0) {
                    return@withContext PdfExtractionResult(
                        totalPages = 0,
                        coverImagePath = null,
                        pageSamples = emptyList()
                    )
                }

                val coverPath = renderPageOneWebp(renderer, bookId)
                val samples = sampleInitialPages(renderer, minOf(3, totalPages))

                PdfExtractionResult(
                    totalPages = totalPages,
                    coverImagePath = coverPath,
                    pageSamples = samples
                )
            }
        }
    }

    fun deleteCover(coverPath: String?) {
        if (coverPath.isNullOrBlank()) return
        runCatching {
            val file = File(coverPath)
            if (file.exists()) file.delete()
        }
    }

    private fun renderPageOneWebp(renderer: PdfRenderer, bookId: String): String? {
        renderer.openPage(0).use { page ->
            val safePageWidth = page.width.coerceAtLeast(1)
            val safePageHeight = page.height.coerceAtLeast(1)
            val targetWidth = COVER_TARGET_WIDTH_PX
            val targetHeight = (targetWidth.toFloat() * safePageHeight / safePageWidth)
                .roundToInt()
                .coerceIn(1, COVER_MAX_HEIGHT_PX)

            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val outputFile = File(coversDir, "$bookId.webp")
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }

                FileOutputStream(outputFile).use { out ->
                    bitmap.compress(format, COVER_WEBP_QUALITY, out)
                }
                return outputFile.absolutePath
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun sampleInitialPages(renderer: PdfRenderer, count: Int): List<PageVisualSample> {
        val samples = ArrayList<PageVisualSample>(count)
        for (index in 0 until count) {
            renderer.openPage(index).use { page ->
                val rawW = page.width.coerceAtLeast(1)
                val rawH = page.height.coerceAtLeast(1)
                val scale = (SAMPLE_MAX_DIMENSION.toFloat() / maxOf(rawW, rawH).toFloat()).coerceAtMost(1f)
                val sampleW = (rawW * scale).roundToInt().coerceAtLeast(24)
                val sampleH = (rawH * scale).roundToInt().coerceAtLeast(24)

                val bitmap = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    samples.add(analyzeBitmap(bitmap, rawW, rawH))
                } finally {
                    bitmap.recycle()
                }
            }
        }
        return samples
    }

    private fun analyzeBitmap(bitmap: Bitmap, originalWidth: Int, originalHeight: Int): PageVisualSample {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        val hsv = FloatArray(3)
        var nonWhiteCount = 0
        var saturationSum = 0f

        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = (r * 299 + g * 587 + b * 114) / 1000
            luma[i] = y

            if (y < 242) {
                nonWhiteCount++
                Color.RGBToHSV(r, g, b, hsv)
                saturationSum += hsv[1]
            }
        }

        var edgeCount = 0
        val totalInterior = ((w - 1) * (h - 1)).coerceAtLeast(1)
        for (row in 0 until h - 1) {
            val rowOffset = row * w
            for (col in 0 until w - 1) {
                val idx = rowOffset + col
                val cur = luma[idx]
                val dx = abs(cur - luma[idx + 1])
                val dy = abs(cur - luma[idx + w])
                if (dx + dy >= EDGE_GRADIENT_THRESHOLD) {
                    edgeCount++
                }
            }
        }

        val totalPixels = pixels.size.coerceAtLeast(1)
        val nonWhiteRatio = nonWhiteCount.toFloat() / totalPixels.toFloat()
        val meanSaturation = if (nonWhiteCount > 0) saturationSum / nonWhiteCount.toFloat() else 0f
        val edgeDensity = edgeCount.toFloat() / totalInterior.toFloat()

        return PageVisualSample(
            width = originalWidth,
            height = originalHeight,
            meanSaturation = meanSaturation,
            edgeDensity = edgeDensity,
            nonWhiteRatio = nonWhiteRatio
        )
    }

    companion object {
        private const val COVER_TARGET_WIDTH_PX = 360
        private const val COVER_MAX_HEIGHT_PX = 960
        private const val COVER_WEBP_QUALITY = 85
        private const val SAMPLE_MAX_DIMENSION = 160
        private const val EDGE_GRADIENT_THRESHOLD = 48
    }
}
