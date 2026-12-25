package com.crease.reader.engine.visual.curl

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Software & Android 10–12 (API 29–32) 2D Canvas fallback renderer for interactive page curls.
 *
 * Driven by the exact same [PageCurlState] and [PageCurlPhysics.computeFoldGeometry] math as the
 * AGSL shader path, using clipped [Path] halves, an angled reflected backface flap with ~15%
 * mirrored ink bleed-through, and remembered gradient brushes/paints with zero per-frame
 * allocations inside `DrawScope`.
 */
@Composable
fun CanvasPageCurlFallback(
    currentBitmap: Bitmap?,
    targetBitmap: Bitmap?,
    curlState: PageCurlState,
    activeTheme: ReaderTheme,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    modifier: Modifier = Modifier,
    activeKelvin: Int = BlueLightMatrixFactory.NEUTRAL_KELVIN
) {
    val validCurrent = currentBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    val validTarget = targetBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }

    val currentImage = remember(validCurrent) { validCurrent?.asImageBitmap() }
    val targetImage = remember(validTarget) { validTarget?.asImageBitmap() }

    val themeColorFilter = remember(activeTheme, activeKelvin) {
        BlueLightMatrixFactory.createColorFilter(activeTheme, activeKelvin)
    }
    val resolvedColorFilter = colorFilter ?: themeColorFilter
    val cache = rememberCanvasFallbackDrawCache(
        activeTheme = activeTheme,
        colorFilter = resolvedColorFilter,
        activeKelvin = activeKelvin
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawCanvasPageCurlFallback(
            currentBitmap = validCurrent,
            targetBitmap = validTarget,
            currentImage = currentImage,
            targetImage = targetImage,
            curlState = curlState,
            activeTheme = activeTheme,
            colorFilter = resolvedColorFilter,
            canvasBackgroundColor = canvasBackgroundColor,
            cache = cache
        )
    }
}

internal object CurlPalette {
    fun resolveBackPaperColor(activeTheme: ReaderTheme, canvasBackgroundColor: Color): Color {
        if (canvasBackgroundColor.alpha <= 0f) return Color.Transparent
        return if (activeTheme == ReaderTheme.OLED_CHARCOAL) {
            val baseRed = canvasBackgroundColor.red
            val gRatio = if (baseRed > 0.001f) {
                (canvasBackgroundColor.green / baseRed).coerceIn(0f, 1f)
            } else {
                1f
            }
            val bRatio = if (baseRed > 0.001f) {
                (canvasBackgroundColor.blue / baseRed).coerceIn(0f, 1f)
            } else {
                1f
            }
            Color(
                red = (canvasBackgroundColor.red + 0.047f).coerceIn(0f, 1f),
                green = (canvasBackgroundColor.green + 0.040f * gRatio).coerceIn(0f, 1f),
                blue = (canvasBackgroundColor.blue + 0.028f * bRatio).coerceIn(0f, 1f),
                alpha = canvasBackgroundColor.alpha
            )
        } else {
            val (rScale, gScale, bScale) = if (activeTheme == ReaderTheme.MATTE_EINK) {
                Triple(0.945f, 0.945f, 0.940f)
            } else {
                Triple(0.952f, 0.936f, 0.904f)
            }
            Color(
                red = (canvasBackgroundColor.red * rScale).coerceIn(0f, 1f),
                green = (canvasBackgroundColor.green * gScale).coerceIn(0f, 1f),
                blue = (canvasBackgroundColor.blue * bScale).coerceIn(0f, 1f),
                alpha = canvasBackgroundColor.alpha
            )
        }
    }
}

internal class CanvasFallbackDrawCache(
    val castShadowBrush: Brush,
    val foldRidgeBrush: Brush,
    val backwardLipBrush: Brush,
    val androidColorFilter: android.graphics.ColorFilter?
) {
    val flatPath = Path()
    val flapPath = Path()
    val reflectionMatrix = Matrix()
    val matrixValues = FloatArray(9)
    val srcCorners = FloatArray(8)
    val dstCorners = FloatArray(8)
    val fittedDstRectF = RectF()
    val flapPaperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    val flapOuterShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 16f
    }
    val flapInnerShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
    }
    val bleedPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        alpha = (0.15f * 255f).roundToInt()
    }
}

@Composable
internal fun rememberCanvasFallbackDrawCache(
    activeTheme: ReaderTheme,
    colorFilter: ColorFilter?,
    activeKelvin: Int = BlueLightMatrixFactory.NEUTRAL_KELVIN
): CanvasFallbackDrawCache {
    val isDark = activeTheme == ReaderTheme.OLED_CHARCOAL
    val androidFilter = remember(activeTheme, activeKelvin, colorFilter) {
        colorFilter?.asAndroidColorFilter()
            ?: BlueLightMatrixFactory.createMatrixValues(activeTheme, activeKelvin)?.let {
                ColorMatrixColorFilter(it)
            }
    }

    return remember(isDark, activeKelvin, androidFilter) {
        val shadowBase = if (isDark) Color.Black else Color(0xFF261D15)
        val castShadowBrush = Brush.horizontalGradient(
            0.00f to shadowBase.copy(alpha = if (isDark) 0.48f else 0.28f),
            0.22f to shadowBase.copy(alpha = if (isDark) 0.30f else 0.16f),
            0.55f to shadowBase.copy(alpha = if (isDark) 0.11f else 0.06f),
            1.00f to Color.Transparent,
            startX = 0f,
            endX = 1f
        )

        val highlightColor = if (isDark) Color(0xFF474139) else Color.White
        val creaseColor = if (isDark) Color.Black else Color(0xFF2A2017)
        val foldRidgeBrush = Brush.horizontalGradient(
            0.00f to Color.Transparent,
            0.35f to creaseColor.copy(alpha = if (isDark) 0.18f else 0.07f),
            0.66f to highlightColor.copy(alpha = if (isDark) 0.22f else 0.30f),
            0.88f to creaseColor.copy(alpha = if (isDark) 0.28f else 0.12f),
            1.00f to Color.Transparent,
            startX = 0f,
            endX = 1f
        )

        val (scaleR, scaleG, scaleB) = BlueLightMatrixFactory.kelvinToRgbScales(activeKelvin)
        val baseLipPaper = if (isDark) Color(0xFF23201C) else Color(0xFFEBE2CE)
        val lipPaper = Color(
            red = (baseLipPaper.red * scaleR).coerceIn(0f, 1f),
            green = (baseLipPaper.green * scaleG).coerceIn(0f, 1f),
            blue = (baseLipPaper.blue * scaleB).coerceIn(0f, 1f),
            alpha = baseLipPaper.alpha
        )
        val backwardLipBrush = Brush.horizontalGradient(
            0.00f to creaseColor.copy(alpha = if (isDark) 0.22f else 0.09f),
            0.35f to lipPaper.copy(alpha = 0.92f),
            0.65f to highlightColor.copy(alpha = if (isDark) 0.24f else 0.42f),
            0.90f to lipPaper.copy(alpha = 0.85f),
            1.00f to creaseColor.copy(alpha = if (isDark) 0.30f else 0.14f),
            startX = 0f,
            endX = 1f
        )

        CanvasFallbackDrawCache(
            castShadowBrush = castShadowBrush,
            foldRidgeBrush = foldRidgeBrush,
            backwardLipBrush = backwardLipBrush,
            androidColorFilter = androidFilter
        )
    }
}

internal fun DrawScope.drawCanvasPageCurlFallback(
    currentBitmap: Bitmap?,
    targetBitmap: Bitmap?,
    currentImage: ImageBitmap?,
    targetImage: ImageBitmap?,
    curlState: PageCurlState,
    activeTheme: ReaderTheme,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    cache: CanvasFallbackDrawCache
) {
    val vw = size.width
    val vh = size.height
    drawRect(color = canvasBackgroundColor)
    if (vw <= 0f || vh <= 0f) return

    if (!curlState.isActive) {
        drawFittedImageBitmap(currentImage, vw, vh, colorFilter)
        return
    }

    val effectiveState = if (curlState.viewportWidthPx > 0f && curlState.viewportHeightPx > 0f) {
        curlState
    } else {
        curlState.copy(viewportWidthPx = vw, viewportHeightPx = vh)
    }
    val geometry = PageCurlPhysics.computeFoldGeometry(effectiveState)

    val frontBitmap = if (geometry.peelFrontIsCurrent) currentBitmap else targetBitmap
    val frontImage = if (geometry.peelFrontIsCurrent) currentImage else targetImage
    val underImage = if (geometry.peelFrontIsCurrent) targetImage else currentImage

    if (geometry.peelProgress <= 0.001f) {
        drawFittedImageBitmap(frontImage, vw, vh, colorFilter)
        return
    }
    if (geometry.peelProgress >= 0.999f) {
        drawFittedImageBitmap(underImage, vw, vh, colorFilter)
        return
    }

    val nx = geometry.normalX
    val ny = geometry.normalY
    val safeNx = if (nx >= 0f) nx.coerceAtLeast(0.001f) else nx.coerceAtMost(-0.001f)
    val ox = geometry.foldOriginX
    val oy = geometry.foldOriginY
    val slope = ny / safeNx
    val topX = ox - (0f - oy) * slope
    val bottomX = ox - (vh - oy) * slope
    val spineX = if (safeNx > 0f) 0f else vw

    cache.flatPath.reset()
    cache.flatPath.moveTo(spineX, 0f)
    cache.flatPath.lineTo(topX, 0f)
    cache.flatPath.lineTo(bottomX, vh)
    cache.flatPath.lineTo(spineX, vh)
    cache.flatPath.close()

    val normalAngleDeg = atan2(ny, safeNx) * (180f / PI.toFloat())
    val diag = hypot(vw, vh)
    val edgeStrength = sin(PI.toFloat() * geometry.peelProgress).coerceIn(0f, 1f)
    val radius = geometry.cylinderRadiusPx.coerceAtLeast(1f)
    val lipWidth = if (geometry.showFullBackfaceFlap) 0f else (radius * 0.42f * edgeStrength)
    val castShadowWidth = (radius * 0.95f * (0.35f + 0.65f * edgeStrength)).coerceAtLeast(4f)

    // 1. Underneath page + cast fold shadow on exposed region (d >= 0)
    drawFittedImageBitmap(underImage, vw, vh, colorFilter)
    drawOrientedGradientStrip(
        originX = ox,
        originY = oy,
        angleDeg = normalAngleDeg,
        stripStartX = lipWidth * 0.5f,
        stripWidth = castShadowWidth,
        halfHeight = diag,
        brush = cache.castShadowBrush,
        alpha = (0.35f + 0.65f * edgeStrength).coerceIn(0f, 1f)
    )

    // 2. Curved cylinder lip for BACKWARD unfolding so previous page front remains unobstructed
    if (!geometry.showFullBackfaceFlap && lipWidth >= 1f) {
        drawOrientedGradientStrip(
            originX = ox,
            originY = oy,
            angleDeg = normalAngleDeg,
            stripStartX = 0f,
            stripWidth = lipWidth,
            halfHeight = diag,
            brush = cache.backwardLipBrush,
            alpha = 1f
        )
    }

    // 3. Flat front half clipped cleanly between spine and fold line + folded backface flap
    clipPath(cache.flatPath) {
        drawRect(color = canvasBackgroundColor)
        drawFittedImageBitmap(frontImage, vw, vh, colorFilter)

        if (geometry.showFullBackfaceFlap) {
            updateReflectionMatrix(
                cache = cache,
                originX = ox,
                originY = oy,
                normalX = nx,
                normalY = ny
            )
            updateReflectedFlapPath(cache = cache, viewportW = vw, viewportH = vh)

            val isDark = activeTheme == ReaderTheme.OLED_CHARCOAL
            val flapShadowBase = if (isDark) android.graphics.Color.BLACK else 0xFF231B13.toInt()
            cache.flapOuterShadowPaint.color = withAlpha(flapShadowBase, if (isDark) 0.16f else 0.06f)
            cache.flapInnerShadowPaint.color = withAlpha(flapShadowBase, if (isDark) 0.28f else 0.12f)

            drawIntoCanvas { canvas ->
                val nativeCanvas = canvas.nativeCanvas
                val androidFlapPath = cache.flapPath.asAndroidPath()
                nativeCanvas.drawPath(androidFlapPath, cache.flapOuterShadowPaint)
                nativeCanvas.drawPath(androidFlapPath, cache.flapInnerShadowPaint)

                nativeCanvas.save()
                nativeCanvas.clipPath(androidFlapPath)
                val backPaperColor = CurlPalette.resolveBackPaperColor(activeTheme, canvasBackgroundColor)
                cache.flapPaperPaint.color = backPaperColor.toArgb()
                nativeCanvas.drawRect(0f, 0f, vw, vh, cache.flapPaperPaint)

                if (frontBitmap != null && !frontBitmap.isRecycled &&
                    frontBitmap.width > 0 && frontBitmap.height > 0
                ) {
                    computeFittedRect(
                        bitmapW = frontBitmap.width.toFloat(),
                        bitmapH = frontBitmap.height.toFloat(),
                        viewportW = vw,
                        viewportH = vh,
                        outRect = cache.fittedDstRectF
                    )
                    cache.bleedPaint.colorFilter = cache.androidColorFilter
                    nativeCanvas.concat(cache.reflectionMatrix)
                    nativeCanvas.drawBitmap(frontBitmap, null, cache.fittedDstRectF, cache.bleedPaint)
                }
                nativeCanvas.restore()
            }

            // Cylindrical ridge highlight along the crease
            val ridgeWidth = (radius * 0.72f * (0.4f + 0.6f * edgeStrength)).coerceAtLeast(2f)
            drawOrientedGradientStrip(
                originX = ox,
                originY = oy,
                angleDeg = normalAngleDeg,
                stripStartX = -ridgeWidth * 0.78f,
                stripWidth = ridgeWidth,
                halfHeight = diag,
                brush = cache.foldRidgeBrush,
                alpha = (0.45f + 0.55f * edgeStrength).coerceIn(0f, 1f)
            )
        }
    }
}

private fun DrawScope.drawFittedImageBitmap(
    image: ImageBitmap?,
    viewportW: Float,
    viewportH: Float,
    colorFilter: ColorFilter?
) {
    if (image == null || image.width <= 0 || image.height <= 0) return
    val bw = image.width.toFloat()
    val bh = image.height.toFloat()
    val scale = min(viewportW / bw, viewportH / bh)
    val drawnW = (bw * scale).roundToInt().coerceAtLeast(1)
    val drawnH = (bh * scale).roundToInt().coerceAtLeast(1)
    val offsetX = ((viewportW - drawnW) * 0.5f).roundToInt()
    val offsetY = ((viewportH - drawnH) * 0.5f).roundToInt()

    drawImage(
        image = image,
        dstOffset = IntOffset(offsetX, offsetY),
        dstSize = IntSize(drawnW, drawnH),
        colorFilter = colorFilter
    )
}

private fun DrawScope.drawOrientedGradientStrip(
    originX: Float,
    originY: Float,
    angleDeg: Float,
    stripStartX: Float,
    stripWidth: Float,
    halfHeight: Float,
    brush: Brush,
    alpha: Float
) {
    if (stripWidth < 1f || alpha <= 0.001f) return
    withTransform({
        translate(originX, originY)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
        translate(stripStartX, 0f)
        scale(scaleX = stripWidth, scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawRect(
            brush = brush,
            topLeft = Offset(0f, -halfHeight),
            size = Size(1f, halfHeight * 2f),
            alpha = alpha
        )
    }
}

private fun updateReflectionMatrix(
    cache: CanvasFallbackDrawCache,
    originX: Float,
    originY: Float,
    normalX: Float,
    normalY: Float
) {
    val c = originX * normalX + originY * normalY
    val m = cache.matrixValues
    m[0] = 1f - 2f * normalX * normalX
    m[1] = -2f * normalX * normalY
    m[2] = 2f * c * normalX
    m[3] = -2f * normalX * normalY
    m[4] = 1f - 2f * normalY * normalY
    m[5] = 2f * c * normalY
    m[6] = 0f
    m[7] = 0f
    m[8] = 1f
    cache.reflectionMatrix.setValues(m)
}

private fun updateReflectedFlapPath(
    cache: CanvasFallbackDrawCache,
    viewportW: Float,
    viewportH: Float
) {
    val src = cache.srcCorners
    src[0] = 0f
    src[1] = 0f
    src[2] = viewportW
    src[3] = 0f
    src[4] = viewportW
    src[5] = viewportH
    src[6] = 0f
    src[7] = viewportH

    val dst = cache.dstCorners
    cache.reflectionMatrix.mapPoints(dst, src)

    val flap = cache.flapPath
    flap.reset()
    flap.moveTo(dst[0], dst[1])
    flap.lineTo(dst[2], dst[3])
    flap.lineTo(dst[4], dst[5])
    flap.lineTo(dst[6], dst[7])
    flap.close()
}

private fun computeFittedRect(
    bitmapW: Float,
    bitmapH: Float,
    viewportW: Float,
    viewportH: Float,
    outRect: RectF
) {
    val scale = min(viewportW / bitmapW, viewportH / bitmapH)
    val drawnW = bitmapW * scale
    val drawnH = bitmapH * scale
    val left = (viewportW - drawnW) * 0.5f
    val top = (viewportH - drawnH) * 0.5f
    outRect.set(left, top, left + drawnW, top + drawnH)
}

private fun withAlpha(argb: Int, alphaFraction: Float): Int {
    val alpha = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt()
    return (argb and 0x00FFFFFF) or (alpha shl 24)
}
