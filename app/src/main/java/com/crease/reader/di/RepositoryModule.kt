package com.crease.reader.di

import com.crease.reader.data.backup.AndroidLocalUriReadabilityChecker
import com.crease.reader.data.backup.LocalUriReadabilityChecker
import com.crease.reader.data.repository.BookRepositoryImpl
import com.crease.reader.domain.repository.BookRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt repository bindings.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindBookRepository(impl: BookRepositoryImpl): BookRepository

    @Binds
    @Singleton
    abstract fun bindLocalUriReadabilityChecker(
        impl: AndroidLocalUriReadabilityChecker
    ): LocalUriReadabilityChecker
}
