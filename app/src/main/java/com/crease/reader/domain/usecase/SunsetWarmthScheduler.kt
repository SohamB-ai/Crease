package com.crease.reader.domain.usecase

import com.crease.reader.engine.visual.BlueLightMatrixFactory
import java.time.LocalTime
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure local-clock scheduler computing smooth sunrise/sunset warmth transitions without
 * location permissions or network APIs.
 */
object SunsetWarmthScheduler {

    const val DEFAULT_SUNSET_TARGET_KELVIN = 3800
    const val RAMP_MINUTES = 30

    private const val MINUTES_PER_DAY = 24 * 60
    private const val AUTO_NIGHT_FALLBACK_THRESHOLD = 6400

    /**
     * Returns `true` when [now] lies inside the `[sunsetStartHour:00, sunriseEndHour:00)` window,
     * supporting both overnight wrap-around windows (e.g. `20:00 -> 06:00`) and same-day windows.
     * Returns `false` when `sunsetStartHour` equals `sunriseEndHour`.
     */
    fun isWithinWarmthWindow(
        sunsetStartHour: Int,
        sunriseEndHour: Int,
        now: LocalTime = LocalTime.now()
    ): Boolean {
        val window = computeWindow(sunsetStartHour, sunriseEndHour, now) ?: return false
        return window.elapsedMinutes < window.windowMinutes
    }

    /**
     * Returns a smooth `[0f, 1f]` warmth blend factor for [now]:
     * - `0f` outside the active window (or when `sunsetStartHour == sunriseEndHour`)
     * - Linear `[0f -> 1f]` ramp across `[start, start + effectiveRampMinutes]`
     * - `1f` across the middle of the warmth window
     * - Linear `[1f -> 0f]` ramp across `[end - effectiveRampMinutes, end]`
     * where `effectiveRampMinutes = min(RAMP_MINUTES, windowMinutes / 2)`.
     */
    fun warmthFraction(
        sunsetStartHour: Int,
        sunriseEndHour: Int,
        now: LocalTime = LocalTime.now()
    ): Float {
        val window = computeWindow(sunsetStartHour, sunriseEndHour, now) ?: return 0f
        if (window.elapsedMinutes < 0f || window.elapsedMinutes >= window.windowMinutes) {
            return 0f
        }

        val effectiveRampMinutes = min(RAMP_MINUTES.toFloat(), window.windowMinutes / 2f)
        if (effectiveRampMinutes <= 0f) {
            return 1f
        }

        if (window.elapsedMinutes < effectiveRampMinutes) {
            return (window.elapsedMinutes / effectiveRampMinutes).coerceIn(0f, 1f)
        }

        val remainingMinutes = window.windowMinutes - window.elapsedMinutes
        if (remainingMinutes < effectiveRampMinutes) {
            return (remainingMinutes / effectiveRampMinutes).coerceIn(0f, 1f)
        }

        return 1f
    }

    /**
     * Resolves the effective Kelvin color temperature from user preferences and local clock time.
     * When [autoSunsetWarmth] is `false`, returns [baseKelvin] clamped to `2700..6500`.
     * When `true`, interpolates linearly between neutral daylight (`6500K`) and the night target
     * ([DEFAULT_SUNSET_TARGET_KELVIN] if `clampedBase >= 6400`, else `clampedBase`).
     */
    fun resolveEffectiveKelvin(
        baseKelvin: Int,
        autoSunsetWarmth: Boolean,
        sunsetStartHour: Int,
        sunriseEndHour: Int,
        now: LocalTime = LocalTime.now()
    ): Int {
        val clampedBase = BlueLightMatrixFactory.clampKelvin(baseKelvin)
        if (!autoSunsetWarmth) {
            return clampedBase
        }

        val nightTarget = if (clampedBase >= AUTO_NIGHT_FALLBACK_THRESHOLD) {
            DEFAULT_SUNSET_TARGET_KELVIN
        } else {
            clampedBase
        }
        val fraction = warmthFraction(sunsetStartHour, sunriseEndHour, now)
        val interpolated = BlueLightMatrixFactory.MAX_KELVIN +
            (nightTarget - BlueLightMatrixFactory.MAX_KELVIN) * fraction
        return BlueLightMatrixFactory.clampKelvin(interpolated.roundToInt())
    }

    private fun computeWindow(
        sunsetStartHour: Int,
        sunriseEndHour: Int,
        now: LocalTime
    ): WindowCoordinates? {
        val startMinute = sunsetStartHour.coerceIn(0, 23) * 60
        val endMinute = sunriseEndHour.coerceIn(0, 23) * 60
        if (startMinute == endMinute) return null

        val windowMinutes = ((endMinute - startMinute + MINUTES_PER_DAY) % MINUTES_PER_DAY).toFloat()
        val nowMinutes = (now.toNanoOfDay() / 60_000_000_000.0).toFloat()
        var elapsedMinutes = nowMinutes - startMinute
        if (elapsedMinutes < 0f) {
            elapsedMinutes += MINUTES_PER_DAY.toFloat()
        }
        return WindowCoordinates(
            elapsedMinutes = elapsedMinutes,
            windowMinutes = windowMinutes
        )
    }

    private data class WindowCoordinates(
        val elapsedMinutes: Float,
        val windowMinutes: Float
    )
}
