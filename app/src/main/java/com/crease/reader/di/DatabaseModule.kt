package com.crease.reader.di

import android.content.Context
import androidx.room.Room
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.CollectionDao
import com.crease.reader.data.local.db.CreaseDatabase
import com.crease.reader.data.local.db.ReadingSessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for the Room database and DAOs.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideCreaseDatabase(
        @ApplicationContext context: Context
    ): CreaseDatabase = Room.databaseBuilder(
        context,
        CreaseDatabase::class.java,
        CreaseDatabase.DATABASE_NAME
    ).build()

    @Provides
    fun provideBookDao(database: CreaseDatabase): BookDao = database.bookDao()

    @Provides
    fun provideBookmarkDao(database: CreaseDatabase): BookmarkDao = database.bookmarkDao()

    @Provides
    fun provideReadingSessionDao(database: CreaseDatabase): ReadingSessionDao = database.readingSessionDao()

    @Provides
    fun provideCollectionDao(database: CreaseDatabase): CollectionDao = database.collectionDao()
}
