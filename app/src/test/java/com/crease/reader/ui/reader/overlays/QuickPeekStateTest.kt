package com.crease.reader.ui.reader.overlays

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPeekStateTest {

    @Test
    fun capturesAnchorOnFirstScrubAwayAndKeepsItAcrossContinuousDrags() {
        var state = QuickPeekState()
        assertFalse(state.isPillVisible)

        state = state.onScrubStart(currentPage = 83)
        assertFalse(state.isPillVisible)
        assertEquals(83, state.anchorPage)

        state = state.onScrubToPage(currentPageBeforeScrub = 83, targetPage = 50)
        assertTrue(state.isPillVisible)
        assertEquals(83, state.anchorPage)
        assertEquals(50, state.peekPage)

        state = state.onScrubToPage(currentPageBeforeScrub = 50, targetPage = 12)
        assertTrue(state.isPillVisible)
        assertEquals(83, state.anchorPage)
        assertEquals(12, state.peekPage)
    }

    @Test
    fun scrubbingWithoutExplicitStartStillCapturesAnchor() {
        val state = QuickPeekState().onScrubToPage(currentPageBeforeScrub = 40, targetPage = 9)
        assertTrue(state.isPillVisible)
        assertEquals(40, state.anchorPage)
        assertEquals(9, state.peekPage)
    }

    @Test
    fun scrubbingBackToAnchorHidesAndClearsOnFinish() {
        var state = QuickPeekState()
            .onScrubStart(currentPage = 25)
            .onScrubToPage(currentPageBeforeScrub = 25, targetPage = 5)
        assertTrue(state.isPillVisible)

        state = state.onScrubToPage(currentPageBeforeScrub = 5, targetPage = 25)
        assertFalse(state.isPillVisible)

        val finished = state.onScrubFinished()
        assertFalse(finished.isPillVisible)
        assertNull(finished.anchorPage)
        assertNull(finished.peekPage)
    }

    @Test
    fun snapBackReturnsAnchorPageAndDismissesPill() {
        val peeking = QuickPeekState()
            .onScrubStart(currentPage = 110)
            .onScrubToPage(currentPageBeforeScrub = 110, targetPage = 18)
            .onScrubFinished()
        assertTrue(peeking.isPillVisible)

        val (anchor, nextState) = peeking.onSnapBack()
        assertEquals(110, anchor)
        assertFalse(nextState.isPillVisible)
        assertNull(nextState.anchorPage)
    }

    @Test
    fun manualPageTurnCommitsNewSpotAndDismissesPill() {
        val peeking = QuickPeekState()
            .onScrubStart(currentPage = 60)
            .onScrubToPage(currentPageBeforeScrub = 60, targetPage = 14)
        assertTrue(peeking.isPillVisible)

        val committed = peeking.onManualPageTurn()
        assertFalse(committed.isPillVisible)
        assertNull(committed.anchorPage)
        assertNull(committed.peekPage)
    }
}
