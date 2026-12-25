package com.crease.reader.engine.tactile

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides subtle micro-haptic feedback when a page turn settles.
 *
 * Uses [VibrationEffect.Composition.PRIMITIVE_LOW_TICK] on supported API 30+ devices and falls
 * back silently to a crisp 10ms low-amplitude one-shot pulse on API 29 or unsupported hardware.
 */
@Singleton
class HapticFeedbackController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val vibrator: Vibrator? by lazy { resolveVibrator(context) }

    /**
     * Triggers a subtle page-settle micro-tick when [enabled] is true and a vibrator is present.
     */
    fun triggerPageSettle(enabled: Boolean) {
        if (!enabled) return
        val activeVibrator = vibrator ?: return

        runCatching {
            if (!activeVibrator.hasVibrator()) return
            activeVibrator.vibrate(createPageSettleEffect(activeVibrator))
        }
    }

    /**
     * Triggers a crisp tactile tick when a pull-down ribbon bookmark snaps on or off.
     */
    fun triggerRibbonTick(enabled: Boolean) {
        if (!enabled) return
        val activeVibrator = vibrator ?: return

        runCatching {
            if (!activeVibrator.hasVibrator()) return
            activeVibrator.vibrate(createRibbonTickEffect(activeVibrator))
        }
    }

    @SuppressLint("InlinedApi")
    private fun createPageSettleEffect(activeVibrator: Vibrator): VibrationEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val supportsLowTick = runCatching {
                activeVibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                )
            }.getOrDefault(false)

            if (supportsLowTick) {
                return VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, LOW_TICK_SCALE)
                    .compose()
            }
        }
        return VibrationEffect.createOneShot(FALLBACK_DURATION_MS, FALLBACK_AMPLITUDE)
    }

    @SuppressLint("InlinedApi")
    private fun createRibbonTickEffect(activeVibrator: Vibrator): VibrationEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val supportsTick = runCatching {
                activeVibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_TICK
                )
            }.getOrDefault(false)

            if (supportsTick) {
                return VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, RIBBON_TICK_SCALE)
                    .compose()
            }
        }
        return VibrationEffect.createOneShot(RIBBON_FALLBACK_DURATION_MS, RIBBON_FALLBACK_AMPLITUDE)
    }

    private fun resolveVibrator(appContext: Context): Vibrator? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                appContext.getSystemService(Vibrator::class.java)
            }
        }.getOrNull()
    }

    companion object {
        private const val LOW_TICK_SCALE = 0.5f
        private const val FALLBACK_DURATION_MS = 10L
        private const val FALLBACK_AMPLITUDE = 45
        private const val RIBBON_TICK_SCALE = 0.72f
        private const val RIBBON_FALLBACK_DURATION_MS = 14L
        private const val RIBBON_FALLBACK_AMPLITUDE = 75
    }
}
