package com.crease.reader.domain.engine

import android.graphics.Bitmap
import android.net.Uri

/**
 * Parameters for rendering a single document page to a target viewport width.
 */
data class PageRenderRequest(
    val pageIndex: Int,
    val targetWidthPx: Int,
    val applyAutoCrop: Boolean = true,
    val bitmapConfig: Bitmap.Config = Bitmap.Config.ARGB_8888,
    val prefetchNeighbors: Boolean = true
)

/**
 * Abstraction over local document rendering backends (PDF in v1; CBZ/EPUB in v2).
 */
interface DocumentEngine {
    suspend fun open(uri: Uri)
    suspend fun getPageCount(): Int

    /**
     * Returns the page aspect ratio as `width / height` (> 0f).
     */
    suspend fun getPageAspectRatio(pageIndex: Int): Float

    suspend fun renderPage(request: PageRenderRequest): Bitmap
    suspend fun close()
}
