package com.crease.reader.ui.reader

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.ui.navigation.CreaseDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.max

/**
 * UI state for the temporary Phase 3 PDF rendering verification hook inside [ReaderScreen].
 */
data class ReaderUiState(
    val book: Book? = null,
    val isBookLoading: Boolean = true,
    val isPageRendering: Boolean = false,
    val currentPage: Int = 0,
    val pageCount: Int = 0,
    val autoCropEnabled: Boolean = true,
    val renderedBitmap: Bitmap? = null,
    val lastRenderTimeMs: Long? = null,
    val errorMessage: String? = null
) {
    val canGoPrevious: Boolean
        get() = currentPage > 0 && pageCount > 0 && errorMessage == null

    val canGoNext: Boolean
        get() = currentPage < pageCount - 1 && errorMessage == null

    val canToggleAutoCrop: Boolean
        get() = pageCount > 0 && errorMessage == null
}

/**
 * ViewModel wiring the persisted [Book] to [DocumentEngine] so Phase 3 PDF rendering,
 * auto-margin cropping, and memory usage can be verified on device.
 */
@HiltViewModel
class ReaderPlaceholderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val documentEngine: DocumentEngine
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CreaseDestination.Reader>()

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var openedUriString: String? = null
    private var openJob: Job? = null
    private var renderJob: Job? = null
    private var targetWidthPx: Int = DEFAULT_RENDER_WIDTH_PX
    private var lastRenderedWidthPx: Int = DEFAULT_RENDER_WIDTH_PX

    init {
        observeBook()
    }

    private fun observeBook() {
        viewModelScope.launch {
            bookRepository.observeBookById(route.bookId).collect { loadedBook ->
                if (loadedBook == null) {
                    if (openedUriString == null) {
                        _uiState.update {
                            it.copy(
                                book = null,
                                isBookLoading = false,
                                isPageRendering = false,
                                errorMessage = "Book not found in your library."
                            )
                        }
                    }
                    return@collect
                }

                _uiState.update {
                    it.copy(
                        book = loadedBook,
                        isBookLoading = false
                    )
                }

                if (openedUriString != loadedBook.uriString) {
                    openedUriString = loadedBook.uriString
                    openAndRenderBook(loadedBook)
                }
            }
        }
    }

    private fun openAndRenderBook(book: Book) {
        openJob?.cancel()
        renderJob?.cancel()

        openJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPageRendering = true,
                    renderedBitmap = null,
                    lastRenderTimeMs = null,
                    errorMessage = null
                )
            }

            try {
                documentEngine.open(Uri.parse(book.uriString))
                val count = documentEngine.getPageCount()
                if (count <= 0) {
                    _uiState.update {
                        it.copy(
                            pageCount = 0,
                            currentPage = 0,
                            isPageRendering = false,
                            errorMessage = "This PDF has no readable pages."
                        )
                    }
                    return@launch
                }

                val initialPage = book.currentPage.coerceIn(0, max(0, count - 1))
                val initialCrop = book.isAutoCropEnabled
                _uiState.update {
                    it.copy(
                        pageCount = count,
                        currentPage = initialPage,
                        autoCropEnabled = initialCrop
                    )
                }

                renderPageInternal(
                    book = book,
                    pageIndex = initialPage,
                    applyAutoCrop = initialCrop
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        isPageRendering = false,
                        errorMessage = formatEngineError(error)
                    )
                }
            }
        }
    }

    fun onPreviousPage() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (!state.canGoPrevious) return

        val previousPage = state.currentPage - 1
        _uiState.update { it.copy(currentPage = previousPage) }
        launchPageRender(activeBook, previousPage, state.autoCropEnabled)
    }

    fun onNextPage() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (!state.canGoNext) return

        val nextPage = state.currentPage + 1
        _uiState.update { it.copy(currentPage = nextPage) }
        launchPageRender(activeBook, nextPage, state.autoCropEnabled)
    }

    fun onToggleAutoCrop() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (!state.canToggleAutoCrop) return

        val nextCropState = !state.autoCropEnabled
        _uiState.update { it.copy(autoCropEnabled = nextCropState) }
        launchPageRender(activeBook, state.currentPage, nextCropState)
    }

    fun onRetry() {
        val activeBook = _uiState.value.book ?: return
        openedUriString = activeBook.uriString
        openAndRenderBook(activeBook)
    }

    fun onViewportWidthChanged(widthPx: Int) {
        if (widthPx <= 0) return
        val clamped = widthPx.coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)
        targetWidthPx = clamped

        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount > 0 &&
            state.errorMessage == null &&
            state.renderedBitmap != null &&
            abs(clamped - lastRenderedWidthPx) > WIDTH_RERENDER_THRESHOLD_PX
        ) {
            launchPageRender(activeBook, state.currentPage, state.autoCropEnabled)
        }
    }

    private fun launchPageRender(
        book: Book,
        pageIndex: Int,
        applyAutoCrop: Boolean
    ) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            renderPageInternal(
                book = book,
                pageIndex = pageIndex,
                applyAutoCrop = applyAutoCrop
            )
        }
    }

    private suspend fun renderPageInternal(
        book: Book,
        pageIndex: Int,
        applyAutoCrop: Boolean
    ) {
        _uiState.update { it.copy(isPageRendering = true, errorMessage = null) }
        val renderWidth = targetWidthPx
        val startNanos = System.nanoTime()

        try {
            val bitmap = documentEngine.renderPage(
                PageRenderRequest(
                    pageIndex = pageIndex,
                    targetWidthPx = renderWidth,
                    applyAutoCrop = applyAutoCrop,
                    bitmapConfig = bitmapConfigFor(book.readingMode)
                )
            )
            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)
            lastRenderedWidthPx = renderWidth
            _uiState.update {
                it.copy(
                    renderedBitmap = bitmap,
                    isPageRendering = false,
                    lastRenderTimeMs = elapsedMs,
                    errorMessage = null
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            _uiState.update {
                it.copy(
                    isPageRendering = false,
                    errorMessage = formatEngineError(error)
                )
            }
        }
    }

    private fun bitmapConfigFor(readingMode: ReadingMode): Bitmap.Config =
        if (readingMode == ReadingMode.MANHWA) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888

    private fun formatEngineError(error: Throwable): String {
        val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
        return if (detail != null) {
            "Unable to open or render this PDF.\n$detail"
        } else {
            "Unable to open or render this PDF. Please verify the file still exists and has read permission."
        }
    }

    override fun onCleared() {
        openJob?.cancel()
        renderJob?.cancel()
        CoroutineScope(SupervisorJob() + Dispatchers.IO + NonCancellable).launch {
            runCatching { documentEngine.close() }
        }
        super.onCleared()
    }

    private companion object {
        const val DEFAULT_RENDER_WIDTH_PX = 1080
        const val MIN_RENDER_WIDTH_PX = 480
        const val MAX_RENDER_WIDTH_PX = 2160
        const val WIDTH_RERENDER_THRESHOLD_PX = 128
    }
}
