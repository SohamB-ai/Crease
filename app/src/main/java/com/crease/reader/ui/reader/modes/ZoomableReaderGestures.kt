package com.crease.reader.ui.reader.modes

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.reader.ReaderInputLogic
import com.crease.reader.ui.reader.TapZone
import kotlin.math.abs

/**
 * Handles tap zones (Left 30% / Center 40% / Right 30%) and double-tap zoom toggle
 * when the reader surface is tapped.
 */
fun Modifier.readerTapAndDoubleTap(
    mode: ReadingMode,
    oneHandedRightTapNext: Boolean,
    viewportSizeProvider: () -> IntSize,
    currentScaleProvider: () -> Float,
    onUpdateTransform: (newScale: Float, newOffset: Offset) -> Unit,
    onTapZone: (tapX: Float, viewportWidth: Float) -> Unit
): Modifier = pointerInput(mode, oneHandedRightTapNext) {
    detectTapGestures(
        onTap = { tapOffset ->
            val size = viewportSizeProvider()
            val width = size.width.toFloat()
            if (ReaderInputLogic.isZoomed(currentScaleProvider())) {
                if (ReaderInputLogic.resolveTapZone(tapOffset.x, width) == TapZone.CENTER) {
                    onTapZone(tapOffset.x, width)
                }
            } else {
                onTapZone(tapOffset.x, width)
            }
        },
        onDoubleTap = { tapOffset ->
            val currentScale = currentScaleProvider()
            val nextScale = ReaderInputLogic.nextDoubleTapScale(currentScale, mode)
            if (!ReaderInputLogic.isZoomed(nextScale)) {
                onUpdateTransform(ReaderInputLogic.MIN_ZOOM_SCALE, Offset.Zero)
            } else {
                val size = viewportSizeProvider()
                val centerX = size.width * 0.5f
                val centerY = size.height * 0.5f
                val targetX = (centerX - tapOffset.x) * (nextScale - 1f)
                val targetY = (centerY - tapOffset.y) * (nextScale - 1f)
                val (clampedX, clampedY) = ReaderInputLogic.clampPanOffset(
                    offsetX = targetX,
                    offsetY = targetY,
                    scale = nextScale,
                    containerWidth = size.width.toFloat(),
                    containerHeight = size.height.toFloat()
                )
                onUpdateTransform(nextScale, Offset(clampedX, clampedY))
            }
        }
    )
}

/**
 * Handles 2-finger pinch-to-zoom (1x-3x) and single-finger bounded panning when zoomed,
 * WITHOUT consuming single-finger drags at 1x so underlying HorizontalPager / LazyColumn
 * receives normal page swipes and vertical flings untouched.
 */
fun Modifier.readerPinchAndZoomPan(
    viewportSizeProvider: () -> IntSize,
    currentScaleProvider: () -> Float,
    currentOffsetProvider: () -> Offset,
    onUpdateTransform: (newScale: Float, newOffset: Offset) -> Unit
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var pastTouchSlop = false
        val touchSlop = viewConfiguration.touchSlop
        var totalPan = Offset.Zero
        var totalZoom = 1f

        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            val currentScale = currentScaleProvider()
            val isZoomed = ReaderInputLogic.isZoomed(currentScale)

            // Only intercept when pinching (>= 2 fingers) or panning while zoomed
            if (pressedCount < 2 && !isZoomed) {
                continue
            }

            val zoomChange = event.calculateZoom()
            val panChange = event.calculatePan()

            if (!pastTouchSlop) {
                totalZoom *= zoomChange
                totalPan += panChange
                val zoomMotion = abs(1f - totalZoom)
                val panMotion = totalPan.getDistance()
                if (pressedCount >= 2 && zoomMotion > 0.02f) {
                    pastTouchSlop = true
                } else if (isZoomed && panMotion > touchSlop) {
                    pastTouchSlop = true
                }
            }

            if (pastTouchSlop) {
                val size = viewportSizeProvider()
                val newScale = ReaderInputLogic.clampZoomScale(currentScale * zoomChange)
                val currentOffset = currentOffsetProvider()

                val centroid = event.calculateCentroid(useCurrent = false)
                val zoomedOffset = if (pressedCount >= 2 && centroid != Offset.Unspecified && currentScale > 0f) {
                    val scaleRatio = newScale / currentScale
                    val centerOffset = Offset(size.width * 0.5f, size.height * 0.5f)
                    val fromCenter = centroid - centerOffset
                    (currentOffset - fromCenter) * scaleRatio + fromCenter + panChange
                } else {
                    currentOffset + panChange
                }

                val (clampedX, clampedY) = ReaderInputLogic.clampPanOffset(
                    offsetX = zoomedOffset.x,
                    offsetY = zoomedOffset.y,
                    scale = newScale,
                    containerWidth = size.width.toFloat(),
                    containerHeight = size.height.toFloat()
                )
                onUpdateTransform(newScale, Offset(clampedX, clampedY))

                event.changes.forEach { change ->
                    if (change.positionChanged()) {
                        change.consume()
                    }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}
