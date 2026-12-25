package com.crease.reader.ui.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.crease.reader.domain.repository.ContinueReadingWidgetUpdater
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Triggers Glance widget updates whenever the active book or reading progress changes,
 * coalescing rapid updates cleanly on a background IO scope.
 */
@Singleton
class GlanceWidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context
) : ContinueReadingWidgetUpdater {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingJob: Job? = null

    override fun notifyLibraryChanged() {
        pendingJob?.cancel()
        pendingJob = scope.launch {
            delay(DEBOUNCE_MS)
            runCatching {
                ContinueReadingWidget().updateAll(context)
            }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 250L
    }
}
