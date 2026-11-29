package com.voltikhealth.app.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.GlucoseStats
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.readings
import com.voltikhealth.app.ui.history.HistoryContent
import com.voltikhealth.app.ui.history.HistoryState
import com.voltikhealth.app.ui.history.Period
import com.voltikhealth.app.ui.home.HomeContent
import com.voltikhealth.app.ui.home.HomeState
import com.voltikhealth.app.ui.onboarding.OnboardingScreen
import com.voltikhealth.app.ui.reading.AddReadingContent
import com.voltikhealth.app.ui.reading.AddReadingState
import com.voltikhealth.app.ui.settings.SettingsContent
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import com.voltikhealth.app.ui.welcome.WelcomeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Pictures of every screen, made on the JVM (Robolectric + Roborazzi), so a
 * visual change shows up in review without a phone. Run:
 *   ./gradlew recordRoborazziStagingDebug   (pictures go to app/build/outputs/roborazzi)
 * Fixed clock and example data, so the pictures are the same on any machine.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class Screenshots {
    @get:Rule val compose = createComposeRule()

    private val demo = DemoData(FIXED_CLOCK)
    private val thresholds = Thresholds()

    private fun shot(name: String, theme: ThemeMode = ThemeMode.Light, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                VoltikTheme(theme) {
                    Surface(Modifier.fillMaxSize(), color = VoltikTheme.colors.background) { Box { content() } }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun homeState(value: Int, minutesOld: Long = 2, alerts: List<Alert> = emptyList()) = HomeState(
        loading = false,
        latest = demo.all().last().copy(valueMgDl = value, measuredAt = NOW.minus(Duration.ofMinutes(minutesOld)), trend = Trend.Falling),
        // Three hours that end at the value shown, falling gently, so the chart matches the card.
        recent = readings((0 until 36).map { value + (35 - it) }),
        alerts = alerts,
        devices = demo.devices(),
        now = NOW,
    )

    @Composable private fun Home(state: HomeState, online: Boolean = true) =
        HomeContent("Manuel", SessionMode.Api, thresholds, state, online, {}, {}, {}, {})

    @Test fun welcome() = shot("01_welcome") { WelcomeScreen(null, { Result.success(Unit) }, {}, demoAllowed = true) }
    @Test fun welcomeDark() = shot("01_welcome_dark", ThemeMode.Dark) { WelcomeScreen(null, { Result.success(Unit) }, {}, demoAllowed = true) }
    @Test fun onboardingRole() = shot("02_onboarding_role") { OnboardingScreen("Manuel", { Result.success(Unit) }, {}) }

    @Test fun homeInRange() = shot("03_home_in_range") { Home(homeState(112)) }
    @Test fun homeInRangeDark() = shot("03_home_in_range_dark", ThemeMode.Dark) { Home(homeState(112)) }
    @Test fun homeLowWithAlert() = shot("04_home_low_alert") {
        Home(homeState(64, alerts = demo.alerts().filter { it.pending }))
    }
    @Test fun homeCriticalAlert() = shot("04_home_critical") {
        Home(homeState(52, alerts = listOf(Alert("c", "critical_low", AlertSeverity.Critical, "Glicemia muito baixa", "A glicemia está em 52 mg/dL.", "Coma 15 g de açúcar de absorção rápida.", NOW, true))))
    }
    @Test fun homeStaleOffline() = shot("05_home_stale_offline") { Home(homeState(118, minutesOld = 26), online = false) }
    @Test fun homeEmpty() = shot("06_home_empty") { Home(HomeState(loading = false, now = NOW)) }
    @Test fun homeLargeText() = shot("07_home_font_200", fontScale = 2f) { Home(homeState(112)) }

    @Test fun historyWeek() = shot("08_history_week") {
        val from = NOW.minus(Period.Week.length)
        val list = demo.all().filter { it.measuredAt >= from }
        HistoryContent(SessionMode.Demo, thresholds, HistoryState(Period.Week, false, from, NOW, list, GlucoseStats.compute(list, from, NOW), demo.alerts()), {}, {})
    }
    @Test fun historyDayDark() = shot("08_history_day_dark", ThemeMode.Dark) {
        val from = NOW.minus(Period.Day.length)
        val list = demo.all().filter { it.measuredAt >= from }
        HistoryContent(SessionMode.Api, thresholds, HistoryState(Period.Day, false, from, NOW, list, GlucoseStats.compute(list, from, NOW), demo.alerts()), {}, {})
    }
    @Test fun historyLittleData() = shot("09_history_little_data") {
        val from = NOW.minus(Period.Day.length)
        val list = readings(List(40) { 90 + it * 3 })
        HistoryContent(SessionMode.Api, thresholds, HistoryState(Period.Day, false, from, NOW, list, GlucoseStats.compute(list, from, NOW)), {}, {})
    }

    @Test fun addReadingLow() = shot("10_add_reading_low") {
        AddReadingContent(thresholds, AddReadingState(text = "62", measuredAt = NOW), {}, {}, {}, {}, autoFocus = false)
    }
    @Test fun addReadingInvalid() = shot("10_add_reading_invalid") {
        AddReadingContent(thresholds, AddReadingState(text = "8", measuredAt = NOW), {}, {}, {}, {}, autoFocus = false)
    }

    @Test fun settings() = shot("11_settings") {
        SettingsContent(demo.user, demo.patient, SessionMode.Api, demo.devices(), ThemeMode.System, null, false, {}, {}, {}, {}, { Result.success(Unit) })
    }
    @Test fun settingsDark() = shot("11_settings_dark", ThemeMode.Dark) {
        SettingsContent(demo.user, demo.patient, SessionMode.Api, demo.devices(), ThemeMode.Dark, "pt", true, {}, {}, {}, {}, { Result.success(Unit) })
    }
}

/** The same screens in English (values-en). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ScreenshotsEnglish {
    @get:Rule val compose = createComposeRule()

    @Test fun homeEnglish() {
        val demo = DemoData(FIXED_CLOCK)
        compose.setContent {
            VoltikTheme(ThemeMode.Light) {
                Surface(Modifier.fillMaxSize(), color = VoltikTheme.colors.background) {
                    HomeContent(
                        "Manuel", SessionMode.Demo, Thresholds(),
                        HomeState(false, demo.all().last(), demo.all().takeLast(36), demo.alerts().filter { it.pending }, demo.devices(), now = NOW),
                        true, {}, {}, {}, {},
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/12_home_english.png")
    }
}
