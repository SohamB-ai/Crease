package com.crease.reader.engine.visual.curl

/**
 * Vertical region of the page edge where a curl gesture originated.
 */
enum class CurlOrigin {
    TOP_CORNER,
    BOTTOM_CORNER,
    MID_EDGE
}

/**
 * Logical navigation direction of a page turn regardless of LTR/RTL layout.
 */
enum class CurlDirection {
    FORWARD,
    BACKWARD
}

/**
 * Immutable snapshot of an interactive or programmatic 3D page-curl gesture.
 */
data class PageCurlState(
    val isActive: Boolean = false,
    val direction: CurlDirection = CurlDirection.FORWARD,
    val origin: CurlOrigin = CurlOrigin.MID_EDGE,
    val progress: Float = 0f,
    val fingerX: Float = 0f,
    val fingerY: Float = 0f,
    val foldAxisX: Float = 0f,
    val foldAngleRad: Float = 0f,
    val cylinderRadiusPx: Float = 0f,
    val viewportWidthPx: Float = 0f,
    val viewportHeightPx: Float = 0f,
    val isRtl: Boolean = false
)
