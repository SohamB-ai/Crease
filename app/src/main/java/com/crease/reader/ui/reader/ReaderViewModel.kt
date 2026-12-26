package com.crease.reader.ui.reader

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.engine.DocumentEngineFactory
import com.crease.reader.domain.engine.ManagedDocumentSession
import com.crease.reader.domain.engine.PageRenderRequest
import com.crease.reader.domain.engine.PdfErrorMapper
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.Bookmark
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.model.ReadingSession
import com.crease.reader.domain.repository.BookRepository
import com.crease.reader.domain.usecase.EstimateTimeLeftUseCase
import com.crease.reader.domain.usecase.ResolveReaderAppearanceUseCase
import com.crease.reader.engine.epub.EpubLayoutSpec
import com.crease.reader.engine.tactile.DndSanctuaryManager
import com.crease.reader.engine.tactile.HapticFeedbackController
import com.crease.reader.engine.tactile.PaperFoleyPlayer
import com.crease.reader.engine.tactile.SanctuaryEntryResult
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import com.crease.reader.ui.navigation.CreaseDestination
import com.crease.reader.ui.reader.overlays.QuickPeekState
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.max

/**
 * Target coordinates for programmatic page jumps (scrubber, Quick-Peek snap-back, bookmarks).
 */
data class ReaderJumpTarget(
    val pageIndex: Int,
    val scrollOffset: Float = 0f
)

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
    val errorKind: PdfOpenErrorKind? = null,
    val errorMessage: String? = null,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val effectiveTheme: ReaderTheme = ReaderTheme.WARM_CREAM,
    val effectiveKelvin: Int = 5000,
    val isUsingBookOverride: Boolean = false,
    val isSunsetScheduleActive: Boolean = false,
    val autoCropEnabled: Boolean = true,
    val bookmarks: List<Bookmark> = emptyList(),
    val quickPeekState: QuickPeekState = QuickPeekState(),
    val isSanctuaryActive: Boolean = false,
    val showDndPermissionDialog: Boolean = false,
    val showBookmarksSheet: Boolean = false,
    val engineContentRevision: Int = 0,
    val estimatedTimeLeft: String? = null
) {
    val activeReadingMode: ReadingMode
        get() = book?.readingMode ?: ReadingMode.BOOK

    val activeRibbonBookmark: Bookmark?
        get() = bookmarks.firstOrNull { it.isRibbon }

    val bookmarkedPages: Set<Int>
        get() = bookmarks.map { it.pageNumber }.toSet()

    val isCurrentPageBookmarked: Boolean
        get() = currentPage in bookmarkedPages

    val isCurrentPageRibbon: Boolean
        get() = activeRibbonBookmark?.pageNumber == currentPage

    val isQuickPeekVisible: Boolean
        get() = quickPeekState.isPillVisible

    val quickPeekAnchorPage: Int?
        get() = quickPeekState.anchorPage

    val progressFraction: Float
        get() = when {
            pageCount <= 0 -> 0f
            pageCount == 1 -> 1f
            else -> ((currentPage + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
        }
}

sealed interface ReaderEffect {
    data object NavigateBack : ReaderEffect
}

/**
 * Coordinates document loading, 3-mode progress persistence, active session logging,
 * broken-URI relinking, preferences observation, and lifecycle-safe cleanup for [ReaderScreen].
 */
@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val documentEngineFactory: DocumentEngineFactory,
    private val preferencesDataStore: ReaderPreferencesDataStore,
    private val paperFoleyPlayer: PaperFoleyPlayer,
    private val hapticFeedbackController: HapticFeedbackController,
    private val dndSanctuaryManager: DndSanctuaryManager,
    private val estimateTimeLeftUseCase: EstimateTimeLeftUseCase,
    private val resolveReaderAppearanceUseCase: ResolveReaderAppearanceUseCase,
    val volumeKeyController: VolumeKeyController,
    val sessionCoordinator: ReaderSessionCoordinator
) : ViewModel() {

    val sessionId: String = UUID.randomUUID().toString()

    private data class PendingKelvinSave(
        val bookId: String?,
        val kelvin: Int,
        val isBookOverride: Boolean,
        val disableAutoSunsetWarmth: Boolean = false
    )

    private val route = savedStateHandle.toRoute<CreaseDestination.Reader>()

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val localTimeFlow = MutableStateFlow(LocalTime.now())

    private val _jumpToPageEvents = MutableSharedFlow<ReaderJumpTarget>(extraBufferCapacity = 16)
    val jumpToPageEvents: SharedFlow<ReaderJumpTarget> = _jumpToPageEvents.asSharedFlow()

    private val _effects = MutableSharedFlow<ReaderEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<ReaderEffect> = _effects.asSharedFlow()

    private val aspectRatioCache = ConcurrentHashMap<Int, Float>()
    private val progressTracker = ProgressPersistenceTracker { snapshot ->
        bookRepository.updateReadingProgress(
            bookId = snapshot.bookId,
            currentPage = snapshot.currentPage,
            verticalScrollOffset = snapshot.verticalScrollOffset
        )
    }
    private val sessionTracker = ReadingSessionTracker(
        minDurationSeconds = EstimateTimeLeftUseCase.MIN_SESSION_DURATION_SECONDS,
        elapsedMsProvider = { SystemClock.elapsedRealtime() },
        wallTimeMsProvider = { System.currentTimeMillis() }
    )

    private var cachedBookSessions: List<ReadingSession> = emptyList()
    private var cachedModeSessions: List<ReadingSession> = emptyList()

    private var isLifecycleResumed: Boolean = false
    private var pendingDndEnableAfterSettings: Boolean = false
    private var openedUriString: String? = null
    private var activeEngineSession: ManagedDocumentSession? = null
    private var epubLayoutSpec: EpubLayoutSpec = EpubLayoutSpec()
    private var openJob: Job? = null
    private var layoutRefreshJob: Job? = null
    private var debounceSaveJob: Job? = null
    private var kelvinDebounceJob: Job? = null
    private var clockTickerJob: Job? = null

    @Volatile
    private var pendingKelvinSave: PendingKelvinSave? = null

    init {
        observePreferences()
        observeBook()
        observeLocalClock()
        observeBookmarks()
        observeSessions()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesDataStore.preferences.collect { prefs ->
                val previous = _uiState.value.preferences
                _uiState.update { state ->
                    applyResolvedAppearance(state.copy(preferences = prefs))
                }
                if (isLifecycleResumed) {
                    syncSanctuaryForCurrentState(prefs.autoDndSanctuary)
                }
                if (previous.splitMangaSpreads != prefs.splitMangaSpreads ||
                    previous.epubFontSizeSp != prefs.epubFontSizeSp ||
                    previous.epubLineSpacingMultiplier != prefs.epubLineSpacingMultiplier
                ) {
                    refreshDynamicEngineLayout()
                }
            }
        }
    }

    private fun observeLocalClock() {
        viewModelScope.launch {
            localTimeFlow.collect { now ->
                _uiState.update { state ->
                    applyResolvedAppearance(state, now)
                }
            }
        }
    }

    private fun observeBookmarks() {
        viewModelScope.launch {
            bookRepository.observeBookmarksForBook(route.bookId).collect { list ->
                _uiState.update { it.copy(bookmarks = list) }
            }
        }
    }

    private fun observeSessions() {
        viewModelScope.launch {
            combine(
                bookRepository.observeAllBooks(),
                bookRepository.observeSessionsForBook(route.bookId),
                bookRepository.observeAllReadingSessions()
            ) { allBooks, bookSessions, allSessions ->
                val activeMode = allBooks.firstOrNull { it.id == route.bookId }?.readingMode
                val modeBookIds = if (activeMode != null) {
                    allBooks.filter { it.readingMode == activeMode }.map { it.id }.toSet()
                } else {
                    emptySet()
                }
                val modeSessions = allSessions.filter { it.bookId in modeBookIds }
                bookSessions to modeSessions
            }.collect { (bookSessions, modeSessions) ->
                cachedBookSessions = bookSessions
                cachedModeSessions = modeSessions
                recomputeEstimatedTimeLeft()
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
                                errorKind = PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
                                errorMessage = "Book not found in your library."
                            )
                        }
                    }
                    return@collect
                }

                val isFirstLoad = openedUriString == null
                _uiState.update { state ->
                    applyResolvedAppearance(
                        state.copy(
                            book = loadedBook,
                            autoCropEnabled = if (isFirstLoad) loadedBook.isAutoCropEnabled else state.autoCropEnabled
                        )
                    )
                }
                recomputeEstimatedTimeLeft()

                if (openedUriString != loadedBook.uriString) {
                    openedUriString = loadedBook.uriString
                    openDocument(loadedBook)
                }
            }
        }
    }

    private fun openDocument(book: Book) {
        openJob?.cancel()
        layoutRefreshJob?.cancel()
        openJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorKind = null,
                    errorMessage = null
                )
            }
            aspectRatioCache.clear()

            try {
                runCatching { activeEngineSession?.engine?.close() }
                val prefs = _uiState.value.preferences
                val session = documentEngineFactory.create(
                    format = book.fileFormat,
                    readingMode = book.readingMode,
                    splitMangaSpreads = prefs.splitMangaSpreads
                )
                activeEngineSession = session
                session.engine.open(Uri.parse(book.uriString))

                session.epubEngine?.let { epubEngine ->
                    val configuredSpec = epubLayoutSpec.copy(
                        fontSizeSp = prefs.epubFontSizeSp,
                        lineSpacingMultiplier = prefs.epubLineSpacingMultiplier
                    )
                    epubLayoutSpec = configuredSpec
                    epubEngine.updateLayoutAndRemapPage(configuredSpec, book.currentPage)
                }

                val count = session.engine.getPageCount()
                if (count <= 0) {
                    _uiState.update {
                        it.copy(
                            pageCount = 0,
                            currentPage = 0,
                            isLoading = false,
                            errorKind = PdfOpenErrorKind.CORRUPT_OR_EMPTY,
                            errorMessage = PdfErrorMapper.readerErrorMessage(PdfOpenErrorKind.CORRUPT_OR_EMPTY)
                        )
                    }
                    return@launch
                }

                if (count != book.totalPages) {
                    bookRepository.updateTotalPages(book.id, count)
                }

                val initialPage = book.currentPage.coerceIn(0, max(0, count - 1))
                val initialOffset = book.verticalScrollOffset.coerceIn(0f, 0.999f)
                val initialAspectRatio = runCatching {
                    session.engine.getPageAspectRatio(initialPage).also {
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
                        errorKind = null,
                        errorMessage = null,
                        engineContentRevision = it.engineContentRevision + 1
                    )
                }
                recomputeEstimatedTimeLeft()

                if (isLifecycleResumed) {
                    sessionTracker.startOrResume(book.id, initialPage)
                }

                bookRepository.updateReadingProgress(
                    bookId = book.id,
                    currentPage = initialPage,
                    verticalScrollOffset = initialOffset
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val kind = PdfErrorMapper.classify(error)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorKind = kind,
                        errorMessage = PdfErrorMapper.readerErrorMessage(kind)
                    )
                }
            }
        }
    }

    suspend fun getPageAspectRatio(pageIndex: Int): Float {
        aspectRatioCache[pageIndex]?.let { return it }
        val engine = activeEngineSession?.engine ?: throw IllegalStateException("DocumentEngine is not open")
        return engine.getPageAspectRatio(pageIndex).also { ratio ->
            aspectRatioCache[pageIndex] = ratio
        }
    }

    fun getCachedAspectRatio(pageIndex: Int): Float? = aspectRatioCache[pageIndex]

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        bitmapConfig: Bitmap.Config,
        applyAutoCrop: Boolean,
        prefetchNeighbors: Boolean = true
    ): Bitmap {
        val engine = activeEngineSession?.engine ?: throw IllegalStateException("DocumentEngine is not open")
        return engine.renderPage(
            PageRenderRequest(
                pageIndex = pageIndex,
                targetWidthPx = targetWidthPx,
                applyAutoCrop = applyAutoCrop,
                bitmapConfig = bitmapConfig,
                prefetchNeighbors = prefetchNeighbors
            )
        )
    }

    suspend fun renderScrubberThumbnail(pageIndex: Int): Bitmap? {
        val engine = activeEngineSession?.engine ?: return null
        val total = _uiState.value.pageCount
        if (total <= 0 || pageIndex !in 0 until total) return null
        return runCatching {
            engine.renderPage(
                PageRenderRequest(
                    pageIndex = pageIndex,
                    targetWidthPx = SCRUBBER_THUMBNAIL_WIDTH_PX,
                    applyAutoCrop = false,
                    bitmapConfig = Bitmap.Config.RGB_565,
                    prefetchNeighbors = false
                )
            )
        }.getOrNull()
    }

    fun onPageTurnStarted(normalizedVelocity: Float = PaperFoleyPlayer.DEFAULT_VELOCITY) {
        val state = _uiState.value
        if (state.book == null || state.pageCount <= 0) return
        paperFoleyPlayer.playPageTurn(
            enabled = state.preferences.pageTurnSoundEnabled,
            volume = state.preferences.pageTurnSoundVolume,
            normalizedVelocity = normalizedVelocity
        )
    }

    fun onPageSettled(
        pageIndex: Int,
        prefetchWidthPx: Int,
        bitmapConfig: Bitmap.Config,
        triggerTactile: Boolean = false,
        normalizedVelocity: Float = PaperFoleyPlayer.DEFAULT_VELOCITY,
        triggerSound: Boolean = false
    ) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = pageIndex.coerceIn(0, state.pageCount - 1)
        _uiState.update { current ->
            current.copy(
                currentPage = clampedPage,
                verticalScrollOffset = 0f,
                quickPeekState = if (triggerTactile) {
                    current.quickPeekState.onManualPageTurn()
                } else {
                    current.quickPeekState
                }
            )
        }
        recomputeEstimatedTimeLeft()

        if (triggerTactile) {
            if (triggerSound) {
                paperFoleyPlayer.playPageTurn(
                    enabled = state.preferences.pageTurnSoundEnabled,
                    volume = state.preferences.pageTurnSoundVolume,
                    normalizedVelocity = normalizedVelocity
                )
            }
            hapticFeedbackController.triggerPageSettle(
                enabled = state.preferences.hapticsEnabled
            )
        }

        if (progressTracker.stage(activeBook.id, clampedPage, 0f)) {
            scheduleDebouncedSave()
        }

        if (prefetchWidthPx > 0) {
            val engine = activeEngineSession?.engine
            if (engine != null) {
                viewModelScope.launch {
                    runCatching {
                        engine.renderPage(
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
    }

    fun onManhwaScrollChanged(
        firstVisibleItemIndex: Int,
        scrollOffsetRatio: Float,
        isUserScroll: Boolean = false
    ) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = firstVisibleItemIndex.coerceIn(0, state.pageCount - 1)
        val clampedOffset = scrollOffsetRatio.coerceIn(0f, 0.999f)
        _uiState.update { current ->
            val nextPeek = if (
                isUserScroll &&
                current.quickPeekState.isPillVisible &&
                clampedPage != current.quickPeekState.peekPage
            ) {
                current.quickPeekState.onManualPageTurn()
            } else {
                current.quickPeekState
            }
            current.copy(
                currentPage = clampedPage,
                verticalScrollOffset = clampedOffset,
                quickPeekState = nextPeek
            )
        }
        recomputeEstimatedTimeLeft()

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

    fun onScrubStart() {
        _uiState.update { current ->
            current.copy(quickPeekState = current.quickPeekState.onScrubStart(current.currentPage))
        }
    }

    fun onScrubToPage(pageIndex: Int) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = pageIndex.coerceIn(0, state.pageCount - 1)
        _uiState.update { current ->
            current.copy(
                currentPage = clampedPage,
                verticalScrollOffset = 0f,
                quickPeekState = current.quickPeekState.onScrubToPage(
                    currentPageBeforeScrub = current.currentPage,
                    targetPage = clampedPage
                )
            )
        }
        recomputeEstimatedTimeLeft()
        _jumpToPageEvents.tryEmit(ReaderJumpTarget(pageIndex = clampedPage, scrollOffset = 0f))

        if (progressTracker.stage(activeBook.id, clampedPage, 0f)) {
            scheduleDebouncedSave()
        }
    }

    fun onScrubFinished() {
        _uiState.update { current ->
            current.copy(quickPeekState = current.quickPeekState.onScrubFinished())
        }
    }

    fun onSnapBackToAnchor() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val (anchor, clearedPeek) = state.quickPeekState.onSnapBack()
        if (anchor == null) {
            _uiState.update { it.copy(quickPeekState = clearedPeek) }
            return
        }

        val clampedAnchor = anchor.coerceIn(0, state.pageCount - 1)
        _uiState.update {
            it.copy(
                currentPage = clampedAnchor,
                verticalScrollOffset = 0f,
                quickPeekState = clearedPeek
            )
        }
        recomputeEstimatedTimeLeft()
        _jumpToPageEvents.tryEmit(ReaderJumpTarget(pageIndex = clampedAnchor, scrollOffset = 0f))

        if (progressTracker.stage(activeBook.id, clampedAnchor, 0f)) {
            scheduleDebouncedSave()
        }
    }

    fun onSelectTheme(theme: ReaderTheme) {
        val state = _uiState.value
        if (state.isUsingBookOverride) {
            val activeBook = state.book ?: return
            val updatedBook = activeBook.copy(customThemeOverride = theme)
            _uiState.update { current ->
                applyResolvedAppearance(current.copy(book = updatedBook))
            }
            viewModelScope.launch(NonCancellable) {
                bookRepository.updateBookThemeOverride(activeBook.id, theme)
            }
        } else {
            val updatedPrefs = state.preferences.copy(globalTheme = theme)
            _uiState.update { current ->
                applyResolvedAppearance(current.copy(preferences = updatedPrefs))
            }
            viewModelScope.launch(NonCancellable) {
                preferencesDataStore.setGlobalTheme(theme)
            }
        }
    }

    fun onSetKelvinTemperature(kelvin: Int) {
        val state = _uiState.value
        val clamped = kelvin.coerceIn(
            BlueLightMatrixFactory.MIN_KELVIN,
            BlueLightMatrixFactory.MAX_KELVIN
        )
        val useBookOverride = state.isUsingBookOverride && state.book != null
        val pending = PendingKelvinSave(
            bookId = if (useBookOverride) state.book?.id else null,
            kelvin = clamped,
            isBookOverride = useBookOverride,
            disableAutoSunsetWarmth = !useBookOverride && state.preferences.autoSunsetWarmth
        )
        pendingKelvinSave = pending

        _uiState.update { current ->
            applyResolvedAppearance(current)
        }

        kelvinDebounceJob?.cancel()
        kelvinDebounceJob = viewModelScope.launch {
            delay(KELVIN_SAVE_DEBOUNCE_MS)
            val snapshot = pendingKelvinSave
            if (snapshot === pending) {
                runCatching { persistKelvinSave(snapshot) }
                if (pendingKelvinSave === snapshot) {
                    pendingKelvinSave = null
                }
            }
        }
    }

    fun onToggleBookOverride() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        kelvinDebounceJob?.cancel()
        pendingKelvinSave = null

        if (state.isUsingBookOverride) {
            val updatedBook = activeBook.copy(
                customThemeOverride = null,
                customKelvinOverride = null
            )
            _uiState.update { current ->
                applyResolvedAppearance(current.copy(book = updatedBook))
            }
            viewModelScope.launch(NonCancellable) {
                bookRepository.updateBookAppearanceOverride(activeBook.id, null, null)
            }
        } else {
            val snapshotTheme = state.effectiveTheme
            val snapshotKelvin = state.effectiveKelvin.coerceIn(
                BlueLightMatrixFactory.MIN_KELVIN,
                BlueLightMatrixFactory.MAX_KELVIN
            )
            val updatedBook = activeBook.copy(
                customThemeOverride = snapshotTheme,
                customKelvinOverride = snapshotKelvin
            )
            _uiState.update { current ->
                applyResolvedAppearance(current.copy(book = updatedBook))
            }
            viewModelScope.launch(NonCancellable) {
                bookRepository.updateBookAppearanceOverride(
                    bookId = activeBook.id,
                    themeOverride = snapshotTheme,
                    kelvinOverride = snapshotKelvin
                )
            }
        }
    }

    fun onResetBookAppearanceOverride() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        kelvinDebounceJob?.cancel()
        if (pendingKelvinSave?.isBookOverride == true) {
            pendingKelvinSave = null
        }

        val updatedBook = activeBook.copy(
            customThemeOverride = null,
            customKelvinOverride = null
        )
        _uiState.update { current ->
            applyResolvedAppearance(current.copy(book = updatedBook))
        }
        viewModelScope.launch(NonCancellable) {
            bookRepository.updateBookAppearanceOverride(activeBook.id, null, null)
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

    fun onToggleRibbonBookmark() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val page = state.currentPage.coerceIn(0, state.pageCount - 1)
        val offset = if (state.activeReadingMode == ReadingMode.MANHWA) {
            state.verticalScrollOffset
        } else {
            0f
        }
        hapticFeedbackController.triggerRibbonTick(state.preferences.hapticsEnabled)
        viewModelScope.launch {
            bookRepository.toggleRibbonBookmark(
                bookId = activeBook.id,
                pageNumber = page,
                scrollOffset = offset
            )
        }
    }

    fun onTriggerRibbonThresholdHaptic() {
        hapticFeedbackController.triggerRibbonTick(_uiState.value.preferences.hapticsEnabled)
    }

    fun onOpenBookmarksSheet() {
        _uiState.update { it.copy(showBookmarksSheet = true) }
    }

    fun onDismissBookmarksSheet() {
        _uiState.update { it.copy(showBookmarksSheet = false) }
    }

    fun onDeleteBookmark(bookmarkId: String) {
        viewModelScope.launch {
            bookRepository.deleteBookmark(bookmarkId)
        }
    }

    fun onJumpToBookmark(bookmark: Bookmark) {
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.pageCount <= 0) return

        val clampedPage = bookmark.pageNumber.coerceIn(0, state.pageCount - 1)
        val clampedOffset = if (state.activeReadingMode == ReadingMode.MANHWA) {
            bookmark.scrollOffset.coerceIn(0f, 0.999f)
        } else {
            0f
        }

        _uiState.update {
            it.copy(
                currentPage = clampedPage,
                verticalScrollOffset = clampedOffset,
                quickPeekState = it.quickPeekState.clear(),
                showBookmarksSheet = false,
                isHudVisible = false
            )
        }
        recomputeEstimatedTimeLeft()
        _jumpToPageEvents.tryEmit(
            ReaderJumpTarget(
                pageIndex = clampedPage,
                scrollOffset = clampedOffset
            )
        )
        if (progressTracker.stage(activeBook.id, clampedPage, clampedOffset)) {
            scheduleDebouncedSave()
        }
    }

    fun onToggleSanctuary() {
        val state = _uiState.value
        if (state.preferences.autoDndSanctuary) {
            pendingDndEnableAfterSettings = false
            dndSanctuaryManager.exitAndRestore(sessionId)
            _uiState.update {
                it.copy(
                    preferences = it.preferences.copy(autoDndSanctuary = false),
                    isSanctuaryActive = false,
                    showDndPermissionDialog = false
                )
            }
            viewModelScope.launch {
                preferencesDataStore.setAutoDndSanctuary(false)
            }
        } else if (dndSanctuaryManager.isPolicyAccessGranted()) {
            pendingDndEnableAfterSettings = false
            val result = if (isLifecycleResumed) {
                dndSanctuaryManager.enterSanctuary(autoDndEnabled = true, sessionId = sessionId)
            } else {
                SanctuaryEntryResult.DISABLED
            }
            _uiState.update {
                it.copy(
                    preferences = it.preferences.copy(autoDndSanctuary = true),
                    isSanctuaryActive = result == SanctuaryEntryResult.ACTIVE,
                    showDndPermissionDialog = false
                )
            }
            viewModelScope.launch {
                preferencesDataStore.setAutoDndSanctuary(true)
            }
        } else {
            pendingDndEnableAfterSettings = true
            _uiState.update { it.copy(showDndPermissionDialog = true) }
        }
    }

    fun onOpenDndPermissionSettings() {
        _uiState.update { it.copy(showDndPermissionDialog = false) }
    }

    fun onDismissDndPermissionDialog() {
        pendingDndEnableAfterSettings = false
        _uiState.update { it.copy(showDndPermissionDialog = false) }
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

    fun onCycleOrientationLock() {
        val nextLock = when (_uiState.value.preferences.orientationLock) {
            OrientationLock.SYSTEM -> OrientationLock.PORTRAIT
            OrientationLock.PORTRAIT -> OrientationLock.LANDSCAPE
            OrientationLock.LANDSCAPE -> OrientationLock.SYSTEM
        }
        _uiState.update {
            it.copy(preferences = it.preferences.copy(orientationLock = nextLock))
        }
        viewModelScope.launch {
            preferencesDataStore.setOrientationLock(nextLock)
        }
    }

    fun onTogglePageTurnStyle() {
        val nextStyle = when (_uiState.value.preferences.pageTurnStyle) {
            PageTurnStyle.CURL -> PageTurnStyle.SLIDE
            PageTurnStyle.SLIDE -> PageTurnStyle.CURL
        }
        _uiState.update {
            it.copy(preferences = it.preferences.copy(pageTurnStyle = nextStyle))
        }
        viewModelScope.launch {
            preferencesDataStore.setPageTurnStyle(nextStyle)
        }
    }

    fun onViewportMeasured(widthPx: Int, heightPx: Int, density: Float) {
        if (widthPx <= 0 || heightPx <= 0) return
        val prefs = _uiState.value.preferences
        val updatedSpec = epubLayoutSpec.copy(
            viewportWidthPx = widthPx.coerceIn(480, 2160),
            viewportHeightPx = heightPx.coerceIn(640, 3840),
            density = density.coerceIn(1f, 5f),
            fontSizeSp = prefs.epubFontSizeSp,
            lineSpacingMultiplier = prefs.epubLineSpacingMultiplier
        )
        if (updatedSpec.layoutSignature != epubLayoutSpec.layoutSignature) {
            epubLayoutSpec = updatedSpec
            refreshDynamicEngineLayout()
        }
    }

    fun onToggleSplitMangaSpreads() {
        val next = !_uiState.value.preferences.splitMangaSpreads
        _uiState.update {
            it.copy(preferences = it.preferences.copy(splitMangaSpreads = next))
        }
        viewModelScope.launch {
            preferencesDataStore.setSplitMangaSpreads(next)
        }
        refreshDynamicEngineLayout()
    }

    fun onAdjustEpubFontSize(fontSizeSp: Float) {
        val clamped = fontSizeSp.coerceIn(
            EpubLayoutSpec.MIN_FONT_SIZE_SP,
            EpubLayoutSpec.MAX_FONT_SIZE_SP
        )
        _uiState.update {
            it.copy(preferences = it.preferences.copy(epubFontSizeSp = clamped))
        }
        viewModelScope.launch {
            preferencesDataStore.setEpubFontSizeSp(clamped)
        }
        refreshDynamicEngineLayout()
    }

    fun onCycleEpubLineSpacing() {
        val current = _uiState.value.preferences.epubLineSpacingMultiplier
        val next = when {
            current < 1.35f -> 1.45f
            current < 1.60f -> 1.75f
            else -> 1.25f
        }
        _uiState.update {
            it.copy(preferences = it.preferences.copy(epubLineSpacingMultiplier = next))
        }
        viewModelScope.launch {
            preferencesDataStore.setEpubLineSpacingMultiplier(next)
        }
        refreshDynamicEngineLayout()
    }

    fun onCycleMode() {
        val activeBook = _uiState.value.book
        if (activeBook?.fileFormat == FileFormat.EPUB) return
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
        recomputeEstimatedTimeLeft()

        viewModelScope.launch(NonCancellable) {
            progressTracker.stage(activeBook.id, state.currentPage, nextOffset)
            progressTracker.flushIfDirty()
            bookRepository.updateReadingMode(activeBook.id, newMode)
        }
        refreshDynamicEngineLayout()
    }

    private fun refreshDynamicEngineLayout() {
        val session = activeEngineSession ?: return
        val state = _uiState.value
        val activeBook = state.book ?: return
        if (state.isLoading || state.errorMessage != null) return

        layoutRefreshJob?.cancel()
        layoutRefreshJob = viewModelScope.launch {
            val prefs = _uiState.value.preferences
            val currentPage = _uiState.value.currentPage

            session.epubEngine?.let { epubEngine ->
                val newSpec = epubLayoutSpec.copy(
                    fontSizeSp = prefs.epubFontSizeSp,
                    lineSpacingMultiplier = prefs.epubLineSpacingMultiplier
                )
                epubLayoutSpec = newSpec
                val remapped = epubEngine.updateLayoutAndRemapPage(newSpec, currentPage) ?: return@launch
                val (newCount, mappedPage) = remapped
                aspectRatioCache.clear()
                _uiState.update {
                    it.copy(
                        pageCount = newCount,
                        currentPage = mappedPage,
                        verticalScrollOffset = 0f,
                        quickPeekState = it.quickPeekState.clear(),
                        engineContentRevision = it.engineContentRevision + 1
                    )
                }
                recomputeEstimatedTimeLeft()
                _jumpToPageEvents.tryEmit(ReaderJumpTarget(pageIndex = mappedPage, scrollOffset = 0f))
                bookRepository.updateTotalPages(activeBook.id, newCount)
                if (progressTracker.stage(activeBook.id, mappedPage, 0f)) {
                    scheduleDebouncedSave()
                }
                return@launch
            }

            session.spreadEngine?.let { spreadEngine ->
                val shouldSplit = activeBook.readingMode == ReadingMode.MANGA && prefs.splitMangaSpreads
                val remapped = spreadEngine.setSplitEnabled(shouldSplit, currentPage) ?: return@launch
                val (newCount, mappedPage) = remapped
                aspectRatioCache.clear()
                val nextOffset = if (activeBook.readingMode == ReadingMode.MANHWA) {
                    _uiState.value.verticalScrollOffset
                } else {
                    0f
                }
                _uiState.update {
                    it.copy(
                        pageCount = newCount,
                        currentPage = mappedPage,
                        verticalScrollOffset = nextOffset,
                        quickPeekState = it.quickPeekState.clear(),
                        engineContentRevision = it.engineContentRevision + 1
                    )
                }
                recomputeEstimatedTimeLeft()
                _jumpToPageEvents.tryEmit(ReaderJumpTarget(pageIndex = mappedPage, scrollOffset = nextOffset))
                bookRepository.updateTotalPages(activeBook.id, newCount)
                if (progressTracker.stage(activeBook.id, mappedPage, nextOffset)) {
                    scheduleDebouncedSave()
                }
            }
        }
    }

    fun onRelinkPdf(newUri: Uri) {
        val activeBook = _uiState.value.book ?: return
        viewModelScope.launch {
            // Reset openedUriString so observing or reloading opens the newly linked URI
            openedUriString = newUri.toString()
            bookRepository.relinkBookUri(activeBook.id, newUri)
            val updatedBook = activeBook.copy(uriString = newUri.toString())
            _uiState.update { it.copy(book = updatedBook) }
            openDocument(updatedBook)
        }
    }

    fun onRemoveBrokenBook() {
        val activeBook = _uiState.value.book ?: run {
            _effects.tryEmit(ReaderEffect.NavigateBack)
            return
        }
        viewModelScope.launch(NonCancellable) {
            bookRepository.deleteBook(activeBook.id)
            _effects.emit(ReaderEffect.NavigateBack)
        }
    }

    fun onRetry() {
        val activeBook = _uiState.value.book ?: return
        openedUriString = activeBook.uriString
        openDocument(activeBook)
    }

    fun onReaderResumed() {
        isLifecycleResumed = true
        startLocalClockTicker()
        val state = _uiState.value
        val activeBook = state.book
        if (activeBook != null && !state.isLoading && state.errorMessage == null && state.pageCount > 0) {
            sessionTracker.startOrResume(activeBook.id, state.currentPage)
        }

        if (pendingDndEnableAfterSettings) {
            pendingDndEnableAfterSettings = false
            if (dndSanctuaryManager.isPolicyAccessGranted()) {
                _uiState.update {
                    it.copy(preferences = it.preferences.copy(autoDndSanctuary = true))
                }
                viewModelScope.launch {
                    preferencesDataStore.setAutoDndSanctuary(true)
                }
                syncSanctuaryForCurrentState(autoDndEnabled = true)
                return
            }
        }
        syncSanctuaryForCurrentState(autoDndEnabled = _uiState.value.preferences.autoDndSanctuary)
    }

    fun onReaderPaused() {
        isLifecycleResumed = false
        stopLocalClockTicker()
        dndSanctuaryManager.exitAndRestore(sessionId)
        _uiState.update { it.copy(isSanctuaryActive = false) }
        flushProgressAndSession()
    }

    fun onReaderDisposed() {
        isLifecycleResumed = false
        stopLocalClockTicker()
        dndSanctuaryManager.exitAndRestore(sessionId)
        _uiState.update { it.copy(isSanctuaryActive = false) }
        flushProgressAndSession()
    }

    private fun syncSanctuaryForCurrentState(autoDndEnabled: Boolean) {
        val state = _uiState.value
        if (!autoDndEnabled || state.errorMessage != null) {
            dndSanctuaryManager.exitAndRestore(sessionId)
            _uiState.update { it.copy(isSanctuaryActive = false) }
            return
        }
        val result = dndSanctuaryManager.enterSanctuary(autoDndEnabled = true, sessionId = sessionId)
        _uiState.update {
            it.copy(isSanctuaryActive = result == SanctuaryEntryResult.ACTIVE)
        }
    }

    fun flushProgressImmediately() {
        flushProgressAndSession()
    }

    private fun startLocalClockTicker() {
        clockTickerJob?.cancel()
        localTimeFlow.value = LocalTime.now()
        clockTickerJob = viewModelScope.launch {
            while (true) {
                delay(LOCAL_CLOCK_TICK_MS)
                localTimeFlow.value = LocalTime.now()
            }
        }
    }

    private fun stopLocalClockTicker() {
        clockTickerJob?.cancel()
        clockTickerJob = null
    }

    private fun applyResolvedAppearance(
        state: ReaderUiState,
        now: LocalTime = localTimeFlow.value
    ): ReaderUiState {
        val pending = pendingKelvinSave
        val effectiveBook = if (
            pending != null &&
            pending.isBookOverride &&
            state.book != null &&
            state.book.id == pending.bookId
        ) {
            state.book.copy(customKelvinOverride = pending.kelvin)
        } else {
            state.book
        }
        val effectivePrefs = if (pending != null && !pending.isBookOverride) {
            state.preferences.copy(
                kelvinTemperature = pending.kelvin,
                autoSunsetWarmth = if (pending.disableAutoSunsetWarmth) {
                    false
                } else {
                    state.preferences.autoSunsetWarmth
                }
            )
        } else {
            state.preferences
        }
        val resolved = resolveReaderAppearanceUseCase(
            book = effectiveBook,
            preferences = effectivePrefs,
            now = now
        )
        return state.copy(
            book = effectiveBook,
            preferences = effectivePrefs,
            effectiveTheme = resolved.theme,
            effectiveKelvin = resolved.kelvin,
            isUsingBookOverride = resolved.isUsingBookOverride,
            isSunsetScheduleActive = resolved.isSunsetScheduleActive
        )
    }

    private suspend fun persistKelvinSave(pending: PendingKelvinSave) {
        if (pending.isBookOverride) {
            val targetBookId = pending.bookId ?: return
            bookRepository.updateBookKelvinOverride(targetBookId, pending.kelvin)
        } else if (pending.disableAutoSunsetWarmth) {
            preferencesDataStore.updatePreferences { prefs ->
                prefs.copy(
                    kelvinTemperature = pending.kelvin,
                    autoSunsetWarmth = false
                )
            }
        } else {
            preferencesDataStore.setKelvinTemperature(pending.kelvin)
        }
    }

    private fun flushProgressAndSession() {
        debounceSaveJob?.cancel()
        kelvinDebounceJob?.cancel()
        val pendingKelvin = pendingKelvinSave
        val currentPage = _uiState.value.currentPage
        val completedSession = sessionTracker.pauseAndCollect(currentPage)
        viewModelScope.launch(NonCancellable) {
            runCatching { progressTracker.flushIfDirty() }
            if (pendingKelvin != null) {
                runCatching { persistKelvinSave(pendingKelvin) }
                if (pendingKelvinSave === pendingKelvin) {
                    pendingKelvinSave = null
                }
            }
            if (completedSession != null) {
                runCatching {
                    bookRepository.recordReadingSession(
                        bookId = completedSession.bookId,
                        startPage = completedSession.startPage,
                        endPage = completedSession.endPage,
                        durationSeconds = completedSession.durationSeconds,
                        startedAt = completedSession.startedAt
                    )
                }
            }
        }
    }

    private fun recomputeEstimatedTimeLeft() {
        val state = _uiState.value
        val activeBook = state.book ?: return
        val totalPages = if (state.pageCount > 0) state.pageCount else activeBook.totalPages
        if (totalPages <= 0) return

        val snapshotBook = activeBook.copy(
            totalPages = totalPages,
            currentPage = state.currentPage
        )
        val eta = estimateTimeLeftUseCase.formatTimeLeft(
            book = snapshotBook,
            bookSessions = cachedBookSessions,
            modeSessions = cachedModeSessions
        )
        _uiState.update { it.copy(estimatedTimeLeft = eta) }
    }

    private fun scheduleDebouncedSave() {
        debounceSaveJob?.cancel()
        debounceSaveJob = viewModelScope.launch {
            delay(PROGRESS_SAVE_DEBOUNCE_MS)
            runCatching { progressTracker.flushIfDirty() }
        }
    }

    override fun onCleared() {
        openJob?.cancel()
        layoutRefreshJob?.cancel()
        debounceSaveJob?.cancel()
        kelvinDebounceJob?.cancel()
        stopLocalClockTicker()
        dndSanctuaryManager.exitAndRestore(sessionId)
        sessionCoordinator.releaseIfOwner(sessionId)
        val sessionToClose = activeEngineSession
        activeEngineSession = null
        val pendingKelvin = pendingKelvinSave
        pendingKelvinSave = null
        val completedSession = sessionTracker.pauseAndCollect(_uiState.value.currentPage)
        CoroutineScope(SupervisorJob() + Dispatchers.IO + NonCancellable).launch {
            runCatching { progressTracker.flushIfDirty() }
            if (pendingKelvin != null) {
                runCatching { persistKelvinSave(pendingKelvin) }
            }
            if (completedSession != null) {
                runCatching {
                    bookRepository.recordReadingSession(
                        bookId = completedSession.bookId,
                        startPage = completedSession.startPage,
                        endPage = completedSession.endPage,
                        durationSeconds = completedSession.durationSeconds,
                        startedAt = completedSession.startedAt
                    )
                }
            }
            runCatching { sessionToClose?.engine?.close() }
        }
        super.onCleared()
    }

    private companion object {
        const val PROGRESS_SAVE_DEBOUNCE_MS = 400L
        const val KELVIN_SAVE_DEBOUNCE_MS = 150L
        const val LOCAL_CLOCK_TICK_MS = 30_000L
        const val SCRUBBER_THUMBNAIL_WIDTH_PX = 120
    }
}
