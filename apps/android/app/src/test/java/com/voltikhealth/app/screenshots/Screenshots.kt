package com.voltikhealth.app.screenshots

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.StatusChip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.ui.auth.OnboardingScreen
import com.voltikhealth.app.ui.auth.SignInScreen
import com.voltikhealth.app.ui.auth.SplashScreen
import com.voltikhealth.app.ui.kit.ToastHost
import com.voltikhealth.app.ui.kit.Toaster
import com.voltikhealth.app.ui.root.AgendaRoute
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.BookRoute
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.CaregiversRoute
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.DoctorRoute
import com.voltikhealth.app.ui.root.EmergencyRoute
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.HistoryRoute
import com.voltikhealth.app.ui.root.IrisRoute
import com.voltikhealth.app.ui.root.MessagesRoute
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.PersonalDataRoute
import com.voltikhealth.app.ui.root.ProfileRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.RootActions
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.SubscriptionRoute
import com.voltikhealth.app.ui.root.TargetRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal object NoRoot : RootActions {
    override fun signOut() = Unit
    override fun setTheme(mode: ThemeMode) = Unit
    override suspend fun deleteAccount() = Result.success(Unit)
    override fun patientUpdated(patient: Patient) = Unit
}

/** Renders the real app shell over the example data, opened on [start]. */
abstract class ShotsBase {
    @get:Rule val compose = createComposeRule()

    protected fun app(role: Role = Role.Patient, start: Any? = null, theme: ThemeMode = ThemeMode.Light, online: Boolean = true, fontScale: Float = 1f, alerts: Boolean = false) {
        val data = DemoData(FIXED_CLOCK)
        val ready = RootState.Ready(data.user, if (role == Role.Patient) data.patient else null, role, SessionMode.Demo, demoRepositories(data))
        set(theme, fontScale) { AppShell(ready, NoRoot, FIXED_CLOCK, online, theme, start, alerts) }
    }

    protected fun set(theme: ThemeMode = ThemeMode.Light, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                VoltikTheme(theme) { Surface(Modifier.fillMaxSize(), color = VoltikTheme.colors.background) { content() } }
            }
        }
    }

    protected fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }
}

/**
 * Pictures of every screen of the Android prototype, made on the JVM (Robolectric +
 * Roborazzi) with the example data and a fixed clock, so they are the same on any
 * machine and a visual change shows up in review. Run:
 *   ./gradlew recordRoborazziStagingDebug   (pictures in app/build/outputs/roborazzi)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class Screenshots : ShotsBase() {
    // sign-in
    @Test fun splash() { set { SplashScreen() }; shot("00_splash") }
    @Test fun signIn() { set { ToastHost(Toaster(), 32.dp) { SignInScreen(null, { Result.success(Unit) }, { Result.success(Unit) }, {}) } }; shot("01_signin") }
    /** Robolectric does not sign the app, and the mock flavour has no client id: either way the person is told. */
    @Test fun signInWithMicrosoft() {
        set { ToastHost(Toaster(), 32.dp) { SignInScreen(null, { Result.success(Unit) }, { Result.success(Unit) }, {}) } }
        compose.onNodeWithText("Continuar com Microsoft").performScrollTo().performClick()
        val why = if (com.voltikhealth.app.BuildConfig.MOCK) "Início de sessão ainda não configurado." else "Não foi possível entrar."
        compose.onNodeWithText(why, substring = true).performScrollTo().assertExists()
        shot("01_signin_microsoft")
    }
    @Test fun register() {
        set { ToastHost(Toaster(), 32.dp) { SignInScreen(null, { Result.success(Unit) }, { Result.success(Unit) }, {}) } }
        compose.onNodeWithText("Criar conta").performScrollTo().performClick()
        shot("01_register")
        compose.onNodeWithText("Sou profissional de saúde").performClick()
        shot("01_register_professional")
        compose.onNodeWithText("Continuar com Apple").performScrollTo().performClick()
        compose.onNodeWithText("Criar conta com Apple encontra-se atualmente indisponível.", substring = true).performScrollTo().assertExists()
        shot("01_register_provider_unavailable")
    }
    @Test fun onboarding() { set { OnboardingScreen("Manuel", { Result.success(Unit) }, {}) }; shot("02_onboarding") }
    @Test fun onboardingTargets() {
        set { OnboardingScreen("Manuel", { Result.success(Unit) }, {}) }
        compose.onNodeWithText("Use o intervalo combinado", substring = true).performScrollTo()
        shot("02_onboarding_targets")
    }

    // patient
    @Test fun home() { app(); shot("10_home") }
    @Test fun homeDark() { app(theme = ThemeMode.Dark); shot("10_home_dark") }
    @Test fun home24h() {
        app()
        compose.onNodeWithText("Últimas 24 h").performScrollTo().performClick()
        compose.waitForIdle()
        shot("10_home_24h")
    }
    @Test fun homeOffline() { app(online = false); shot("10_home_offline") }
    @Test fun homeFont200() { app(fontScale = 2f); shot("10_home_font_200") }
    /** The ring's colour for each band: very low, low, in range, high, very high, out of date. */
    @Test fun gaugeBands() {
        set {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            ) {
                listOf(
                    Triple(48, GlucoseStatus.CriticalLow, Trend.FallingFast) to Triple(64, GlucoseStatus.Low, Trend.Falling),
                    Triple(112, GlucoseStatus.InRange, Trend.Stable) to Triple(212, GlucoseStatus.High, Trend.Rising),
                    Triple(286, GlucoseStatus.CriticalHigh, Trend.RisingFast) to Triple(118, GlucoseStatus.Stale, Trend.Unknown),
                ).forEach { (a, b) ->
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly) {
                        listOf(a, b).forEach { (v, st, tr) ->
                            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                GlucoseGauge(v, st, tr, baseSize = 170.dp)
                                StatusChip(st, minutesAgo = 26)
                            }
                        }
                    }
                }
            }
        }
        shot("13_gauge_bands")
    }
    @Test fun homeAlert() {
        app(alerts = true)
        compose.mainClock.advanceTimeBy(16_000)
        shot("11_alert_sheet")
    }
    @Test fun diary() { app(start = DiaryRoute); shot("20_diary") }
    @Test fun diaryTomorrow() {
        app(start = DiaryRoute)
        compose.onAllNodesWithText("30").onFirst().performClick()
        shot("20_diary_planning")
    }
    @Test fun insulinSheet() {
        app(start = DiaryRoute)
        compose.onNodeWithContentDescription("Registar insulina").performScrollTo().performClick()
        shot("21_insulin_sheet")
    }
    @Test fun addMeal() {
        app(start = DiaryRoute)
        compose.onNodeWithContentDescription("Adicionar a Lanche").performScrollTo().performClick()
        shot("22_add_meal_search")
        compose.onNodeWithText("Banana").performScrollTo().performClick()
        shot("22_add_meal_amount")
    }
    @Test fun history() { app(start = HistoryRoute); shot("30_history") }
    @Test fun historyReports() {
        app(start = HistoryRoute)
        compose.onNodeWithText("Semana").performClick()
        compose.onNodeWithText("Relatórios").performScrollTo().performClick()
        shot("30_history_week_reports")
    }
    @Test fun report() { app(start = ReportRoute("r1")); shot("31_report") }
    @Test fun doctor() { app(start = DoctorRoute); shot("40_doctor") }
    @Test fun doctorMessages() {
        app(start = DoctorRoute)
        compose.onNodeWithText("Mensagens").performClick()
        shot("40_doctor_messages")
    }
    @Test fun book() { app(start = BookRoute); shot("41_book") }
    @Test fun thread() { app(start = ThreadRoute("dr")); shot("42_thread") }
    @Test fun call() {
        app(start = DoctorRoute)
        compose.onAllNodesWithText("Entrar na teleconsulta").onFirst().performClick()
        shot("43_teleconsultation")
    }
    @Test fun iris() { app(start = IrisRoute); shot("50_iris") }
    @Test fun profile() { app(start = ProfileRoute); shot("60_profile") }
    @Test fun personal() { app(start = PersonalDataRoute); shot("61_personal_data") }
    @Test fun target() { app(start = TargetRoute); shot("62_target_range") }
    @Test fun emergency() { app(start = EmergencyRoute); shot("63_emergency_contacts") }
    @Test fun caregivers() { app(start = CaregiversRoute); shot("64_caregivers") }
    @Test fun invite() {
        app(start = CaregiversRoute)
        compose.onNodeWithText("Convidar cuidador").performScrollTo().performClick()
        shot("64_caregivers_invite")
    }
    @Test fun devices() { app(start = DevicesRoute); shot("65_devices") }
    @Test fun subscription() { app(start = SubscriptionRoute); shot("66_subscription") }

    // caregiver
    @Test fun followed() { app(Role.Caregiver); shot("70_caregiver_followed") }
    @Test fun followedPerson() { app(Role.Caregiver, FollowedPersonRoute(0)); shot("71_caregiver_person") }
    @Test fun caregiverAlerts() { app(Role.Caregiver, CaregiverAlertsRoute); shot("72_caregiver_alerts") }
    @Test fun caregiverMessages() { app(Role.Caregiver, MessagesRoute); shot("73_caregiver_messages") }

    // health professional
    @Test fun patients() { app(Role.Professional); shot("80_pro_patients") }
    @Test fun patientFile() { app(Role.Professional, PatientFileRoute(0)); shot("81_pro_patient_file") }
    @Test fun agenda() { app(Role.Professional, AgendaRoute); shot("82_pro_agenda") }

    @Test fun simpleProfile() { app(Role.Professional, com.voltikhealth.app.ui.root.SimpleProfileRoute); shot("83_pro_profile") }
}

/** Whole pages on a tall screen, to compare with the prototype from top to bottom. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class ScreenshotsFullPage : ShotsBase() {
    @Test fun home() { app(); shot("full_home") }
    @Test fun register() {
        set { ToastHost(Toaster(), androidx.compose.ui.unit.Dp(32f)) { SignInScreen(null, { Result.success(Unit) }, { Result.success(Unit) }, {}) } }
        compose.onNodeWithText("Criar conta").performScrollTo().performClick()
        shot("full_register")
    }
    @Test fun diary() { app(start = DiaryRoute); shot("full_diary") }
    @Test fun history() { app(start = HistoryRoute); shot("full_history") }
    @Test fun doctor() { app(start = DoctorRoute); shot("full_doctor") }
    @Test fun profile() { app(start = ProfileRoute); shot("full_profile") }
    @Test fun patientFile() { app(Role.Professional, PatientFileRoute(0)); shot("full_pro_patient_file") }
}

/** The same app in English (values-en). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class ScreenshotsEnglish : ShotsBase() {
    @Test fun home() { app(); shot("12_home_english") }
    @Test fun diary() { app(start = DiaryRoute); shot("20_diary_english") }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
