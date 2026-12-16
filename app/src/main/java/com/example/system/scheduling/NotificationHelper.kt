package com.example.system.scheduling

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val statusChannel = NotificationChannel(
            CHANNEL_SILENT_STATUS,
            context.getString(R.string.channel_silent_status_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_silent_status_desc)
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_SYSTEM_ALERTS,
            context.getString(R.string.channel_system_alerts_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_system_alerts_desc)
        }

        manager.createNotificationChannel(statusChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun notifySilentActivated(prayerLabel: String, endTimeFormatted: String) {
        if (!canPostNotifications()) return
        ensureChannels()

        val notification = NotificationCompat.Builder(context, CHANNEL_SILENT_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("وضع الصامت مفعل لصلاة $prayerLabel")
            .setContentText("سيتم استعادة وضع الصوت السابق تلقائياً الساعة $endTimeFormatted")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SILENT_ACTIVE, notification)
        }
    }

    fun notifySilentRestored(restoredModeArabic: String) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIFICATION_ID_SILENT_ACTIVE)
        if (!canPostNotifications()) return
        ensureChannels()

        val notification = NotificationCompat.Builder(context, CHANNEL_SILENT_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تمت استعادة وضع الصوت السابق")
            .setContentText("عاد الهاتف إلى: $restoredModeArabic")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        runCatching {
            manager.notify(NOTIFICATION_ID_SILENT_RESTORED, notification)
        }
    }

    fun notifySystemWarning(title: String, message: String) {
        if (!canPostNotifications()) return
        ensureChannels()

        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_WARNING, notification)
        }
    }

    fun cancelSilentActiveNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_SILENT_ACTIVE)
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            9001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_SILENT_STATUS = "khushoo_silent_status"
        const val CHANNEL_SYSTEM_ALERTS = "khushoo_system_alerts"
        private const val NOTIFICATION_ID_SILENT_ACTIVE = 4101
        private const val NOTIFICATION_ID_SILENT_RESTORED = 4102
        private const val NOTIFICATION_ID_WARNING = 4103
    }
}
