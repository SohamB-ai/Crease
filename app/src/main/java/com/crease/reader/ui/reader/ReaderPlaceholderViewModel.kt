package com.crease.reader.ui.reader

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.ui.navigation.CreaseDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Phase 2 placeholder ViewModel exposing the selected book's persisted metadata.
 */
@HiltViewModel
class ReaderPlaceholderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    bookRepository: BookRepository
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CreaseDestination.Reader>()

    val book: StateFlow<Book?> = bookRepository.observeBookById(route.bookId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )
}
