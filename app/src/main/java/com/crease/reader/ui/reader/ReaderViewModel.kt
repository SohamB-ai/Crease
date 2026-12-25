package com.crease.reader.ui.reader

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.engine.DocumentEngine
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.engine.tactile.HapticFeedbackController
import com.crease.reader.engine.tactile.PaperFoleyPlayer
import com.crease.reader.ui.navigation.CreaseDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.max

/**
 * Immutable presentation state for [ReaderScreen] across Book, Manga, and Manhwa modes.
 */
data class ReaderUiState(
    val book: Book? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val verticalScrollOffset: Float = 0f,
    val initialManhwaPageAspectRatio: Float? = null,
    val isHudVisible: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val autoCropEnabled: Boolean = true,
    val bookmarkedPages: Set<Int> = emptySet()
) {
    val activeReadingMode: ReadingMode
        get() = book?.readingMode ?: ReadingMode.BOOK

    val isCurrentPageBookmarked: Boolean
        get() = currentPage in bookmarkedPages

    val progressFraction: Float
        get() = when {
            pageCount <= 0 -> 0f
            pageCount == 1 -> 1f
            else -> ((currentPage + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
        }
}

/**
 * Coordinates document loading, 3-mode progress persistence, preferences observation,
 * and lifecycle-safe flushing/cleanup for [ReaderScreen].
 */
@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val documentEngine: DocumentEngine,
    private val preferencesDataStore: ReaderPreferencesDataStore,
    private val paperFoleyPlayer: PaperFoleyPlayer,
    private val hapticFeedbackController: HapticFeedbackController,
    val volumeKeyController: VolumeKeyController
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CreaseDestination.Reader>()

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _jumpToPageEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val jumpToPageEvents: SharedFlow<Int> = _jumpToPageEvents.asSharedFlow()

    private val aspectRatioCache = ConcurrentHashMap<Int, Float>()
    private val progressTracker = ProgressPersistenceTracker { snapshot ->
        bookRepository.updateReadingProgress(
            bookId = snapshot.bookId,
            currentPage = snapshot.currentPage,
            verticalScrollOffset = snapshot.verticalScrollOffset
        )
    }

    private var openedUriString: String? = null
    private var openJob: Job? = null
    private var debounceSaveJob: Job? = null

    init {
        observePreferences()
        observeBook()
        observeBookmarks()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesDataStore.preferences.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
    }

    private fun observeBookmarks() {
        viewModelScope.launch {
            bookRepository.observeBookmarkedPages(route.bookId).collect { pages ->
                _uiState.update { it.copy(bookmarkedPages = pages) }
            }
        }
    }

    private fun observeBook() {
        viewModelScope.launch {
            bookRepository.observeBookById(route.bookId).collect { loadedBook ->
                if (loadedBook == null) {
                    if (openedUriString == null) {
                        _uiState.update {
                            it.copy(
                                book = null,
                                isLoading = false,
                                errorMessage = "Book not found in your library."
                            )
                        }
                    }
                    return@collect
                }

                val isFirstLoad = openedUriString == null
                _uiState.update { state ->
                    state.copy(
                        book = loadedBook,
                        autoCropEnabled = if (isFirstLoad) loadedBook.isAutoCropEnabled else state.autoCropEnabled
                    )
                }

                if (openedUriString != loadedBook.uriString) {
                    openedUriString = loadedBook.uriString
                    openDocument(loadedBook)
                }
            }
        }
    }

    private fun openDocument(book: Book) {
        openJob?.cancel()
        openJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null
                )
            }
            aspectRatioCache.clear()

            try {
                documentEngine.open(Uri.parse(book.uriString))
                val count = documentEngine.getPageCount()
                if (count <= 0) {
                    _uiState.update {
                        it.copy(
                            pageCount = 0,
                            currentPage = 0,
                            isLoading = false,
                            errorMessage = "This PDF has no readable pages."
                        )
                    }
                    return@launch
                }

                val initialPage = book.currentPage.coerceIn(0, max(0, count - 1))
                val initialOffset = book.verticalScrollOffset.coerceIn(0f, 0.999f)
                val initialAspectRatio = runCatching {
                    documentEngine.getPageAspectRatio(initialPage).also {
                        aspectRatioCache[initialPage] = it
                    }
                }.getOrNull()

                progressTracker.seedSaved(
                    ReadingProgressSnapshot(
                        bookId = book.id,
                        currentPage = initialPage,
                        verticalScrollOffset = initialOffset
                    )
                )

                _uiState.update {
                    it.copy(
                        pageCount = count,
                        currentPage = initialPage,
                        verticalScrollOffset = initialOffset,
                        initialManhwaPageAspectRatio = initialAspectRatio,
                        isLoading = false,
                        errorMessage = null
                    )
                }

                // Mark book as actively opened so "Continue Reading" reflects it immediately
                bookRepository.updateReadingProgress(
                    bookId = book.id,
                    currentPage = initialPage,
                    verticalScrollOffset = initialOffset
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = formatEngineError(error)
                    )
                }
            }
        }
    }

    suspend fun getPageAspectRatio(pageIndex: Int): Float {
        aspectRatioCache[pageIndex]?.let { return it }
        return documentEngine.getPageAspectRatio(pageIndex).also { ratio ->
            aspectRatioCache[pageIndex] = ratio
        }
    }

    fun getCachedAspectRatio(pageIndex: Int): Float? = aspectRatioCache[pageIndex]

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        bitmapConfig: Bitmap.Config,
        applyAutoCrop: Boolean
    ): Bitmap {
        return documentEngine.renderPage(
            PageRenderRequest(
                pageIndex = pageIndex,
                targetWidthPx = targetWidthPx,
                applyAutoCrop = applyAutoCrop,
                bitmapConfig = bitmapConfig
            )
        )
    }

    fun onPageSettled(
        pageIndex: Int,
        prefetchWidthPx: Int,
        bitmapConfig: Bitmap.Config,
        triggerTactile: Boolean = false
    ) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = pageIndex.coerceIn(0, state.pageCount - 1)
        _uiState.update {
            it.copy(
                currentPage = clampedPage,
                verticalScrollOffset = 0f
            )
        }

        if (triggerTactile) {
            paperFoleyPlayer.playPageTurn(
                enabled = state.preferences.pageTurnSoundEnabled,
                volume = state.preferences.pageTurnSoundVolume
            )
            hapticFeedbackController.triggerPageSettle(
                enabled = state.preferences.hapticsEnabled
            )
        }

        if (progressTracker.stage(activeBook.id, clampedPage, 0f)) {
            scheduleDebouncedSave()
        }

        if (prefetchWidthPx > 0) {
            viewModelScope.launch {
                runCatching {
                    // Ensures PageBitmapLruCache triggers neighbor prefetching (page - 1, page + 1)
                    // even when the settled page itself was served from cache.
                    documentEngine.renderPage(
                        PageRenderRequest(
                            pageIndex = clampedPage,
                            targetWidthPx = prefetchWidthPx,
                            applyAutoCrop = state.autoCropEnabled,
                            bitmapConfig = bitmapConfig
                        )
                    )
                }
            }
        }
    }

    fun onManhwaScrollChanged(firstVisibleItemIndex: Int, scrollOffsetRatio: Float) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = firstVisibleItemIndex.coerceIn(0, state.pageCount - 1)
        val clampedOffset = scrollOffsetRatio.coerceIn(0f, 0.999f)
        _uiState.update {
            it.copy(
                currentPage = clampedPage,
                verticalScrollOffset = clampedOffset
            )
        }

        if (progressTracker.stage(activeBook.id, clampedPage, clampedOffset)) {
            scheduleDebouncedSave()
        }
    }

    fun onToggleHud() {
        _uiState.update { it.copy(isHudVisible = !it.isHudVisible) }
    }

    fun onHideHud() {
        _uiState.update { it.copy(isHudVisible = false) }
    }

    fun onScrubToPage(pageIndex: Int) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = pageIndex.coerceIn(0, state.pageCount - 1)
        _uiState.update {
            it.copy(
                currentPage = clampedPage,
                verticalScrollOffset = 0f
            )
        }
        _jumpToPageEvents.tryEmit(clampedPage)

        if (progressTracker.stage(activeBook.id, clampedPage, 0f)) {
            scheduleDebouncedSave()
        }
    }

    fun onSelectTheme(theme: ReaderTheme) {
        _uiState.update {
            it.copy(preferences = it.preferences.copy(globalTheme = theme))
        }
        viewModelScope.launch {
            preferencesDataStore.setGlobalTheme(theme)
        }
    }

    fun onToggleBookmark() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val page = state.currentPage.coerceIn(0, state.pageCount - 1)
        val offset = if (state.activeReadingMode == ReadingMode.MANHWA) {
            state.verticalScrollOffset
        } else {
            0f
        }
        viewModelScope.launch {
            bookRepository.toggleBookmark(
                bookId = activeBook.id,
                pageNumber = page,
                scrollOffset = offset
            )
        }
    }

    fun onToggleAutoCrop() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        val nextEnabled = !state.autoCropEnabled
        _uiState.update {
            it.copy(
                autoCropEnabled = nextEnabled,
                book = activeBook.copy(isAutoCropEnabled = nextEnabled)
            )
        }
        viewModelScope.launch(NonCancellable) {
            bookRepository.updateAutoCropEnabled(activeBook.id, nextEnabled)
        }
    }

    fun onToggleSound() {
        val nextEnabled = !_uiState.value.preferences.pageTurnSoundEnabled
        _uiState.update {
            it.copy(preferences = it.preferences.copy(pageTurnSoundEnabled = nextEnabled))
        }
        viewModelScope.launch {
            preferencesDataStore.setPageTurnSoundEnabled(nextEnabled)
        }
    }

    fun onToggleHaptics() {
        val nextEnabled = !_uiState.value.preferences.hapticsEnabled
        _uiState.update {
            it.copy(preferences = it.preferences.copy(hapticsEnabled = nextEnabled))
        }
        viewModelScope.launch {
            preferencesDataStore.setHapticsEnabled(nextEnabled)
        }
    }

    fun onCycleMode() {
        val nextMode = when (_uiState.value.activeReadingMode) {
            ReadingMode.BOOK -> ReadingMode.MANGA
            ReadingMode.MANGA -> ReadingMode.MANHWA
            ReadingMode.MANHWA -> ReadingMode.BOOK
        }
        onSwitchReadingMode(nextMode)
    }

    fun onSwitchReadingMode(newMode: ReadingMode) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (activeBook.readingMode == newMode) return

        val nextOffset = if (newMode == ReadingMode.MANHWA) state.verticalScrollOffset else 0f
        _uiState.update {
            it.copy(
                book = activeBook.copy(readingMode = newMode),
                verticalScrollOffset = nextOffset
            )
        }

        viewModelScope.launch(NonCancellable) {
            progressTracker.stage(activeBook.id, state.currentPage, nextOffset)
            progressTracker.flushIfDirty()
            bookRepository.updateReadingMode(activeBook.id, newMode)
        }
    }

    fun onRetry() {
        val activeBook = _uiState.value.book ?: return
        openedUriString = activeBook.uriString
        openDocument(activeBook)
    }

    fun flushProgressImmediately() {
        debounceSaveJob?.cancel()
        viewModelScope.launch(NonCancellable) {
            runCatching { progressTracker.flushIfDirty() }
        }
    }

    private fun scheduleDebouncedSave() {
        debounceSaveJob?.cancel()
        debounceSaveJob = viewModelScope.launch {
            delay(PROGRESS_SAVE_DEBOUNCE_MS)
            runCatching { progressTracker.flushIfDirty() }
        }
    }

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
        debounceSaveJob?.cancel()
        CoroutineScope(SupervisorJob() + Dispatchers.IO + NonCancellable).launch {
            runCatching { progressTracker.flushIfDirty() }
            runCatching { documentEngine.close() }
        }
        super.onCleared()
    }

    private companion object {
        const val PROGRESS_SAVE_DEBOUNCE_MS = 400L
    }
}
