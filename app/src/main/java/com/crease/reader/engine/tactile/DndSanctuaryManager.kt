package com.crease.reader.engine.tactile

import android.app.NotificationManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstracts Android [NotificationManager] interruption-filter calls so [DndSanctuaryManager]
 * remains unit-testable on JVM without Android framework mocks.
 */
interface DndPolicyGateway {
    fun isPolicyAccessGranted(): Boolean
    fun getCurrentInterruptionFilter(): Int
    fun setInterruptionFilter(filter: Int)
}

/**
 * Production [DndPolicyGateway] backed directly by Android [NotificationManager].
 */
@Singleton
class AndroidDndPolicyGateway @Inject constructor(
    @ApplicationContext private val context: Context
) : DndPolicyGateway {

    private val notificationManager: NotificationManager? by lazy {
        runCatching { context.getSystemService(NotificationManager::class.java) }.getOrNull()
    }

    override fun isPolicyAccessGranted(): Boolean =
        runCatching { notificationManager?.isNotificationPolicyAccessGranted == true }
            .getOrDefault(false)

    override fun getCurrentInterruptionFilter(): Int =
        runCatching {
            notificationManager?.currentInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_ALL
        }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)

    override fun setInterruptionFilter(filter: Int) {
        notificationManager?.setInterruptionFilter(filter)
    }
}

/**
 * Outcome of attempting to enter Reading Sanctuary DND mode.
 */
enum class SanctuaryEntryResult {
    ACTIVE,
    DISABLED,
    PERMISSION_REQUIRED
}

/**
 * Manages Reading Sanctuary (Auto-DND) using [NotificationManager] with zero background services.
 *
 * Saves the caller's prior interruption filter upon entering Reading Sanctuary, switches to
 * [NotificationManager.INTERRUPTION_FILTER_PRIORITY], and restores the exact saved filter on
 * pause or disposal (idempotently).
 */
@Singleton
class DndSanctuaryManager @Inject constructor(
    private val gateway: DndPolicyGateway
) {
    private val lock = Any()
    private var savedInterruptionFilter: Int? = null
    private var isSanctuaryApplied: Boolean = false
    private var ownerSessionId: String? = null

    fun isPolicyAccessGranted(): Boolean = gateway.isPolicyAccessGranted()

    fun isSanctuaryActive(): Boolean = synchronized(lock) { isSanctuaryApplied }

    internal fun savedFilterOrNull(): Int? = synchronized(lock) { savedInterruptionFilter }

    /**
     * Activates Priority-only Do Not Disturb when [autoDndEnabled] is true and policy access
     * is granted. If [autoDndEnabled] is false while sanctuary is active, restores the prior
     * interruption filter immediately.
     */
    fun enterSanctuary(
        autoDndEnabled: Boolean,
        sessionId: String? = null
    ): SanctuaryEntryResult = synchronized(lock) {
        if (!autoDndEnabled) {
            if (sessionId == null || ownerSessionId == null || ownerSessionId == sessionId) {
                restoreLocked()
            }
            return@synchronized SanctuaryEntryResult.DISABLED
        }
        if (!gateway.isPolicyAccessGranted()) {
            savedInterruptionFilter = null
            isSanctuaryApplied = false
            ownerSessionId = null
            return@synchronized SanctuaryEntryResult.PERMISSION_REQUIRED
        }
        if (isSanctuaryApplied) {
            if (sessionId != null) {
                ownerSessionId = sessionId
            }
            return@synchronized SanctuaryEntryResult.ACTIVE
        }

        val priorFilter = runCatching { gateway.getCurrentInterruptionFilter() }
            .getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)

        return@synchronized try {
            savedInterruptionFilter = priorFilter
            if (priorFilter != SANCTUARY_INTERRUPTION_FILTER) {
                gateway.setInterruptionFilter(SANCTUARY_INTERRUPTION_FILTER)
            }
            isSanctuaryApplied = true
            ownerSessionId = sessionId
            SanctuaryEntryResult.ACTIVE
        } catch (_: SecurityException) {
            savedInterruptionFilter = null
            isSanctuaryApplied = false
            ownerSessionId = null
            SanctuaryEntryResult.PERMISSION_REQUIRED
        } catch (_: Throwable) {
            savedInterruptionFilter = null
            isSanctuaryApplied = false
            ownerSessionId = null
            SanctuaryEntryResult.DISABLED
        }
    }

    /**
     * Restores the previously saved interruption filter if Reading Sanctuary is active
     * and owned by [sessionId] (or when [sessionId] is null).
     * Safe and idempotent when invoked repeatedly from both `ON_PAUSE` and `onDispose`.
     */
    fun exitAndRestore(sessionId: String? = null): Boolean = synchronized(lock) {
        if (sessionId != null && ownerSessionId != null && ownerSessionId != sessionId) {
            return@synchronized false
        }
        restoreLocked()
    }

    private fun restoreLocked(): Boolean {
        if (!isSanctuaryApplied) {
            savedInterruptionFilter = null
            ownerSessionId = null
            return false
        }
        val filterToRestore = savedInterruptionFilter
        isSanctuaryApplied = false
        savedInterruptionFilter = null
        ownerSessionId = null

        if (filterToRestore != null && gateway.isPolicyAccessGranted()) {
            runCatching {
                gateway.setInterruptionFilter(filterToRestore)
            }
        }
        return true
    }

    companion object {
        const val SANCTUARY_INTERRUPTION_FILTER: Int = NotificationManager.INTERRUPTION_FILTER_PRIORITY
    }
}
