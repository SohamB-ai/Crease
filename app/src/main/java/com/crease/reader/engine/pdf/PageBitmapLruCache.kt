package com.crease.reader.engine.pdf

import android.graphics.Bitmap
import androidx.collection.LruCache
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Generic byte-sized LRU cache backed by [androidx.collection.LruCache] so eviction
 * and sizing rules can be exercised directly on the JVM without Android Bitmap stubs.
 */
internal class ByteSizedLruCache<V : Any>(
    val maxBytes: Int,
    private val sizeOfEntry: (String, V) -> Int
) {
    private val delegate = object : LruCache<String, V>(maxBytes.coerceAtLeast(1)) {
        override fun sizeOf(key: String, value: V): Int {
            return sizeOfEntry(key, value).coerceAtLeast(1)
        }
    }

    fun get(key: String): V? = delegate[key]

    fun put(key: String, value: V): V? {
        val entryBytes = sizeOfEntry(key, value)
        if (entryBytes <= 0 || entryBytes > maxBytes) {
            return null
        }
        return delegate.put(key, value)
    }

    fun remove(key: String): V? = delegate.remove(key)

    fun evictByPrefix(prefix: String) {
        val matchingKeys = delegate.snapshot().keys.filter { it.startsWith(prefix) }
        matchingKeys.forEach { delegate.remove(it) }
    }

    fun evictAll() {
        delegate.evictAll()
    }

    fun sizeBytes(): Int = delegate.size()

    fun trimToSize(targetMaxBytes: Int) {
        delegate.trimToSize(targetMaxBytes.coerceAtLeast(0))
    }

    fun snapshotKeys(): List<String> = delegate.snapshot().keys.toList()
}

/**
 * Process-wide LRU bitmap cache sized to 1/8th of available JVM heap (clamped to [8 MB, 128 MB]).
 * Keyed by `{bookId}_{pageIndex}_{width}_{cropped}_{config}` to prevent stale hits on resize or crop toggle.
 */
@Singleton
class PageBitmapLruCache internal constructor(
    maxBytes: Int
) {
    @Inject
    constructor() : this(computeMaxCacheBytes(Runtime.getRuntime().maxMemory()))

    private val cache = ByteSizedLruCache<Bitmap>(maxBytes) { _, bitmap ->
        bitmap.allocationByteCount
    }

    fun get(key: String): Bitmap? {
        val cached = cache.get(key) ?: return null
        if (cached.isRecycled) {
            cache.remove(key)
            return null
        }
        return cached
    }

    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        cache.put(key, bitmap)
    }

    fun remove(key: String): Bitmap? = cache.remove(key)

    fun evictBook(bookId: String) {
        cache.evictByPrefix("${bookId}_")
    }

    fun evictAll() {
        cache.evictAll()
    }

    fun trimToHalf() {
        cache.trimToSize((cache.maxBytes / 2).coerceAtLeast(0))
    }

    fun sizeBytes(): Int = cache.sizeBytes()

    fun maxSizeBytes(): Int = cache.maxBytes

    companion object {
        const val MIN_CACHE_BYTES: Int = 8 * 1024 * 1024
        const val MAX_CACHE_BYTES: Long = 128L * 1024L * 1024L

        fun computeMaxCacheBytes(maxHeapBytes: Long): Int {
            val safeHeap = maxHeapBytes.coerceAtLeast(0L)
            val eighthHeap = safeHeap / 8L
            return min(eighthHeap, MAX_CACHE_BYTES)
                .toInt()
                .coerceAtLeast(MIN_CACHE_BYTES)
        }

        fun cacheKey(
            bookId: String,
            pageIndex: Int,
            width: Int,
            cropped: Boolean,
            config: Bitmap.Config
        ): String = cacheKey(bookId, pageIndex, width, cropped, config.name)

        fun cacheKey(
            bookId: String,
            pageIndex: Int,
            width: Int,
            cropped: Boolean,
            configName: String
        ): String = "${bookId}_${pageIndex}_${width}_${cropped}_${configName}"
    }
}
