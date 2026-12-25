package com.crease.reader.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.crease.reader.domain.model.ReadingSession

/**
 * Room entity representing the `reading_sessions` table for pace & time-left calculations.
 */
@Entity(
    tableName = "reading_sessions",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(name = "idx_reading_sessions_book_started", value = ["book_id", "started_at"])
    ]
)
data class ReadingSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "book_id")
    val bookId: String,
    @ColumnInfo(name = "start_page")
    val startPage: Int,
    @ColumnInfo(name = "end_page")
    val endPage: Int,
    @ColumnInfo(name = "duration_seconds")
    val durationSeconds: Int,
    @ColumnInfo(name = "started_at")
    val startedAt: Long
) {
    fun toDomain(): ReadingSession = ReadingSession(
        id = id,
        bookId = bookId,
        startPage = startPage,
        endPage = endPage,
        durationSeconds = durationSeconds,
        startedAt = startedAt
    )

    companion object {
        fun fromDomain(session: ReadingSession): ReadingSessionEntity = ReadingSessionEntity(
            id = session.id,
            bookId = session.bookId,
            startPage = session.startPage,
            endPage = session.endPage,
            durationSeconds = session.durationSeconds,
            startedAt = session.startedAt
        )
    }
}
