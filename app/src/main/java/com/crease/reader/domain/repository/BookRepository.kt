package com.crease.reader.domain.repository

import android.net.Uri
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReadingMode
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
    fun observeBookmarkedPages(bookId: String): Flow<Set<Int>>
    suspend fun toggleBookmark(
        bookId: String,
        pageNumber: Int,
        scrollOffset: Float = 0f
    )
    suspend fun deleteBook(bookId: String)
}
