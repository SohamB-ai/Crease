package com.crease.reader.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Offline-first Room SQLite database (`crease_db`, Version 1).
 */
@Database(
    entities = [
        BookEntity::class,
        BookmarkEntity::class,
        ReadingSessionEntity::class,
        CollectionEntity::class,
        BookCollectionCrossRef::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(CreaseTypeConverters::class)
abstract class CreaseDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun readingSessionDao(): ReadingSessionDao
    abstract fun collectionDao(): CollectionDao

    companion object {
        const val DATABASE_NAME = "crease_db"
    }
}
