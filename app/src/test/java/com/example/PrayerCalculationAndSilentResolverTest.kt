package com.example

import com.example.domain.calculator.PrayerTimeCalculator
import com.example.domain.calculator.SilentWindowResolver
import com.example.domain.model.AppSettings
import com.example.domain.model.AsrJuristicMethod
import com.example.domain.model.CalculationMethod
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.HighLatitudeRule
import com.example.domain.model.LocationConfig
import com.example.domain.model.PrayerRuleConfig
import com.example.domain.model.PrayerType
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalculationAndSilentResolverTest {

    @Test
    fun `astronomical calculator produces strictly ordered valid times across global cities`() {
        val cities = listOf(
            Triple("Riyadh", 24.7136 to 46.6753, "Asia/Riyadh" to CalculationMethod.UMM_AL_QURA),
            Triple("Cairo", 30.0444 to 31.2357, "Africa/Cairo" to CalculationMethod.EGYPTIAN),
            Triple("London", 51.5074 to -0.1278, "Europe/London" to CalculationMethod.MUSLIM_WORLD_LEAGUE),
            Triple("New York", 40.7128 to -74.0060, "America/New_York" to CalculationMethod.ISNA),
            Triple("Oslo Summer High Lat", 59.9139 to 10.7522, "Europe/Oslo" to CalculationMethod.MUSLIM_WORLD_LEAGUE),
        )

        for ((cityName, coords, tzMethod) in cities) {
            val times = PrayerTimeCalculator.calculateForDate(
                year = 2026,
                month = 6,
                dayOfMonth = 21,
                latitude = coords.first,
                longitude = coords.second,
                timeZoneId = tzMethod.first,
                method = tzMethod.second,
                asrMethod = AsrJuristicMethod.SHAFII,
                highLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
            )

            assertTrue("$cityName: Fajr < Sunrise", times.fajrMillis < times.sunriseMillis)
            assertTrue("$cityName: Sunrise < Dhuhr", times.sunriseMillis < times.dhuhrMillis)
            assertTrue("$cityName: Dhuhr < Asr", times.dhuhrMillis < times.asrMillis)
            assertTrue("$cityName: Asr < Maghrib", times.asrMillis < times.maghribMillis)
            assertTrue("$cityName: Maghrib < Isha", times.maghribMillis < times.ishaMillis)
        }
    }

    @Test
    fun `hanafi asr is later than shafii asr and manual adjustments shift exact minutes`() {
        val shafii = PrayerTimeCalculator.calculateForDate(
            year = 2026,
            month = 3,
            dayOfMonth = 15,
            latitude = 24.7136,
            longitude = 46.6753,
            timeZoneId = "Asia/Riyadh",
            method = CalculationMethod.UMM_AL_QURA,
            asrMethod = AsrJuristicMethod.SHAFII,
            highLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
        )
        val hanafi = PrayerTimeCalculator.calculateForDate(
            year = 2026,
            month = 3,
            dayOfMonth = 15,
            latitude = 24.7136,
            longitude = 46.6753,
            timeZoneId = "Asia/Riyadh",
            method = CalculationMethod.UMM_AL_QURA,
            asrMethod = AsrJuristicMethod.HANAFI,
            highLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
        )
        assertTrue("Hanafi Asr must be later than Shafii Asr", hanafi.asrMillis > shafii.asrMillis)

        val adjusted = PrayerTimeCalculator.calculateForDate(
            year = 2026,
            month = 3,
            dayOfMonth = 15,
            latitude = 24.7136,
            longitude = 46.6753,
            timeZoneId = "Asia/Riyadh",
            method = CalculationMethod.UMM_AL_QURA,
            asrMethod = AsrJuristicMethod.SHAFII,
            highLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
            manualAdjustments = mapOf(PrayerType.MAGHRIB to 4, PrayerType.FAJR to -3),
        )
        assertEquals(shafii.maghribMillis + 4 * 60_000L, adjusted.maghribMillis)
        assertEquals(shafii.fajrMillis - 3 * 60_000L, adjusted.fajrMillis)
    }

    @Test
    fun `default iqamah and silent rules match specification exactly`() {
        val settings = AppSettings()
        val baseAdhan = 1_700_000_000_000L
        val daily = DailyPrayerTimes(
            dateIso = "2026-12-15",
            timeZoneId = "UTC",
            fajrMillis = baseAdhan,
            sunriseMillis = baseAdhan + 90 * 60_000L,
            dhuhrMillis = baseAdhan + 420 * 60_000L,
            asrMillis = baseAdhan + 600 * 60_000L,
            maghribMillis = baseAdhan + 780 * 60_000L,
            ishaMillis = baseAdhan + 870 * 60_000L,
        )

        val entries = SilentWindowResolver.computeEntriesForDay(daily, settings)
        val fajr = entries.first { it.prayerType == PrayerType.FAJR }

        // Default: Iqamah = Adhan + 30 min; Silent starts 5 min before Iqamah (Adhan + 25 min); lasts 20 min (Adhan + 45 min)
        assertEquals(baseAdhan + 30 * 60_000L, fajr.iqamahMillis)
        assertEquals(baseAdhan + 25 * 60_000L, fajr.silentStartMillis)
        assertEquals(baseAdhan + 45 * 60_000L, fajr.silentEndMillis)
        assertTrue(fajr.silentEnabled)
    }

    @Test
    fun `disabling one prayer does not affect other prayers`() {
        val customRules = AppSettings.defaultPrayerRules().toMutableMap().apply {
            put(PrayerType.FAJR, PrayerRuleConfig(silentEnabled = false))
        }
        val settings = AppSettings(prayerRules = customRules)
        val base = 1_700_000_000_000L
        val daily = DailyPrayerTimes(
            dateIso = "2026-12-15",
            timeZoneId = "UTC",
            fajrMillis = base,
            sunriseMillis = base + 60 * 60_000L,
            dhuhrMillis = base + 400 * 60_000L,
            asrMillis = base + 600 * 60_000L,
            maghribMillis = base + 800 * 60_000L,
            ishaMillis = base + 900 * 60_000L,
        )

        val windows = SilentWindowResolver.resolveMergedSilentWindows(listOf(daily), settings)
        assertEquals(4, windows.size)
        assertFalse(windows.any { it.primaryPrayer == PrayerType.FAJR })
        assertTrue(windows.any { it.primaryPrayer == PrayerType.DHUHR })
    }

    @Test
    fun `overlapping silent windows merge cleanly so older end timer cannot cancel newer prayer`() {
        val base = 1_700_000_000_000L
        val maghribAdhan = base + 18 * 3600_000L
        val ishaAdhan = maghribAdhan + 45 * 60_000L // 45 min after Maghrib

        val customRules = AppSettings.defaultPrayerRules().toMutableMap().apply {
            // Maghrib: Iqamah +10m, Silent before 5m (M+5m), duration 60m -> [M+5m .. M+65m]
            put(
                PrayerType.MAGHRIB,
                PrayerRuleConfig(
                    iqamahMinutesAfterAdhan = 10,
                    silentEnabled = true,
                    silentBeforeIqamahMinutes = 5,
                    silentDurationMinutes = 60,
                ),
            )
            // Isha (M+45m): Iqamah +15m (M+60m), Silent before 5m (M+55m), duration 30m -> [M+55m .. M+85m]
            put(
                PrayerType.ISHA,
                PrayerRuleConfig(
                    iqamahMinutesAfterAdhan = 15,
                    silentEnabled = true,
                    silentBeforeIqamahMinutes = 5,
                    silentDurationMinutes = 30,
                ),
            )
        }
        val settings = AppSettings(prayerRules = customRules)
        val daily = DailyPrayerTimes(
            dateIso = "2026-12-15",
            timeZoneId = "UTC",
            fajrMillis = base + 5 * 3600_000L,
            sunriseMillis = base + 6 * 3600_000L,
            dhuhrMillis = base + 12 * 3600_000L,
            asrMillis = base + 15 * 3600_000L,
            maghribMillis = maghribAdhan,
            ishaMillis = ishaAdhan,
        )

        val merged = SilentWindowResolver.resolveMergedSilentWindows(listOf(daily), settings)
        // Fajr, Dhuhr, Asr, and 1 merged Maghrib+Isha window = 4 total
        assertEquals(4, merged.size)
        val maghribIshaWindow = merged.last()
        assertEquals(listOf(PrayerType.MAGHRIB, PrayerType.ISHA), maghribIshaWindow.coveredPrayers)
        assertEquals(maghribAdhan + 5 * 60_000L, maghribIshaWindow.startMillis)
        assertEquals(maghribAdhan + 85 * 60_000L, maghribIshaWindow.endMillis)
    }

    @Test
    fun `35 day offline calculation generates continuous schedule without network`() {
        val settings = AppSettings(
            location = LocationConfig(
                latitude = 21.4225,
                longitude = 39.8262,
                cityName = "مكة المكرمة",
                timeZoneId = "Asia/Riyadh",
            ),
            calculationMethod = CalculationMethod.UMM_AL_QURA,
        )
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Riyadh")).apply {
            set(2026, Calendar.DECEMBER, 15, 10, 0, 0)
        }
        val days = PrayerTimeCalculator.calculateRange(
            settings = settings,
            anchorEpochMillis = cal.timeInMillis,
            startOffsetDays = 0,
            daysCount = 35,
        )
        assertEquals(35, days.size)
        assertNotEquals(days.first().dateIso, days.last().dateIso)
        assertEquals("2026-12-15", days.first().dateIso)
    }
}
