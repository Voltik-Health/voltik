package com.voltikhealth.app.screenshots

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.voltikhealth.app.ui.root.AlertsRoute
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.MealRoute
import com.voltikhealth.app.ui.root.InsulinRoute
import com.voltikhealth.app.ui.root.ActivityRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.root.WarningsRoute
import com.voltikhealth.app.ui.root.LookRoute
import com.voltikhealth.app.ui.root.LanguageRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.PersonWarningsRoute
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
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
import com.voltikhealth.app.ui.root.MoveVisitRoute
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.UnitsRoute
import com.voltikhealth.app.ui.root.AvailabilityRoute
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
    override fun profileUpdated(user: com.voltikhealth.app.domain.User, patient: com.voltikhealth.app.domain.Patient?) = Unit
    override fun switchRole(role: Role, open: Any?, remember: Boolean) = Unit
    override fun startPatientProfile() = Unit
    override fun joined(who: com.voltikhealth.app.domain.JoinedPatient) = Unit
    override fun refreshAccount() = Unit
    override suspend fun openNewProfile() = Result.success(false)
    override fun opened() = Unit
}

/** Renders the real app shell over the example data, opened on [start]. */
abstract class ShotsBase {
    @get:Rule val compose = createComposeRule()

    /** Like nearly everyone's phone. Without it every screen starts with the notice that no alert rings. */
    protected fun notifications(allowed: Boolean) {
        val app = org.robolectric.Shadows.shadowOf(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>())
        if (allowed) app.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS) else app.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @org.junit.Before fun allowNotifications() = notifications(true)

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
        compose.onNodeWithText("Criar conta").assertDoesNotExist()
        compose.onNodeWithText("Continuar").assertIsNotEnabled() // the date and the type of diabetes are needed
        shot("02_onboarding_targets")
    }

    // patient
    @Test fun home() { app(); shot("10_home") }
    @Test fun homeDark() { app(theme = ThemeMode.Dark); shot("10_home_dark") }
    @Test fun homeToDay() {
        app()
        compose.onNodeWithText("Ver o dia").performScrollTo().performClick()
        compose.onNodeWithText("Valores baixos").performScrollTo().assertExists()
        shot("30_history_day")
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
        compose.onNodeWithContentDescription("Amanhã", substring = true).performClick()
        shot("20_diary_planning")
    }
    @Test fun insulin() {
        app(start = DiaryRoute)
        compose.onNodeWithContentDescription("Registar").performClick()
        compose.onNode(hasText("Insulina") and hasClickAction()).performClick() // in the sheet; the diary has a card with the same name
        shot("21_insulin_empty")
        // It never starts with a dose filled in.
        compose.onNodeWithText("Escolha o tipo e as unidades").assertIsNotEnabled()
        compose.onNodeWithText("Rápida").performClick()
        repeat(3) { compose.onNodeWithContentDescription("Aumentar").performClick() }
        compose.onNodeWithText("Guardar 1,5 unidades de insulina rápida").assertIsEnabled()
        shot("21_insulin")
    }
    @Test fun fingerstick() {
        app(start = FingerstickRoute)
        compose.onNodeWithText("6").performClick()
        compose.onNodeWithText("2").performClick()
        compose.onNodeWithText("Está baixo. Abra o seu plano.").assertExists()
        shot("23_fingerstick_low")
        compose.onNodeWithText("Guardar 62 mg/dL").performClick()
        compose.onNodeWithText("Picada guardada: 62 mg/dL").assertExists()
        // Straight to what to do now, not to a list.
        compose.onNodeWithText("Trate agora do valor baixo").assertExists()
        shot("20_home_saved_low")
    }
    @Test fun fingerstickOnTheWayTo320() {
        app(start = FingerstickRoute)
        compose.mainClock.autoAdvance = false
        listOf("3", "2").forEach { compose.onNodeWithText(it).performClick(); compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithText("Muito baixo").assertDoesNotExist()
        compose.onNodeWithText("0").performClick(); compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Muito alto").assertExists()
    }
    @Test fun insulinFarAboveTheUsual() {
        app(start = InsulinRoute(java.time.LocalDate.now(FIXED_CLOCK).toEpochDay()))
        compose.onNodeWithText("Rápida").performClick()
        repeat(36) { compose.onNodeWithContentDescription("Aumentar").performClick() }
        compose.onNodeWithText("Guardar 18 unidades de insulina rápida").performClick()
        compose.onNodeWithText("São mesmo 18 unidades?").assertExists()
        shot("21_insulin_sure")
        compose.onNodeWithText("Voltar e corrigir").performClick()
        compose.onNodeWithText("Guardar 18 unidades de insulina rápida").assertIsEnabled()
    }
    @Test fun activity() { app(start = ActivityRoute(java.time.LocalDate.now(FIXED_CLOCK).toEpochDay())); shot("24_activity") }
    @Test fun plan() { app(start = PlanRoute()); shot("67_plan") }
    @Test fun `with a very high value the plan starts there`() {
        app(start = PlanRoute(high = true))
        val high = compose.onNodeWithText("Se a glicemia ficar muito alta").fetchSemanticsNode().positionInRoot.y
        org.junit.Assert.assertTrue(high < compose.onNodeWithText("Se a glicemia ficar baixa").fetchSemanticsNode().positionInRoot.y)
        shot("67_plan_high")
    }
    @Test fun warnings() { app(start = WarningsRoute); shot("68_warnings") }
    @Test fun addMeal() {
        app(start = DiaryRoute)
        compose.onNodeWithContentDescription("Registar").performClick()
        compose.onNodeWithText("Refeição").performClick()
        shot("22_add_meal_search")
        compose.onNodeWithText("Banana").performScrollTo().performClick()
        shot("22_add_meal_amount")
    }
    @Test fun history() { app(start = HistoryRoute); shot("30_history") }
    @Test fun historyReports() {
        app(start = HistoryRoute)
        compose.onNodeWithText("Semana").performClick()
        compose.onNodeWithText("Relatórios").performScrollTo().performClick()
        compose.onNodeWithText("Criar relatório").performScrollTo()
        shot("30_history_week_reports")
    }
    @Test fun report() { app(start = ReportRoute("r1")); shot("31_report") }
    @Test fun doctor() { app(start = DoctorRoute); shot("40_doctor") }
    @Test fun doctorMessages() {
        app(start = DoctorRoute)
        compose.onNodeWithText("Mensagens").performClick()
        shot("40_doctor_messages")
    }
    @Test fun book() { app(start = BookRoute()); shot("41_book") }
    @Test fun thread() { app(start = ThreadRoute("dr")); shot("42_thread") }
    @Test fun call() {
        app(start = DoctorRoute)
        compose.onNodeWithText("Ver como é a videochamada").performScrollTo().performClick()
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
        compose.onNodeWithText("Convidar alguém").performClick()
        shot("64_caregivers_invite")
    }
    @Test fun devices() { app(start = DevicesRoute); shot("65_devices") }
    @Test fun subscription() { app(start = SubscriptionRoute()); shot("66_subscription") }

    // caregiver
    @Test fun followed() {
        app(Role.Caregiver)
        // The father's value is in range and his forecast is not: the family sees the same as he does.
        compose.onNodeWithText("Precisa de atenção: Pai.").assertExists()
        compose.onNodeWithText("Risco de valor baixo").assertExists()
        shot("70_caregiver_followed")
    }
    @Test fun followedPerson() {
        app(Role.Caregiver, FollowedPersonRoute("manuel"))
        compose.onNodeWithText("Última leitura há 1 min").assertExists()
        compose.onNodeWithText("Últimas 3 horas").assertExists()
        // Everything the family could do here before is still here.
        listOf("Agora está no intervalo, mas pode baixar. Ligue-lhe e peça que faça uma picada.", "Atualiza sozinho quando há internet.", "Alertas recentes", "Esta noite", "Relatórios da Iris")
            .forEach { compose.onNodeWithText(it).assertExists() }
        listOf("Ligar", "Mensagem", "Escolher\nalertas").forEach { compose.onNodeWithText(it).assertExists() }
        shot("71_caregiver_person")
    }
    @Test fun followedPersonDark() { app(Role.Caregiver, FollowedPersonRoute("manuel"), theme = ThemeMode.Dark); shot("71_caregiver_person_dark") }
    @Test fun followedPersonFont200() { app(Role.Caregiver, FollowedPersonRoute("manuel"), fontScale = 2f); shot("71_caregiver_person_font_200") }
    @Test fun caregiverAlerts() { app(Role.Caregiver, CaregiverAlertsRoute); shot("72_caregiver_alerts") }
    @Test fun caregiverMessages() { app(Role.Caregiver, MessagesRoute); shot("73_caregiver_messages") }

    // health professional
    @Test fun patients() { app(Role.Professional); shot("80_pro_patients") }
    @Test fun patientFile() { app(Role.Professional, PatientFileRoute("manuel")); shot("81_pro_patient_file") }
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
    @Test fun patientFile() { app(Role.Professional, PatientFileRoute("manuel")); shot("full_pro_patient_file") }
    @Test fun historyDay() { app(start = HistoryRoute); compose.onNodeWithText("Dia").performClick(); shot("full_history_day") }
    @Test fun report() { app(start = ReportRoute("own:${java.time.LocalDate.now(FIXED_CLOCK).toEpochDay() - 13}:${java.time.LocalDate.now(FIXED_CLOCK).toEpochDay()}")); shot("full_report") }
    @Test fun reportTechnical() { app(Role.Professional, ReportRoute("made:rui:${java.time.LocalDate.now(FIXED_CLOCK).toEpochDay() - 14}:${java.time.LocalDate.now(FIXED_CLOCK).toEpochDay() - 1}", true, "rui")); shot("full_report_technical") }
    @Test fun newReport() { app(start = NewReportRoute()); shot("full_new_report") }
    @Test fun person() { app(Role.Caregiver, FollowedPersonRoute("manuel")); shot("full_person") }
    @Test fun familyAlerts() { app(Role.Caregiver, CaregiverAlertsRoute); shot("full_family_alerts") }
    @Test fun patients() { app(Role.Professional); shot("full_patients") }
    @Test fun agenda() { app(Role.Professional, AgendaRoute); shot("full_agenda") }
    @Test fun availability() { app(Role.Professional, AvailabilityRoute); shot("full_availability") }
    @Test fun move() { app(Role.Professional, MoveVisitRoute("v4", java.time.LocalDate.now(FIXED_CLOCK).toEpochDay())); shot("full_move_visit") }
    @Test fun book() { app(start = BookRoute()); shot("full_book") }
    @Test fun plan() { app(start = PlanRoute()); shot("full_plan") }
    @Test fun units() { app(start = UnitsRoute); shot("full_units") }
}

/** The same app in English (values-en). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class ScreenshotsEnglish : ShotsBase() {
    @Test fun home() { app(); shot("12_home_english") }
    @Test fun diary() { app(start = DiaryRoute); shot("20_diary_english") }
}

/** In English, no screen may show Portuguese: names of people are the only exception. */
@RunWith(org.robolectric.ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class EnglishOnly(private val name: String, private val role: Role, private val start: Any?) : ShotsBase() {
    @Test fun `nothing in Portuguese`() {
        app(role, start)
        compose.waitForIdle()
        val texts = mutableListOf<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.forEach { texts += it.text }
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.let { texts += it }
            n.children.forEach(::walk)
        }
        compose.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::walk)
        org.junit.Assert.assertTrue(name, texts.size > 3)
        val wrong = texts.filter { t -> PORTUGUESE.containsMatchIn(NAMES.fold(t) { a, n -> a.replace(n, "") }) }
        org.junit.Assert.assertEquals(name, emptyList<String>(), wrong)
        shot("en_$name")
    }

    companion object {
        private val NAMES = listOf("Metalúrgica do Vale", "Inês", "Português", "João", "Conceição", "José", "António", "Fátima")
        private val PORTUGUESE = Regex("[ãõçáéíóúâêôà]|\\b(de|da|para|com|não|uma|mais|ligar|hoje|ontem|dias|valores|refeição|semana|consulta|alertas)\\b", RegexOption.IGNORE_CASE)
        private val day = java.time.LocalDate.now(FIXED_CLOCK).toEpochDay()

        @JvmStatic
        @org.robolectric.ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any?>> = listOf<Triple<String, Role, Any?>>(
            Triple("home", Role.Patient, null), Triple("alerts", Role.Patient, AlertsRoute), Triple("fingerstick", Role.Patient, FingerstickRoute),
            Triple("meal", Role.Patient, MealRoute(day)), Triple("insulin", Role.Patient, InsulinRoute(day)), Triple("activity", Role.Patient, ActivityRoute(day)),
            Triple("diary", Role.Patient, DiaryRoute), Triple("history", Role.Patient, HistoryRoute), Triple("new_report", Role.Patient, NewReportRoute()), Triple("own_report", Role.Patient, ReportRoute("own:${day - 13}:$day", true)), Triple("units", Role.Patient, UnitsRoute), Triple("report", Role.Patient, ReportRoute("r1")),
            Triple("doctor", Role.Patient, DoctorRoute), Triple("book", Role.Patient, BookRoute()), Triple("thread", Role.Patient, ThreadRoute("dr")), Triple("iris", Role.Patient, IrisRoute),
            Triple("profile", Role.Patient, ProfileRoute), Triple("personal", Role.Patient, PersonalDataRoute), Triple("limits", Role.Patient, TargetRoute), Triple("plan", Role.Patient, PlanRoute()),
            Triple("contacts", Role.Patient, EmergencyRoute), Triple("access", Role.Patient, CaregiversRoute), Triple("warnings", Role.Patient, WarningsRoute),
            Triple("look", Role.Patient, LookRoute), Triple("language", Role.Patient, LanguageRoute), Triple("devices", Role.Patient, DevicesRoute), Triple("subscription", Role.Patient, SubscriptionRoute()),
            Triple("family", Role.Caregiver, null), Triple("person", Role.Caregiver, FollowedPersonRoute("maria")), Triple("family_alerts", Role.Caregiver, CaregiverAlertsRoute),
            Triple("family_messages", Role.Caregiver, MessagesRoute), Triple("join", Role.Caregiver, JoinRoute()), Triple("person_warnings", Role.Caregiver, PersonWarningsRoute("maria")),
            Triple("patients", Role.Professional, null), Triple("file", Role.Professional, PatientFileRoute("manuel")), Triple("agenda", Role.Professional, AgendaRoute), Triple("availability", Role.Professional, AvailabilityRoute), Triple("move_visit", Role.Professional, MoveVisitRoute("v4", day)),
            Triple("file_report", Role.Professional, ReportRoute("made:rui:${day - 14}:${day - 1}", true, "rui")), Triple("move_book", Role.Patient, BookRoute(move = "a1")),
            Triple("pro_messages", Role.Professional, MessagesRoute), Triple("pro_profile", Role.Professional, SimpleProfileRoute),
        ).map { arrayOf(it.first, it.second, it.third) }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
