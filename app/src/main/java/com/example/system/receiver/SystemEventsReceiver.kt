package com.example.system.receiver

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.KhushooApplication
import com.example.system.worker.WorkScheduler
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles reboot, package update, date/time/timezone changes, and permission changes
 * to keep prayer times and exact alarms continuously synchronized without opening the UI.
 */
class SystemEventsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? KhushooApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_LOCKED_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        app.alarmScheduler.rebuildSchedule(
                            reason = "إعادة تشغيل الجهاز",
                            forceLocalRecalculation = false,
                        )
                        WorkScheduler.ensureAllBackgroundWork(context)
                        WorkScheduler.enqueueOnlineSyncWhenConnected(context)
                    }

                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_DATE_CHANGED -> {
                        // Sync current system timezone & recalculate all 35 days immediately
                        val newTzId = TimeZone.getDefault().id
                        app.repository.settingsStore.updateTimeZone(newTzId)
                        app.alarmScheduler.rebuildSchedule(
                            reason = "تغير التاريخ أو المنطقة الزمنية ($newTzId)",
                            forceLocalRecalculation = true,
                        )
                        WorkScheduler.enqueueOnlineSyncWhenConnected(context)
                    }

                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                        app.alarmScheduler.rebuildSchedule(
                            reason = "تغيير صلاحية المنبهات الدقيقة",
                        )
                    }

                    NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED -> {
                        app.alarmScheduler.rebuildSchedule(
                            reason = "تغيير صلاحية عدم الإزعاج",
                        )
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
