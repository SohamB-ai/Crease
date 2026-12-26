package com.crease.reader.engine.cbz

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.domain.engine.PdfAccessException
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.engine.archive.ZipArchiveReader
import com.crease.reader.engine.archive.ZipEntryMeta
import com.crease.reader.engine.pdf.AutoMarginCropper
import com.crease.reader.engine.pdf.NormalizedCropBounds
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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Pure-Kotlin helper computing power-of-2 [BitmapFactory.Options.inSampleSize] values.
 */
internal object CbzSampleSizeCalculator {
    const val MAX_DECODED_HEIGHT_PX = 4096
    const val MAX_DECODED_PIXELS = 6_000_000L

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        targetWidthPx: Int,
        maxHeightPx: Int = MAX_DECODED_HEIGHT_PX
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || targetWidthPx <= 0) return 1
        var sampleSize = 1
        while ((rawWidth / (sampleSize * 2)) >= targetWidthPx && (rawHeight / sampleSize) > 1) {
            sampleSize *= 2
        }
        while (
            ((rawHeight / sampleSize) > maxHeightPx ||
                (rawWidth.toLong() / sampleSize) * (rawHeight.toLong() / sampleSize) > MAX_DECODED_PIXELS) &&
            (rawWidth / sampleSize) > 1 &&
            (rawHeight / sampleSize) > 1
        ) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }
}

/**
 * Random-access ZIP-streamed [DocumentEngine] for `.cbz` archives.
 *
 * Indexes image entries directly from the SAF [android.os.ParcelFileDescriptor] without extracting
 * the archive to disk, sorts naturally via [CbzEntryFilterAndSorter], and decodes directly with
 * `inSampleSize` downsampling into the shared [PageBitmapLruCache].
 */
class CbzDocumentEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bitmapCache: PageBitmapLruCache,
    private val autoMarginCropper: AutoMarginCropper
) : DocumentEngine {

    private val cbzDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val engineMutex = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + cbzDispatcher)

    private var archiveReader: ZipArchiveReader? = null
    private var sortedImageEntries: List<ZipEntryMeta> = emptyList()
    private var activeBookId: String? = null
    private val dimensionsCache = ConcurrentHashMap<Int, Pair<Int, Int>>()
    private var prefetchJob: Job? = null

    override suspend fun open(uri: Uri) {
        cancelPrefetch()
        withContext(cbzDispatcher) {
            engineMutex.withLock {
                closeLocked()

                val descriptor = try {
                    context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw PdfAccessException(
                            PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                            "Unable to open CBZ file descriptor for $uri"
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
                        "CBZ file not found at $uri",
                        e
                    )
                } catch (e: IllegalArgumentException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "Invalid CBZ URI $uri",
                        e
                    )
                }

                try {
                    val fis = FileInputStream(descriptor.fileDescriptor)
                    val reader = ZipArchiveReader.open(
                        fileChannel = fis.channel,
                        ownedCloseables = listOf(fis, descriptor),
                        streamFallback = { context.contentResolver.openInputStream(uri) }
                    )
                    val imageEntries = CbzEntryFilterAndSorter.filterAndSort(reader.entries)
                    if (imageEntries.isEmpty()) {
                        reader.close()
                        throw PdfAccessException(
                            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                            "This CBZ archive contains no readable comic images."
                        )
                    }
                    archiveReader = reader
                    sortedImageEntries = imageEntries
                    activeBookId = PdfDocumentEngine.computeBookCacheId(uri)
                    dimensionsCache.clear()
                } catch (e: PdfAccessException) {
                    throw e
                } catch (e: IOException) {
                    runCatching { descriptor.close() }
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "Couldn't open this CBZ archive — the file may be damaged.",
                        e
                    )
                } catch (t: Throwable) {
                    runCatching { descriptor.close() }
                    throw t
                }
            }
        }
    }

    override suspend fun getPageCount(): Int {
        return withContext(cbzDispatcher) {
            engineMutex.withLock {
                if (archiveReader == null) throw IllegalStateException("CbzDocumentEngine is not open")
                sortedImageEntries.size
            }
        }
    }

    override suspend fun getPageAspectRatio(pageIndex: Int): Float {
        dimensionsCache[pageIndex]?.let { (w, h) ->
            return w.coerceAtLeast(1).toFloat() / h.coerceAtLeast(1).toFloat()
        }
        return withContext(cbzDispatcher) {
            engineMutex.withLock {
                val (w, h) = resolvePageDimensionsLocked(pageIndex)
                w.coerceAtLeast(1).toFloat() / h.coerceAtLeast(1).toFloat()
            }
        }
    }

    override suspend fun renderPage(request: PageRenderRequest): Bitmap {
        cancelPrefetch()

        val bookId = activeBookId ?: throw IllegalStateException("CbzDocumentEngine is not open")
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
        val cacheKey = PageBitmapLruCache.cacheKey(
            bookId = bookId,
            pageIndex = normalizedRequest.pageIndex,
            width = normalizedRequest.targetWidthPx,
            cropped = normalizedRequest.applyAutoCrop,
            config = normalizedRequest.bitmapConfig
        )

        val bitmap = bitmapCache.get(cacheKey) ?: renderPageInternal(bookId, cacheKey, normalizedRequest)
        if (normalizedRequest.prefetchNeighbors) {
            schedulePrefetch(bookId, normalizedRequest)
        }
        return bitmap
    }

    override suspend fun close() {
        cancelPrefetch()
        prefetchScope.coroutineContext.cancelChildren()
        withContext(NonCancellable + cbzDispatcher) {
            engineMutex.withLock {
                closeLocked()
            }
        }
    }

    private suspend fun renderPageInternal(
        bookId: String,
        cacheKey: String,
        request: PageRenderRequest
    ): Bitmap = withContext(cbzDispatcher) {
        ensureActive()
        engineMutex.withLock {
            ensureActive()
            bitmapCache.get(cacheKey)?.let { return@withLock it }

            val reader = archiveReader ?: throw IllegalStateException("CbzDocumentEngine is not open")
            if (activeBookId != bookId) {
                throw IllegalStateException("CbzDocumentEngine switched to a different document")
            }
            validatePageIndex(request.pageIndex)

            val entry = sortedImageEntries[request.pageIndex]
            val (rawWidth, rawHeight) = resolvePageDimensionsLocked(request.pageIndex)
            val sampleSize = CbzSampleSizeCalculator.calculateInSampleSize(
                rawWidth = rawWidth,
                rawHeight = rawHeight,
                targetWidthPx = request.targetWidthPx
            )

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = request.bitmapConfig
            }
            val decoded = reader.openEntryStream(entry).use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IOException("Failed to decode image entry ${entry.name}")

            var working = decoded
            try {
                val bounds = if (request.applyAutoCrop) {
                    resolveCropBounds(bookId, request.pageIndex, working)
                } else {
                    NormalizedCropBounds.FULL
                }

                val cropLeft = (bounds.left * working.width).roundToInt().coerceIn(0, (working.width - 1).coerceAtLeast(0))
                val cropTop = (bounds.top * working.height).roundToInt().coerceIn(0, (working.height - 1).coerceAtLeast(0))
                val cropRight = (bounds.right * working.width).roundToInt().coerceIn(cropLeft + 1, working.width)
                val cropBottom = (bounds.bottom * working.height).roundToInt().coerceIn(cropTop + 1, working.height)

                val croppedWidth = (cropRight - cropLeft).coerceAtLeast(1)
                val croppedHeight = (cropBottom - cropTop).coerceAtLeast(1)
                val rawDestHeight = (request.targetWidthPx.toFloat() * croppedHeight / croppedWidth)
                    .roundToInt()
                    .coerceAtLeast(1)
                val (destWidth, destHeight) = clampBitmapDimensions(
                    targetWidthPx = request.targetWidthPx,
                    targetHeightPx = rawDestHeight
                )

                val finalBitmap = if (
                    bounds.isFullPage &&
                    working.width == destWidth &&
                    working.height == destHeight &&
                    working.config == request.bitmapConfig
                ) {
                    working
                } else {
                    val target = Bitmap.createBitmap(destWidth, destHeight, request.bitmapConfig)
                    try {
                        val canvas = Canvas(target)
                        canvas.drawColor(Color.WHITE)
                        val srcRect = Rect(cropLeft, cropTop, cropRight, cropBottom)
                        val dstRect = Rect(0, 0, destWidth, destHeight)
                        canvas.drawBitmap(working, srcRect, dstRect, null)
                        target
                    } catch (t: Throwable) {
                        target.recycle()
                        throw t
                    }
                }

                if (finalBitmap !== working) {
                    working.recycle()
                    working = finalBitmap
                }
                bitmapCache.put(cacheKey, finalBitmap)
                finalBitmap
            } catch (t: Throwable) {
                if (!working.isRecycled) {
                    working.recycle()
                }
                throw t
            }
        }
    }

    private fun resolvePageDimensionsLocked(pageIndex: Int): Pair<Int, Int> {
        dimensionsCache[pageIndex]?.let { return it }
        val reader = archiveReader ?: throw IllegalStateException("CbzDocumentEngine is not open")
        validatePageIndex(pageIndex)

        val entry = sortedImageEntries[pageIndex]
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        reader.openEntryStream(entry).use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
        val dims = opts.outWidth.coerceAtLeast(1) to opts.outHeight.coerceAtLeast(1)
        dimensionsCache[pageIndex] = dims
        return dims
    }

    private fun resolveCropBounds(
        bookId: String,
        pageIndex: Int,
        decodedBitmap: Bitmap
    ): NormalizedCropBounds {
        autoMarginCropper.getCachedBounds(bookId, pageIndex)?.let { return it }
        val proxyWidth = PROXY_WIDTH_PX.coerceAtMost(decodedBitmap.width.coerceAtLeast(1))
        val proxyHeight = (proxyWidth.toFloat() * decodedBitmap.height / decodedBitmap.width.coerceAtLeast(1))
            .roundToInt()
            .coerceIn(1, 1024)
        val proxy = Bitmap.createScaledBitmap(decodedBitmap, proxyWidth, proxyHeight, true)
        val bounds = try {
            autoMarginCropper.computeCropBounds(proxy)
        } finally {
            if (proxy !== decodedBitmap) {
                proxy.recycle()
            }
        }
        autoMarginCropper.saveBounds(bookId, pageIndex, bounds)
        return bounds
    }

    private fun schedulePrefetch(bookId: String, currentRequest: PageRenderRequest) {
        val totalPages = sortedImageEntries.size
        if (totalPages <= 1) return
        val neighbors = listOf(currentRequest.pageIndex + 1, currentRequest.pageIndex - 1)
            .filter { it in 0 until totalPages }
        if (neighbors.isEmpty()) return

        prefetchJob = prefetchScope.launch {
            for (neighborIndex in neighbors) {
                ensureActive()
                val neighborRequest = currentRequest.copy(pageIndex = neighborIndex)
                val neighborKey = PageBitmapLruCache.cacheKey(
                    bookId = bookId,
                    pageIndex = neighborIndex,
                    width = neighborRequest.targetWidthPx,
                    cropped = neighborRequest.applyAutoCrop,
                    config = neighborRequest.bitmapConfig
                )
                if (bitmapCache.get(neighborKey) != null) continue
                try {
                    renderPageInternal(bookId, neighborKey, neighborRequest)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // Best-effort speculative prefetch
                }
            }
        }
    }

    private fun validatePageIndex(pageIndex: Int) {
        if (pageIndex !in sortedImageEntries.indices) {
            throw IndexOutOfBoundsException(
                "Page index $pageIndex out of bounds for 0 until ${sortedImageEntries.size}"
            )
        }
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
    }

    private fun closeLocked() {
        runCatching { archiveReader?.close() }
        archiveReader = null
        sortedImageEntries = emptyList()
        activeBookId = null
        dimensionsCache.clear()
    }

    companion object {
        private const val PROXY_WIDTH_PX = 180

        private fun clampBitmapDimensions(targetWidthPx: Int, targetHeightPx: Int): Pair<Int, Int> {
            var w = targetWidthPx.coerceAtLeast(1)
            var h = targetHeightPx.coerceAtLeast(1)
            if (h > CbzSampleSizeCalculator.MAX_DECODED_HEIGHT_PX) {
                val scale = CbzSampleSizeCalculator.MAX_DECODED_HEIGHT_PX.toFloat() / h.toFloat()
                w = (w * scale).roundToInt().coerceAtLeast(1)
                h = CbzSampleSizeCalculator.MAX_DECODED_HEIGHT_PX
            }
            val totalPixels = w.toLong() * h.toLong()
            if (totalPixels > CbzSampleSizeCalculator.MAX_DECODED_PIXELS) {
                val scale = kotlin.math.sqrt(
                    CbzSampleSizeCalculator.MAX_DECODED_PIXELS.toDouble() / totalPixels.toDouble()
                ).toFloat()
                w = (w * scale).roundToInt().coerceAtLeast(1)
                h = (h * scale).roundToInt().coerceAtLeast(1)
            }
            return w to h
        }
    }
}
