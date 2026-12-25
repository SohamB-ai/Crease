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
 */
@Singleton
class VolumeKeyController @Inject constructor() {

    @Volatile
    private var isReaderActive: Boolean = false

    @Volatile
    private var isVolumeNavigationEnabled: Boolean = true

    private val _events = MutableSharedFlow<VolumeKeyAction>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<VolumeKeyAction> = _events.asSharedFlow()

    fun setReaderActive(active: Boolean) {
        isReaderActive = active
    }

    fun setVolumeNavigationEnabled(enabled: Boolean) {
        isVolumeNavigationEnabled = enabled
    }

    /**
     * Intercepts volume up/down events when the reader is active and volume navigation is enabled.
     * Consumes both ACTION_DOWN and ACTION_UP to suppress the system volume HUD.
     */
    fun onDispatchKeyEvent(keyCode: Int, action: Int, repeatCount: Int): Boolean {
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
}
