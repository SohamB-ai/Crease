package com.crease.reader.ui.reader.overlays

import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.BookmarkEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RibbonBookmarkTest {

    @Test
    fun topRightHitZoneCoversTop15PercentAndRight30Percent() {
        val w = 1000f
        val h = 2000f

        assertTrue(RibbonGestureLogic.isInTopRightPullZone(x = 850f, y = 100f, viewportWidth = w, viewportHeight = h))
        assertTrue(RibbonGestureLogic.isInTopRightPullZone(x = 700f, y = 300f, viewportWidth = w, viewportHeight = h))

        // Outside left boundary of right 30%
        assertFalse(RibbonGestureLogic.isInTopRightPullZone(x = 699f, y = 100f, viewportWidth = w, viewportHeight = h))
        // Below top 15%
        assertFalse(RibbonGestureLogic.isInTopRightPullZone(x = 850f, y = 301f, viewportWidth = w, viewportHeight = h))
    }

    @Test
    fun distinguishesVerticalRibbonPullFromHorizontalCurlOrUpwardScroll() {
        val slop = 16f

        assertTrue(RibbonGestureLogic.isDownwardRibbonDrag(dx = 8f, dy = 48f, touchSlop = slop))
        assertFalse(RibbonGestureLogic.isCompetingGesture(dx = 8f, dy = 48f, touchSlop = slop))

        // Horizontal curl drag from top-right corner must yield to curl canvas
        assertFalse(RibbonGestureLogic.isDownwardRibbonDrag(dx = -42f, dy = 10f, touchSlop = slop))
        assertTrue(RibbonGestureLogic.isCompetingGesture(dx = -42f, dy = 10f, touchSlop = slop))

        // Upward drag yields immediately
        assertTrue(RibbonGestureLogic.isCompetingGesture(dx = 2f, dy = -24f, touchSlop = slop))
    }

    @Test
    fun pullThresholdsGovernPlacingAndRemovingRibbon() {
        assertFalse(
            RibbonGestureLogic.shouldToggleOnRelease(
                pullDy = 79f,
                isCurrentlyDropped = false,
                placeThresholdPx = 120f,
                removeThresholdPx = 80f
            )
        )
        assertTrue(
            RibbonGestureLogic.shouldToggleOnRelease(
                pullDy = 120f,
                isCurrentlyDropped = false,
                placeThresholdPx = 120f,
                removeThresholdPx = 80f
            )
        )
        assertTrue(
            RibbonGestureLogic.shouldToggleOnRelease(
                pullDy = 85f,
                isCurrentlyDropped = true,
                placeThresholdPx = 120f,
                removeThresholdPx = 80f
            )
        )
    }

    @Test
    fun ribbonToggleEnforcesSingleActiveRibbonPerBookAndSyncsTopBar() = runTest {
        val dao = FakeBookmarkDao()

        // Drop ribbon on page 5
        val placed = dao.toggleRibbonAtPage(
            bookId = "book-1",
            pageNumber = 5,
            scrollOffset = 0f,
            bookmarkId = "r-1",
            createdAt = 100L
        )
        assertTrue(placed)
        assertEquals(5, dao.getRibbonForBook("book-1")?.pageNumber)

        // Add regular bookmark on page 12 (does not disturb ribbon on page 5)
        dao.upsertBookmark(
            BookmarkEntity(
                id = "b-12",
                bookId = "book-1",
                pageNumber = 12,
                isRibbon = false,
                createdAt = 150L
            )
        )
        assertEquals(2, dao.currentRows().size)

        // Move ribbon to page 20 -> replaces page 5 ribbon, keeps regular bookmark on page 12
        val moved = dao.toggleRibbonAtPage(
            bookId = "book-1",
            pageNumber = 20,
            scrollOffset = 0f,
            bookmarkId = "r-2",
            createdAt = 200L
        )
        assertTrue(moved)
        val ribbons = dao.currentRows().filter { it.isRibbon }
        assertEquals(1, ribbons.size)
        assertEquals(20, ribbons.single().pageNumber)
        assertEquals(setOf(12, 20), dao.currentRows().map { it.pageNumber }.toSet())

        // Pulling again on page 20 removes the active ribbon
        val removed = dao.toggleRibbonAtPage(
            bookId = "book-1",
            pageNumber = 20,
            scrollOffset = 0f,
            bookmarkId = "r-3",
            createdAt = 300L
        )
        assertFalse(removed)
        assertNull(dao.getRibbonForBook("book-1"))
        assertEquals(listOf("b-12"), dao.currentRows().map { it.id })
    }

    private class FakeBookmarkDao : BookmarkDao {
        private val rows = MutableStateFlow<List<BookmarkEntity>>(emptyList())

        fun currentRows(): List<BookmarkEntity> = rows.value

        override fun observeBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>> =
            rows.map { list -> list.filter { it.bookId == bookId }.sortedBy { it.pageNumber } }

        override suspend fun getAllBookmarksOnce(): List<BookmarkEntity> = rows.value

        override fun observeRibbonForBook(bookId: String): Flow<BookmarkEntity?> =
            rows.map { list -> list.firstOrNull { it.bookId == bookId && it.isRibbon } }

        override suspend fun getRibbonForBook(bookId: String): BookmarkEntity? =
            rows.value.firstOrNull { it.bookId == bookId && it.isRibbon }

        override suspend fun findBookmarkForPage(bookId: String, pageNumber: Int): BookmarkEntity? =
            rows.value.firstOrNull { it.bookId == bookId && it.pageNumber == pageNumber }

        override suspend fun upsertBookmark(bookmark: BookmarkEntity) {
            rows.value = rows.value.filterNot { it.id == bookmark.id } + bookmark
        }

        override suspend fun deleteBookmarkById(bookmarkId: String) {
            rows.value = rows.value.filterNot { it.id == bookmarkId }
        }

        override suspend fun deleteBookmarksForPage(bookId: String, pageNumber: Int) {
            rows.value = rows.value.filterNot { it.bookId == bookId && it.pageNumber == pageNumber }
        }

        override suspend fun deleteRibbonForBook(bookId: String) {
            rows.value = rows.value.filterNot { it.bookId == bookId && it.isRibbon }
        }
    }
}
