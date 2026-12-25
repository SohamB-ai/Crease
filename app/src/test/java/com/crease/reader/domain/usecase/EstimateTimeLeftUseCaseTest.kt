package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.model.ReadingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimateTimeLeftUseCaseTest {

    private val useCase = EstimateTimeLeftUseCase()

    @Test
    fun usesDefaultModePacesWhenNoValidSessionsExist() {
        assertEquals(
            75f,
            useCase.estimateSecondsPerPage(ReadingMode.BOOK, emptyList(), emptyList()),
            0.001f
        )
        assertEquals(
            22f,
            useCase.estimateSecondsPerPage(ReadingMode.MANGA, emptyList(), emptyList()),
            0.001f
        )
        assertEquals(
            18f,
            useCase.estimateSecondsPerPage(ReadingMode.MANHWA, emptyList(), emptyList()),
            0.001f
        )
    }

    @Test
    fun prefersBookSessionsOverModeSessionsAndFiltersShortSessions() {
        val ignoredShortSession = ReadingSession(
            id = "s0",
            bookId = "b1",
            startPage = 0,
            endPage = 5,
            durationSeconds = 9, // < 10s threshold -> must be ignored
            startedAt = 1_000L
        )
        val validBookSession = ReadingSession(
            id = "s1",
            bookId = "b1",
            startPage = 10,
            endPage = 20, // 10 pages
            durationSeconds = 300, // 30s/page
            startedAt = 2_000L
        )
        val otherBookModeSession = ReadingSession(
            id = "s2",
            bookId = "b2",
            startPage = 0,
            endPage = 10,
            durationSeconds = 600, // 60s/page
            startedAt = 3_000L
        )

        val pace = useCase.estimateSecondsPerPage(
            mode = ReadingMode.BOOK,
            bookSessions = listOf(ignoredShortSession, validBookSession),
            modeSessions = listOf(otherBookModeSession)
        )
        assertEquals(30f, pace, 0.001f)

        // When book has only invalid/short sessions, falls back to mode sessions
        val fallbackPace = useCase.estimateSecondsPerPage(
            mode = ReadingMode.BOOK,
            bookSessions = listOf(ignoredShortSession),
            modeSessions = listOf(otherBookModeSession)
        )
        assertEquals(60f, fallbackPace, 0.001f)
    }

    @Test
    fun formatsMinutesHoursSubMinuteAndDoneCleanly() {
        val doneBook = sampleBook(totalPages = 100, currentPage = 99)
        assertEquals("Done", useCase.formatTimeLeft(doneBook, emptyList(), emptyList()))

        val zeroPageBook = sampleBook(totalPages = 0, currentPage = 0)
        assertNull(useCase.formatTimeLeft(zeroPageBook, emptyList(), emptyList()))

        assertEquals("< 1m left", useCase.formatDurationSeconds(42))
        assertEquals("~18m left", useCase.formatDurationSeconds(18 * 60))
        assertEquals("~1h 24m left", useCase.formatDurationSeconds((84) * 60))
        assertEquals("~2h left", useCase.formatDurationSeconds(120 * 60))
    }

    @Test
    fun validatesSessionDurationThreshold() {
        assertFalse(EstimateTimeLeftUseCase.shouldRecordSession(0))
        assertFalse(EstimateTimeLeftUseCase.shouldRecordSession(9))
        assertTrue(EstimateTimeLeftUseCase.shouldRecordSession(10))
        assertTrue(EstimateTimeLeftUseCase.shouldRecordSession(120))
    }

    private fun sampleBook(totalPages: Int, currentPage: Int): Book = Book(
        id = "b1",
        title = "Sample",
        uriString = "content://sample/1",
        fileHash = "hash",
        readingMode = ReadingMode.BOOK,
        totalPages = totalPages,
        currentPage = currentPage,
        createdAt = 1L,
        updatedAt = 1L
    )
}
