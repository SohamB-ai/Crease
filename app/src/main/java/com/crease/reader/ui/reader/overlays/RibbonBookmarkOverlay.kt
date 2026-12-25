package com.crease.reader.ui.reader.overlays

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.crease.reader.ui.theme.CreaseColorTokens
import com.crease.reader.ui.theme.CreaseTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure gesture geometry and pull-threshold helpers for the top-right Ribbon Bookmark.
 */
object RibbonGestureLogic {
    const val TOP_ZONE_HEIGHT_FRACTION = 0.15f
    const val RIGHT_ZONE_START_FRACTION = 0.70f
    const val VERTICAL_SLOP_DOMINANCE_RATIO = 1.35f
    const val HORIZONTAL_COMPETE_RATIO = 0.75f

    fun isInTopRightPullZone(
        x: Float,
        y: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ): Boolean {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return false
        return x in (viewportWidth * RIGHT_ZONE_START_FRACTION)..viewportWidth &&
            y in 0f..(viewportHeight * TOP_ZONE_HEIGHT_FRACTION)
    }

    fun isDownwardRibbonDrag(dx: Float, dy: Float, touchSlop: Float): Boolean {
        return dy > touchSlop && dy > abs(dx) * VERTICAL_SLOP_DOMINANCE_RATIO
    }

    fun isCompetingGesture(dx: Float, dy: Float, touchSlop: Float): Boolean {
        return (abs(dx) > touchSlop && abs(dx) >= abs(dy) * HORIZONTAL_COMPETE_RATIO) ||
            dy < -touchSlop
    }

    fun shouldToggleOnRelease(
        pullDy: Float,
        isCurrentlyDropped: Boolean,
        placeThresholdPx: Float,
        removeThresholdPx: Float
    ): Boolean {
        val threshold = if (isCurrentlyDropped) removeThresholdPx else placeThresholdPx
        return pullDy >= threshold
    }

    fun computeExtensionFraction(
        pullDy: Float,
        isCurrentlyDropped: Boolean,
        placeThresholdPx: Float,
        maxExtensionFraction: Float = 1.25f
    ): Float {
        if (placeThresholdPx <= 0f) return if (isCurrentlyDropped) 1f else 0f
        val safeDy = pullDy.coerceAtLeast(0f)
        return if (isCurrentlyDropped) {
            (1f + (safeDy / placeThresholdPx) * 0.25f).coerceIn(1f, maxExtensionFraction)
        } else {
            (safeDy / placeThresholdPx).coerceIn(0f, maxExtensionFraction)
        }
    }
}

/**
 * Attaches an outer `PointerEventPass.Initial` detector that listens ONLY to downward drags
 * originating inside the top-right corner (`top 15%`, `right 30%`) when [enabled] is true.
 *
 * Horizontal drags (page turns / curls), upward scrolls, 2-finger pinches, and normal taps pass
 * through untouched and unconsumed to child reader canvases.
 */
fun Modifier.ribbonPullDownGesture(
    enabled: Boolean,
    isRibbonOnCurrentPage: Boolean,
    viewportSizeProvider: () -> IntSize,
    placeThresholdPx: Float,
    removeThresholdPx: Float,
    onPullFractionChanged: (Float?) -> Unit,
    onThresholdCrossed: () -> Unit,
    onToggleRibbon: () -> Unit
): Modifier = pointerInput(enabled, isRibbonOnCurrentPage, placeThresholdPx, removeThresholdPx) {
    if (!enabled) return@pointerInput
    val touchSlop = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial
        )
        val viewport = viewportSizeProvider()
        if (!RibbonGestureLogic.isInTopRightPullZone(
                x = down.position.x,
                y = down.position.y,
                viewportWidth = viewport.width.toFloat(),
                viewportHeight = viewport.height.toFloat()
            )
        ) {
            return@awaitEachGesture
        }

        val startPos = down.position
        var isPullingRibbon = false
        var thresholdTriggered = false
        var latestPullDy = 0f

        while (true) {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount > 1) {
                if (isPullingRibbon) {
                    onPullFractionChanged(null)
                }
                return@awaitEachGesture
            }

            val change = event.changes.firstOrNull { it.id == down.id }
                ?: event.changes.firstOrNull()
                ?: break

            if (!change.pressed) {
                if (isPullingRibbon) {
                    change.consume()
                    val shouldToggle = RibbonGestureLogic.shouldToggleOnRelease(
                        pullDy = latestPullDy,
                        isCurrentlyDropped = isRibbonOnCurrentPage,
                        placeThresholdPx = placeThresholdPx,
                        removeThresholdPx = removeThresholdPx
                    )
                    onPullFractionChanged(null)
                    if (shouldToggle) {
                        onToggleRibbon()
                    }
                }
                break
            }

            val dx = change.position.x - startPos.x
            val dy = change.position.y - startPos.y

            if (!isPullingRibbon) {
                if (RibbonGestureLogic.isCompetingGesture(dx, dy, touchSlop)) {
                    // Hand off cleanly to horizontal curl/swipe or vertical upward scroll
                    return@awaitEachGesture
                }
                if (RibbonGestureLogic.isDownwardRibbonDrag(dx, dy, touchSlop)) {
                    isPullingRibbon = true
                    change.consume()
                    latestPullDy = dy
                    val fraction = RibbonGestureLogic.computeExtensionFraction(
                        pullDy = dy,
                        isCurrentlyDropped = isRibbonOnCurrentPage,
                        placeThresholdPx = placeThresholdPx
                    )
                    onPullFractionChanged(fraction)
                    if (!thresholdTriggered &&
                        RibbonGestureLogic.shouldToggleOnRelease(
                            pullDy = dy,
                            isCurrentlyDropped = isRibbonOnCurrentPage,
                            placeThresholdPx = placeThresholdPx,
                            removeThresholdPx = removeThresholdPx
                        )
                    ) {
                        thresholdTriggered = true
                        onThresholdCrossed()
                    }
                }
            } else {
                if (change.positionChange() != Offset.Zero) {
                    change.consume()
                }
                latestPullDy = dy.coerceAtLeast(0f)
                val fraction = RibbonGestureLogic.computeExtensionFraction(
                    pullDy = latestPullDy,
                    isCurrentlyDropped = isRibbonOnCurrentPage,
                    placeThresholdPx = placeThresholdPx
                )
                onPullFractionChanged(fraction)
                if (!thresholdTriggered &&
                    RibbonGestureLogic.shouldToggleOnRelease(
                        pullDy = latestPullDy,
                        isCurrentlyDropped = isRibbonOnCurrentPage,
                        placeThresholdPx = placeThresholdPx,
                        removeThresholdPx = removeThresholdPx
                    )
                ) {
                    thresholdTriggered = true
                    onThresholdCrossed()
                }
            }
        }
    }
}

/**
 * Tactile crimson Stitch-styled ribbon bookmark hanging from the top-right edge with spring physics.
 */
@Composable
fun RibbonBookmarkOverlay(
    isRibbonOnCurrentPage: Boolean,
    isHudVisible: Boolean,
    dragExtensionFraction: Float?,
    onTapRibbon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val ribbonWidth = 34.dp
    val ribbonHeight = 104.dp
    val ribbonHeightPx = with(density) { ribbonHeight.toPx() }
    val extensionAnim = remember { Animatable(if (isRibbonOnCurrentPage) 1f else 0f) }
    val latestOnTapRibbon by rememberUpdatedState(onTapRibbon)

    val targetFraction = when {
        dragExtensionFraction != null -> dragExtensionFraction
        isRibbonOnCurrentPage && !isHudVisible -> 1f
        else -> 0f
    }

    LaunchedEffect(dragExtensionFraction, targetFraction) {
        if (dragExtensionFraction != null) {
            extensionAnim.snapTo(dragExtensionFraction)
        } else {
            extensionAnim.animateTo(
                targetValue = targetFraction,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    val currentFraction = extensionAnim.value
    if (currentFraction <= 0.01f && !isRibbonOnCurrentPage && dragExtensionFraction == null) {
        return
    }

    val yOffsetPx = (-ribbonHeightPx * (1f - currentFraction)).roundToInt()
    val inkColor = CreaseTheme.colors.tactileInk
    val ribbonColor = CreaseColorTokens.RibbonRed

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(end = 26.dp),
        contentAlignment = Alignment.TopEnd
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .offset { IntOffset(x = 0, y = yOffsetPx) }
                .size(width = ribbonWidth, height = ribbonHeight)
                .semantics {
                    contentDescription = if (isRibbonOnCurrentPage) {
                        "Active ribbon bookmark. Tap to remove."
                    } else {
                        "Ribbon bookmark"
                    }
                }
                .then(
                    if (isRibbonOnCurrentPage && !isHudVisible && dragExtensionFraction == null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { latestOnTapRibbon() }
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            TactileCrimsonRibbonGraphic(
                ribbonColor = ribbonColor,
                inkColor = inkColor,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun TactileCrimsonRibbonGraphic(
    ribbonColor: Color,
    inkColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val notchDepth = w * 0.42f

        val shadowPath = Path().apply {
            moveTo(2.5.dp.toPx(), 0f)
            lineTo(w + 2.5.dp.toPx(), 0f)
            lineTo(w + 2.5.dp.toPx(), h + 2.dp.toPx())
            lineTo(w * 0.5f + 2.5.dp.toPx(), h - notchDepth + 2.dp.toPx())
            lineTo(2.5.dp.toPx(), h + 2.dp.toPx())
            close()
        }
        drawPath(shadowPath, color = inkColor)

        val ribbonPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(w * 0.5f, h - notchDepth)
            lineTo(0f, h)
            close()
        }
        drawPath(ribbonPath, color = ribbonColor)

        // Subtle inner dashed stationery stitching along both ribbon edges
        val stitchInset = 4.5.dp.toPx()
        val stitchEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
        val stitchColor = Color(0xFFFFE6E9).copy(alpha = 0.72f)
        drawLine(
            color = stitchColor,
            start = Offset(stitchInset, 4.dp.toPx()),
            end = Offset(stitchInset, h - 7.dp.toPx()),
            strokeWidth = 1.1.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = stitchEffect
        )
        drawLine(
            color = stitchColor,
            start = Offset(w - stitchInset, 4.dp.toPx()),
            end = Offset(w - stitchInset, h - 7.dp.toPx()),
            strokeWidth = 1.1.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = stitchEffect
        )

        // Crisp 1.5dp espresso ink outline
        drawPath(
            path = ribbonPath,
            color = inkColor,
            style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
        )
    }
}
