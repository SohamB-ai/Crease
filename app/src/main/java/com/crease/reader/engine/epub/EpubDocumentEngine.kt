package com.crease.reader.engine.epub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.domain.engine.PdfAccessException
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.engine.archive.ZipArchiveReader
import com.crease.reader.engine.pdf.PageBitmapLruCache
import com.crease.reader.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Viewport & typography configuration controlling EPUB StaticLayout pagination.
 */
data class EpubLayoutSpec(
    val viewportWidthPx: Int = DEFAULT_VIEWPORT_WIDTH_PX,
    val viewportHeightPx: Int = DEFAULT_VIEWPORT_HEIGHT_PX,
    val density: Float = DEFAULT_DENSITY,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val lineSpacingMultiplier: Float = DEFAULT_LINE_SPACING
) {
    val safeWidthPx: Int get() = viewportWidthPx.coerceIn(480, 2160)
    val safeHeightPx: Int get() = viewportHeightPx.coerceIn(640, 3840)
    val safeDensity: Float get() = density.coerceIn(1f, 5f)
    val safeFontSizeSp: Float get() = fontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
    val safeLineSpacing: Float get() = lineSpacingMultiplier.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING)

    val aspectRatio: Float
        get() = safeWidthPx.toFloat() / safeHeightPx.toFloat()

    val layoutSignature: String
        get() = "${safeWidthPx}x${safeHeightPx}_f${(safeFontSizeSp * 10).roundToInt()}_l${(safeLineSpacing * 100).roundToInt()}"

    companion object {
        const val DEFAULT_VIEWPORT_WIDTH_PX = 1080
        const val DEFAULT_VIEWPORT_HEIGHT_PX = 2200
        const val DEFAULT_DENSITY = 2.75f
        const val DEFAULT_FONT_SIZE_SP = 18f
        const val DEFAULT_LINE_SPACING = 1.45f
        const val MIN_FONT_SIZE_SP = 13f
        const val MAX_FONT_SIZE_SP = 28f
        const val MIN_LINE_SPACING = 1.15f
        const val MAX_LINE_SPACING = 2.0f
    }
}

/**
 * Pure offline [DocumentEngine] for `.epub` files powered by [EpubParser] and Android [StaticLayout].
 *
 * Renders crisp editorial text pages onto pure white offscreen [Bitmap]s so EPUB books
 * inherit 3D AGSL Page Curl, [com.crease.reader.engine.visual.BlueLightMatrixFactory] presets,
 * Kelvin warmth, Paper Grain, and Spine Shadow automatically — zero `WebView`, zero network.
 */
class EpubDocumentEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bitmapCache: PageBitmapLruCache
) : DocumentEngine {

    private data class BuiltChapter(
        val title: String,
        val spannable: SpannableStringBuilder,
        val layout: StaticLayout,
        val globalCharStart: Int
    )

    private data class PageSlice(
        val chapterIndex: Int,
        val startLine: Int,
        val endLine: Int,
        val topY: Int,
        val globalCharOffset: Int
    )

    private val epubDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val engineMutex = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + epubDispatcher)

    private var activeBookId: String? = null
    private var bookData: EpubBookData? = null
    private var layoutSpec: EpubLayoutSpec = EpubLayoutSpec()
    private var builtChapters: List<BuiltChapter> = emptyList()
    private var pageSlices: List<PageSlice> = emptyList()
    private var totalCharacters: Int = 1
    private var prefetchJob: Job? = null

    override suspend fun open(uri: Uri) {
        cancelPrefetch()
        withContext(epubDispatcher) {
            engineMutex.withLock {
                closeLocked()

                val descriptor = try {
                    context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw PdfAccessException(
                            PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                            "Unable to open EPUB file descriptor for $uri"
                        )
                } catch (e: PdfAccessException) {
                    throw e
                } catch (e: SecurityException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "Missing persisted read permission for $uri",
                        e
                    )
                } catch (e: FileNotFoundException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "EPUB file not found at $uri",
                        e
                    )
                } catch (e: IllegalArgumentException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "Invalid EPUB URI $uri",
                        e
                    )
                }

                try {
                    val fis = FileInputStream(descriptor.fileDescriptor)
                    val parsed = ZipArchiveReader.open(
                        fileChannel = fis.channel,
                        ownedCloseables = listOf(fis, descriptor),
                        streamFallback = { context.contentResolver.openInputStream(uri) }
                    ).use { reader ->
                        EpubParser.parse(reader)
                    }
                    if (parsed.chapters.isEmpty()) {
                        throw PdfAccessException(
                            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                            "This EPUB contains no readable chapters."
                        )
                    }
                    activeBookId = PdfDocumentEngine.computeBookCacheId(uri)
                    bookData = parsed
                    rebuildPaginationLocked()
                } catch (e: PdfAccessException) {
                    throw e
                } catch (e: IOException) {
                    runCatching { descriptor.close() }
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "Couldn't open this EPUB archive — the file may be damaged.",
                        e
                    )
                } catch (t: Throwable) {
                    runCatching { descriptor.close() }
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
        }
    }

    /**
     * Re-paginates when viewport size or user font/line-spacing preferences change, mapping
     * [anchorPageIndex] onto the closest new page index containing the same reading position.
     */
    suspend fun updateLayoutAndRemapPage(
        newSpec: EpubLayoutSpec,
        anchorPageIndex: Int
    ): Pair<Int, Int>? {
        return withContext(epubDispatcher) {
            engineMutex.withLock {
                val activeData = bookData ?: return@withLock null
                if (newSpec.layoutSignature == layoutSpec.layoutSignature && pageSlices.isNotEmpty()) {
                    return@withLock null
                }
                val oldOffset = pageSlices
                    .getOrNull(anchorPageIndex.coerceIn(0, (pageSlices.size - 1).coerceAtLeast(0)))
                    ?.globalCharOffset
                    ?: 0
                val oldTotalChars = totalCharacters.coerceAtLeast(1)
                val progressRatio = oldOffset.toFloat() / oldTotalChars.toFloat()

                layoutSpec = newSpec
                if (activeData.chapters.isNotEmpty()) {
                    rebuildPaginationLocked()
                }
                val newTotalPages = pageSlices.size.coerceAtLeast(1)
                val targetChar = (progressRatio * totalCharacters).roundToInt()
                val mappedPage = pageSlices
                    .indexOfLast { it.globalCharOffset <= targetChar }
                    .coerceIn(0, newTotalPages - 1)
                newTotalPages to mappedPage
            }
        }
    }

    override suspend fun getPageCount(): Int {
        return withContext(epubDispatcher) {
            engineMutex.withLock {
                if (bookData == null) throw IllegalStateException("EpubDocumentEngine is not open")
                pageSlices.size
            }
        }
    }

    override suspend fun getPageAspectRatio(pageIndex: Int): Float {
        return withContext(epubDispatcher) {
            engineMutex.withLock {
                if (bookData == null) throw IllegalStateException("EpubDocumentEngine is not open")
                validatePageIndex(pageIndex)
                layoutSpec.aspectRatio
            }
        }
    }

    override suspend fun renderPage(request: PageRenderRequest): Bitmap {
        cancelPrefetch()

        val bookId = activeBookId ?: throw IllegalStateException("EpubDocumentEngine is not open")
        val normalizedWidth = request.targetWidthPx.coerceAtLeast(1)
        val safeConfig = if (request.bitmapConfig == Bitmap.Config.RGB_565) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }
        val normalizedRequest = request.copy(
            targetWidthPx = normalizedWidth,
            bitmapConfig = safeConfig
        )
        val scopedBookId = "${bookId}_${layoutSpec.layoutSignature}"
        val cacheKey = PageBitmapLruCache.cacheKey(
            bookId = scopedBookId,
            pageIndex = normalizedRequest.pageIndex,
            width = normalizedRequest.targetWidthPx,
            cropped = normalizedRequest.applyAutoCrop,
            config = normalizedRequest.bitmapConfig
        )

        val bitmap = bitmapCache.get(cacheKey)
            ?: renderPageInternal(bookId, scopedBookId, cacheKey, normalizedRequest)
        if (normalizedRequest.prefetchNeighbors) {
            schedulePrefetch(bookId, scopedBookId, normalizedRequest)
        }
        return bitmap
    }

    override suspend fun close() {
        cancelPrefetch()
        prefetchScope.coroutineContext.cancelChildren()
        withContext(NonCancellable + epubDispatcher) {
            engineMutex.withLock {
                closeLocked()
            }
        }
    }

    private suspend fun renderPageInternal(
        rawBookId: String,
        scopedBookId: String,
        cacheKey: String,
        request: PageRenderRequest
    ): Bitmap = withContext(epubDispatcher) {
        ensureActive()
        engineMutex.withLock {
            ensureActive()
            bitmapCache.get(cacheKey)?.let { return@withLock it }

            if (activeBookId != rawBookId || bookData == null) {
                throw IllegalStateException("EpubDocumentEngine is not open or switched")
            }
            validatePageIndex(request.pageIndex)

            val slice = pageSlices[request.pageIndex]
            val chapter = builtChapters[slice.chapterIndex]
            val spec = layoutSpec
            val destWidth = request.targetWidthPx
            val destHeight = (destWidth.toFloat() / spec.aspectRatio).roundToInt().coerceIn(1, 4096)
            val scale = destWidth.toFloat() / spec.safeWidthPx.toFloat()

            val bitmap = Bitmap.createBitmap(destWidth, destHeight, request.bitmapConfig)
            try {
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)

                canvas.save()
                canvas.scale(scale, scale)

                val marginX = horizontalMarginPx(spec)
                val headerTopY = headerBaselineY(spec)
                val contentTopY = topMarginPx(spec)
                val sliceBottomY = chapter.layout.getLineBottom(slice.endLine)
                val sliceHeight = (sliceBottomY - slice.topY).coerceAtLeast(1)

                val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(118, 108, 96)
                    textSize = (11f * spec.safeDensity)
                    typeface = Typeface.SERIF
                }

                // Running chapter header
                val maxHeaderWidth = (spec.safeWidthPx - marginX * 2f).coerceAtLeast(60f)
                val trimmedTitle = ellipsizeText(chapter.title, metaPaint, maxHeaderWidth)
                canvas.drawText(trimmedTitle, marginX, headerTopY, metaPaint)

                // Body slice rendered from StaticLayout without clipping half-lines
                canvas.save()
                canvas.clipRect(
                    marginX,
                    contentTopY,
                    spec.safeWidthPx - marginX,
                    contentTopY + sliceHeight
                )
                canvas.translate(marginX, contentTopY - slice.topY)
                chapter.layout.draw(canvas)
                canvas.restore()

                // Page footer
                val footerText = "${request.pageIndex + 1} / ${pageSlices.size}"
                val footerWidth = metaPaint.measureText(footerText)
                val footerY = spec.safeHeightPx - footerBottomOffsetPx(spec)
                canvas.drawText(footerText, (spec.safeWidthPx - footerWidth) * 0.5f, footerY, metaPaint)

                canvas.restore()

                bitmapCache.put(cacheKey, bitmap)
                bitmap
            } catch (t: Throwable) {
                bitmap.recycle()
                throw t
            }
        }
    }

    private fun rebuildPaginationLocked() {
        val data = bookData ?: return
        val spec = layoutSpec
        val marginX = horizontalMarginPx(spec)
        val topMargin = topMarginPx(spec)
        val bottomMargin = bottomMarginPx(spec)
        val contentWidth = (spec.safeWidthPx - (marginX * 2f)).roundToInt().coerceAtLeast(120)
        val contentHeight = (spec.safeHeightPx - topMargin - bottomMargin).roundToInt().coerceAtLeast(160)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(22, 20, 18)
            textSize = spec.safeFontSizeSp * spec.safeDensity
            typeface = Typeface.SERIF
        }

        val chapters = ArrayList<BuiltChapter>(data.chapters.size)
        val slices = ArrayList<PageSlice>()
        var runningChars = 0

        data.chapters.forEachIndexed { chapterIndex, chapter ->
            val builder = buildChapterSpannable(chapter, spec)
            val layout = StaticLayout.Builder
                .obtain(builder, 0, builder.length, textPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, spec.safeLineSpacing)
                .setIncludePad(false)
                .build()

            val built = BuiltChapter(
                title = chapter.title,
                spannable = builder,
                layout = layout,
                globalCharStart = runningChars
            )
            chapters.add(built)

            val lineCount = layout.lineCount
            var startLine = 0
            while (startLine < lineCount) {
                val pageTopY = layout.getLineTop(startLine)
                var endLine = startLine
                while (endLine + 1 < lineCount &&
                    (layout.getLineBottom(endLine + 1) - pageTopY) <= contentHeight
                ) {
                    endLine++
                }
                val charOffset = runningChars + layout.getLineStart(startLine)
                slices.add(
                    PageSlice(
                        chapterIndex = chapterIndex,
                        startLine = startLine,
                        endLine = endLine,
                        topY = pageTopY,
                        globalCharOffset = charOffset
                    )
                )
                startLine = endLine + 1
            }
            runningChars += builder.length.coerceAtLeast(1)
        }

        builtChapters = chapters
        pageSlices = slices
        totalCharacters = runningChars.coerceAtLeast(1)
    }

    private fun buildChapterSpannable(
        chapter: EpubChapter,
        spec: EpubLayoutSpec
    ): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        val quoteIndentPx = (16f * spec.safeDensity).roundToInt()

        chapter.blocks.forEachIndexed { idx, block ->
            if (idx > 0) {
                sb.append("\n\n")
            }
            val start = sb.length
            when (block) {
                is EpubBlock.Heading -> {
                    sb.append(block.text)
                    val end = sb.length
                    val scale = when (block.level) {
                        1 -> 1.42f
                        2 -> 1.26f
                        else -> 1.14f
                    }
                    sb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(RelativeSizeSpan(scale), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                is EpubBlock.Paragraph -> {
                    sb.append(block.text)
                    val end = sb.length
                    if (block.isQuote) {
                        sb.setSpan(StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.setSpan(
                            LeadingMarginSpan.Standard(quoteIndentPx, quoteIndentPx),
                            start,
                            end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                }

                EpubBlock.SceneBreak -> {
                    sb.append("•  •  •")
                }
            }
        }
        return sb
    }

    private fun schedulePrefetch(
        rawBookId: String,
        scopedBookId: String,
        currentRequest: PageRenderRequest
    ) {
        val totalPages = pageSlices.size
        if (totalPages <= 1) return
        val neighbors = listOf(currentRequest.pageIndex + 1, currentRequest.pageIndex - 1)
            .filter { it in 0 until totalPages }
        if (neighbors.isEmpty()) return

        prefetchJob = prefetchScope.launch {
            for (neighborIndex in neighbors) {
                ensureActive()
                val neighborRequest = currentRequest.copy(pageIndex = neighborIndex)
                val neighborKey = PageBitmapLruCache.cacheKey(
                    bookId = scopedBookId,
                    pageIndex = neighborIndex,
                    width = neighborRequest.targetWidthPx,
                    cropped = neighborRequest.applyAutoCrop,
                    config = neighborRequest.bitmapConfig
                )
                if (bitmapCache.get(neighborKey) != null) continue
                try {
                    renderPageInternal(rawBookId, scopedBookId, neighborKey, neighborRequest)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // Best-effort speculative prefetch
                }
            }
        }
    }

    private fun horizontalMarginPx(spec: EpubLayoutSpec): Float = 26f * spec.safeDensity
    private fun topMarginPx(spec: EpubLayoutSpec): Float = 46f * spec.safeDensity
    private fun bottomMarginPx(spec: EpubLayoutSpec): Float = 40f * spec.safeDensity
    private fun headerBaselineY(spec: EpubLayoutSpec): Float = 27f * spec.safeDensity
    private fun footerBottomOffsetPx(spec: EpubLayoutSpec): Float = 16f * spec.safeDensity

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun validatePageIndex(pageIndex: Int) {
        if (pageIndex !in pageSlices.indices) {
            throw IndexOutOfBoundsException(
                "Page index $pageIndex out of bounds for 0 until ${pageSlices.size}"
            )
        }
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
    }

    private fun closeLocked() {
        activeBookId = null
        bookData = null
        builtChapters = emptyList()
        pageSlices = emptyList()
        totalCharacters = 1
    }
}
