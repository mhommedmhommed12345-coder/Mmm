package com.example

import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.AppSettings
import com.example.domain.model.AsrJuristicMethod
import com.example.domain.model.CalculationMethod
import com.example.domain.model.HighLatitudeRule
import com.example.domain.model.LocationConfig
import com.example.domain.model.PrayerType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper

/**
 * End-to-end Jetpack Compose UI journey tests running on Robolectric (API 36),
 * verifying the complete Arabic RTL experience across the onboarding wizard and all 5 screens:
 * Home, Iqamah Settings, Silent Settings, Location & Prayer Times, and App Status.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhushooUiJourneyRobolectricTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun app(): KhushooApplication =
        ApplicationProvider.getApplicationContext<Context>() as KhushooApplication

    private fun scrollListToTag(tag: String) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        composeRule.waitForIdle()
    }

    private fun scrollListToText(text: String) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))
        composeRule.waitForIdle()
    }

    private fun awaitSettings(
        timeoutMillis: Long = 5_000L,
        predicate: (AppSettings) -> Boolean,
    ) {
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis) {
            ShadowLooper.idleMainLooper()
            runBlocking { predicate(app().settingsStore.getSettings()) }
        }
        composeRule.waitForIdle()
    }

    private fun prepareSeededApp(
        dndGranted: Boolean = false,
        powerSaveActive: Boolean = false,
    ) {
        val application = app()
        val nm = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pm = application.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(nm).setNotificationPolicyAccessGranted(dndGranted)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(pm).setIsPowerSaveMode(powerSaveActive)

        runBlocking {
            application.settingsStore.setOnboardingCompleted(true)
            application.settingsStore.setMasterSilentEnabled(true)
            application.settingsStore.applyIqamahToAll(30)
            application.settingsStore.resetAllSilentRulesToDefaults()
            application.settingsStore.updateCalculationMethod(CalculationMethod.UMM_AL_QURA)
            application.settingsStore.updateAsrMethod(AsrJuristicMethod.SHAFII)
            application.settingsStore.updateHighLatitudeRule(HighLatitudeRule.MIDDLE_OF_NIGHT)
            application.settingsStore.updatePrayerRule(PrayerType.MAGHRIB) {
                it.copy(manualAdjustmentMinutes = 0)
            }
            application.settingsStore.updateLocation(
                LocationConfig(
                    latitude = 21.4225,
                    longitude = 39.8262,
                    cityName = "مكة المكرمة",
                    countryName = "السعودية",
                    countryCode = "SA",
                    timeZoneId = "Asia/Riyadh",
                    isAutoDetected = true,
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            )
            application.repository.rebuildLocalOfflineCache()
        }
    }

    @Test
    fun `1_first launch onboarding wizard steps through all 4 permission steps into home`() {
        runBlocking {
            app().settingsStore.setOnboardingCompleted(false)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithText("إعداد خشوع").fetchSemanticsNodes().isNotEmpty()
            }

            // Step 1: Location
            composeRule.onNodeWithText("إعداد خشوع").assertIsDisplayed()
            composeRule.onNodeWithText("تحديد الموقع ومواقيت الصلاة").assertIsDisplayed()
            composeRule.onNodeWithTag("wizard_next_button").performClick()
            composeRule.waitForIdle()

            // Step 2: Do Not Disturb
            composeRule.onNodeWithText("صلاحية عدم الإزعاج (التحكم بالصامت)").assertIsDisplayed()
            composeRule.onNodeWithTag("wizard_next_button").performClick()
            composeRule.waitForIdle()

            // Step 3: Exact Alarms & Notifications
            composeRule.onNodeWithText("صلاحية المنبهات الدقيقة").assertIsDisplayed()
            composeRule.onNodeWithTag("wizard_next_button").performClick()
            composeRule.waitForIdle()

            // Step 4: Background & Battery
            composeRule.onNodeWithText("الاستمرارية في الخلفية والبطارية").assertIsDisplayed()
            composeRule.onNodeWithTag("wizard_next_button").performClick()

            // Reaches main app with bottom navigation bar
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithTag("nav_home").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
            awaitSettings { it.onboardingCompleted }
            assertTrue(runBlocking { app().settingsStore.getSettings().onboardingCompleted })
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `2_home screen displays city, 5 prayers, missing DND alert, and persists master switch`() {
        prepareSeededApp(dndGranted = false, powerSaveActive = false)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithText("مكة المكرمة، السعودية").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("home_city_header").assertIsDisplayed()
            composeRule.onNodeWithText("مكة المكرمة، السعودية").assertIsDisplayed()

            scrollListToTag("home_master_silent_switch")
            composeRule.onNodeWithTag("home_master_silent_switch").performClick()
            awaitSettings { !it.masterSilentEnabled }
            composeRule.waitUntil(3_000L) {
                composeRule.onAllNodesWithText("متوقف مؤقتاً — لن يتم كتم الهاتف أثناء الصلاة")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("home_master_silent_switch").performClick()
            awaitSettings { it.masterSilentEnabled }

            scrollListToTag("home_permission_warning_card")
            composeRule.onNodeWithTag("home_permission_warning_card").assertIsDisplayed()

            scrollListToTag("prayer_card_fajr")
            composeRule.onNodeWithTag("prayer_card_fajr").assertIsDisplayed()
            scrollListToTag("prayer_card_isha")
            composeRule.onNodeWithTag("prayer_card_isha").assertIsDisplayed()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `3_iqamah and silent settings allow independent per-prayer customization and defaults reset`() {
        prepareSeededApp(dndGranted = true)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithTag("nav_iqamah").fetchSemanticsNodes().isNotEmpty()
            }

            // Iqamah Settings
            composeRule.onNodeWithTag("nav_iqamah").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("إعدادات الإقامة لكل صلاة").assertIsDisplayed()

            scrollListToTag("iqamah_preset_fajr_15")
            composeRule.onNodeWithTag("iqamah_preset_fajr_15").performClick()
            awaitSettings { it.ruleFor(PrayerType.FAJR).iqamahMinutesAfterAdhan == 15 }

            scrollListToTag("iqamah_reset_default_all_button")
            composeRule.onNodeWithTag("iqamah_reset_default_all_button").performClick()
            awaitSettings { it.ruleFor(PrayerType.FAJR).iqamahMinutesAfterAdhan == 30 }

            // Silent Settings
            composeRule.onNodeWithTag("nav_silent").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("إعدادات الصامت لكل صلاة").assertIsDisplayed()

            scrollListToTag("silent_toggle_fajr")
            composeRule.onNodeWithTag("silent_toggle_fajr").performClick()
            awaitSettings {
                !it.ruleFor(PrayerType.FAJR).silentEnabled && it.ruleFor(PrayerType.DHUHR).silentEnabled
            }

            scrollListToTag("silent_before_inc_dhuhr")
            composeRule.onNodeWithTag("silent_before_inc_dhuhr").performClick()
            scrollListToTag("silent_dur_inc_dhuhr")
            composeRule.onNodeWithTag("silent_dur_inc_dhuhr").performClick()
            awaitSettings {
                val d = it.ruleFor(PrayerType.DHUHR)
                d.silentBeforeIqamahMinutes == 6 && d.silentDurationMinutes == 21
            }

            scrollListToTag("silent_reset_defaults_button")
            composeRule.onNodeWithTag("silent_reset_defaults_button").performClick()
            awaitSettings {
                it.ruleFor(PrayerType.FAJR).silentEnabled &&
                    it.ruleFor(PrayerType.DHUHR).silentBeforeIqamahMinutes == 5 &&
                    it.ruleFor(PrayerType.DHUHR).silentDurationMinutes == 20
            }
        }
    }

    @Test
    fun `4a_location screen manual coordinates dialog saves custom city and coordinates`() {
        prepareSeededApp(dndGranted = true)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithTag("nav_location").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("nav_location").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("location_current_city_text").assertIsDisplayed()

            // Open manual coordinates dialog and save Cairo
            scrollListToTag("location_manual_coords_button")
            composeRule.onNodeWithTag("location_manual_coords_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("اسم المدينة (اختياري)").performTextReplacement("القاهرة")
            composeRule.onNodeWithText("خط العرض (Latitude)").performTextReplacement("30.0444")
            composeRule.onNodeWithText("خط الطول (Longitude)").performTextReplacement("31.2357")
            composeRule.onNodeWithText("حفظ").performClick()
            awaitSettings { it.location.cityName == "القاهرة" }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `4b_location screen persists asr school, high latitude rule, and manual prayer offsets`() {
        prepareSeededApp(dndGranted = true)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithTag("nav_location").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("nav_location").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("location_current_city_text").assertIsDisplayed()

            // Change Asr school, High Latitude rule, and Maghrib manual offset
            scrollListToTag("asr_method_hanafi")
            composeRule.onNodeWithTag("asr_method_hanafi").performClick()
            awaitSettings { it.asrMethod == AsrJuristicMethod.HANAFI }

            scrollListToTag("high_lat_seventh_of_night")
            composeRule.onNodeWithTag("high_lat_seventh_of_night").performClick()
            awaitSettings { it.highLatitudeRule == HighLatitudeRule.SEVENTH_OF_NIGHT }

            scrollListToTag("offset_inc_maghrib")
            composeRule.onNodeWithTag("offset_inc_maghrib").performClick()
            awaitSettings { it.ruleFor(PrayerType.MAGHRIB).manualAdjustmentMinutes == 1 }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp")
    fun `5_status screen shows power save warning, permissions, offline cache, and back returns to home`() {
        prepareSeededApp(dndGranted = false, powerSaveActive = true)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithTag("nav_status").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("nav_status").performClick()
            composeRule.waitForIdle()

            scrollListToText("وضع توفير الطاقة مفعّل حالياً")
            composeRule.onNode(hasText("وضع توفير الطاقة مفعّل حالياً", substring = true)).assertIsDisplayed()

            scrollListToText("إعادة الجدولة بعد إعادة التشغيل")
            composeRule.onNodeWithText("إعادة الجدولة بعد إعادة التشغيل").assertIsDisplayed()

            scrollListToTag("status_rebuild_schedule_button")
            composeRule.onNodeWithTag("status_rebuild_schedule_button").assertIsDisplayed()

            scrollListToTag("status_sync_now_button")
            composeRule.onNodeWithTag("status_sync_now_button").assertIsDisplayed()

            // Back button from secondary tab returns cleanly to Home
            scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
            }
            composeRule.waitUntil(4_000L) {
                ShadowLooper.idleMainLooper()
                composeRule.onAllNodesWithTag("home_city_header").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("home_city_header").assertIsDisplayed()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp")
    fun `6_narrow 360dp screen displays complete Iqamah and Silent steppers without clipping`() {
        prepareSeededApp(dndGranted = true)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(4_000L) {
                composeRule.onAllNodesWithTag("nav_iqamah").fetchSemanticsNodes().isNotEmpty()
            }

            // Open Iqamah Settings on narrow 360dp phone
            composeRule.onNodeWithTag("nav_iqamah").performClick()
            composeRule.waitForIdle()

            // Verify Fajr card has BOTH - and + buttons >= 48dp and completely inside card bounds
            scrollListToTag("iqamah_card_fajr")
            val fajrCardBounds = composeRule.onNodeWithTag("iqamah_card_fajr").getBoundsInRoot()
            val fajrDecNode = composeRule.onNodeWithTag("iqamah_dec_fajr")
            val fajrIncNode = composeRule.onNodeWithTag("iqamah_inc_fajr")

            fajrDecNode.assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            fajrIncNode.assertIsDisplayed().assertWidthIsAtLeast(48.dp)

            val decBounds = fajrDecNode.getBoundsInRoot()
            val incBounds = fajrIncNode.getBoundsInRoot()
            assertTrue("Decrement button clipped outside card", decBounds.left >= fajrCardBounds.left && decBounds.right <= fajrCardBounds.right)
            assertTrue("Increment button clipped outside card", incBounds.left >= fajrCardBounds.left && incBounds.right <= fajrCardBounds.right)

            // Verify compact 2-line Adhan & live-updating Iqamah badge is unclipped inside the card
            val badgeNode = composeRule.onNodeWithTag("iqamah_times_badge_fajr")
            badgeNode.assertIsDisplayed()
            val badgeBounds = badgeNode.getBoundsInRoot()
            assertTrue("Times badge clipped outside card", badgeBounds.left >= fajrCardBounds.left && badgeBounds.right <= fajrCardBounds.right)
            composeRule.onNodeWithTag("iqamah_adhan_time_fajr").assertIsDisplayed()
            val iqamahTimeNode = composeRule.onNodeWithTag("iqamah_live_time_fajr")
            iqamahTimeNode.assertIsDisplayed()

            val initialIqamahLabel = iqamahTimeNode.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("")

            // Verify + and - buttons persist AND update the live Iqamah time label immediately
            fajrIncNode.performClick()
            awaitSettings { it.ruleFor(PrayerType.FAJR).iqamahMinutesAfterAdhan == 31 }
            composeRule.waitForIdle()
            val incrementedIqamahLabel = iqamahTimeNode.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("")
            assertNotEquals("Iqamah live time label should update after incrementing", initialIqamahLabel, incrementedIqamahLabel)

            fajrDecNode.performClick()
            awaitSettings { it.ruleFor(PrayerType.FAJR).iqamahMinutesAfterAdhan == 30 }
            composeRule.waitForIdle()
            val restoredIqamahLabel = iqamahTimeNode.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("")
            assertEquals("Iqamah live time label should return after decrementing", initialIqamahLabel, restoredIqamahLabel)

            // Verify bottom-most prayer (Isha) is fully reachable and unclipped
            scrollListToTag("iqamah_card_isha")
            composeRule.onNodeWithTag("iqamah_inc_isha").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            composeRule.onNodeWithTag("iqamah_dec_isha").assertIsDisplayed().assertWidthIsAtLeast(48.dp)

            // Open Silent Settings on same narrow 360dp phone and verify unclipped steppers
            composeRule.onNodeWithTag("nav_silent").performClick()
            composeRule.waitForIdle()
            scrollListToTag("silent_dur_inc_fajr")
            composeRule.onNodeWithTag("silent_toggle_fajr").assertIsDisplayed()
            composeRule.onNodeWithTag("silent_before_dec_fajr").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            composeRule.onNodeWithTag("silent_before_inc_fajr").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            composeRule.onNodeWithTag("silent_dur_dec_fajr").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            composeRule.onNodeWithTag("silent_dur_inc_fajr").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        }
    }
}
