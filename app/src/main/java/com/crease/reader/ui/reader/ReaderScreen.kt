package com.crease.reader.ui.reader

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crease.reader.data.local.storage.FileFormatDetector
import com.crease.reader.domain.engine.PdfOpenErrorKind
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import com.crease.reader.ui.reader.modes.CurlPagedBookCanvas
import com.crease.reader.ui.reader.modes.PagedBookCanvas
import com.crease.reader.ui.reader.modes.VerticalManhwaList
import com.crease.reader.ui.reader.overlays.BookmarksSheet
import com.crease.reader.ui.reader.overlays.DndPolicyPermissionDialog
import com.crease.reader.ui.reader.overlays.QuickPeekSnapBackPill
import com.crease.reader.ui.reader.overlays.ReaderBottomControlSheet
import com.crease.reader.ui.reader.overlays.ReaderProgressHairline
import com.crease.reader.ui.reader.overlays.ReaderTopHudBar
import com.crease.reader.ui.reader.overlays.RibbonBookmarkOverlay
import com.crease.reader.ui.reader.overlays.ribbonPullDownGesture
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import com.crease.reader.ui.theme.tactileOffsetShadow

/**
 * Full-screen immersive Reader host routing across Book (LTR), Manga (RTL), and
 * Manhwa (Vertical Scroll) with live ColorMatrix eye-comfort presets, paper foley,
 * micro-haptics, minimal HUD overlays, session logging, orientation lock, and
 * broken-URI Relink PDF recovery.
 */
@Composable
fun ReaderScreen(
    bookId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenGuide: () -> Unit = {},
    viewModel: ReaderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = view.context as? Activity
    val window = activity?.window
    val isSystemDark = isSystemInDarkTheme()
    val latestIsSystemDark by rememberUpdatedState(isSystemDark)
    val latestIsHudVisible by rememberUpdatedState(uiState.isHudVisible)
    val latestHasError by rememberUpdatedState(uiState.errorMessage != null)
    val sessionId = viewModel.sessionId

    val relinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onRelinkPdf(uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ReaderEffect.NavigateBack -> onNavigateBack()
            }
        }
    }

    val activeTheme = uiState.effectiveTheme
    val activeKelvin = uiState.effectiveKelvin
    val colorFilter = remember(activeTheme, activeKelvin) {
        BlueLightMatrixFactory.createColorFilter(activeTheme, activeKelvin)
    }
    val canvasBg = remember(activeTheme, activeKelvin) {
        BlueLightMatrixFactory.canvasBackgroundColor(activeTheme, activeKelvin)
    }

    // Acquire session ownership first so releaseIfOwner runs last (reverse DisposableEffect order)
    DisposableEffect(viewModel.sessionCoordinator, sessionId) {
        viewModel.sessionCoordinator.acquire(sessionId)
        onDispose {
            viewModel.sessionCoordinator.releaseIfOwner(sessionId)
        }
    }

    // Register hardware volume-rocker interception while ReaderScreen is active
    DisposableEffect(viewModel.volumeKeyController, sessionId) {
        viewModel.volumeKeyController.setReaderActive(true, sessionId)
        onDispose {
            viewModel.volumeKeyController.setReaderActive(false, sessionId)
        }
    }

    LaunchedEffect(uiState.preferences.volumeKeyNavigation) {
        viewModel.volumeKeyController.setVolumeNavigationEnabled(
            uiState.preferences.volumeKeyNavigation
        )
    }

    // Track active reading session clock, flush progress, and restore/hide system bars on lifecycle transitions
    DisposableEffect(lifecycleOwner, viewModel, window, view, sessionId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onReaderResumed()
                    if (window != null && viewModel.sessionCoordinator.isOwner(sessionId)) {
                        val controller = WindowCompat.getInsetsController(window, view)
                        if (latestIsHudVisible || latestHasError) {
                            controller.show(WindowInsetsCompat.Type.systemBars())
                        } else {
                            controller.hide(WindowInsetsCompat.Type.systemBars())
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onReaderPaused()
                    if (window != null && viewModel.sessionCoordinator.isOwner(sessionId)) {
                        WindowCompat.getInsetsController(window, view)
                            .show(WindowInsetsCompat.Type.systemBars())
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onReaderResumed()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onReaderDisposed()
        }
    }

    // Orientation lock preference applied while ReaderScreen is active, restored on exit
    DisposableEffect(activity, uiState.preferences.orientationLock, sessionId) {
        if (activity != null) {
            activity.requestedOrientation = when (uiState.preferences.orientationLock) {
                OrientationLock.SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                OrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                OrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
        }
        onDispose {
            if (viewModel.sessionCoordinator.isOwner(sessionId)) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Keep screen on preference
    DisposableEffect(window, uiState.preferences.keepScreenOn, sessionId) {
        if (window != null) {
            if (uiState.preferences.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            if (viewModel.sessionCoordinator.isOwner(sessionId)) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // Immersive full-screen system bars synced to isHudVisible
    LaunchedEffect(window, view, uiState.isHudVisible, uiState.errorMessage) {
        if (window == null) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (uiState.isHudVisible || uiState.errorMessage != null) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Sync system bar icon light/dark appearance with active reading theme
    LaunchedEffect(window, view, activeTheme, uiState.errorMessage) {
        if (window == null) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        val useDarkIcons = if (uiState.errorMessage != null) {
            !latestIsSystemDark
        } else {
            activeTheme != ReaderTheme.OLED_CHARCOAL
        }
        controller.isAppearanceLightStatusBars = useDarkIcons
        controller.isAppearanceLightNavigationBars = useDarkIcons
    }

    // Restore system bars and default theme icon appearance on exit
    DisposableEffect(window, view, sessionId) {
        onDispose {
            if (window != null && viewModel.sessionCoordinator.isOwner(sessionId)) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val defaultDarkIcons = !latestIsSystemDark
                controller.isAppearanceLightStatusBars = defaultDarkIcons
                controller.isAppearanceLightNavigationBars = defaultDarkIcons
            }
        }
    }

    val density = LocalDensity.current
    val ribbonPlaceThresholdPx = with(density) { 56.dp.toPx() }
    val ribbonRemoveThresholdPx = with(density) { 36.dp.toPx() }
    var readerViewportSize by remember { mutableStateOf(IntSize.Zero) }
    var isCanvasZoomed by remember { mutableStateOf(false) }
    var ribbonDragExtensionFraction by remember { mutableStateOf<Float?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .onSizeChanged { size ->
                readerViewportSize = size
                viewModel.onViewportMeasured(size.width, size.height, density.density)
            }
            .ribbonPullDownGesture(
                enabled = !isCanvasZoomed &&
                    !uiState.isHudVisible &&
                    uiState.errorMessage == null &&
                    !uiState.isLoading &&
                    uiState.pageCount > 0,
                isRibbonOnCurrentPage = uiState.isCurrentPageRibbon,
                viewportSizeProvider = { readerViewportSize },
                placeThresholdPx = ribbonPlaceThresholdPx,
                removeThresholdPx = ribbonRemoveThresholdPx,
                onPullFractionChanged = { ribbonDragExtensionFraction = it },
                onThresholdCrossed = viewModel::onTriggerRibbonThresholdHaptic,
                onToggleRibbon = viewModel::onToggleRibbonBookmark
            )
    ) {
        when {
            uiState.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.errorKind == PdfOpenErrorKind.BROKEN_OR_MISSING_URI && uiState.book != null) {
                        BrokenUriRecoveryDialogCard(
                            bookTitle = uiState.book!!.title,
                            fileFormat = uiState.book!!.fileFormat,
                            onRelinkDocument = { relinkLauncher.launch(FileFormatDetector.DOCUMENT_PICKER_MIME_TYPES) },
                            onRemoveFromShelf = viewModel::onRemoveBrokenBook,
                            onNavigateBack = onNavigateBack
                        )
                    } else {
                        ReaderErrorCard(
                            bookId = bookId,
                            errorKind = uiState.errorKind,
                            message = uiState.errorMessage.orEmpty(),
                            canRetry = uiState.book != null &&
                                uiState.errorKind != PdfOpenErrorKind.PASSWORD_PROTECTED,
                            onRetry = viewModel::onRetry,
                            onNavigateBack = onNavigateBack
                        )
                    }
                }
            }

            uiState.isLoading || uiState.book == null || uiState.pageCount <= 0 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = "Opening document…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            else -> {
                val activeBook = uiState.book!!
                val activeMode = activeBook.readingMode

                when (activeMode) {
                    ReadingMode.BOOK,
                    ReadingMode.MANGA -> {
                        key(activeBook.id, activeMode) {
                            if (uiState.preferences.pageTurnStyle == PageTurnStyle.CURL) {
                                CurlPagedBookCanvas(
                                    pageCount = uiState.pageCount,
                                    initialPage = uiState.currentPage,
                                    readingMode = activeMode,
                                    activeTheme = activeTheme,
                                    paperGrainOpacity = uiState.preferences.paperGrainOpacity,
                                    autoCropEnabled = uiState.autoCropEnabled,
                                    oneHandedRightTapNext = uiState.preferences.oneHandedRightTapNext,
                                    colorFilter = colorFilter,
                                    canvasBackgroundColor = canvasBg,
                                    volumeKeyEvents = viewModel.volumeKeyController.events,
                                    jumpToPageEvents = viewModel.jumpToPageEvents,
                                    onRenderPage = { pageIndex, targetWidthPx, prefetchNeighbors ->
                                        viewModel.renderPage(
                                            pageIndex = pageIndex,
                                            targetWidthPx = targetWidthPx,
                                            bitmapConfig = Bitmap.Config.ARGB_8888,
                                            applyAutoCrop = uiState.autoCropEnabled,
                                            prefetchNeighbors = prefetchNeighbors
                                        )
                                    },
                                    onPageSettled = { settledPage, widthPx, triggerTactile, normalizedVelocity ->
                                        viewModel.onPageSettled(
                                            pageIndex = settledPage,
                                            prefetchWidthPx = widthPx,
                                            bitmapConfig = Bitmap.Config.ARGB_8888,
                                            triggerTactile = triggerTactile,
                                            normalizedVelocity = normalizedVelocity,
                                            triggerSound = false
                                        )
                                    },
                                    onToggleHud = viewModel::onToggleHud,
                                    activeKelvin = activeKelvin,
                                    contentRevision = uiState.engineContentRevision,
                                    onZoomChanged = { isCanvasZoomed = it },
                                    onPageTurnStarted = viewModel::onPageTurnStarted
                                )
                            } else {
                                PagedBookCanvas(
                                    pageCount = uiState.pageCount,
                                    initialPage = uiState.currentPage,
                                    readingMode = activeMode,
                                    autoCropEnabled = uiState.autoCropEnabled,
                                    oneHandedRightTapNext = uiState.preferences.oneHandedRightTapNext,
                                    colorFilter = colorFilter,
                                    canvasBackgroundColor = canvasBg,
                                    volumeKeyEvents = viewModel.volumeKeyController.events,
                                    jumpToPageEvents = viewModel.jumpToPageEvents,
                                    onRenderPage = { pageIndex, targetWidthPx ->
                                        viewModel.renderPage(
                                            pageIndex = pageIndex,
                                            targetWidthPx = targetWidthPx,
                                            bitmapConfig = Bitmap.Config.ARGB_8888,
                                            applyAutoCrop = uiState.autoCropEnabled
                                        )
                                    },
                                    onPageSettled = { settledPage, widthPx, triggerTactile, normalizedVelocity ->
                                        viewModel.onPageSettled(
                                            pageIndex = settledPage,
                                            prefetchWidthPx = widthPx,
                                            bitmapConfig = Bitmap.Config.ARGB_8888,
                                            triggerTactile = triggerTactile,
                                            normalizedVelocity = normalizedVelocity,
                                            triggerSound = false
                                        )
                                    },
                                    onToggleHud = viewModel::onToggleHud,
                                    activeTheme = activeTheme,
                                    paperGrainOpacity = uiState.preferences.paperGrainOpacity,
                                    contentRevision = uiState.engineContentRevision,
                                    onZoomChanged = { isCanvasZoomed = it },
                                    onPageTurnStarted = viewModel::onPageTurnStarted
                                )
                            }
                        }
                    }

                    ReadingMode.MANHWA -> {
                        key(activeBook.id, ReadingMode.MANHWA) {
                            VerticalManhwaList(
                                pageCount = uiState.pageCount,
                                initialPage = uiState.currentPage,
                                initialVerticalScrollOffset = uiState.verticalScrollOffset,
                                initialPageAspectRatio = uiState.initialManhwaPageAspectRatio,
                                autoCropEnabled = uiState.autoCropEnabled,
                                colorFilter = colorFilter,
                                canvasBackgroundColor = canvasBg,
                                volumeKeyEvents = viewModel.volumeKeyController.events,
                                jumpToPageEvents = viewModel.jumpToPageEvents,
                                getCachedAspectRatio = viewModel::getCachedAspectRatio,
                                onLoadAspectRatio = viewModel::getPageAspectRatio,
                                onRenderManhwaPage = { pageIndex, targetWidthPx ->
                                    viewModel.renderPage(
                                        pageIndex = pageIndex,
                                        targetWidthPx = targetWidthPx,
                                        bitmapConfig = Bitmap.Config.RGB_565,
                                        applyAutoCrop = uiState.autoCropEnabled
                                    )
                                },
                                onScrollPositionChanged = viewModel::onManhwaScrollChanged,
                                onToggleHud = viewModel::onToggleHud,
                                contentRevision = uiState.engineContentRevision,
                                onZoomChanged = { isCanvasZoomed = it }
                            )
                        }
                    }
                }
            }
        }

        // Always-visible 2px Bottom Progress Hairline
        if (uiState.preferences.showBottomProgressLine &&
            uiState.pageCount > 0 &&
            uiState.errorMessage == null
        ) {
            ReaderProgressHairline(
                progressFraction = uiState.progressFraction,
                activeTheme = activeTheme,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Transparent outside-tap scrim behind HUD overlays
        if (uiState.isHudVisible && uiState.errorMessage == null) {
            val scrimInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClick = viewModel::onHideHud
                    )
            )
        }

        // Minimal HUD, Ribbon Bookmark, and Quick-Peek overlays kept in standard LTR regardless of Manga RTL reading mode
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (uiState.errorMessage == null && !uiState.isLoading && uiState.pageCount > 0) {
                RibbonBookmarkOverlay(
                    isRibbonOnCurrentPage = uiState.isCurrentPageRibbon,
                    isHudVisible = uiState.isHudVisible,
                    dragExtensionFraction = ribbonDragExtensionFraction,
                    onTapRibbon = viewModel::onToggleRibbonBookmark
                )
            }

            AnimatedVisibility(
                visible = uiState.isHudVisible && uiState.errorMessage == null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                ReaderTopHudBar(
                    title = uiState.book?.title ?: "Reader",
                    isBookmarked = uiState.isCurrentPageBookmarked,
                    onNavigateBack = {
                        viewModel.flushProgressImmediately()
                        onNavigateBack()
                    },
                    onToggleBookmark = viewModel::onToggleBookmark,
                    activeTheme = activeTheme,
                    isRibbonOnCurrentPage = uiState.isCurrentPageRibbon,
                    isSanctuaryEnabled = uiState.preferences.autoDndSanctuary,
                    isSanctuaryActive = uiState.isSanctuaryActive,
                    onToggleSanctuary = viewModel::onToggleSanctuary,
                    onOpenBookmarksSheet = viewModel::onOpenBookmarksSheet,
                    onOpenGuide = {
                        viewModel.flushProgressImmediately()
                        onOpenGuide()
                    }
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = uiState.isQuickPeekVisible &&
                        uiState.errorMessage == null &&
                        uiState.book != null &&
                        uiState.pageCount > 0,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    val anchorPage = uiState.quickPeekAnchorPage ?: 0
                    QuickPeekSnapBackPill(
                        anchorPage = anchorPage,
                        onSnapBack = viewModel::onSnapBackToAnchor,
                        modifier = Modifier.then(
                            if (!uiState.isHudVisible) {
                                Modifier
                                    .navigationBarsPadding()
                                    .padding(bottom = 20.dp)
                            } else {
                                Modifier.padding(bottom = 2.dp)
                            }
                        )
                    )
                }

                AnimatedVisibility(
                    visible = uiState.isHudVisible && uiState.errorMessage == null && uiState.book != null,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it }
                ) {
                    ReaderBottomControlSheet(
                        currentPage = uiState.currentPage,
                        pageCount = uiState.pageCount,
                        activeTheme = activeTheme,
                        autoCropEnabled = uiState.autoCropEnabled,
                        pageTurnSoundEnabled = uiState.preferences.pageTurnSoundEnabled,
                        hapticsEnabled = uiState.preferences.hapticsEnabled,
                        activeMode = uiState.activeReadingMode,
                        onScrubToPage = viewModel::onScrubToPage,
                        onSelectTheme = viewModel::onSelectTheme,
                        onToggleAutoCrop = viewModel::onToggleAutoCrop,
                        onToggleSound = viewModel::onToggleSound,
                        onToggleHaptics = viewModel::onToggleHaptics,
                        onCycleMode = viewModel::onCycleMode,
                        estimatedTimeLeft = uiState.estimatedTimeLeft,
                        orientationLock = uiState.preferences.orientationLock,
                        pageTurnStyle = uiState.preferences.pageTurnStyle,
                        onCycleOrientationLock = viewModel::onCycleOrientationLock,
                        onTogglePageTurnStyle = viewModel::onTogglePageTurnStyle,
                        activeKelvin = activeKelvin,
                        isUsingBookOverride = uiState.isUsingBookOverride,
                        isSunsetScheduleActive = uiState.isSunsetScheduleActive,
                        onSetKelvinTemperature = viewModel::onSetKelvinTemperature,
                        onToggleBookOverride = viewModel::onToggleBookOverride,
                        onResetBookAppearanceOverride = viewModel::onResetBookAppearanceOverride,
                        bookmarkCount = uiState.bookmarks.size,
                        onOpenBookmarksSheet = viewModel::onOpenBookmarksSheet,
                        onScrubStart = viewModel::onScrubStart,
                        onScrubFinished = viewModel::onScrubFinished,
                        activeFileFormat = uiState.book?.fileFormat ?: FileFormat.PDF,
                        splitMangaSpreads = uiState.preferences.splitMangaSpreads,
                        onToggleSplitMangaSpreads = viewModel::onToggleSplitMangaSpreads,
                        epubFontSizeSp = uiState.preferences.epubFontSizeSp,
                        epubLineSpacingMultiplier = uiState.preferences.epubLineSpacingMultiplier,
                        onAdjustEpubFontSize = viewModel::onAdjustEpubFontSize,
                        onCycleEpubLineSpacing = viewModel::onCycleEpubLineSpacing,
                        onLoadScrubberThumbnail = viewModel::renderScrubberThumbnail
                    )
                }
            }
        }
    }

    if (uiState.showBookmarksSheet && uiState.book != null) {
        BookmarksSheet(
            bookmarks = uiState.bookmarks,
            currentPage = uiState.currentPage,
            pageCount = uiState.pageCount,
            isCurrentPageBookmarked = uiState.isCurrentPageBookmarked,
            isCurrentPageRibbon = uiState.isCurrentPageRibbon,
            onDismiss = viewModel::onDismissBookmarksSheet,
            onJumpToBookmark = viewModel::onJumpToBookmark,
            onDeleteBookmark = viewModel::onDeleteBookmark,
            onToggleCurrentPageBookmark = viewModel::onToggleBookmark,
            onToggleCurrentPageRibbon = viewModel::onToggleRibbonBookmark
        )
    }

    if (uiState.showDndPermissionDialog) {
        DndPolicyPermissionDialog(
            onOpenSystemSettings = {
                viewModel.onOpenDndPermissionSettings()
                runCatching {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    view.context.startActivity(intent)
                }
            },
            onDismiss = viewModel::onDismissDndPermissionDialog
        )
    }
}

/**
 * Playful Stitch-styled Broken-URI recovery card ("Relink PDF" / "Remove from Shelf").
 */
@Composable
private fun BrokenUriRecoveryDialogCard(
    bookTitle: String,
    fileFormat: FileFormat,
    onRelinkDocument: () -> Unit,
    onRemoveFromShelf: () -> Unit,
    onNavigateBack: () -> Unit
) {
    TactileSurface(
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(24.dp),
        cornerRadius = 24.dp,
        shadowOffset = 4.dp,
        borderWidth = 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = CreaseTheme.colors.bookFormat.container,
                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(56.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LinkOff,
                        contentDescription = null,
                        tint = CreaseTheme.colors.tactileInk,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Text(
                text = "File Moved or Unlinked",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Crease couldn't open \"$bookTitle\". If you moved or renamed the ${fileFormat.name} file, relink it to keep your exact page, bookmarks, and reading stats.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onRelinkDocument,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .tactileOffsetShadow(
                        shadowColor = CreaseTheme.colors.tactileInk,
                        cornerRadius = 28.dp,
                        offset = 3.dp
                    )
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Relink ${fileFormat.name}",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CreaseTheme.colors.paperElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Back to Shelf")
                }

                OutlinedButton(
                    onClick = onRemoveFromShelf,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Remove")
                }
            }
        }
    }
}

@Composable
private fun ReaderErrorCard(
    bookId: String,
    errorKind: PdfOpenErrorKind?,
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val isPassword = errorKind == PdfOpenErrorKind.PASSWORD_PROTECTED
    TactileSurface(
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(24.dp),
        cornerRadius = 24.dp,
        shadowOffset = 4.dp,
        borderWidth = 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(52.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPassword) Icons.Outlined.Lock else Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Text(
                text = if (isPassword) "PDF is password-protected" else "Could not open document",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message.ifBlank { "Book ID: $bookId" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onNavigateBack,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(text = "Back to Shelf")
                }
                if (canRetry) {
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Retry")
                    }
                }
            }
        }
    }
}
