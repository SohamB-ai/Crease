package com.crease.reader.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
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
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import com.crease.reader.ui.reader.modes.PagedBookCanvas
import com.crease.reader.ui.reader.modes.VerticalManhwaList
import com.crease.reader.ui.reader.overlays.ReaderBottomControlSheet
import com.crease.reader.ui.reader.overlays.ReaderProgressHairline
import com.crease.reader.ui.reader.overlays.ReaderTopHudBar
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface

/**
 * Full-screen immersive Reader host routing across Book (LTR), Manga (RTL), and
 * Manhwa (Vertical Scroll) with live ColorMatrix eye-comfort presets, paper foley,
 * micro-haptics, minimal HUD overlays, and debounced Room progress persistence.
 */
@Composable
fun ReaderScreen(
    bookId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReaderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val window = (view.context as? Activity)?.window
    val isSystemDark = isSystemInDarkTheme()
    val latestIsSystemDark by rememberUpdatedState(isSystemDark)

    val activeTheme = uiState.book?.customThemeOverride ?: uiState.preferences.globalTheme
    val colorFilter = remember(activeTheme) {
        BlueLightMatrixFactory.createColorFilter(activeTheme)
    }
    val canvasBg = BlueLightMatrixFactory.canvasBackgroundColor(activeTheme)

    // Register hardware volume-rocker interception while ReaderScreen is active
    DisposableEffect(viewModel.volumeKeyController) {
        viewModel.volumeKeyController.setReaderActive(true)
        onDispose {
            viewModel.volumeKeyController.setReaderActive(false)
        }
    }

    LaunchedEffect(uiState.preferences.volumeKeyNavigation) {
        viewModel.volumeKeyController.setVolumeNavigationEnabled(
            uiState.preferences.volumeKeyNavigation
        )
    }

    // Flush reading progress immediately on ON_PAUSE (app backgrounded / screen locked)
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.flushProgressImmediately()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Keep screen on preference
    DisposableEffect(window, uiState.preferences.keepScreenOn) {
        if (window != null) {
            if (uiState.preferences.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Immersive full-screen system bars synced to isHudVisible
    LaunchedEffect(window, view, uiState.isHudVisible) {
        if (window == null) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (uiState.isHudVisible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Sync system bar icon light/dark appearance with active reading theme
    LaunchedEffect(window, view, activeTheme) {
        if (window == null) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        val useDarkIcons = activeTheme != ReaderTheme.OLED_CHARCOAL
        controller.isAppearanceLightStatusBars = useDarkIcons
        controller.isAppearanceLightNavigationBars = useDarkIcons
    }

    // Restore system bars and default theme icon appearance on exit
    DisposableEffect(window, view) {
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val defaultDarkIcons = !latestIsSystemDark
                controller.isAppearanceLightStatusBars = defaultDarkIcons
                controller.isAppearanceLightNavigationBars = defaultDarkIcons
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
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
                    ReaderErrorCard(
                        bookId = bookId,
                        message = uiState.errorMessage.orEmpty(),
                        canRetry = uiState.book != null,
                        onRetry = viewModel::onRetry,
                        onNavigateBack = onNavigateBack
                    )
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
                                onPageSettled = { settledPage, widthPx, triggerTactile ->
                                    viewModel.onPageSettled(
                                        pageIndex = settledPage,
                                        prefetchWidthPx = widthPx,
                                        bitmapConfig = Bitmap.Config.ARGB_8888,
                                        triggerTactile = triggerTactile
                                    )
                                },
                                onToggleHud = viewModel::onToggleHud
                            )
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
                                onToggleHud = viewModel::onToggleHud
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

        // Minimal HUD overlays kept in standard LTR regardless of Manga RTL reading mode
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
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
                    onToggleBookmark = viewModel::onToggleBookmark
                )
            }

            AnimatedVisibility(
                visible = uiState.isHudVisible && uiState.errorMessage == null && uiState.book != null,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter)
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
                    onCycleMode = viewModel::onCycleMode
                )
            }
        }
    }
}

@Composable
private fun ReaderErrorCard(
    bookId: String,
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onNavigateBack: () -> Unit
) {
    TactileSurface(
        containerColor = CreaseTheme.colors.paperElevated,
        shape = RoundedCornerShape(20.dp),
        cornerRadius = 20.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "Could not open document",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message.ifBlank { "Book ID: $bookId" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "Back")
                }
                if (canRetry) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp)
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
