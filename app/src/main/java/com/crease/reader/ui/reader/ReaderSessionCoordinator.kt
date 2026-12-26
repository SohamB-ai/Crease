package com.crease.reader.ui.reader

import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the currently active ReaderScreen session ID so an exiting ReaderScreen's
 * `onDispose` / `onCleared` hooks cannot clobber shared Activity/Window/DND/Volume
 * state after a new ReaderScreen instance (e.g. via widget deep-link) takes ownership.
 */
@Singleton
class ReaderSessionCoordinator @Inject constructor() {
    private val activeSessionId = AtomicReference<String?>(null)

    fun acquire(sessionId: String) {
        activeSessionId.set(sessionId)
    }

    fun isOwner(sessionId: String): Boolean = activeSessionId.get() == sessionId

    fun releaseIfOwner(sessionId: String): Boolean =
        activeSessionId.compareAndSet(sessionId, null)

    fun currentSessionId(): String? = activeSessionId.get()
}
