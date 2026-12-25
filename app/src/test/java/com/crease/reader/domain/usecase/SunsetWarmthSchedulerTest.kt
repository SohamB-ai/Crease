package com.crease.reader.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SunsetWarmthSchedulerTest {

    @Test
    fun disabledAutoSunsetReturnsClampedBaseKelvinAtAllHours() {
        assertEquals(
            2700,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 1800,
                autoSunsetWarmth = false,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(23, 0)
            )
        )
        assertEquals(
            5200,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 5200,
                autoSunsetWarmth = false,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(12, 0)
            )
        )
        assertEquals(
            6500,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 7800,
                autoSunsetWarmth = false,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(2, 0)
            )
        )
    }

    @Test
    fun overnightWrapAroundWindowHandlesBeforeMidnightAndAfterMidnightCleanly() {
        // 20:00 -> 06:00
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(12, 0)))
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(19, 59)))
        assertTrue(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(20, 0)))
        assertTrue(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(23, 59)))
        assertTrue(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(0, 0)))
        assertTrue(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(3, 15)))
        assertTrue(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(5, 59)))
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(6, 0)))
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(20, 6, LocalTime.of(6, 1)))
    }

    @Test
    fun thirtyMinuteSunsetAndSunriseRampsInterpolateSmoothly() {
        // Sunset ramp [20:00, 20:30]
        assertEquals(0f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(19, 45)), 0.0001f)
        assertEquals(0f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(20, 0)), 0.0001f)
        assertEquals(0.5f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(20, 15)), 0.0001f)
        assertEquals(1f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(20, 30)), 0.0001f)

        // Middle of night across midnight
        assertEquals(1f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(23, 59)), 0.0001f)
        assertEquals(1f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(0, 0)), 0.0001f)
        assertEquals(1f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(2, 0)), 0.0001f)

        // Sunrise ramp [05:30, 06:00]
        assertEquals(1f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(5, 30)), 0.0001f)
        assertEquals(0.5f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(5, 45)), 0.0001f)
        assertEquals(1f / 30f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(5, 59)), 0.0001f)
        assertEquals(0f, SunsetWarmthScheduler.warmthFraction(20, 6, LocalTime.of(6, 0)), 0.0001f)
    }

    @Test
    fun equalStartAndEndHoursAreSafeAndReturnZeroWarmth() {
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(20, 20, LocalTime.of(20, 0)))
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(20, 20, LocalTime.of(22, 0)))
        assertEquals(0f, SunsetWarmthScheduler.warmthFraction(20, 20, LocalTime.of(22, 0)), 0.0001f)
        assertEquals(
            6500,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 4000,
                autoSunsetWarmth = true,
                sunsetStartHour = 20,
                sunriseEndHour = 20,
                now = LocalTime.of(22, 0)
            )
        )
    }

    @Test
    fun sameDayWindowAndDefaultNightTargetWorkCleanly() {
        // Same-day window 09:00 -> 17:00
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(9, 17, LocalTime.of(8, 59)))
        assertEquals(0.5f, SunsetWarmthScheduler.warmthFraction(9, 17, LocalTime.of(9, 15)), 0.0001f)
        assertEquals(1f, SunsetWarmthScheduler.warmthFraction(9, 17, LocalTime.of(13, 0)), 0.0001f)
        assertEquals(0.5f, SunsetWarmthScheduler.warmthFraction(9, 17, LocalTime.of(16, 45)), 0.0001f)
        assertFalse(SunsetWarmthScheduler.isWithinWarmthWindow(9, 17, LocalTime.of(17, 0)))

        // Base >= 6400 uses DEFAULT_SUNSET_TARGET_KELVIN (3800K) as night target
        assertEquals(
            6500,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 6500,
                autoSunsetWarmth = true,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(14, 0)
            )
        )
        assertEquals(
            SunsetWarmthScheduler.DEFAULT_SUNSET_TARGET_KELVIN,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 6500,
                autoSunsetWarmth = true,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(23, 0)
            )
        )
        // Midpoint between 6500 and 3800 is 5150
        assertEquals(
            5150,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 6400,
                autoSunsetWarmth = true,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(20, 15)
            )
        )

        // Custom warm night target (< 6400) interpolates between 6500 and custom target
        assertEquals(
            4850,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 3200,
                autoSunsetWarmth = true,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(20, 15)
            )
        )
        assertEquals(
            3200,
            SunsetWarmthScheduler.resolveEffectiveKelvin(
                baseKelvin = 3200,
                autoSunsetWarmth = true,
                sunsetStartHour = 20,
                sunriseEndHour = 6,
                now = LocalTime.of(1, 0)
            )
        )
    }
}
