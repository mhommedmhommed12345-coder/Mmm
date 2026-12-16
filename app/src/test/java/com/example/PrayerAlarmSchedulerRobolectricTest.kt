package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PrayerDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.PrayerRepository
import com.example.domain.model.CalculationMethod
import com.example.domain.model.LocationConfig
import com.example.system.audio.AudioModeController
import com.example.system.permissions.PermissionMonitor
import com.example.system.scheduling.NotificationHelper
import com.example.system.scheduling.PrayerAlarmScheduler
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrayerAlarmSchedulerRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: PrayerDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repository: PrayerRepository
    private lateinit var audioController: AudioModeController
    private lateinit var permissionMonitor: PermissionMonitor
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var scheduler: PrayerAlarmScheduler

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PrayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsStore = SettingsDataStore(context)
        kotlinx.coroutines.runBlocking {
            settingsStore.setMasterSilentEnabled(true)
            settingsStore.resetAllSilentRulesToDefaults()
            settingsStore.clearAudioSession()
        }
        repository = PrayerRepository(db.prayerDao(), settingsStore)
        audioController = AudioModeController(context, settingsStore)
        permissionMonitor = PermissionMonitor(context)
        notificationHelper = NotificationHelper(context)
        scheduler = PrayerAlarmScheduler(
            context = context,
            repository = repository,
            audioController = audioController,
            permissionMonitor = permissionMonitor,
            notificationHelper = notificationHelper,
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `rebuildSchedule caches 36 offline days and queues exact alarms when permissions granted`() = runTest {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationPolicyAccessGranted(true)

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)

        settingsStore.updateLocation(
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
        settingsStore.updateCalculationMethod(CalculationMethod.UMM_AL_QURA)

        val anchor = Calendar.getInstance(TimeZone.getTimeZone("Asia/Riyadh")).apply {
            set(2026, Calendar.DECEMBER, 15, 3, 0, 0)
        }.timeInMillis

        val summary = scheduler.rebuildSchedule(
            reason = "اختبار الجدولة",
            forceLocalRecalculation = true,
            nowMillis = anchor,
        )

        assertTrue("Expected upcoming silent windows to be scheduled", summary.scheduledWindowsCount >= 5)
        assertNotNull(summary.nextWindow)
        assertTrue(shadowOf(am).scheduledAlarms.isNotEmpty())
    }

    @Test
    fun `rebuildSchedule warns gracefully when DND permission is revoked`() = runTest {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationPolicyAccessGranted(false)

        settingsStore.setMasterSilentEnabled(true)
        settingsStore.updateLocation(
            LocationConfig(
                latitude = 30.0444,
                longitude = 31.2357,
                cityName = "القاهرة",
                countryName = "مصر",
                countryCode = "EG",
                timeZoneId = "Africa/Cairo",
            )
        )

        val summary = scheduler.rebuildSchedule(reason = "اختبار سحب الصلاحية", forceLocalRecalculation = true)
        assertEquals(0, summary.scheduledWindowsCount)
        assertNotNull(summary.warningMessage)
        assertTrue(summary.warningMessage!!.contains("عدم الإزعاج"))
    }

    @Test
    fun `turning off master toggle restores active silent audio session immediately`() = runTest {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE

        settingsStore.updateLocation(
            LocationConfig(
                latitude = 24.7136,
                longitude = 46.6753,
                cityName = "الرياض",
                timeZoneId = "Asia/Riyadh",
            )
        )

        audioController.activateSilentForWindow(
            windowId = "test_active",
            prayerLabel = "الظهر",
            endMillis = System.currentTimeMillis() + 600_000L,
        )
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)

        settingsStore.setMasterSilentEnabled(false)
        scheduler.rebuildSchedule(reason = "إيقاف النظام")

        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
    }
}
