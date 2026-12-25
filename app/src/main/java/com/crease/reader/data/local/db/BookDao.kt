package com.crease.reader.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.crease.reader.domain.model.ReaderTheme
import kotlinx.coroutines.flow.Flow

/**
 * Data access object for the `books` table.
 */
@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY COALESCE(last_read_at, updated_at, created_at) DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY created_at ASC")
    suspend fun getAllBooksOnce(): List<BookEntity>

    @Query(
        """
        SELECT * FROM books
        ORDER BY CASE WHEN last_read_at IS NULL THEN 1 ELSE 0 END ASC,
                 last_read_at DESC,
                 created_at DESC
        LIMIT 1
        """
    )
    fun observeMostRecentBook(): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    fun observeBookById(bookId: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: String): BookEntity?

    @Query("SELECT * FROM books WHERE file_hash = :fileHash LIMIT 1")
    suspend fun findByFileHash(fileHash: String): BookEntity?

    @Query("SELECT * FROM books WHERE uri_string = :uriString LIMIT 1")
    suspend fun findByUri(uriString: String): BookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: BookEntity)

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query(
        """
        UPDATE books
        SET current_page = :currentPage,
            vertical_scroll_offset = :verticalScrollOffset,
            last_read_at = :lastReadAt,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateProgress(
        bookId: String,
        currentPage: Int,
        verticalScrollOffset: Float,
        lastReadAt: Long,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET reading_mode = :readingMode,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateReadingMode(
        bookId: String,
        readingMode: com.crease.reader.domain.model.ReadingMode,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET total_pages = :totalPages,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateTotalPages(
        bookId: String,
        totalPages: Int,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET is_auto_crop_enabled = :enabled,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateAutoCropEnabled(
        bookId: String,
        enabled: Boolean,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET title = :title,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateTitle(
        bookId: String,
        title: String,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET uri_string = :uriString,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateUriString(
        bookId: String,
        uriString: String,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET custom_theme_override = :themeOverride,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateBookThemeOverride(
        bookId: String,
        themeOverride: ReaderTheme?,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET custom_kelvin_override = :kelvinOverride,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateBookKelvinOverride(
        bookId: String,
        kelvinOverride: Int?,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE books
        SET custom_theme_override = :themeOverride,
            custom_kelvin_override = :kelvinOverride,
            updated_at = :updatedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateBookAppearanceOverride(
        bookId: String,
        themeOverride: ReaderTheme?,
        kelvinOverride: Int?,
        updatedAt: Long
    )

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: String)
}
