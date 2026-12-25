package com.crease.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.crease.reader.ui.navigation.CreaseNavHost
import com.crease.reader.ui.theme.CreaseTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity Compose host for Crease.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CreaseTheme {
                CreaseNavHost()
            }
        }
    }
}
