package com.crease.reader.domain.usecase

import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ResolveReaderAppearanceUseCaseTest {

    private val useCase = ResolveReaderAppearanceUseCase()

    @Test
    fun fallsBackToGlobalAndSunsetScheduleWhenBookIsNullOrHasNoOverrides() {
        val prefs = ReaderPreferences(
            globalTheme = ReaderTheme.SOFT_SEPIA,
            kelvinTemperature = 6500,
            autoSunsetWarmth = true,
            sunsetStartHour = 20,
            sunriseEndHour = 6
        )

        // Daylight outside window
        val daytime = useCase(
            book = null,
            preferences = prefs,
            now = LocalTime.of(14, 0)
        )
        assertEquals(ReaderTheme.SOFT_SEPIA, daytime.theme)
        assertEquals(6500, daytime.kelvin)
        assertFalse(daytime.isUsingBookOverride)
        assertFalse(daytime.isSunsetScheduleActive)

        // Nighttime inside window without book overrides
        val bookNoOverrides = sampleBook()
        val nighttime = useCase(
            book = bookNoOverrides,
            preferences = prefs,
            now = LocalTime.of(22, 30)
        )
        assertEquals(ReaderTheme.SOFT_SEPIA, nighttime.theme)
        assertEquals(SunsetWarmthScheduler.DEFAULT_SUNSET_TARGET_KELVIN, nighttime.kelvin)
        assertFalse(nighttime.isUsingBookOverride)
        assertTrue(nighttime.isSunsetScheduleActive)
    }

    @Test
    fun perBookThemeAndKelvinOverridesTakePrecedenceOverGlobalAndSunset() {
        val prefs = ReaderPreferences(
            globalTheme = ReaderTheme.WARM_CREAM,
            kelvinTemperature = 5000,
            autoSunsetWarmth = true,
            sunsetStartHour = 20,
            sunriseEndHour = 6
        )
        val bookWithOverrides = sampleBook(
            customThemeOverride = ReaderTheme.OLED_CHARCOAL,
            customKelvinOverride = 1200 // clamped to 2700K
        )

        val resolved = useCase(
            book = bookWithOverrides,
            preferences = prefs,
            now = LocalTime.of(23, 0)
        )
        assertEquals(ReaderTheme.OLED_CHARCOAL, resolved.theme)
        assertEquals(2700, resolved.kelvin)
        assertTrue(resolved.isUsingBookOverride)
        assertFalse(resolved.isSunsetScheduleActive)
    }

    @Test
    fun partialThemeOverrideStillUsesSunsetScheduleWhenKelvinOverrideIsNull() {
        val prefs = ReaderPreferences(
            globalTheme = ReaderTheme.WARM_CREAM,
            kelvinTemperature = 4200,
            autoSunsetWarmth = true,
            sunsetStartHour = 20,
            sunriseEndHour = 6
        )
        val bookThemeOnly = sampleBook(
            customThemeOverride = ReaderTheme.MATTE_EINK,
            customKelvinOverride = null
        )

        val nightResolved = useCase(
            book = bookThemeOnly,
            preferences = prefs,
            now = LocalTime.of(23, 0)
        )
        assertEquals(ReaderTheme.MATTE_EINK, nightResolved.theme)
        assertEquals(4200, nightResolved.kelvin)
        assertTrue(nightResolved.isUsingBookOverride)
        assertTrue(nightResolved.isSunsetScheduleActive)

        val dayResolved = useCase(
            book = bookThemeOnly,
            preferences = prefs,
            now = LocalTime.of(12, 0)
        )
        assertEquals(ReaderTheme.MATTE_EINK, dayResolved.theme)
        assertEquals(6500, dayResolved.kelvin)
        assertTrue(dayResolved.isUsingBookOverride)
        assertFalse(dayResolved.isSunsetScheduleActive)
    }

    @Test
    fun partialKelvinOverrideSuppressesSunsetScheduleAndUsesGlobalTheme() {
        val prefs = ReaderPreferences(
            globalTheme = ReaderTheme.SOFT_SEPIA,
            kelvinTemperature = 6500,
            autoSunsetWarmth = true,
            sunsetStartHour = 20,
            sunriseEndHour = 6
        )
        val bookKelvinOnly = sampleBook(
            customThemeOverride = null,
            customKelvinOverride = 4800
        )

        val resolved = useCase(
            book = bookKelvinOnly,
            preferences = prefs,
            now = LocalTime.of(23, 0)
        )
        assertEquals(ReaderTheme.SOFT_SEPIA, resolved.theme)
        assertEquals(4800, resolved.kelvin)
        assertTrue(resolved.isUsingBookOverride)
        assertFalse(resolved.isSunsetScheduleActive)
    }

    private fun sampleBook(
        customThemeOverride: ReaderTheme? = null,
        customKelvinOverride: Int? = null
    ): Book = Book(
        id = "book-1",
        title = "Sample",
        uriString = "content://sample/1",
        fileHash = "hash",
        customThemeOverride = customThemeOverride,
        customKelvinOverride = customKelvinOverride,
        createdAt = 1L,
        updatedAt = 1L
    )
}
