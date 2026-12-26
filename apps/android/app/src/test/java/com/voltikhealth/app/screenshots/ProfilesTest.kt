package com.voltikhealth.app.screenshots

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AccountRepository
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.ui.auth.ChooseProfileScreen
import com.voltikhealth.app.ui.auth.PickRoleScreen
import com.voltikhealth.app.ui.auth.SignInScreen
import com.voltikhealth.app.ui.kit.ToastHost
import com.voltikhealth.app.ui.kit.Toaster
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.root.ProfileRoute
import com.voltikhealth.app.ui.root.RecheckRoute
import com.voltikhealth.app.ui.root.RootActions
import com.voltikhealth.app.ui.root.SignupChoice
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The profiles of an account on screen (UC007): the first choice, changing, and what one has to do with the other. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h1100dp-xxhdpi", application = Application::class)
class ProfilesTest : PeopleShots() {
    private val phone: Application = ApplicationProvider.getApplicationContext()
    private val newcomer = User("u9", "Rita Sousa", "rita.sousa@example.com", null, emptySet())
    private val maria = JoinedPatient("p2", "Maria Sousa", InviteKind.Caregiver, CarePermission.AlertsAndValues)

    /** What the screens asked of the root. */
    private val root = object : RootActions by NoRoot {
        var opened: Any? = null
        override fun switchRole(role: Role, open: Any?, remember: Boolean) { sent += "switch $role${if (remember) "" else ", this time"}"; opened = open }
        override fun startPatientProfile() { sent += "patient profile" }
        override fun joined(who: JoinedPatient) { sent += "joined ${who.patientId}" }
        override fun refreshAccount() { sent += "refresh" }
    }

    // ---------- the first choice ----------

    private val wrong = Result.failure<JoinedPatient>(AppError.Rejected(404, "invite_not_found"))

    private fun choose(
        user: User = newcomer, start: SignupChoice? = null, lost: Boolean = false, fontScale: Float = 1f, theme: ThemeMode = ThemeMode.Light,
        code: suspend (String) -> Result<JoinedPatient> = { Result.success(maria) }, check: suspend () -> Result<Boolean> = { Result.success(false) },
    ) {
        set(theme, fontScale) { Choose(user, start, lost, code, check) }
        compose.waitForIdle()
    }

    @Composable
    private fun Choose(
        user: User = newcomer, start: SignupChoice? = null, lost: Boolean = false,
        code: suspend (String) -> Result<JoinedPatient>, check: suspend () -> Result<Boolean> = { Result.success(false) },
    ) = ToastHost(remember { Toaster() }, 32.dp) {
        ChooseProfileScreen(user, start, lost, { sent += "patient" }, { sent += "code $it"; code(it) }, { sent += "check"; check() }, { sent += "sign out" })
    }

    @Test fun `an account with nothing yet says what it is for`() {
        choose()
        shows("Olá, Rita", "Como vai usar a Voltik?")
        hides("Continuar", "Escrever à equipa Voltik")
        shot("profiles_choose")
        tap("Tenho diabetes")
        tap("Continuar")
        assertEquals(listOf("patient"), sent)
        tap("Terminar sessão")
        assertEquals("sign out", sent.last())
    }

    @Test fun `a caregiver types the code, and going on accepts the terms`() {
        val answers = ArrayDeque(listOf(wrong, Result.failure(AppError.Offline), Result.success(maria)))
        choose(code = { answers.removeFirst() })
        tap("Cuido de alguém")
        shows("Ao continuar, aceita os termos e a política de privacidade:", "Termos", "Política de privacidade")
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        type("Escreva o código que a pessoa lhe enviou", "k7mq2xrp")
        shot("profiles_choose_caregiver")
        tap("Continuar")
        waitFor("Este código não funciona.")
        shot("profiles_choose_wrong")
        tap("Continuar")
        waitFor("Sem internet.")
        tap("Continuar")
        waitFor("Já está a acompanhar Maria Sousa")
        assertEquals("only a code that is not found may have worked before", listOf("code K7MQ2XRP", "check", "code K7MQ2XRP", "code K7MQ2XRP"), sent)
    }

    @Test fun `a code typed in Criar conta is used by itself, once`() {
        choose(start = SignupChoice(Role.Caregiver, "K7MQ 2XRP"), code = { wrong })
        waitFor("Este código não funciona.")
        assertEquals(listOf("code K7MQ 2XRP", "check"), sent)
        // Trying again is for the person to do, also after a look at the other answers.
        tap("Tenho diabetes")
        tap("Cuido de alguém")
        assertEquals(2, sent.size)
        compose.onNodeWithText("Continuar").assertIsEnabled()
    }

    /** The API accepted it and the answer got lost: the next try says that there is no such code. */
    @Test fun `a code that had already worked is never called wrong`() {
        val checks = ArrayDeque(listOf(Result.failure(AppError.Offline), Result.success(true)))
        choose(start = SignupChoice(Role.Caregiver), code = { wrong }, check = { checks.removeFirst() })
        type("Escreva o código que a pessoa lhe enviou", "k7mq2xrp")
        tap("Continuar")
        waitFor("Sem internet.")
        hides("Este código não funciona.")
        tap("Continuar")
        compose.waitUntil(5_000) { sent.size == 4 }
        compose.waitForIdle()
        assertEquals("then the profile it brought opens", listOf("code K7MQ2XRP", "check", "code K7MQ2XRP", "check"), sent)
        hides("Este código não funciona.", "Sem internet.")
    }

    @Test fun `turning the phone while the code is on its way does not lose the answer`() {
        val answer = CompletableDeferred<Result<JoinedPatient>>()
        val tester = StateRestorationTester(compose)
        tester.setContent { VoltikTheme(ThemeMode.Light) { Choose(start = SignupChoice(Role.Caregiver, "K7MQ 2XRP"), code = { answer.await() }) } }
        compose.waitForIdle()
        tester.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        answer.complete(Result.success(maria))
        waitFor("Já está a acompanhar Maria Sousa")
        assertEquals("a code works once, so it is sent once", listOf("code K7MQ 2XRP"), sent)
        hides("Este código não funciona.")
    }

    @Test fun `what went wrong is not there when they come back to this page later`() {
        var here by mutableStateOf(true)
        set { if (here) Choose(start = SignupChoice(Role.Caregiver), code = { wrong }) }
        type("Escreva o código que a pessoa lhe enviou", "k7mq2xrp")
        tap("Continuar")
        waitFor("Este código não funciona.")
        here = false
        compose.waitForIdle()
        here = true
        compose.waitForIdle()
        shows("Escreva o código que a pessoa lhe enviou")
        hides("Este código não funciona.")
    }

    @Test fun `a health professional writes to the team, and asks whether it is active`() {
        choose()
        tap("Sou profissional de saúde")
        shows("O perfil de profissional é ativado pela equipa Voltik.", "voltik.startup@gmail.com", "Depois de a confirmarmos junto da Ordem")
        shot("profiles_choose_professional")
        tap("Escrever à equipa Voltik")
        val mail = shadowOf(phone).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, mail.action)
        assertEquals("mailto:voltik.startup@gmail.com", mail.dataString?.substringBefore('?'))
        val text = Uri.decode(mail.dataString)
        assertTrue(text, "Nome: Rita Sousa\nConta Voltik: rita.sousa@example.com\nNúmero da cédula profissional:\n" in text)
        tap("Verificar se já está ativo")
        waitFor("O perfil ainda não está ativo.")
        assertEquals(listOf("check"), sent)
    }

    @Test fun `without a mail app they still get the address`() {
        shadowOf(phone).checkActivities(true)
        choose(start = SignupChoice(Role.Professional), check = { Result.failure(AppError.Offline) })
        tap("Escrever à equipa Voltik")
        waitFor("Este telemóvel não tem uma app de e-mail. Escreva para voltik.startup@gmail.com.")
        tap("Verificar se já está ativo")
        waitFor("Verifique a ligação")
        shot("profiles_choose_professional_no_mail")
    }

    @Test fun `who no longer follows anyone is told so, and can join again`() {
        choose(lost = true)
        shows("De momento, não acompanha ninguém.", "Escreva o código que a pessoa lhe enviou")
        assertTrue(sent.isEmpty())
        shot("profiles_choose_lost")
    }

    @Test fun `who manages a company is sent to the web portal`() {
        choose(newcomer.copy(profileTypes = setOf(ProfileType.CompanyManager)))
        shows("A gestão de empresas e a administração fazem-se no portal web.")
        shot("profiles_choose_web")
    }

    @Test fun `several profiles, their own values first`() {
        set { PickRoleScreen("Manuel", listOf(Role.Patient, Role.Caregiver, Role.Professional)) { sent += it.name } }
        shows("Olá, Manuel", "O que quer abrir?", "Os meus doentes", "Da próxima vez, a app abre logo no perfil que escolher.")
        val y = listOf("Os meus valores", "As pessoas que acompanho").map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertTrue(y[0] < y[1])
        shot("profiles_pick")
        tap("As pessoas que acompanho")
        assertEquals(listOf("Caregiver"), sent)
    }

    // ---------- Criar conta ----------

    @Test fun `Criar conta says how a professional profile is activated, and promises nothing for soon`() {
        val choices = mutableListOf<SignupChoice?>()
        set { ToastHost(remember { Toaster() }, 32.dp) { SignInScreen(null, { Result.success(Unit) }, { Result.success(Unit) }, {}, { choices += it }) } }
        tap("Criar conta")
        tap("Sou profissional de saúde")
        shows("Crie a conta e escreva-nos com a sua cédula profissional")
        hides("chega em breve", "Código da empresa")
        tap("Cuido de alguém")
        type("Código de convite (opcional)", "k7mq 2xrp")
        tap("Continuar com Google")
        assertEquals(SignupChoice(Role.Caregiver, "K7MQ 2XRP"), choices.single())
    }

    // ---------- changing ----------

    @Test fun `with one profile there is nothing to change to`() {
        open(Role.Patient, ProfileRoute)
        hides("Mudar de perfil")
    }

    @Test fun `a patient who also cares for someone changes in Perfil`() {
        open(Role.Patient, ProfileRoute, also = setOf(Role.Caregiver), root = root)
        shows("Está em «Os meus valores»")
        hides("Acompanhar alguém")
        shot("profiles_switch_row")
        tap("Mudar de perfil")
        shotTop("profiles_switch")
        press("As pessoas que acompanho")
        assertEquals(listOf("switch Caregiver"), sent)
        assertNull(root.opened)
        compose.onAllNodesWithText("Os meus valores").assertCountEquals(0) // the sheet closed
    }

    @Test fun `a caregiver who also has diabetes changes too`() {
        open(Role.Caregiver, SimpleProfileRoute, also = setOf(Role.Patient), root = root)
        shows("Está em «As pessoas que acompanho»")
        hides("Também tenho diabetes")
        shot("profiles_switch_row_caregiver")
        tap("Mudar de perfil")
        press("As pessoas que acompanho")
        assertTrue("they are already there", sent.isEmpty())
        tap("Mudar de perfil")
        press("Os meus valores")
        assertEquals(listOf("switch Patient"), sent)
    }

    @Test fun `a caregiver can start seeing their own values`() {
        open(Role.Caregiver, SimpleProfileRoute, root = root)
        hides("Mudar de perfil")
        shot("profiles_caregiver")
        tap("Também tenho diabetes")
        assertEquals(listOf("patient profile"), sent)
    }

    private fun Repositories.joining(answer: Result<JoinedPatient>) =
        copy(account = object : AccountRepository by account { override suspend fun acceptInvite(code: String) = answer.also { sent += "code $code" } })

    @Test fun `a patient starts following someone from Perfil`() {
        open(Role.Patient, ProfileRoute, root = root) { it.joining(Result.success(maria)) }
        tap("Acompanhar alguém")
        type("Escreva o código que a pessoa lhe enviou", "K7MQ2XRP")
        press("Continuar")
        waitFor("Já está a acompanhar Maria Sousa")
        assertEquals(listOf("code K7MQ2XRP", "joined p2"), sent)
        shows("Acompanhar alguém", "Quem vê os meus dados") // back in Perfil, until the root opens the person
    }

    @Test fun `the code of who already had an account is used by itself, once`() {
        open(Role.Patient, JoinRoute("K7MQ 2XRP"), root = root) { it.joining(Result.failure(AppError.Rejected(422, "self_link"))) }
        waitFor("Este código é seu.")
        assertEquals(listOf("code K7MQ 2XRP"), sent)
    }

    @Test fun `a message goes on in the profile that opens`() {
        var role by mutableStateOf(Role.Patient)
        val toaster = Toaster()
        val patient = ready(Role.Patient, setOf(Role.Caregiver))
        set {
            val scope = rememberCoroutineScope()
            Box { key(role) { AppShell(patient.copy(role = role), root, FIXED_CLOCK, true, ThemeMode.Light, alerts = false, prefs = prefs, toaster = toaster, scope = scope) } }
        }
        toaster.show("Já está a acompanhar Maria Sousa")
        role = Role.Caregiver
        waitFor("Já está a acompanhar Maria Sousa")
        shows("Família")
        // It goes away as always, and an old one does not come back with the next change.
        compose.mainClock.advanceTimeBy(8_000)
        hides("Já está a acompanhar Maria Sousa")
        role = Role.Patient
        compose.waitForIdle()
        hides("Já está a acompanhar Maria Sousa")
    }

    // ---------- their own alert, in another profile ----------

    private val low = Alert("c", "critical_low", AlertSeverity.Critical, "Glicemia muito baixa", "A glicemia está em 48 mg/dL.", null, NOW, pending = true)

    private fun Repositories.alerting(alert: Alert = low) = copy(alerts = object : AlertRepository by alerts {
        override suspend fun pending() = Result.success(if ("seen ${alert.id}" in sent) emptyList() else listOf(alert))
        override suspend fun acknowledge(id: String): Result<Alert> { sent += "seen $id"; return Result.success(alert.copy(pending = false)) }
    })

    @Test fun `a caregiver with a very low glucose sees their own alert, and that it is theirs`() {
        open(Role.Caregiver, null, also = setOf(Role.Patient), root = root, alerts = true) { it.alerting() }
        shows("Ligar 112", "48", "Este alerta é sobre si")
        shot("profiles_own_low_as_caregiver")
        press("Já tratei, avisar daqui a 15 min")
        // What comes next is the patient's: it opens there, and next time the app opens as before.
        assertEquals(listOf("switch Patient, this time", "seen c"), sent.sorted().reversed())
        assertSame(RecheckRoute, root.opened)
        assertNotNull(prefs.recheckAt)
        hides("Ligar 112")
    }

    @Test fun `their own forecast, over their patients, opens their own plan`() {
        val forecast = low.copy(id = "p", type = "predicted_low", severity = AlertSeverity.Warning, title = "Risco de glicemia baixa")
        open(Role.Professional, null, also = setOf(Role.Patient), root = root, alerts = true) { it.alerting(forecast) }
        shows("Risco de glicemia baixa", "Este alerta é sobre si")
        shotTop("profiles_own_forecast_as_professional")
        press("O meu plano")
        assertEquals(PlanRoute(high = false), root.opened)
        assertEquals("a look at the plan does not say that it was seen", listOf("switch Patient, this time"), sent)
    }

    @Test fun `among their own values it is clear whose the alert is`() {
        open(Role.Patient, null, also = setOf(Role.Caregiver), alerts = true) { it.alerting() }
        shows("Ligar 112")
        hides("Este alerta é sobre si")
    }

    @Test fun `who has no diabetes gets no alert of their own`() {
        open(Role.Caregiver, null, alerts = true) { it.alerting() }
        hides("Ligar 112")
    }

    // ---------- the other language, the dark theme and big letters ----------

    @Test @Config(qualifiers = "en-rGB-w393dp-h1100dp-xxhdpi") fun `in English`() {
        choose(start = SignupChoice(Role.Professional))
        shows("How will you use Voltik?", "The Voltik team activates professional profiles.")
        shot("profiles_choose_english")
    }

    @Test fun `in the dark, with big letters`() {
        choose(start = SignupChoice(Role.Caregiver), fontScale = 2f, theme = ThemeMode.Dark)
        compose.onNodeWithText("Continuar").performScrollTo().assertExists()
        shot("profiles_choose_dark_font_200")
    }

    @Test @Config(qualifiers = "en-rGB-w393dp-h1100dp-xxhdpi") fun `changing, in English, in the dark and with big letters`() {
        open(Role.Caregiver, SimpleProfileRoute, also = setOf(Role.Patient), fontScale = 2f, theme = ThemeMode.Dark)
        compose.onNodeWithContentDescription("Voltar").assertDoesNotExist()
        shot("profiles_switch_row_dark_font_200")
        tap("Switch profile")
        shows("My readings", "The people I follow")
        shotTop("profiles_switch_dark_font_200")
    }
}
