package com.crease.reader.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode

/**
 * Room entity representing the `books` table in `crease_db`.
 */
@Entity(
    tableName = "books",
    indices = [
        Index(value = ["uri_string"], unique = true),
        Index(name = "idx_books_last_read", value = ["last_read_at"], orders = [Index.Order.DESC]),
        Index(name = "idx_books_file_hash", value = ["file_hash"])
    ]
)
data class BookEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "author")
    val author: String? = null,
    @ColumnInfo(name = "uri_string")
    val uriString: String,
    @ColumnInfo(name = "file_hash")
    val fileHash: String,
    @ColumnInfo(name = "file_format", defaultValue = "'PDF'")
    val fileFormat: FileFormat = FileFormat.PDF,
    @ColumnInfo(name = "reading_mode", defaultValue = "'BOOK'")
    val readingMode: ReadingMode = ReadingMode.BOOK,
    @ColumnInfo(name = "total_pages", defaultValue = "0")
    val totalPages: Int = 0,
    @ColumnInfo(name = "current_page", defaultValue = "0")
    val currentPage: Int = 0,
    @ColumnInfo(name = "vertical_scroll_offset", defaultValue = "0.0")
    val verticalScrollOffset: Float = 0f,
    @ColumnInfo(name = "cover_image_path")
    val coverImagePath: String? = null,
    @ColumnInfo(name = "is_auto_crop_enabled", defaultValue = "1")
    val isAutoCropEnabled: Boolean = true,
    @ColumnInfo(name = "custom_theme_override")
    val customThemeOverride: ReaderTheme? = null,
    @ColumnInfo(name = "custom_kelvin_override")
    val customKelvinOverride: Int? = null,
    @ColumnInfo(name = "is_favorite", defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "last_read_at")
    val lastReadAt: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    fun toDomain(): Book = Book(
        id = id,
        title = title,
        author = author,
        uriString = uriString,
        fileHash = fileHash,
        fileFormat = fileFormat,
        readingMode = readingMode,
        totalPages = totalPages,
        currentPage = currentPage,
        verticalScrollOffset = verticalScrollOffset,
        coverImagePath = coverImagePath,
        isAutoCropEnabled = isAutoCropEnabled,
        customThemeOverride = customThemeOverride,
        customKelvinOverride = customKelvinOverride,
        isFavorite = isFavorite,
        lastReadAt = lastReadAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(book: Book): BookEntity = BookEntity(
            id = book.id,
            title = book.title,
            author = book.author,
            uriString = book.uriString,
            fileHash = book.fileHash,
            fileFormat = book.fileFormat,
            readingMode = book.readingMode,
            totalPages = book.totalPages,
            currentPage = book.currentPage,
            verticalScrollOffset = book.verticalScrollOffset,
            coverImagePath = book.coverImagePath,
            isAutoCropEnabled = book.isAutoCropEnabled,
            customThemeOverride = book.customThemeOverride,
            customKelvinOverride = book.customKelvinOverride,
            isFavorite = book.isFavorite,
            lastReadAt = book.lastReadAt,
            createdAt = book.createdAt,
            updatedAt = book.updatedAt
        )
    }
}
