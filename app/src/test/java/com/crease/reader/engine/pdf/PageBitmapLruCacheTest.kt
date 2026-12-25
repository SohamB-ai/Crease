package com.crease.reader.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PageBitmapLruCacheTest {

    @Test
    fun cacheKeyProducesExactStructuredFormat() {
        val key = PageBitmapLruCache.cacheKey(
            bookId = "book123",
            pageIndex = 7,
            width = 1080,
            cropped = true,
            configName = "ARGB_8888"
        )

        assertEquals("book123_7_1080_true_ARGB_8888", key)
    }

    @Test
    fun computeMaxCacheBytesClampsBetweenEightAndOneTwentyEightMegabytes() {
        val mb = 1024L * 1024L

        assertEquals(
            8 * 1024 * 1024,
            PageBitmapLruCache.computeMaxCacheBytes(16L * mb)
        )
        assertEquals(
            32 * 1024 * 1024,
            PageBitmapLruCache.computeMaxCacheBytes(256L * mb)
        )
        assertEquals(
            128 * 1024 * 1024,
            PageBitmapLruCache.computeMaxCacheBytes(2048L * mb)
        )
    }

    @Test
    fun lruCacheEvictsLeastRecentlyUsedEntriesWhenCapacityExceeded() {
        val cache = ByteSizedLruCache<ByteArray>(maxBytes = 100) { _, bytes -> bytes.size }

        cache.put("p1", ByteArray(40))
        cache.put("p2", ByteArray(40))
        assertEquals(80, cache.sizeBytes())

        // Touch p1 so p2 becomes least recently used
        assertNotNull(cache.get("p1"))

        cache.put("p3", ByteArray(40))

        assertNotNull(cache.get("p1"))
        assertNull(cache.get("p2"))
        assertNotNull(cache.get("p3"))
        assertEquals(80, cache.sizeBytes())
    }

    @Test
    fun oversizedEntryIsRejectedAndPrefixEvictionTargetsOnlyMatchingBook() {
        val cache = ByteSizedLruCache<ByteArray>(maxBytes = 100) { _, bytes -> bytes.size }

        cache.put("bookA_0_1080_true_ARGB_8888", ByteArray(30))
        cache.put("bookA_1_1080_true_ARGB_8888", ByteArray(30))
        cache.put("bookB_0_1080_false_RGB_565", ByteArray(30))

        // Oversized entry (> 100 bytes) must not evict valid entries
        cache.put("bookB_1_1080_false_RGB_565", ByteArray(150))
        assertEquals(90, cache.sizeBytes())

        cache.evictByPrefix("bookA_")

        assertNull(cache.get("bookA_0_1080_true_ARGB_8888"))
        assertNull(cache.get("bookA_1_1080_true_ARGB_8888"))
        assertNotNull(cache.get("bookB_0_1080_false_RGB_565"))
        assertEquals(30, cache.sizeBytes())
    }
}
