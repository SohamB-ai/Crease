package com.crease.reader.ui.reader.overlays

/**
 * Pure state machine for the Quick-Peek Scrubber ("Snap Back to Page X" pill).
 *
 * Captures [anchorPage] when the user begins scrubbing away from their current reading spot,
 * preserves that anchor across continuous scrubber drags, and dismisses cleanly either when
 * snapping back or when a manual page turn commits the new reading spot.
 */
data class QuickPeekState(
    val anchorPage: Int? = null,
    val peekPage: Int? = null
) {
    val isPillVisible: Boolean
        get() = anchorPage != null && peekPage != null && anchorPage != peekPage

    fun onScrubStart(currentPage: Int): QuickPeekState {
        val safeCurrent = currentPage.coerceAtLeast(0)
        return if (anchorPage == null) {
            copy(anchorPage = safeCurrent, peekPage = safeCurrent)
        } else {
            this
        }
    }

    fun onScrubToPage(currentPageBeforeScrub: Int, targetPage: Int): QuickPeekState {
        val safeTarget = targetPage.coerceAtLeast(0)
        val effectiveAnchor = anchorPage ?: currentPageBeforeScrub.coerceAtLeast(0)
        if (effectiveAnchor == safeTarget && anchorPage == null) {
            return QuickPeekState()
        }
        return QuickPeekState(
            anchorPage = effectiveAnchor,
            peekPage = safeTarget
        )
    }

    fun onScrubFinished(): QuickPeekState {
        return if (anchorPage != null && anchorPage == peekPage) {
            QuickPeekState()
        } else {
            this
        }
    }

    fun onSnapBack(): Pair<Int?, QuickPeekState> {
        return anchorPage to QuickPeekState()
    }

    fun onManualPageTurn(): QuickPeekState = QuickPeekState()

    fun clear(): QuickPeekState = QuickPeekState()
}
