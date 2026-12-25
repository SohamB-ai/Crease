package com.crease.reader.di

import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.engine.pdf.PdfDocumentEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt bindings for document rendering engines.
 *
 * [DocumentEngine] is intentionally unscoped so each Reader ViewModel receives its own
 * stateful engine instance and closes its [android.graphics.pdf.PdfRenderer] in `onCleared()`,
 * while caches ([com.crease.reader.engine.pdf.PageBitmapLruCache],
 * [com.crease.reader.engine.pdf.AutoMarginCropper]) remain process-wide singletons.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class EngineModule {

    @Binds
    abstract fun bindDocumentEngine(impl: PdfDocumentEngine): DocumentEngine
}
