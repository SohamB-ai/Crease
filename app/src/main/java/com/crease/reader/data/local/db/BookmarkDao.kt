package com.crease.reader.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data access object for the `bookmarks` table.
 */
@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE book_id = :bookId ORDER BY page_number ASC, created_at DESC")
    fun observeBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY created_at ASC")
    suspend fun getAllBookmarksOnce(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE book_id = :bookId AND is_ribbon = 1 LIMIT 1")
    fun observeRibbonForBook(bookId: String): Flow<BookmarkEntity?>

    @Query("SELECT * FROM bookmarks WHERE book_id = :bookId AND is_ribbon = 1 LIMIT 1")
    suspend fun getRibbonForBook(bookId: String): BookmarkEntity?

    @Query(
        """
        SELECT * FROM bookmarks
        WHERE book_id = :bookId AND page_number = :pageNumber
        LIMIT 1
        """
    )
    suspend fun findBookmarkForPage(bookId: String, pageNumber: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: String)

    @Query("DELETE FROM bookmarks WHERE book_id = :bookId AND page_number = :pageNumber")
    suspend fun deleteBookmarksForPage(bookId: String, pageNumber: Int)

    @Query("DELETE FROM bookmarks WHERE book_id = :bookId AND is_ribbon = 1")
    suspend fun deleteRibbonForBook(bookId: String)

    /**
     * Toggles the single active ribbon bookmark (`is_ribbon = 1`) for [bookId].
     *
     * - If the active ribbon is already on [pageNumber], removes it and returns `false`.
     * - Otherwise clears any prior ribbon for [bookId], deduplicates [pageNumber],
     *   persists a new ribbon row at [pageNumber], and returns `true`.
     */
    @Transaction
    suspend fun toggleRibbonAtPage(
        bookId: String,
        pageNumber: Int,
        scrollOffset: Float,
        bookmarkId: String,
        createdAt: Long
    ): Boolean {
        val existingRibbon = getRibbonForBook(bookId)
        if (existingRibbon != null && existingRibbon.pageNumber == pageNumber) {
            deleteRibbonForBook(bookId)
            return false
        }
        deleteRibbonForBook(bookId)
        deleteBookmarksForPage(bookId, pageNumber)
        upsertBookmark(
            BookmarkEntity(
                id = bookmarkId,
                bookId = bookId,
                pageNumber = pageNumber,
                scrollOffset = scrollOffset,
                label = null,
                isRibbon = true,
                createdAt = createdAt
            )
        )
        return true
    }
}
