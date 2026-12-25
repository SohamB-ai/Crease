package com.crease.reader.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.crease.reader.domain.model.BookCollection

/**
 * Room entity representing custom library shelves (`collections` table).
 */
@Entity(
    tableName = "collections",
    indices = [
        Index(name = "idx_collections_sort_order", value = ["sort_order"])
    ]
)
data class CollectionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "color_hex")
    val colorHex: String? = null,
    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    fun toDomain(): BookCollection = BookCollection(
        id = id,
        name = name,
        colorHex = colorHex,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(collection: BookCollection): CollectionEntity = CollectionEntity(
            id = collection.id,
            name = collection.name,
            colorHex = collection.colorHex,
            sortOrder = collection.sortOrder,
            createdAt = collection.createdAt,
            updatedAt = collection.updatedAt
        )
    }
}

/**
 * Many-to-many join table linking books and collections (`book_collection_cross_ref`).
 */
@Entity(
    tableName = "book_collection_cross_ref",
    primaryKeys = ["book_id", "collection_id"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(name = "idx_cross_ref_book", value = ["book_id"]),
        Index(name = "idx_cross_ref_collection", value = ["collection_id"])
    ]
)
data class BookCollectionCrossRef(
    @ColumnInfo(name = "book_id")
    val bookId: String,
    @ColumnInfo(name = "collection_id")
    val collectionId: String,
    @ColumnInfo(name = "added_at")
    val addedAt: Long
)
