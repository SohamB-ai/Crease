package com.crease.reader.ui.bookshelf

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.BookCollection
import com.crease.reader.domain.model.Bookmark
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.FolderImportSummary
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.LibrarySortOrder
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.model.ReadingSession
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.domain.repository.CollectionMembership
import com.crease.reader.domain.usecase.EstimateTimeLeftUseCase
import com.crease.reader.domain.usecase.SyncWatchedFoldersUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookshelfViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sortBooksOrdersByRecentlyReadTitleAscAndRecentlyAdded() {
        val bookA = sampleBook(id = "a", title = "Dune", lastReadAt = 1_000L, createdAt = 500L, updatedAt = 1_000L)
        val bookB = sampleBook(id = "b", title = "akira", lastReadAt = 3_000L, createdAt = 100L, updatedAt = 3_000L)
        val bookC = sampleBook(id = "c", title = "Berserk", lastReadAt = null, createdAt = 900L, updatedAt = 900L)

        val input = listOf(bookA, bookB, bookC)

        assertEquals(
            listOf("b", "a", "c"),
            BookshelfViewModel.sortBooks(input, LibrarySortOrder.RECENTLY_READ).map { it.id }
        )
        assertEquals(
            listOf("b", "c", "a"),
            BookshelfViewModel.sortBooks(input, LibrarySortOrder.TITLE_ASC).map { it.id }
        )
        assertEquals(
            listOf("c", "a", "b"),
            BookshelfViewModel.sortBooks(input, LibrarySortOrder.RECENTLY_ADDED).map { it.id }
        )
    }

    @Test
    fun viewModelUpdatesSortOrderAndFiltersBooksReactively() = runTest {
        val repo = FakeBookRepository(
            initialBooks = listOf(
                sampleBook(id = "1", title = "Zebra", readingMode = ReadingMode.BOOK, lastReadAt = 100L, createdAt = 100L),
                sampleBook(id = "2", title = "Alpha", readingMode = ReadingMode.MANGA, lastReadAt = 500L, createdAt = 50L),
                sampleBook(id = "3", title = "Mango", readingMode = ReadingMode.MANHWA, lastReadAt = 200L, createdAt = 300L)
            )
        )
        val prefsStore = ReaderPreferencesDataStore(InMemoryPreferencesDataStore())
        val viewModel = BookshelfViewModel(
            bookRepository = repo,
            preferencesDataStore = prefsStore,
            syncWatchedFoldersUseCase = SyncWatchedFoldersUseCase(prefsStore, repo),
            estimateTimeLeftUseCase = EstimateTimeLeftUseCase()
        )

        val collectJob = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        // Default: RECENTLY_READ
        val initial = viewModel.uiState.first { it.filteredBooks.isNotEmpty() }
        assertEquals(listOf("2", "3", "1"), initial.filteredBooks.map { it.id })

        // Switch to TITLE_ASC
        viewModel.onSelectSortOrder(LibrarySortOrder.TITLE_ASC)
        val titleSorted = viewModel.uiState.first { it.sortOrder == LibrarySortOrder.TITLE_ASC }
        assertEquals(listOf("2", "3", "1"), titleSorted.filteredBooks.map { it.id })

        // Switch to RECENTLY_ADDED
        viewModel.onSelectSortOrder(LibrarySortOrder.RECENTLY_ADDED)
        val addedSorted = viewModel.uiState.first { it.sortOrder == LibrarySortOrder.RECENTLY_ADDED }
        assertEquals(listOf("3", "1", "2"), addedSorted.filteredBooks.map { it.id })

        // Filter to MANGA
        viewModel.onSelectFilter(BookshelfFilter.MANGA)
        val mangaOnly = viewModel.uiState.first { it.selectedFilter == BookshelfFilter.MANGA }
        assertEquals(listOf("2"), mangaOnly.filteredBooks.map { it.id })

        collectJob.cancel()
    }

    @Test
    fun watchedFolderUriPersistenceDeduplicatesAndClearsCleanly() = runTest {
        val prefsStore = ReaderPreferencesDataStore(InMemoryPreferencesDataStore())
        prefsStore.addWatchedFolderUri("content://tree/manga")
        prefsStore.addWatchedFolderUri("content://tree/manga")
        prefsStore.addWatchedFolderUri("content://tree/novels")

        val saved = prefsStore.preferences.first().watchedFolderUris
        assertEquals(setOf("content://tree/manga", "content://tree/novels"), saved)

        prefsStore.removeWatchedFolderUri("content://tree/manga")
        assertEquals(setOf("content://tree/novels"), prefsStore.preferences.first().watchedFolderUris)

        prefsStore.clearWatchedFolderUris()
        assertTrue(prefsStore.preferences.first().watchedFolderUris.isEmpty())
    }

    @Test
    fun hasSeenGuideDefaultsFalseAndUpdatesViaViewModel() = runTest {
        val repo = FakeBookRepository(initialBooks = emptyList())
        val prefsStore = ReaderPreferencesDataStore(InMemoryPreferencesDataStore())
        val viewModel = BookshelfViewModel(
            bookRepository = repo,
            preferencesDataStore = prefsStore,
            syncWatchedFoldersUseCase = SyncWatchedFoldersUseCase(prefsStore, repo),
            estimateTimeLeftUseCase = EstimateTimeLeftUseCase()
        )

        val collectJob = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        val initial = viewModel.uiState.first()
        assertEquals(false, initial.hasSeenGuide)

        viewModel.onMarkGuideSeen()
        val updated = viewModel.uiState.first { it.hasSeenGuide }
        assertTrue(updated.hasSeenGuide)

        collectJob.cancel()
    }

    @Test
    fun uiStateRemainsUnloadedUntilInitialLibraryEmissionArrives() = runTest {
        val pendingBooks = MutableSharedFlow<List<Book>>(replay = 1)
        val repo = object : FakeBookRepository(initialBooks = emptyList()) {
            override fun observeAllBooks(): Flow<List<Book>> = pendingBooks
        }
        val prefsStore = ReaderPreferencesDataStore(InMemoryPreferencesDataStore())
        val viewModel = BookshelfViewModel(
            bookRepository = repo,
            preferencesDataStore = prefsStore,
            syncWatchedFoldersUseCase = SyncWatchedFoldersUseCase(prefsStore, repo),
            estimateTimeLeftUseCase = EstimateTimeLeftUseCase()
        )

        assertFalse(viewModel.uiState.value.isLibraryLoaded)

        pendingBooks.emit(listOf(sampleBook(id = "1", title = "Vagabond")))
        val loaded = viewModel.uiState.first { it.isLibraryLoaded }
        assertTrue(loaded.isLibraryLoaded)
        assertEquals(1, loaded.allBooks.size)
    }

    @Test
    fun toggleAppThemePersistsLightAndNightModePreference() = runTest {
        val repo = FakeBookRepository(initialBooks = emptyList())
        val prefsStore = ReaderPreferencesDataStore(InMemoryPreferencesDataStore())
        val viewModel = BookshelfViewModel(
            bookRepository = repo,
            preferencesDataStore = prefsStore,
            syncWatchedFoldersUseCase = SyncWatchedFoldersUseCase(prefsStore, repo),
            estimateTimeLeftUseCase = EstimateTimeLeftUseCase()
        )

        val collectJob = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        assertEquals(null, viewModel.uiState.first { it.isLibraryLoaded }.appUiDarkMode)

        viewModel.onToggleAppTheme(currentlyDark = false)
        assertEquals(true, viewModel.uiState.first { it.appUiDarkMode == true }.appUiDarkMode)

        viewModel.onToggleAppTheme(currentlyDark = true)
        assertEquals(false, viewModel.uiState.first { it.appUiDarkMode == false }.appUiDarkMode)

        collectJob.cancel()
    }

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()

        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                val next = transform(state.value)
                state.value = next
                next
            }
    }

    private fun sampleBook(
        id: String,
        title: String,
        readingMode: ReadingMode = ReadingMode.BOOK,
        lastReadAt: Long? = null,
        createdAt: Long = 100L,
        updatedAt: Long = createdAt
    ): Book = Book(
        id = id,
        title = title,
        uriString = "content://test/$id",
        fileHash = "hash_$id",
        fileFormat = FileFormat.PDF,
        readingMode = readingMode,
        totalPages = 100,
        currentPage = 10,
        lastReadAt = lastReadAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private open class FakeBookRepository(initialBooks: List<Book>) : BookRepository {
        private val books = MutableStateFlow(initialBooks)
        override fun observeAllBooks(): Flow<List<Book>> = books
        override fun observeMostRecentBook(): Flow<Book?> = books.map { it.maxByOrNull { b -> b.lastReadAt ?: Long.MIN_VALUE } }
        override fun observeBookById(bookId: String): Flow<Book?> = books.map { list -> list.firstOrNull { it.id == bookId } }
        override suspend fun prepareBookImport(uri: Uri): Result<ImportCandidate> = Result.failure(UnsupportedOperationException())
        override suspend fun confirmImport(candidate: ImportCandidate, finalTitle: String, selectedMode: ReadingMode): Book =
            throw UnsupportedOperationException()
        override suspend fun importFolderTree(treeUri: Uri, onProgress: (Int, Int) -> Unit): Result<FolderImportSummary> =
            Result.success(FolderImportSummary(0, 0, 0, 0))
        override suspend fun discardPendingImport(candidate: ImportCandidate) = Unit
        override suspend fun updateReadingProgress(bookId: String, currentPage: Int, verticalScrollOffset: Float) = Unit
        override suspend fun updateTotalPages(bookId: String, totalPages: Int) = Unit
        override suspend fun updateReadingMode(bookId: String, readingMode: ReadingMode) = Unit
        override suspend fun updateAutoCropEnabled(bookId: String, enabled: Boolean) = Unit
        override suspend fun updateBookThemeOverride(bookId: String, themeOverride: ReaderTheme?) = Unit
        override suspend fun updateBookKelvinOverride(bookId: String, kelvinOverride: Int?) = Unit
        override suspend fun updateBookAppearanceOverride(bookId: String, themeOverride: ReaderTheme?, kelvinOverride: Int?) = Unit
        override suspend fun renameBook(bookId: String, newTitle: String) = Unit
        override suspend fun relinkBookUri(bookId: String, newUri: Uri) = Unit
        override fun observeBookmarksForBook(bookId: String): Flow<List<Bookmark>> = MutableStateFlow(emptyList())
        override fun observeBookmarkedPages(bookId: String): Flow<Set<Int>> = MutableStateFlow(emptySet())
        override suspend fun toggleBookmark(bookId: String, pageNumber: Int, scrollOffset: Float) = Unit
        override suspend fun toggleRibbonBookmark(bookId: String, pageNumber: Int, scrollOffset: Float): Boolean = false
        override suspend fun deleteBookmark(bookmarkId: String) = Unit
        override fun observeAllReadingSessions(): Flow<List<ReadingSession>> = MutableStateFlow(emptyList())
        override fun observeSessionsForBook(bookId: String): Flow<List<ReadingSession>> = MutableStateFlow(emptyList())
        override suspend fun recordReadingSession(bookId: String, startPage: Int, endPage: Int, durationSeconds: Int, startedAt: Long) = Unit
        override fun observeCollections(): Flow<List<BookCollection>> = MutableStateFlow(emptyList())
        override fun observeCollectionMemberships(): Flow<List<CollectionMembership>> = MutableStateFlow(emptyList())
        override suspend fun createCollection(name: String, colorHex: String?): BookCollection =
            throw UnsupportedOperationException()
        override suspend fun renameCollection(collectionId: String, newName: String) = Unit
        override suspend fun deleteCollection(collectionId: String) = Unit
        override suspend fun setBookInCollection(bookId: String, collectionId: String, assigned: Boolean) = Unit
        override suspend fun deleteBook(bookId: String) = Unit
    }
}
