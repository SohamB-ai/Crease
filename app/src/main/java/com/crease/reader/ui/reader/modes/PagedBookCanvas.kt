package com.crease.reader.ui.reader.modes

import android.graphics.Bitmap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.engine.tactile.PaperFoleyPlayer
import com.crease.reader.engine.visual.craft.PaperGrainOverlay
import com.crease.reader.engine.visual.craft.SpineShadowOverlay
import com.crease.reader.ui.reader.ReaderInputLogic
import com.crease.reader.ui.reader.ReaderJumpTarget
import com.crease.reader.ui.reader.ReaderTapAction
import com.crease.reader.ui.reader.VolumeKeyAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Paged reader supporting both [ReadingMode.BOOK] (LTR) and [ReadingMode.MANGA] (RTL via
 * `reverseLayout = true` on [HorizontalPager] while keeping UI overlays standard LTR).
 */
@Composable
fun PagedBookCanvas(
    pageCount: Int,
    initialPage: Int,
    readingMode: ReadingMode,
    autoCropEnabled: Boolean,
    oneHandedRightTapNext: Boolean,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    volumeKeyEvents: SharedFlow<VolumeKeyAction>,
    jumpToPageEvents: SharedFlow<ReaderJumpTarget>,
    onRenderPage: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap,
    onPageSettled: (pageIndex: Int, viewportWidthPx: Int, triggerTactile: Boolean, normalizedVelocity: Float) -> Unit,
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier,
    activeTheme: ReaderTheme = ReaderTheme.WARM_CREAM,
    paperGrainOpacity: Float = 0.04f,
    contentRevision: Int = 0,
    onZoomChanged: (Boolean) -> Unit = {},
    onPageTurnStarted: (normalizedVelocity: Float) -> Unit = {}
) {
    val isRtl = readingMode == ReadingMode.MANGA
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
        pageCount = { pageCount }
    )

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var zoomScale by remember { mutableFloatStateOf(ReaderInputLogic.MIN_ZOOM_SCALE) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val coroutineScope = rememberCoroutineScope()
    val latestOneHanded by rememberUpdatedState(oneHandedRightTapNext)
    val latestMode by rememberUpdatedState(readingMode)
    val latestPageCount by rememberUpdatedState(pageCount)
    val latestOnPageSettled by rememberUpdatedState(onPageSettled)
    val latestOnPageTurnStarted by rememberUpdatedState(onPageTurnStarted)

    var hasSettledOnce by remember(pagerState) { mutableStateOf(false) }
    var suppressedJumpPage by remember(pagerState) { mutableStateOf<Int?>(null) }
    var lastFoleyTurnPage by remember(pagerState) { mutableStateOf<Int?>(null) }

    // Reset zoom when navigating to a different page
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect {
                zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
                panOffset = Offset.Zero
            }
    }

    LaunchedEffect(zoomScale) {
        onZoomChanged(ReaderInputLogic.isZoomed(zoomScale))
    }

    // Trigger paper foley when a manual swipe or animated turn commits to a new target page
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.targetPage to pagerState.settledPage }
            .distinctUntilChanged()
            .collect { (target, settled) ->
                if (!hasSettledOnce) return@collect
                if (target != settled &&
                    target != suppressedJumpPage &&
                    target != lastFoleyTurnPage
                ) {
                    lastFoleyTurnPage = target
                    latestOnPageTurnStarted(PaperFoleyPlayer.DEFAULT_VELOCITY)
                } else if (target == settled && lastFoleyTurnPage == settled) {
                    lastFoleyTurnPage = null
                }
            }
    }

    // Notify ViewModel when page settles and viewport width is known
    LaunchedEffect(pagerState) {
        snapshotFlow {
            val width = viewportSize.width
            if (width > 0) pagerState.settledPage to width else null
        }
            .filterNotNull()
            .distinctUntilChangedBy { it.first }
            .collect { (settled, width) ->
                val isJump = suppressedJumpPage == settled
                if (isJump) {
                    suppressedJumpPage = null
                }
                val triggerTactile = hasSettledOnce && !isJump
                hasSettledOnce = true
                latestOnPageSettled(
                    settled,
                    width.coerceIn(480, 2160),
                    triggerTactile,
                    PaperFoleyPlayer.DEFAULT_VELOCITY
                )
            }
    }

    // Instant page jump from HUD scrubber / Quick-Peek / Bookmarks
    LaunchedEffect(jumpToPageEvents, pagerState) {
        jumpToPageEvents.collect { target ->
            val maxPage = (latestPageCount - 1).coerceAtLeast(0)
            val clamped = target.pageIndex.coerceIn(0, maxPage)
            if (clamped != pagerState.currentPage) {
                zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
                panOffset = Offset.Zero
                suppressedJumpPage = clamped
                pagerState.scrollToPage(clamped)
            }
        }
    }

    // Hardware volume-key navigation
    LaunchedEffect(volumeKeyEvents, pagerState) {
        volumeKeyEvents.collect { action ->
            val target = when (action) {
                VolumeKeyAction.NEXT -> (pagerState.currentPage + 1).coerceAtMost(latestPageCount - 1)
                VolumeKeyAction.PREVIOUS -> (pagerState.currentPage - 1).coerceAtLeast(0)
            }
            if (target != pagerState.currentPage) {
                zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
                panOffset = Offset.Zero
                lastFoleyTurnPage = target
                latestOnPageTurnStarted(PaperFoleyPlayer.DEFAULT_VELOCITY)
                pagerState.animateScrollToPage(target)
            }
        }
    }

    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackgroundColor)
            .onSizeChanged { viewportSize = it }
            .readerTapAndDoubleTap(
                mode = readingMode,
                oneHandedRightTapNext = oneHandedRightTapNext,
                viewportSizeProvider = { viewportSize },
                currentScaleProvider = { zoomScale },
                onUpdateTransform = { newScale, newOffset ->
                    zoomScale = newScale
                    panOffset = newOffset
                },
                onTapZone = { tapX, width ->
                    val zone = ReaderInputLogic.resolveTapZone(tapX, width)
                    when (ReaderInputLogic.resolveTapAction(zone, latestMode, latestOneHanded)) {
                        ReaderTapAction.TOGGLE_HUD -> onToggleHud()
                        ReaderTapAction.NEXT_PAGE -> {
                            val next = (pagerState.currentPage + 1).coerceAtMost(latestPageCount - 1)
                            if (next != pagerState.currentPage) {
                                lastFoleyTurnPage = next
                                latestOnPageTurnStarted(PaperFoleyPlayer.DEFAULT_VELOCITY)
                                coroutineScope.launch { pagerState.animateScrollToPage(next) }
                            }
                        }
                        ReaderTapAction.PREVIOUS_PAGE -> {
                            val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                            if (prev != pagerState.currentPage) {
                                lastFoleyTurnPage = prev
                                latestOnPageTurnStarted(PaperFoleyPlayer.DEFAULT_VELOCITY)
                                coroutineScope.launch { pagerState.animateScrollToPage(prev) }
                            }
                        }
                        ReaderTapAction.SCROLL_DOWN,
                        ReaderTapAction.SCROLL_UP -> Unit
                    }
                }
            )
            .readerPinchAndZoomPan(
                viewportSizeProvider = { viewportSize },
                currentScaleProvider = { zoomScale },
                currentOffsetProvider = { panOffset },
                onUpdateTransform = { newScale, newOffset ->
                    zoomScale = newScale
                    panOffset = newOffset
                }
            )
    ) {
        // Keep HorizontalPager layout direction predictable while flipping RTL via reverseLayout
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            HorizontalPager(
                state = pagerState,
                reverseLayout = isRtl,
                userScrollEnabled = !ReaderInputLogic.isZoomed(zoomScale),
                beyondViewportPageCount = 1,
                flingBehavior = flingBehavior,
                key = { it },
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val isCurrentPage = pagerState.currentPage == pageIndex
                val targetWidth = viewportSize.width.coerceIn(720, 2160)

                val pageRenderState by produceState<PageLoadResult>(
                    initialValue = PageLoadResult.Loading,
                    key1 = pageIndex,
                    key2 = targetWidth,
                    key3 = Triple(autoCropEnabled, contentRevision, pageCount)
                ) {
                    value = try {
                        val bmp = onRenderPage(pageIndex, targetWidth)
                        PageLoadResult.Ready(bmp)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        PageLoadResult.Failed(error.localizedMessage ?: "Page render failed")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBackgroundColor)
                        .graphicsLayer {
                            if (isCurrentPage) {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when (val result = pageRenderState) {
                        is PageLoadResult.Loading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        is PageLoadResult.Failed -> {
                            Text(
                                text = result.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(24.dp)
                            )
                        }

                        is PageLoadResult.Ready -> {
                            val imageBitmap = remember(result.bitmap) { result.bitmap.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = "Page ${pageIndex + 1} of $pageCount",
                                contentScale = ContentScale.Fit,
                                colorFilter = colorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        SpineShadowOverlay(
            readingMode = readingMode,
            activeTheme = activeTheme,
            modifier = Modifier.fillMaxSize()
        )

        PaperGrainOverlay(
            opacity = paperGrainOpacity,
            activeTheme = activeTheme,
            readingMode = readingMode,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private sealed interface PageLoadResult {
    data object Loading : PageLoadResult
    data class Ready(val bitmap: Bitmap) : PageLoadResult
    data class Failed(val message: String) : PageLoadResult
}
