package com.crease.reader.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data access object for `collections` and `book_collection_cross_ref`.
 */
@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY sort_order ASC, name ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY sort_order ASC, name ASC")
    suspend fun getAllCollectionsOnce(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :collectionId LIMIT 1")
    suspend fun getCollectionById(collectionId: String): CollectionEntity?

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM collections")
    suspend fun getMaxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(collection: CollectionEntity)

    @Query("UPDATE collections SET name = :name, updated_at = :updatedAt WHERE id = :collectionId")
    suspend fun renameCollection(collectionId: String, name: String, updatedAt: Long)

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollectionById(collectionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookToCollection(crossRef: BookCollectionCrossRef)

    @Query("DELETE FROM book_collection_cross_ref WHERE book_id = :bookId AND collection_id = :collectionId")
    suspend fun removeBookFromCollection(bookId: String, collectionId: String)

    @Query("SELECT * FROM book_collection_cross_ref")
    fun observeAllCrossRefs(): Flow<List<BookCollectionCrossRef>>

    @Query("SELECT * FROM book_collection_cross_ref")
    suspend fun getAllCrossRefsOnce(): List<BookCollectionCrossRef>

    @Query("SELECT collection_id FROM book_collection_cross_ref WHERE book_id = :bookId")
    fun observeCollectionIdsForBook(bookId: String): Flow<List<String>>

    @Query(
        """
        SELECT b.* FROM books b
        INNER JOIN book_collection_cross_ref ref ON b.id = ref.book_id
        WHERE ref.collection_id = :collectionId
        ORDER BY ref.added_at DESC
        """
    )
    fun observeBooksInCollection(collectionId: String): Flow<List<BookEntity>>
}
