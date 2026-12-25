package com.crease.reader.ui.bookshelf

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crease.reader.domain.engine.PdfErrorMapper
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.domain.usecase.EstimateTimeLeftUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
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
    val allBooks: List<Book> = emptyList(),
    val filteredBooks: List<Book> = emptyList(),
    val continueReadingBook: Book? = null,
    val continueReadingTimeLeft: String? = null,
    val selectedFilter: BookshelfFilter = BookshelfFilter.ALL,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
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
}

sealed interface BookshelfEffect {
    data class OpenBook(val bookId: String) : BookshelfEffect
}

private data class BookshelfInteractionState(
    val selectedFilter: BookshelfFilter = BookshelfFilter.ALL,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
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
    private val estimateTimeLeftUseCase: EstimateTimeLeftUseCase
) : ViewModel() {

    private val interactionState = MutableStateFlow(BookshelfInteractionState())

    private val _effects = MutableSharedFlow<BookshelfEffect>()
    val effects = _effects.asSharedFlow()

    val uiState: StateFlow<BookshelfUiState> = combine(
        bookRepository.observeAllBooks(),
        bookRepository.observeMostRecentBook(),
        bookRepository.observeAllReadingSessions(),
        interactionState
    ) { allBooks, recentBook, allSessions, local ->
        val query = local.searchQuery.trim()
        val filtered = allBooks.filter { book ->
            val matchesMode = when (local.selectedFilter) {
                BookshelfFilter.ALL -> true
                BookshelfFilter.BOOK -> book.readingMode == ReadingMode.BOOK
                BookshelfFilter.MANGA -> book.readingMode == ReadingMode.MANGA
                BookshelfFilter.MANHWA -> book.readingMode == ReadingMode.MANHWA
            }
            val matchesQuery = query.isEmpty() || book.title.contains(query, ignoreCase = true)
            matchesMode && matchesQuery
        }

        val heroBook = recentBook ?: allBooks.firstOrNull()
        val heroTimeLeft = heroBook?.let { hero ->
            val bookModesById = allBooks.associate { it.id to it.readingMode }
            val bookSessions = allSessions.filter { it.bookId == hero.id }
            val modeSessions = allSessions.filter { bookModesById[it.bookId] == hero.readingMode }
            estimateTimeLeftUseCase.formatTimeLeft(
                book = hero,
                bookSessions = bookSessions,
                modeSessions = modeSessions
            )
        }

        BookshelfUiState(
            allBooks = allBooks,
            filteredBooks = filtered,
            continueReadingBook = heroBook,
            continueReadingTimeLeft = heroTimeLeft,
            selectedFilter = local.selectedFilter,
            isSearchVisible = local.isSearchVisible,
            searchQuery = local.searchQuery,
            isImporting = local.isImporting,
            importCompletedCount = local.importCompletedCount,
            importTotalCount = local.importTotalCount,
            pendingQueue = local.pendingQueue,
            initialQueueSize = local.initialQueueSize,
            managedBookId = local.managedBookId,
            userMessage = local.userMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BookshelfUiState()
    )

    fun onPdfsSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return

        viewModelScope.launch {
            interactionState.update {
                it.copy(
                    isImporting = true,
                    importCompletedCount = 0,
                    importTotalCount = uris.size
                )
            }

            val staged = mutableListOf<ImportCandidate>()
            var lastError: Throwable? = null
            var failureCount = 0

            uris.forEachIndexed { index, uri ->
                val result = bookRepository.preparePdfImport(uri)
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
                    "Could not open the $failureCount selected PDFs. They may be password-protected or damaged."
                failureCount > 0 ->
                    "Prepared ${staged.size} PDF(s); $failureCount could not be read."
                else -> null
            }

            interactionState.update { current ->
                val mergedQueue = current.pendingQueue + staged
                current.copy(
                    isImporting = false,
                    pendingQueue = mergedQueue,
                    initialQueueSize = if (current.pendingQueue.isEmpty()) mergedQueue.size else current.initialQueueSize + staged.size,
                    userMessage = message ?: current.userMessage
                )
            }
        }
    }

    fun onSelectFilter(filter: BookshelfFilter) {
        interactionState.update { it.copy(selectedFilter = filter) }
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
}
