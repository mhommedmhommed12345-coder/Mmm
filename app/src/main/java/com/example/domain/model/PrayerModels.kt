package com.example.domain.model

enum class PrayerType(
    val key: String,
    val arabicName: String,
    val orderIndex: Int,
) {
    FAJR("fajr", "الفجر", 0),
    DHUHR("dhuhr", "الظهر", 1),
    ASR("asr", "العصر", 2),
    MAGHRIB("maghrib", "المغرب", 3),
    ISHA("isha", "العشاء", 4);

    companion object {
        fun fromKey(key: String?): PrayerType? = entries.firstOrNull { it.key == key }
    }
}

enum class CalculationMethod(
    val id: String,
    val arabicName: String,
    val description: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaIntervalMinutes: Int?,
    val aladhanMethodId: Int,
) {
    UMM_AL_QURA(
        id = "umm_al_qura",
        arabicName = "أم القرى (مكة المكرمة)",
        description = "الفجر 18.5° • العشاء بعد المغرب بـ 90 دقيقة",
        fajrAngle = 18.5,
        ishaAngle = null,
        ishaIntervalMinutes = 90,
        aladhanMethodId = 4,
    ),
    MUSLIM_WORLD_LEAGUE(
        id = "mwl",
        arabicName = "رابطة العالم الإسلامي",
        description = "الفجر 18° • العشاء 17°",
        fajrAngle = 18.0,
        ishaAngle = 17.0,
        ishaIntervalMinutes = null,
        aladhanMethodId = 3,
    ),
    EGYPTIAN(
        id = "egyptian",
        arabicName = "الهيئة المصرية العامة للمساحة",
        description = "الفجر 19.5° • العشاء 17.5°",
        fajrAngle = 19.5,
        ishaAngle = 17.5,
        ishaIntervalMinutes = null,
        aladhanMethodId = 5,
    ),
    KARACHI(
        id = "karachi",
        arabicName = "جامعة العلوم الإسلامية بكراتشي",
        description = "الفجر 18° • العشاء 18°",
        fajrAngle = 18.0,
        ishaAngle = 18.0,
        ishaIntervalMinutes = null,
        aladhanMethodId = 1,
    ),
    ISNA(
        id = "isna",
        arabicName = "الجمعية الإسلامية لأمريكا الشمالية",
        description = "الفجر 15° • العشاء 15°",
        fajrAngle = 15.0,
        ishaAngle = 15.0,
        ishaIntervalMinutes = null,
        aladhanMethodId = 2,
    ),
    QATAR(
        id = "qatar",
        arabicName = "قطر",
        description = "الفجر 18° • العشاء بعد المغرب بـ 90 دقيقة",
        fajrAngle = 18.0,
        ishaAngle = null,
        ishaIntervalMinutes = 90,
        aladhanMethodId = 10,
    ),
    KUWAIT(
        id = "kuwait",
        arabicName = "الكويت",
        description = "الفجر 18° • العشاء 17.5°",
        fajrAngle = 18.0,
        ishaAngle = 17.5,
        ishaIntervalMinutes = null,
        aladhanMethodId = 9,
    ),
    DUBAI(
        id = "dubai",
        arabicName = "الإمارات (دبي)",
        description = "الفجر 18.2° • العشاء 18.2°",
        fajrAngle = 18.2,
        ishaAngle = 18.2,
        ishaIntervalMinutes = null,
        aladhanMethodId = 16,
    ),
    TURKEY(
        id = "turkey",
        arabicName = "رئاسة الشؤون الدينية التركية",
        description = "الفجر 18° • العشاء 17°",
        fajrAngle = 18.0,
        ishaAngle = 17.0,
        ishaIntervalMinutes = null,
        aladhanMethodId = 13,
    ),
    SINGAPORE(
        id = "singapore",
        arabicName = "سنغافورة",
        description = "الفجر 20° • العشاء 18°",
        fajrAngle = 20.0,
        ishaAngle = 18.0,
        ishaIntervalMinutes = null,
        aladhanMethodId = 11,
    );

    companion object {
        fun fromId(id: String?): CalculationMethod =
            entries.firstOrNull { it.id == id } ?: MUSLIM_WORLD_LEAGUE

        /**
         * Selects a geographically appropriate default calculation method based on country code
         * without hardcoding any single city.
         */
        fun recommendedForCountryCode(countryCode: String?): CalculationMethod {
            return when (countryCode?.uppercase()) {
                "SA" -> UMM_AL_QURA
                "EG", "SD", "LY", "SY", "LB", "PS", "JO", "IQ" -> EGYPTIAN
                "QA" -> QATAR
                "KW" -> KUWAIT
                "AE", "OM", "BH" -> DUBAI
                "TR" -> TURKEY
                "PK", "IN", "BD", "AF" -> KARACHI
                "US", "CA" -> ISNA
                "SG", "MY", "ID", "BN" -> SINGAPORE
                else -> MUSLIM_WORLD_LEAGUE
            }
        }
    }
}

enum class AsrJuristicMethod(
    val id: String,
    val arabicName: String,
    val shadowFactor: Double,
    val aladhanSchoolId: Int,
) {
    SHAFII("shafii", "الجمهور (شافعي، مالكي، حنبلي)", 1.0, 0),
    HANAFI("hanafi", "المذهب الحنفي", 2.0, 1);

    companion object {
        fun fromId(id: String?): AsrJuristicMethod =
            entries.firstOrNull { it.id == id } ?: SHAFII
    }
}

enum class HighLatitudeRule(
    val id: String,
    val arabicName: String,
) {
    MIDDLE_OF_NIGHT("middle_of_night", "منتصف الليل"),
    SEVENTH_OF_NIGHT("seventh_of_night", "سُبع الليل"),
    TWILIGHT_ANGLE("twilight_angle", "قاعدة الزاوية");

    companion object {
        fun fromId(id: String?): HighLatitudeRule =
            entries.firstOrNull { it.id == id } ?: MIDDLE_OF_NIGHT
    }
}

data class PrayerRuleConfig(
    val iqamahMinutesAfterAdhan: Int = DEFAULT_IQAMAH_MINUTES,
    val silentEnabled: Boolean = true,
    val silentBeforeIqamahMinutes: Int = DEFAULT_SILENT_BEFORE_IQAMAH_MINUTES,
    val silentDurationMinutes: Int = DEFAULT_SILENT_DURATION_MINUTES,
    val manualAdjustmentMinutes: Int = 0,
) {
    companion object {
        const val DEFAULT_IQAMAH_MINUTES = 30
        const val DEFAULT_SILENT_BEFORE_IQAMAH_MINUTES = 5
        const val DEFAULT_SILENT_DURATION_MINUTES = 20
    }
}

data class LocationConfig(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val cityName: String = "",
    val countryName: String = "",
    val countryCode: String = "",
    val timeZoneId: String = java.util.TimeZone.getDefault().id,
    val isAutoDetected: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
) {
    val hasValidLocation: Boolean
        get() = latitude != null && longitude != null

    val displayLocation: String
        get() = when {
            cityName.isNotBlank() && countryName.isNotBlank() -> "$cityName، $countryName"
            cityName.isNotBlank() -> cityName
            hasValidLocation -> String.format(java.util.Locale.US, "%.3f, %.3f", latitude, longitude)
            else -> "لم يتم تحديد الموقع بعد"
        }
}

data class AppSettings(
    val masterSilentEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val calculationMethod: CalculationMethod = CalculationMethod.MUSLIM_WORLD_LEAGUE,
    val asrMethod: AsrJuristicMethod = AsrJuristicMethod.SHAFII,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
    val location: LocationConfig = LocationConfig(),
    val prayerRules: Map<PrayerType, PrayerRuleConfig> = defaultPrayerRules(),
    val lastOnlineSyncMillis: Long = 0L,
    val lastSyncSource: String = "حساب فلكي محلي",
    val lastScheduleRebuildMillis: Long = 0L,
    val lastErrorNotice: String = "",
) {
    fun ruleFor(prayerType: PrayerType): PrayerRuleConfig =
        prayerRules[prayerType] ?: PrayerRuleConfig()

    companion object {
        fun defaultPrayerRules(): Map<PrayerType, PrayerRuleConfig> =
            PrayerType.entries.associateWith { PrayerRuleConfig() }
    }
}

data class DailyPrayerTimes(
    val dateIso: String,
    val timeZoneId: String,
    val fajrMillis: Long,
    val sunriseMillis: Long,
    val dhuhrMillis: Long,
    val asrMillis: Long,
    val maghribMillis: Long,
    val ishaMillis: Long,
    val source: String = "حساب فلكي محلي",
) {
    fun adhanMillis(prayer: PrayerType): Long = when (prayer) {
        PrayerType.FAJR -> fajrMillis
        PrayerType.DHUHR -> dhuhrMillis
        PrayerType.ASR -> asrMillis
        PrayerType.MAGHRIB -> maghribMillis
        PrayerType.ISHA -> ishaMillis
    }
}

data class ComputedPrayerEntry(
    val prayerType: PrayerType,
    val dateIso: String,
    val adhanMillis: Long,
    val iqamahMillis: Long,
    val silentStartMillis: Long,
    val silentEndMillis: Long,
    val silentEnabled: Boolean,
)

data class SilentWindow(
    val windowId: String,
    val primaryPrayer: PrayerType,
    val coveredPrayers: List<PrayerType>,
    val startMillis: Long,
    val endMillis: Long,
    val dateIso: String,
) {
    val labelArabic: String
        get() = coveredPrayers.distinct().joinToString(" و") { it.arabicName }
}

data class AudioSessionState(
    val isSilentActiveByApp: Boolean = false,
    val activeWindowId: String? = null,
    val activePrayerLabel: String? = null,
    val activeEndMillis: Long = 0L,
    val savedRingerMode: Int? = null,
    val savedInterruptionFilter: Int? = null,
    val activatedAtMillis: Long = 0L,
)

data class PermissionStatusSnapshot(
    val hasCoarseLocation: Boolean = false,
    val hasFineLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val canScheduleExactAlarms: Boolean = false,
    val hasDndPolicyAccess: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isPowerSaveModeActive: Boolean = false,
    val isNetworkConnected: Boolean = false,
) {
    val hasAnyLocation: Boolean get() = hasCoarseLocation || hasFineLocation
    val isCoreSilentOperational: Boolean get() = hasDndPolicyAccess
    val missingCriticalItems: List<String>
        get() = buildList {
            if (!hasDndPolicyAccess) add("صلاحية عدم الإزعاج للتحكم بوضع الصامت")
            if (!canScheduleExactAlarms) add("صلاحية المنبهات الدقيقة لتشغيل الصامت في وقته")
            if (!hasAnyLocation) add("صلاحية الموقع لحساب مواقيت مدينتك تلقائياً")
        }
}
