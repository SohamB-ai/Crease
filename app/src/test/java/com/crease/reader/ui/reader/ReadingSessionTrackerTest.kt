package com.crease.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingSessionTrackerTest {

    @Test
    fun ignoresSessionsShorterThan10Seconds() {
        var nowElapsed = 1_000L
        var nowWall = 50_000L
        val tracker = ReadingSessionTracker(
            minDurationSeconds = 10,
            elapsedMsProvider = { nowElapsed },
            wallTimeMsProvider = { nowWall }
        )

        tracker.startOrResume("book-1", currentPage = 3)
        assertTrue(tracker.isActive)

        nowElapsed += 9_500L
        val shortSession = tracker.pauseAndCollect(currentPage = 4)
        assertNull(shortSession)
        assertFalse(tracker.isActive)
    }

    @Test
    fun emitsSessionWhenDurationMeetsOrExceedsThreshold() {
        var nowElapsed = 10_000L
        var nowWall = 1_700_000_000_000L
        val tracker = ReadingSessionTracker(
            minDurationSeconds = 10,
            elapsedMsProvider = { nowElapsed },
            wallTimeMsProvider = { nowWall }
        )

        tracker.startOrResume("book-1", currentPage = 12)
        // Calling startOrResume while already active for same book preserves start timestamp
        nowElapsed += 5_000L
        tracker.startOrResume("book-1", currentPage = 13)

        nowElapsed += 20_000L // total 25s
        val recorded = tracker.pauseAndCollect(currentPage = 18)
        assertNotNull(recorded)
        assertEquals("book-1", recorded!!.bookId)
        assertEquals(12, recorded.startPage)
        assertEquals(18, recorded.endPage)
        assertEquals(25, recorded.durationSeconds)
        assertEquals(1_700_000_000_000L, recorded.startedAt)

        // Second pause without resume is a no-op
        assertNull(tracker.pauseAndCollect(currentPage = 18))
    }
}
