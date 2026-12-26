package com.crease.reader.engine.visual.curl

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import kotlin.math.min

/**
 * Interactive 3D cylindrical page-curl surface.
 *
 * Uses a single-pass hardware-accelerated AGSL [RuntimeShader] on Android 13+ (API 33+) when
 * hardware acceleration is active, and seamlessly falls back to [CanvasPageCurlFallback] on
 * Android 10–12 (API 29–32) or software-backed canvases.
 */
@Composable
fun PageCurlCanvas(
    currentBitmap: Bitmap?,
    targetBitmap: Bitmap?,
    curlState: PageCurlState,
    activeTheme: ReaderTheme,
    colorFilter: ColorFilter?,
    canvasBackgroundColor: Color,
    modifier: Modifier = Modifier,
    activeKelvin: Int = BlueLightMatrixFactory.NEUTRAL_KELVIN
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        CanvasPageCurlFallback(
            currentBitmap = currentBitmap,
            targetBitmap = targetBitmap,
            curlState = curlState,
            activeTheme = activeTheme,
            colorFilter = colorFilter,
            canvasBackgroundColor = canvasBackgroundColor,
            modifier = modifier,
            activeKelvin = activeKelvin
        )
        return
    }

    val view = LocalView.current
    var isViewHardwareAccelerated by remember(view) {
        mutableStateOf(view.isHardwareAccelerated)
    }

    DisposableEffect(view) {
        isViewHardwareAccelerated = view.isHardwareAccelerated
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                isViewHardwareAccelerated = v.isHardwareAccelerated
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        view.addOnAttachStateChangeListener(listener)
        onDispose {
            view.removeOnAttachStateChangeListener(listener)
        }
    }

    if (!isViewHardwareAccelerated) {
        CanvasPageCurlFallback(
            currentBitmap = currentBitmap,
            targetBitmap = targetBitmap,
            curlState = curlState,
            activeTheme = activeTheme,
            colorFilter = colorFilter,
            canvasBackgroundColor = canvasBackgroundColor,
            modifier = modifier,
            activeKelvin = activeKelvin
        )
        return
    }

    AgslPageCurlSurface(
        currentBitmap = currentBitmap,
        targetBitmap = targetBitmap,
        curlState = curlState,
        activeTheme = activeTheme,
        colorFilter = colorFilter,
        canvasBackgroundColor = canvasBackgroundColor,
        modifier = modifier,
        activeKelvin = activeKelvin
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslPageCurlSurface(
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

    val currentShader = remember(validCurrent) {
        validCurrent?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val targetShader = remember(validTarget) {
        validTarget?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }

    val fallbackBitmap = remember {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.WHITE)
        }
    }
    DisposableEffect(fallbackBitmap) {
        onDispose {
            if (!fallbackBitmap.isRecycled) {
                fallbackBitmap.recycle()
            }
        }
    }
    val fallbackShader = remember(fallbackBitmap) {
        BitmapShader(fallbackBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    val runtimeShader = remember {
        runCatching { RuntimeShader(CURL_AGSL_SHADER) }.getOrNull()
    }
    val androidPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    val matrixValues = remember(activeTheme, activeKelvin) {
        BlueLightMatrixFactory.createMatrixValues(activeTheme, activeKelvin)
    }
    val themeColorFilter = remember(activeTheme, activeKelvin) {
        BlueLightMatrixFactory.createColorFilter(activeTheme, activeKelvin)
    }
    val resolvedColorFilter = colorFilter ?: themeColorFilter
    val fallbackCache = rememberCanvasFallbackDrawCache(
        activeTheme = activeTheme,
        colorFilter = resolvedColorFilter,
        activeKelvin = activeKelvin
    )
    val backPaperColor = remember(activeTheme, canvasBackgroundColor) {
        CurlPalette.resolveBackPaperColor(activeTheme, canvasBackgroundColor)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val vw = size.width
        val vh = size.height
        if (vw <= 0f || vh <= 0f) return@Canvas

        if (!curlState.isActive || runtimeShader == null) {
            drawCanvasPageCurlFallback(
                currentBitmap = validCurrent,
                targetBitmap = validTarget,
                currentImage = currentImage,
                targetImage = targetImage,
                curlState = curlState,
                activeTheme = activeTheme,
                colorFilter = resolvedColorFilter,
                canvasBackgroundColor = canvasBackgroundColor,
                cache = fallbackCache
            )
            return@Canvas
        }

        drawIntoCanvas { canvas ->
            val nativeCanvas = canvas.nativeCanvas
            if (!nativeCanvas.isHardwareAccelerated) {
                drawCanvasPageCurlFallback(
                    currentBitmap = validCurrent,
                    targetBitmap = validTarget,
                    currentImage = currentImage,
                    targetImage = targetImage,
                    curlState = curlState,
                    activeTheme = activeTheme,
                    colorFilter = resolvedColorFilter,
                    canvasBackgroundColor = canvasBackgroundColor,
                    cache = fallbackCache
                )
                return@drawIntoCanvas
            }

            val effectiveState = if (curlState.viewportWidthPx > 0f && curlState.viewportHeightPx > 0f) {
                curlState
            } else {
                curlState.copy(viewportWidthPx = vw, viewportHeightPx = vh)
            }
            val geometry = PageCurlPhysics.computeFoldGeometry(effectiveState)

            val frontBmp = if (geometry.peelFrontIsCurrent) validCurrent else validTarget
            val underBmp = if (geometry.peelFrontIsCurrent) validTarget else validCurrent
            val frontInput = if (geometry.peelFrontIsCurrent) currentShader else targetShader
            val underInput = if (geometry.peelFrontIsCurrent) targetShader else currentShader

            runtimeShader.setInputShader("uFrontPage", frontInput ?: fallbackShader)
            runtimeShader.setInputShader("uUnderPage", underInput ?: fallbackShader)
            runtimeShader.setFloatUniform("uViewportSize", vw, vh)

            setFitUniforms(
                shader = runtimeShader,
                fitUniform = "uFrontFit",
                sizeUniform = "uFrontBmpSize",
                bitmap = frontBmp,
                viewportW = vw,
                viewportH = vh
            )
            setFitUniforms(
                shader = runtimeShader,
                fitUniform = "uUnderFit",
                sizeUniform = "uUnderBmpSize",
                bitmap = underBmp,
                viewportW = vw,
                viewportH = vh
            )

            runtimeShader.setFloatUniform(
                "uBgColor",
                canvasBackgroundColor.red,
                canvasBackgroundColor.green,
                canvasBackgroundColor.blue,
                canvasBackgroundColor.alpha
            )
            runtimeShader.setFloatUniform(
                "uBackPaperColor",
                backPaperColor.red,
                backPaperColor.green,
                backPaperColor.blue,
                backPaperColor.alpha
            )

            if (matrixValues != null && matrixValues.size >= 20) {
                runtimeShader.setFloatUniform("uHasColorMatrix", 1f)
                runtimeShader.setFloatUniform(
                    "uMatRow0",
                    matrixValues[0], matrixValues[1], matrixValues[2], matrixValues[3]
                )
                runtimeShader.setFloatUniform(
                    "uMatRow1",
                    matrixValues[5], matrixValues[6], matrixValues[7], matrixValues[8]
                )
                runtimeShader.setFloatUniform(
                    "uMatRow2",
                    matrixValues[10], matrixValues[11], matrixValues[12], matrixValues[13]
                )
                runtimeShader.setFloatUniform(
                    "uMatOffset",
                    matrixValues[4] / 255f,
                    matrixValues[9] / 255f,
                    matrixValues[14] / 255f
                )
            } else {
                runtimeShader.setFloatUniform("uHasColorMatrix", 0f)
                runtimeShader.setFloatUniform("uMatRow0", 1f, 0f, 0f, 0f)
                runtimeShader.setFloatUniform("uMatRow1", 0f, 1f, 0f, 0f)
                runtimeShader.setFloatUniform("uMatRow2", 0f, 0f, 1f, 0f)
                runtimeShader.setFloatUniform("uMatOffset", 0f, 0f, 0f)
            }

            runtimeShader.setFloatUniform("uFoldOrigin", geometry.foldOriginX, geometry.foldOriginY)
            runtimeShader.setFloatUniform("uFoldNormal", geometry.normalX, geometry.normalY)
            runtimeShader.setFloatUniform("uRadius", geometry.cylinderRadiusPx)
            runtimeShader.setFloatUniform("uPeelProgress", geometry.peelProgress)
            runtimeShader.setFloatUniform(
                "uShowFullBackface",
                if (geometry.showFullBackfaceFlap) 1f else 0f
            )
            runtimeShader.setFloatUniform(
                "uIsDarkTheme",
                if (activeTheme == ReaderTheme.OLED_CHARCOAL) 1f else 0f
            )

            androidPaint.shader = runtimeShader
            nativeCanvas.drawRect(0f, 0f, vw, vh, androidPaint)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun setFitUniforms(
    shader: RuntimeShader,
    fitUniform: String,
    sizeUniform: String,
    bitmap: Bitmap?,
    viewportW: Float,
    viewportH: Float
) {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
        shader.setFloatUniform(fitUniform, 0f, 0f, 1f, 0f)
        shader.setFloatUniform(sizeUniform, 1f, 1f)
        return
    }
    val bw = bitmap.width.toFloat()
    val bh = bitmap.height.toFloat()
    val scale = min(viewportW / bw, viewportH / bh).coerceAtLeast(0.0001f)
    val offsetX = (viewportW - bw * scale) * 0.5f
    val offsetY = (viewportH - bh * scale) * 0.5f
    shader.setFloatUniform(fitUniform, offsetX, offsetY, scale, 1f)
    shader.setFloatUniform(sizeUniform, bw, bh)
}

private const val CURL_AGSL_SHADER = """
uniform shader uFrontPage;
uniform shader uUnderPage;
uniform float2 uViewportSize;
uniform float4 uFrontFit;
uniform float4 uUnderFit;
uniform float2 uFrontBmpSize;
uniform float2 uUnderBmpSize;
uniform float4 uBgColor;
uniform float4 uBackPaperColor;
uniform float4 uMatRow0;
uniform float4 uMatRow1;
uniform float4 uMatRow2;
uniform float3 uMatOffset;
uniform float uHasColorMatrix;
uniform float2 uFoldOrigin;
uniform float2 uFoldNormal;
uniform float uRadius;
uniform float uPeelProgress;
uniform float uShowFullBackface;
uniform float uIsDarkTheme;

const float PI = 3.14159265;
const float HALF_PI = 1.57079633;

float3 applyPageTheme(half4 raw) {
    float a = float(raw.a);
    float3 rgb = a > 0.001 ? clamp(float3(raw.rgb) / a, 0.0, 1.0) : float3(1.0);
    if (uHasColorMatrix > 0.5) {
        rgb = float3(
            dot(uMatRow0.xyz, rgb) + uMatRow0.w + uMatOffset.x,
            dot(uMatRow1.xyz, rgb) + uMatRow1.w + uMatOffset.y,
            dot(uMatRow2.xyz, rgb) + uMatRow2.w + uMatOffset.z
        );
        rgb = clamp(rgb, 0.0, 1.0);
    }
    return mix(uBgColor.rgb, rgb, a);
}

float3 sampleFrontPage(float2 vpCoord) {
    if (uFrontFit.w < 0.5) {
        return uBgColor.rgb;
    }
    float invScale = 1.0 / max(uFrontFit.z, 0.0001);
    float2 bmpCoord = (vpCoord - uFrontFit.xy) * invScale;
    if (bmpCoord.x < 0.0 || bmpCoord.x >= uFrontBmpSize.x ||
        bmpCoord.y < 0.0 || bmpCoord.y >= uFrontBmpSize.y) {
        return uBgColor.rgb;
    }
    return applyPageTheme(uFrontPage.eval(bmpCoord));
}

float3 sampleUnderPage(float2 vpCoord) {
    if (uUnderFit.w < 0.5) {
        return uBgColor.rgb;
    }
    float invScale = 1.0 / max(uUnderFit.z, 0.0001);
    float2 bmpCoord = (vpCoord - uUnderFit.xy) * invScale;
    if (bmpCoord.x < 0.0 || bmpCoord.x >= uUnderBmpSize.x ||
        bmpCoord.y < 0.0 || bmpCoord.y >= uUnderBmpSize.y) {
        return uBgColor.rgb;
    }
    return applyPageTheme(uUnderPage.eval(bmpCoord));
}

float rectCoverage(float2 p, float2 vp) {
    float cx = min(smoothstep(-0.75, 0.75, p.x), smoothstep(-0.75, 0.75, vp.x - p.x));
    float cy = min(smoothstep(-0.75, 0.75, p.y), smoothstep(-0.75, 0.75, vp.y - p.y));
    return cx * cy;
}

float3 shadeBackface(float2 sheetCoord, float diffuse, float specular) {
    float3 frontBleed = sampleFrontPage(sheetCoord);
    float3 basePaper = mix(uBackPaperColor.rgb, frontBleed, 0.15);
    float3 lit = basePaper * diffuse;
    float specScale = uIsDarkTheme > 0.5 ? 0.08 : 0.16;
    lit += float3(specular * specScale);
    return clamp(lit, 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    if (uPeelProgress <= 0.001) {
        return half4(sampleFrontPage(fragCoord), 1.0);
    }
    if (uPeelProgress >= 0.999) {
        return half4(sampleUnderPage(fragCoord), 1.0);
    }

    float radius = max(uRadius, 1.0);
    float spineSlide = smoothstep(0.84, 1.0, uPeelProgress);
    float2 shiftedOrigin = uFoldOrigin - uFoldNormal * (radius * spineSlide);
    float edgeFade = clamp((1.0 - uPeelProgress) / 0.14, 0.0, 1.0);

    float2 delta = fragCoord - shiftedOrigin;
    float d = dot(delta, uFoldNormal);
    float2 foldTangent = float2(-uFoldNormal.y, uFoldNormal.x);
    float t = dot(delta, foldTangent);

    if (d < 0.0) {
        float3 flatColor = sampleFrontPage(fragCoord);
        if (uShowFullBackface > 0.5) {
            float sFlap = PI * radius - d;
            float2 flapCoord = shiftedOrigin + sFlap * uFoldNormal + t * foldTangent;
            float flapCov = rectCoverage(flapCoord, uViewportSize);

            float outX = max(-flapCoord.x, flapCoord.x - uViewportSize.x);
            float outY = max(-flapCoord.y, flapCoord.y - uViewportSize.y);
            float distOut = max(max(outX, outY), 0.0);
            if (distOut > 0.0 && distOut < 22.0) {
                float q = clamp(1.0 - distOut / 22.0, 0.0, 1.0);
                float flapShadowBase = q * q;
                float flapShadowAlpha = uIsDarkTheme > 0.5 ? 0.36 : 0.17;
                flatColor *= (1.0 - flapShadowBase * flapShadowAlpha);
            }

            if (flapCov > 0.001) {
                float creaseExp = max(d / max(radius * 0.45, 1.0), -20.0);
                float creaseShade = 1.0 - 0.05 * exp(creaseExp);
                float3 flapColor = shadeBackface(flapCoord, 0.93 * creaseShade, 0.0);
                flatColor = mix(flatColor, flapColor, flapCov);
            }
        }
        return half4(flatColor, 1.0);
    }

    float2 foldBase = shiftedOrigin + t * foldTangent;
    float safeNx = abs(uFoldNormal.x) > 0.001
        ? uFoldNormal.x
        : (uFoldNormal.x >= 0.0 ? 0.001 : -0.001);
    float edgeX = uFoldNormal.x >= 0.0 ? uViewportSize.x : 0.0;
    float sMax = (edgeX - foldBase.x) / safeNx;
    if (abs(uFoldNormal.y) > 0.001) {
        float edgeY = uFoldNormal.y > 0.0 ? uViewportSize.y : 0.0;
        float sEdgeY = (edgeY - foldBase.y) / uFoldNormal.y;
        sMax = min(sMax, sEdgeY);
    }
    float lAvail = max(0.0, sMax);
    float dCurlEdge = lAvail < (HALF_PI * radius)
        ? radius * sin(clamp(lAvail / radius, 0.0, HALF_PI))
        : radius;

    float3 underColor = sampleUnderPage(fragCoord);
    float curlStrength = clamp(lAvail / max(radius * 0.55, 1.0), 0.0, 1.0) * edgeFade;
    float shadowSpan = max(radius * 1.15, 4.0);
    float distPastCurl = max(0.0, d - dCurlEdge);
    if (distPastCurl < shadowSpan && curlStrength > 0.001) {
        float shadowT = clamp(distPastCurl / shadowSpan, 0.0, 1.0);
        float falloff = 1.0 - smoothstep(0.0, 1.0, shadowT);
        float maxShadow = uIsDarkTheme > 0.5 ? 0.55 : 0.36;
        underColor *= (1.0 - falloff * falloff * maxShadow * curlStrength);
    }

    if (d > radius + 0.75) {
        return half4(underColor, 1.0);
    }

    float cylAA = smoothstep(radius + 0.75, radius - 0.75, d);
    float ratio = clamp(d / radius, 0.0, 0.99999);
    float angleArc = asin(ratio);
    float3 result = underColor;

    float sLower = radius * angleArc;
    float2 lowerCoord = foldBase + sLower * uFoldNormal;
    float lowerCov = rectCoverage(lowerCoord, uViewportSize) * cylAA;
    if (lowerCov > 0.001) {
        float frontShade = 0.62 + 0.38 * cos(angleArc);
        float3 lowerColor = sampleFrontPage(lowerCoord) * frontShade;
        result = mix(result, lowerColor, lowerCov);
    }

    float phiUpper = PI - angleArc;
    float sUpper = radius * phiUpper;
    float2 upperCoord = foldBase + sUpper * uFoldNormal;
    float upperCov = rectCoverage(upperCoord, uViewportSize) * cylAA;
    if (upperCov > 0.001) {
        float sinPhi = sin(phiUpper);
        float cosPhi = cos(phiUpper);
        float ndotl = clamp(sinPhi * 0.35 + (-cosPhi) * 0.93, 0.32, 1.0);
        float diffuse = 0.52 + 0.48 * ndotl;
        float halfDot = clamp(sinPhi * 0.58 + (-cosPhi) * 0.81, 0.0, 1.0);
        float s2 = halfDot * halfDot;
        float s4 = s2 * s2;
        float s8 = s4 * s4;
        float specular = s8 * s8;
        float3 upperColor = shadeBackface(upperCoord, diffuse, specular);
        result = mix(result, upperColor, upperCov);
    }

    return half4(result, 1.0);
}
"""
