package com.crease.reader.engine.visual.curl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.tan

class PageCurlPhysicsTest {

    @Test
    fun constantsMatchContract() {
        assertEquals(0.35f, PageCurlPhysics.COMMIT_PROGRESS_THRESHOLD, 1e-6f)
        assertEquals(750f, PageCurlPhysics.COMMIT_VELOCITY_THRESHOLD_PX_PER_SEC, 1e-6f)
        assertEquals(320, PageCurlPhysics.PROGRAMMATIC_CURL_DURATION_MS)
    }

    @Test
    fun mirrorHorizontalHandlesLtrRtlInvolutiveAndDegenerateInputs() {
        assertEquals(240f, PageCurlPhysics.mirrorHorizontal(240f, 1080f, isRtl = false), 1e-5f)
        assertEquals(840f, PageCurlPhysics.mirrorHorizontal(240f, 1080f, isRtl = true), 1e-5f)
        assertEquals(1080f, PageCurlPhysics.mirrorHorizontal(0f, 1080f, isRtl = true), 1e-5f)
        assertEquals(0f, PageCurlPhysics.mirrorHorizontal(1080f, 1080f, isRtl = true), 1e-5f)

        val twiceMirrored = PageCurlPhysics.mirrorHorizontal(
            x = PageCurlPhysics.mirrorHorizontal(312.5f, 1080f, isRtl = true),
            viewportWidth = 1080f,
            isRtl = true
        )
        assertEquals(312.5f, twiceMirrored, 1e-4f)

        assertEquals(0f, PageCurlPhysics.mirrorHorizontal(200f, 0f, isRtl = true), 1e-5f)
        assertEquals(0f, PageCurlPhysics.mirrorHorizontal(Float.NaN, 1080f, isRtl = false), 1e-5f)
        assertEquals(0f, PageCurlPhysics.mirrorHorizontal(200f, Float.NaN, isRtl = true), 1e-5f)
    }

    @Test
    fun detectDragOriginClassifiesTopMidBottomAndSafeOnZeroHeight() {
        val height = 2000f
        assertEquals(CurlOrigin.TOP_CORNER, PageCurlPhysics.detectDragOrigin(0f, height))
        assertEquals(CurlOrigin.TOP_CORNER, PageCurlPhysics.detectDragOrigin(560f, height))
        assertEquals(CurlOrigin.MID_EDGE, PageCurlPhysics.detectDragOrigin(561f, height))
        assertEquals(CurlOrigin.MID_EDGE, PageCurlPhysics.detectDragOrigin(1000f, height))
        assertEquals(CurlOrigin.MID_EDGE, PageCurlPhysics.detectDragOrigin(1439f, height))
        assertEquals(CurlOrigin.BOTTOM_CORNER, PageCurlPhysics.detectDragOrigin(1440f, height))
        assertEquals(CurlOrigin.BOTTOM_CORNER, PageCurlPhysics.detectDragOrigin(2000f, height))

        // Out-of-bounds clamping & degenerate viewport safety
        assertEquals(CurlOrigin.TOP_CORNER, PageCurlPhysics.detectDragOrigin(-50f, height))
        assertEquals(CurlOrigin.BOTTOM_CORNER, PageCurlPhysics.detectDragOrigin(2500f, height))
        assertEquals(CurlOrigin.MID_EDGE, PageCurlPhysics.detectDragOrigin(100f, 0f))
        assertEquals(CurlOrigin.MID_EDGE, PageCurlPhysics.detectDragOrigin(100f, -100f))
        assertEquals(CurlOrigin.MID_EDGE, PageCurlPhysics.detectDragOrigin(Float.NaN, height))
    }

    @Test
    fun resolveDragDirectionHandlesLtrRtlZeroAndNaN() {
        assertEquals(CurlDirection.FORWARD, PageCurlPhysics.resolveDragDirection(-12f, isRtl = false))
        assertEquals(CurlDirection.BACKWARD, PageCurlPhysics.resolveDragDirection(12f, isRtl = false))

        assertEquals(CurlDirection.FORWARD, PageCurlPhysics.resolveDragDirection(12f, isRtl = true))
        assertEquals(CurlDirection.BACKWARD, PageCurlPhysics.resolveDragDirection(-12f, isRtl = true))

        assertNull(PageCurlPhysics.resolveDragDirection(0f, isRtl = false))
        assertNull(PageCurlPhysics.resolveDragDirection(-0f, isRtl = true))
        assertNull(PageCurlPhysics.resolveDragDirection(Float.NaN, isRtl = false))
        assertNull(PageCurlPhysics.resolveDragDirection(Float.POSITIVE_INFINITY, isRtl = true))
    }

    @Test
    fun shouldCommitCurlRespectsProgressAndVelocityThresholdsAcrossLtrRtl() {
        // Progress strictly > 0.35f commits regardless of slow/zero velocity
        assertTrue(PageCurlPhysics.shouldCommitCurl(0.36f, 0f, CurlDirection.FORWARD, isRtl = false))
        assertTrue(PageCurlPhysics.shouldCommitCurl(0.36f, 0f, CurlDirection.BACKWARD, isRtl = true))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.35f, 0f, CurlDirection.FORWARD, isRtl = false))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.34f, 400f, CurlDirection.BACKWARD, isRtl = false))

        // Directional velocity >= 750f commits when progress > 0.03f
        assertTrue(PageCurlPhysics.shouldCommitCurl(0.05f, -750f, CurlDirection.FORWARD, isRtl = false))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.05f, -749f, CurlDirection.FORWARD, isRtl = false))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.05f, 1200f, CurlDirection.FORWARD, isRtl = false))

        assertTrue(PageCurlPhysics.shouldCommitCurl(0.05f, 750f, CurlDirection.BACKWARD, isRtl = false))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.05f, -1200f, CurlDirection.BACKWARD, isRtl = false))

        // RTL flips sign of forward vs backward flick
        assertTrue(PageCurlPhysics.shouldCommitCurl(0.05f, 800f, CurlDirection.FORWARD, isRtl = true))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.05f, -800f, CurlDirection.FORWARD, isRtl = true))
        assertTrue(PageCurlPhysics.shouldCommitCurl(0.05f, -800f, CurlDirection.BACKWARD, isRtl = true))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.05f, 800f, CurlDirection.BACKWARD, isRtl = true))

        // Tiny progress <= 0.03f must not commit even on fast flick
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.03f, -1500f, CurlDirection.FORWARD, isRtl = false))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0f, -2000f, CurlDirection.FORWARD, isRtl = false))

        // NaN & non-finite safety
        assertFalse(PageCurlPhysics.shouldCommitCurl(Float.NaN, -1500f, CurlDirection.FORWARD, isRtl = false))
        assertFalse(PageCurlPhysics.shouldCommitCurl(0.20f, Float.NaN, CurlDirection.FORWARD, isRtl = false))
        assertTrue(PageCurlPhysics.shouldCommitCurl(0.50f, Float.NaN, CurlDirection.FORWARD, isRtl = false))
    }

    @Test
    fun computeCurlStateMirrorsCleanlyBetweenLtrAndRtl() {
        val w = 1000f
        val h = 1600f
        val ltr = PageCurlPhysics.computeCurlState(
            startX = 900f,
            startY = 1400f,
            currentX = 500f,
            currentY = 1320f,
            viewportWidth = w,
            viewportHeight = h,
            direction = CurlDirection.FORWARD,
            origin = CurlOrigin.BOTTOM_CORNER,
            isRtl = false
        )
        val rtl = PageCurlPhysics.computeCurlState(
            startX = 100f,
            startY = 1400f,
            currentX = 500f,
            currentY = 1320f,
            viewportWidth = w,
            viewportHeight = h,
            direction = CurlDirection.FORWARD,
            origin = CurlOrigin.BOTTOM_CORNER,
            isRtl = true
        )

        assertTrue(ltr.isActive)
        assertTrue(rtl.isActive)
        assertEquals(ltr.progress, rtl.progress, 1e-5f)
        assertEquals(w - ltr.foldAxisX, rtl.foldAxisX, 1e-4f)
        assertEquals(w - ltr.fingerX, rtl.fingerX, 1e-4f)
        assertEquals(-ltr.foldAngleRad, rtl.foldAngleRad, 1e-5f)
        assertEquals(ltr.cylinderRadiusPx, rtl.cylinderRadiusPx, 1e-4f)
        assertTrue(ltr.cylinderRadiusPx in 80f..110f)
    }

    @Test
    fun computeFoldGeometryDistinguishesForwardAndBackwardModes() {
        val w = 1000f
        val h = 1600f
        val forwardState = PageCurlPhysics.computeProgrammaticState(
            progress = 0.30f,
            viewportWidth = w,
            viewportHeight = h,
            direction = CurlDirection.FORWARD,
            origin = CurlOrigin.BOTTOM_CORNER,
            isRtl = false
        )
        val forwardGeo = PageCurlPhysics.computeFoldGeometry(forwardState)
        assertTrue(forwardGeo.peelFrontIsCurrent)
        assertEquals(0.30f, forwardGeo.peelProgress, 1e-5f)
        assertTrue(forwardGeo.showFullBackfaceFlap)
        assertTrue(forwardGeo.normalX > 0f)
        assertTrue(forwardGeo.normalY > 0f)
        assertEquals(1f, forwardGeo.normalX * forwardGeo.normalX + forwardGeo.normalY * forwardGeo.normalY, 1e-5f)

        val backwardState = PageCurlPhysics.computeProgrammaticState(
            progress = 0.30f,
            viewportWidth = w,
            viewportHeight = h,
            direction = CurlDirection.BACKWARD,
            origin = CurlOrigin.BOTTOM_CORNER,
            isRtl = false
        )
        val backwardGeo = PageCurlPhysics.computeFoldGeometry(backwardState)
        assertFalse(backwardGeo.peelFrontIsCurrent)
        assertEquals(0.70f, backwardGeo.peelProgress, 1e-5f)
        assertFalse(backwardGeo.showFullBackfaceFlap)
        assertEquals(w * 0.30f, backwardGeo.foldOriginX, 1e-3f)
        assertTrue(backwardGeo.normalX > 0f)

        // RTL flips normalX direction toward left exposed side while keeping unit length
        val rtlBackwardState = PageCurlPhysics.computeProgrammaticState(
            progress = 0.30f,
            viewportWidth = w,
            viewportHeight = h,
            direction = CurlDirection.BACKWARD,
            origin = CurlOrigin.TOP_CORNER,
            isRtl = true
        )
        val rtlBackwardGeo = PageCurlPhysics.computeFoldGeometry(rtlBackwardState)
        assertFalse(rtlBackwardGeo.peelFrontIsCurrent)
        assertFalse(rtlBackwardGeo.showFullBackfaceFlap)
        assertEquals(w * 0.70f, rtlBackwardGeo.foldOriginX, 1e-3f)
        assertTrue(rtlBackwardGeo.normalX < 0f)
        assertTrue(rtlBackwardGeo.normalY < 0f)
    }

    @Test
    fun spineClampPreventsSpineDetachmentAcrossExtremeAnglesAndCorners() {
        val w = 1000f
        val h = 1800f

        // LTR: spine at x = 0; fold line near spine with extreme foldAngleRad must clamp safely
        for (axisX in listOf(0f, 5f, 40f, 250f, 500f, 950f)) {
            for (angle in listOf(-2.0f, -0.42f, 0.42f, 2.0f)) {
                val geo = PageCurlPhysics.computeFoldGeometry(
                    PageCurlState(
                        isActive = true,
                        direction = CurlDirection.FORWARD,
                        origin = CurlOrigin.BOTTOM_CORNER,
                        progress = 1f - (axisX / w),
                        foldAxisX = axisX,
                        foldAngleRad = angle,
                        viewportWidthPx = w,
                        viewportHeightPx = h,
                        isRtl = false
                    )
                )
                assertTrue("Angle exceeded 0.42 rad: ${geo.foldAngleRad}", abs(geo.foldAngleRad) <= 0.42001f)
                val xTop = geo.foldOriginX + geo.foldOriginY * tan(geo.foldAngleRad)
                val xBottom = geo.foldOriginX - (h - geo.foldOriginY) * tan(geo.foldAngleRad)
                assertTrue("LTR top detached from spine: $xTop", xTop >= -0.01f)
                assertTrue("LTR bottom detached from spine: $xBottom", xBottom >= -0.01f)
            }
        }

        // RTL: spine at x = w; fold line must never cross past x = w
        for (axisX in listOf(w, w - 5f, w - 40f, 750f, 500f, 50f)) {
            for (angle in listOf(-2.0f, -0.42f, 0.42f, 2.0f)) {
                val geo = PageCurlPhysics.computeFoldGeometry(
                    PageCurlState(
                        isActive = true,
                        direction = CurlDirection.FORWARD,
                        origin = CurlOrigin.TOP_CORNER,
                        progress = axisX / w,
                        foldAxisX = axisX,
                        foldAngleRad = angle,
                        viewportWidthPx = w,
                        viewportHeightPx = h,
                        isRtl = true
                    )
                )
                assertTrue("RTL angle exceeded 0.42 rad: ${geo.foldAngleRad}", abs(geo.foldAngleRad) <= 0.42001f)
                val slope = geo.normalY / geo.normalX
                val xTop = geo.foldOriginX - (0f - geo.foldOriginY) * slope
                val xBottom = geo.foldOriginX - (h - geo.foldOriginY) * slope
                assertTrue("RTL top detached from spine: $xTop", xTop <= w + 0.01f)
                assertTrue("RTL bottom detached from spine: $xBottom", xBottom <= w + 0.01f)
            }
        }
    }

    @Test
    fun zeroDragAndDegenerateViewportsProduceZeroNaNsAndValidCylinderRadius() {
        // Zero-pixel drag
        val zeroDrag = PageCurlPhysics.computeCurlState(
            startX = 950f,
            startY = 800f,
            currentX = 950f,
            currentY = 800f,
            viewportWidth = 1000f,
            viewportHeight = 1600f,
            direction = CurlDirection.FORWARD,
            origin = CurlOrigin.MID_EDGE,
            isRtl = false
        )
        assertEquals(0f, zeroDrag.progress, 1e-6f)
        assertEquals(0f, zeroDrag.foldAngleRad, 1e-6f)
        assertTrue(zeroDrag.cylinderRadiusPx >= 1f)
        assertNoNaN(zeroDrag)

        // Tiny viewport clamps cylinderRadiusPx >= 1f
        val tinyState = PageCurlPhysics.computeCurlState(
            startX = 4f,
            startY = 3f,
            currentX = 1f,
            currentY = 2f,
            viewportWidth = 4f,
            viewportHeight = 6f,
            direction = CurlDirection.FORWARD,
            origin = CurlOrigin.BOTTOM_CORNER,
            isRtl = false
        )
        assertTrue(tinyState.cylinderRadiusPx >= 1f)
        assertNoNaN(tinyState)
        val tinyGeo = PageCurlPhysics.computeFoldGeometry(tinyState)
        assertTrue(tinyGeo.cylinderRadiusPx >= 1f)
        assertNoNaN(tinyGeo)

        // Zero and NaN viewport / coordinates
        val degenerateState = PageCurlPhysics.computeCurlState(
            startX = Float.NaN,
            startY = Float.POSITIVE_INFINITY,
            currentX = Float.NEGATIVE_INFINITY,
            currentY = Float.NaN,
            viewportWidth = 0f,
            viewportHeight = -10f,
            direction = CurlDirection.FORWARD,
            origin = CurlOrigin.TOP_CORNER,
            isRtl = true
        )
        assertFalse(degenerateState.isActive)
        assertNoNaN(degenerateState)

        val degenerateGeo = PageCurlPhysics.computeFoldGeometry(
            PageCurlState(
                isActive = true,
                progress = Float.NaN,
                foldAxisX = Float.NaN,
                foldAngleRad = Float.POSITIVE_INFINITY,
                cylinderRadiusPx = Float.NaN,
                viewportWidthPx = 0f,
                viewportHeightPx = Float.NaN,
                isRtl = false
            )
        )
        assertTrue(degenerateGeo.cylinderRadiusPx >= 1f)
        assertNoNaN(degenerateGeo)
    }

    private fun assertNoNaN(state: PageCurlState) {
        assertTrue(state.progress.isFinite())
        assertTrue(state.fingerX.isFinite())
        assertTrue(state.fingerY.isFinite())
        assertTrue(state.foldAxisX.isFinite())
        assertTrue(state.foldAngleRad.isFinite())
        assertTrue(state.cylinderRadiusPx.isFinite())
        assertTrue(state.viewportWidthPx.isFinite())
        assertTrue(state.viewportHeightPx.isFinite())
    }

    private fun assertNoNaN(geo: PageCurlPhysics.CurlFoldGeometry) {
        assertTrue(geo.peelProgress.isFinite())
        assertTrue(geo.foldOriginX.isFinite())
        assertTrue(geo.foldOriginY.isFinite())
        assertTrue(geo.normalX.isFinite())
        assertTrue(geo.normalY.isFinite())
        assertTrue(geo.cylinderRadiusPx.isFinite())
        assertTrue(geo.foldAngleRad.isFinite())
    }
}
