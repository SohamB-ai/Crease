package com.crease.reader.engine.visual.craft

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import kotlin.math.min

/**
 * Physical edge where the bound book spine gutter rests.
 */
enum class SpineEdge {
    LEFT,
    RIGHT,
    NONE
}

/**
 * Pure-Kotlin spine geometry & theme-adaptive gutter shadow specification.
 */
object SpineShadowSpec {
    const val GUTTER_WIDTH_DP = 26f
    const val MAX_WIDTH_FRACTION = 0.08f

    private val LightWarmSpineTint = Color(0xFF261E16)
    private val DarkNightSpineTint = Color(0xFF000000)

    /**
     * Resolves the physical binding spine edge for [mode].
     */
    fun resolveSpineEdge(mode: ReadingMode): SpineEdge = when (mode) {
        ReadingMode.BOOK -> SpineEdge.LEFT
        ReadingMode.MANGA -> SpineEdge.RIGHT
        ReadingMode.MANHWA -> SpineEdge.NONE
    }

    /**
     * Returns normalized `[0f..1f]` multi-stop gradient colors ordered from left-to-right
     * across the gutter strip for [edge] and [activeTheme].
     */
    internal fun buildColorStops(
        edge: SpineEdge,
        activeTheme: ReaderTheme
    ): Array<Pair<Float, Color>> {
        if (edge == SpineEdge.NONE) return emptyArray()

        val baseStops = if (activeTheme == ReaderTheme.OLED_CHARCOAL) {
            arrayOf(
                0.00f to DarkNightSpineTint.copy(alpha = 0.48f),
                0.15f to DarkNightSpineTint.copy(alpha = 0.28f),
                0.42f to DarkNightSpineTint.copy(alpha = 0.10f),
                0.75f to DarkNightSpineTint.copy(alpha = 0.02f),
                1.00f to Color.Transparent
            )
        } else {
            val maxAlphaScale = if (activeTheme == ReaderTheme.ORIGINAL) 0.85f else 1f
            arrayOf(
                0.00f to LightWarmSpineTint.copy(alpha = 0.16f * maxAlphaScale),
                0.14f to LightWarmSpineTint.copy(alpha = 0.095f * maxAlphaScale),
                0.40f to LightWarmSpineTint.copy(alpha = 0.038f * maxAlphaScale),
                0.74f to LightWarmSpineTint.copy(alpha = 0.01f * maxAlphaScale),
                1.00f to Color.Transparent
            )
        }

        return if (edge == SpineEdge.LEFT) {
            baseStops
        } else {
            Array(baseStops.size) { index ->
                val mirrored = baseStops[baseStops.lastIndex - index]
                (1f - mirrored.first) to mirrored.second
            }
        }
    }
}

/**
 * Draws a subtle multi-stop physical binding gutter shadow along the spine edge
 * (LEFT for [ReadingMode.BOOK], RIGHT for [ReadingMode.MANGA], omitted for [ReadingMode.MANHWA]).
 * Adapts stop tints cleanly between light paper themes and [ReaderTheme.OLED_CHARCOAL] while
 * caching the gradient brush inside [drawWithCache] so zero per-frame allocations occur.
 */
@Composable
fun SpineShadowOverlay(
    readingMode: ReadingMode,
    activeTheme: ReaderTheme,
    modifier: Modifier = Modifier
) {
    val spineEdge = SpineShadowSpec.resolveSpineEdge(readingMode)
    if (spineEdge == SpineEdge.NONE) return

    val density = LocalDensity.current
    val maxGutterPx = with(density) { SpineShadowSpec.GUTTER_WIDTH_DP.dp.toPx() }
    val stops = remember(spineEdge, activeTheme) {
        SpineShadowSpec.buildColorStops(edge = spineEdge, activeTheme = activeTheme)
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val gutterWidth = min(maxGutterPx, size.width * SpineShadowSpec.MAX_WIDTH_FRACTION)
                if (gutterWidth <= 0f || size.height <= 0f || stops.isEmpty()) {
                    onDrawBehind { }
                } else {
                    val startX = if (spineEdge == SpineEdge.LEFT) 0f else size.width - gutterWidth
                    val brush = Brush.horizontalGradient(
                        *stops,
                        startX = startX,
                        endX = startX + gutterWidth
                    )
                    val topLeft = Offset(startX, 0f)
                    val stripSize = Size(gutterWidth, size.height)
                    onDrawBehind {
                        drawRect(
                            brush = brush,
                            topLeft = topLeft,
                            size = stripSize
                        )
                    }
                }
            }
    )
}
