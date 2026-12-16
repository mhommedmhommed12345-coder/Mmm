package com.example.system.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.example.data.local.SettingsDataStore
import com.example.domain.model.AudioSessionState

sealed interface AudioControlResult {
    data class SilentActivated(val prayerLabel: String, val endMillis: Long) : AudioControlResult
    data class Restored(val restoredModeLabel: String) : AudioControlResult
    data class IgnoredStaleTimer(val reason: String) : AudioControlResult
    data object AlreadyInactive : AudioControlResult
    data class PermissionMissing(val message: String) : AudioControlResult
    data class Error(val message: String) : AudioControlResult
}

/**
 * Decoupled Audio & Do Not Disturb controller.
 *
 * Responsibilities:
 * 1. Captures exact prior AudioManager ringerMode and NotificationManager interruptionFilter.
 * 2. Prevents overlapping or chained silent sessions from overwriting the original user audio mode.
 * 3. Rejects stale/older end-timers using session windowId and activeEndMillis guards.
 * 4. Restores exact previous audio mode (Normal, Vibrate, or Silent/DND) without forcing Normal.
 */
class AudioModeController(
    private val context: Context,
    private val settingsStore: SettingsDataStore,
) {

    private val audioManager: AudioManager?
        get() = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val notificationManager: NotificationManager?
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun hasDndPermission(): Boolean =
        notificationManager?.isNotificationPolicyAccessGranted == true

    suspend fun activateSilentForWindow(
        windowId: String,
        prayerLabel: String,
        endMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): AudioControlResult {
        val nm = notificationManager ?: return AudioControlResult.Error("تعذر الوصول لمدير الإشعارات")
        val am = audioManager ?: return AudioControlResult.Error("تعذر الوصول لمدير الصوت")

        if (!nm.isNotificationPolicyAccessGranted) {
            return AudioControlResult.PermissionMissing(
                "لا يمكن تفعيل الصامت لأن صلاحية عدم الإزعاج غير مفعّلة",
            )
        }

        val currentSession = settingsStore.getAudioSession()

        // If already in an app-managed silent session (overlapping/chained prayers),
        // keep the original savedRingerMode & savedInterruptionFilter intact!
        val savedRinger = if (currentSession.isSilentActiveByApp && currentSession.savedRingerMode != null) {
            currentSession.savedRingerMode
        } else {
            am.ringerMode
        }

        val savedFilter = if (currentSession.isSilentActiveByApp && currentSession.savedInterruptionFilter != null) {
            currentSession.savedInterruptionFilter
        } else {
            nm.currentInterruptionFilter
        }

        val effectiveEndMillis = if (currentSession.isSilentActiveByApp) {
            maxOf(currentSession.activeEndMillis, endMillis)
        } else {
            endMillis
        }

        return try {
            // Apply DND (Alarms only) and silent ringer mode so calls/notifications remain quiet
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            am.ringerMode = AudioManager.RINGER_MODE_SILENT

            settingsStore.saveAudioSession(
                AudioSessionState(
                    isSilentActiveByApp = true,
                    activeWindowId = windowId,
                    activePrayerLabel = prayerLabel,
                    activeEndMillis = effectiveEndMillis,
                    savedRingerMode = savedRinger,
                    savedInterruptionFilter = savedFilter,
                    activatedAtMillis = nowMillis,
                )
            )
            AudioControlResult.SilentActivated(prayerLabel, effectiveEndMillis)
        } catch (se: SecurityException) {
            AudioControlResult.PermissionMissing(
                "رفض النظام تعديل الصوت لعدم منح صلاحية عدم الإزعاج",
            )
        } catch (e: Exception) {
            AudioControlResult.Error(e.localizedMessage ?: "حدث خطأ غير متوقع أثناء تفعيل الصامت")
        }
    }

    suspend fun restorePreviousMode(
        triggerWindowId: String? = null,
        forceManual: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
    ): AudioControlResult {
        val session = settingsStore.getAudioSession()
        if (!session.isSilentActiveByApp) {
            return AudioControlResult.AlreadyInactive
        }

        if (!forceManual) {
            // Guard 1: Reject stale end-timer if a newer windowId superseded this session
            if (triggerWindowId != null &&
                session.activeWindowId != null &&
                session.activeWindowId != triggerWindowId
            ) {
                return AudioControlResult.IgnoredStaleTimer(
                    "تم تجاهل مؤقت إنهاء قديم لوجود فترة صامت أحدث قيد التشغيل",
                )
            }

            // Guard 2: Reject premature end-timer if window end was extended by an overlapping prayer
            if (session.activeEndMillis > 0L && nowMillis + END_TOLERANCE_MILLIS < session.activeEndMillis) {
                return AudioControlResult.IgnoredStaleTimer(
                    "تم تأجيل استعادة الصوت لأن فترة الصامت الممتدة لم تنتهِ بعد",
                )
            }
        }

        val nm = notificationManager ?: return AudioControlResult.Error("تعذر الوصول لمدير الإشعارات")
        val am = audioManager ?: return AudioControlResult.Error("تعذر الوصول لمدير الصوت")

        if (!nm.isNotificationPolicyAccessGranted) {
            settingsStore.clearAudioSession()
            return AudioControlResult.PermissionMissing(
                "تعذرت استعادة الصوت تلقائياً بسبب سحب صلاحية عدم الإزعاج",
            )
        }

        return try {
            val previousFilter = session.savedInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_ALL
            val previousRinger = session.savedRingerMode
                ?: AudioManager.RINGER_MODE_NORMAL

            // Restore exact interruption filter first, then exact ringer mode (Normal / Vibrate / Silent)
            nm.setInterruptionFilter(previousFilter)
            if (previousRinger == AudioManager.RINGER_MODE_NORMAL ||
                previousRinger == AudioManager.RINGER_MODE_VIBRATE ||
                previousRinger == AudioManager.RINGER_MODE_SILENT
            ) {
                am.ringerMode = previousRinger
            }

            settingsStore.clearAudioSession()
            AudioControlResult.Restored(describeAudioMode(previousRinger, previousFilter))
        } catch (se: SecurityException) {
            settingsStore.clearAudioSession()
            AudioControlResult.PermissionMissing("تعذرت استعادة الصوت بسبب نقص صلاحية عدم الإزعاج")
        } catch (e: Exception) {
            AudioControlResult.Error(e.localizedMessage ?: "تعذرت استعادة وضع الصوت السابق")
        }
    }

    fun currentDeviceAudioLabel(): String {
        val am = audioManager ?: return "غير معروف"
        val nm = notificationManager
        val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return describeAudioMode(am.ringerMode, filter)
    }

    companion object {
        private const val END_TOLERANCE_MILLIS = 30_000L

        fun describeAudioMode(ringerMode: Int, interruptionFilter: Int): String {
            return when {
                interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE -> "عدم الإزعاج الكامل"
                interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS &&
                    ringerMode == AudioManager.RINGER_MODE_SILENT -> "صامت (عدم الإزعاج)"
                ringerMode == AudioManager.RINGER_MODE_VIBRATE -> "وضع الاهتزاز"
                ringerMode == AudioManager.RINGER_MODE_SILENT -> "الوضع الصامت"
                else -> "الوضع العادي (رنين)"
            }
        }
    }
}
