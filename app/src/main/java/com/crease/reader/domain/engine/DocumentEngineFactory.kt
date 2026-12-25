package com.crease.reader.domain.engine

import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.engine.cbz.CbzDocumentEngine
import com.crease.reader.engine.epub.EpubDocumentEngine
import com.crease.reader.engine.manga.SpreadSplittingDocumentEngine
import com.crease.reader.engine.pdf.PageBitmapLruCache
import com.crease.reader.engine.pdf.PdfDocumentEngine
import javax.inject.Inject
import javax.inject.Provider

/**
 * Active document engine bundle created per Reader session based on [FileFormat].
 */
class ManagedDocumentSession(
    val engine: DocumentEngine,
    val epubEngine: EpubDocumentEngine? = null,
    val spreadEngine: SpreadSplittingDocumentEngine? = null
)

/**
 * Unified factory routing `PDF`, `CBZ`, and `EPUB` documents to their format-specific
 * [DocumentEngine], automatically attaching [SpreadSplittingDocumentEngine] for paged
 * graphic formats (`PDF`, `CBZ`).
 */
class DocumentEngineFactory @Inject constructor(
    private val pdfEngineProvider: Provider<PdfDocumentEngine>,
    private val cbzEngineProvider: Provider<CbzDocumentEngine>,
    private val epubEngineProvider: Provider<EpubDocumentEngine>,
    private val bitmapCache: PageBitmapLruCache
) {
    fun create(
        format: FileFormat,
        readingMode: ReadingMode,
        splitMangaSpreads: Boolean
    ): ManagedDocumentSession {
        return when (format) {
            FileFormat.EPUB -> {
                val epub = epubEngineProvider.get()
                ManagedDocumentSession(
                    engine = epub,
                    epubEngine = epub,
                    spreadEngine = null
                )
            }

            FileFormat.CBZ -> {
                val cbz = cbzEngineProvider.get()
                val spread = SpreadSplittingDocumentEngine(
                    delegate = cbz,
                    bitmapCache = bitmapCache,
                    initialSplitEnabled = readingMode == ReadingMode.MANGA && splitMangaSpreads
                )
                ManagedDocumentSession(
                    engine = spread,
                    epubEngine = null,
                    spreadEngine = spread
                )
            }

            FileFormat.PDF -> {
                val pdf = pdfEngineProvider.get()
                val spread = SpreadSplittingDocumentEngine(
                    delegate = pdf,
                    bitmapCache = bitmapCache,
                    initialSplitEnabled = readingMode == ReadingMode.MANGA && splitMangaSpreads
                )
                ManagedDocumentSession(
                    engine = spread,
                    epubEngine = null,
                    spreadEngine = spread
                )
            }
        }
    }
}
