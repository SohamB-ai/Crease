package com.crease.reader.ui.reader.modes

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.reader.ReaderInputLogic
import com.crease.reader.ui.reader.ReaderJumpTarget
import com.crease.reader.ui.reader.ReaderTapAction
import com.crease.reader.ui.reader.VolumeKeyAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Seamless edge-to-edge vertical scroll reader for Manhwa/Webtoons.
 *
 * - Zero item spacing and zero horizontal padding.
 * - Pre-sizes each page container via `getPageAspectRatio(index)` before the bitmap finishes rendering.
 * - Renders strips using `Bitmap.Config.RGB_565` and cancels off-screen item coroutines on fast flings.
 * - Restores and persists exact `firstVisibleItemIndex` + normalized `verticalScrollOffset`.
 */
@Composable
fun VerticalManhwaList(
    pageCount: Int,
    initialPage: Int,
    initialVerticalScrollOffset: Float,
    initialPageAspectRatio: Float?,
    autoCropEnabled: Boolean,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    volumeKeyEvents: SharedFlow<VolumeKeyAction>,
    jumpToPageEvents: SharedFlow<ReaderJumpTarget>,
    getCachedAspectRatio: (Int) -> Float?,
    onLoadAspectRatio: suspend (Int) -> Float,
    onRenderManhwaPage: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap,
    onScrollPositionChanged: (firstVisibleItemIndex: Int, offsetRatio: Float, isUserScroll: Boolean) -> Unit,
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier,
    contentRevision: Int = 0,
    onZoomChanged: (Boolean) -> Unit = {}
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val estimatedViewportWidthPx = with(density) {
        configuration.screenWidthDp.dp.toPx().roundToInt().coerceAtLeast(480)
    }

    val safeInitialPage = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val estimatedInitialItemHeightPx = (
        estimatedViewportWidthPx.toFloat() /
            (initialPageAspectRatio ?: DEFAULT_MANHWA_ASPECT_RATIO).coerceAtLeast(0.1f)
        ).roundToInt().coerceAtLeast(1)
    val initialScrollPx = (initialVerticalScrollOffset.coerceIn(0f, 0.999f) * estimatedInitialItemHeightPx)
        .roundToInt()

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = safeInitialPage,
        initialFirstVisibleItemScrollOffset = initialScrollPx
    )

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var zoomScale by remember { mutableFloatStateOf(ReaderInputLogic.MIN_ZOOM_SCALE) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val coroutineScope = rememberCoroutineScope()
    val latestPageCount by rememberUpdatedState(pageCount)
    var suppressedJumpPage by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(zoomScale) {
        onZoomChanged(ReaderInputLogic.isZoomed(zoomScale))
    }

    // Persist exact index + normalized offset ratio within the top visible item
    LaunchedEffect(listState) {
        snapshotFlow {
            val firstIndex = listState.firstVisibleItemIndex
            val firstOffsetPx = listState.firstVisibleItemScrollOffset
            val firstItemHeight = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == firstIndex }
                ?.size
                ?.coerceAtLeast(1)
                ?: 1
            val ratio = (firstOffsetPx.toFloat() / firstItemHeight.toFloat()).coerceIn(0f, 0.999f)
            Triple(firstIndex, ratio, listState.isScrollInProgress)
        }
            .distinctUntilChanged()
            .collect { (index, ratio, isScrolling) ->
                val isSuppressed = !isScrolling && suppressedJumpPage == index
                if (isScrolling) {
                    suppressedJumpPage = null
                }
                onScrollPositionChanged(index, ratio, isScrolling && !isSuppressed)
            }
    }

    // Hardware volume-key scrolling (80% viewport step)
    LaunchedEffect(volumeKeyEvents, listState) {
        volumeKeyEvents.collect { action ->
            val stepPx = (viewportSize.height.coerceAtLeast(600) *
                ReaderInputLogic.MANHWA_TAP_SCROLL_VIEWPORT_FRACTION)
            val delta = when (action) {
                VolumeKeyAction.NEXT -> stepPx
                VolumeKeyAction.PREVIOUS -> -stepPx
            }
            listState.animateScrollBy(delta)
        }
    }

    // Instant strip jump from HUD scrubber / Quick-Peek / Bookmarks
    LaunchedEffect(jumpToPageEvents, listState) {
        jumpToPageEvents.collect { target ->
            val maxIndex = (latestPageCount - 1).coerceAtLeast(0)
            val clamped = target.pageIndex.coerceIn(0, maxIndex)
            val widthPx = if (viewportSize.width > 0) viewportSize.width else estimatedViewportWidthPx
            val itemHeightPx = (
                widthPx.toFloat() /
                    (getCachedAspectRatio(clamped) ?: DEFAULT_MANHWA_ASPECT_RATIO).coerceAtLeast(0.1f)
                ).roundToInt().coerceAtLeast(1)
            val offsetPx = (target.scrollOffset.coerceIn(0f, 0.999f) * itemHeightPx).roundToInt()
            suppressedJumpPage = clamped
            zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
            panOffset = Offset.Zero
            listState.scrollToItem(clamped, offsetPx)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackgroundColor)
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .readerTapAndDoubleTap(
                mode = ReadingMode.MANHWA,
                oneHandedRightTapNext = false,
                viewportSizeProvider = { viewportSize },
                currentScaleProvider = { zoomScale },
                onUpdateTransform = { newScale, newOffset ->
                    zoomScale = newScale
                    panOffset = newOffset
                },
                onTapZone = { tapX, width ->
                    val zone = ReaderInputLogic.resolveTapZone(tapX, width)
                    val stepPx = viewportSize.height.coerceAtLeast(600) *
                        ReaderInputLogic.MANHWA_TAP_SCROLL_VIEWPORT_FRACTION
                    when (ReaderInputLogic.resolveTapAction(zone, ReadingMode.MANHWA, false)) {
                        ReaderTapAction.TOGGLE_HUD -> onToggleHud()
                        ReaderTapAction.SCROLL_DOWN -> {
                            coroutineScope.launch { listState.animateScrollBy(stepPx) }
                        }
                        ReaderTapAction.SCROLL_UP -> {
                            coroutineScope.launch { listState.animateScrollBy(-stepPx) }
                        }
                        ReaderTapAction.NEXT_PAGE,
                        ReaderTapAction.PREVIOUS_PAGE -> Unit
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
        val targetWidth = if (viewportSize.width > 0) {
            viewportSize.width.coerceIn(480, 1440)
        } else {
            estimatedViewportWidthPx.coerceIn(480, 1440)
        }

        LazyColumn(
            state = listState,
            userScrollEnabled = !ReaderInputLogic.isZoomed(zoomScale),
            contentPadding = PaddingValues(0.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        ) {
            items(
                count = pageCount,
                key = { it }
            ) { pageIndex ->
                ManhwaStripPageItem(
                    pageIndex = pageIndex,
                    targetWidthPx = targetWidth,
                    autoCropEnabled = autoCropEnabled,
                    contentRevision = contentRevision,
                    colorFilter = colorFilter,
                    canvasBackgroundColor = canvasBackgroundColor,
                    initialAspectRatio = getCachedAspectRatio(pageIndex) ?: DEFAULT_MANHWA_ASPECT_RATIO,
                    onLoadAspectRatio = onLoadAspectRatio,
                    onRenderManhwaPage = onRenderManhwaPage
                )
            }
        }
    }
}

@Composable
private fun ManhwaStripPageItem(
    pageIndex: Int,
    targetWidthPx: Int,
    autoCropEnabled: Boolean,
    contentRevision: Int,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    initialAspectRatio: Float,
    onLoadAspectRatio: suspend (Int) -> Float,
    onRenderManhwaPage: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap
) {
    val aspectRatio by produceState(
        initialValue = initialAspectRatio,
        key1 = pageIndex,
        key2 = contentRevision
    ) {
        value = runCatching { onLoadAspectRatio(pageIndex) }
            .getOrDefault(initialAspectRatio)
            .coerceIn(0.15f, 4.0f)
    }

    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = pageIndex,
        key2 = targetWidthPx,
        key3 = autoCropEnabled to contentRevision
    ) {
        value = try {
            onRenderManhwaPage(pageIndex, targetWidthPx)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
    }

    val currentBitmap = bitmap
    val displayAspectRatio = currentBitmap?.let { bmp ->
        if (bmp.height > 0) (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.15f, 4.0f) else aspectRatio
    } ?: aspectRatio

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(displayAspectRatio)
            .background(canvasBackgroundColor),
        contentAlignment = Alignment.Center
    ) {
        if (currentBitmap != null) {
            val imageBitmap = remember(currentBitmap) { currentBitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "Manhwa page ${pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            )
        }
    }
}

private const val DEFAULT_MANHWA_ASPECT_RATIO = 0.62f
