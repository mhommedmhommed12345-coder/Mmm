package com.example.data.repository

import com.example.data.local.DailyPrayerEntity
import com.example.data.local.PrayerDao
import com.example.data.local.ScheduleLogEntity
import com.example.data.local.SettingsDataStore
import com.example.data.remote.AladhanApiService
import com.example.data.remote.AladhanDayData
import com.example.domain.calculator.PrayerTimeCalculator
import com.example.domain.model.AppSettings
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.PrayerType
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PrayerRepository(
    private val prayerDao: PrayerDao,
    val settingsStore: SettingsDataStore,
    private val apiService: AladhanApiService = AladhanApiService.create(),
) {

    val settingsFlow: Flow<AppSettings> = settingsStore.settingsFlow
    val audioSessionFlow = settingsStore.audioSessionFlow

    fun observeUpcomingDays(anchorMillis: Long = System.currentTimeMillis()): Flow<List<DailyPrayerTimes>> {
        val todayIso = formatIsoDate(anchorMillis, TimeZone.getDefault().id)
        return prayerDao.observeUpcomingDays(todayIso).map { list -> list.map { it.toDomain() } }
    }

    fun observeCachedDaysCount(anchorMillis: Long = System.currentTimeMillis()): Flow<Int> {
        val todayIso = formatIsoDate(anchorMillis, TimeZone.getDefault().id)
        return prayerDao.observeCachedDaysCount(todayIso)
    }

    fun observeRecentLogs(): Flow<List<ScheduleLogEntity>> = prayerDao.observeRecentLogs()

    suspend fun logEvent(category: String, message: String, isWarning: Boolean = false) {
        prayerDao.insertLog(
            ScheduleLogEntity(
                timestampMillis = System.currentTimeMillis(),
                category = category,
                message = message,
                isWarning = isWarning,
            )
        )
        prayerDao.trimOldLogs()
    }

    /**
     * Computes 35 days (yesterday + today + 33 days ahead) using the local astronomical engine
     * and stores them in Room so the app runs seamlessly offline for over a month.
     */
    suspend fun rebuildLocalOfflineCache(anchorMillis: Long = System.currentTimeMillis()): List<DailyPrayerTimes> {
        val settings = settingsStore.getSettings()
        if (!settings.location.hasValidLocation) return emptyList()

        val calculated = PrayerTimeCalculator.calculateRange(
            settings = settings,
            anchorEpochMillis = anchorMillis,
            startOffsetDays = -1,
            daysCount = 36,
        )
        val now = System.currentTimeMillis()
        prayerDao.clearPrayerTimes()
        prayerDao.upsertAll(calculated.map { DailyPrayerEntity.fromDomain(it, now) })
        settingsStore.recordSyncMetadata(
            syncMillis = settings.lastOnlineSyncMillis,
            source = "حساب فلكي محلي",
            errorNotice = "",
        )
        return calculated
    }

    /**
     * Ensures cached days exist for scheduling (at least today + 7 days ahead).
     * Automatically recalculates locally if cache is empty, stale, or timezone changed.
     */
    suspend fun ensureScheduleDaysAvailable(anchorMillis: Long = System.currentTimeMillis()): List<DailyPrayerTimes> {
        val settings = settingsStore.getSettings()
        if (!settings.location.hasValidLocation) return emptyList()

        val tzId = settings.location.timeZoneId.ifBlank { TimeZone.getDefault().id }
        val todayIso = formatIsoDate(anchorMillis, tzId)
        val yesterdayIso = formatIsoDate(anchorMillis - 86_400_000L, tzId)
        val cached = prayerDao.getUpcomingDays(yesterdayIso, limit = 40).map { it.toDomain() }

        val hasTodayAndTomorrow = cached.count { it.dateIso >= todayIso } >= 7
        val timeZoneMatches = cached.firstOrNull()?.timeZoneId == tzId

        return if (hasTodayAndTomorrow && timeZoneMatches) {
            cached
        } else {
            rebuildLocalOfflineCache(anchorMillis)
        }
    }

    /**
     * Attempts online synchronization via Aladhan public calendar API when network is connected,
     * applying user manual adjustments and caching 2 full months locally in Room.
     * Falls back seamlessly to local astronomical calculations if network fails.
     */
    suspend fun syncOnlineCalendar(anchorMillis: Long = System.currentTimeMillis()): Result<Int> {
        val settings = settingsStore.getSettings()
        val lat = settings.location.latitude
        val lon = settings.location.longitude
        if (lat == null || lon == null) {
            return Result.failure(IllegalStateException("لم يتم تحديد الموقع بعد"))
        }

        return try {
            val tzId = settings.location.timeZoneId.ifBlank { TimeZone.getDefault().id }
            val tz = TimeZone.getTimeZone(tzId)
            val cal = Calendar.getInstance(tz).apply { timeInMillis = anchorMillis }
            val currentYear = cal.get(Calendar.YEAR)
            val currentMonth = cal.get(Calendar.MONTH) + 1

            cal.add(Calendar.MONTH, 1)
            val nextYear = cal.get(Calendar.YEAR)
            val nextMonth = cal.get(Calendar.MONTH) + 1

            val resp1 = apiService.getMonthlyCalendar(
                year = currentYear,
                month = currentMonth,
                latitude = lat,
                longitude = lon,
                method = settings.calculationMethod.aladhanMethodId,
                school = settings.asrMethod.aladhanSchoolId,
            )
            val resp2 = apiService.getMonthlyCalendar(
                year = nextYear,
                month = nextMonth,
                latitude = lat,
                longitude = lon,
                method = settings.calculationMethod.aladhanMethodId,
                school = settings.asrMethod.aladhanSchoolId,
            )

            val allRemoteDays = (resp1.data + resp2.data).mapNotNull { dayData ->
                parseAladhanDay(dayData, tzId, settings)
            }

            if (allRemoteDays.isEmpty()) {
                val fallback = rebuildLocalOfflineCache(anchorMillis)
                return Result.success(fallback.size)
            }

            val now = System.currentTimeMillis()
            val yesterdayIso = formatIsoDate(anchorMillis - 86_400_000L, tzId)
            prayerDao.upsertAll(allRemoteDays.map { DailyPrayerEntity.fromDomain(it, now) })
            prayerDao.deleteOlderThan(yesterdayIso)

            settingsStore.recordSyncMetadata(
                syncMillis = now,
                source = "مزامنة عبر الإنترنت",
                errorNotice = "",
            )
            logEvent("SYNC", "تم تحديث ${allRemoteDays.size} يوماً من المواقيت عبر الإنترنت")
            Result.success(allRemoteDays.size)
        } catch (e: Exception) {
            // Guarantee offline continuity even if online sync fails
            rebuildLocalOfflineCache(anchorMillis)
            logEvent(
                category = "SYNC",
                message = "تعذر الاتصال بالإنترنت؛ تم الاعتماد على الحساب الفلكي المحلي",
                isWarning = false,
            )
            Result.failure(e)
        }
    }

    private fun parseAladhanDay(
        day: AladhanDayData,
        fallbackTzId: String,
        settings: AppSettings,
    ): DailyPrayerTimes? {
        val parts = day.date.gregorian.date.split("-")
        if (parts.size != 3) return null
        val d = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val y = parts[2].toIntOrNull() ?: return null
        val tzId = day.meta?.timezone?.takeIf { it.isNotBlank() } ?: fallbackTzId
        val tz = TimeZone.getTimeZone(tzId)

        fun parseClock(raw: String, prayer: PrayerType?): Long? {
            val clean = raw.substringBefore(" ").trim()
            val hm = clean.split(":")
            if (hm.size < 2) return null
            val hour = hm[0].toIntOrNull() ?: return null
            val minute = hm[1].toIntOrNull() ?: return null
            val adjustment = prayer?.let { settings.ruleFor(it).manualAdjustmentMinutes } ?: 0
            return Calendar.getInstance(tz).apply {
                set(Calendar.YEAR, y)
                set(Calendar.MONTH, m - 1)
                set(Calendar.DAY_OF_MONTH, d)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, adjustment)
            }.timeInMillis
        }

        val fajr = parseClock(day.timings.fajr, PrayerType.FAJR) ?: return null
        val sunrise = parseClock(day.timings.sunrise, null) ?: return null
        val dhuhr = parseClock(day.timings.dhuhr, PrayerType.DHUHR) ?: return null
        val asr = parseClock(day.timings.asr, PrayerType.ASR) ?: return null
        val maghrib = parseClock(day.timings.maghrib, PrayerType.MAGHRIB) ?: return null
        val isha = parseClock(day.timings.isha, PrayerType.ISHA) ?: return null

        val dateIso = String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
        return DailyPrayerTimes(
            dateIso = dateIso,
            timeZoneId = tzId,
            fajrMillis = fajr,
            sunriseMillis = sunrise,
            dhuhrMillis = dhuhr,
            asrMillis = asr,
            maghribMillis = maghrib,
            ishaMillis = isha,
            source = "مزامنة عبر الإنترنت",
        )
    }

    companion object {
        fun formatIsoDate(epochMillis: Long, timeZoneId: String): String {
            val cal = Calendar.getInstance(TimeZone.getTimeZone(timeZoneId)).apply {
                timeInMillis = epochMillis
            }
            return String.format(
                Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
            )
        }
    }
}
