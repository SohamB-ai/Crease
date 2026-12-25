package com.crease.reader.data.repository

import android.net.Uri
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.BookEntity
import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.BookmarkEntity
import com.crease.reader.data.local.storage.CoverCacheManager
import com.crease.reader.data.local.storage.PartialFileHasher
import com.crease.reader.data.local.storage.SafPermissionManager
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.domain.usecase.DetectReadingModeUseCase
import com.crease.reader.domain.usecase.FormatTitleUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first repository combining Room persistence with SAF PDF import, hashing, and cover caching.
 */
@Singleton
class BookRepositoryImpl @Inject constructor(
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao,
    private val safPermissionManager: SafPermissionManager,
    private val partialFileHasher: PartialFileHasher,
    private val coverCacheManager: CoverCacheManager,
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
            runCatching {
                safPermissionManager.takePersistableReadPermission(uri)

                val metadata = safPermissionManager.queryMetadata(uri)
                val fileHash = safPermissionManager.openInputStream(uri)?.use { stream ->
                    partialFileHasher.computePartialSha256(stream, metadata.sizeBytes)
                } ?: error("Unable to open PDF stream for hashing.")

                val existingByHash = bookDao.findByFileHash(fileHash)
                val existingByUri = bookDao.findByUri(uri.toString())
                val duplicate = existingByHash ?: existingByUri

                val candidateId = UUID.randomUUID().toString()
                val extraction = coverCacheManager.extractCoverAndSamples(uri, candidateId)
                val detectedMode = detectReadingModeUseCase.classify(extraction.pageSamples)
                val suggestedTitle = formatTitleUseCase(metadata.displayName)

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
            }
        }

    override suspend fun confirmImport(
        candidate: ImportCandidate,
        finalTitle: String,
        selectedMode: ReadingMode
    ): Book = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cleanTitle = finalTitle.trim().ifBlank { candidate.suggestedTitle }

        // If the same URI or file hash was already imported, update existing entry cleanly
        // rather than failing on the UNIQUE constraint on uri_string.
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

    override suspend fun deleteBook(bookId: String) {
        withContext(Dispatchers.IO) {
            val existing = bookDao.getBookById(bookId)
            bookDao.deleteBookById(bookId)
            coverCacheManager.deleteCover(existing?.coverImagePath)
        }
    }
}
