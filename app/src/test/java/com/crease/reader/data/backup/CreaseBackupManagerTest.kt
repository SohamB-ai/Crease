package com.crease.reader.data.backup

import android.content.ContextWrapper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crease.reader.data.local.db.BookCollectionCrossRef
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.BookEntity
import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.BookmarkEntity
import com.crease.reader.data.local.db.CollectionDao
import com.crease.reader.data.local.db.CollectionEntity
import com.crease.reader.data.local.db.ReadingSessionDao
import com.crease.reader.data.local.db.ReadingSessionEntity
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.ContinueReadingWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CreaseBackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun exportAndRestoreRoundTripPreservesMetadataProgressBookmarksCollectionsAndPrefs() = runTest {
        val sourceBookDao = InMemoryBookDao()
        val sourceBookmarkDao = InMemoryBookmarkDao()
        val sourceSessionDao = InMemorySessionDao()
        val sourceCollectionDao = InMemoryCollectionDao()
        val sourceDataStore = createPrefsDataStore("source_prefs.preferences_pb")

        sourceDataStore.updatePreferences {
            it.copy(
                globalTheme = ReaderTheme.SOFT_SEPIA,
                kelvinTemperature = 3400,
                splitMangaSpreads = false,
                epubFontSizeSp = 21f
            )
        }
        sourceBookDao.upsertBook(
            BookEntity(
                id = "src-1",
                title = "Omniscient Reader",
                author = "Sing Shong",
                uriString = "content://source/orv.cbz",
                fileHash = "hash_orv_123",
                fileFormat = FileFormat.CBZ,
                readingMode = ReadingMode.MANHWA,
                totalPages = 140,
                currentPage = 72,
                verticalScrollOffset = 0.485f,
                customThemeOverride = ReaderTheme.ORIGINAL,
                customKelvinOverride = 4200,
                lastReadAt = 2_000L,
                createdAt = 1_000L,
                updatedAt = 2_000L
            )
        )
        sourceBookmarkDao.upsertBookmark(
            BookmarkEntity(
                id = "bm-1",
                bookId = "src-1",
                pageNumber = 40,
                scrollOffset = 0.35f,
                isRibbon = true,
                createdAt = 1_900L
            )
        )
        sourceCollectionDao.upsertCollection(
            CollectionEntity(
                id = "col-1",
                name = "Top Manhwa",
                colorHex = "#1FC28B",
                sortOrder = 0,
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )
        sourceCollectionDao.addBookToCollection(
            BookCollectionCrossRef(bookId = "src-1", collectionId = "col-1", addedAt = 1_500L)
        )

        val exporter = CreaseBackupManager(
            context = ContextWrapper(null),
            bookDao = sourceBookDao,
            bookmarkDao = sourceBookmarkDao,
            readingSessionDao = sourceSessionDao,
            collectionDao = sourceCollectionDao,
            preferencesDataStore = sourceDataStore,
            uriReadabilityChecker = LocalUriReadabilityChecker { false },
            widgetUpdater = object : ContinueReadingWidgetUpdater {
                override fun notifyLibraryChanged() = Unit
            }
        )
        val exportedJson = exporter.exportJsonString()

        // Restore into a fresh target DB that ALREADY has the same file_hash under a valid local SAF URI
        val targetBookDao = InMemoryBookDao().apply {
            upsertBook(
                BookEntity(
                    id = "local-device-book-id",
                    title = "Omniscient Reader",
                    uriString = "content://local-valid/orv.cbz",
                    fileHash = "hash_orv_123",
                    fileFormat = FileFormat.CBZ,
                    readingMode = ReadingMode.MANHWA,
                    totalPages = 140,
                    currentPage = 10,
                    verticalScrollOffset = 0.1f,
                    lastReadAt = 1_500L,
                    createdAt = 1_000L,
                    updatedAt = 1_500L
                )
            )
        }
        val targetBookmarkDao = InMemoryBookmarkDao()
        val targetSessionDao = InMemorySessionDao()
        val targetCollectionDao = InMemoryCollectionDao()
        val targetDataStore = createPrefsDataStore("target_prefs.preferences_pb")
        var widgetNotifications = 0

        val restorer = CreaseBackupManager(
            context = ContextWrapper(null),
            bookDao = targetBookDao,
            bookmarkDao = targetBookmarkDao,
            readingSessionDao = targetSessionDao,
            collectionDao = targetCollectionDao,
            preferencesDataStore = targetDataStore,
            uriReadabilityChecker = LocalUriReadabilityChecker { uri ->
                uri == "content://local-valid/orv.cbz"
            },
            widgetUpdater = object : ContinueReadingWidgetUpdater {
                override fun notifyLibraryChanged() {
                    widgetNotifications++
                }
            }
        )

        val summary = restorer.restoreFromJsonString(exportedJson)
        assertEquals(1, summary.booksMerged)
        assertEquals(0, summary.booksAdded)
        assertEquals(1, summary.bookmarksRestored)
        assertEquals(1, summary.collectionsRestored)
        assertTrue(widgetNotifications >= 1)

        // Valid local SAF URI was NOT overwritten despite matching file_hash, while progress merged
        val mergedBook = targetBookDao.getBookById("local-device-book-id")!!
        assertEquals("content://local-valid/orv.cbz", mergedBook.uriString)
        assertEquals(72, mergedBook.currentPage)
        assertEquals(0.485f, mergedBook.verticalScrollOffset, 0.001f)
        assertEquals(4200, mergedBook.customKelvinOverride)

        // Bookmark & collection cross-ref remapped cleanly to local book ID
        val restoredBookmark = targetBookmarkDao.getRibbonForBook("local-device-book-id")!!
        assertEquals(40, restoredBookmark.pageNumber)
        assertEquals(0.35f, restoredBookmark.scrollOffset, 0.001f)
        assertTrue(restoredBookmark.isRibbon)

        val refs = targetCollectionDao.getAllCrossRefsOnce()
        assertEquals(1, refs.size)
        assertEquals("local-device-book-id", refs.single().bookId)

        // Preferences restored
        val restoredPrefs = targetDataStore.preferences.first()
        assertEquals(ReaderTheme.SOFT_SEPIA, restoredPrefs.globalTheme)
        assertEquals(3400, restoredPrefs.kelvinTemperature)
        assertEquals(false, restoredPrefs.splitMangaSpreads)
        assertEquals(21f, restoredPrefs.epubFontSizeSp, 0.01f)
    }

    @Test
    fun restorePreservesNewerLocalProgressAndReplacesOnlyUnreadableUri() = runTest {
        val targetBookDao = InMemoryBookDao().apply {
            upsertBook(
                BookEntity(
                    id = "local-1",
                    title = "Dune",
                    uriString = "content://local-broken/dune.epub",
                    fileHash = "hash_dune",
                    fileFormat = FileFormat.EPUB,
                    readingMode = ReadingMode.BOOK,
                    totalPages = 300,
                    currentPage = 180,
                    verticalScrollOffset = 0f,
                    lastReadAt = 5_000L,
                    createdAt = 1_000L,
                    updatedAt = 5_000L
                )
            )
        }
        val targetDataStore = createPrefsDataStore("conflict_prefs.preferences_pb")
        val restorer = CreaseBackupManager(
            context = ContextWrapper(null),
            bookDao = targetBookDao,
            bookmarkDao = InMemoryBookmarkDao(),
            readingSessionDao = InMemorySessionDao(),
            collectionDao = InMemoryCollectionDao(),
            preferencesDataStore = targetDataStore,
            uriReadabilityChecker = LocalUriReadabilityChecker { uri ->
                uri == "content://backup-valid/dune.epub"
            },
            widgetUpdater = object : ContinueReadingWidgetUpdater {
                override fun notifyLibraryChanged() = Unit
            }
        )

        val olderBackupJson = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 3000,
              "books": [
                {
                  "id": "backup-1",
                  "title": "Dune",
                  "uriString": "content://backup-valid/dune.epub",
                  "fileHash": "hash_dune",
                  "fileFormat": "EPUB",
                  "readingMode": "BOOK",
                  "totalPages": 290,
                  "currentPage": 42,
                  "verticalScrollOffset": 0.0,
                  "lastReadAt": 2000,
                  "createdAt": 1000,
                  "updatedAt": 2000
                }
              ]
            }
        """.trimIndent()

        val summary = restorer.restoreFromJsonString(olderBackupJson)
        assertEquals(1, summary.booksMerged)
        val merged = targetBookDao.getBookById("local-1")!!
        // Newer local progress (180 @ 5000ms) is preserved over older backup (42 @ 2000ms)
        assertEquals(180, merged.currentPage)
        assertEquals(300, merged.totalPages)
        // Broken local URI was replaced because backup URI is readable
        assertEquals("content://backup-valid/dune.epub", merged.uriString)
    }

    @Test
    fun restoreRejectsUnsupportedSchemaVersion() = runTest {
        val restorer = CreaseBackupManager(
            context = ContextWrapper(null),
            bookDao = InMemoryBookDao(),
            bookmarkDao = InMemoryBookmarkDao(),
            readingSessionDao = InMemorySessionDao(),
            collectionDao = InMemoryCollectionDao(),
            preferencesDataStore = createPrefsDataStore("bad_schema.preferences_pb"),
            uriReadabilityChecker = LocalUriReadabilityChecker { false },
            widgetUpdater = object : ContinueReadingWidgetUpdater {
                override fun notifyLibraryChanged() = Unit
            }
        )

        try {
            restorer.restoreFromJsonString("""{"schemaVersion":0,"exportedAtEpochMs":1000}""")
            fail("Expected IllegalArgumentException for schemaVersion 0")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    private fun createPrefsDataStore(fileName: String): ReaderPreferencesDataStore {
        val file = tempFolder.newFile(fileName)
        file.delete()
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { file }
        )
        return ReaderPreferencesDataStore(dataStore)
    }

    private class InMemoryBookDao : BookDao {
        private val books = MutableStateFlow<List<BookEntity>>(emptyList())
        override fun observeAllBooks(): Flow<List<BookEntity>> = books
        override suspend fun getAllBooksOnce(): List<BookEntity> = books.value
        override fun observeMostRecentBook(): Flow<BookEntity?> = books.map { it.firstOrNull() }
        override fun observeBookById(bookId: String): Flow<BookEntity?> = books.map { list -> list.firstOrNull { it.id == bookId } }
        override suspend fun getBookById(bookId: String): BookEntity? = books.value.firstOrNull { it.id == bookId }
        override suspend fun findByFileHash(fileHash: String): BookEntity? = books.value.firstOrNull { it.fileHash == fileHash }
        override suspend fun findByUri(uriString: String): BookEntity? = books.value.firstOrNull { it.uriString == uriString }
        override suspend fun upsertBook(book: BookEntity) {
            books.value = books.value.filterNot { it.id == book.id } + book
        }
        override suspend fun updateBook(book: BookEntity) = upsertBook(book)
        override suspend fun updateProgress(bookId: String, currentPage: Int, verticalScrollOffset: Float, lastReadAt: Long, updatedAt: Long) = Unit
        override suspend fun updateReadingMode(bookId: String, readingMode: ReadingMode, updatedAt: Long) = Unit
        override suspend fun updateTotalPages(bookId: String, totalPages: Int, updatedAt: Long) = Unit
        override suspend fun updateAutoCropEnabled(bookId: String, enabled: Boolean, updatedAt: Long) = Unit
        override suspend fun updateTitle(bookId: String, title: String, updatedAt: Long) = Unit
        override suspend fun updateUriString(bookId: String, uriString: String, updatedAt: Long) = Unit
        override suspend fun updateBookThemeOverride(bookId: String, themeOverride: ReaderTheme?, updatedAt: Long) = Unit
        override suspend fun updateBookKelvinOverride(bookId: String, kelvinOverride: Int?, updatedAt: Long) = Unit
        override suspend fun updateBookAppearanceOverride(bookId: String, themeOverride: ReaderTheme?, kelvinOverride: Int?, updatedAt: Long) = Unit
        override suspend fun deleteBookById(bookId: String) {
            books.value = books.value.filterNot { it.id == bookId }
        }
    }

    private class InMemoryBookmarkDao : BookmarkDao {
        private val rows = MutableStateFlow<List<BookmarkEntity>>(emptyList())
        override fun observeBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>> =
            rows.map { list -> list.filter { it.bookId == bookId } }
        override suspend fun getAllBookmarksOnce(): List<BookmarkEntity> = rows.value
        override fun observeRibbonForBook(bookId: String): Flow<BookmarkEntity?> =
            rows.map { list -> list.firstOrNull { it.bookId == bookId && it.isRibbon } }
        override suspend fun getRibbonForBook(bookId: String): BookmarkEntity? =
            rows.value.firstOrNull { it.bookId == bookId && it.isRibbon }
        override suspend fun findBookmarkForPage(bookId: String, pageNumber: Int): BookmarkEntity? =
            rows.value.firstOrNull { it.bookId == bookId && it.pageNumber == pageNumber }
        override suspend fun upsertBookmark(bookmark: BookmarkEntity) {
            rows.value = rows.value.filterNot { it.id == bookmark.id } + bookmark
        }
        override suspend fun deleteBookmarkById(bookmarkId: String) {
            rows.value = rows.value.filterNot { it.id == bookmarkId }
        }
        override suspend fun deleteBookmarksForPage(bookId: String, pageNumber: Int) {
            rows.value = rows.value.filterNot { it.bookId == bookId && it.pageNumber == pageNumber }
        }
        override suspend fun deleteRibbonForBook(bookId: String) {
            rows.value = rows.value.filterNot { it.bookId == bookId && it.isRibbon }
        }
    }

    private class InMemorySessionDao : ReadingSessionDao {
        private val rows = MutableStateFlow<List<ReadingSessionEntity>>(emptyList())
        override fun observeSessionsForBook(bookId: String): Flow<List<ReadingSessionEntity>> =
            rows.map { list -> list.filter { it.bookId == bookId } }
        override fun observeAllSessions(): Flow<List<ReadingSessionEntity>> = rows
        override suspend fun getAllSessionsOnce(): List<ReadingSessionEntity> = rows.value
        override suspend fun insertSession(session: ReadingSessionEntity) {
            rows.value = rows.value.filterNot { it.id == session.id } + session
        }
        override suspend fun getTotalReadingSeconds(bookId: String): Int =
            rows.value.filter { it.bookId == bookId }.sumOf { it.durationSeconds }
    }

    private class InMemoryCollectionDao : CollectionDao {
        private val cols = MutableStateFlow<List<CollectionEntity>>(emptyList())
        private val refs = MutableStateFlow<List<BookCollectionCrossRef>>(emptyList())
        override fun observeCollections(): Flow<List<CollectionEntity>> = cols
        override suspend fun getAllCollectionsOnce(): List<CollectionEntity> = cols.value
        override suspend fun getCollectionById(collectionId: String): CollectionEntity? =
            cols.value.firstOrNull { it.id == collectionId }
        override suspend fun getMaxSortOrder(): Int = cols.value.maxOfOrNull { it.sortOrder } ?: -1
        override suspend fun upsertCollection(collection: CollectionEntity) {
            cols.value = cols.value.filterNot { it.id == collection.id } + collection
        }
        override suspend fun renameCollection(collectionId: String, name: String, updatedAt: Long) = Unit
        override suspend fun deleteCollectionById(collectionId: String) {
            cols.value = cols.value.filterNot { it.id == collectionId }
        }
        override suspend fun addBookToCollection(crossRef: BookCollectionCrossRef) {
            refs.value = refs.value.filterNot {
                it.bookId == crossRef.bookId && it.collectionId == crossRef.collectionId
            } + crossRef
        }
        override suspend fun removeBookFromCollection(bookId: String, collectionId: String) = Unit
        override fun observeAllCrossRefs(): Flow<List<BookCollectionCrossRef>> = refs
        override suspend fun getAllCrossRefsOnce(): List<BookCollectionCrossRef> = refs.value
        override fun observeCollectionIdsForBook(bookId: String): Flow<List<String>> =
            refs.map { list -> list.filter { it.bookId == bookId }.map { it.collectionId } }
        override fun observeBooksInCollection(collectionId: String): Flow<List<BookEntity>> =
            MutableStateFlow(emptyList())
    }
}
