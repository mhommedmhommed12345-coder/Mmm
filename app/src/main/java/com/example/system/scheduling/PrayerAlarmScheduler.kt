package com.example.system.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.repository.PrayerRepository
import com.example.domain.calculator.SilentWindowResolver
import com.example.domain.model.SilentWindow
import com.example.system.audio.AudioControlResult
import com.example.system.audio.AudioModeController
import com.example.system.permissions.PermissionMonitor
import com.example.system.receiver.PrayerSilentReceiver
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ScheduleRebuildSummary(
    val scheduledWindowsCount: Int,
    val exactAlarmsUsed: Boolean,
    val nextWindow: SilentWindow?,
    val warningMessage: String? = null,
)

/**
 * Decoupled AlarmManager scheduler responsible for translating resolved SilentWindows into
 * exact system alarms, cancelling stale alarms, and scheduling a daily rollover trigger so
 * the app runs indefinitely without user interaction or internet.
 */
class PrayerAlarmScheduler(
    private val context: Context,
    private val repository: PrayerRepository,
    private val audioController: AudioModeController,
    private val permissionMonitor: PermissionMonitor,
    private val notificationHelper: NotificationHelper,
) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    /**
     * Rebuilds all alarms from cached/calculated prayer times and current user settings.
     * Safe to invoke from UI, BootReceiver, Timezone/Date receivers, and WorkManager.
     */
    suspend fun rebuildSchedule(
        reason: String,
        forceLocalRecalculation: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
    ): ScheduleRebuildSummary {
        val settings = repository.settingsStore.getSettings()
        val permissions = permissionMonitor.checkStatus()

        cancelAllScheduledAlarms()

        if (!settings.location.hasValidLocation) {
            val msg = "لم يتم تحديد الموقع بعد؛ بانتظار تحديد المدينة لجدولة الصامت"
            repository.settingsStore.recordScheduleRebuild(nowMillis, msg)
            return ScheduleRebuildSummary(0, permissions.canScheduleExactAlarms, null, msg)
        }

        val days = if (forceLocalRecalculation) {
            repository.rebuildLocalOfflineCache(nowMillis)
        } else {
            repository.ensureScheduleDaysAvailable(nowMillis)
        }

        if (!settings.masterSilentEnabled) {
            // If user turned off master switch while app had silenced phone, restore immediately
            val session = repository.settingsStore.getAudioSession()
            if (session.isSilentActiveByApp) {
                val res = audioController.restorePreviousMode(forceManual = true, nowMillis = nowMillis)
                if (res is AudioControlResult.Restored) {
                    notificationHelper.notifySilentRestored(res.restoredModeLabel)
                } else {
                    notificationHelper.cancelSilentActiveNotification()
                }
            }
            repository.settingsStore.recordScheduleRebuild(nowMillis, "")
            repository.logEvent("SCHEDULE", "تم إيقاف جدولة الصامت التلقائي ($reason)")
            return ScheduleRebuildSummary(0, permissions.canScheduleExactAlarms, null, null)
        }

        if (!permissions.hasDndPolicyAccess) {
            val warning = "صلاحية عدم الإزعاج غير ممنوحة؛ لن يتمكن التطبيق من كتم الصوت حتى تفعيلها"
            repository.settingsStore.recordScheduleRebuild(nowMillis, warning)
            repository.logEvent("PERMISSION", warning, isWarning = true)
            scheduleDailyRolloverAlarm(nowMillis, permissions.canScheduleExactAlarms)
            return ScheduleRebuildSummary(0, permissions.canScheduleExactAlarms, null, warning)
        }

        val allWindows = SilentWindowResolver.resolveMergedSilentWindows(days, settings)
        val horizonEndMillis = nowMillis + SCHEDULE_HORIZON_MILLIS

        // Handle currently active silent window (e.g., after reboot or settings edit mid-prayer)
        val activeWindow = SilentWindowResolver.findActiveWindow(allWindows, nowMillis)
        val currentSession = repository.settingsStore.getAudioSession()

        if (activeWindow != null) {
            val result = audioController.activateSilentForWindow(
                windowId = activeWindow.windowId,
                prayerLabel = activeWindow.labelArabic,
                endMillis = activeWindow.endMillis,
                nowMillis = nowMillis,
            )
            if (result is AudioControlResult.SilentActivated) {
                notificationHelper.notifySilentActivated(
                    activeWindow.labelArabic,
                    formatClock(activeWindow.endMillis, settings.location.timeZoneId),
                )
            }
            scheduleEndAlarm(
                slotIndex = 0,
                window = activeWindow,
                useExact = permissions.canScheduleExactAlarms,
            )
        } else if (currentSession.isSilentActiveByApp) {
            // No active window anymore (e.g., user disabled this prayer or shortened duration)
            val restore = audioController.restorePreviousMode(forceManual = true, nowMillis = nowMillis)
            if (restore is AudioControlResult.Restored) {
                notificationHelper.notifySilentRestored(restore.restoredModeLabel)
            }
        }

        // Schedule upcoming windows within next 48 hours
        val upcomingWindows = allWindows
            .filter { it.startMillis > nowMillis && it.startMillis <= horizonEndMillis }
            .take(MAX_ALARM_SLOTS - 1)

        upcomingWindows.forEachIndexed { idx, window ->
            val slot = idx + 1 // slot 0 reserved for active window end if needed
            scheduleStartAlarm(slot, window, permissions.canScheduleExactAlarms)
            scheduleEndAlarm(slot, window, permissions.canScheduleExactAlarms)
        }

        // Always schedule the daily rollover alarm shortly after midnight for multi-month continuity
        scheduleDailyRolloverAlarm(nowMillis, permissions.canScheduleExactAlarms)

        val warning = if (!permissions.canScheduleExactAlarms) {
            "صلاحية المنبهات الدقيقة غير مفعّلة؛ قد تتأخر أوقات الصامت بضع دقائق حسب قيود النظام"
        } else {
            null
        }

        repository.settingsStore.recordScheduleRebuild(nowMillis, warning ?: "")
        repository.logEvent(
            category = "SCHEDULE",
            message = "تمت جدولة ${upcomingWindows.size} فترات صامت قادمة ($reason)",
            isWarning = warning != null,
        )

        if (warning != null && reason == "تغيير صلاحية المنبهات الدقيقة") {
            notificationHelper.notifySystemWarning("تنبيه صلاحية المنبهات الدقيقة", warning)
        }

        return ScheduleRebuildSummary(
            scheduledWindowsCount = upcomingWindows.size + if (activeWindow != null) 1 else 0,
            exactAlarmsUsed = permissions.canScheduleExactAlarms,
            nextWindow = upcomingWindows.firstOrNull() ?: activeWindow,
            warningMessage = warning,
        )
    }

    fun cancelAllScheduledAlarms() {
        val am = alarmManager ?: return
        for (slot in 0 until MAX_ALARM_SLOTS) {
            am.cancel(buildStartPendingIntent(slot, null))
            am.cancel(buildEndPendingIntent(slot, null))
        }
        am.cancel(buildRolloverPendingIntent())
    }

    private fun scheduleStartAlarm(slotIndex: Int, window: SilentWindow, useExact: Boolean) {
        val pi = buildStartPendingIntent(slotIndex, window)
        schedulePlatformAlarm(window.startMillis, pi, useExact)
    }

    private fun scheduleEndAlarm(slotIndex: Int, window: SilentWindow, useExact: Boolean) {
        val pi = buildEndPendingIntent(slotIndex, window)
        schedulePlatformAlarm(window.endMillis, pi, useExact)
    }

    private fun scheduleDailyRolloverAlarm(nowMillis: Long, useExact: Boolean) {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        schedulePlatformAlarm(cal.timeInMillis, buildRolloverPendingIntent(), useExact)
    }

    private fun schedulePlatformAlarm(triggerAtMillis: Long, pendingIntent: PendingIntent, useExact: Boolean) {
        val am = alarmManager ?: return
        val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 1_000L)
        try {
            if (useExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
            }
        } catch (_: SecurityException) {
            // Exact alarm permission revoked mid-flight; degrade safely instead of crashing
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
        }
    }

    private fun buildStartPendingIntent(slotIndex: Int, window: SilentWindow?): PendingIntent {
        val intent = Intent(context, PrayerSilentReceiver::class.java).apply {
            action = PrayerSilentReceiver.ACTION_START_SILENT
            if (window != null) {
                putExtra(PrayerSilentReceiver.EXTRA_WINDOW_ID, window.windowId)
                putExtra(PrayerSilentReceiver.EXTRA_PRAYER_LABEL, window.labelArabic)
                putExtra(PrayerSilentReceiver.EXTRA_END_MILLIS, window.endMillis)
            }
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_START_BASE + slotIndex,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildEndPendingIntent(slotIndex: Int, window: SilentWindow?): PendingIntent {
        val intent = Intent(context, PrayerSilentReceiver::class.java).apply {
            action = PrayerSilentReceiver.ACTION_END_SILENT
            if (window != null) {
                putExtra(PrayerSilentReceiver.EXTRA_WINDOW_ID, window.windowId)
                putExtra(PrayerSilentReceiver.EXTRA_PRAYER_LABEL, window.labelArabic)
                putExtra(PrayerSilentReceiver.EXTRA_END_MILLIS, window.endMillis)
            }
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_END_BASE + slotIndex,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildRolloverPendingIntent(): PendingIntent {
        val intent = Intent(context, PrayerSilentReceiver::class.java).apply {
            action = PrayerSilentReceiver.ACTION_ROLLOVER_RESCHEDULE
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_ROLLOVER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatClock(epochMillis: Long, tzId: String): String {
        val sdf = SimpleDateFormat("hh:mm a", Locale("ar")).apply {
            timeZone = TimeZone.getTimeZone(tzId.ifBlank { TimeZone.getDefault().id })
        }
        return sdf.format(Date(epochMillis))
    }

    companion object {
        private const val SCHEDULE_HORIZON_MILLIS = 48L * 3600L * 1000L
        private const val MAX_ALARM_SLOTS = 12
        private const val REQ_START_BASE = 1000
        private const val REQ_END_BASE = 2000
        private const val REQ_ROLLOVER = 3001
    }
}
