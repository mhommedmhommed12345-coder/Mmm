package com.example

import android.app.Application
import androidx.work.Configuration
import com.example.data.local.PrayerDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.PrayerRepository
import com.example.system.audio.AudioModeController
import com.example.system.location.LocationTracker
import com.example.system.permissions.PermissionMonitor
import com.example.system.scheduling.NotificationHelper
import com.example.system.scheduling.PrayerAlarmScheduler
import com.example.system.worker.WorkScheduler

class KhushooApplication : Application(), Configuration.Provider {

    lateinit var database: PrayerDatabase
        private set

    lateinit var settingsStore: SettingsDataStore
        private set

    lateinit var repository: PrayerRepository
        private set

    lateinit var permissionMonitor: PermissionMonitor
        private set

    lateinit var locationTracker: LocationTracker
        private set

    lateinit var audioController: AudioModeController
        private set

    lateinit var notificationHelper: NotificationHelper
        private set

    lateinit var alarmScheduler: PrayerAlarmScheduler
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    override fun onCreate() {
        super.onCreate()
        database = PrayerDatabase.getInstance(this)
        settingsStore = SettingsDataStore(this)
        repository = PrayerRepository(database.prayerDao(), settingsStore)
        permissionMonitor = PermissionMonitor(this)
        locationTracker = LocationTracker(this)
        audioController = AudioModeController(this, settingsStore)
        notificationHelper = NotificationHelper(this)
        alarmScheduler = PrayerAlarmScheduler(
            context = this,
            repository = repository,
            audioController = audioController,
            permissionMonitor = permissionMonitor,
            notificationHelper = notificationHelper,
        )

        notificationHelper.ensureChannels()
        runCatching { WorkScheduler.ensureAllBackgroundWork(this) }
    }
}
