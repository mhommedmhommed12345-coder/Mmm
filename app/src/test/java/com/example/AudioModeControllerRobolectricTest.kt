package com.example

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SettingsDataStore
import com.example.system.audio.AudioControlResult
import com.example.system.audio.AudioModeController
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioModeControllerRobolectricTest {

    private lateinit var context: Context
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var controller: AudioModeController

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        settingsStore = SettingsDataStore(context)
        runBlocking {
            settingsStore.clearAudioSession()
        }
        controller = AudioModeController(context, settingsStore)
    }

    @Test
    fun `missing DND permission returns PermissionMissing cleanly without crashing`() = runTest {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(false)

        val result = controller.activateSilentForWindow(
            windowId = "win_1",
            prayerLabel = "الظهر",
            endMillis = 1_000_000L,
            nowMillis = 500_000L,
        )

        assertTrue(result is AudioControlResult.PermissionMissing)
        assertFalse(settingsStore.getAudioSession().isSilentActiveByApp)
    }

    @Test
    fun `preserves and restores VIBRATE mode without forcing NORMAL`() = runTest {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)

        val startRes = controller.activateSilentForWindow(
            windowId = "win_dhuhr",
            prayerLabel = "الظهر",
            endMillis = 1_000_000L,
            nowMillis = 500_000L,
        )
        assertTrue(startRes is AudioControlResult.SilentActivated)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)

        val endRes = controller.restorePreviousMode(
            triggerWindowId = "win_dhuhr",
            nowMillis = 1_000_000L,
        )
        assertTrue(endRes is AudioControlResult.Restored)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
        assertFalse(settingsStore.getAudioSession().isSilentActiveByApp)
    }

    @Test
    fun `preserves SILENT mode if phone was already silent before prayer`() = runTest {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)

        controller.activateSilentForWindow(
            windowId = "win_asr",
            prayerLabel = "العصر",
            endMillis = 2_000_000L,
            nowMillis = 1_000_000L,
        )

        val restoreRes = controller.restorePreviousMode(
            triggerWindowId = "win_asr",
            nowMillis = 2_000_000L,
        )
        assertTrue(restoreRes is AudioControlResult.Restored)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, notificationManager.currentInterruptionFilter)
    }

    @Test
    fun `stale earlier end timer is ignored when newer overlapping silent session is active`() = runTest {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)

        // First prayer silent starts
        controller.activateSilentForWindow(
            windowId = "win_maghrib",
            prayerLabel = "المغرب",
            endMillis = 1_500_000L,
            nowMillis = 1_000_000L,
        )

        // Overlapping newer prayer silent starts while first is still active
        controller.activateSilentForWindow(
            windowId = "win_isha",
            prayerLabel = "العشاء",
            endMillis = 2_500_000L,
            nowMillis = 1_400_000L,
        )

        // Original saved ringer mode MUST still be NORMAL (not overwritten with SILENT!)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, settingsStore.getAudioSession().savedRingerMode)

        // Stale end-timer for Maghrib fires -> MUST be ignored!
        val staleResult = controller.restorePreviousMode(
            triggerWindowId = "win_maghrib",
            nowMillis = 1_500_000L,
        )
        assertTrue(staleResult is AudioControlResult.IgnoredStaleTimer)
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertTrue(settingsStore.getAudioSession().isSilentActiveByApp)

        // Newer Isha end-timer fires -> restores original NORMAL mode!
        val finalResult = controller.restorePreviousMode(
            triggerWindowId = "win_isha",
            nowMillis = 2_500_000L,
        )
        assertTrue(finalResult is AudioControlResult.Restored)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
    }
}
