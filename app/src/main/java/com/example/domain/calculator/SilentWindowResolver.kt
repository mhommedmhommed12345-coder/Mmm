package com.example.domain.calculator

import com.example.domain.model.AppSettings
import com.example.domain.model.ComputedPrayerEntry
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.PrayerType
import com.example.domain.model.SilentWindow

/**
 * Pure Kotlin resolver for Iqamah times, per-prayer Silent windows, and overlap merging.
 *
 * Overlap guarantee: If prayer A's silent window overlaps or touches prayer B's silent window,
 * they are merged into a single continuous SilentWindow so an earlier end timer can never cancel
 * a newer active silent period.
 */
object SilentWindowResolver {

    private const val MILLIS_PER_MINUTE = 60_000L

    fun computeEntriesForDay(
        daily: DailyPrayerTimes,
        settings: AppSettings,
    ): List<ComputedPrayerEntry> {
        return PrayerType.entries.map { prayer ->
            val rule = settings.ruleFor(prayer)
            val adhanMillis = daily.adhanMillis(prayer)
            val iqamahMillis = adhanMillis + rule.iqamahMinutesAfterAdhan * MILLIS_PER_MINUTE
            val silentStartMillis = iqamahMillis - rule.silentBeforeIqamahMinutes * MILLIS_PER_MINUTE
            val silentEndMillis = silentStartMillis + rule.silentDurationMinutes * MILLIS_PER_MINUTE
            ComputedPrayerEntry(
                prayerType = prayer,
                dateIso = daily.dateIso,
                adhanMillis = adhanMillis,
                iqamahMillis = iqamahMillis,
                silentStartMillis = silentStartMillis,
                silentEndMillis = silentEndMillis,
                silentEnabled = rule.silentEnabled && settings.masterSilentEnabled && rule.silentDurationMinutes > 0,
            )
        }
    }

    /**
     * Resolves all enabled silent windows across multiple days and merges overlapping or adjacent
     * intervals into continuous non-overlapping windows.
     */
    fun resolveMergedSilentWindows(
        days: List<DailyPrayerTimes>,
        settings: AppSettings,
    ): List<SilentWindow> {
        if (!settings.masterSilentEnabled) return emptyList()

        val rawWindows = days
            .flatMap { day -> computeEntriesForDay(day, settings) }
            .filter { it.silentEnabled && it.silentEndMillis > it.silentStartMillis }
            .sortedBy { it.silentStartMillis }
            .map { entry ->
                SilentWindow(
                    windowId = "${entry.dateIso}_${entry.prayerType.key}_${entry.silentStartMillis}",
                    primaryPrayer = entry.prayerType,
                    coveredPrayers = listOf(entry.prayerType),
                    startMillis = entry.silentStartMillis,
                    endMillis = entry.silentEndMillis,
                    dateIso = entry.dateIso,
                )
            }

        if (rawWindows.isEmpty()) return emptyList()

        val merged = mutableListOf<SilentWindow>()
        var current = rawWindows.first()

        for (i in 1 until rawWindows.size) {
            val next = rawWindows[i]
            if (next.startMillis <= current.endMillis) {
                current = current.copy(
                    coveredPrayers = (current.coveredPrayers + next.coveredPrayers).distinct(),
                    endMillis = maxOf(current.endMillis, next.endMillis),
                )
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    fun findNextPrayer(
        days: List<DailyPrayerTimes>,
        nowMillis: Long,
    ): Pair<PrayerType, Long>? {
        val candidates = days.flatMap { day ->
            PrayerType.entries.map { prayer -> prayer to day.adhanMillis(prayer) }
        }.sortedBy { it.second }

        return candidates.firstOrNull { it.second > nowMillis }
    }

    fun findActiveWindow(
        windows: List<SilentWindow>,
        nowMillis: Long,
    ): SilentWindow? = windows.firstOrNull { nowMillis in it.startMillis until it.endMillis }

    fun findNextWindow(
        windows: List<SilentWindow>,
        nowMillis: Long,
    ): SilentWindow? = windows.firstOrNull { it.startMillis > nowMillis }
}
