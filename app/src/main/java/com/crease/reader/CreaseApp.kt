package com.crease.reader

import android.app.Application
import android.content.ComponentCallbacks2
import com.crease.reader.engine.pdf.PageBitmapLruCache
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point for Crease, configuring Hilt DI and memory-pressure cache trimming.
 */
@HiltAndroidApp
class CreaseApp : Application() {

    @Inject
    lateinit var pageBitmapLruCache: PageBitmapLruCache

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::pageBitmapLruCache.isInitialized) return

        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                pageBitmapLruCache.evictAll()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                pageBitmapLruCache.trimToHalf()
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::pageBitmapLruCache.isInitialized) {
            pageBitmapLruCache.evictAll()
        }
    }
}
