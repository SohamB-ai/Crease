package com.crease.reader.ui.reader.modes

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.engine.tactile.PaperFoleyPlayer
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import com.crease.reader.engine.visual.craft.PaperGrainOverlay
import com.crease.reader.engine.visual.craft.SpineShadowOverlay
import com.crease.reader.engine.visual.curl.CurlDirection
import com.crease.reader.engine.visual.curl.CurlOrigin
import com.crease.reader.engine.visual.curl.PageCurlCanvas
import com.crease.reader.engine.visual.curl.PageCurlPhysics
import com.crease.reader.engine.visual.curl.PageCurlState
import com.crease.reader.ui.reader.ReaderInputLogic
import com.crease.reader.ui.reader.ReaderJumpTarget
import com.crease.reader.ui.reader.ReaderTapAction
import com.crease.reader.ui.reader.VolumeKeyAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class ActiveTurn(
    val fromPage: Int,
    val toPage: Int,
    val direction: CurlDirection,
    val origin: CurlOrigin,
    val isCommit: Boolean
)

/**
 * Interactive 3D-curl paged reader supporting [ReadingMode.BOOK] (LTR) and
 * [ReadingMode.MANGA] (RTL), preserving all pinch/double-tap zoom, tap zones,
 * volume-rocker navigation, scrubber jumps, and tactile settlement callbacks.
 */
@Composable
fun CurlPagedBookCanvas(
    pageCount: Int,
    initialPage: Int,
    readingMode: ReadingMode,
    activeTheme: ReaderTheme,
    paperGrainOpacity: Float,
    autoCropEnabled: Boolean,
    oneHandedRightTapNext: Boolean,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    volumeKeyEvents: SharedFlow<VolumeKeyAction>,
    jumpToPageEvents: SharedFlow<ReaderJumpTarget>,
    onRenderPage: suspend (pageIndex: Int, targetWidthPx: Int, prefetchNeighbors: Boolean) -> Bitmap,
    onPageSettled: (pageIndex: Int, viewportWidthPx: Int, triggerTactile: Boolean, normalizedVelocity: Float) -> Unit,
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier,
    activeKelvin: Int = BlueLightMatrixFactory.NEUTRAL_KELVIN,
    contentRevision: Int = 0,
    onZoomChanged: (Boolean) -> Unit = {},
    onPageTurnStarted: (normalizedVelocity: Float) -> Unit = {}
) {
    val isRtl = readingMode == ReadingMode.MANGA
    val maxPage = (pageCount - 1).coerceAtLeast(0)

    var currentPage by remember { mutableIntStateOf(initialPage.coerceIn(0, maxPage)) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var lastNonZeroViewport by remember { mutableStateOf(IntSize.Zero) }

    var zoomScale by remember { mutableFloatStateOf(ReaderInputLogic.MIN_ZOOM_SCALE) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    var curlState by remember { mutableStateOf(PageCurlState()) }
    val curlAnimatable = remember { Animatable(0f) }
    var activeTurnJob by remember { mutableStateOf<Job?>(null) }
    var pendingTurnTarget by remember { mutableStateOf<ActiveTurn?>(null) }
    var isDraggingCurl by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val latestIsRtl by rememberUpdatedState(isRtl)
    val latestMode by rememberUpdatedState(readingMode)
    val latestOneHanded by rememberUpdatedState(oneHandedRightTapNext)
    val latestPageCount by rememberUpdatedState(pageCount)
    val latestOnRenderPage by rememberUpdatedState(onRenderPage)
    val latestOnPageSettled by rememberUpdatedState(onPageSettled)
    val latestOnPageTurnStarted by rememberUpdatedState(onPageTurnStarted)

    val targetWidth = viewportSize.width.coerceIn(720, 2160)
    val pageBitmaps = remember(autoCropEnabled, targetWidth, contentRevision) {
        mutableStateMapOf<Int, Bitmap>()
    }
    var currentLoadError by remember(autoCropEnabled, targetWidth, contentRevision) {
        mutableStateOf<String?>(null)
    }
    var hasReportedInitialSettle by remember { mutableStateOf(false) }

    fun snapCommitInFlightTurn() {
        val job = activeTurnJob
        val pending = pendingTurnTarget
        activeTurnJob = null
        pendingTurnTarget = null
        isDraggingCurl = false
        job?.cancel()
        if (pending != null && pending.isCommit && pending.toPage != currentPage) {
            currentPage = pending.toPage
            zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
            panOffset = Offset.Zero
            if (viewportSize.width > 0) {
                val width = viewportSize.width.coerceIn(720, 2160)
                latestOnPageSettled(pending.toPage, width, true, PaperFoleyPlayer.DEFAULT_VELOCITY)
            }
        }
        curlState = PageCurlState()
    }

    fun launchSpringFinish(
        releaseState: PageCurlState,
        direction: CurlDirection,
        origin: CurlOrigin,
        velocityX: Float,
        forceCancel: Boolean
    ) {
        val widthPx = viewportSize.width.toFloat()
        val heightPx = viewportSize.height.toFloat()
        if (widthPx <= 0f || heightPx <= 0f) {
            curlState = PageCurlState()
            return
        }

        val shouldCommit = !forceCancel && PageCurlPhysics.shouldCommitCurl(
            progress = releaseState.progress,
            velocityX = velocityX,
            direction = direction,
            isRtl = latestIsRtl
        )
        val clampedMax = (latestPageCount - 1).coerceAtLeast(0)
        val targetPage = if (shouldCommit) {
            when (direction) {
                CurlDirection.FORWARD -> (currentPage + 1).coerceAtMost(clampedMax)
                CurlDirection.BACKWARD -> (currentPage - 1).coerceAtLeast(0)
            }
        } else {
            currentPage
        }
        val isCommit = shouldCommit && targetPage != currentPage
        val targetProgress = if (isCommit) 1f else 0f
        val startProgress = releaseState.progress.coerceIn(0f, 1f)
        val progressSpan = targetProgress - startProgress

        if (isCommit) {
            latestOnPageTurnStarted(PaperFoleyPlayer.normalizeDragVelocityPxPerSec(velocityX))
        }

        val initialProgressVelocity = if (abs(progressSpan) > 0.001f) {
            val signedDir = if (direction == CurlDirection.FORWARD) {
                if (latestIsRtl) 1f else -1f
            } else {
                if (latestIsRtl) -1f else 1f
            }
            ((velocityX * signedDir) / widthPx).coerceIn(-4f, 4f)
        } else {
            0f
        }

        val turn = ActiveTurn(
            fromPage = currentPage,
            toPage = targetPage,
            direction = direction,
            origin = origin,
            isCommit = isCommit
        )
        pendingTurnTarget = turn
        activeTurnJob = coroutineScope.launch {
            curlAnimatable.snapTo(startProgress)
            curlAnimatable.animateTo(
                targetValue = targetProgress,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                    visibilityThreshold = 0.001f
                ),
                initialVelocity = initialProgressVelocity
            ) {
                val clampedProgress = value.coerceIn(0f, 1f)
                val progState = PageCurlPhysics.computeProgrammaticState(
                    progress = clampedProgress,
                    viewportWidth = widthPx,
                    viewportHeight = heightPx,
                    direction = direction,
                    origin = origin,
                    isRtl = latestIsRtl
                )
                val fractionDone = if (abs(progressSpan) > 0.001f) {
                    ((clampedProgress - startProgress) / progressSpan).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val blend = (fractionDone / 0.45f).coerceIn(0f, 1f)
                curlState = blendCurlStates(releaseState, progState, blend, clampedProgress)
            }

            if (pendingTurnTarget !== turn) return@launch
            pendingTurnTarget = null
            activeTurnJob = null
            curlState = PageCurlState()
            if (isCommit && targetPage != currentPage) {
                currentPage = targetPage
                zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
                panOffset = Offset.Zero
                val settledWidth = widthPx.toInt().coerceIn(720, 2160)
                val normalizedVelocity = PaperFoleyPlayer.normalizeDragVelocityPxPerSec(velocityX)
                latestOnPageSettled(targetPage, settledWidth, true, normalizedVelocity)
            }
        }
    }

    fun triggerProgrammaticTurn(direction: CurlDirection) {
        snapCommitInFlightTurn()

        val clampedMax = (latestPageCount - 1).coerceAtLeast(0)
        val targetPage = when (direction) {
            CurlDirection.FORWARD -> (currentPage + 1).coerceAtMost(clampedMax)
            CurlDirection.BACKWARD -> (currentPage - 1).coerceAtLeast(0)
        }
        if (targetPage == currentPage) return

        val widthPx = viewportSize.width.toFloat()
        val heightPx = viewportSize.height.toFloat()
        if (widthPx <= 0f || heightPx <= 0f) {
            currentPage = targetPage
            zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
            panOffset = Offset.Zero
            return
        }

        zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
        panOffset = Offset.Zero

        latestOnPageTurnStarted(PaperFoleyPlayer.DEFAULT_VELOCITY)

        val origin = CurlOrigin.BOTTOM_CORNER
        val turn = ActiveTurn(
            fromPage = currentPage,
            toPage = targetPage,
            direction = direction,
            origin = origin,
            isCommit = true
        )
        pendingTurnTarget = turn
        activeTurnJob = coroutineScope.launch {
            curlAnimatable.snapTo(0f)
            curlAnimatable.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = PageCurlPhysics.PROGRAMMATIC_CURL_DURATION_MS,
                    easing = FastOutSlowInEasing
                )
            ) {
                curlState = PageCurlPhysics.computeProgrammaticState(
                    progress = value.coerceIn(0f, 1f),
                    viewportWidth = widthPx,
                    viewportHeight = heightPx,
                    direction = direction,
                    origin = origin,
                    isRtl = latestIsRtl
                )
            }

            if (pendingTurnTarget !== turn) return@launch
            pendingTurnTarget = null
            activeTurnJob = null
            curlState = PageCurlState()
            currentPage = targetPage
            val settledWidth = widthPx.toInt().coerceIn(720, 2160)
            latestOnPageSettled(targetPage, settledWidth, true, PaperFoleyPlayer.DEFAULT_VELOCITY)
        }
    }

    LaunchedEffect(pageCount) {
        val clampedMax = (pageCount - 1).coerceAtLeast(0)
        if (currentPage > clampedMax) {
            currentPage = clampedMax
        }
    }

    LaunchedEffect(currentPage) {
        zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
        panOffset = Offset.Zero
    }

    LaunchedEffect(zoomScale) {
        onZoomChanged(ReaderInputLogic.isZoomed(zoomScale))
    }

    // Cancel active turn and reset zoom if viewport changes after initial layout
    LaunchedEffect(viewportSize) {
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            if (lastNonZeroViewport != IntSize.Zero && lastNonZeroViewport != viewportSize) {
                snapCommitInFlightTurn()
                zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
                panOffset = Offset.Zero
            }
            lastNonZeroViewport = viewportSize
        }
    }

    // Initial settlement callback (no tactile feedback) once viewport width is measured
    LaunchedEffect(viewportSize.width, pageCount) {
        if (!hasReportedInitialSettle && viewportSize.width > 0 && pageCount > 0) {
            hasReportedInitialSettle = true
            val settledWidth = viewportSize.width.coerceIn(720, 2160)
            latestOnPageSettled(currentPage, settledWidth, false, PaperFoleyPlayer.DEFAULT_VELOCITY)
        }
    }

    // Preload currentBitmap first, then nextBitmap and prevBitmap with prefetchNeighbors = false
    LaunchedEffect(currentPage, pageCount, viewportSize.width, autoCropEnabled, contentRevision) {
        if (viewportSize.width <= 0 || pageCount <= 0) return@LaunchedEffect
        val renderWidth = viewportSize.width.coerceIn(720, 2160)
        currentLoadError = null

        val existingCurrent = pageBitmaps[currentPage]?.takeIf { !it.isRecycled }
        if (existingCurrent == null) {
            pageBitmaps.remove(currentPage)
            try {
                val bmp = latestOnRenderPage(currentPage, renderWidth, false)
                pageBitmaps[currentPage] = bmp
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                currentLoadError = error.localizedMessage ?: "Page render failed"
                return@LaunchedEffect
            }
        }

        val neighbors = buildList {
            if (currentPage + 1 < pageCount) add(currentPage + 1)
            if (currentPage - 1 >= 0) add(currentPage - 1)
        }
        for (neighbor in neighbors) {
            val existingNeighbor = pageBitmaps[neighbor]?.takeIf { !it.isRecycled }
            if (existingNeighbor == null) {
                pageBitmaps.remove(neighbor)
                try {
                    val bmp = latestOnRenderPage(neighbor, renderWidth, false)
                    pageBitmaps[neighbor] = bmp
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // Best-effort neighbor preload; current page remains interactive
                }
            }
        }

        // Keep only the active 3-page window in Compose state; LRU cache owns process-wide retention
        val keepSet = setOf(currentPage - 1, currentPage, currentPage + 1)
        val staleKeys = pageBitmaps.keys.filter { it !in keepSet }
        staleKeys.forEach { pageBitmaps.remove(it) }
    }

    // Hardware volume-key navigation
    LaunchedEffect(volumeKeyEvents) {
        volumeKeyEvents.collect { action ->
            val direction = when (action) {
                VolumeKeyAction.NEXT -> CurlDirection.FORWARD
                VolumeKeyAction.PREVIOUS -> CurlDirection.BACKWARD
            }
            triggerProgrammaticTurn(direction)
        }
    }

    // Instant page jump from HUD scrubber / Quick-Peek / Bookmarks
    LaunchedEffect(jumpToPageEvents) {
        jumpToPageEvents.collect { target ->
            val clampedMax = (latestPageCount - 1).coerceAtLeast(0)
            val clamped = target.pageIndex.coerceIn(0, clampedMax)
            val hadActiveCurl = activeTurnJob != null || isDraggingCurl || curlState.isActive

            activeTurnJob?.cancel()
            activeTurnJob = null
            pendingTurnTarget = null
            isDraggingCurl = false
            curlState = PageCurlState()
            curlAnimatable.snapTo(0f)

            zoomScale = ReaderInputLogic.MIN_ZOOM_SCALE
            panOffset = Offset.Zero

            val previousPage = currentPage
            currentPage = clamped
            if (viewportSize.width > 0 && (clamped != previousPage || hadActiveCurl)) {
                val settledWidth = viewportSize.width.coerceIn(720, 2160)
                latestOnPageSettled(clamped, settledWidth, false, PaperFoleyPlayer.DEFAULT_VELOCITY)
            }
        }
    }

    val currentBitmap = pageBitmaps[currentPage]?.takeIf { !it.isRecycled }
    val prevBitmap = if (currentPage > 0) pageBitmaps[currentPage - 1]?.takeIf { !it.isRecycled } else null
    val nextBitmap = if (currentPage < pageCount - 1) pageBitmaps[currentPage + 1]?.takeIf { !it.isRecycled } else null
    val targetBitmap = when {
        !curlState.isActive -> null
        curlState.direction == CurlDirection.FORWARD -> nextBitmap
        else -> prevBitmap
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackgroundColor)
            .clipToBounds()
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
                        ReaderTapAction.NEXT_PAGE -> triggerProgrammaticTurn(CurlDirection.FORWARD)
                        ReaderTapAction.PREVIOUS_PAGE -> triggerProgrammaticTurn(CurlDirection.BACKWARD)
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
        // Inner unscaled child Box captures 1-finger curl drags when not zoomed
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isRtl) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (ReaderInputLogic.isZoomed(zoomScale) ||
                            currentEvent.changes.count { it.pressed } != 1
                        ) {
                            return@awaitEachGesture
                        }
                        val size = viewportSize
                        if (size.width <= 0 || size.height <= 0 || latestPageCount <= 0) {
                            return@awaitEachGesture
                        }

                        val startPos = down.position
                        val origin = PageCurlPhysics.detectDragOrigin(startPos.y, size.height.toFloat())
                        var lockedDirection: CurlDirection? = null
                        var blockedBoundaryDrag = false
                        var latestCurlState: PageCurlState? = null
                        var velocityTracker: VelocityTracker? = null

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }

                            // Abort curl immediately if zoomed or if a 2nd finger touches down
                            if (ReaderInputLogic.isZoomed(zoomScale) || pressedCount > 1) {
                                if (isDraggingCurl && latestCurlState != null && lockedDirection != null) {
                                    isDraggingCurl = false
                                    launchSpringFinish(
                                        releaseState = latestCurlState,
                                        direction = lockedDirection,
                                        origin = origin,
                                        velocityX = 0f,
                                        forceCancel = true
                                    )
                                }
                                return@awaitEachGesture
                            }

                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            if (change.isConsumed) {
                                if (isDraggingCurl && latestCurlState != null && lockedDirection != null) {
                                    isDraggingCurl = false
                                    launchSpringFinish(
                                        releaseState = latestCurlState,
                                        direction = lockedDirection,
                                        origin = origin,
                                        velocityX = 0f,
                                        forceCancel = true
                                    )
                                }
                                return@awaitEachGesture
                            }

                            if (!change.pressed) {
                                if (isDraggingCurl && latestCurlState != null && lockedDirection != null) {
                                    change.consume()
                                    val velocityX = velocityTracker?.calculateVelocity()?.x ?: 0f
                                    isDraggingCurl = false
                                    launchSpringFinish(
                                        releaseState = latestCurlState,
                                        direction = lockedDirection,
                                        origin = origin,
                                        velocityX = velocityX,
                                        forceCancel = false
                                    )
                                } else if (blockedBoundaryDrag) {
                                    change.consume()
                                }
                                break
                            }

                            if (lockedDirection != null && !isDraggingCurl) {
                                break
                            }

                            if (blockedBoundaryDrag) {
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                }
                                continue
                            }

                            if (lockedDirection == null) {
                                val totalDelta = change.position - startPos
                                if (totalDelta.getDistance() > touchSlop &&
                                    abs(totalDelta.x) > touchSlop * 0.4f &&
                                    abs(totalDelta.x) > abs(totalDelta.y)
                                ) {
                                    val resolved = PageCurlPhysics.resolveDragDirection(
                                        deltaX = totalDelta.x,
                                        isRtl = latestIsRtl
                                    )
                                    if (resolved != null) {
                                        val effectivePage = pendingTurnTarget
                                            ?.takeIf { it.isCommit }
                                            ?.toPage
                                            ?: currentPage
                                        val canTurn = when (resolved) {
                                            CurlDirection.FORWARD -> effectivePage < latestPageCount - 1
                                            CurlDirection.BACKWARD -> effectivePage > 0
                                        }
                                        val hasPageBitmap = pageBitmaps[effectivePage]?.isRecycled == false
                                        if (!canTurn || !hasPageBitmap) {
                                            blockedBoundaryDrag = true
                                            change.consume()
                                            continue
                                        }

                                        snapCommitInFlightTurn()
                                        lockedDirection = resolved
                                        isDraggingCurl = true
                                        velocityTracker = VelocityTracker().apply {
                                            addPosition(down.uptimeMillis, startPos)
                                            addPosition(change.uptimeMillis, change.position)
                                        }
                                        change.consume()
                                        val computed = PageCurlPhysics.computeCurlState(
                                            startX = startPos.x,
                                            startY = startPos.y,
                                            currentX = change.position.x,
                                            currentY = change.position.y,
                                            viewportWidth = size.width.toFloat(),
                                            viewportHeight = size.height.toFloat(),
                                            direction = resolved,
                                            origin = origin,
                                            isRtl = latestIsRtl
                                        )
                                        latestCurlState = computed
                                        curlState = computed
                                    }
                                }
                            } else {
                                change.consume()
                                velocityTracker?.addPosition(change.uptimeMillis, change.position)
                                val computed = PageCurlPhysics.computeCurlState(
                                    startX = startPos.x,
                                    startY = startPos.y,
                                    currentX = change.position.x,
                                    currentY = change.position.y,
                                    viewportWidth = size.width.toFloat(),
                                    viewportHeight = size.height.toFloat(),
                                    direction = lockedDirection,
                                    origin = origin,
                                    isRtl = latestIsRtl
                                )
                                latestCurlState = computed
                                curlState = computed
                            }
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    },
                contentAlignment = Alignment.Center
            ) {
                if (currentBitmap != null) {
                    PageCurlCanvas(
                        currentBitmap = currentBitmap,
                        targetBitmap = targetBitmap,
                        curlState = curlState,
                        activeTheme = activeTheme,
                        colorFilter = colorFilter,
                        canvasBackgroundColor = canvasBackgroundColor,
                        modifier = Modifier.fillMaxSize(),
                        activeKelvin = activeKelvin
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(canvasBackgroundColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentLoadError != null) {
                            Text(
                                text = currentLoadError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(24.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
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

private fun blendCurlStates(
    from: PageCurlState,
    to: PageCurlState,
    t: Float,
    progress: Float
): PageCurlState {
    if (t >= 1f) return to.copy(isActive = true, progress = progress)
    val smooth = t * t * (3f - 2f * t)
    return to.copy(
        isActive = true,
        progress = progress,
        fingerX = lerpFloat(from.fingerX, to.fingerX, smooth),
        fingerY = lerpFloat(from.fingerY, to.fingerY, smooth),
        foldAxisX = lerpFloat(from.foldAxisX, to.foldAxisX, smooth),
        foldAngleRad = lerpFloat(from.foldAngleRad, to.foldAngleRad, smooth),
        cylinderRadiusPx = lerpFloat(from.cylinderRadiusPx, to.cylinderRadiusPx, smooth)
    )
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
