package com.voltikhealth.app.screenshots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AccountRepository
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.DeviceRepository
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.ProfileEdit
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.PersonalDataRoute
import com.voltikhealth.app.ui.root.PersonalFieldRoute
import com.voltikhealth.app.ui.root.ProfileRoute
import com.voltikhealth.app.ui.root.RootActions
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.SensorRoute
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import com.voltikhealth.app.ui.root.TargetRoute
import com.voltikhealth.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** The app over the example data, where what is saved in "Dados pessoais" comes back like in the real one. */
abstract class ProfileShots : ShotsBase() {
    protected val data = DemoData(FIXED_CLOCK)
    protected var failure: AppError? = null
    protected val edits = mutableListOf<ProfileEdit>()
    protected var state by mutableStateOf<RootState.Ready?>(null)

    protected fun open(
        start: Any?, role: Role = Role.Patient, theme: ThemeMode = ThemeMode.Light, fontScale: Float = 1f, mode: SessionMode = SessionMode.Demo,
        devices: List<Device>? = null, reading: GlucoseReading? = null,
    ) {
        val demo = demoRepositories(data)
        val repos = demo.copy(
            account = object : AccountRepository by demo.account {
                override suspend fun updateProfile(user: User, patient: Patient?, edit: ProfileEdit): Result<Pair<User, Patient?>> {
                    failure?.let { return Result.failure(it) }
                    edits += edit
                    return demo.account.updateProfile(user, patient, edit)
                }
            },
            devices = if (devices == null) demo.devices else object : DeviceRepository by demo.devices { override suspend fun devices() = Result.success(devices) },
            glucose = if (devices == null) demo.glucose else object : GlucoseRepository by demo.glucose { override suspend fun latest() = Result.success(reading) },
        )
        state = RootState.Ready(data.user, if (role == Role.Patient) data.patient else null, role, mode, repos)
        val root = object : RootActions by NoRoot {
            override fun profileUpdated(user: User, patient: Patient?) { state = state!!.copy(user = user, patient = patient ?: state!!.patient) }
        }
        set(theme, fontScale) { AppShell(state!!, root, FIXED_CLOCK, true, theme, start, alerts = false) }
        compose.waitForIdle()
    }

    protected fun sensor(status: DeviceStatus = DeviceStatus.Active, daysLeft: Long = 9, daysUsed: Long = 5) = Device(
        "s1", DeviceKind.CgmSensor, "Sensor", status, 82, NOW.minusSeconds(26 * 60), NOW.plus(Duration.ofDays(daysLeft)), NOW.minus(Duration.ofDays(daysUsed)),
    )
    protected fun reading(minutesAgo: Long, value: Int = 112) = GlucoseReading(1, NOW.minusSeconds(minutesAgo * 60), value, Trend.Stable, ReadingSource.Sensor)

    protected fun type(label: String, text: String) = compose.onNodeWithContentDescription(label).performTextReplacement(text)
    protected fun tap(text: String) = compose.onNodeWithText(text).performClick()
    protected fun sees(text: String) = compose.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class ProfileTest : ProfileShots() {
    // ---------- personal details ----------

    @Test fun `a new name shows at once in the profile and at home`() {
        open(ProfileRoute)
        compose.onAllNodesWithText("Manuel Sousa").onFirst().performClick() // the card opens the details
        shot("p_personal")
        tap("Nome")
        type("Nome e apelido", "António Lopes")
        shot("p_name")
        tap("Guardar")
        compose.onNodeWithText("Alterações guardadas").assertIsDisplayed()
        compose.onNodeWithText("António Lopes").assertIsDisplayed()
        shot("p_personal_saved")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("António Lopes").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Olá, António").assertIsDisplayed()
    }

    @Test fun `a wrong phone explains itself and keeps what was typed`() {
        open(PersonalFieldRoute("Phone"))
        type("Número de telefone", "912 345 67")
        tap("Guardar")
        compose.onNodeWithText("Faltam números. Em Portugal são 9, por exemplo 912 345 678.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Número de telefone").assertTextEquals("912 345 67")
        assertTrue(edits.isEmpty())
        shot("p_phone_error")
        type("Número de telefone", "912 345 678")
        compose.onNodeWithText("Faltam números", substring = true).assertDoesNotExist()
        tap("Guardar")
        assertEquals("+351912345678", edits.single().phone)
    }

    @Test fun `without network nothing is lost and the next try saves`() {
        open(PersonalFieldRoute("Weight"))
        failure = AppError.Offline
        type("Peso em quilos", "72,5")
        tap("Guardar")
        compose.onNodeWithText("Sem internet.", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Peso em quilos").assertTextEquals("72,5")
        shot("p_weight_offline")
        failure = AppError.Server
        tap("Guardar")
        compose.onNodeWithText("O servidor não respondeu", substring = true).assertIsDisplayed()
        failure = AppError.Rejected(422, "validation_failed")
        tap("Guardar")
        compose.onNodeWithText("Este valor não foi aceite", substring = true).assertIsDisplayed()
        failure = null
        tap("Guardar")
        assertEquals(72.5, edits.single().patient!!.weightKg!!, 0.0)
    }

    @Test fun `leaving with something not saved asks first`() {
        open(PersonalDataRoute)
        tap("Profissão")
        type("O que faz ou fazia", "Motorista")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Sair sem guardar?").assertIsDisplayed()
        compose.onAllNodes(isRoot())[1].captureDialog("p_leave")
        tap("Continuar aqui")
        compose.onNodeWithContentDescription("O que faz ou fazia").assertTextEquals("Motorista")
        compose.onNodeWithContentDescription("Voltar").performClick()
        tap("Sair sem guardar")
        sees("Serralheiro")
        assertTrue(edits.isEmpty())
    }

    @Test fun `leaving with nothing changed does not ask, and the limits ask too`() {
        open(TargetRoute)
        compose.onAllNodesWithText("Sair sem guardar?").assertCountIs0()
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Aumentar")).onFirst().performSemanticsClick()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Sair sem guardar?").assertIsDisplayed()
    }

    @Test fun birth() {
        open(PersonalFieldRoute("Birth"))
        type("Dia", "31"); type("Mês", "2"); type("Ano", "1952")
        tap("Guardar")
        compose.onNodeWithText("Esta data não existe. Veja o dia e o mês.").assertIsDisplayed()
        shot("p_birth_error")
        type("Dia", "2"); type("Mês", "3")
        compose.onNodeWithText("2 de março de 1952 (74 anos)").assertIsDisplayed()
        shot("p_birth")
        tap("Guardar")
        assertEquals(java.time.LocalDate.of(1952, 3, 2), edits.single().patient!!.birthDate)
    }

    @Test fun `choosing the type says it changes nothing else`() {
        open(PersonalFieldRoute("Diabetes"))
        compose.onNodeWithText("Tipo 1").assertIsSelected()
        tap("Tipo 2")
        sees("não altera doses, limites nem o seu plano")
        shot("p_type")
        val before = state!!.patient!!.thresholds
        tap("Guardar")
        assertEquals(before, state!!.patient!!.thresholds)
        assertEquals(com.voltikhealth.app.domain.DiabetesType.Type2, state!!.patient!!.diabetesType)
    }

    @Test fun therapy() { open(PersonalFieldRoute("Therapy")); shot("p_therapy") }
    @Test fun gender() { open(PersonalFieldRoute("Gender")); compose.onNodeWithText("Prefiro não dizer").assertIsDisplayed(); shot("p_gender") }
    @Test fun height200() { open(PersonalFieldRoute("Height"), fontScale = 2f); type("Altura em centímetros", "20"); tap("Guardar"); shot("p_height_200") }
    @Test fun birth200() { open(PersonalFieldRoute("Birth"), fontScale = 2f); shot("p_birth_200") }

    // ---------- the other profiles ----------

    @Test fun `a caregiver changes the name and the phone, nothing else`() {
        open(SimpleProfileRoute, Role.Caregiver)
        shot("p_caregiver")
        tap("Dados pessoais")
        compose.onNodeWithText("Peso").assertDoesNotExist()
        compose.onNodeWithText("Tipo de diabetes").assertDoesNotExist()
        compose.onNodeWithText("912 345 678").assertIsDisplayed()
        shot("p_caregiver_personal")
        tap("Nome")
        type("Nome e apelido", "Inês Lima")
        tap("Guardar")
        assertEquals(null, edits.single().patient)
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Inês Lima").assertIsDisplayed()
    }

    @Test fun professional() { open(SimpleProfileRoute, Role.Professional); shot("p_professional") }

    // ---------- the sensor ----------

    @Test fun devices() {
        open(DevicesRoute)
        compose.onNodeWithText("Faltam 9 dias para trocar").assertIsDisplayed()
        shot("s_devices")
        compose.onNodeWithText("72\u00A0bpm", substring = true).performScrollTo().assertIsDisplayed()
        // Without sharing, the heart rate goes away.
        compose.onNodeWithContentDescription("Ritmo cardíaco").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("72\u00A0bpm", substring = true).assertDoesNotExist()
        sees("Não está a ser partilhado")
        compose.onNodeWithText("Sensor de glicemia").performScrollTo().performClick()
        compose.onNodeWithText("Se o sensor deixar de mandar valores").assertExists()
        shot("s_sensor")
    }

    @Test fun `with notifications off no screen says that it rings`() {
        notifications(false)
        open(com.voltikhealth.app.ui.root.WarningsRoute)
        compose.onNodeWithText("Não toca: as notificações estão desligadas").assertExists()
        compose.onNodeWithText("Toca sempre", substring = true).assertDoesNotExist()
        shot("s_warnings_off")
    }

    @Test fun `the watch is disconnected and connected again`() {
        open(DevicesRoute)
        tap("Desligar")
        sees("Desligar o relógio?")
        compose.onAllNodesWithText("Desligar").onLast().performClick()
        compose.waitForIdle()
        sees("Nenhum relógio ou pulseira ligado.")
        shot("s_devices_no_watch")
        tap("Voltar a ligar")
        compose.waitForIdle()
        compose.onNodeWithText("Nenhum relógio ou pulseira ligado.").assertDoesNotExist()
        sees("Desligar")
    }

    @Test fun `the example meter is found and read`() {
        open(DevicesRoute)
        compose.onNodeWithText("Ligar novo dispositivo").performClick()
        compose.waitForIdle()
        shot("s_new_device")
        compose.onNodeWithText("Medidor de picada").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithText("Medidor de exemplo").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("É só meu", substring = true).performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.waitUntil(8_000) { compose.onAllNodesWithText("2 medições novas.", substring = true).fetchSemanticsNodes().size == 1 } // the message goes, the result stays
        sees("2 medições novas.")
        compose.onNodeWithText("Última medição: 118", substring = true).assertExists()
        shot("s_devices_meter")
    }

    @Test fun `the very low example ends as an example, with no reminder left behind`() {
        app(start = com.voltikhealth.app.ui.root.AlertsRoute, alerts = true)
        compose.onNodeWithText("Ver um exemplo de valor muito baixo").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Isto é só um exemplo").assertIsDisplayed()
        shot("s_low_example")
        compose.onNodeWithText("Já tratei, avisar daqui a 15 min").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Era só um exemplo. Nada ficou registado.").assertExists()
        compose.onNodeWithText("À espera para medir").assertDoesNotExist()
    }

    @Test fun `insulin filled in and not saved is not lost without asking`() {
        app(start = com.voltikhealth.app.ui.root.InsulinRoute(java.time.LocalDate.now(FIXED_CLOCK).toEpochDay()))
        compose.onNodeWithContentDescription("Fechar").assertExists()
        compose.onNodeWithText("Rápida").performClick()
        compose.onNodeWithContentDescription("Aumentar").performClick(); compose.waitForIdle()
        compose.onNodeWithContentDescription("Fechar").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Sair sem guardar?").assertExists()
    }

    @Test fun `signing out asks first`() {
        open(ProfileRoute)
        compose.onNodeWithText("Terminar sessão").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Terminar sessão?").assertExists()
        compose.onNodeWithText("Continuar aqui").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Terminar sessão?").assertDoesNotExist()
    }

    @Test fun `what the meter brings shows up in a day of the diary already seen`() {
        app()
        fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }
        tap("Diário"); compose.onNodeWithText("26").performClick(); compose.waitForIdle(); tap("Por horas")
        compose.onNodeWithText("Picada no dedo").assertDoesNotExist()
        tap("Início"); compose.onNodeWithText("MS").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Dispositivos").performScrollTo().performClick(); compose.waitForIdle()
        tap("Ligar novo dispositivo"); tap("Medidor de picada")
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        tap("Medidor de exemplo")
        compose.onNodeWithText("É só meu", substring = true).performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        repeat(2) { compose.onNodeWithContentDescription("Voltar").performClick(); compose.waitForIdle() }
        tap("Diário") // from the bar it opens on today
        compose.onNodeWithText("Picada no dedo").assertDoesNotExist()
        compose.onNodeWithText("26").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Picada no dedo").performScrollTo().assertExists()
        shot("s_meter_in_diary")
    }

    @Test fun `an old value is never shown as connected`() {
        open(DevicesRoute, devices = listOf(sensor()), reading = reading(26))
        compose.onNodeWithText("Ligado").assertDoesNotExist()
        compose.onNodeWithText("Sem ligação").assertIsDisplayed()
        compose.onNodeWithText("há\u00A026\u00A0min", substring = true).assertIsDisplayed()
        shot("s_lost")
    }

    @Test fun `without signal the sensor's screen starts with what to do`() {
        open(SensorRoute, devices = listOf(sensor(DeviceStatus.Disconnected)), reading = reading(26))
        compose.onNodeWithText("Aproxime o telemóvel do sensor.").assertIsDisplayed()
        shot("s_sensor_lost")
    }
    @Test fun leave200() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f) // dialogs follow the phone's own setting
        open(PersonalDataRoute, fontScale = 2f, theme = ThemeMode.Dark)
        tap("Nome")
        type("Nome e apelido", "")
        tap("Guardar")
        compose.onNodeWithText("Escreva o seu nome.").assertIsDisplayed()
        shot("p_name_200_dark")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onAllNodes(isRoot())[1].captureDialog("p_leave_200_dark")
    }
    @Test fun `deleting the account asks first`() {
        open(PersonalDataRoute)
        compose.onAllNodesWithText("Apagar conta")[1].performScrollTo().performClick()
        compose.onNodeWithText("Apagar a conta?").assertIsDisplayed()
        compose.onAllNodes(isRoot())[1].captureDialog("p_delete")
    }
    @Test fun warmingUp() { open(DevicesRoute, devices = listOf(sensor(DeviceStatus.WarmingUp, 14, 0))); compose.onNodeWithText("A aquecer").assertIsDisplayed(); shot("s_warming") }
    @Test fun ended() { open(DevicesRoute, devices = listOf(sensor(DeviceStatus.Expired, -1, 14)), reading = reading(70)); compose.onNodeWithText("Terminou").assertIsDisplayed(); shot("s_ended") }
    @Test fun lastDayAndLow() { open(DevicesRoute, devices = listOf(sensor(daysLeft = 1, daysUsed = 13)), reading = reading(2, 62)); compose.onNodeWithText("Falta 1 dia para trocar").assertIsDisplayed(); shot("s_low_last_day") }
    @Test fun noSensor() {
        open(DevicesRoute, devices = emptyList())
        compose.onNodeWithText("Ainda não há um sensor ligado").assertIsDisplayed()
        shot("s_none")
        tap("Registar picada")
        compose.onNodeWithText("Ainda não há um sensor ligado").assertDoesNotExist()
    }

    @Test fun `the profile says how the sensor really is`() {
        open(ProfileRoute, devices = listOf(sensor()), reading = reading(26))
        compose.onNodeWithText("Sensor sem ligação").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h1900dp-xxhdpi", application = android.app.Application::class)
class ProfileFullPageTest : ProfileShots() {
    @Test fun profile() { open(ProfileRoute); shot("pf_profile") }
    @Test fun profileDark() { open(ProfileRoute, theme = ThemeMode.Dark); shot("pf_profile_dark") }
    @Test fun personal() { open(PersonalDataRoute); shot("pf_personal") }
    @Test fun personalDark() { open(PersonalDataRoute, theme = ThemeMode.Dark); shot("pf_personal_dark") }
    @Test fun devices() { open(DevicesRoute); shot("pf_devices") }
    @Test fun devicesDark() { open(DevicesRoute, theme = ThemeMode.Dark); shot("pf_devices_dark") }
    @Test fun sensor() { open(SensorRoute); shot("pf_sensor") }
    @Test fun sensorDark() { open(SensorRoute, theme = ThemeMode.Dark); shot("pf_sensor_dark") }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w360dp-h3400dp-xhdpi", application = android.app.Application::class)
class ProfileLargeTextTest : ProfileShots() {
    @Test fun profile() { open(ProfileRoute, fontScale = 2f); shot("pl_profile") }
    @Test fun personal() { open(PersonalDataRoute, fontScale = 2f); shot("pl_personal") }
    @Test fun devices() { open(DevicesRoute, fontScale = 2f); shot("pl_devices") }
    @Test fun sensor() { open(SensorRoute, fontScale = 2f); shot("pl_sensor") }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w393dp-h1900dp-xxhdpi", application = android.app.Application::class)
class ProfileEnglishTest : ProfileShots() {
    private fun english(name: String, start: Any, role: Role = Role.Patient) {
        open(start, role)
        val texts = mutableListOf<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { texts += it.text }
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { texts += it }
            n.children.forEach(::walk)
        }
        compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::walk)
        val names = listOf("Metalúrgica do Vale", "Inês", "Português")
        assertEquals(emptyList<String>(), texts.filter { t -> Regex("[ãõçáéíóúâêôà]|\\b(de|da|para|com|não|uma|mais|dias|valores)\\b").containsMatchIn(names.fold(t) { a, n -> a.replace(n, "") }) })
        shot("pe_$name")
    }
    @Test fun profile() = english("profile", ProfileRoute)
    @Test fun personal() = english("personal", PersonalDataRoute)
    @Test fun devices() = english("devices", DevicesRoute)
    @Test fun sensor() = english("sensor", SensorRoute)
    @Test fun caregiver() = english("caregiver", SimpleProfileRoute, Role.Caregiver)
    @Test fun birth() = english("birth", PersonalFieldRoute("Birth"))
    @Test fun phone() = english("phone", PersonalFieldRoute("Phone"))
    @Test fun weight() = english("weight", PersonalFieldRoute("Weight"))
    @Test fun type() = english("type", PersonalFieldRoute("Diabetes"))
    @Test fun therapy() = english("therapy", PersonalFieldRoute("Therapy"))
    @Test fun gender() = english("gender", PersonalFieldRoute("Gender"))
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountIs0() = assertEquals(0, fetchSemanticsNodes().size)
private fun androidx.compose.ui.test.SemanticsNodeInteraction.performSemanticsClick() =
    fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke()
private fun androidx.compose.ui.test.SemanticsNodeInteraction.captureDialog(name: String) = captureRoboImage("build/outputs/roborazzi/$name.png")
