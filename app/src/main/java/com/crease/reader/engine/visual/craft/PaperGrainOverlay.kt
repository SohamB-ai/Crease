package com.crease.reader.engine.visual.craft

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin specification and deterministic procedural tile generator for subtle tactile
 * paper-fiber grain rendered over paged Book and Manga canvases.
 */
object PaperGrainSpec {
    const val TILE_SIZE_PX = 256
    const val MIN_OPACITY = 0f
    const val MAX_OPACITY = 0.08f
    const val DEFAULT_OPACITY = 0.04f
    const val OLED_CHARCOAL_SCALE = 0.45f

    /**
     * Resolves the effective draw opacity for the paper grain overlay.
     *
     * Suppresses grain completely in [ReadingMode.MANHWA] (full-bleed vertical art), guards
     * against `NaN` or non-positive values, clamps to `[0f, 0.08f]`, and softens intensity
     * in [ReaderTheme.OLED_CHARCOAL] so dark pages stay crisp without digital noise.
     */
    fun effectiveOpacity(
        requestedOpacity: Float,
        activeTheme: ReaderTheme,
        readingMode: ReadingMode
    ): Float {
        if (readingMode == ReadingMode.MANHWA) return 0f
        if (requestedOpacity.isNaN() || requestedOpacity <= MIN_OPACITY) return 0f
        val clamped = requestedOpacity.coerceIn(MIN_OPACITY, MAX_OPACITY)
        return if (activeTheme == ReaderTheme.OLED_CHARCOAL) {
            clamped * OLED_CHARCOAL_SCALE
        } else {
            clamped
        }
    }

    /**
     * Generates a seamless, deterministic ARGB_8888 [IntArray] of warm paper-fiber tooth
     * and cellulose micro-fibers using toroidal wrap-around coordinates so tiling never shows seams.
     */
    fun generateTilePixels(
        sizePx: Int = TILE_SIZE_PX,
        seed: Int = 1337
    ): IntArray {
        require(sizePx > 0) { "Tile size must be positive, got $sizePx" }

        val pixels = IntArray(sizePx * sizePx)
        val invSize = 1f / sizePx.toFloat()
        val midSeed = seed xor 0x5A5A5A5A
        val fineSeed = seed xor 0x3C6EF372

        for (y in 0 until sizePx) {
            val v = y * invSize
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                val u = x * invSize
                val coarse = periodicValueNoise(u = u, v = v, period = 16, seed = seed)
                val mid = periodicValueNoise(u = u, v = v, period = 48, seed = midSeed)
                val fine = hashToUnitFloat(x = x, y = y, seed = fineSeed)

                val tone = (coarse * 0.25f + mid * 0.30f + fine * 0.45f).coerceIn(0f, 1f)
                val r = (86f + tone * 164f).roundToInt().coerceIn(0, 255)
                val g = (68f + tone * 174f).roundToInt().coerceIn(0, 255)
                val b = (50f + tone * 178f).roundToInt().coerceIn(0, 255)

                val contrast = abs(tone - 0.5f) * 2f
                val alpha = (48f + contrast * 155f + fine * 35f).roundToInt().coerceIn(24, 240)

                pixels[rowOffset + x] = packArgb(alpha, r, g, b)
            }
        }

        // Overlay short toroidal cellulose fibers that wrap seamlessly across tile edges
        val rng = Random(seed)
        val fiberCount = ((sizePx * sizePx) / 240).coerceAtLeast(1)
        repeat(fiberCount) {
            var fx = rng.nextFloat() * sizePx
            var fy = rng.nextFloat() * sizePx
            var angle = rng.nextFloat() * (2f * PI.toFloat())
            val length = 5 + rng.nextInt(11)
            val bend = (rng.nextFloat() - 0.5f) * 0.14f
            val isDarkFiber = rng.nextFloat() < 0.65f
            val fiberR = if (isDarkFiber) 72 else 252
            val fiberG = if (isDarkFiber) 56 else 246
            val fiberB = if (isDarkFiber) 40 else 232
            val peakWeight = 0.35f + rng.nextFloat() * 0.35f
            val fiberTargetAlpha = 155 + rng.nextInt(75)

            for (step in 0 until length) {
                val px = wrapIndex(floor(fx).toInt(), sizePx)
                val py = wrapIndex(floor(fy).toInt(), sizePx)
                val idx = py * sizePx + px

                val tipFactor = sin(PI.toFloat() * (step + 0.5f) / length.toFloat()).coerceIn(0f, 1f)
                val blend = (peakWeight * tipFactor).coerceIn(0f, 1f)
                val invBlend = 1f - blend

                val base = pixels[idx]
                val baseA = (base ushr 24) and 0xFF
                val baseR = (base ushr 16) and 0xFF
                val baseG = (base ushr 8) and 0xFF
                val baseB = base and 0xFF

                val outA = (baseA * invBlend + fiberTargetAlpha * blend).roundToInt().coerceIn(24, 245)
                val outR = (baseR * invBlend + fiberR * blend).roundToInt().coerceIn(0, 255)
                val outG = (baseG * invBlend + fiberG * blend).roundToInt().coerceIn(0, 255)
                val outB = (baseB * invBlend + fiberB * blend).roundToInt().coerceIn(0, 255)
                pixels[idx] = packArgb(outA, outR, outG, outB)

                angle += bend
                fx += cos(angle)
                fy += sin(angle)
            }
        }

        return pixels
    }

    private fun periodicValueNoise(
        u: Float,
        v: Float,
        period: Int,
        seed: Int
    ): Float {
        val fx = u * period
        val fy = v * period
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = smoothStep(fx - x0)
        val ty = smoothStep(fy - y0)

        val gx0 = wrapIndex(x0, period)
        val gy0 = wrapIndex(y0, period)
        val gx1 = (gx0 + 1) % period
        val gy1 = (gy0 + 1) % period

        val n00 = hashToUnitFloat(gx0, gy0, seed)
        val n10 = hashToUnitFloat(gx1, gy0, seed)
        val n01 = hashToUnitFloat(gx0, gy1, seed)
        val n11 = hashToUnitFloat(gx1, gy1, seed)

        val nx0 = n00 + (n10 - n00) * tx
        val nx1 = n01 + (n11 - n01) * tx
        return nx0 + (nx1 - nx0) * ty
    }

    private fun smoothStep(t: Float): Float = t * t * (3f - 2f * t)

    private fun wrapIndex(value: Int, modulus: Int): Int =
        ((value % modulus) + modulus) % modulus

    private fun hashToUnitFloat(x: Int, y: Int, seed: Int): Float {
        var h = seed * 374761393 + x * 668265263 + y * 2147483647 + 1013904223
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h ushr 8).toFloat() / 16777215f
    }

    private fun packArgb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha and 0xFF) shl 24) or
            ((red and 0xFF) shl 16) or
            ((green and 0xFF) shl 8) or
            (blue and 0xFF)
}

private object PaperGrainTileCache {
    private val buildMutex = Mutex()

    @Volatile
    private var cachedTile: ImageBitmap? = null

    fun peek(): ImageBitmap? = cachedTile

    suspend fun getOrBuild(): ImageBitmap {
        cachedTile?.let { return it }
        return buildMutex.withLock {
            cachedTile?.let { return@withLock it }
            withContext(Dispatchers.Default) {
                val size = PaperGrainSpec.TILE_SIZE_PX
                val pixels = PaperGrainSpec.generateTilePixels(sizePx = size)
                val bitmap = Bitmap.createBitmap(
                    pixels,
                    size,
                    size,
                    Bitmap.Config.ARGB_8888
                )
                bitmap.prepareToDraw()
                bitmap.asImageBitmap().also { cachedTile = it }
            }
        }
    }
}

/**
 * Draws a subtle tiled procedural paper-grain texture over Book and Manga reader canvases.
 * Zero allocations happen inside `DrawScope` per frame because the 256x256 tile bitmap is
 * generated once off-thread and cached behind a remembered repeated [ShaderBrush].
 */
@Composable
fun PaperGrainOverlay(
    opacity: Float,
    activeTheme: ReaderTheme,
    readingMode: ReadingMode,
    modifier: Modifier = Modifier
) {
    val effectiveAlpha = PaperGrainSpec.effectiveOpacity(
        requestedOpacity = opacity,
        activeTheme = activeTheme,
        readingMode = readingMode
    )
    if (effectiveAlpha <= 0f) return

    val tileBitmap by produceState<ImageBitmap?>(
        initialValue = PaperGrainTileCache.peek(),
        key1 = Unit
    ) {
        if (value == null) {
            value = PaperGrainTileCache.getOrBuild()
        }
    }

    val loadedTile = tileBitmap ?: return
    val grainBrush = remember(loadedTile) {
        ShaderBrush(
            ImageShader(
                image = loadedTile,
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated
            )
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = grainBrush,
            alpha = effectiveAlpha
        )
    }
}
