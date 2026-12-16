package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ArabicDateTimeFormatter {

    private val arabicLocale = Locale("ar")

    fun formatTime12h(epochMillis: Long, timeZoneId: String): String {
        if (epochMillis <= 0L) return "--:--"
        val sdf = SimpleDateFormat("hh:mm a", arabicLocale).apply {
            timeZone = TimeZone.getTimeZone(timeZoneId.ifBlank { TimeZone.getDefault().id })
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatFullArabicDate(epochMillis: Long, timeZoneId: String): String {
        val sdf = SimpleDateFormat("EEEE، d MMMM yyyy", arabicLocale).apply {
            timeZone = TimeZone.getTimeZone(timeZoneId.ifBlank { TimeZone.getDefault().id })
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatDateTimeShort(epochMillis: Long, timeZoneId: String = TimeZone.getDefault().id): String {
        if (epochMillis <= 0L) return "لم يتم بعد"
        val sdf = SimpleDateFormat("d MMM • hh:mm a", arabicLocale).apply {
            timeZone = TimeZone.getTimeZone(timeZoneId.ifBlank { TimeZone.getDefault().id })
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatCountdown(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "00:00:00"
        val totalSeconds = remainingMillis / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatSignedMinutes(minutes: Int): String = when {
        minutes > 0 -> "+$minutes د"
        minutes < 0 -> "$minutes د"
        else -> "0 د"
    }
}
