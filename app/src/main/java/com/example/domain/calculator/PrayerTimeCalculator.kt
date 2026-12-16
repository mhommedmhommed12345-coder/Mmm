package com.example.domain.calculator

import com.example.domain.model.AppSettings
import com.example.domain.model.AsrJuristicMethod
import com.example.domain.model.CalculationMethod
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.HighLatitudeRule
import com.example.domain.model.PrayerType
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin astronomical prayer time calculation engine based on Jean Meeus / USNO solar
 * position algorithms (compatible with standard Islamic calculation methods worldwide).
 *
 * Completely decoupled from Android framework, networking, and alarm scheduling.
 */
object PrayerTimeCalculator {

    private const val SUNRISE_SUNSET_ANGLE = 0.833
    private const val DHUHR_SAFETY_MINUTES = 1.0 / 60.0

    /**
     * Computes prayer times for a specific calendar date (year, month 1..12, dayOfMonth 1..31).
     */
    fun calculateForDate(
        year: Int,
        month: Int,
        dayOfMonth: Int,
        latitude: Double,
        longitude: Double,
        timeZoneId: String,
        method: CalculationMethod,
        asrMethod: AsrJuristicMethod,
        highLatitudeRule: HighLatitudeRule,
        manualAdjustments: Map<PrayerType, Int> = emptyMap(),
    ): DailyPrayerTimes {
        val tz = TimeZone.getTimeZone(timeZoneId)
        val dayStartCal = Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val midnightMillis = dayStartCal.timeInMillis
        val noonOffsetMillis = tz.getOffset(midnightMillis + 12L * 3600L * 1000L)
        val tzOffsetHours = noonOffsetMillis / 3_600_000.0

        val jdBase = julianDate(year, month, dayOfMonth) - longitude / (15.0 * 24.0)

        // Initial approximations (fractions of a day)
        var fajr = 5.0 / 24.0
        var sunrise = 6.0 / 24.0
        var dhuhr = 12.0 / 24.0
        var asr = 15.0 / 24.0
        var sunset = 18.0 / 24.0
        var isha = 19.5 / 24.0

        // Two refinement iterations converge to sub-second solar precision
        repeat(2) {
            val fajrHours = computeSunAngleTime(jdBase + fajr, latitude, method.fajrAngle, isMorning = true)
            val sunriseHours = computeSunAngleTime(jdBase + sunrise, latitude, SUNRISE_SUNSET_ANGLE, isMorning = true)
            val dhuhrHours = computeMidDay(jdBase + dhuhr)
            val asrHours = computeAsrTime(jdBase + asr, latitude, asrMethod.shadowFactor)
            val sunsetHours = computeSunAngleTime(jdBase + sunset, latitude, SUNRISE_SUNSET_ANGLE, isMorning = false)
            val ishaHours = if (method.ishaAngle != null) {
                computeSunAngleTime(jdBase + isha, latitude, method.ishaAngle, isMorning = false)
            } else {
                sunsetHours + (method.ishaIntervalMinutes ?: 90) / 60.0
            }

            if (!fajrHours.isNaN()) fajr = fajrHours / 24.0
            if (!sunriseHours.isNaN()) sunrise = sunriseHours / 24.0
            dhuhr = dhuhrHours / 24.0
            if (!asrHours.isNaN()) asr = asrHours / 24.0
            if (!sunsetHours.isNaN()) sunset = sunsetHours / 24.0
            if (!ishaHours.isNaN()) isha = ishaHours / 24.0
        }

        // Convert to local clock hours
        val lonTzShift = tzOffsetHours - longitude / 15.0
        var fajrLocal = fajr * 24.0 + lonTzShift
        val sunriseLocal = sunrise * 24.0 + lonTzShift
        val dhuhrLocal = dhuhr * 24.0 + lonTzShift + DHUHR_SAFETY_MINUTES
        val asrLocal = asr * 24.0 + lonTzShift
        val maghribLocal = sunset * 24.0 + lonTzShift
        var ishaLocal = if (method.ishaAngle != null) {
            isha * 24.0 + lonTzShift
        } else {
            maghribLocal + (method.ishaIntervalMinutes ?: 90) / 60.0
        }

        // Apply high-latitude fallback adjustments when twilight fails or exceeds safe night bounds
        val nightDuration = positiveHourDiff(maghribLocal, sunriseLocal)
        if (nightDuration > 0.0 && nightDuration < 24.0) {
            val fajrPortion = nightPortion(method.fajrAngle, highLatitudeRule) * nightDuration
            val fajrDiff = positiveHourDiff(fajrLocal, sunriseLocal)
            if (fajrLocal.isNaN() || fajrDiff > fajrPortion || fajrDiff > 12.0) {
                fajrLocal = sunriseLocal - fajrPortion
            }

            if (method.ishaAngle != null) {
                val ishaPortion = nightPortion(method.ishaAngle, highLatitudeRule) * nightDuration
                val ishaDiff = positiveHourDiff(maghribLocal, ishaLocal)
                if (ishaLocal.isNaN() || ishaDiff > ishaPortion || ishaDiff > 12.0) {
                    ishaLocal = maghribLocal + ishaPortion
                }
            }
        }

        fun toEpochMillis(localHours: Double, prayer: PrayerType? = null): Long {
            val adjustment = prayer?.let { manualAdjustments[it] ?: 0 } ?: 0
            val roundedMinutes = (localHours * 60.0).roundToLong() + adjustment
            return midnightMillis + roundedMinutes * 60_000L
        }

        val dateIso = String.format(Locale.US, "%04d-%02d-%02d", year, month, dayOfMonth)
        return DailyPrayerTimes(
            dateIso = dateIso,
            timeZoneId = timeZoneId,
            fajrMillis = toEpochMillis(fajrLocal, PrayerType.FAJR),
            sunriseMillis = toEpochMillis(sunriseLocal),
            dhuhrMillis = toEpochMillis(dhuhrLocal, PrayerType.DHUHR),
            asrMillis = toEpochMillis(asrLocal, PrayerType.ASR),
            maghribMillis = toEpochMillis(maghribLocal, PrayerType.MAGHRIB),
            ishaMillis = toEpochMillis(ishaLocal, PrayerType.ISHA),
            source = "حساب فلكي محلي",
        )
    }

    /**
     * Generates [daysCount] consecutive days starting from [startOffsetDays] relative to [anchorEpochMillis].
     */
    fun calculateRange(
        settings: AppSettings,
        anchorEpochMillis: Long = System.currentTimeMillis(),
        startOffsetDays: Int = 0,
        daysCount: Int = 35,
    ): List<DailyPrayerTimes> {
        val lat = settings.location.latitude ?: return emptyList()
        val lon = settings.location.longitude ?: return emptyList()
        val tzId = settings.location.timeZoneId.ifBlank { TimeZone.getDefault().id }
        val tz = TimeZone.getTimeZone(tzId)
        val adjustments = PrayerType.entries.associateWith { settings.ruleFor(it).manualAdjustmentMinutes }

        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = anchorEpochMillis
            add(Calendar.DAY_OF_YEAR, startOffsetDays)
        }

        return buildList(daysCount) {
            repeat(daysCount) {
                add(
                    calculateForDate(
                        year = cal.get(Calendar.YEAR),
                        month = cal.get(Calendar.MONTH) + 1,
                        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                        latitude = lat,
                        longitude = lon,
                        timeZoneId = tzId,
                        method = settings.calculationMethod,
                        asrMethod = settings.asrMethod,
                        highLatitudeRule = settings.highLatitudeRule,
                        manualAdjustments = adjustments,
                    )
                )
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /**
     * Computes solar declination (degrees) and equation of time (hours) for Julian Date [jd].
     */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dSin(g) + 0.020 * dSin(2.0 * g))
        val e = 23.439 - 0.00000036 * d

        val ra = dAtan2(dCos(e) * dSin(l), dCos(l)) / 15.0
        val declination = dAsin(dSin(e) * dSin(l))
        val eqTime = q / 15.0 - fixHour(ra)
        return declination to eqTime
    }

    private fun computeMidDay(jd: Double): Double {
        val (_, eqTime) = sunPosition(jd)
        return fixHour(12.0 - eqTime)
    }

    private fun computeSunAngleTime(
        jd: Double,
        latitude: Double,
        angleDegrees: Double,
        isMorning: Boolean,
    ): Double {
        val (decl, _) = sunPosition(jd)
        val noon = computeMidDay(jd)
        val numerator = -dSin(angleDegrees) - dSin(decl) * dSin(latitude)
        val denominator = dCos(decl) * dCos(latitude)
        if (abs(denominator) < 1e-9) return Double.NaN
        val cosH = numerator / denominator
        if (cosH < -1.0 || cosH > 1.0) return Double.NaN
        val hourAngle = dAcos(cosH) / 15.0
        return if (isMorning) noon - hourAngle else noon + hourAngle
    }

    private fun computeAsrTime(
        jd: Double,
        latitude: Double,
        shadowFactor: Double,
    ): Double {
        val (decl, _) = sunPosition(jd)
        val angle = -dAcot(shadowFactor + dTan(abs(latitude - decl)))
        return computeSunAngleTime(jd, latitude, angle, isMorning = false)
    }

    private fun nightPortion(angle: Double, rule: HighLatitudeRule): Double = when (rule) {
        HighLatitudeRule.MIDDLE_OF_NIGHT -> 0.5
        HighLatitudeRule.SEVENTH_OF_NIGHT -> 1.0 / 7.0
        HighLatitudeRule.TWILIGHT_ANGLE -> angle / 60.0
    }

    private fun positiveHourDiff(t1: Double, t2: Double): Double = fixHour(t2 - t1)

    private fun fixAngle(a: Double): Double {
        var r = a - 360.0 * floor(a / 360.0)
        if (r < 0) r += 360.0
        return r
    }

    private fun fixHour(h: Double): Double {
        var r = h - 24.0 * floor(h / 24.0)
        if (r < 0) r += 24.0
        return r
    }

    private fun dSin(deg: Double): Double = sin(Math.toRadians(deg))
    private fun dCos(deg: Double): Double = cos(Math.toRadians(deg))
    private fun dTan(deg: Double): Double = tan(Math.toRadians(deg))
    private fun dAsin(x: Double): Double = Math.toDegrees(asin(x.coerceIn(-1.0, 1.0)))
    private fun dAcos(x: Double): Double = Math.toDegrees(acos(x.coerceIn(-1.0, 1.0)))
    private fun dAtan2(y: Double, x: Double): Double = Math.toDegrees(atan2(y, x))
    private fun dAcot(x: Double): Double = Math.toDegrees(atan(1.0 / x))
}
