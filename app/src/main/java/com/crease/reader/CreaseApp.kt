package com.crease.reader

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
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

        val isLegacyRunningCritical =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                level == LEGACY_TRIM_MEMORY_RUNNING_CRITICAL
        val isLegacyRunningModerateOrLow =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                (level == LEGACY_TRIM_MEMORY_RUNNING_MODERATE || level == LEGACY_TRIM_MEMORY_RUNNING_LOW)

        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || isLegacyRunningCritical -> {
                pageBitmapLruCache.evictAll()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || isLegacyRunningModerateOrLow -> {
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

    private companion object {
        // Numeric values from ComponentCallbacks2 for API 29-33 before API 34 deprecation.
        const val LEGACY_TRIM_MEMORY_RUNNING_MODERATE = 5
        const val LEGACY_TRIM_MEMORY_RUNNING_LOW = 10
        const val LEGACY_TRIM_MEMORY_RUNNING_CRITICAL = 15
    }
}
