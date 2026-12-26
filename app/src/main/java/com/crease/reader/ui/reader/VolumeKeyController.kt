package com.crease.reader.ui.reader

import android.view.KeyEvent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class VolumeKeyAction {
    NEXT,
    PREVIOUS
}

/**
 * Coordinates hardware volume-rocker interception between [com.crease.reader.MainActivity]
 * and the active reader screen without relying on Compose focus state.
 *
 * Uses an active session token so an exiting ReaderScreen cannot disable interception after
 * a new ReaderScreen instance has already acquired ownership.
 */
@Singleton
class VolumeKeyController @Inject constructor() {

    @Volatile
    private var activeSessionId: String? = null

    @Volatile
    private var isReaderActive: Boolean = false

    @Volatile
    private var isVolumeNavigationEnabled: Boolean = true

    private val _events = MutableSharedFlow<VolumeKeyAction>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<VolumeKeyAction> = _events.asSharedFlow()

    @Synchronized
    fun setReaderActive(active: Boolean, sessionId: String? = null) {
        if (active) {
            activeSessionId = sessionId
            isReaderActive = true
        } else if (sessionId == null || activeSessionId == null || activeSessionId == sessionId) {
            activeSessionId = null
            isReaderActive = false
        }
    }

    fun setVolumeNavigationEnabled(enabled: Boolean) {
        isVolumeNavigationEnabled = enabled
    }

    fun isIntercepting(): Boolean = isReaderActive && isVolumeNavigationEnabled

    /**
     * Intercepts volume up/down events when the reader is active and volume navigation is enabled.
     * Consumes both ACTION_DOWN and ACTION_UP to suppress the system volume HUD.
     */
    fun onKeyEvent(keyCode: Int, action: Int, repeatCount: Int): Boolean {
        if (!isReaderActive || !isVolumeNavigationEnabled) return false
        val mapped = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> VolumeKeyAction.NEXT
            KeyEvent.KEYCODE_VOLUME_UP -> VolumeKeyAction.PREVIOUS
            else -> return false
        }
        if (action == KeyEvent.ACTION_DOWN && (repeatCount == 0 || repeatCount % 2 == 0)) {
            _events.tryEmit(mapped)
        }
        return action == KeyEvent.ACTION_DOWN || action == KeyEvent.ACTION_UP
    }

    fun onDispatchKeyEvent(keyCode: Int, action: Int, repeatCount: Int): Boolean =
        onKeyEvent(keyCode = keyCode, action = action, repeatCount = repeatCount)
}
