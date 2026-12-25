package com.crease.reader.ui.reader

import com.crease.reader.domain.model.ReadingMode

enum class TapZone {
    LEFT,
    CENTER,
    RIGHT
}

enum class ReaderTapAction {
    NEXT_PAGE,
    PREVIOUS_PAGE,
    SCROLL_DOWN,
    SCROLL_UP,
    TOGGLE_HUD
}

/**
 * Pure input and zoom math helpers for the 3 reading modes, unit-tested on JVM.
 */
object ReaderInputLogic {

    const val LEFT_ZONE_RATIO = 0.30f
    const val RIGHT_ZONE_START_RATIO = 0.70f
    const val MANHWA_TAP_SCROLL_VIEWPORT_FRACTION = 0.80f

    const val MIN_ZOOM_SCALE = 1.0f
    const val MAX_ZOOM_SCALE = 3.0f
    const val ZOOM_ACTIVE_THRESHOLD = 1.01f
    const val PAGED_DOUBLE_TAP_SCALE = 2.0f
    const val MANHWA_DOUBLE_TAP_SCALE = 1.8f

    fun resolveTapZone(tapX: Float, viewportWidth: Float): TapZone {
        if (viewportWidth <= 0f) return TapZone.CENTER
        val normalizedX = (tapX / viewportWidth).coerceIn(0f, 1f)
        return when {
            normalizedX < LEFT_ZONE_RATIO -> TapZone.LEFT
            normalizedX > RIGHT_ZONE_START_RATIO -> TapZone.RIGHT
            else -> TapZone.CENTER
        }
    }

    fun resolveTapAction(
        zone: TapZone,
        mode: ReadingMode,
        oneHandedRightTapNext: Boolean
    ): ReaderTapAction {
        if (zone == TapZone.CENTER) return ReaderTapAction.TOGGLE_HUD
        return when (mode) {
            ReadingMode.BOOK -> when (zone) {
                TapZone.RIGHT -> ReaderTapAction.NEXT_PAGE
                TapZone.LEFT -> ReaderTapAction.PREVIOUS_PAGE
                TapZone.CENTER -> ReaderTapAction.TOGGLE_HUD
            }

            ReadingMode.MANGA -> {
                if (oneHandedRightTapNext) {
                    when (zone) {
                        TapZone.RIGHT -> ReaderTapAction.NEXT_PAGE
                        TapZone.LEFT -> ReaderTapAction.PREVIOUS_PAGE
                        TapZone.CENTER -> ReaderTapAction.TOGGLE_HUD
                    }
                } else {
                    when (zone) {
                        TapZone.LEFT -> ReaderTapAction.NEXT_PAGE
                        TapZone.RIGHT -> ReaderTapAction.PREVIOUS_PAGE
                        TapZone.CENTER -> ReaderTapAction.TOGGLE_HUD
                    }
                }
            }

            ReadingMode.MANHWA -> when (zone) {
                TapZone.RIGHT -> ReaderTapAction.SCROLL_DOWN
                TapZone.LEFT -> ReaderTapAction.SCROLL_UP
                TapZone.CENTER -> ReaderTapAction.TOGGLE_HUD
            }
        }
    }

    fun clampZoomScale(scale: Float): Float = scale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)

    fun isZoomed(scale: Float): Boolean = scale > ZOOM_ACTIVE_THRESHOLD

    fun nextDoubleTapScale(currentScale: Float, mode: ReadingMode): Float {
        if (isZoomed(currentScale)) return MIN_ZOOM_SCALE
        return when (mode) {
            ReadingMode.BOOK, ReadingMode.MANGA -> PAGED_DOUBLE_TAP_SCALE
            ReadingMode.MANHWA -> MANHWA_DOUBLE_TAP_SCALE
        }
    }

    fun clampPanOffset(
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        containerWidth: Float,
        containerHeight: Float
    ): Pair<Float, Float> {
        if (!isZoomed(scale) || containerWidth <= 0f || containerHeight <= 0f) {
            return 0f to 0f
        }
        val maxX = ((scale - 1f) * containerWidth) * 0.5f
        val maxY = ((scale - 1f) * containerHeight) * 0.5f
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }
}

/**
 * Snapshot of reader position persisted to Room.
 */
data class ReadingProgressSnapshot(
    val bookId: String,
    val currentPage: Int,
    val verticalScrollOffset: Float
)

/**
 * Tracks dirty reading progress so identical coordinates are not redundantly written,
 * and allows both debounced saves and immediate lifecycle flushes.
 */
class ProgressPersistenceTracker(
    private val persist: suspend (ReadingProgressSnapshot) -> Unit
) {
    private var lastSaved: ReadingProgressSnapshot? = null
    private var pending: ReadingProgressSnapshot? = null

    fun seedSaved(snapshot: ReadingProgressSnapshot) {
        lastSaved = snapshot
        pending = null
    }

    fun stage(bookId: String, currentPage: Int, verticalScrollOffset: Float): Boolean {
        val normalized = ReadingProgressSnapshot(
            bookId = bookId,
            currentPage = currentPage.coerceAtLeast(0),
            verticalScrollOffset = verticalScrollOffset.coerceIn(0f, 1f)
        )
        if (normalized == lastSaved && pending == null) {
            return false
        }
        if (normalized == pending) {
            return false
        }
        pending = normalized
        return true
    }

    suspend fun flushIfDirty(): Boolean {
        val target = pending ?: return false
        if (target == lastSaved) {
            pending = null
            return false
        }
        persist(target)
        lastSaved = target
        pending = null
        return true
    }
}
