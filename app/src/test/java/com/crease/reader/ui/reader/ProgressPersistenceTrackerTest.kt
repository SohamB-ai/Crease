package com.crease.reader.ui.reader

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressPersistenceTrackerTest {

    @Test
    fun skipsRedundantFlushWhenUnchangedFromSeed() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val tracker = ProgressPersistenceTracker { persisted.add(it) }

        tracker.seedSaved(ReadingProgressSnapshot(bookId = "b1", currentPage = 10, verticalScrollOffset = 0.25f))
        assertFalse(tracker.stage(bookId = "b1", currentPage = 10, verticalScrollOffset = 0.25f))
        assertFalse(tracker.flushIfDirty())
        assertTrue(persisted.isEmpty())
    }

    @Test
    fun stagesAndFlushesUpdatedPageAndManhwaOffset() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val tracker = ProgressPersistenceTracker { persisted.add(it) }

        tracker.seedSaved(ReadingProgressSnapshot(bookId = "b1", currentPage = 0, verticalScrollOffset = 0f))
        assertTrue(tracker.stage(bookId = "b1", currentPage = 14, verticalScrollOffset = 0.625f))
        // Staging identical value twice is ignored
        assertFalse(tracker.stage(bookId = "b1", currentPage = 14, verticalScrollOffset = 0.625f))

        assertTrue(tracker.flushIfDirty())
        assertEquals(
            listOf(ReadingProgressSnapshot(bookId = "b1", currentPage = 14, verticalScrollOffset = 0.625f)),
            persisted
        )

        // Second flush without new changes is a no-op
        assertFalse(tracker.flushIfDirty())
        assertEquals(1, persisted.size)
    }

    @Test
    fun clampsOutOfRangePageAndOffsetValues() = runTest {
        val persisted = mutableListOf<ReadingProgressSnapshot>()
        val tracker = ProgressPersistenceTracker { persisted.add(it) }

        assertTrue(tracker.stage(bookId = "b2", currentPage = -3, verticalScrollOffset = 1.75f))
        assertTrue(tracker.flushIfDirty())
        assertEquals(
            ReadingProgressSnapshot(bookId = "b2", currentPage = 0, verticalScrollOffset = 1f),
            persisted.single()
        )
    }
}
