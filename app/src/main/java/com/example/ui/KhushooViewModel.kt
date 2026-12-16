package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KhushooApplication
import com.example.data.local.ScheduleLogEntity
import com.example.data.repository.PrayerRepository
import com.example.domain.calculator.SilentWindowResolver
import com.example.domain.model.AppSettings
import com.example.domain.model.AsrJuristicMethod
import com.example.domain.model.AudioSessionState
import com.example.domain.model.CalculationMethod
import com.example.domain.model.ComputedPrayerEntry
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.HighLatitudeRule
import com.example.domain.model.LocationConfig
import com.example.domain.model.PermissionStatusSnapshot
import com.example.domain.model.PrayerType
import com.example.domain.model.SilentWindow
import com.example.system.audio.AudioControlResult
import com.example.system.location.CitySearchResult
import com.example.system.worker.WorkScheduler
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class KhushooUiState(
    val settings: AppSettings = AppSettings(),
    val audioSession: AudioSessionState = AudioSessionState(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(),
    val todayEntries: List<ComputedPrayerEntry> = emptyList(),
    val nextPrayer: Pair<PrayerType, Long>? = null,
    val activeSilentWindow: SilentWindow? = null,
    val nextSilentWindow: SilentWindow? = null,
    val cachedDaysCount: Int = 0,
    val recentLogs: List<ScheduleLogEntity> = emptyList(),
    val nowMillis: Long = System.currentTimeMillis(),
    val currentAudioLabel: String = "",
    val isDetectingLocation: Boolean = false,
    val isSyncing: Boolean = false,
    val isSearchingCity: Boolean = false,
    val citySearchResults: List<CitySearchResult> = emptyList(),
    val snackbarMessage: String? = null,
    val forceShowWizard: Boolean = false,
)

private data class TransientUiState(
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(),
    val nowMillis: Long = System.currentTimeMillis(),
    val currentAudioLabel: String = "",
    val isDetectingLocation: Boolean = false,
    val isSyncing: Boolean = false,
    val isSearchingCity: Boolean = false,
    val citySearchResults: List<CitySearchResult> = emptyList(),
    val snackbarMessage: String? = null,
    val forceShowWizard: Boolean = false,
)

class KhushooViewModel(application: Application) : AndroidViewModel(application) {

    private val app: KhushooApplication = application as KhushooApplication
    private val repository = app.repository
    private val permissionMonitor = app.permissionMonitor
    private val locationTracker = app.locationTracker
    private val audioController = app.audioController
    private val alarmScheduler = app.alarmScheduler

    private val transientState = MutableStateFlow(
        TransientUiState(
            permissions = permissionMonitor.checkStatus(),
            currentAudioLabel = audioController.currentDeviceAudioLabel(),
        )
    )

    private var lastPermissionsSnapshot: PermissionStatusSnapshot = transientState.value.permissions

    private val coreDataFlow = combine(
        repository.settingsFlow,
        repository.audioSessionFlow,
        repository.observeUpcomingDays(),
        repository.observeCachedDaysCount(),
        repository.observeRecentLogs(),
    ) { settings, audioSession, upcomingDays, cachedCount, logs ->
        CoreDataBundle(settings, audioSession, upcomingDays, cachedCount, logs)
    }

    val uiState: StateFlow<KhushooUiState> = combine(
        coreDataFlow,
        transientState,
    ) { core, ui ->
        val tzId = core.settings.location.timeZoneId.ifBlank { TimeZone.getDefault().id }
        val todayIso = PrayerRepository.formatIsoDate(ui.nowMillis, tzId)
        val todayTimes = core.upcomingDays.firstOrNull { it.dateIso == todayIso }
            ?: core.upcomingDays.firstOrNull()

        val todayEntries = if (todayTimes != null) {
            SilentWindowResolver.computeEntriesForDay(todayTimes, core.settings)
        } else {
            emptyList()
        }

        val mergedWindows = SilentWindowResolver.resolveMergedSilentWindows(
            days = core.upcomingDays.take(3),
            settings = core.settings,
        )

        KhushooUiState(
            settings = core.settings,
            audioSession = core.audioSession,
            permissions = ui.permissions,
            todayEntries = todayEntries,
            nextPrayer = SilentWindowResolver.findNextPrayer(core.upcomingDays.take(2), ui.nowMillis),
            activeSilentWindow = SilentWindowResolver.findActiveWindow(mergedWindows, ui.nowMillis),
            nextSilentWindow = SilentWindowResolver.findNextWindow(mergedWindows, ui.nowMillis),
            cachedDaysCount = core.cachedCount,
            recentLogs = core.logs,
            nowMillis = ui.nowMillis,
            currentAudioLabel = ui.currentAudioLabel,
            isDetectingLocation = ui.isDetectingLocation,
            isSyncing = ui.isSyncing,
            isSearchingCity = ui.isSearchingCity,
            citySearchResults = ui.citySearchResults,
            snackbarMessage = ui.snackbarMessage,
            forceShowWizard = ui.forceShowWizard,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = KhushooUiState(permissions = transientState.value.permissions),
    )

    init {
        startClockTicker()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                transientState.update {
                    it.copy(
                        nowMillis = System.currentTimeMillis(),
                        currentAudioLabel = audioController.currentDeviceAudioLabel(),
                    )
                }
            }
        }
    }

    /**
     * Called on every Activity ON_RESUME and after returning from Android system settings.
     * Re-checks permissions, detects timezone/city changes, and reschedules alarms if anything changed.
     */
    fun onAppResumed() {
        viewModelScope.launch {
            val newPerms = permissionMonitor.checkStatus()
            val permsChanged = newPerms != lastPermissionsSnapshot
            lastPermissionsSnapshot = newPerms

            transientState.update {
                it.copy(
                    permissions = newPerms,
                    currentAudioLabel = audioController.currentDeviceAudioLabel(),
                )
            }

            val settings = repository.settingsStore.getSettings()
            val systemTzId = TimeZone.getDefault().id
            val tzChanged = settings.location.hasValidLocation && settings.location.timeZoneId != systemTzId

            if (tzChanged) {
                repository.settingsStore.updateTimeZone(systemTzId)
                alarmScheduler.rebuildSchedule(
                    reason = "تغير المنطقة الزمنية إلى $systemTzId",
                    forceLocalRecalculation = true,
                )
            } else if (permsChanged && settings.location.hasValidLocation) {
                alarmScheduler.rebuildSchedule(reason = "تحديث حالة الصلاحيات")
            } else if (settings.location.hasValidLocation) {
                // Ensure offline cache exists (e.g., first launch after restore or long absence)
                val cached = repository.ensureScheduleDaysAvailable()
                if (cached.isNotEmpty() && settings.lastScheduleRebuildMillis == 0L) {
                    alarmScheduler.rebuildSchedule(reason = "تهيئة الجدولة الأولية")
                }
            }

            // Quietly check if user moved to a different city while auto-detect is enabled
            if (newPerms.hasAnyLocation && settings.location.isAutoDetected) {
                checkForCityChangeSilently(settings.location)
            }
        }
    }

    private suspend fun checkForCityChangeSilently(previousLocation: LocationConfig) {
        val detected = locationTracker.detectCurrentLocation().getOrNull() ?: return
        if (locationTracker.hasMovedToNewCity(previousLocation, detected)) {
            repository.settingsStore.updateLocation(detected, autoSelectMethodIfFirst = false)
            alarmScheduler.rebuildSchedule(
                reason = "انتقال تلقائي إلى ${detected.displayLocation}",
                forceLocalRecalculation = true,
            )
            WorkScheduler.enqueueOnlineSyncWhenConnected(app)
            showMessage("تم تحديث موقعك تلقائياً إلى ${detected.displayLocation}")
        }
    }

    fun setMasterSilentEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsStore.setMasterSilentEnabled(enabled)
            alarmScheduler.rebuildSchedule(
                reason = if (enabled) "تفعيل النظام التلقائي" else "إيقاف النظام التلقائي",
            )
            showMessage(if (enabled) "تم تفعيل نظام الصامت التلقائي" else "تم إيقاف نظام الصامت التلقائي")
        }
    }

    fun restoreAudioManually() {
        viewModelScope.launch {
            when (val res = audioController.restorePreviousMode(forceManual = true)) {
                is AudioControlResult.Restored -> {
                    app.notificationHelper.notifySilentRestored(res.restoredModeLabel)
                    repository.logEvent("SILENT", "استعادة يدوية لوضع الصوت: ${res.restoredModeLabel}")
                    showMessage("تمت استعادة الصوت: ${res.restoredModeLabel}")
                }

                is AudioControlResult.PermissionMissing -> showMessage(res.message)
                is AudioControlResult.Error -> showMessage(res.message)
                else -> showMessage("الهاتف ليس في وضع صامت مُدار من التطبيق")
            }
            transientState.update { it.copy(currentAudioLabel = audioController.currentDeviceAudioLabel()) }
        }
    }

    fun updateIqamahMinutes(prayer: PrayerType, minutes: Int) {
        viewModelScope.launch {
            repository.settingsStore.updatePrayerRule(prayer) {
                it.copy(iqamahMinutesAfterAdhan = minutes.coerceIn(0, 120))
            }
            alarmScheduler.rebuildSchedule(reason = "تعديل إقامة ${prayer.arabicName}")
        }
    }

    fun applyIqamahToAll(minutes: Int) {
        viewModelScope.launch {
            repository.settingsStore.applyIqamahToAll(minutes)
            alarmScheduler.rebuildSchedule(reason = "توحيد مدة الإقامة ($minutes د)")
            showMessage("تم تعيين الإقامة بعد الأذان بـ $minutes دقيقة لجميع الصلوات")
        }
    }

    fun updateSilentRule(
        prayer: PrayerType,
        enabled: Boolean? = null,
        beforeIqamahMinutes: Int? = null,
        durationMinutes: Int? = null,
    ) {
        viewModelScope.launch {
            repository.settingsStore.updatePrayerRule(prayer) { current ->
                current.copy(
                    silentEnabled = enabled ?: current.silentEnabled,
                    silentBeforeIqamahMinutes = (beforeIqamahMinutes ?: current.silentBeforeIqamahMinutes).coerceIn(0, 60),
                    silentDurationMinutes = (durationMinutes ?: current.silentDurationMinutes).coerceIn(1, 120),
                )
            }
            alarmScheduler.rebuildSchedule(reason = "تعديل إعدادات صامت ${prayer.arabicName}")
        }
    }

    fun resetSilentRulesToDefault() {
        viewModelScope.launch {
            repository.settingsStore.resetAllSilentRulesToDefaults()
            alarmScheduler.rebuildSchedule(reason = "إعادة إعدادات الصامت للافتراضي")
            showMessage("تمت إعادة إعدادات الصامت للافتراضي (قبل الإقامة بـ 5 دقائق ولمدة 20 دقيقة)")
        }
    }

    fun detectLocationAutomatically() {
        viewModelScope.launch {
            transientState.update { it.copy(isDetectingLocation = true) }
            val result = locationTracker.detectCurrentLocation()
            transientState.update { it.copy(isDetectingLocation = false) }

            result.onSuccess { detected ->
                repository.settingsStore.updateLocation(detected, autoSelectMethodIfFirst = true)
                alarmScheduler.rebuildSchedule(
                    reason = "تحديد الموقع: ${detected.displayLocation}",
                    forceLocalRecalculation = true,
                )
                WorkScheduler.enqueueOnlineSyncWhenConnected(app)
                showMessage("تم تحديد الموقع: ${detected.displayLocation}")
            }.onFailure { err ->
                showMessage(err.message ?: "تعذر تحديد الموقع تلقائياً")
            }
        }
    }

    fun searchCity(query: String) {
        viewModelScope.launch {
            if (query.trim().length < 2) {
                transientState.update { it.copy(citySearchResults = emptyList(), isSearchingCity = false) }
                return@launch
            }
            transientState.update { it.copy(isSearchingCity = true) }
            val result = locationTracker.searchCities(query)
            result.onSuccess { list ->
                transientState.update { it.copy(citySearchResults = list, isSearchingCity = false) }
                if (list.isEmpty()) showMessage("لم يتم العثور على نتائج مطابقة لاسم المدينة")
            }.onFailure { err ->
                transientState.update { it.copy(citySearchResults = emptyList(), isSearchingCity = false) }
                showMessage(err.message ?: "تعذر البحث عن المدينة")
            }
        }
    }

    fun selectSearchedCity(city: CitySearchResult) {
        viewModelScope.launch {
            val location = LocationConfig(
                latitude = city.latitude,
                longitude = city.longitude,
                cityName = city.cityName,
                countryName = city.countryName,
                countryCode = city.countryCode,
                timeZoneId = TimeZone.getDefault().id,
                isAutoDetected = false,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
            repository.settingsStore.updateLocation(location, autoSelectMethodIfFirst = true)
            transientState.update { it.copy(citySearchResults = emptyList()) }
            alarmScheduler.rebuildSchedule(
                reason = "اختيار المدينة: ${location.displayLocation}",
                forceLocalRecalculation = true,
            )
            WorkScheduler.enqueueOnlineSyncWhenConnected(app)
            showMessage("تم حفظ المدينة وحساب مواقيتها: ${location.displayLocation}")
        }
    }

    fun setManualCoordinates(cityName: String, latitude: Double, longitude: Double) {
        viewModelScope.launch {
            val trimmedCity = cityName.trim()
            val initialCity = trimmedCity.ifBlank { "موقع مخصص" }
            val location = LocationConfig(
                latitude = latitude,
                longitude = longitude,
                cityName = initialCity,
                countryName = "",
                countryCode = "",
                timeZoneId = TimeZone.getDefault().id,
                isAutoDetected = false,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
            repository.settingsStore.updateLocation(location, autoSelectMethodIfFirst = true)
            alarmScheduler.rebuildSchedule(
                reason = "إدخال إحداثيات: $initialCity",
                forceLocalRecalculation = true,
            )
            WorkScheduler.enqueueOnlineSyncWhenConnected(app)
            showMessage("تم حفظ الإحداثيات وحساب المواقيت لـ $initialCity")

            // Enrich city/country name in background only if network is available
            if (permissionMonitor.isNetworkAvailable()) {
                val resolved = locationTracker.reverseGeocode(latitude, longitude)
                val enrichedCity = trimmedCity.ifBlank { resolved.first.ifBlank { initialCity } }
                if (enrichedCity != initialCity || resolved.second.isNotBlank()) {
                    repository.settingsStore.updateLocation(
                        location.copy(
                            cityName = enrichedCity,
                            countryName = resolved.second,
                            countryCode = resolved.third,
                        ),
                        autoSelectMethodIfFirst = false,
                    )
                }
            }
        }
    }

    fun updateCalculationMethod(method: CalculationMethod) {
        viewModelScope.launch {
            repository.settingsStore.updateCalculationMethod(method)
            alarmScheduler.rebuildSchedule(
                reason = "تغيير طريقة الحساب إلى ${method.arabicName}",
                forceLocalRecalculation = true,
            )
            WorkScheduler.enqueueOnlineSyncWhenConnected(app)
        }
    }

    fun updateAsrMethod(method: AsrJuristicMethod) {
        viewModelScope.launch {
            repository.settingsStore.updateAsrMethod(method)
            alarmScheduler.rebuildSchedule(
                reason = "تغيير مذهب العصر إلى ${method.arabicName}",
                forceLocalRecalculation = true,
            )
            WorkScheduler.enqueueOnlineSyncWhenConnected(app)
        }
    }

    fun updateHighLatitudeRule(rule: HighLatitudeRule) {
        viewModelScope.launch {
            repository.settingsStore.updateHighLatitudeRule(rule)
            alarmScheduler.rebuildSchedule(
                reason = "تغيير قاعدة خطوط العرض العليا",
                forceLocalRecalculation = true,
            )
        }
    }

    fun updateManualAdjustment(prayer: PrayerType, offsetMinutes: Int) {
        viewModelScope.launch {
            repository.settingsStore.updatePrayerRule(prayer) {
                it.copy(manualAdjustmentMinutes = offsetMinutes.coerceIn(-60, 60))
            }
            alarmScheduler.rebuildSchedule(
                reason = "تعديل فرق توقيت ${prayer.arabicName}",
                forceLocalRecalculation = true,
            )
        }
    }

    fun rebuildScheduleNow() {
        viewModelScope.launch {
            val summary = alarmScheduler.rebuildSchedule(
                reason = "إعادة جدولة يدوية",
                forceLocalRecalculation = true,
            )
            showMessage(
                summary.warningMessage
                    ?: "تمت إعادة حساب وجدولة ${summary.scheduledWindowsCount} فترات صامت بنجاح",
            )
        }
    }

    fun syncOnlineNow() {
        viewModelScope.launch {
            transientState.update { it.copy(isSyncing = true) }
            val result = repository.syncOnlineCalendar()
            alarmScheduler.rebuildSchedule(reason = "تحديث عبر الإنترنت")
            transientState.update { it.copy(isSyncing = false) }
            result.onSuccess { count ->
                showMessage("تمت مزامنة $count يوماً من المواقيت وحفظها محلياً")
            }.onFailure {
                WorkScheduler.enqueueOnlineSyncWhenConnected(app)
                showMessage("تعذر الاتصال الآن؛ تم الحساب محلياً وسيتم التحديث تلقائياً عند عودة الإنترنت")
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.settingsStore.setOnboardingCompleted(true)
            transientState.update { it.copy(forceShowWizard = false) }
            alarmScheduler.rebuildSchedule(reason = "إتمام معالج الإعداد الأولي")
            WorkScheduler.ensureAllBackgroundWork(app)
            WorkScheduler.enqueueOnlineSyncWhenConnected(app)
        }
    }

    fun openSetupWizard() {
        transientState.update { it.copy(forceShowWizard = true) }
    }

    fun clearSnackbar() {
        transientState.update { it.copy(snackbarMessage = null) }
    }

    fun getDndSettingsIntent() = permissionMonitor.buildDndSettingsIntent()
    fun getExactAlarmSettingsIntent() = permissionMonitor.buildExactAlarmSettingsIntent()
    fun getBatteryOptimizationGuideIntent() = permissionMonitor.buildBatteryOptimizationGuideIntent()
    fun getAppDetailsIntent() = permissionMonitor.buildAppDetailsIntent()

    private fun showMessage(message: String) {
        transientState.update { it.copy(snackbarMessage = message) }
    }

    private data class CoreDataBundle(
        val settings: AppSettings,
        val audioSession: AudioSessionState,
        val upcomingDays: List<DailyPrayerTimes>,
        val cachedCount: Int,
        val logs: List<ScheduleLogEntity>,
    )
}
