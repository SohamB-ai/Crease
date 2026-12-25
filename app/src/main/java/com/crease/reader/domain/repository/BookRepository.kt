package com.crease.reader.domain.repository

import android.net.Uri
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.Bookmark
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.model.ReadingSession
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for library persistence and SAF PDF import.
 */
interface BookRepository {
    fun observeAllBooks(): Flow<List<Book>>
    fun observeMostRecentBook(): Flow<Book?>
    fun observeBookById(bookId: String): Flow<Book?>

    suspend fun preparePdfImport(uri: Uri): Result<ImportCandidate>
    suspend fun confirmImport(
        candidate: ImportCandidate,
        finalTitle: String,
        selectedMode: ReadingMode
    ): Book

    suspend fun discardPendingImport(candidate: ImportCandidate)
    suspend fun updateReadingProgress(
        bookId: String,
        currentPage: Int,
        verticalScrollOffset: Float
    )
    suspend fun updateReadingMode(bookId: String, readingMode: ReadingMode)
    suspend fun updateAutoCropEnabled(bookId: String, enabled: Boolean)
    suspend fun updateBookThemeOverride(bookId: String, themeOverride: ReaderTheme?)
    suspend fun updateBookKelvinOverride(bookId: String, kelvinOverride: Int?)
    suspend fun updateBookAppearanceOverride(
        bookId: String,
        themeOverride: ReaderTheme?,
        kelvinOverride: Int?
    )
    suspend fun renameBook(bookId: String, newTitle: String)
    suspend fun relinkBookUri(bookId: String, newUri: Uri)
    fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>>
    fun observeBookmarkedPages(bookId: String): Flow<Set<Int>>
    suspend fun toggleBookmark(
        bookId: String,
        pageNumber: Int,
        scrollOffset: Float = 0f
    )
    suspend fun toggleRibbonBookmark(
        bookId: String,
        pageNumber: Int,
        scrollOffset: Float = 0f
    ): Boolean
    suspend fun deleteBookmark(bookmarkId: String)
    fun observeAllReadingSessions(): Flow<List<ReadingSession>>
    fun observeSessionsForBook(bookId: String): Flow<List<ReadingSession>>
    suspend fun recordReadingSession(
        bookId: String,
        startPage: Int,
        endPage: Int,
        durationSeconds: Int,
        startedAt: Long
    )
    suspend fun deleteBook(bookId: String)
}
