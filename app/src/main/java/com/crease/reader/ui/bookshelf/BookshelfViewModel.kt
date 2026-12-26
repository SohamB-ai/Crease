package com.crease.reader.ui.bookshelf

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.engine.PdfErrorMapper
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.BookCollection
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.LibrarySortOrder
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.domain.repository.CollectionMembership
import com.crease.reader.domain.usecase.EstimateTimeLeftUseCase
import com.crease.reader.domain.usecase.SyncWatchedFoldersUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BookshelfFilter(val label: String) {
    ALL("All"),
    BOOK("Books"),
    MANGA("Manga"),
    MANHWA("Manhwa")
}

data class BookshelfUiState(
    val isLibraryLoaded: Boolean = true,
    val allBooks: List<Book> = emptyList(),
    val filteredBooks: List<Book> = emptyList(),
    val continueReadingBook: Book? = null,
    val continueReadingTimeLeft: String? = null,
    val selectedFilter: BookshelfFilter = BookshelfFilter.ALL,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_READ,
    val watchedFolderCount: Int = 0,
    val hasSeenGuide: Boolean = false,
    val appUiDarkMode: Boolean? = null,
    val collections: List<BookCollection> = emptyList(),
    val collectionMemberships: List<CollectionMembership> = emptyList(),
    val selectedCollectionId: String? = null,
    val showManageShelvesSheet: Boolean = false,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
    val importingLabel: String? = null,
    val importCompletedCount: Int = 0,
    val importTotalCount: Int = 0,
    val pendingQueue: List<ImportCandidate> = emptyList(),
    val initialQueueSize: Int = 0,
    val managedBookId: String? = null,
    val userMessage: String? = null
) {
    val managedBook: Book?
        get() = managedBookId?.let { id -> allBooks.firstOrNull { it.id == id } }

    val currentImportCandidate: ImportCandidate?
        get() = pendingQueue.firstOrNull()

    val currentQueuePosition: Int
        get() = if (initialQueueSize > 0 && pendingQueue.isNotEmpty()) {
            (initialQueueSize - pendingQueue.size + 1).coerceAtLeast(1)
        } else {
            1
        }

    fun bookCountInCollection(collectionId: String): Int =
        collectionMemberships.count { it.collectionId == collectionId }

    fun collectionIdsForBook(bookId: String): Set<String> =
        collectionMemberships
            .filter { it.bookId == bookId }
            .map { it.collectionId }
            .toSet()
}

sealed interface BookshelfEffect {
    data class OpenBook(val bookId: String) : BookshelfEffect
}

private data class BookshelfInteractionState(
    val selectedFilter: BookshelfFilter = BookshelfFilter.ALL,
    val selectedCollectionId: String? = null,
    val showManageShelvesSheet: Boolean = false,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
    val importingLabel: String? = null,
    val importCompletedCount: Int = 0,
    val importTotalCount: Int = 0,
    val pendingQueue: List<ImportCandidate> = emptyList(),
    val initialQueueSize: Int = 0,
    val managedBookId: String? = null,
    val userMessage: String? = null
)

@HiltViewModel
class BookshelfViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val preferencesDataStore: ReaderPreferencesDataStore,
    private val syncWatchedFoldersUseCase: SyncWatchedFoldersUseCase,
    private val estimateTimeLeftUseCase: EstimateTimeLeftUseCase
) : ViewModel() {

    private val interactionState = MutableStateFlow(BookshelfInteractionState())

    private val _effects = MutableSharedFlow<BookshelfEffect>()
    val effects = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            val watched = preferencesDataStore.preferences.first().watchedFolderUris
            if (watched.isNotEmpty()) {
                val result = syncWatchedFoldersUseCase()
                if (result.summary.importedBooks > 0) {
                    val count = result.summary.importedBooks
                    interactionState.update {
                        it.copy(
                            userMessage = "Synced $count new book${if (count == 1) "" else "s"} from watched folders."
                        )
                    }
                }
            }
        }
    }

    private val libraryMetadataFlow = combine(
        bookRepository.observeAllBooks(),
        bookRepository.observeMostRecentBook(),
        bookRepository.observeAllReadingSessions(),
        bookRepository.observeCollections(),
        bookRepository.observeCollectionMemberships()
    ) { allBooks, recentBook, allSessions, collections, memberships ->
        BaseLibrarySnapshot(
            allBooks = allBooks,
            recentBook = recentBook,
            allSessions = allSessions,
            collections = collections,
            memberships = memberships
        )
    }

    private val libraryFlow = combine(
        libraryMetadataFlow,
        preferencesDataStore.preferences
    ) { base, prefs ->
        LibrarySnapshot(
            allBooks = base.allBooks,
            recentBook = base.recentBook,
            allSessions = base.allSessions,
            collections = base.collections,
            memberships = base.memberships,
            sortOrder = prefs.librarySortOrder,
            watchedFolderCount = prefs.watchedFolderUris.size,
            hasSeenGuide = prefs.hasSeenGuide,
            appUiDarkMode = prefs.appUiDarkMode
        )
    }

    val uiState: StateFlow<BookshelfUiState> = combine(
        libraryFlow,
        interactionState
    ) { lib, local ->
        val validCollectionIds = lib.collections.map { it.id }.toSet()
        val activeCollectionId = local.selectedCollectionId?.takeIf { it in validCollectionIds }
        val activeShelfBookIds = if (activeCollectionId != null) {
            lib.memberships
                .filter { it.collectionId == activeCollectionId }
                .map { it.bookId }
                .toSet()
        } else {
            null
        }

        val query = local.searchQuery.trim()
        val filtered = lib.allBooks.filter { book ->
            val matchesCollection = activeShelfBookIds == null || book.id in activeShelfBookIds
            val matchesMode = if (activeShelfBookIds != null) {
                true
            } else {
                when (local.selectedFilter) {
                    BookshelfFilter.ALL -> true
                    BookshelfFilter.BOOK -> book.readingMode == ReadingMode.BOOK
                    BookshelfFilter.MANGA -> book.readingMode == ReadingMode.MANGA
                    BookshelfFilter.MANHWA -> book.readingMode == ReadingMode.MANHWA
                }
            }
            val matchesQuery = query.isEmpty() ||
                book.title.contains(query, ignoreCase = true) ||
                (book.author?.contains(query, ignoreCase = true) == true)
            matchesCollection && matchesMode && matchesQuery
        }
        val sortedFiltered = sortBooks(filtered, lib.sortOrder)

        val heroBook = lib.recentBook ?: lib.allBooks.firstOrNull()
        val heroTimeLeft = heroBook?.let { hero ->
            val bookModesById = lib.allBooks.associate { it.id to it.readingMode }
            val bookSessions = lib.allSessions.filter { it.bookId == hero.id }
            val modeSessions = lib.allSessions.filter { bookModesById[it.bookId] == hero.readingMode }
            estimateTimeLeftUseCase.formatTimeLeft(
                book = hero,
                bookSessions = bookSessions,
                modeSessions = modeSessions
            )
        }

        BookshelfUiState(
            isLibraryLoaded = true,
            allBooks = lib.allBooks,
            filteredBooks = sortedFiltered,
            continueReadingBook = heroBook,
            continueReadingTimeLeft = heroTimeLeft,
            selectedFilter = local.selectedFilter,
            sortOrder = lib.sortOrder,
            watchedFolderCount = lib.watchedFolderCount,
            hasSeenGuide = lib.hasSeenGuide,
            appUiDarkMode = lib.appUiDarkMode,
            collections = lib.collections,
            collectionMemberships = lib.memberships,
            selectedCollectionId = activeCollectionId,
            showManageShelvesSheet = local.showManageShelvesSheet,
            isSearchVisible = local.isSearchVisible,
            searchQuery = local.searchQuery,
            isImporting = local.isImporting,
            importingLabel = local.importingLabel,
            importCompletedCount = local.importCompletedCount,
            importTotalCount = local.importTotalCount,
            pendingQueue = local.pendingQueue,
            initialQueueSize = local.initialQueueSize,
            managedBookId = local.managedBookId,
            userMessage = local.userMessage
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = BookshelfUiState(isLibraryLoaded = false)
        )

    fun onPdfsSelected(uris: List<Uri>) = onDocumentsSelected(uris)

    fun onDocumentsSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return

        viewModelScope.launch {
            interactionState.update {
                it.copy(
                    isImporting = true,
                    importingLabel = null,
                    importCompletedCount = 0,
                    importTotalCount = uris.size
                )
            }

            val staged = mutableListOf<ImportCandidate>()
            var lastError: Throwable? = null
            var failureCount = 0

            uris.forEachIndexed { index, uri ->
                val result = bookRepository.prepareBookImport(uri)
                result.onSuccess { candidate ->
                    staged.add(candidate)
                }.onFailure { error ->
                    failureCount++
                    lastError = error
                }
                interactionState.update {
                    it.copy(importCompletedCount = index + 1)
                }
            }

            val message = when {
                staged.isEmpty() && failureCount == 1 && lastError != null ->
                    PdfErrorMapper.importErrorMessage(lastError!!)
                staged.isEmpty() && failureCount > 1 ->
                    "Could not open the $failureCount selected files. They may be unsupported, password-protected, or damaged."
                failureCount > 0 ->
                    "Prepared ${staged.size} book(s); $failureCount could not be read."
                else -> null
            }

            interactionState.update { current ->
                val mergedQueue = current.pendingQueue + staged
                current.copy(
                    isImporting = false,
                    importingLabel = null,
                    pendingQueue = mergedQueue,
                    initialQueueSize = if (current.pendingQueue.isEmpty()) mergedQueue.size else current.initialQueueSize + staged.size,
                    userMessage = message ?: current.userMessage
                )
            }
        }
    }

    fun onFolderTreeSelected(treeUri: Uri) {
        viewModelScope.launch {
            interactionState.update {
                it.copy(
                    isImporting = true,
                    importingLabel = "Scanning folder / drive…",
                    importCompletedCount = 0,
                    importTotalCount = 0
                )
            }

            val result = bookRepository.importFolderTree(treeUri) { completed, total ->
                interactionState.update {
                    it.copy(
                        importingLabel = "Importing from folder ($completed/$total)…",
                        importCompletedCount = completed,
                        importTotalCount = total
                    )
                }
            }

            if (result.isSuccess) {
                preferencesDataStore.addWatchedFolderUri(treeUri.toString())
            }

            val summaryMessage = result.fold(
                onSuccess = { summary ->
                    when {
                        summary.scannedFiles == 0 ->
                            "Folder saved to watched list • No PDF, CBZ, or EPUB files found yet."
                        summary.importedBooks == 0 && summary.skippedDuplicates > 0 ->
                            "All ${summary.skippedDuplicates} book(s) in this folder are already on your shelf."
                        summary.importedBooks > 0 -> buildString {
                            append("Imported ${summary.importedBooks} book")
                            if (summary.importedBooks != 1) append("s")
                            if (summary.skippedDuplicates > 0) {
                                append(" • skipped ${summary.skippedDuplicates} duplicate")
                                if (summary.skippedDuplicates != 1) append("s")
                            }
                            if (summary.failedFiles > 0) {
                                append(" • ${summary.failedFiles} unreadable")
                            }
                        }
                        else -> "Could not import files from the selected folder."
                    }
                },
                onFailure = {
                    "Unable to read files from the selected folder or drive."
                }
            )

            interactionState.update {
                it.copy(
                    isImporting = false,
                    importingLabel = null,
                    userMessage = summaryMessage
                )
            }
        }
    }

    fun onSyncWatchedFolders() {
        if (interactionState.value.isImporting) return
        viewModelScope.launch {
            interactionState.update {
                it.copy(
                    isImporting = true,
                    importingLabel = "Syncing watched folders…",
                    importCompletedCount = 0,
                    importTotalCount = 0
                )
            }

            val result = syncWatchedFoldersUseCase { completed, total ->
                interactionState.update {
                    it.copy(
                        importingLabel = "Syncing folders ($completed/$total)…",
                        importCompletedCount = completed,
                        importTotalCount = total
                    )
                }
            }

            val message = when {
                result.folderCount == 0 -> "No watched folders yet. Import a folder first."
                result.accessibleFolders == 0 -> "Watched folder or drive is currently unavailable."
                result.summary.importedBooks > 0 -> {
                    val added = result.summary.importedBooks
                    "Synced $added new book${if (added == 1) "" else "s"} (${result.summary.skippedDuplicates} already on shelf)."
                }
                else -> "Watched folders are up to date."
            }

            interactionState.update {
                it.copy(
                    isImporting = false,
                    importingLabel = null,
                    userMessage = message
                )
            }
        }
    }

    fun onSelectSortOrder(sortOrder: LibrarySortOrder) {
        viewModelScope.launch {
            preferencesDataStore.setLibrarySortOrder(sortOrder)
        }
    }

    fun onMarkGuideSeen() {
        viewModelScope.launch {
            preferencesDataStore.setHasSeenGuide(true)
        }
    }

    fun onSelectFilter(filter: BookshelfFilter) {
        interactionState.update {
            it.copy(
                selectedFilter = filter,
                selectedCollectionId = null
            )
        }
    }

    fun onSelectCollection(collectionId: String) {
        interactionState.update { current ->
            val nextId = if (current.selectedCollectionId == collectionId) null else collectionId
            current.copy(selectedCollectionId = nextId)
        }
    }

    fun onOpenManageShelves() {
        interactionState.update { it.copy(showManageShelvesSheet = true) }
    }

    fun onDismissManageShelves() {
        interactionState.update { it.copy(showManageShelvesSheet = false) }
    }

    fun onCreateCollection(name: String, colorHex: String? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            bookRepository.createCollection(trimmed, colorHex)
        }
    }

    fun onRenameCollection(collectionId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            bookRepository.renameCollection(collectionId, trimmed)
        }
    }

    fun onDeleteCollection(collectionId: String) {
        viewModelScope.launch {
            bookRepository.deleteCollection(collectionId)
            interactionState.update { current ->
                if (current.selectedCollectionId == collectionId) {
                    current.copy(selectedCollectionId = null)
                } else {
                    current
                }
            }
        }
    }

    fun onSetBookInCollection(bookId: String, collectionId: String, assigned: Boolean) {
        viewModelScope.launch {
            bookRepository.setBookInCollection(bookId, collectionId, assigned)
        }
    }

    fun onCreateAndAssignCollection(bookId: String, name: String, colorHex: String? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val created = bookRepository.createCollection(trimmed, colorHex)
            bookRepository.setBookInCollection(bookId, created.id, true)
        }
    }

    fun onToggleSearch() {
        interactionState.update { state ->
            val nextVisible = !state.isSearchVisible
            state.copy(
                isSearchVisible = nextVisible,
                searchQuery = if (nextVisible) state.searchQuery else ""
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        interactionState.update { it.copy(searchQuery = query) }
    }

    fun onToggleAppTheme(currentlyDark: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setAppUiDarkMode(!currentlyDark)
        }
    }

    fun onOpenBookManagement(book: Book) {
        interactionState.update { it.copy(managedBookId = book.id) }
    }

    fun onDismissBookManagement() {
        interactionState.update { it.copy(managedBookId = null) }
    }

    fun onChangeBookMode(bookId: String, mode: ReadingMode) {
        viewModelScope.launch {
            bookRepository.updateReadingMode(bookId, mode)
        }
    }

    fun onRenameBook(bookId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            bookRepository.renameBook(bookId, trimmed)
            interactionState.update {
                it.copy(
                    managedBookId = null,
                    userMessage = "Renamed to \"$trimmed\""
                )
            }
        }
    }

    fun onRemoveBookFromShelf(book: Book) {
        viewModelScope.launch {
            bookRepository.deleteBook(book.id)
            interactionState.update {
                it.copy(
                    managedBookId = null,
                    userMessage = "Removed \"${book.title}\" from shelf"
                )
            }
        }
    }

    fun onConfirmCurrentImport(
        finalTitle: String,
        selectedMode: ReadingMode,
        startReading: Boolean
    ) {
        val candidate = interactionState.value.pendingQueue.firstOrNull() ?: return
        viewModelScope.launch {
            val savedBook = bookRepository.confirmImport(
                candidate = candidate,
                finalTitle = finalTitle,
                selectedMode = selectedMode
            )
            interactionState.update { current ->
                val remaining = current.pendingQueue.drop(1)
                current.copy(
                    pendingQueue = remaining,
                    initialQueueSize = if (remaining.isEmpty()) 0 else current.initialQueueSize,
                    userMessage = if (remaining.isEmpty() && !startReading) {
                        "Added \"${savedBook.title}\" to your shelf"
                    } else {
                        null
                    }
                )
            }
            if (startReading) {
                _effects.emit(BookshelfEffect.OpenBook(savedBook.id))
            }
        }
    }

    fun onSkipCurrentImport() {
        val candidate = interactionState.value.pendingQueue.firstOrNull() ?: return
        viewModelScope.launch {
            if (!candidate.isDuplicate) {
                bookRepository.discardPendingImport(candidate)
            }
            interactionState.update { current ->
                val remaining = current.pendingQueue.drop(1)
                current.copy(
                    pendingQueue = remaining,
                    initialQueueSize = if (remaining.isEmpty()) 0 else current.initialQueueSize
                )
            }
        }
    }

    fun onDismissAllPendingImports() {
        val remaining = interactionState.value.pendingQueue
        if (remaining.isEmpty()) return
        viewModelScope.launch {
            remaining.forEach { candidate ->
                if (!candidate.isDuplicate) {
                    bookRepository.discardPendingImport(candidate)
                }
            }
            interactionState.update {
                it.copy(pendingQueue = emptyList(), initialQueueSize = 0)
            }
        }
    }

    fun onConsumeMessage() {
        interactionState.update { it.copy(userMessage = null) }
    }

    private data class BaseLibrarySnapshot(
        val allBooks: List<Book>,
        val recentBook: Book?,
        val allSessions: List<com.crease.reader.domain.model.ReadingSession>,
        val collections: List<BookCollection>,
        val memberships: List<CollectionMembership>
    )

    private data class LibrarySnapshot(
        val allBooks: List<Book>,
        val recentBook: Book?,
        val allSessions: List<com.crease.reader.domain.model.ReadingSession>,
        val collections: List<BookCollection>,
        val memberships: List<CollectionMembership>,
        val sortOrder: LibrarySortOrder,
        val watchedFolderCount: Int,
        val hasSeenGuide: Boolean,
        val appUiDarkMode: Boolean?
    )

    companion object {
        internal fun sortBooks(books: List<Book>, sortOrder: LibrarySortOrder): List<Book> =
            when (sortOrder) {
                LibrarySortOrder.RECENTLY_READ -> books.sortedWith(
                    compareByDescending<Book> { it.lastReadAt ?: Long.MIN_VALUE }
                        .thenByDescending { it.updatedAt }
                        .thenByDescending { it.createdAt }
                )
                LibrarySortOrder.TITLE_ASC -> books.sortedWith(
                    compareBy<Book> { it.title.lowercase() }
                        .thenByDescending { it.createdAt }
                )
                LibrarySortOrder.RECENTLY_ADDED -> books.sortedByDescending { it.createdAt }
            }
    }
}
