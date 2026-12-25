package com.crease.reader.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.reader.modes.PagedBookCanvas
import com.crease.reader.ui.reader.modes.VerticalManhwaList
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface

/**
 * Full-screen immersive Reader host routing across Book (LTR), Manga (RTL), and
 * Manhwa (Vertical Scroll) with hardware volume-key turning, zoom, tap zones, and
 * debounced Room progress persistence.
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

    // Immersive full-screen system bars synced to isHudVisible and restored on exit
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

    DisposableEffect(window, view) {
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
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
                                volumeKeyEvents = viewModel.volumeKeyController.events,
                                onRenderPage = { pageIndex, targetWidthPx ->
                                    viewModel.renderPage(
                                        pageIndex = pageIndex,
                                        targetWidthPx = targetWidthPx,
                                        bitmapConfig = Bitmap.Config.ARGB_8888,
                                        applyAutoCrop = uiState.autoCropEnabled
                                    )
                                },
                                onPageSettled = { settledPage, widthPx ->
                                    viewModel.onPageSettled(
                                        pageIndex = settledPage,
                                        prefetchWidthPx = widthPx,
                                        bitmapConfig = Bitmap.Config.ARGB_8888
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
                                volumeKeyEvents = viewModel.volumeKeyController.events,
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

        // 2px Bottom Progress Hairline
        if (uiState.preferences.showBottomProgressLine &&
            uiState.pageCount > 0 &&
            uiState.errorMessage == null
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(CreaseTheme.colors.progressTrack.copy(alpha = 0.7f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(uiState.progressFraction)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }

        // Minimal Temporary Phase 4 Top HUD (kept LTR regardless of reading mode)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            AnimatedVisibility(
                visible = uiState.isHudVisible && uiState.errorMessage == null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                TemporaryReaderTopHud(
                    title = uiState.book?.title ?: "Reader",
                    currentPage = uiState.currentPage,
                    pageCount = uiState.pageCount,
                    activeMode = uiState.activeReadingMode,
                    onNavigateBack = {
                        viewModel.flushProgressImmediately()
                        onNavigateBack()
                    },
                    onSelectMode = viewModel::onSwitchReadingMode
                )
            }
        }
    }
}

@Composable
private fun TemporaryReaderTopHud(
    title: String,
    currentPage: Int,
    pageCount: Int,
    activeMode: ReadingMode,
    onNavigateBack: () -> Unit,
    onSelectMode: (ReadingMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CreaseTheme.colors.paperElevated.copy(alpha = 0.96f),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back to Bookshelf",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (pageCount > 0) {
                        Text(
                            text = "Page ${currentPage + 1} / $pageCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Temporary Phase 4 Mode Switcher so Book (LTR), Manga (RTL), and Manhwa can all be tested
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReadingMode.entries.forEach { mode ->
                    val selected = mode == activeMode
                    val formatColors = CreaseTheme.colors.formatColors(mode)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) formatColors.container else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CreaseTheme.colors.tactileInk else CreaseTheme.colors.subtleBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectMode(mode) }
                    ) {
                        Text(
                            text = when (mode) {
                                ReadingMode.BOOK -> "Book · LTR"
                                ReadingMode.MANGA -> "Manga · RTL"
                                ReadingMode.MANHWA -> "Manhwa"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) formatColors.onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp, horizontal = 6.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = CreaseTheme.colors.subtleBorder
            )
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
