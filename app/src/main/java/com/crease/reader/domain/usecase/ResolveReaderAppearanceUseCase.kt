package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import java.time.LocalTime
import javax.inject.Inject

/**
 * Effective theme and Kelvin temperature resolved for a book and current local clock time.
 */
data class ResolvedReaderAppearance(
    val theme: ReaderTheme,
    val kelvin: Int,
    val isUsingBookOverride: Boolean,
    val isSunsetScheduleActive: Boolean
)

/**
 * Resolves the effective eye-comfort appearance by layering per-book theme/Kelvin overrides
 * ahead of global preferences and [SunsetWarmthScheduler].
 */
class ResolveReaderAppearanceUseCase @Inject constructor() {

    operator fun invoke(
        book: Book?,
        preferences: ReaderPreferences,
        now: LocalTime = LocalTime.now()
    ): ResolvedReaderAppearance {
        val effectiveTheme = book?.customThemeOverride ?: preferences.globalTheme
        val scheduledOrGlobalKelvin = SunsetWarmthScheduler.resolveEffectiveKelvin(
            baseKelvin = preferences.kelvinTemperature,
            autoSunsetWarmth = preferences.autoSunsetWarmth,
            sunsetStartHour = preferences.sunsetStartHour,
            sunriseEndHour = preferences.sunriseEndHour,
            now = now
        )
        val effectiveKelvin = book?.customKelvinOverride?.let(BlueLightMatrixFactory::clampKelvin)
            ?: scheduledOrGlobalKelvin
        val isUsingBookOverride =
            book?.customThemeOverride != null || book?.customKelvinOverride != null
        val isSunsetScheduleActive = book?.customKelvinOverride == null &&
            preferences.autoSunsetWarmth &&
            SunsetWarmthScheduler.isWithinWarmthWindow(
                sunsetStartHour = preferences.sunsetStartHour,
                sunriseEndHour = preferences.sunriseEndHour,
                now = now
            )

        return ResolvedReaderAppearance(
            theme = effectiveTheme,
            kelvin = effectiveKelvin,
            isUsingBookOverride = isUsingBookOverride,
            isSunsetScheduleActive = isSunsetScheduleActive
        )
    }
}
