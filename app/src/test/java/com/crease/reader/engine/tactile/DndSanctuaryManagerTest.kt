package com.crease.reader.engine.tactile

import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DndSanctuaryManagerTest {

    @Test
    fun requiresPermissionWhenPolicyAccessNotGranted() {
        val gateway = FakeDndPolicyGateway(
            granted = false,
            currentFilter = NotificationManager.INTERRUPTION_FILTER_ALL
        )
        val manager = DndSanctuaryManager(gateway)

        val result = manager.enterSanctuary(autoDndEnabled = true)

        assertEquals(SanctuaryEntryResult.PERMISSION_REQUIRED, result)
        assertFalse(manager.isSanctuaryActive())
        assertTrue(gateway.writtenFilters.isEmpty())
    }

    @Test
    fun savesPriorFilterSwitchesToPriorityAndRestoresOnExitIdempotently() {
        val gateway = FakeDndPolicyGateway(
            granted = true,
            currentFilter = NotificationManager.INTERRUPTION_FILTER_ALARMS
        )
        val manager = DndSanctuaryManager(gateway)

        val entry = manager.enterSanctuary(autoDndEnabled = true)
        assertEquals(SanctuaryEntryResult.ACTIVE, entry)
        assertTrue(manager.isSanctuaryActive())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, manager.savedFilterOrNull())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, gateway.currentFilter)

        // Re-entering while active must NOT overwrite saved filter with PRIORITY
        val reEntry = manager.enterSanctuary(autoDndEnabled = true)
        assertEquals(SanctuaryEntryResult.ACTIVE, reEntry)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, manager.savedFilterOrNull())

        // First restore (e.g. ON_PAUSE) restores prior ALARMS filter
        assertTrue(manager.exitAndRestore())
        assertFalse(manager.isSanctuaryActive())
        assertNull(manager.savedFilterOrNull())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, gateway.currentFilter)

        // Second restore (e.g. DisposableEffect.onDispose) is a safe no-op
        assertFalse(manager.exitAndRestore())
        assertEquals(
            listOf(
                NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                NotificationManager.INTERRUPTION_FILTER_ALARMS
            ),
            gateway.writtenFilters
        )
    }

    @Test
    fun disablingAutoDndWhileActiveImmediatelyRestoresSavedFilter() {
        val gateway = FakeDndPolicyGateway(
            granted = true,
            currentFilter = NotificationManager.INTERRUPTION_FILTER_ALL
        )
        val manager = DndSanctuaryManager(gateway)

        assertEquals(SanctuaryEntryResult.ACTIVE, manager.enterSanctuary(autoDndEnabled = true))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, gateway.currentFilter)

        assertEquals(SanctuaryEntryResult.DISABLED, manager.enterSanctuary(autoDndEnabled = false))
        assertFalse(manager.isSanctuaryActive())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, gateway.currentFilter)
    }

    @Test
    fun securityExceptionDuringSwitchResetsStateCleanly() {
        val gateway = FakeDndPolicyGateway(
            granted = true,
            currentFilter = NotificationManager.INTERRUPTION_FILTER_ALL,
            throwSecurityOnSet = true
        )
        val manager = DndSanctuaryManager(gateway)

        assertEquals(SanctuaryEntryResult.PERMISSION_REQUIRED, manager.enterSanctuary(autoDndEnabled = true))
        assertFalse(manager.isSanctuaryActive())
        assertNull(manager.savedFilterOrNull())
    }

    private class FakeDndPolicyGateway(
        var granted: Boolean,
        var currentFilter: Int,
        var throwSecurityOnSet: Boolean = false
    ) : DndPolicyGateway {
        val writtenFilters = mutableListOf<Int>()

        override fun isPolicyAccessGranted(): Boolean = granted

        override fun getCurrentInterruptionFilter(): Int = currentFilter

        override fun setInterruptionFilter(filter: Int) {
            if (throwSecurityOnSet) {
                throw SecurityException("Policy access revoked")
            }
            writtenFilters.add(filter)
            currentFilter = filter
        }
    }
}
