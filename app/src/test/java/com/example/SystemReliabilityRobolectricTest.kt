package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.domain.model.CalculationMethod
import com.example.domain.model.LocationConfig
import com.example.system.receiver.PrayerSilentReceiver
import com.example.system.receiver.SystemEventsReceiver
import com.example.system.worker.OfflineMaintenanceWorker
import com.example.system.worker.WorkScheduler
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Comprehensive Robolectric reliability tests simulating all background & system scenarios:
 * - Closed app / screen off exact alarm execution (Start, End, Stale End, Rollover)
 * - Device reboot (BOOT_COMPLETED) & package update
 * - Date & Timezone change automatic recalculation
 * - City relocation detection (> 5 km threshold vs minor drift)
 * - Long-term offline continuity (40+ days without opening app or network)
 * - WorkManager constraints (NetworkType.CONNECTED + offline maintenance)
 * - Power Save Mode detection & revoked DND/Exact Alarm graceful degradation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SystemReliabilityRobolectricTest {

    private lateinit var app: KhushooApplication
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var alarmManager: AlarmManager
    private lateinit var powerManager: PowerManager
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setup() = runBlocking {
        originalTimeZone = TimeZone.getDefault()
        app = ApplicationProvider.getApplicationContext<Context>() as KhushooApplication
        audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        powerManager = app.getSystemService(Context.POWER_SERVICE) as PowerManager

        val wmConfig = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, wmConfig)

        // Reset clean baseline state for deterministic test execution
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(powerManager).setIsPowerSaveMode(false)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)

        app.settingsStore.clearAudioSession()
        app.settingsStore.setMasterSilentEnabled(true)
        app.settingsStore.updateCalculationMethod(CalculationMethod.UMM_AL_QURA)
        app.settingsStore.updateLocation(
            LocationConfig(
                latitude = 24.7136,
                longitude = 46.6753,
                cityName = "الرياض",
                countryName = "السعودية",
                countryCode = "SA",
                timeZoneId = "Asia/Riyadh",
                isAutoDetected = true,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        )
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun `closed app receiver lifecycle silences phone and restores exact VIBRATE mode`() = runBlocking {
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        val receiver = PrayerSilentReceiver()
        val futureEnd = System.currentTimeMillis() + 60_000L

        val startIntent = Intent(app, PrayerSilentReceiver::class.java).apply {
            action = PrayerSilentReceiver.ACTION_START_SILENT
            putExtra(PrayerSilentReceiver.EXTRA_WINDOW_ID, "window_dhuhr_1")
            putExtra(PrayerSilentReceiver.EXTRA_PRAYER_LABEL, "الظهر")
            putExtra(PrayerSilentReceiver.EXTRA_END_MILLIS, futureEnd)
        }
        receiver.onReceive(app, startIntent)
        awaitCondition { app.settingsStore.getAudioSession().isSilentActiveByApp }

        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, app.settingsStore.getAudioSession().savedRingerMode)

        // Stale end-timer for an older window MUST be ignored
        val staleEndIntent = Intent(app, PrayerSilentReceiver::class.java).apply {
            action = PrayerSilentReceiver.ACTION_END_SILENT
            putExtra(PrayerSilentReceiver.EXTRA_WINDOW_ID, "window_fajr_old")
            putExtra(PrayerSilentReceiver.EXTRA_PRAYER_LABEL, "الفجر")
        }
        receiver.onReceive(app, staleEndIntent)
        delay(250)
        assertTrue("Stale timer must NOT cancel active silent session", app.settingsStore.getAudioSession().isSilentActiveByApp)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)

        // Matching end-timer after endMillis restores exact VIBRATE mode
        // Simulate session end time reached
        val activeSession = app.settingsStore.getAudioSession()
        app.settingsStore.saveAudioSession(activeSession.copy(activeEndMillis = System.currentTimeMillis() - 1_000L))

        val validEndIntent = Intent(app, PrayerSilentReceiver::class.java).apply {
            action = PrayerSilentReceiver.ACTION_END_SILENT
            putExtra(PrayerSilentReceiver.EXTRA_WINDOW_ID, "window_dhuhr_1")
            putExtra(PrayerSilentReceiver.EXTRA_PRAYER_LABEL, "الظهر")
        }
        receiver.onReceive(app, validEndIntent)
        awaitCondition { !app.settingsStore.getAudioSession().isSilentActiveByApp }

        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
    }

    @Test
    fun `boot completed receiver rebuilds alarms and enqueues background workers`() = runBlocking {
        app.alarmScheduler.cancelAllScheduledAlarms()
        val receiver = SystemEventsReceiver()

        val wm = WorkManager.getInstance(app)
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        awaitCondition {
            shadowOf(alarmManager).scheduledAlarms.isNotEmpty() &&
                wm.getWorkInfosForUniqueWork("khushoo_reconnect_online_sync").get().isNotEmpty()
        }

        assertTrue("Alarms should be rescheduled after reboot", shadowOf(alarmManager).scheduledAlarms.isNotEmpty())

        val onlineWork = wm.getWorkInfosForUniqueWork("khushoo_periodic_online_sync").get()
        val offlineWork = wm.getWorkInfosForUniqueWork("khushoo_periodic_offline_maintenance").get()
        val reconnectWork = wm.getWorkInfosForUniqueWork("khushoo_reconnect_online_sync").get()

        assertTrue("Periodic online sync work must be enqueued", onlineWork.isNotEmpty())
        assertTrue("Periodic offline maintenance work must be enqueued", offlineWork.isNotEmpty())
        assertTrue("One-time reconnect online sync work must be enqueued", reconnectWork.isNotEmpty())
        assertEquals(NetworkType.CONNECTED, onlineWork.first().constraints.requiredNetworkType)
        assertEquals(NetworkType.CONNECTED, reconnectWork.first().constraints.requiredNetworkType)
        assertEquals(NetworkType.NOT_REQUIRED, offlineWork.first().constraints.requiredNetworkType)
    }

    @Test
    fun `timezone change receiver updates timezone and recalculates offline prayer cache`() = runBlocking {
        app.repository.rebuildLocalOfflineCache()
        assertEquals("Asia/Riyadh", app.settingsStore.getSettings().location.timeZoneId)

        // Simulate user traveling to London and phone changing timezone
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        val receiver = SystemEventsReceiver()
        receiver.onReceive(app, Intent(Intent.ACTION_TIMEZONE_CHANGED))

        awaitCondition { app.settingsStore.getSettings().location.timeZoneId == "Europe/London" }
        val updatedDays = app.repository.ensureScheduleDaysAvailable()
        assertTrue(updatedDays.isNotEmpty())
        assertEquals("Europe/London", updatedDays.first().timeZoneId)
    }

    @Test
    fun `city relocation detector distinguishes city travel from minor GPS drift`() {
        val riyadh = LocationConfig(latitude = 24.7136, longitude = 46.6753, cityName = "الرياض")
        val riyadhNearbyDrift = LocationConfig(latitude = 24.7200, longitude = 46.6790, cityName = "الرياض")
        val jeddah = LocationConfig(latitude = 21.4858, longitude = 39.1925, cityName = "جدة")

        assertFalse(
            "Sub-5km GPS drift inside same city should not trigger city change",
            app.locationTracker.hasMovedToNewCity(riyadh, riyadhNearbyDrift),
        )
        assertTrue(
            "Traveling to a different city must trigger automatic update",
            app.locationTracker.hasMovedToNewCity(riyadh, jeddah),
        )
    }

    @Test
    fun `offline continuity works seamlessly after 40 days without internet or opening app`() = runBlocking {
        val day0 = System.currentTimeMillis()
        val initialDays = app.repository.rebuildLocalOfflineCache(day0)
        assertTrue("Initial offline cache should hold 36 days", initialDays.size >= 35)

        // Simulate 40 days passing with zero internet and app never opened
        val day40 = day0 + 40L * 86_400_000L
        val refreshedDays = app.repository.ensureScheduleDaysAvailable(day40)
        assertTrue("After 40 days offline, local engine must seamlessly generate new 35+ days", refreshedDays.size >= 35)

        val summary = app.alarmScheduler.rebuildSchedule(
            reason = "التجديد بعد 40 يوماً دون إنترنت",
            nowMillis = day40,
        )
        assertTrue("Upcoming alarms must continue scheduling after 40 days offline", summary.scheduledWindowsCount > 0)
        assertNotNull(summary.nextWindow)
    }

    @Test
    fun `revoking exact alarm and enabling power save mode degrade gracefully with clear warnings`() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        shadowOf(powerManager).setIsPowerSaveMode(true)

        val perms = app.permissionMonitor.checkStatus()
        assertFalse(perms.canScheduleExactAlarms)
        assertTrue(perms.isPowerSaveModeActive)
        assertTrue(perms.missingCriticalItems.any { it.contains("المنبهات الدقيقة") })

        val summary = app.alarmScheduler.rebuildSchedule(
            reason = "تغيير صلاحية المنبهات الدقيقة",
            forceLocalRecalculation = true,
        )
        assertFalse(summary.exactAlarmsUsed)
        assertNotNull("Must report clear Arabic warning when exact alarms are revoked", summary.warningMessage)
        assertTrue("Fallback inexact alarms should still be scheduled", shadowOf(alarmManager).scheduledAlarms.isNotEmpty())
    }

    @Test
    fun `offline maintenance worker succeeds and detects revoked DND cleanly`() = runBlocking {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(false)

        val worker = TestListenableWorkerBuilder<OfflineMaintenanceWorker>(app).build()
        val result = worker.doWork()

        assertEquals(androidx.work.ListenableWorker.Result.success(), result)
        val settings = app.settingsStore.getSettings()
        assertTrue(
            "Revoked DND warning should be recorded for status screen visibility",
            settings.lastErrorNotice.contains("عدم الإزعاج"),
        )
    }

    @Test
    fun `work scheduler enqueues network-constrained online sync without throwing`() {
        WorkScheduler.ensureAllBackgroundWork(app)
        WorkScheduler.enqueueOnlineSyncWhenConnected(app)

        val infos = WorkManager.getInstance(app)
            .getWorkInfosForUniqueWork("khushoo_reconnect_online_sync")
            .get()
        assertEquals(1, infos.size)
        assertEquals(NetworkType.CONNECTED, infos.first().constraints.requiredNetworkType)
    }

    private suspend fun awaitCondition(
        timeoutMillis: Long = 4_000L,
        predicate: suspend () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(50L)
        }
        assertTrue("Condition timed out after ${timeoutMillis}ms", predicate())
    }
}
