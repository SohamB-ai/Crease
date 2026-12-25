package com.crease.reader.domain.repository

/**
 * Notifies home-screen widgets whenever the active book or reading progress changes.
 */
interface ContinueReadingWidgetUpdater {
    fun notifyLibraryChanged()
}
