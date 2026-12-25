package com.crease.reader.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for Jetpack Preferences DataStore (`crease_reader_prefs`).
 */
@Module
@InstallIn(SingletonComponent::class)
object PreferencesModule {

    private const val PREFS_FILE_NAME = "crease_reader_prefs"

    @Provides
    @Singleton
    fun provideReaderPreferencesDataStore(
        @ApplicationContext context: Context
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile(PREFS_FILE_NAME) }
    )
}
