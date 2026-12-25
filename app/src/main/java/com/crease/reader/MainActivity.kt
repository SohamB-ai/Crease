package com.crease.reader

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.crease.reader.ui.navigation.CreaseNavHost
import com.crease.reader.ui.reader.VolumeKeyController
import com.crease.reader.ui.theme.CreaseTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Single-activity Compose host for Crease.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var volumeKeyController: VolumeKeyController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CreaseTheme {
                CreaseNavHost()
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::volumeKeyController.isInitialized &&
            volumeKeyController.onDispatchKeyEvent(
                keyCode = event.keyCode,
                action = event.action,
                repeatCount = event.repeatCount
            )
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
