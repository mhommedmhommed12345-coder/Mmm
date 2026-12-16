package com.example.system.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.KhushooApplication
import java.util.concurrent.TimeUnit

/**
 * Online synchronization worker triggered automatically when internet becomes available
 * (without requiring the user to open the app). Uses exponential backoff on failure and
 * checks for city/location changes if location permission is available.
 */
class PrayerOnlineSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KhushooApplication ?: return Result.success()

        // 1. Check if user traveled to a new city (only if background/foreground location allowed)
        val permissions = app.permissionMonitor.checkStatus()
        var locationChanged = false
        if (permissions.hasBackgroundLocation) {
            val currentSettings = app.repository.settingsStore.getSettings()
            val detected = app.locationTracker.detectCurrentLocation().getOrNull()
            if (detected != null && app.locationTracker.hasMovedToNewCity(currentSettings.location, detected)) {
                app.repository.settingsStore.updateLocation(detected, autoSelectMethodIfFirst = false)
                app.repository.logEvent(
                    "LOCATION",
                    "تم اكتشاف انتقالك إلى ${detected.displayLocation} وتحديث المواقيت تلقائياً",
                )
                locationChanged = true
            }
        }

        // 2. Attempt online prayer calendar sync
        val settings = app.repository.settingsStore.getSettings()
        if (!settings.location.hasValidLocation) {
            return Result.success()
        }

        val syncResult = app.repository.syncOnlineCalendar()
        app.alarmScheduler.rebuildSchedule(
            reason = if (locationChanged) "تغير المدينة والتحديث التلقائي" else "مزامنة الإنترنت التلقائية",
            forceLocalRecalculation = false,
        )

        return if (syncResult.isSuccess) {
            Result.success()
        } else if (runAttemptCount < 4) {
            Result.retry()
        } else {
            // Already fell back to 35-day local astronomical cache inside repository
            Result.success()
        }
    }
}

/**
 * Offline reliability worker (NO network required) running daily to keep the 35-day Room
 * prayer cache topped up, detect timezone shifts, verify permissions, and keep AlarmManager
 * schedules active even after months without opening the app or internet access.
 */
class OfflineMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KhushooApplication ?: return Result.success()
        val settings = app.repository.settingsStore.getSettings()
        if (!settings.location.hasValidLocation) return Result.success()

        // Check passive/background location change even offline
        val permissions = app.permissionMonitor.checkStatus()
        var locationChanged = false
        if (permissions.hasBackgroundLocation) {
            val detected = app.locationTracker.detectCurrentLocation().getOrNull()
            if (detected != null && app.locationTracker.hasMovedToNewCity(settings.location, detected)) {
                app.repository.settingsStore.updateLocation(detected, autoSelectMethodIfFirst = false)
                app.repository.logEvent(
                    "LOCATION",
                    "تم اكتشاف انتقالك إلى ${detected.displayLocation} (دون إنترنت)",
                )
                locationChanged = true
            }
        }

        app.alarmScheduler.rebuildSchedule(
            reason = "الصيانة الدورية للجدولة المحلية",
            forceLocalRecalculation = locationChanged,
        )

        // Alert user if a critical permission was revoked in the background
        if (settings.masterSilentEnabled && !permissions.hasDndPolicyAccess) {
            app.notificationHelper.notifySystemWarning(
                title = "الصامت التلقائي متوقف مؤقتاً",
                message = "تم سحب صلاحية عدم الإزعاج. يرجى إعادة تفعيلها ليستمر كتم الصوت أثناء الصلاة.",
            )
        }

        return Result.success()
    }
}

object WorkScheduler {
    private const val WORK_PERIODIC_ONLINE_SYNC = "khushoo_periodic_online_sync"
    private const val WORK_ONE_TIME_RECONNECT_SYNC = "khushoo_reconnect_online_sync"
    private const val WORK_PERIODIC_OFFLINE_MAINTENANCE = "khushoo_periodic_offline_maintenance"

    fun ensureAllBackgroundWork(context: Context) {
        val wm = WorkManager.getInstance(context)

        val onlineConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicOnline = PeriodicWorkRequestBuilder<PrayerOnlineSyncWorker>(
            12,
            TimeUnit.HOURS,
        )
            .setConstraints(onlineConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        wm.enqueueUniquePeriodicWork(
            WORK_PERIODIC_ONLINE_SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicOnline,
        )

        val periodicOffline = PeriodicWorkRequestBuilder<OfflineMaintenanceWorker>(
            24,
            TimeUnit.HOURS,
        ).build()

        wm.enqueueUniquePeriodicWork(
            WORK_PERIODIC_OFFLINE_MAINTENANCE,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicOffline,
        )
    }

    /**
     * Enqueues a network-constrained sync request that executes automatically the moment
     * internet connectivity returns — no need to open the app.
     */
    fun enqueueOnlineSyncWhenConnected(context: Context) {
        val wm = WorkManager.getInstance(context)
        val onlineConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<PrayerOnlineSyncWorker>()
            .setConstraints(onlineConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()

        wm.enqueueUniqueWork(
            WORK_ONE_TIME_RECONNECT_SYNC,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
