package com.crease.reader.di

import com.crease.reader.domain.repository.ContinueReadingWidgetUpdater
import com.crease.reader.ui.widget.GlanceWidgetUpdater
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetModule {

    @Binds
    @Singleton
    abstract fun bindContinueReadingWidgetUpdater(
        impl: GlanceWidgetUpdater
    ): ContinueReadingWidgetUpdater
}
