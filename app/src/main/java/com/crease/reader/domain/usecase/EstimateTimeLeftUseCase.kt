package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.model.ReadingSession
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Estimates remaining reading time (`~18m left`, `1h 24m left`, `< 1m left`, `Done`)
 * from recorded [ReadingSession] history with mode-level and default fallbacks.
 */
class EstimateTimeLeftUseCase @Inject constructor() {

    fun filterValidSessions(sessions: List<ReadingSession>): List<ReadingSession> {
        return sessions.filter { session ->
            session.durationSeconds >= MIN_SESSION_DURATION_SECONDS &&
                abs(session.endPage - session.startPage) >= 1
        }
    }

    fun estimateSecondsPerPage(
        mode: ReadingMode,
        bookSessions: List<ReadingSession>,
        modeSessions: List<ReadingSession>
    ): Float {
        computePaceSecondsPerPage(bookSessions)?.let { return it }
        computePaceSecondsPerPage(modeSessions)?.let { return it }
        return defaultSecondsPerPage(mode)
    }

    fun estimateRemainingSeconds(
        book: Book,
        bookSessions: List<ReadingSession>,
        modeSessions: List<ReadingSession>
    ): Int? {
        if (book.totalPages <= 0) return null
        val remainingPages = (book.totalPages - 1 - book.currentPage).coerceAtLeast(0)
        if (remainingPages == 0) return 0
        val paceSec = estimateSecondsPerPage(book.readingMode, bookSessions, modeSessions)
        return (remainingPages * paceSec).roundToInt().coerceAtLeast(1)
    }

    fun formatTimeLeft(
        book: Book,
        bookSessions: List<ReadingSession>,
        modeSessions: List<ReadingSession>
    ): String? {
        val remainingSeconds = estimateRemainingSeconds(book, bookSessions, modeSessions) ?: return null
        return formatDurationSeconds(remainingSeconds)
    }

    fun formatDurationSeconds(remainingSeconds: Int): String {
        if (remainingSeconds <= 0) return "Done"
        if (remainingSeconds < 60) return "< 1m left"

        val totalMinutes = (remainingSeconds / 60f).roundToInt().coerceAtLeast(1)
        if (totalMinutes < 60) return "~${totalMinutes}m left"

        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (minutes == 0) {
            "~${hours}h left"
        } else {
            "~${hours}h ${minutes}m left"
        }
    }

    private fun computePaceSecondsPerPage(sessions: List<ReadingSession>): Float? {
        val valid = filterValidSessions(sessions)
        if (valid.isEmpty()) return null

        var totalSeconds = 0L
        var totalPages = 0L
        valid.forEach { session ->
            totalSeconds += session.durationSeconds.toLong()
            totalPages += abs(session.endPage - session.startPage).toLong()
        }
        if (totalPages <= 0L || totalSeconds <= 0L) return null

        return (totalSeconds.toFloat() / totalPages.toFloat())
            .coerceIn(MIN_PACE_SECONDS_PER_PAGE, MAX_PACE_SECONDS_PER_PAGE)
    }

    companion object {
        const val MIN_SESSION_DURATION_SECONDS = 10
        const val DEFAULT_BOOK_SECONDS_PER_PAGE = 75f
        const val DEFAULT_MANGA_SECONDS_PER_PAGE = 22f
        const val DEFAULT_MANHWA_SECONDS_PER_PAGE = 18f
        private const val MIN_PACE_SECONDS_PER_PAGE = 4f
        private const val MAX_PACE_SECONDS_PER_PAGE = 600f

        fun defaultSecondsPerPage(mode: ReadingMode): Float = when (mode) {
            ReadingMode.BOOK -> DEFAULT_BOOK_SECONDS_PER_PAGE
            ReadingMode.MANGA -> DEFAULT_MANGA_SECONDS_PER_PAGE
            ReadingMode.MANHWA -> DEFAULT_MANHWA_SECONDS_PER_PAGE
        }

        fun shouldRecordSession(durationSeconds: Int): Boolean =
            durationSeconds >= MIN_SESSION_DURATION_SECONDS
    }
}
