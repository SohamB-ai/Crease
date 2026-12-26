package com.crease.reader

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.ui.navigation.CreaseNavHost
import com.crease.reader.ui.reader.VolumeKeyController
import com.crease.reader.ui.theme.CreaseTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Single-activity Compose host for Crease, supporting 1-tap widget deep-links directly to Reader.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var volumeKeyController: VolumeKeyController

    @Inject
    lateinit var preferencesDataStore: ReaderPreferencesDataStore

    private var pendingDeepLinkBookId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingDeepLinkBookId = extractDeepLinkBookId(intent)
        enableEdgeToEdge()
        setContent {
            val prefs by preferencesDataStore.preferences.collectAsStateWithLifecycle(
                initialValue = ReaderPreferences()
            )
            val isAppDarkTheme = prefs.appUiDarkMode ?: isSystemInDarkTheme()
            CreaseTheme(darkTheme = isAppDarkTheme) {
                CreaseNavHost(
                    isAppDarkTheme = isAppDarkTheme,
                    deepLinkBookId = pendingDeepLinkBookId,
                    onDeepLinkConsumed = { pendingDeepLinkBookId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val bookId = extractDeepLinkBookId(intent)
        if (bookId != null) {
            pendingDeepLinkBookId = bookId
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (::volumeKeyController.isInitialized &&
            event != null &&
            volumeKeyController.onKeyEvent(
                keyCode = keyCode,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = event.repeatCount
            )
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (::volumeKeyController.isInitialized &&
            event != null &&
            volumeKeyController.onKeyEvent(
                keyCode = keyCode,
                action = KeyEvent.ACTION_UP,
                repeatCount = event.repeatCount
            )
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun extractDeepLinkBookId(intent: Intent?): String? =
        intent?.getStringExtra(EXTRA_OPEN_BOOK_ID)?.takeIf { it.isNotBlank() }

    companion object {
        const val EXTRA_OPEN_BOOK_ID = "com.crease.reader.extra.OPEN_BOOK_ID"
    }
}
