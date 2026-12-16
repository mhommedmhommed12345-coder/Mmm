package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.AsrJuristicMethod
import com.example.domain.model.AudioSessionState
import com.example.domain.model.CalculationMethod
import com.example.domain.model.HighLatitudeRule
import com.example.domain.model.LocationConfig
import com.example.domain.model.PrayerRuleConfig
import com.example.domain.model.PrayerType
import java.util.TimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.khushooDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "khushoo_preferences",
)

class SettingsDataStore(private val context: Context) {

    private val dataStore: DataStore<Preferences> = context.khushooDataStore

    private object Keys {
        val MASTER_SILENT_ENABLED = booleanPreferencesKey("master_silent_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CALCULATION_METHOD = stringPreferencesKey("calculation_method")
        val ASR_METHOD = stringPreferencesKey("asr_method")
        val HIGH_LATITUDE_RULE = stringPreferencesKey("high_latitude_rule")

        val LOCATION_LAT = doublePreferencesKey("location_lat")
        val LOCATION_LON = doublePreferencesKey("location_lon")
        val LOCATION_CITY = stringPreferencesKey("location_city")
        val LOCATION_COUNTRY = stringPreferencesKey("location_country")
        val LOCATION_COUNTRY_CODE = stringPreferencesKey("location_country_code")
        val LOCATION_TIMEZONE = stringPreferencesKey("location_timezone")
        val LOCATION_AUTO = booleanPreferencesKey("location_auto")
        val LOCATION_UPDATED_MILLIS = longPreferencesKey("location_updated_millis")

        val LAST_ONLINE_SYNC_MILLIS = longPreferencesKey("last_online_sync_millis")
        val LAST_SYNC_SOURCE = stringPreferencesKey("last_sync_source")
        val LAST_SCHEDULE_REBUILD_MILLIS = longPreferencesKey("last_schedule_rebuild_millis")
        val LAST_ERROR_NOTICE = stringPreferencesKey("last_error_notice")

        // Audio session preservation state
        val AUDIO_SILENT_ACTIVE = booleanPreferencesKey("audio_silent_active")
        val AUDIO_ACTIVE_WINDOW_ID = stringPreferencesKey("audio_active_window_id")
        val AUDIO_ACTIVE_PRAYER_LABEL = stringPreferencesKey("audio_active_prayer_label")
        val AUDIO_ACTIVE_END_MILLIS = longPreferencesKey("audio_active_end_millis")
        val AUDIO_SAVED_RINGER_MODE = intPreferencesKey("audio_saved_ringer_mode")
        val AUDIO_SAVED_INTERRUPTION_FILTER = intPreferencesKey("audio_saved_interruption_filter")
        val AUDIO_ACTIVATED_AT_MILLIS = longPreferencesKey("audio_activated_at_millis")

        fun iqamahKey(prayer: PrayerType) = intPreferencesKey("prayer_${prayer.key}_iqamah")
        fun silentEnabledKey(prayer: PrayerType) = booleanPreferencesKey("prayer_${prayer.key}_silent_enabled")
        fun silentBeforeKey(prayer: PrayerType) = intPreferencesKey("prayer_${prayer.key}_silent_before")
        fun silentDurationKey(prayer: PrayerType) = intPreferencesKey("prayer_${prayer.key}_silent_duration")
        fun manualAdjustKey(prayer: PrayerType) = intPreferencesKey("prayer_${prayer.key}_manual_adjust")
    }

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        val rules = PrayerType.entries.associateWith { prayer ->
            PrayerRuleConfig(
                iqamahMinutesAfterAdhan = prefs[Keys.iqamahKey(prayer)]
                    ?: PrayerRuleConfig.DEFAULT_IQAMAH_MINUTES,
                silentEnabled = prefs[Keys.silentEnabledKey(prayer)] ?: true,
                silentBeforeIqamahMinutes = prefs[Keys.silentBeforeKey(prayer)]
                    ?: PrayerRuleConfig.DEFAULT_SILENT_BEFORE_IQAMAH_MINUTES,
                silentDurationMinutes = prefs[Keys.silentDurationKey(prayer)]
                    ?: PrayerRuleConfig.DEFAULT_SILENT_DURATION_MINUTES,
                manualAdjustmentMinutes = prefs[Keys.manualAdjustKey(prayer)] ?: 0,
            )
        }

        val location = LocationConfig(
            latitude = prefs[Keys.LOCATION_LAT],
            longitude = prefs[Keys.LOCATION_LON],
            cityName = prefs[Keys.LOCATION_CITY] ?: "",
            countryName = prefs[Keys.LOCATION_COUNTRY] ?: "",
            countryCode = prefs[Keys.LOCATION_COUNTRY_CODE] ?: "",
            timeZoneId = prefs[Keys.LOCATION_TIMEZONE] ?: TimeZone.getDefault().id,
            isAutoDetected = prefs[Keys.LOCATION_AUTO] ?: false,
            lastUpdatedMillis = prefs[Keys.LOCATION_UPDATED_MILLIS] ?: 0L,
        )

        AppSettings(
            masterSilentEnabled = prefs[Keys.MASTER_SILENT_ENABLED] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            calculationMethod = CalculationMethod.fromId(prefs[Keys.CALCULATION_METHOD]),
            asrMethod = AsrJuristicMethod.fromId(prefs[Keys.ASR_METHOD]),
            highLatitudeRule = HighLatitudeRule.fromId(prefs[Keys.HIGH_LATITUDE_RULE]),
            location = location,
            prayerRules = rules,
            lastOnlineSyncMillis = prefs[Keys.LAST_ONLINE_SYNC_MILLIS] ?: 0L,
            lastSyncSource = prefs[Keys.LAST_SYNC_SOURCE] ?: "حساب فلكي محلي",
            lastScheduleRebuildMillis = prefs[Keys.LAST_SCHEDULE_REBUILD_MILLIS] ?: 0L,
            lastErrorNotice = prefs[Keys.LAST_ERROR_NOTICE] ?: "",
        )
    }

    val audioSessionFlow: Flow<AudioSessionState> = dataStore.data.map { prefs ->
        AudioSessionState(
            isSilentActiveByApp = prefs[Keys.AUDIO_SILENT_ACTIVE] ?: false,
            activeWindowId = prefs[Keys.AUDIO_ACTIVE_WINDOW_ID],
            activePrayerLabel = prefs[Keys.AUDIO_ACTIVE_PRAYER_LABEL],
            activeEndMillis = prefs[Keys.AUDIO_ACTIVE_END_MILLIS] ?: 0L,
            savedRingerMode = prefs[Keys.AUDIO_SAVED_RINGER_MODE],
            savedInterruptionFilter = prefs[Keys.AUDIO_SAVED_INTERRUPTION_FILTER],
            activatedAtMillis = prefs[Keys.AUDIO_ACTIVATED_AT_MILLIS] ?: 0L,
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun getAudioSession(): AudioSessionState = audioSessionFlow.first()

    suspend fun setMasterSilentEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MASTER_SILENT_ENABLED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun updateCalculationMethod(method: CalculationMethod) {
        dataStore.edit { it[Keys.CALCULATION_METHOD] = method.id }
    }

    suspend fun updateAsrMethod(method: AsrJuristicMethod) {
        dataStore.edit { it[Keys.ASR_METHOD] = method.id }
    }

    suspend fun updateHighLatitudeRule(rule: HighLatitudeRule) {
        dataStore.edit { it[Keys.HIGH_LATITUDE_RULE] = rule.id }
    }

    suspend fun updateLocation(location: LocationConfig, autoSelectMethodIfFirst: Boolean = false) {
        dataStore.edit { prefs ->
            val hadLocationBefore = prefs[Keys.LOCATION_LAT] != null
            if (location.latitude != null && location.longitude != null) {
                prefs[Keys.LOCATION_LAT] = location.latitude
                prefs[Keys.LOCATION_LON] = location.longitude
            }
            prefs[Keys.LOCATION_CITY] = location.cityName
            prefs[Keys.LOCATION_COUNTRY] = location.countryName
            prefs[Keys.LOCATION_COUNTRY_CODE] = location.countryCode
            prefs[Keys.LOCATION_TIMEZONE] = location.timeZoneId
            prefs[Keys.LOCATION_AUTO] = location.isAutoDetected
            prefs[Keys.LOCATION_UPDATED_MILLIS] = location.lastUpdatedMillis

            if (autoSelectMethodIfFirst && !hadLocationBefore && prefs[Keys.CALCULATION_METHOD] == null) {
                val recommended = CalculationMethod.recommendedForCountryCode(location.countryCode)
                prefs[Keys.CALCULATION_METHOD] = recommended.id
            }
        }
    }

    suspend fun updateTimeZone(timeZoneId: String) {
        dataStore.edit { it[Keys.LOCATION_TIMEZONE] = timeZoneId }
    }

    suspend fun updatePrayerRule(prayer: PrayerType, transform: (PrayerRuleConfig) -> PrayerRuleConfig) {
        dataStore.edit { prefs ->
            val current = PrayerRuleConfig(
                iqamahMinutesAfterAdhan = prefs[Keys.iqamahKey(prayer)]
                    ?: PrayerRuleConfig.DEFAULT_IQAMAH_MINUTES,
                silentEnabled = prefs[Keys.silentEnabledKey(prayer)] ?: true,
                silentBeforeIqamahMinutes = prefs[Keys.silentBeforeKey(prayer)]
                    ?: PrayerRuleConfig.DEFAULT_SILENT_BEFORE_IQAMAH_MINUTES,
                silentDurationMinutes = prefs[Keys.silentDurationKey(prayer)]
                    ?: PrayerRuleConfig.DEFAULT_SILENT_DURATION_MINUTES,
                manualAdjustmentMinutes = prefs[Keys.manualAdjustKey(prayer)] ?: 0,
            )
            val updated = transform(current)
            prefs[Keys.iqamahKey(prayer)] = updated.iqamahMinutesAfterAdhan.coerceIn(0, 120)
            prefs[Keys.silentEnabledKey(prayer)] = updated.silentEnabled
            prefs[Keys.silentBeforeKey(prayer)] = updated.silentBeforeIqamahMinutes.coerceIn(0, 60)
            prefs[Keys.silentDurationKey(prayer)] = updated.silentDurationMinutes.coerceIn(1, 120)
            prefs[Keys.manualAdjustKey(prayer)] = updated.manualAdjustmentMinutes.coerceIn(-60, 60)
        }
    }

    suspend fun applyIqamahToAll(minutes: Int) {
        val clamped = minutes.coerceIn(0, 120)
        dataStore.edit { prefs ->
            PrayerType.entries.forEach { prayer ->
                prefs[Keys.iqamahKey(prayer)] = clamped
            }
        }
    }

    suspend fun resetAllSilentRulesToDefaults() {
        dataStore.edit { prefs ->
            PrayerType.entries.forEach { prayer ->
                prefs[Keys.silentEnabledKey(prayer)] = true
                prefs[Keys.silentBeforeKey(prayer)] = PrayerRuleConfig.DEFAULT_SILENT_BEFORE_IQAMAH_MINUTES
                prefs[Keys.silentDurationKey(prayer)] = PrayerRuleConfig.DEFAULT_SILENT_DURATION_MINUTES
            }
        }
    }

    suspend fun recordSyncMetadata(syncMillis: Long, source: String, errorNotice: String = "") {
        dataStore.edit { prefs ->
            if (syncMillis > 0L) prefs[Keys.LAST_ONLINE_SYNC_MILLIS] = syncMillis
            prefs[Keys.LAST_SYNC_SOURCE] = source
            prefs[Keys.LAST_ERROR_NOTICE] = errorNotice
        }
    }

    suspend fun recordScheduleRebuild(rebuildMillis: Long, errorNotice: String = "") {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SCHEDULE_REBUILD_MILLIS] = rebuildMillis
            prefs[Keys.LAST_ERROR_NOTICE] = errorNotice
        }
    }

    suspend fun saveAudioSession(state: AudioSessionState) {
        dataStore.edit { prefs ->
            prefs[Keys.AUDIO_SILENT_ACTIVE] = state.isSilentActiveByApp
            if (state.activeWindowId != null) {
                prefs[Keys.AUDIO_ACTIVE_WINDOW_ID] = state.activeWindowId
            } else {
                prefs.remove(Keys.AUDIO_ACTIVE_WINDOW_ID)
            }
            if (state.activePrayerLabel != null) {
                prefs[Keys.AUDIO_ACTIVE_PRAYER_LABEL] = state.activePrayerLabel
            } else {
                prefs.remove(Keys.AUDIO_ACTIVE_PRAYER_LABEL)
            }
            prefs[Keys.AUDIO_ACTIVE_END_MILLIS] = state.activeEndMillis
            if (state.savedRingerMode != null) {
                prefs[Keys.AUDIO_SAVED_RINGER_MODE] = state.savedRingerMode
            } else {
                prefs.remove(Keys.AUDIO_SAVED_RINGER_MODE)
            }
            if (state.savedInterruptionFilter != null) {
                prefs[Keys.AUDIO_SAVED_INTERRUPTION_FILTER] = state.savedInterruptionFilter
            } else {
                prefs.remove(Keys.AUDIO_SAVED_INTERRUPTION_FILTER)
            }
            prefs[Keys.AUDIO_ACTIVATED_AT_MILLIS] = state.activatedAtMillis
        }
    }

    suspend fun clearAudioSession() {
        saveAudioSession(AudioSessionState())
    }
}
