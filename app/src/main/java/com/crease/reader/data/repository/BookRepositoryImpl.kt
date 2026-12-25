package com.crease.reader.data.repository

import android.net.Uri
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.BookEntity
import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.BookmarkEntity
import com.crease.reader.data.local.db.ReadingSessionDao
import com.crease.reader.data.local.db.ReadingSessionEntity
import com.crease.reader.data.local.storage.CoverCacheManager
import com.crease.reader.data.local.storage.PartialFileHasher
import com.crease.reader.data.local.storage.SafPermissionManager
import com.crease.reader.domain.engine.PdfAccessException
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.Bookmark
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.model.ReadingSession
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.domain.usecase.DetectReadingModeUseCase
import com.crease.reader.domain.usecase.EstimateTimeLeftUseCase
import com.crease.reader.domain.usecase.FormatTitleUseCase
import com.crease.reader.engine.pdf.AutoMarginCropper
import com.crease.reader.engine.pdf.PageBitmapLruCache
import com.crease.reader.engine.pdf.PdfDocumentEngine
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first repository combining Room persistence with SAF PDF import, hashing,
 * cover caching, reading sessions, and safe cache cleanup.
 */
@Singleton
class BookRepositoryImpl @Inject constructor(
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao,
    private val readingSessionDao: ReadingSessionDao,
    private val safPermissionManager: SafPermissionManager,
    private val partialFileHasher: PartialFileHasher,
    private val coverCacheManager: CoverCacheManager,
    private val autoMarginCropper: AutoMarginCropper,
    private val pageBitmapLruCache: PageBitmapLruCache,
    private val formatTitleUseCase: FormatTitleUseCase,
    private val detectReadingModeUseCase: DetectReadingModeUseCase
) : BookRepository {

    override fun observeAllBooks(): Flow<List<Book>> =
        bookDao.observeAllBooks().map { entities -> entities.map { it.toDomain() } }

    override fun observeMostRecentBook(): Flow<Book?> =
        bookDao.observeMostRecentBook().map { it?.toDomain() }

    override fun observeBookById(bookId: String): Flow<Book?> =
        bookDao.observeBookById(bookId).map { it?.toDomain() }

    override suspend fun preparePdfImport(uri: Uri): Result<ImportCandidate> =
        withContext(Dispatchers.IO) {
            val candidateId = UUID.randomUUID().toString()
            var extractedCoverPath: String? = null
            try {
                safPermissionManager.takePersistableReadPermission(uri)

                val metadata = safPermissionManager.queryMetadata(uri)
                val fileHash = try {
                    safPermissionManager.openInputStream(uri)?.use { stream ->
                        partialFileHasher.computePartialSha256(stream, metadata.sizeBytes)
                    } ?: throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "Unable to open PDF stream for hashing."
                    )
                } catch (e: PdfAccessException) {
                    throw e
                } catch (e: SecurityException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "Missing read permission for $uri",
                        e
                    )
                } catch (e: FileNotFoundException) {
                    throw PdfAccessException(
                        PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                        "PDF file not found at $uri",
                        e
                    )
                }

                val existingByHash = bookDao.findByFileHash(fileHash)
                val existingByUri = bookDao.findByUri(uri.toString())
                val duplicate = existingByHash ?: existingByUri

                val extraction = coverCacheManager.extractCoverAndSamples(uri, candidateId)
                extractedCoverPath = extraction.coverImagePath
                val detectedMode = detectReadingModeUseCase.classify(extraction.pageSamples)
                val suggestedTitle = formatTitleUseCase(metadata.displayName)

                Result.success(
                    ImportCandidate(
                        id = candidateId,
                        uriString = uri.toString(),
                        fileHash = fileHash,
                        fileSizeBytes = metadata.sizeBytes,
                        suggestedTitle = suggestedTitle,
                        totalPages = extraction.totalPages,
                        coverImagePath = extraction.coverImagePath,
                        detectedMode = detectedMode,
                        isDuplicate = duplicate != null,
                        duplicateBookTitle = duplicate?.title
                    )
                )
            } catch (t: Throwable) {
                coverCacheManager.deleteCover(extractedCoverPath)
                Result.failure(t)
            }
        }

    override suspend fun confirmImport(
        candidate: ImportCandidate,
        finalTitle: String,
        selectedMode: ReadingMode
    ): Book = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cleanTitle = finalTitle.trim().ifBlank { candidate.suggestedTitle }

        val existing = bookDao.findByUri(candidate.uriString)
            ?: bookDao.findByFileHash(candidate.fileHash)

        if (existing != null) {
            if (candidate.coverImagePath != null && candidate.coverImagePath != existing.coverImagePath) {
                coverCacheManager.deleteCover(existing.coverImagePath)
            }
            val updated = existing.copy(
                title = cleanTitle,
                uriString = candidate.uriString,
                fileHash = candidate.fileHash,
                readingMode = selectedMode,
                totalPages = candidate.totalPages,
                coverImagePath = candidate.coverImagePath ?: existing.coverImagePath,
                updatedAt = now
            )
            bookDao.upsertBook(updated)
            return@withContext updated.toDomain()
        }

        val entity = BookEntity(
            id = candidate.id,
            title = cleanTitle,
            author = null,
            uriString = candidate.uriString,
            fileHash = candidate.fileHash,
            fileFormat = FileFormat.PDF,
            readingMode = selectedMode,
            totalPages = candidate.totalPages,
            currentPage = 0,
            verticalScrollOffset = 0f,
            coverImagePath = candidate.coverImagePath,
            isAutoCropEnabled = true,
            customThemeOverride = null,
            customKelvinOverride = null,
            isFavorite = false,
            lastReadAt = null,
            createdAt = now,
            updatedAt = now
        )
        bookDao.upsertBook(entity)
        entity.toDomain()
    }

    override suspend fun discardPendingImport(candidate: ImportCandidate) {
        withContext(Dispatchers.IO) {
            coverCacheManager.deleteCover(candidate.coverImagePath)
        }
    }

    override suspend fun updateReadingProgress(
        bookId: String,
        currentPage: Int,
        verticalScrollOffset: Float
    ) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            bookDao.updateProgress(
                bookId = bookId,
                currentPage = currentPage.coerceAtLeast(0),
                verticalScrollOffset = verticalScrollOffset.coerceIn(0f, 1f),
                lastReadAt = now,
                updatedAt = now
            )
        }
    }

    override suspend fun updateReadingMode(bookId: String, readingMode: ReadingMode) {
        withContext(Dispatchers.IO) {
            bookDao.updateReadingMode(
                bookId = bookId,
                readingMode = readingMode,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun updateAutoCropEnabled(bookId: String, enabled: Boolean) {
        withContext(Dispatchers.IO) {
            bookDao.updateAutoCropEnabled(
                bookId = bookId,
                enabled = enabled,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun updateBookThemeOverride(
        bookId: String,
        themeOverride: ReaderTheme?
    ) {
        withContext(Dispatchers.IO) {
            bookDao.updateBookThemeOverride(
                bookId = bookId,
                themeOverride = themeOverride,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun updateBookKelvinOverride(
        bookId: String,
        kelvinOverride: Int?
    ) {
        val clampedKelvin = kelvinOverride?.let(BlueLightMatrixFactory::clampKelvin)
        withContext(Dispatchers.IO) {
            bookDao.updateBookKelvinOverride(
                bookId = bookId,
                kelvinOverride = clampedKelvin,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun updateBookAppearanceOverride(
        bookId: String,
        themeOverride: ReaderTheme?,
        kelvinOverride: Int?
    ) {
        val clampedKelvin = kelvinOverride?.let(BlueLightMatrixFactory::clampKelvin)
        withContext(Dispatchers.IO) {
            bookDao.updateBookAppearanceOverride(
                bookId = bookId,
                themeOverride = themeOverride,
                kelvinOverride = clampedKelvin,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun renameBook(bookId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        withContext(Dispatchers.IO) {
            bookDao.updateTitle(
                bookId = bookId,
                title = trimmed,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override suspend fun relinkBookUri(bookId: String, newUri: Uri) {
        withContext(Dispatchers.IO) {
            safPermissionManager.takePersistableReadPermission(newUri)
            bookDao.updateUriString(
                bookId = bookId,
                uriString = newUri.toString(),
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    override fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>> =
        bookmarkDao.observeBookmarksForBook(bookId)
            .map { entities -> entities.map { it.toDomain() } }

    override fun observeBookmarkedPages(bookId: String): Flow<Set<Int>> =
        bookmarkDao.observeBookmarksForBook(bookId)
            .map { bookmarks -> bookmarks.map { it.pageNumber }.toSet() }

    override suspend fun toggleBookmark(
        bookId: String,
        pageNumber: Int,
        scrollOffset: Float
    ) {
        withContext(Dispatchers.IO) {
            val safePage = pageNumber.coerceAtLeast(0)
            val existing = bookmarkDao.findBookmarkForPage(bookId, safePage)
            if (existing != null) {
                bookmarkDao.deleteBookmarksForPage(bookId, safePage)
            } else {
                bookmarkDao.upsertBookmark(
                    BookmarkEntity(
                        id = UUID.randomUUID().toString(),
                        bookId = bookId,
                        pageNumber = safePage,
                        scrollOffset = scrollOffset.coerceIn(0f, 1f),
                        label = null,
                        isRibbon = false,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    override suspend fun toggleRibbonBookmark(
        bookId: String,
        pageNumber: Int,
        scrollOffset: Float
    ): Boolean = withContext(Dispatchers.IO) {
        val safePage = pageNumber.coerceAtLeast(0)
        bookmarkDao.toggleRibbonAtPage(
            bookId = bookId,
            pageNumber = safePage,
            scrollOffset = scrollOffset.coerceIn(0f, 1f),
            bookmarkId = UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis()
        )
    }

    override suspend fun deleteBookmark(bookmarkId: String) {
        withContext(Dispatchers.IO) {
            bookmarkDao.deleteBookmarkById(bookmarkId)
        }
    }

    override fun observeAllReadingSessions(): Flow<List<ReadingSession>> =
        readingSessionDao.observeAllSessions().map { list -> list.map { it.toDomain() } }

    override fun observeSessionsForBook(bookId: String): Flow<List<ReadingSession>> =
        readingSessionDao.observeSessionsForBook(bookId).map { list -> list.map { it.toDomain() } }

    override suspend fun recordReadingSession(
        bookId: String,
        startPage: Int,
        endPage: Int,
        durationSeconds: Int,
        startedAt: Long
    ) {
        if (!EstimateTimeLeftUseCase.shouldRecordSession(durationSeconds)) return
        withContext(Dispatchers.IO) {
            readingSessionDao.insertSession(
                ReadingSessionEntity(
                    id = UUID.randomUUID().toString(),
                    bookId = bookId,
                    startPage = startPage.coerceAtLeast(0),
                    endPage = endPage.coerceAtLeast(0),
                    durationSeconds = durationSeconds,
                    startedAt = startedAt
                )
            )
        }
    }

    override suspend fun deleteBook(bookId: String) {
        withContext(Dispatchers.IO) {
            val existing = bookDao.getBookById(bookId)
            bookDao.deleteBookById(bookId)
            coverCacheManager.deleteCover(existing?.coverImagePath)
            autoMarginCropper.clearBookCache(bookId)
            pageBitmapLruCache.evictBook(bookId)
            if (existing != null) {
                val uriCacheId = PdfDocumentEngine.computeBookCacheId(Uri.parse(existing.uriString))
                autoMarginCropper.clearBookCache(uriCacheId)
                pageBitmapLruCache.evictBook(uriCacheId)
            }
        }
    }
}
