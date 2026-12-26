package com.crease.reader.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.crease.reader.R
import com.crease.reader.domain.engine.PdfAccessException
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.usecase.DetectReadingModeUseCase
import com.crease.reader.domain.usecase.PageVisualSample
import com.crease.reader.engine.archive.ZipArchiveReader
import com.crease.reader.engine.cbz.CbzEntryFilterAndSorter
import com.crease.reader.engine.cbz.CbzSampleSizeCalculator
import com.crease.reader.engine.epub.EpubLayoutSpec
import com.crease.reader.engine.epub.EpubParser
import com.crease.reader.engine.epub.EpubTextPaginator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Extracted cover thumbnail, page count, optional metadata, and sampled interior-page
 * visual summaries across PDF, CBZ, and EPUB documents.
 */
data class DocumentExtractionResult(
    val fileFormat: FileFormat,
    val totalPages: Int,
    val coverImagePath: String?,
    val pageSamples: List<PageVisualSample>,
    val extractedTitle: String? = null,
    val extractedAuthor: String? = null
)

/**
 * Extracts compressed 360px-wide WebP cover art into `filesDir/covers/{book_id}.webp`
 * and samples interior pages for reading-mode auto-detection across PDF, CBZ, and EPUB.
 */
@Singleton
class CoverCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safPermissionManager: SafPermissionManager
) {
    private val extractDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val coversDir: File
        get() = File(context.filesDir, "covers").apply { mkdirs() }

    suspend fun extractCoverAndSamples(
        uri: Uri,
        bookId: String
    ): DocumentExtractionResult = extractCoverAndMetadata(uri, bookId, FileFormat.PDF)

    suspend fun detectFormat(
        uri: Uri,
        metadata: SafDocumentMetadata
    ): FileFormat = withContext(extractDispatcher) {
        FileFormatDetector.detectFromNameAndMime(metadata.displayName, metadata.mimeType)?.let {
            return@withContext it
        }

        val isPdf = runCatching {
            safPermissionManager.openInputStream(uri)?.use { stream ->
                FileFormatDetector.hasPdfMagicHeader(stream)
            } ?: false
        }.getOrDefault(false)
        if (isPdf) return@withContext FileFormat.PDF

        val zipFormat = runCatching {
            val descriptor = safPermissionManager.openReadDescriptor(uri) ?: return@runCatching null
            openZipReader(uri, descriptor).use { reader ->
                FileFormatDetector.detectFromArchiveEntries(reader)
            }
        }.getOrNull()

        zipFormat ?: throw PdfAccessException(
            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
            "Unsupported file format for ${metadata.displayName}. Please select a PDF, CBZ, or EPUB file."
        )
    }

    suspend fun extractCoverAndMetadata(
        uri: Uri,
        bookId: String,
        format: FileFormat,
        fallbackTitle: String = "Untitled"
    ): DocumentExtractionResult = withContext(extractDispatcher) {
        when (format) {
            FileFormat.PDF -> extractPdf(uri, bookId)
            FileFormat.CBZ -> extractCbz(uri, bookId)
            FileFormat.EPUB -> extractEpub(uri, bookId, fallbackTitle)
        }
    }

    private fun extractPdf(uri: Uri, bookId: String): DocumentExtractionResult {
        val pfd = openDescriptorSafely(uri)
        var coverPath: String? = null
        try {
            return pfd.use { descriptor ->
                val renderer = try {
                    PdfRenderer(descriptor)
                } catch (e: SecurityException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.PASSWORD_PROTECTED,
                        "Password-protected PDFs aren't supported yet.",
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

                    coverPath = renderPdfPageOneWebp(activeRenderer, bookId)
                    val samples = samplePdfInteriorPages(activeRenderer, totalPages)

                    DocumentExtractionResult(
                        fileFormat = FileFormat.PDF,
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

    private fun extractCbz(uri: Uri, bookId: String): DocumentExtractionResult {
        val pfd = openDescriptorSafely(uri)
        var coverPath: String? = null
        try {
            return openZipReader(uri, pfd).use { reader ->
                val entries = CbzEntryFilterAndSorter.filterAndSort(reader.entries)
                if (entries.isEmpty()) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "This CBZ archive contains no readable comic images."
                    )
                }

                val coverEntry = entries.first()
                coverPath = decodeEntryToWebpCover(reader, coverEntry, bookId)

                val sampleIndices = selectSamplePageIndices(entries.size)
                val samples = ArrayList<PageVisualSample>(sampleIndices.size)
                for (index in sampleIndices) {
                    val entry = entries[index]
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    reader.openEntryStream(entry).use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    val rawW = boundsOpts.outWidth.coerceAtLeast(1)
                    val rawH = boundsOpts.outHeight.coerceAtLeast(1)
                    val sampleSize = CbzSampleSizeCalculator.calculateInSampleSize(
                        rawWidth = rawW,
                        rawHeight = rawH,
                        targetWidthPx = SAMPLE_TARGET_WIDTH_PX
                    )
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = reader.openEntryStream(entry).use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: continue
                    try {
                        val sampleW = SAMPLE_TARGET_WIDTH_PX.coerceAtMost(decoded.width.coerceAtLeast(1))
                        val sampleH = (sampleW.toFloat() * rawH / rawW)
                            .roundToInt()
                            .coerceIn(1, SAMPLE_MAX_HEIGHT_PX)
                        val scaled = Bitmap.createScaledBitmap(decoded, sampleW, sampleH, true)
                        try {
                            val pixels = IntArray(sampleW * sampleH)
                            scaled.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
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
                            if (scaled !== decoded) {
                                scaled.recycle()
                            }
                        }
                    } finally {
                        decoded.recycle()
                    }
                }

                DocumentExtractionResult(
                    fileFormat = FileFormat.CBZ,
                    totalPages = entries.size,
                    coverImagePath = coverPath,
                    pageSamples = samples
                )
            }
        } catch (e: PdfAccessException) {
            deleteCover(coverPath)
            throw e
        } catch (e: IOException) {
            deleteCover(coverPath)
            throw PdfAccessException(
                PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                "Couldn't open this CBZ archive — the file may be damaged.",
                e
            )
        } catch (t: Throwable) {
            deleteCover(coverPath)
            throw t
        }
    }

    private fun extractEpub(
        uri: Uri,
        bookId: String,
        fallbackTitle: String
    ): DocumentExtractionResult {
        val pfd = openDescriptorSafely(uri)
        var coverPath: String? = null
        try {
            return openZipReader(uri, pfd).use { reader ->
                val epub = EpubParser.parse(reader)
                if (epub.chapters.isEmpty()) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "This EPUB contains no readable chapters."
                    )
                }

                val coverEntry = epub.coverEntryPath?.let { reader.findEntry(it) }
                coverPath = if (coverEntry != null) {
                    decodeEntryToWebpCover(reader, coverEntry, bookId)
                } else {
                    renderTypographicEpubCover(
                        bookId = bookId,
                        title = epub.title ?: fallbackTitle,
                        author = epub.author
                    )
                }

                val estimatedPages = EpubTextPaginator.paginate(
                    chapters = epub.chapters,
                    viewportWidthDp = 390f,
                    viewportHeightDp = 800f,
                    fontSizeSp = EpubLayoutSpec.DEFAULT_FONT_SIZE_SP,
                    lineSpacingMultiplier = EpubLayoutSpec.DEFAULT_LINE_SPACING
                ).size.coerceAtLeast(1)

                DocumentExtractionResult(
                    fileFormat = FileFormat.EPUB,
                    totalPages = estimatedPages,
                    coverImagePath = coverPath,
                    pageSamples = emptyList(),
                    extractedTitle = epub.title,
                    extractedAuthor = epub.author
                )
            }
        } catch (e: PdfAccessException) {
            deleteCover(coverPath)
            throw e
        } catch (e: IOException) {
            deleteCover(coverPath)
            throw PdfAccessException(
                PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                "Couldn't open this EPUB file — the archive may be damaged.",
                e
            )
        } catch (t: Throwable) {
            deleteCover(coverPath)
            if (t is IllegalStateException) {
                throw PdfAccessException(
                    PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                    "Couldn't parse this EPUB structure.",
                    t
                )
            }
            throw t
        }
    }

    private fun openZipReader(
        uri: Uri,
        descriptor: android.os.ParcelFileDescriptor
    ): ZipArchiveReader {
        val fis = try {
            FileInputStream(descriptor.fileDescriptor)
        } catch (t: Throwable) {
            runCatching { descriptor.close() }
            throw t
        }
        return ZipArchiveReader.open(
            fileChannel = fis.channel,
            ownedCloseables = listOf(fis, descriptor),
            streamFallback = { safPermissionManager.openInputStream(uri) }
        )
    }

    private fun openDescriptorSafely(uri: Uri) = try {
        safPermissionManager.openReadDescriptor(uri)
            ?: throw PdfAccessException(
                PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                "Unable to open document descriptor for $uri"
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
            "File not found at $uri",
            e
        )
    }

    fun deleteCover(coverPath: String?) {
        if (coverPath.isNullOrBlank()) return
        runCatching {
            val file = File(coverPath)
            if (file.exists()) file.delete()
        }
    }

    private fun decodeEntryToWebpCover(
        reader: ZipArchiveReader,
        entry: com.crease.reader.engine.archive.ZipEntryMeta,
        bookId: String
    ): String? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        reader.openEntryStream(entry).use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val sampleSize = CbzSampleSizeCalculator.calculateInSampleSize(
            rawWidth = rawW,
            rawHeight = rawH,
            targetWidthPx = COVER_TARGET_WIDTH_PX
        )
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = reader.openEntryStream(entry).use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        return try {
            val targetH = (COVER_TARGET_WIDTH_PX.toFloat() * rawH / rawW)
                .roundToInt()
                .coerceIn(1, COVER_MAX_HEIGHT_PX)
            val scaled = Bitmap.createScaledBitmap(decoded, COVER_TARGET_WIDTH_PX, targetH, true)
            try {
                writeBitmapAsWebp(scaled, bookId)
            } finally {
                if (scaled !== decoded) scaled.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }

    private fun renderTypographicEpubCover(
        bookId: String,
        title: String,
        author: String?
    ): String? {
        val width = COVER_TARGET_WIDTH_PX
        val height = 520
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(255, 251, 242))

            // Warm Marigold spine accent band
            val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 183, 3)
            }
            canvas.drawRect(0f, 0f, 28f, height.toFloat(), spinePaint)

            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(35, 29, 26)
                strokeWidth = 3f
            }
            canvas.drawLine(28f, 0f, 28f, height.toFloat(), rulePaint)

            val boldTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.bricolage_grotesque_bold)
            }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            val regularTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.bricolage_grotesque_regular)
            }.getOrNull() ?: Typeface.SANS_SERIF

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(35, 29, 26)
                textSize = 34f
                typeface = boldTypeface
            }
            val titleLayout = StaticLayout.Builder
                .obtain(title.ifBlank { "Untitled" }, 0, title.ifBlank { "Untitled" }.length, titlePaint, width - 84)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.15f)
                .setMaxLines(5)
                .build()

            canvas.save()
            canvas.translate(54f, 88f)
            titleLayout.draw(canvas)
            canvas.restore()

            if (!author.isNullOrBlank()) {
                val authorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(107, 94, 87)
                    textSize = 20f
                    typeface = regularTypeface
                }
                val authorLayout = StaticLayout.Builder
                    .obtain(author, 0, author.length, authorPaint, width - 84)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(2)
                    .build()
                canvas.save()
                canvas.translate(54f, 96f + titleLayout.height + 20f)
                authorLayout.draw(canvas)
                canvas.restore()
            }

            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(107, 94, 87)
                textSize = 16f
                typeface = boldTypeface
            }
            canvas.drawText("EPUB", 54f, height - 42f, badgePaint)

            writeBitmapAsWebp(bitmap, bookId)
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderPdfPageOneWebp(renderer: PdfRenderer, bookId: String): String? {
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
                return writeBitmapAsWebp(bitmap, bookId)
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun writeBitmapAsWebp(bitmap: Bitmap, bookId: String): String {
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
    }

    private fun samplePdfInteriorPages(renderer: PdfRenderer, totalPages: Int): List<PageVisualSample> {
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
