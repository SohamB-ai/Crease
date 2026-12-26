package com.crease.reader.ui.reader

import android.app.NotificationManager
import com.crease.reader.engine.tactile.DndPolicyGateway
import com.crease.reader.engine.tactile.DndSanctuaryManager
import com.crease.reader.engine.tactile.SanctuaryEntryResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSessionCoordinatorTest {

    @Test
    fun overlappingReaderTransitionDoesNotClobberNewActiveSessionState() {
        val coordinator = ReaderSessionCoordinator()
        val volumeController = VolumeKeyController()
        val gateway = FakeGateway(currentFilter = NotificationManager.INTERRUPTION_FILTER_ALL)
        val dndManager = DndSanctuaryManager(gateway)

        val sessionA = "reader-session-a"
        val sessionB = "reader-session-b"

        // 1. Reader A opens and acquires shared hardware/window/DND ownership
        coordinator.acquire(sessionA)
        volumeController.setReaderActive(true, sessionA)
        assertEquals(
            SanctuaryEntryResult.ACTIVE,
            dndManager.enterSanctuary(autoDndEnabled = true, sessionId = sessionA)
        )
        assertTrue(coordinator.isOwner(sessionA))
        assertTrue(volumeController.isIntercepting())
        assertTrue(dndManager.isSanctuaryActive())

        // 2. User taps Glance widget to open Book B while Book A is still in its 180ms exit transition
        coordinator.acquire(sessionB)
        volumeController.setReaderActive(true, sessionB)
        assertEquals(
            SanctuaryEntryResult.ACTIVE,
            dndManager.enterSanctuary(autoDndEnabled = true, sessionId = sessionB)
        )

        // 3. Book A's DisposableEffect.onDispose / onCleared runs late
        assertFalse(coordinator.isOwner(sessionA))
        volumeController.setReaderActive(false, sessionA)
        assertFalse(dndManager.exitAndRestore(sessionA))
        assertFalse(coordinator.releaseIfOwner(sessionA))

        // Session B must remain active and un-clobbered
        assertTrue(coordinator.isOwner(sessionB))
        assertTrue(volumeController.isIntercepting())
        assertTrue(dndManager.isSanctuaryActive())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, gateway.currentFilter)

        // 4. When Session B exits normally, everything restores cleanly
        assertTrue(coordinator.isOwner(sessionB))
        volumeController.setReaderActive(false, sessionB)
        assertTrue(dndManager.exitAndRestore(sessionB))
        assertTrue(coordinator.releaseIfOwner(sessionB))
        assertFalse(volumeController.isIntercepting())
        assertFalse(dndManager.isSanctuaryActive())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, gateway.currentFilter)
    }

    private class FakeGateway(
        var currentFilter: Int
    ) : DndPolicyGateway {
        override fun isPolicyAccessGranted(): Boolean = true
        override fun getCurrentInterruptionFilter(): Int = currentFilter
        override fun setInterruptionFilter(filter: Int) {
            currentFilter = filter
        }
    }
}
