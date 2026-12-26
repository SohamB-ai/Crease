package com.crease.reader.engine.manga

import android.graphics.Bitmap
import android.net.Uri
import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.engine.pdf.PageBitmapLruCache
import com.crease.reader.engine.pdf.PdfDocumentEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Region of a physical page exposed as a logical reader page.
 */
enum class PageHalf {
    FULL,
    RIGHT,
    LEFT
}

/**
 * Mapping from a logical reader page index to a physical document page and optional half-spread crop.
 */
data class PhysicalPageSlice(
    val physicalPageIndex: Int,
    val half: PageHalf,
    val physicalAspectRatio: Float
) {
    val logicalAspectRatio: Float
        get() = when (half) {
            PageHalf.FULL -> physicalAspectRatio
            PageHalf.RIGHT, PageHalf.LEFT -> (physicalAspectRatio * 0.5f).coerceAtLeast(0.1f)
        }
}

/**
 * Pure-Kotlin bidirectional mapper for Manga RTL double-page spread splitting.
 *
 * When enabled in `MANGA` mode, any physical page whose aspect ratio (`width / height`) exceeds
 * [SPREAD_ASPECT_THRESHOLD] (`1.15f`) is exposed as two sequential pages in RTL reading order:
 * Right half first, then Left half.
 */
class MangaSpreadIndex private constructor(
    val isSplitActive: Boolean,
    val physicalAspectRatios: List<Float>,
    val slices: List<PhysicalPageSlice>,
    private val firstVirtualByPhysical: IntArray
) {
    val virtualPageCount: Int
        get() = slices.size

    fun sliceForVirtual(virtualPageIndex: Int): PhysicalPageSlice {
        val safe = virtualPageIndex.coerceIn(0, (slices.size - 1).coerceAtLeast(0))
        return slices[safe]
    }

    fun firstVirtualForPhysical(physicalPageIndex: Int): Int {
        if (firstVirtualByPhysical.isEmpty()) return 0
        val safe = physicalPageIndex.coerceIn(0, firstVirtualByPhysical.size - 1)
        return firstVirtualByPhysical[safe]
    }

    fun remapPage(other: MangaSpreadIndex, currentVirtualPage: Int): Int {
        if (slices.isEmpty() || other.slices.isEmpty()) return 0
        val safeCurrent = currentVirtualPage.coerceIn(0, other.slices.size - 1)
        val physicalIndex = other.slices[safeCurrent].physicalPageIndex
        return firstVirtualForPhysical(physicalIndex)
    }

    companion object {
        const val SPREAD_ASPECT_THRESHOLD = 1.15f

        fun isSpreadAspectRatio(widthOverHeight: Float): Boolean =
            widthOverHeight.isFinite() && widthOverHeight > SPREAD_ASPECT_THRESHOLD

        fun build(
            physicalAspectRatios: List<Float>,
            splitEnabled: Boolean
        ): MangaSpreadIndex {
            val count = physicalAspectRatios.size
            val slices = ArrayList<PhysicalPageSlice>(count)
            val firstVirtual = IntArray(count)

            for (physicalIndex in 0 until count) {
                firstVirtual[physicalIndex] = slices.size
                val ratio = physicalAspectRatios[physicalIndex].coerceAtLeast(0.1f)
                if (splitEnabled && isSpreadAspectRatio(ratio)) {
                    // RTL manga spread order: Right page first, Left page second
                    slices.add(PhysicalPageSlice(physicalIndex, PageHalf.RIGHT, ratio))
                    slices.add(PhysicalPageSlice(physicalIndex, PageHalf.LEFT, ratio))
                } else {
                    slices.add(PhysicalPageSlice(physicalIndex, PageHalf.FULL, ratio))
                }
            }

            return MangaSpreadIndex(
                isSplitActive = splitEnabled,
                physicalAspectRatios = physicalAspectRatios,
                slices = slices,
                firstVirtualByPhysical = firstVirtual
            )
        }
    }
}

/**
 * [DocumentEngine] adapter transparently splitting landscape double-page spreads (`width > height * 1.15f`)
 * into Right-then-Left half pages when reading in Manga RTL mode with `splitMangaSpreads` enabled.
 */
class SpreadSplittingDocumentEngine(
    private val delegate: DocumentEngine,
    private val bitmapCache: PageBitmapLruCache,
    initialSplitEnabled: Boolean
) : DocumentEngine {

    private val mapperMutex = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    @Volatile
    private var splitEnabled: Boolean = initialSplitEnabled
    @Volatile
    private var activeBookId: String? = null
    @Volatile
    private var physicalPageCount: Int = 0
    @Volatile
    private var spreadIndex: MangaSpreadIndex? = null

    private val physicalRatioCache = ConcurrentHashMap<Int, Float>()
    private var prefetchJob: Job? = null

    override suspend fun open(uri: Uri) {
        cancelPrefetch()
        mapperMutex.withLock {
            delegate.open(uri)
            activeBookId = PdfDocumentEngine.computeBookCacheId(uri)
            physicalPageCount = delegate.getPageCount()
            physicalRatioCache.clear()
            spreadIndex = if (splitEnabled) {
                buildIndexLocked()
            } else {
                null
            }
        }
    }

    /**
     * Dynamically toggles spread splitting (e.g. on reading mode switch or preference toggle)
     * and returns `(newPageCount, remappedCurrentPage)` when the logical page mapping changes.
     */
    suspend fun setSplitEnabled(
        enabled: Boolean,
        currentLogicalPage: Int
    ): Pair<Int, Int>? {
        cancelPrefetch()
        return mapperMutex.withLock {
            if (activeBookId == null) {
                splitEnabled = enabled
                return@withLock null
            }
            if (splitEnabled == enabled && (spreadIndex != null || !enabled)) {
                return@withLock null
            }
            val previousIndex = spreadIndex ?: buildUnSplitIndexLocked()
            splitEnabled = enabled
            val nextIndex = buildIndexLocked()
            spreadIndex = if (enabled) nextIndex else null

            val remappedPage = nextIndex.remapPage(previousIndex, currentLogicalPage)
            nextIndex.virtualPageCount to remappedPage
        }
    }

    override suspend fun getPageCount(): Int {
        val activeIndex = spreadIndex
        return if (splitEnabled && activeIndex != null) {
            activeIndex.virtualPageCount
        } else {
            delegate.getPageCount()
        }
    }

    override suspend fun getPageAspectRatio(pageIndex: Int): Float {
        val activeIndex = spreadIndex
        if (splitEnabled && activeIndex != null) {
            if (pageIndex !in 0 until activeIndex.virtualPageCount) {
                throw IndexOutOfBoundsException("Virtual page $pageIndex out of range 0 until ${activeIndex.virtualPageCount}")
            }
            return activeIndex.sliceForVirtual(pageIndex).logicalAspectRatio
        }
        return delegate.getPageAspectRatio(pageIndex)
    }

    override suspend fun renderPage(request: PageRenderRequest): Bitmap {
        cancelPrefetch()
        val activeIndex = spreadIndex
        if (!splitEnabled || activeIndex == null) {
            return delegate.renderPage(request)
        }
        if (request.pageIndex !in 0 until activeIndex.virtualPageCount) {
            throw IndexOutOfBoundsException("Virtual page ${request.pageIndex} out of range 0 until ${activeIndex.virtualPageCount}")
        }

        val slice = activeIndex.sliceForVirtual(request.pageIndex)
        if (slice.half == PageHalf.FULL) {
            val bitmap = delegate.renderPage(
                request.copy(
                    pageIndex = slice.physicalPageIndex,
                    prefetchNeighbors = false
                )
            )
            if (request.prefetchNeighbors) {
                scheduleVirtualPrefetch(activeIndex, request)
            }
            return bitmap
        }

        val bookId = activeBookId ?: throw IllegalStateException("SpreadSplittingDocumentEngine is not open")
        val normalizedWidth = request.targetWidthPx.coerceAtLeast(1)
        val safeConfig = if (request.bitmapConfig == Bitmap.Config.RGB_565) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }
        val scopedBookId = "${bookId}_half_${slice.half.name}"
        val halfCacheKey = PageBitmapLruCache.cacheKey(
            bookId = scopedBookId,
            pageIndex = slice.physicalPageIndex,
            width = normalizedWidth,
            cropped = request.applyAutoCrop,
            config = safeConfig
        )

        val halfBitmap = bitmapCache.get(halfCacheKey) ?: renderHalfSlice(
            halfCacheKey = halfCacheKey,
            slice = slice,
            normalizedWidth = normalizedWidth,
            safeConfig = safeConfig,
            applyAutoCrop = request.applyAutoCrop
        )

        if (request.prefetchNeighbors) {
            scheduleVirtualPrefetch(activeIndex, request)
        }
        return halfBitmap
    }

    override suspend fun close() {
        cancelPrefetch()
        prefetchScope.coroutineContext.cancelChildren()
        mapperMutex.withLock {
            activeBookId = null
            physicalPageCount = 0
            spreadIndex = null
            physicalRatioCache.clear()
            delegate.close()
        }
    }

    private suspend fun renderHalfSlice(
        halfCacheKey: String,
        slice: PhysicalPageSlice,
        normalizedWidth: Int,
        safeConfig: Bitmap.Config,
        applyAutoCrop: Boolean
    ): Bitmap {
        bitmapCache.get(halfCacheKey)?.let { return it }

        val fullTargetWidth = (normalizedWidth * 2).coerceIn(720, MAX_FULL_SPREAD_WIDTH_PX)
        val fullBitmap = delegate.renderPage(
            PageRenderRequest(
                pageIndex = slice.physicalPageIndex,
                targetWidthPx = fullTargetWidth,
                applyAutoCrop = applyAutoCrop,
                bitmapConfig = safeConfig,
                prefetchNeighbors = false
            )
        )

        val totalW = fullBitmap.width.coerceAtLeast(2)
        val totalH = fullBitmap.height.coerceAtLeast(1)
        val leftHalfW = (totalW / 2).coerceAtLeast(1)
        val rightHalfW = (totalW - leftHalfW).coerceAtLeast(1)

        val (startX, cropW) = when (slice.half) {
            PageHalf.RIGHT -> leftHalfW to rightHalfW
            PageHalf.LEFT -> 0 to leftHalfW
            PageHalf.FULL -> 0 to totalW
        }

        val sliced = Bitmap.createBitmap(fullBitmap, startX, 0, cropW, totalH)
        val finalBitmap = if (sliced.width != normalizedWidth && normalizedWidth > 0) {
            val scaledHeight = (normalizedWidth.toFloat() * totalH / cropW.toFloat())
                .roundToInt()
                .coerceIn(1, MAX_HALF_HEIGHT_PX)
            val scaled = Bitmap.createScaledBitmap(sliced, normalizedWidth, scaledHeight, true)
            if (scaled !== sliced) {
                sliced.recycle()
            }
            scaled
        } else {
            sliced
        }

        bitmapCache.put(halfCacheKey, finalBitmap)
        return finalBitmap
    }

    private fun scheduleVirtualPrefetch(
        index: MangaSpreadIndex,
        request: PageRenderRequest
    ) {
        val total = index.virtualPageCount
        if (total <= 1) return
        val neighbors = listOf(request.pageIndex + 1, request.pageIndex - 1)
            .filter { it in 0 until total }
        if (neighbors.isEmpty()) return

        val bookId = activeBookId ?: return
        val normalizedWidth = request.targetWidthPx.coerceAtLeast(1)
        val safeConfig = if (request.bitmapConfig == Bitmap.Config.RGB_565) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }

        prefetchJob = prefetchScope.launch {
            for (virtualNeighbor in neighbors) {
                ensureActive()
                val slice = index.sliceForVirtual(virtualNeighbor)
                try {
                    if (slice.half == PageHalf.FULL) {
                        delegate.renderPage(
                            request.copy(
                                pageIndex = slice.physicalPageIndex,
                                targetWidthPx = normalizedWidth,
                                bitmapConfig = safeConfig,
                                prefetchNeighbors = false
                            )
                        )
                    } else {
                        val key = PageBitmapLruCache.cacheKey(
                            bookId = "${bookId}_half_${slice.half.name}",
                            pageIndex = slice.physicalPageIndex,
                            width = normalizedWidth,
                            cropped = request.applyAutoCrop,
                            config = safeConfig
                        )
                        if (bitmapCache.get(key) == null) {
                            renderHalfSlice(
                                halfCacheKey = key,
                                slice = slice,
                                normalizedWidth = normalizedWidth,
                                safeConfig = safeConfig,
                                applyAutoCrop = request.applyAutoCrop
                            )
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // Best-effort speculative prefetch
                }
            }
        }
    }

    private suspend fun buildIndexLocked(): MangaSpreadIndex {
        val ratios = ArrayList<Float>(physicalPageCount)
        for (p in 0 until physicalPageCount) {
            val cached = physicalRatioCache[p]
            val ratio = cached ?: delegate.getPageAspectRatio(p).also {
                physicalRatioCache[p] = it
            }
            ratios.add(ratio)
        }
        return MangaSpreadIndex.build(ratios, splitEnabled = splitEnabled)
    }

    private fun buildUnSplitIndexLocked(): MangaSpreadIndex {
        val ratios = List(physicalPageCount) { p -> physicalRatioCache[p] ?: 0.7f }
        return MangaSpreadIndex.build(ratios, splitEnabled = false)
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
    }

    companion object {
        private const val MAX_FULL_SPREAD_WIDTH_PX = 2160
        private const val MAX_HALF_HEIGHT_PX = 3072
    }
}
