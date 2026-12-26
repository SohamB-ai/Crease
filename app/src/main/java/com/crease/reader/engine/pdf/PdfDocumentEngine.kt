package com.crease.reader.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.domain.engine.PdfAccessException
import com.crease.reader.domain.engine.PdfOpenErrorKind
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
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Thread-safe Android [PdfRenderer] implementation of [DocumentEngine].
 *
 * All [PdfRenderer] and [PdfRenderer.Page] calls are serialized behind a Kotlin [Mutex]
 * on a single-threaded IO dispatcher (`Dispatchers.IO.limitedParallelism(1)`), ensuring
 * at most one page is ever open at a time.
 */
class PdfDocumentEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bitmapCache: PageBitmapLruCache,
    private val autoMarginCropper: AutoMarginCropper
) : DocumentEngine {

    private val pdfDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val rendererMutex = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + pdfDispatcher)

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var activeBookId: String? = null
    @Volatile
    private var cachedPageCount: Int = 0
    private val aspectRatioCache = ConcurrentHashMap<Int, Float>()
    private var prefetchJob: Job? = null

    override suspend fun open(uri: Uri) {
        cancelPrefetch()
        withContext(pdfDispatcher) {
            rendererMutex.withLock {
                closeLocked()

                val descriptor = try {
                    context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw PdfAccessException(
                            PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                            "Unable to open PDF file descriptor for $uri"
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
                        "PDF file not found at $uri",
                        e
                    )
                } catch (e: IllegalArgumentException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "Invalid PDF URI $uri",
                        e
                    )
                }

                var renderer: PdfRenderer? = null
                try {
                    renderer = PdfRenderer(descriptor)
                    if (renderer.pageCount <= 0) {
                        throw PdfAccessException(
                            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                            "This PDF has no readable pages."
                        )
                    }
                    fileDescriptor = descriptor
                    pdfRenderer = renderer
                    activeBookId = computeBookCacheId(uri)
                    cachedPageCount = renderer.pageCount
                    aspectRatioCache.clear()
                } catch (e: PdfAccessException) {
                    runCatching { renderer?.close() }
                    runCatching { descriptor.close() }
                    throw e
                } catch (e: SecurityException) {
                    runCatching { renderer?.close() }
                    runCatching { descriptor.close() }
                    throw PdfAccessException(
                        PdfOpenErrorKind.PASSWORD_PROTECTED,
                        "Password-protected PDFs aren't supported in v1 yet.",
                        e
                    )
                } catch (e: IOException) {
                    runCatching { renderer?.close() }
                    runCatching { descriptor.close() }
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "Couldn't open this PDF — the file may be damaged.",
                        e
                    )
                } catch (e: IllegalArgumentException) {
                    runCatching { renderer?.close() }
                    runCatching { descriptor.close() }
                    throw PdfAccessException(
                        PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                        "Couldn't open this PDF — invalid document structure.",
                        e
                    )
                } catch (t: Throwable) {
                    runCatching { renderer?.close() }
                    runCatching { descriptor.close() }
                    throw t
                }
            }
        }
    }

    override suspend fun getPageCount(): Int {
        return withContext(pdfDispatcher) {
            rendererMutex.withLock {
                val renderer = pdfRenderer ?: throw IllegalStateException("DocumentEngine is not open")
                renderer.pageCount
            }
        }
    }

    override suspend fun getPageAspectRatio(pageIndex: Int): Float {
        aspectRatioCache[pageIndex]?.let { return it }
        return withContext(pdfDispatcher) {
            rendererMutex.withLock {
                aspectRatioCache[pageIndex]?.let { return@withLock it }
                val renderer = pdfRenderer ?: throw IllegalStateException("DocumentEngine is not open")
                validatePageIndex(pageIndex, renderer.pageCount)

                renderer.openPage(pageIndex).use { page ->
                    val ratio = page.width.coerceAtLeast(1).toFloat() /
                        page.height.coerceAtLeast(1).toFloat()
                    aspectRatioCache[pageIndex] = ratio
                    ratio
                }
            }
        }
    }

    override suspend fun renderPage(request: PageRenderRequest): Bitmap {
        cancelPrefetch()

        val bookId = activeBookId ?: throw IllegalStateException("DocumentEngine is not open")
        val normalizedWidth = request.targetWidthPx.coerceAtLeast(1)
        val safeConfig = normalizeBitmapConfig(request.bitmapConfig)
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
        withContext(NonCancellable + pdfDispatcher) {
            rendererMutex.withLock {
                closeLocked()
            }
        }
    }

    private suspend fun renderPageInternal(
        bookId: String,
        cacheKey: String,
        request: PageRenderRequest
    ): Bitmap = withContext(pdfDispatcher) {
        ensureActive()
        rendererMutex.withLock {
            ensureActive()
            bitmapCache.get(cacheKey)?.let { return@withLock it }

            val renderer = pdfRenderer ?: throw IllegalStateException("DocumentEngine is not open")
            if (activeBookId != bookId) {
                throw IllegalStateException("DocumentEngine switched to a different document")
            }
            validatePageIndex(request.pageIndex, renderer.pageCount)

            renderer.openPage(request.pageIndex).use { page ->
                val pageWidth = page.width.coerceAtLeast(1)
                val pageHeight = page.height.coerceAtLeast(1)
                aspectRatioCache.putIfAbsent(
                    request.pageIndex,
                    pageWidth.toFloat() / pageHeight.toFloat()
                )

                val bounds = if (request.applyAutoCrop) {
                    resolveCropBounds(bookId, request.pageIndex, page, pageWidth, pageHeight)
                } else {
                    NormalizedCropBounds.FULL
                }

                val (destWidth, destHeight) = computeTargetDimensions(
                    pageWidth = pageWidth,
                    pageHeight = pageHeight,
                    targetWidthPx = request.targetWidthPx,
                    bounds = bounds
                )

                val bitmap = Bitmap.createBitmap(destWidth, destHeight, request.bitmapConfig)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    val transformMatrix = if (request.applyAutoCrop && !bounds.isFullPage) {
                        AutoMarginCropper.buildCropTransformMatrix(
                            pageWidth = pageWidth,
                            pageHeight = pageHeight,
                            destWidth = destWidth,
                            destHeight = destHeight,
                            bounds = bounds
                        )
                    } else {
                        null
                    }
                    page.render(
                        bitmap,
                        null,
                        transformMatrix,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                    bitmapCache.put(cacheKey, bitmap)
                    bitmap
                } catch (t: Throwable) {
                    bitmap.recycle()
                    throw t
                }
            }
        }
    }

    private fun resolveCropBounds(
        bookId: String,
        pageIndex: Int,
        page: PdfRenderer.Page,
        pageWidth: Int,
        pageHeight: Int
    ): NormalizedCropBounds {
        autoMarginCropper.getCachedBounds(bookId, pageIndex)?.let { return it }

        val proxyWidth = PROXY_WIDTH_PX
        val proxyHeight = (proxyWidth.toFloat() * pageHeight / pageWidth)
            .roundToInt()
            .coerceIn(1, MAX_PROXY_HEIGHT_PX)

        val proxyBitmap = Bitmap.createBitmap(proxyWidth, proxyHeight, Bitmap.Config.ARGB_8888)
        val bounds = try {
            proxyBitmap.eraseColor(Color.WHITE)
            page.render(proxyBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            autoMarginCropper.computeCropBounds(proxyBitmap)
        } finally {
            proxyBitmap.recycle()
        }

        autoMarginCropper.saveBounds(bookId, pageIndex, bounds)
        return bounds
    }

    private fun schedulePrefetch(bookId: String, currentRequest: PageRenderRequest) {
        val totalPages = cachedPageCount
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
                    // Best-effort speculative prefetch; foreground render surfaces errors if needed.
                }
            }
        }
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
    }

    private fun closeLocked() {
        try {
            runCatching { pdfRenderer?.close() }
        } finally {
            runCatching { fileDescriptor?.close() }
            pdfRenderer = null
            fileDescriptor = null
            activeBookId = null
            cachedPageCount = 0
            aspectRatioCache.clear()
        }
    }

    companion object {
        private const val PROXY_WIDTH_PX = 180
        private const val MAX_PROXY_HEIGHT_PX = 1024
        private const val MAX_RENDER_HEIGHT_PX = 4096
        private const val MAX_RENDER_PIXELS = 6_000_000L

        internal fun computeBookCacheId(uri: Uri): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(uri.toString().toByteArray(Charsets.UTF_8))
            return digest.take(16).joinToString(separator = "") { byte ->
                "%02x".format(byte)
            }
        }

        private fun normalizeBitmapConfig(config: Bitmap.Config): Bitmap.Config {
            return when (config) {
                Bitmap.Config.RGB_565 -> Bitmap.Config.RGB_565
                else -> Bitmap.Config.ARGB_8888
            }
        }

        private fun validatePageIndex(pageIndex: Int, pageCount: Int) {
            if (pageIndex !in 0 until pageCount) {
                throw IndexOutOfBoundsException("Page index $pageIndex out of bounds for 0 until $pageCount")
            }
        }

        private fun computeTargetDimensions(
            pageWidth: Int,
            pageHeight: Int,
            targetWidthPx: Int,
            bounds: NormalizedCropBounds
        ): Pair<Int, Int> {
            val croppedWidth = (pageWidth * bounds.widthFraction).coerceAtLeast(1f)
            val croppedHeight = (pageHeight * bounds.heightFraction).coerceAtLeast(1f)
            val rawHeight = (targetWidthPx.toFloat() * (croppedHeight / croppedWidth))
                .roundToInt()
                .coerceAtLeast(1)

            var destWidth = targetWidthPx.coerceAtLeast(1)
            var destHeight = rawHeight

            if (destHeight > MAX_RENDER_HEIGHT_PX) {
                val scale = MAX_RENDER_HEIGHT_PX.toFloat() / destHeight.toFloat()
                destWidth = (destWidth * scale).roundToInt().coerceAtLeast(1)
                destHeight = MAX_RENDER_HEIGHT_PX
            }
            val totalPixels = destWidth.toLong() * destHeight.toLong()
            if (totalPixels > MAX_RENDER_PIXELS) {
                val scale = kotlin.math.sqrt(MAX_RENDER_PIXELS.toDouble() / totalPixels.toDouble()).toFloat()
                destWidth = (destWidth * scale).roundToInt().coerceAtLeast(1)
                destHeight = (destHeight * scale).roundToInt().coerceAtLeast(1)
            }
            return destWidth to destHeight
        }
    }
}
