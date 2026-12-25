package com.crease.reader.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Normalized `[0f, 1f]` page crop rectangle describing the content bounding box.
 */
@Serializable
data class NormalizedCropBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val widthFraction: Float
        get() = (right - left).coerceIn(0f, 1f)

    val heightFraction: Float
        get() = (bottom - top).coerceIn(0f, 1f)

    val isFullPage: Boolean
        get() = left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    fun toRectF(): RectF = RectF(left, top, right, bottom)

    companion object {
        val FULL = NormalizedCropBounds(0f, 0f, 1f, 1f)

        fun fromRectF(rect: RectF): NormalizedCropBounds = NormalizedCropBounds(
            left = rect.left.coerceIn(0f, 1f),
            top = rect.top.coerceIn(0f, 1f),
            right = rect.right.coerceIn(0f, 1f),
            bottom = rect.bottom.coerceIn(0f, 1f)
        )
    }
}

/**
 * Detects non-white page content bounding boxes from low-resolution proxy bitmaps,
 * caches normalized crop bounds to `cacheDir/page_crops/{bookId}.json`, and produces
 * render-time transform matrices so full-res rendering requires zero extra cropped bitmaps.
 */
@Singleton
class AutoMarginCropper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val diskLock = Any()
    private val inMemoryCache = ConcurrentHashMap<String, MutableMap<Int, NormalizedCropBounds>>()

    private val cropCacheDir: File
        get() = File(context.cacheDir, CROP_CACHE_DIR_NAME).apply { mkdirs() }

    fun getCachedBounds(bookId: String, pageIndex: Int): NormalizedCropBounds? {
        return getOrLoadBookMap(bookId)[pageIndex]
    }

    fun saveBounds(bookId: String, pageIndex: Int, bounds: NormalizedCropBounds) {
        val bookMap = getOrLoadBookMap(bookId)
        synchronized(diskLock) {
            bookMap[pageIndex] = bounds
            val file = File(cropCacheDir, "$bookId.json")
            runCatching {
                file.writeText(encodeBoundsMap(bookMap))
            }
        }
    }

    fun clearBookCache(bookId: String) {
        inMemoryCache.remove(bookId)
        synchronized(diskLock) {
            val file = File(cropCacheDir, "$bookId.json")
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun computeCropBounds(
        proxyBitmap: Bitmap,
        lumaThreshold: Int = DEFAULT_LUMA_THRESHOLD,
        paddingFraction: Float = DEFAULT_PADDING_FRACTION
    ): NormalizedCropBounds {
        val width = proxyBitmap.width
        val height = proxyBitmap.height
        if (width <= 0 || height <= 0) return NormalizedCropBounds.FULL

        val pixels = IntArray(width * height)
        proxyBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return computeNormalizedBoundsFromArgb(
            pixels = pixels,
            width = width,
            height = height,
            lumaThreshold = lumaThreshold,
            paddingFraction = paddingFraction
        )
    }

    private fun getOrLoadBookMap(bookId: String): MutableMap<Int, NormalizedCropBounds> {
        inMemoryCache[bookId]?.let { return it }
        return synchronized(diskLock) {
            inMemoryCache.getOrPut(bookId) {
                val file = File(cropCacheDir, "$bookId.json")
                if (file.exists()) {
                    runCatching {
                        decodeBoundsMap(file.readText()).toMutableMap()
                    }.getOrDefault(mutableMapOf())
                } else {
                    mutableMapOf()
                }
            }
        }
    }

    companion object {
        const val DEFAULT_LUMA_THRESHOLD = 245
        const val DEFAULT_PADDING_FRACTION = 0.02f
        private const val CROP_CACHE_DIR_NAME = "page_crops"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /**
         * Scans inward from all 4 edges for non-white pixels (luminance < [lumaThreshold]),
         * falling back to [NormalizedCropBounds.FULL] on blank or invalid pages.
         */
        fun computeNormalizedBoundsFromArgb(
            pixels: IntArray,
            width: Int,
            height: Int,
            lumaThreshold: Int = DEFAULT_LUMA_THRESHOLD,
            paddingFraction: Float = DEFAULT_PADDING_FRACTION
        ): NormalizedCropBounds {
            if (width <= 0 || height <= 0 || pixels.size < width * height) {
                return NormalizedCropBounds.FULL
            }

            var minY = -1
            topLoop@ for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    if (isContentPixel(pixels[rowOffset + x], lumaThreshold)) {
                        minY = y
                        break@topLoop
                    }
                }
            }

            if (minY < 0) {
                return NormalizedCropBounds.FULL
            }

            var maxY = minY
            bottomLoop@ for (y in height - 1 downTo minY) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    if (isContentPixel(pixels[rowOffset + x], lumaThreshold)) {
                        maxY = y
                        break@bottomLoop
                    }
                }
            }

            var minX = width
            leftLoop@ for (x in 0 until width) {
                for (y in minY..maxY) {
                    if (isContentPixel(pixels[y * width + x], lumaThreshold)) {
                        minX = x
                        break@leftLoop
                    }
                }
            }

            var maxX = minX
            rightLoop@ for (x in width - 1 downTo minX) {
                for (y in minY..maxY) {
                    if (isContentPixel(pixels[y * width + x], lumaThreshold)) {
                        maxX = x
                        break@rightLoop
                    }
                }
            }

            if (maxX < minX || maxY < minY) {
                return NormalizedCropBounds.FULL
            }

            val rawLeft = minX.toFloat() / width.toFloat()
            val rawTop = minY.toFloat() / height.toFloat()
            val rawRight = (maxX + 1).toFloat() / width.toFloat()
            val rawBottom = (maxY + 1).toFloat() / height.toFloat()

            val pad = paddingFraction.coerceAtLeast(0f)
            val paddedLeft = (rawLeft - pad).coerceIn(0f, 1f)
            val paddedTop = (rawTop - pad).coerceIn(0f, 1f)
            val paddedRight = (rawRight + pad).coerceIn(0f, 1f)
            val paddedBottom = (rawBottom + pad).coerceIn(0f, 1f)

            if (paddedRight <= paddedLeft || paddedBottom <= paddedTop) {
                return NormalizedCropBounds.FULL
            }

            return NormalizedCropBounds(
                left = paddedLeft,
                top = paddedTop,
                right = paddedRight,
                bottom = paddedBottom
            )
        }

        /**
         * Builds a [Matrix] mapping the cropped PDF page region directly onto the destination
         * bitmap bounds `(0, 0, destWidth, destHeight)` for zero-extra-allocation rendering.
         */
        fun buildCropTransformMatrix(
            pageWidth: Int,
            pageHeight: Int,
            destWidth: Int,
            destHeight: Int,
            bounds: NormalizedCropBounds
        ): Matrix {
            val safePageW = pageWidth.coerceAtLeast(1).toFloat()
            val safePageH = pageHeight.coerceAtLeast(1).toFloat()
            val safeDestW = destWidth.coerceAtLeast(1).toFloat()
            val safeDestH = destHeight.coerceAtLeast(1).toFloat()

            val srcLeft = (bounds.left.coerceIn(0f, 1f)) * safePageW
            val srcTop = (bounds.top.coerceIn(0f, 1f)) * safePageH
            val srcRight = (bounds.right.coerceIn(0f, 1f)) * safePageW
            val srcBottom = (bounds.bottom.coerceIn(0f, 1f)) * safePageH

            val srcRect = if (srcRight > srcLeft && srcBottom > srcTop) {
                RectF(srcLeft, srcTop, srcRight, srcBottom)
            } else {
                RectF(0f, 0f, safePageW, safePageH)
            }
            val dstRect = RectF(0f, 0f, safeDestW, safeDestH)

            return Matrix().apply {
                setRectToRect(srcRect, dstRect, Matrix.ScaleToFit.FILL)
            }
        }

        fun encodeBoundsMap(boundsByPage: Map<Int, NormalizedCropBounds>): String {
            return json.encodeToString(boundsByPage)
        }

        fun decodeBoundsMap(jsonString: String): Map<Int, NormalizedCropBounds> {
            return json.decodeFromString(jsonString)
        }

        private fun isContentPixel(argb: Int, lumaThreshold: Int): Boolean {
            val alpha = (argb ushr 24) and 0xFF
            if (alpha == 0) return false
            val red = (argb ushr 16) and 0xFF
            val green = (argb ushr 8) and 0xFF
            val blue = argb and 0xFF
            val luminance = (red * 299 + green * 587 + blue * 114) / 1000
            return luminance < lumaThreshold
        }
    }
}
