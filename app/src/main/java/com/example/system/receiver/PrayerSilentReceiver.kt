package com.example.system.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.KhushooApplication
import com.example.system.audio.AudioControlResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver triggered by AlarmManager for exact silent activation,
 * exact audio restoration, and midnight daily rollover rescheduling.
 */
class PrayerSilentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? KhushooApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_START_SILENT -> handleStartSilent(app, intent)
                    ACTION_END_SILENT -> handleEndSilent(app, intent)
                    ACTION_ROLLOVER_RESCHEDULE -> {
                        app.alarmScheduler.rebuildSchedule(reason = "التجديد اليومي التلقائي")
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    private suspend fun handleStartSilent(app: KhushooApplication, intent: Intent) {
        val settings = app.repository.settingsStore.getSettings()
        if (!settings.masterSilentEnabled) return

        val windowId = intent.getStringExtra(EXTRA_WINDOW_ID) ?: return
        val prayerLabel = intent.getStringExtra(EXTRA_PRAYER_LABEL) ?: "الصلاة"
        val endMillis = intent.getLongExtra(EXTRA_END_MILLIS, 0L)
        if (endMillis <= System.currentTimeMillis()) return

        when (val result = app.audioController.activateSilentForWindow(windowId, prayerLabel, endMillis)) {
            is AudioControlResult.SilentActivated -> {
                val sdf = SimpleDateFormat("hh:mm a", Locale("ar")).apply {
                    timeZone = TimeZone.getTimeZone(
                        settings.location.timeZoneId.ifBlank { TimeZone.getDefault().id },
                    )
                }
                val endClock = sdf.format(Date(result.endMillis))
                app.notificationHelper.notifySilentActivated(prayerLabel, endClock)
                app.repository.logEvent("SILENT", "تم تفعيل الصامت لصلاة $prayerLabel حتى $endClock")
            }

            is AudioControlResult.PermissionMissing -> {
                app.notificationHelper.notifySystemWarning("تعذر تفعيل وضع الصامت", result.message)
                app.repository.logEvent("PERMISSION", result.message, isWarning = true)
            }

            is AudioControlResult.Error -> {
                app.repository.logEvent("SILENT", result.message, isWarning = true)
            }

            else -> Unit
        }
    }

    private suspend fun handleEndSilent(app: KhushooApplication, intent: Intent) {
        val windowId = intent.getStringExtra(EXTRA_WINDOW_ID)
        val prayerLabel = intent.getStringExtra(EXTRA_PRAYER_LABEL) ?: "الصلاة"

        when (val result = app.audioController.restorePreviousMode(triggerWindowId = windowId)) {
            is AudioControlResult.Restored -> {
                app.notificationHelper.notifySilentRestored(result.restoredModeLabel)
                app.repository.logEvent(
                    "SILENT",
                    "انتهت فترة صامت $prayerLabel وتمت استعادة: ${result.restoredModeLabel}",
                )
            }

            is AudioControlResult.IgnoredStaleTimer -> {
                app.repository.logEvent("SILENT", result.reason)
            }

            is AudioControlResult.PermissionMissing -> {
                app.notificationHelper.cancelSilentActiveNotification()
                app.notificationHelper.notifySystemWarning("تعذرت استعادة الصوت", result.message)
                app.repository.logEvent("PERMISSION", result.message, isWarning = true)
            }

            is AudioControlResult.Error -> {
                app.repository.logEvent("SILENT", result.message, isWarning = true)
            }

            AudioControlResult.AlreadyInactive -> {
                app.notificationHelper.cancelSilentActiveNotification()
            }

            is AudioControlResult.SilentActivated -> Unit
        }
    }

    companion object {
        const val ACTION_START_SILENT = "com.aistudio.khushoo.ACTION_START_SILENT"
        const val ACTION_END_SILENT = "com.aistudio.khushoo.ACTION_END_SILENT"
        const val ACTION_ROLLOVER_RESCHEDULE = "com.aistudio.khushoo.ACTION_ROLLOVER_RESCHEDULE"

        const val EXTRA_WINDOW_ID = "extra_window_id"
        const val EXTRA_PRAYER_LABEL = "extra_prayer_label"
        const val EXTRA_END_MILLIS = "extra_end_millis"
    }
}
