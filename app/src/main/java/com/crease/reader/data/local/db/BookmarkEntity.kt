package com.crease.reader.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.crease.reader.domain.model.Bookmark

/**
 * Room entity representing the `bookmarks` table (page anchors and tactile ribbons).
 */
@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(name = "idx_bookmarks_book_page", value = ["book_id", "page_number"])
    ]
)
data class BookmarkEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "book_id")
    val bookId: String,
    @ColumnInfo(name = "page_number")
    val pageNumber: Int,
    @ColumnInfo(name = "scroll_offset", defaultValue = "0.0")
    val scrollOffset: Float = 0f,
    @ColumnInfo(name = "label")
    val label: String? = null,
    @ColumnInfo(name = "is_ribbon", defaultValue = "0")
    val isRibbon: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
) {
    fun toDomain(): Bookmark = Bookmark(
        id = id,
        bookId = bookId,
        pageNumber = pageNumber,
        scrollOffset = scrollOffset,
        label = label,
        isRibbon = isRibbon,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(bookmark: Bookmark): BookmarkEntity = BookmarkEntity(
            id = bookmark.id,
            bookId = bookmark.bookId,
            pageNumber = bookmark.pageNumber,
            scrollOffset = bookmark.scrollOffset,
            label = bookmark.label,
            isRibbon = bookmark.isRibbon,
            createdAt = bookmark.createdAt
        )
    }
}
