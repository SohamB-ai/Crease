package com.crease.reader.engine.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaSpreadSplitterTest {

    @Test
    fun splitsDoublePageSpreadsInRtlOrderWhenEnabled() {
        // Page 0: portrait (0.70), Page 1: wide spread (1.50), Page 2: borderline (1.15), Page 3: spread (1.30)
        val ratios = listOf(0.70f, 1.50f, 1.15f, 1.30f)
        val index = MangaSpreadIndex.build(ratios, splitEnabled = true)

        assertTrue(MangaSpreadIndex.isSpreadAspectRatio(1.16f))
        assertFalse(MangaSpreadIndex.isSpreadAspectRatio(1.15f))

        // 4 physical pages -> 2 spreads expand -> 6 logical RTL pages
        assertEquals(6, index.virtualPageCount)

        // Virtual 0 -> physical 0 FULL
        assertEquals(PhysicalPageSlice(0, PageHalf.FULL, 0.70f), index.sliceForVirtual(0))
        // Virtual 1 -> physical 1 RIGHT half first
        assertEquals(PhysicalPageSlice(1, PageHalf.RIGHT, 1.50f), index.sliceForVirtual(1))
        // Virtual 2 -> physical 1 LEFT half second
        assertEquals(PhysicalPageSlice(1, PageHalf.LEFT, 1.50f), index.sliceForVirtual(2))
        // Virtual 3 -> physical 2 FULL (1.15 is NOT > 1.15)
        assertEquals(PhysicalPageSlice(2, PageHalf.FULL, 1.15f), index.sliceForVirtual(3))
        // Virtual 4 -> physical 3 RIGHT half
        assertEquals(PhysicalPageSlice(3, PageHalf.RIGHT, 1.30f), index.sliceForVirtual(4))
        // Virtual 5 -> physical 3 LEFT half
        assertEquals(PhysicalPageSlice(3, PageHalf.LEFT, 1.30f), index.sliceForVirtual(5))

        // Logical aspect ratio of each half spread is half the physical width/height
        assertEquals(0.75f, index.sliceForVirtual(1).logicalAspectRatio, 0.001f)
    }

    @Test
    fun remapsPagesPreservingPhysicalPositionWhenTogglingSpreadSplit() {
        val ratios = listOf(0.70f, 1.50f, 0.70f, 1.40f)
        val splitIndex = MangaSpreadIndex.build(ratios, splitEnabled = true)
        val unsplitIndex = MangaSpreadIndex.build(ratios, splitEnabled = false)

        assertEquals(4, unsplitIndex.virtualPageCount)
        assertEquals(6, splitIndex.virtualPageCount)

        // Reading LEFT half of spread at physical page 1 (virtual 2) -> unsplit page 1
        assertEquals(1, unsplitIndex.remapPage(splitIndex, currentVirtualPage = 2))
        // Unsplit physical page 3 -> first virtual half of spread 3 (virtual 4 = RIGHT half)
        assertEquals(4, splitIndex.remapPage(unsplitIndex, currentVirtualPage = 3))
        // Unsplit physical page 2 -> split virtual page 3
        assertEquals(3, splitIndex.remapPage(unsplitIndex, currentVirtualPage = 2))
    }
}
