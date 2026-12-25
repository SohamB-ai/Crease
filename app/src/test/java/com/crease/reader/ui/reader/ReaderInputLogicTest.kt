package com.crease.reader.ui.reader

import com.crease.reader.domain.model.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderInputLogicTest {

    @Test
    fun resolvesLeftCenterRightTapZonesUsing30_40_30Split() {
        val width = 1000f
        assertEquals(TapZone.LEFT, ReaderInputLogic.resolveTapZone(0f, width))
        assertEquals(TapZone.LEFT, ReaderInputLogic.resolveTapZone(299f, width))
        assertEquals(TapZone.CENTER, ReaderInputLogic.resolveTapZone(300f, width))
        assertEquals(TapZone.CENTER, ReaderInputLogic.resolveTapZone(500f, width))
        assertEquals(TapZone.CENTER, ReaderInputLogic.resolveTapZone(700f, width))
        assertEquals(TapZone.RIGHT, ReaderInputLogic.resolveTapZone(701f, width))
        assertEquals(TapZone.RIGHT, ReaderInputLogic.resolveTapZone(1000f, width))
        assertEquals(TapZone.CENTER, ReaderInputLogic.resolveTapZone(100f, 0f))
    }

    @Test
    fun resolvesBookModeTapActions() {
        assertEquals(
            ReaderTapAction.NEXT_PAGE,
            ReaderInputLogic.resolveTapAction(TapZone.RIGHT, ReadingMode.BOOK, oneHandedRightTapNext = false)
        )
        assertEquals(
            ReaderTapAction.PREVIOUS_PAGE,
            ReaderInputLogic.resolveTapAction(TapZone.LEFT, ReadingMode.BOOK, oneHandedRightTapNext = false)
        )
        assertEquals(
            ReaderTapAction.TOGGLE_HUD,
            ReaderInputLogic.resolveTapAction(TapZone.CENTER, ReadingMode.BOOK, oneHandedRightTapNext = false)
        )
    }

    @Test
    fun resolvesMangaModeTapActionsWithAndWithoutOneHandedOverride() {
        // Default RTL Manga: Left = Next, Right = Prev
        assertEquals(
            ReaderTapAction.NEXT_PAGE,
            ReaderInputLogic.resolveTapAction(TapZone.LEFT, ReadingMode.MANGA, oneHandedRightTapNext = false)
        )
        assertEquals(
            ReaderTapAction.PREVIOUS_PAGE,
            ReaderInputLogic.resolveTapAction(TapZone.RIGHT, ReadingMode.MANGA, oneHandedRightTapNext = false)
        )

        // One-handed override: Right = Next, Left = Prev
        assertEquals(
            ReaderTapAction.NEXT_PAGE,
            ReaderInputLogic.resolveTapAction(TapZone.RIGHT, ReadingMode.MANGA, oneHandedRightTapNext = true)
        )
        assertEquals(
            ReaderTapAction.PREVIOUS_PAGE,
            ReaderInputLogic.resolveTapAction(TapZone.LEFT, ReadingMode.MANGA, oneHandedRightTapNext = true)
        )
    }

    @Test
    fun resolvesManhwaModeTapActions() {
        assertEquals(
            ReaderTapAction.SCROLL_DOWN,
            ReaderInputLogic.resolveTapAction(TapZone.RIGHT, ReadingMode.MANHWA, oneHandedRightTapNext = false)
        )
        assertEquals(
            ReaderTapAction.SCROLL_UP,
            ReaderInputLogic.resolveTapAction(TapZone.LEFT, ReadingMode.MANHWA, oneHandedRightTapNext = false)
        )
        assertEquals(
            ReaderTapAction.TOGGLE_HUD,
            ReaderInputLogic.resolveTapAction(TapZone.CENTER, ReadingMode.MANHWA, oneHandedRightTapNext = true)
        )
    }

    @Test
    fun clampsZoomScaleAndDoubleTapTargets() {
        assertEquals(1.0f, ReaderInputLogic.clampZoomScale(0.4f), 0.0001f)
        assertEquals(2.25f, ReaderInputLogic.clampZoomScale(2.25f), 0.0001f)
        assertEquals(3.0f, ReaderInputLogic.clampZoomScale(5.0f), 0.0001f)

        assertFalse(ReaderInputLogic.isZoomed(1.0f))
        assertFalse(ReaderInputLogic.isZoomed(1.01f))
        assertTrue(ReaderInputLogic.isZoomed(1.02f))

        assertEquals(2.0f, ReaderInputLogic.nextDoubleTapScale(1.0f, ReadingMode.BOOK), 0.0001f)
        assertEquals(2.0f, ReaderInputLogic.nextDoubleTapScale(1.0f, ReadingMode.MANGA), 0.0001f)
        assertEquals(1.8f, ReaderInputLogic.nextDoubleTapScale(1.0f, ReadingMode.MANHWA), 0.0001f)
        assertEquals(1.0f, ReaderInputLogic.nextDoubleTapScale(1.8f, ReadingMode.MANHWA), 0.0001f)
        assertEquals(1.0f, ReaderInputLogic.nextDoubleTapScale(2.5f, ReadingMode.BOOK), 0.0001f)
    }

    @Test
    fun clampsPanOffsetToZoomedBounds() {
        assertEquals(
            0f to 0f,
            ReaderInputLogic.clampPanOffset(120f, -80f, scale = 1.0f, containerWidth = 1000f, containerHeight = 2000f)
        )

        // At 2x zoom on 1000x2000, maxX = 500, maxY = 1000
        val (clampedX, clampedY) = ReaderInputLogic.clampPanOffset(
            offsetX = 900f,
            offsetY = -1500f,
            scale = 2.0f,
            containerWidth = 1000f,
            containerHeight = 2000f
        )
        assertEquals(500f, clampedX, 0.001f)
        assertEquals(-1000f, clampedY, 0.001f)
    }
}
