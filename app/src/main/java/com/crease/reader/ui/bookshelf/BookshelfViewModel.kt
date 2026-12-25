package com.crease.reader.ui.bookshelf

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.BookRepository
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
    val selectedFilter: BookshelfFilter = BookshelfFilter.ALL,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
    val importCompletedCount: Int = 0,
    val importTotalCount: Int = 0,
    val pendingQueue: List<ImportCandidate> = emptyList(),
    val initialQueueSize: Int = 0,
    val userMessage: String? = null
) {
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
    val userMessage: String? = null
)

@HiltViewModel
class BookshelfViewModel @Inject constructor(
    private val bookRepository: BookRepository
) : ViewModel() {

    private val interactionState = MutableStateFlow(BookshelfInteractionState())

    private val _effects = MutableSharedFlow<BookshelfEffect>()
    val effects = _effects.asSharedFlow()

    val uiState: StateFlow<BookshelfUiState> = combine(
        bookRepository.observeAllBooks(),
        bookRepository.observeMostRecentBook(),
        interactionState
    ) { allBooks, recentBook, local ->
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

        BookshelfUiState(
            allBooks = allBooks,
            filteredBooks = filtered,
            continueReadingBook = recentBook ?: allBooks.firstOrNull(),
            selectedFilter = local.selectedFilter,
            isSearchVisible = local.isSearchVisible,
            searchQuery = local.searchQuery,
            isImporting = local.isImporting,
            importCompletedCount = local.importCompletedCount,
            importTotalCount = local.importTotalCount,
            pendingQueue = local.pendingQueue,
            initialQueueSize = local.initialQueueSize,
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
            var failureCount = 0

            uris.forEachIndexed { index, uri ->
                val result = bookRepository.preparePdfImport(uri)
                result.onSuccess { candidate ->
                    staged.add(candidate)
                }.onFailure {
                    failureCount++
                }
                interactionState.update {
                    it.copy(importCompletedCount = index + 1)
                }
            }

            val message = when {
                staged.isEmpty() && failureCount > 0 ->
                    "Could not open the selected PDF. It may be corrupted or password-protected."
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
