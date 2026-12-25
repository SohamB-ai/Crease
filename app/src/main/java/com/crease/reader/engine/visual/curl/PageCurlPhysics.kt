package com.crease.reader.engine.visual.curl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin curl physics, gesture threshold logic, LTR/RTL coordinate mirroring,
 * and spine-clamped fold geometry calculations for Crease's 3D page-turn engine.
 */
object PageCurlPhysics {

    const val COMMIT_PROGRESS_THRESHOLD = 0.35f
    const val COMMIT_VELOCITY_THRESHOLD_PX_PER_SEC = 750f
    const val PROGRAMMATIC_CURL_DURATION_MS = 320

    private const val TOP_CORNER_RATIO = 0.28f
    private const val BOTTOM_CORNER_START_RATIO = 0.72f
    private const val MIN_FLICK_PROGRESS = 0.03f
    private const val MIN_SPAN_VIEWPORT_FRACTION = 0.55f
    private const val MAX_FOLD_ANGLE_RAD = 0.42f
    private const val BASE_CYLINDER_RADIUS_FRACTION = 0.08f
    private const val MID_ARC_RADIUS_BOOST_FRACTION = 0.03f
    private const val CORNER_BASE_TILT_RAD = 0.24f
    private const val CORNER_DRAG_TILT_SCALE = 0.18f
    private const val MID_EDGE_DRAG_TILT_SCALE = 0.14f
    private const val MID_EDGE_MAX_TILT_RAD = 0.18f
    private const val PROGRAMMATIC_CORNER_TILT_RAD = 0.28f
    private const val DEFAULT_FOLD_CORNER_TILT_RAD = 0.26f

    /**
     * Resolved screen-space fold line and cylinder geometry consumed by both the AGSL
     * GPU renderer and the Canvas 2D fallback renderer.
     */
    data class CurlFoldGeometry(
        val peelFrontIsCurrent: Boolean,
        val peelProgress: Float,
        val foldOriginX: Float,
        val foldOriginY: Float,
        val normalX: Float,
        val normalY: Float,
        val cylinderRadiusPx: Float,
        val foldAngleRad: Float,
        val showFullBackfaceFlap: Boolean
    )

    /**
     * Classifies where along the page's vertical span a curl drag began:
     * top ~28% -> [CurlOrigin.TOP_CORNER], bottom ~28% -> [CurlOrigin.BOTTOM_CORNER],
     * otherwise [CurlOrigin.MID_EDGE]. Safe for `viewportHeight <= 0` or non-finite inputs.
     */
    fun detectDragOrigin(touchY: Float, viewportHeight: Float): CurlOrigin {
        if (!viewportHeight.isFinite() || viewportHeight <= 0f || !touchY.isFinite()) {
            return CurlOrigin.MID_EDGE
        }
        val ratio = (touchY / viewportHeight).coerceIn(0f, 1f)
        return when {
            ratio <= TOP_CORNER_RATIO -> CurlOrigin.TOP_CORNER
            ratio >= BOTTOM_CORNER_START_RATIO -> CurlOrigin.BOTTOM_CORNER
            else -> CurlOrigin.MID_EDGE
        }
    }

    /**
     * Maps horizontal drag delta to logical [CurlDirection] accounting for LTR vs RTL reading order.
     * Returns `null` when [deltaX] is zero or non-finite.
     */
    fun resolveDragDirection(deltaX: Float, isRtl: Boolean): CurlDirection? {
        if (!deltaX.isFinite() || deltaX == 0f) return null
        return if (isRtl) {
            if (deltaX > 0f) CurlDirection.FORWARD else CurlDirection.BACKWARD
        } else {
            if (deltaX < 0f) CurlDirection.FORWARD else CurlDirection.BACKWARD
        }
    }

    /**
     * Reflects a horizontal coordinate across the viewport centerline when [isRtl] is `true`.
     * Returns `0f` for non-finite inputs or `viewportWidth <= 0f`.
     */
    fun mirrorHorizontal(x: Float, viewportWidth: Float, isRtl: Boolean): Float {
        if (!x.isFinite() || !viewportWidth.isFinite() || viewportWidth <= 0f) {
            return 0f
        }
        return if (isRtl) viewportWidth - x else x
    }

    /**
     * Computes an active [PageCurlState] from an interactive pointer drag gesture.
     */
    fun computeCurlState(
        startX: Float,
        startY: Float,
        currentX: Float,
        currentY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        direction: CurlDirection,
        origin: CurlOrigin,
        isRtl: Boolean
    ): PageCurlState {
        if (!viewportWidth.isFinite() || !viewportHeight.isFinite() ||
            viewportWidth <= 0f || viewportHeight <= 0f
        ) {
            return PageCurlState(
                isActive = false,
                direction = direction,
                origin = origin,
                isRtl = isRtl
            )
        }

        val defaultStartX = if (isRtl) 0f else viewportWidth
        val safeStartX = safeFinite(startX, defaultStartX).coerceIn(0f, viewportWidth)
        val safeStartY = safeFinite(startY, viewportHeight * 0.5f).coerceIn(0f, viewportHeight)
        val safeCurrentX = safeFinite(currentX, safeStartX)
        val safeCurrentY = safeFinite(currentY, safeStartY)

        val canonicalStartX = mirrorHorizontal(safeStartX, viewportWidth, isRtl)
        val canonicalCurrentX = mirrorHorizontal(safeCurrentX, viewportWidth, isRtl)

        val rawDelta = when (direction) {
            CurlDirection.FORWARD -> canonicalStartX - canonicalCurrentX
            CurlDirection.BACKWARD -> canonicalCurrentX - canonicalStartX
        }
        val availableSpan = when (direction) {
            CurlDirection.FORWARD -> max(canonicalStartX, viewportWidth * MIN_SPAN_VIEWPORT_FRACTION)
            CurlDirection.BACKWARD -> max(
                viewportWidth - canonicalStartX,
                viewportWidth * MIN_SPAN_VIEWPORT_FRACTION
            )
        }

        val progress = (rawDelta / availableSpan).coerceIn(0f, 1f)
        val peelProgress = if (direction == CurlDirection.FORWARD) progress else 1f - progress
        val canonicalAxisX = viewportWidth * (1f - peelProgress)

        val normDy = ((safeCurrentY - safeStartY) / viewportHeight).coerceIn(-1f, 1f)
        val envelope = sin(PI.toFloat() * peelProgress).coerceIn(0f, 1f)
        val rawCanonicalAngle = when (origin) {
            CurlOrigin.TOP_CORNER ->
                (-CORNER_BASE_TILT_RAD - normDy * CORNER_DRAG_TILT_SCALE)
                    .coerceIn(-MAX_FOLD_ANGLE_RAD, 0f)

            CurlOrigin.BOTTOM_CORNER ->
                (CORNER_BASE_TILT_RAD - normDy * CORNER_DRAG_TILT_SCALE)
                    .coerceIn(0f, MAX_FOLD_ANGLE_RAD)

            CurlOrigin.MID_EDGE ->
                (-normDy * MID_EDGE_DRAG_TILT_SCALE)
                    .coerceIn(-MID_EDGE_MAX_TILT_RAD, MID_EDGE_MAX_TILT_RAD)
        }

        val clampedCanonicalAngle = clampAngleToSpine(
            desiredCanonicalAngle = rawCanonicalAngle * envelope,
            canonicalAxisX = canonicalAxisX,
            viewportHeight = viewportHeight
        )

        return PageCurlState(
            isActive = true,
            direction = direction,
            origin = origin,
            progress = progress,
            fingerX = safeCurrentX.coerceIn(0f, viewportWidth),
            fingerY = safeCurrentY.coerceIn(0f, viewportHeight),
            foldAxisX = mirrorHorizontal(canonicalAxisX, viewportWidth, isRtl),
            foldAngleRad = if (isRtl) -clampedCanonicalAngle else clampedCanonicalAngle,
            cylinderRadiusPx = computeCylinderRadius(viewportWidth, peelProgress),
            viewportWidthPx = viewportWidth,
            viewportHeightPx = viewportHeight,
            isRtl = isRtl
        )
    }

    /**
     * Generates a smooth programmatic curl trajectory (used for tap-zone and volume-key turns)
     * parameterized by normalized [progress] in `[0f, 1f]`.
     */
    fun computeProgrammaticState(
        progress: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        direction: CurlDirection,
        origin: CurlOrigin = CurlOrigin.BOTTOM_CORNER,
        isRtl: Boolean
    ): PageCurlState {
        if (!viewportWidth.isFinite() || !viewportHeight.isFinite() ||
            viewportWidth <= 0f || viewportHeight <= 0f
        ) {
            return PageCurlState(
                isActive = false,
                direction = direction,
                origin = origin,
                isRtl = isRtl
            )
        }

        val safeProgress = safeFinite(progress, 0f).coerceIn(0f, 1f)
        val peelProgress = if (direction == CurlDirection.FORWARD) safeProgress else 1f - safeProgress
        val canonicalAxisX = viewportWidth * (1f - peelProgress)
        val arcSin = sin(PI.toFloat() * peelProgress).coerceIn(0f, 1f)

        val rawCanonicalAngle = when (origin) {
            CurlOrigin.TOP_CORNER -> -PROGRAMMATIC_CORNER_TILT_RAD * arcSin
            CurlOrigin.BOTTOM_CORNER -> PROGRAMMATIC_CORNER_TILT_RAD * arcSin
            CurlOrigin.MID_EDGE -> 0f
        }
        val clampedCanonicalAngle = clampAngleToSpine(
            desiredCanonicalAngle = rawCanonicalAngle,
            canonicalAxisX = canonicalAxisX,
            viewportHeight = viewportHeight
        )

        val fingerY = when (origin) {
            CurlOrigin.TOP_CORNER -> viewportHeight * (0.14f + 0.08f * arcSin)
            CurlOrigin.BOTTOM_CORNER -> viewportHeight * (0.86f - 0.08f * arcSin)
            CurlOrigin.MID_EDGE -> viewportHeight * 0.5f
        }

        val screenAxisX = mirrorHorizontal(canonicalAxisX, viewportWidth, isRtl)

        return PageCurlState(
            isActive = true,
            direction = direction,
            origin = origin,
            progress = safeProgress,
            fingerX = screenAxisX,
            fingerY = fingerY.coerceIn(0f, viewportHeight),
            foldAxisX = screenAxisX,
            foldAngleRad = if (isRtl) -clampedCanonicalAngle else clampedCanonicalAngle,
            cylinderRadiusPx = computeCylinderRadius(viewportWidth, peelProgress),
            viewportWidthPx = viewportWidth,
            viewportHeightPx = viewportHeight,
            isRtl = isRtl
        )
    }

    /**
     * Decides on pointer release whether the turn should commit to the target page or snap back.
     * Commits if `progress > 0.35f` OR if directional release velocity is at least `750f px/s`
     * while `progress > 0.03f`. Safely returns `false` on `NaN` / non-finite values.
     */
    fun shouldCommitCurl(
        progress: Float,
        velocityX: Float,
        direction: CurlDirection,
        isRtl: Boolean
    ): Boolean {
        if (!progress.isFinite()) return false
        val clampedProgress = progress.coerceIn(0f, 1f)
        if (clampedProgress > COMMIT_PROGRESS_THRESHOLD) return true
        if (clampedProgress <= MIN_FLICK_PROGRESS || !velocityX.isFinite()) return false

        val forwardSign = if (isRtl) 1f else -1f
        val turnSign = if (direction == CurlDirection.FORWARD) forwardSign else -forwardSign
        val directionalVelocity = velocityX * turnSign
        return directionalVelocity >= COMMIT_VELOCITY_THRESHOLD_PX_PER_SEC
    }

    /**
     * Resolves spine-clamped, division-safe fold geometry for rendering.
     * Guarantees finite outputs, `cylinderRadiusPx >= 1f`, `foldAngleRad` within `[-0.42f, +0.42f]`,
     * and zero spine detachment across the full viewport height.
     */
    fun computeFoldGeometry(state: PageCurlState): CurlFoldGeometry {
        val safeW = if (state.viewportWidthPx.isFinite() && state.viewportWidthPx > 0f) {
            state.viewportWidthPx
        } else {
            1f
        }
        val safeH = if (state.viewportHeightPx.isFinite() && state.viewportHeightPx > 0f) {
            state.viewportHeightPx
        } else {
            1f
        }
        val safeProgress = safeFinite(state.progress, 0f).coerceIn(0f, 1f)
        val peelFrontIsCurrent = state.direction == CurlDirection.FORWARD
        val peelProgress = if (peelFrontIsCurrent) safeProgress else 1f - safeProgress
        val showFullBackfaceFlap = state.direction == CurlDirection.FORWARD

        val hasExplicitGeometry =
            (state.foldAxisX.isFinite() && state.foldAxisX != 0f) ||
                (state.foldAngleRad.isFinite() && state.foldAngleRad != 0f) ||
                (state.cylinderRadiusPx.isFinite() && state.cylinderRadiusPx != 0f)

        val canonicalAxisX = if (hasExplicitGeometry && state.foldAxisX.isFinite()) {
            mirrorHorizontal(state.foldAxisX, safeW, state.isRtl).coerceIn(0f, safeW)
        } else {
            safeW * (1f - peelProgress)
        }

        val desiredCanonicalAngle = if (hasExplicitGeometry) {
            val safeAngle = safeFinite(state.foldAngleRad, 0f)
            if (state.isRtl) -safeAngle else safeAngle
        } else {
            val envelope = sin(PI.toFloat() * peelProgress).coerceIn(0f, 1f)
            when (state.origin) {
                CurlOrigin.TOP_CORNER -> -DEFAULT_FOLD_CORNER_TILT_RAD * envelope
                CurlOrigin.BOTTOM_CORNER -> DEFAULT_FOLD_CORNER_TILT_RAD * envelope
                CurlOrigin.MID_EDGE -> 0f
            }
        }

        val clampedCanonicalAngle = clampAngleToSpine(
            desiredCanonicalAngle = desiredCanonicalAngle,
            canonicalAxisX = canonicalAxisX,
            viewportHeight = safeH
        )

        val radius = if (state.cylinderRadiusPx.isFinite() && state.cylinderRadiusPx > 0f) {
            state.cylinderRadiusPx.coerceAtLeast(1f)
        } else {
            computeCylinderRadius(safeW, peelProgress)
        }

        val normalX = if (state.isRtl) -cos(clampedCanonicalAngle) else cos(clampedCanonicalAngle)
        val normalY = sin(clampedCanonicalAngle)
        val screenAngle = if (state.isRtl) -clampedCanonicalAngle else clampedCanonicalAngle

        return CurlFoldGeometry(
            peelFrontIsCurrent = peelFrontIsCurrent,
            peelProgress = peelProgress,
            foldOriginX = mirrorHorizontal(canonicalAxisX, safeW, state.isRtl),
            foldOriginY = safeH * 0.5f,
            normalX = normalX,
            normalY = normalY,
            cylinderRadiusPx = radius,
            foldAngleRad = screenAngle,
            showFullBackfaceFlap = showFullBackfaceFlap
        )
    }

    private fun clampAngleToSpine(
        desiredCanonicalAngle: Float,
        canonicalAxisX: Float,
        viewportHeight: Float
    ): Float {
        val safeAxisX = canonicalAxisX.coerceAtLeast(0f)
        val safeH = viewportHeight.coerceAtLeast(1f)
        // Require fold line x(y) = axisX - (y - H/2)*tan(a) >= 0 at both y = 0 and y = H
        val spineMaxAngle = atan((2f * safeAxisX) / safeH)
        val bound = min(MAX_FOLD_ANGLE_RAD, spineMaxAngle).coerceAtLeast(0f)
        return safeFinite(desiredCanonicalAngle, 0f).coerceIn(-bound, bound)
    }

    private fun computeCylinderRadius(viewportWidth: Float, peelProgress: Float): Float {
        val arcSin = sin(PI.toFloat() * peelProgress.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val fraction = BASE_CYLINDER_RADIUS_FRACTION + MID_ARC_RADIUS_BOOST_FRACTION * arcSin
        return (viewportWidth * fraction).coerceAtLeast(1f)
    }

    private fun safeFinite(value: Float, fallback: Float): Float =
        if (value.isFinite()) value else fallback
}
