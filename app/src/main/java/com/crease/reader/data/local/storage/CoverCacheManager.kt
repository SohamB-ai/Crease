package com.crease.reader.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import com.crease.reader.domain.engine.PdfAccessException
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.domain.usecase.DetectReadingModeUseCase
import com.crease.reader.domain.usecase.PageVisualSample
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Extracted Page 1 WebP thumbnail and sampled interior-page visual summaries for auto-detection.
 */
data class PdfExtractionResult(
    val totalPages: Int,
    val coverImagePath: String?,
    val pageSamples: List<PageVisualSample>
)

/**
 * Extracts compressed 360px-wide WebP cover art into `filesDir/covers/{book_id}.webp`
 * and samples interior pages for reading-mode auto-detection, closing PdfRenderer safely on completion.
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
        val pfd = try {
            safPermissionManager.openReadDescriptor(uri)
                ?: throw PdfAccessException(
                    PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                    "Unable to open PDF descriptor for $uri"
                )
        } catch (e: PdfAccessException) {
            throw e
        } catch (e: SecurityException) {
            throw PdfAccessException(
                PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                "Missing read permission for $uri",
                e
            )
        } catch (e: FileNotFoundException) {
            throw PdfAccessException(
                PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                "PDF file not found at $uri",
                e
            )
        }

        var coverPath: String? = null
        try {
            pfd.use { descriptor ->
                val renderer = try {
                    PdfRenderer(descriptor)
                } catch (e: SecurityException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.PASSWORD_PROTECTED,
                        "Password-protected PDFs aren't supported in v1 yet.",
                        e
                    )
                } catch (e: IOException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "Couldn't open this PDF — the file may be damaged.",
                        e
                    )
                } catch (e: IllegalArgumentException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "Couldn't open this PDF — invalid document structure.",
                        e
                    )
                }

                renderer.use { activeRenderer ->
                    val totalPages = activeRenderer.pageCount
                    if (totalPages <= 0) {
                        throw PdfAccessException(
                            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                            "This PDF has no readable pages."
                        )
                    }

                    coverPath = renderPageOneWebp(activeRenderer, bookId)
                    val samples = sampleInteriorPages(activeRenderer, totalPages)

                    PdfExtractionResult(
                        totalPages = totalPages,
                        coverImagePath = coverPath,
                        pageSamples = samples
                    )
                }
            }
        } catch (t: Throwable) {
            deleteCover(coverPath)
            throw t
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

    private fun sampleInteriorPages(renderer: PdfRenderer, totalPages: Int): List<PageVisualSample> {
        val pageIndices = selectSamplePageIndices(totalPages)
        val samples = ArrayList<PageVisualSample>(pageIndices.size)
        for (index in pageIndices) {
            renderer.openPage(index).use { page ->
                val rawW = page.width.coerceAtLeast(1)
                val rawH = page.height.coerceAtLeast(1)
                val sampleW = SAMPLE_TARGET_WIDTH_PX
                val sampleH = (sampleW.toFloat() * rawH / rawW)
                    .roundToInt()
                    .coerceIn(1, SAMPLE_MAX_HEIGHT_PX)

                val bitmap = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val pixels = IntArray(sampleW * sampleH)
                    bitmap.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
                    samples.add(
                        DetectReadingModeUseCase.extractPageSample(
                            pixels = pixels,
                            width = sampleW,
                            height = sampleH,
                            originalWidth = rawW,
                            originalHeight = rawH
                        )
                    )
                } finally {
                    bitmap.recycle()
                }
            }
        }
        return samples
    }

    companion object {
        private const val COVER_TARGET_WIDTH_PX = 360
        private const val COVER_MAX_HEIGHT_PX = 960
        private const val COVER_WEBP_QUALITY = 85
        private const val SAMPLE_TARGET_WIDTH_PX = 200
        private const val SAMPLE_MAX_HEIGHT_PX = 4096
        private const val MAX_SHORT_BOOK_SAMPLES = 4
        private val INTERIOR_SAMPLE_FRACTIONS = floatArrayOf(0.20f, 0.35f, 0.50f, 0.65f)

        internal fun selectSamplePageIndices(totalPages: Int): List<Int> = when {
            totalPages <= 0 -> emptyList()
            totalPages == 1 -> listOf(0)
            totalPages < 8 -> (1 until totalPages).take(MAX_SHORT_BOOK_SAMPLES)
            else -> INTERIOR_SAMPLE_FRACTIONS
                .map { fraction -> (totalPages * fraction).roundToInt().coerceIn(0, totalPages - 1) }
                .distinct()
        }
    }
}
