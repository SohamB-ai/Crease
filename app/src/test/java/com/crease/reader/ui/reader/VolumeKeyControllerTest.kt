package com.crease.reader.ui.reader

import android.view.KeyEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VolumeKeyControllerTest {

    @Test
    fun interceptsVolumeKeysOnlyWhenReaderIsActiveAndEnabled() = runTest {
        val controller = VolumeKeyController()
        val emitted = mutableListOf<VolumeKeyAction>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            controller.events.take(2).toList(emitted)
        }

        // Inactive reader -> ignored
        assertFalse(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_DOWN, 0))
        assertFalse(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_UP, 0))

        // Active reader, enabled -> intercepts & consumes DOWN + UP, ignores non-volume keys
        controller.setReaderActive(true, "session-1")
        controller.setVolumeNavigationEnabled(true)

        assertFalse(controller.onKeyEvent(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN, 0))
        assertTrue(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_DOWN, 0))
        assertTrue(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_UP, 0))
        assertTrue(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN, 0))
        assertTrue(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_UP, 0))

        assertEquals(listOf(VolumeKeyAction.NEXT, VolumeKeyAction.PREVIOUS), emitted)

        // Setting disabled -> passes volume keys back to Android system
        controller.setVolumeNavigationEnabled(false)
        assertFalse(controller.onKeyEvent(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_DOWN, 0))

        // Stale session cannot deactivate newer session
        controller.setVolumeNavigationEnabled(true)
        controller.setReaderActive(true, "session-2")
        controller.setReaderActive(false, "session-1")
        assertTrue(controller.isIntercepting())

        controller.setReaderActive(false, "session-2")
        assertFalse(controller.isIntercepting())

        collectJob.cancel()
    }
}
