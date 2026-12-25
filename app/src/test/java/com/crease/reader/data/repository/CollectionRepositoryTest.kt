package com.crease.reader.data.repository

import android.content.ContextWrapper
import com.crease.reader.data.local.db.BookCollectionCrossRef
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.BookEntity
import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.BookmarkEntity
import com.crease.reader.data.local.db.CollectionDao
import com.crease.reader.data.local.db.CollectionEntity
import com.crease.reader.data.local.db.ReadingSessionDao
import com.crease.reader.data.local.db.ReadingSessionEntity
import com.crease.reader.data.local.storage.CoverCacheManager
import com.crease.reader.data.local.storage.PartialFileHasher
import com.crease.reader.data.local.storage.SafPermissionManager
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.CollectionMembership
import com.crease.reader.domain.repository.ContinueReadingWidgetUpdater
import com.crease.reader.domain.usecase.DetectReadingModeUseCase
import com.crease.reader.domain.usecase.FormatTitleUseCase
import com.crease.reader.domain.usecase.PageVisualSample
import com.crease.reader.engine.pdf.AutoMarginCropper
import com.crease.reader.engine.pdf.PageBitmapLruCache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionRepositoryTest {

    @Test
    fun createRenameAssignAndDeleteCollectionsWorksCleanly() = runTest {
        val collectionDao = FakeCollectionDao()
        val dummyContext = ContextWrapper(null)
        val saf = SafPermissionManager(dummyContext)
        val repository = BookRepositoryImpl(
            bookDao = FakeBookDao(),
            bookmarkDao = FakeBookmarkDao(),
            readingSessionDao = FakeReadingSessionDao(),
            collectionDao = collectionDao,
            safPermissionManager = saf,
            partialFileHasher = PartialFileHasher(),
            coverCacheManager = CoverCacheManager(dummyContext, saf),
            autoMarginCropper = AutoMarginCropper(dummyContext),
            pageBitmapLruCache = PageBitmapLruCache(),
            formatTitleUseCase = FormatTitleUseCase(),
            detectReadingModeUseCase = DetectReadingModeUseCase(),
            widgetUpdater = object : ContinueReadingWidgetUpdater {
                override fun notifyLibraryChanged() = Unit
            }
        )

        val sciFi = repository.createCollection("Sci-Fi", "#FF6B4A")
        val weekend = repository.createCollection("Weekend Manga", "#FF4D79")
        assertEquals(0, sciFi.sortOrder)
        assertEquals(1, weekend.sortOrder)

        repository.renameCollection(sciFi.id, "Classic Sci-Fi")
        val collectionsAfterRename = repository.observeCollections().first()
        assertEquals("Classic Sci-Fi", collectionsAfterRename.first { it.id == sciFi.id }.name)

        // Assign and unassign books
        repository.setBookInCollection("book-1", sciFi.id, assigned = true)
        repository.setBookInCollection("book-2", sciFi.id, assigned = true)
        repository.setBookInCollection("book-1", weekend.id, assigned = true)
        // Idempotent duplicate assignment
        repository.setBookInCollection("book-1", sciFi.id, assigned = true)

        val memberships = repository.observeCollectionMemberships().first()
        assertEquals(
            setOf(
                CollectionMembership("book-1", sciFi.id),
                CollectionMembership("book-2", sciFi.id),
                CollectionMembership("book-1", weekend.id)
            ),
            memberships.toSet()
        )

        repository.setBookInCollection("book-2", sciFi.id, assigned = false)
        assertEquals(2, repository.observeCollectionMemberships().first().size)

        // Deleting collection cascades its cross-refs without affecting other shelves
        repository.deleteCollection(sciFi.id)
        assertEquals(listOf(weekend.id), repository.observeCollections().first().map { it.id })
        assertEquals(
            listOf(CollectionMembership("book-1", weekend.id)),
            repository.observeCollectionMemberships().first()
        )
    }

    @Test
    fun formatAwareModeDetectionAndTitleFormattingWorkAcrossPdfCbzAndEpub() {
        val detectMode = DetectReadingModeUseCase()
        val formatTitle = FormatTitleUseCase()

        assertEquals("Dune Messiah", formatTitle("Dune_Messiah.epub"))
        assertEquals("Vagabond Vol. 4", formatTitle("Vagabond Vol. 4.cbz"))
        assertEquals("Solo Leveling", formatTitle("Solo.Leveling.pdf"))

        // EPUB always defaults to BOOK
        assertEquals(ReadingMode.BOOK, detectMode.classify(emptyList(), FileFormat.EPUB))

        // CBZ grayscale/blank samples default to MANGA; tall/full-color samples detect MANHWA
        val bwComicSample = PageVisualSample(
            width = 800,
            height = 1200,
            nonWhiteCoverage = 0.28f,
            chromaticCoverage = 0.01f,
            emptyHorizontalRowRatio = 0.08f,
            midtoneRatio = 0.20f
        )
        assertEquals(ReadingMode.MANGA, detectMode.classify(listOf(bwComicSample), FileFormat.CBZ))

        val colorWebtoonSample = PageVisualSample(
            width = 720,
            height = 2400,
            nonWhiteCoverage = 0.65f,
            chromaticCoverage = 0.45f,
            emptyHorizontalRowRatio = 0.02f,
            midtoneRatio = 0.30f
        )
        assertEquals(ReadingMode.MANHWA, detectMode.classify(listOf(colorWebtoonSample), FileFormat.CBZ))
        assertTrue(detectMode.classify(emptyList(), FileFormat.CBZ) == ReadingMode.MANGA)
    }

    private class FakeCollectionDao : CollectionDao {
        private val collections = MutableStateFlow<List<CollectionEntity>>(emptyList())
        private val crossRefs = MutableStateFlow<List<BookCollectionCrossRef>>(emptyList())

        override fun observeCollections(): Flow<List<CollectionEntity>> =
            collections.map { list -> list.sortedWith(compareBy({ it.sortOrder }, { it.name })) }

        override suspend fun getAllCollectionsOnce(): List<CollectionEntity> = collections.value

        override suspend fun getCollectionById(collectionId: String): CollectionEntity? =
            collections.value.firstOrNull { it.id == collectionId }

        override suspend fun getMaxSortOrder(): Int =
            collections.value.maxOfOrNull { it.sortOrder } ?: -1

        override suspend fun upsertCollection(collection: CollectionEntity) {
            collections.value = collections.value.filterNot { it.id == collection.id } + collection
        }

        override suspend fun renameCollection(collectionId: String, name: String, updatedAt: Long) {
            collections.value = collections.value.map {
                if (it.id == collectionId) it.copy(name = name, updatedAt = updatedAt) else it
            }
        }

        override suspend fun deleteCollectionById(collectionId: String) {
            collections.value = collections.value.filterNot { it.id == collectionId }
            crossRefs.value = crossRefs.value.filterNot { it.collectionId == collectionId }
        }

        override suspend fun addBookToCollection(crossRef: BookCollectionCrossRef) {
            val filtered = crossRefs.value.filterNot {
                it.bookId == crossRef.bookId && it.collectionId == crossRef.collectionId
            }
            crossRefs.value = filtered + crossRef
        }

        override suspend fun removeBookFromCollection(bookId: String, collectionId: String) {
            crossRefs.value = crossRefs.value.filterNot {
                it.bookId == bookId && it.collectionId == collectionId
            }
        }

        override fun observeAllCrossRefs(): Flow<List<BookCollectionCrossRef>> = crossRefs

        override suspend fun getAllCrossRefsOnce(): List<BookCollectionCrossRef> = crossRefs.value

        override fun observeCollectionIdsForBook(bookId: String): Flow<List<String>> =
            crossRefs.map { refs -> refs.filter { it.bookId == bookId }.map { it.collectionId } }

        override fun observeBooksInCollection(collectionId: String): Flow<List<BookEntity>> =
            MutableStateFlow(emptyList())
    }

    private class FakeBookDao : BookDao {
        override fun observeAllBooks(): Flow<List<BookEntity>> = MutableStateFlow(emptyList())
        override suspend fun getAllBooksOnce(): List<BookEntity> = emptyList()
        override fun observeMostRecentBook(): Flow<BookEntity?> = MutableStateFlow(null)
        override fun observeBookById(bookId: String): Flow<BookEntity?> = MutableStateFlow(null)
        override suspend fun getBookById(bookId: String): BookEntity? = null
        override suspend fun findByFileHash(fileHash: String): BookEntity? = null
        override suspend fun findByUri(uriString: String): BookEntity? = null
        override suspend fun upsertBook(book: BookEntity) = Unit
        override suspend fun updateBook(book: BookEntity) = Unit
        override suspend fun updateProgress(bookId: String, currentPage: Int, verticalScrollOffset: Float, lastReadAt: Long, updatedAt: Long) = Unit
        override suspend fun updateReadingMode(bookId: String, readingMode: ReadingMode, updatedAt: Long) = Unit
        override suspend fun updateTotalPages(bookId: String, totalPages: Int, updatedAt: Long) = Unit
        override suspend fun updateAutoCropEnabled(bookId: String, enabled: Boolean, updatedAt: Long) = Unit
        override suspend fun updateTitle(bookId: String, title: String, updatedAt: Long) = Unit
        override suspend fun updateUriString(bookId: String, uriString: String, updatedAt: Long) = Unit
        override suspend fun updateBookThemeOverride(bookId: String, themeOverride: ReaderTheme?, updatedAt: Long) = Unit
        override suspend fun updateBookKelvinOverride(bookId: String, kelvinOverride: Int?, updatedAt: Long) = Unit
        override suspend fun updateBookAppearanceOverride(bookId: String, themeOverride: ReaderTheme?, kelvinOverride: Int?, updatedAt: Long) = Unit
        override suspend fun deleteBookById(bookId: String) = Unit
    }

    private class FakeBookmarkDao : BookmarkDao {
        override fun observeBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>> = MutableStateFlow(emptyList())
        override suspend fun getAllBookmarksOnce(): List<BookmarkEntity> = emptyList()
        override fun observeRibbonForBook(bookId: String): Flow<BookmarkEntity?> = MutableStateFlow(null)
        override suspend fun getRibbonForBook(bookId: String): BookmarkEntity? = null
        override suspend fun findBookmarkForPage(bookId: String, pageNumber: Int): BookmarkEntity? = null
        override suspend fun upsertBookmark(bookmark: BookmarkEntity) = Unit
        override suspend fun deleteBookmarkById(bookmarkId: String) = Unit
        override suspend fun deleteBookmarksForPage(bookId: String, pageNumber: Int) = Unit
        override suspend fun deleteRibbonForBook(bookId: String) = Unit
    }

    private class FakeReadingSessionDao : ReadingSessionDao {
        override fun observeAllSessions(): Flow<List<ReadingSessionEntity>> = MutableStateFlow(emptyList())
        override suspend fun getAllSessionsOnce(): List<ReadingSessionEntity> = emptyList()
        override fun observeSessionsForBook(bookId: String): Flow<List<ReadingSessionEntity>> = MutableStateFlow(emptyList())
        override suspend fun insertSession(session: ReadingSessionEntity) = Unit
        override suspend fun getTotalReadingSeconds(bookId: String): Int = 0
    }
}
