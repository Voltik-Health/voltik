package com.voltikhealth.app.screenshots

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.LISBON
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AccountRepository
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.CaregiverRepository
import com.voltikhealth.app.data.repo.CircleRepository
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.ProfessionalRepository
import com.voltikhealth.app.data.repo.ReportRepository
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.FollowedAlert
import com.voltikhealth.app.domain.FollowedDay
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.LastValue
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.PlanSource
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.SavedContact
import com.voltikhealth.app.domain.Subscription
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.CaregiversRoute
import com.voltikhealth.app.ui.root.EmergencyRoute
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.RootActions
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.SubscriptionRoute
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The app signed in to the API: the example's people play the server, a test changes what it
 * answers, and what is chosen on the phone stays in [prefs].
 */
abstract class PeopleShots : ShotsBase() {
    protected val data = DemoData(FIXED_CLOCK)
    protected val demo = demoRepositories(data)
    /** What reached the server, in order. */
    protected val sent = mutableListOf<String>()
    protected var prefs by mutableStateOf(UserPrefs())

    /** The app as [role]. [also]: the other profiles of the account; with the patient's, their own values and alerts are there too. */
    protected fun open(
        role: Role, start: Any?, online: Boolean = true, fontScale: Float = 1f, theme: ThemeMode = ThemeMode.Light,
        also: Set<Role> = emptySet(), root: RootActions = NoRoot, alerts: Boolean = false, clock: Clock = FIXED_CLOCK, change: (Repositories) -> Repositories = { it },
    ) {
        val ready = ready(role, also, change)
        set(theme, fontScale) { AppShell(ready, root, clock, online, theme, start, alerts, prefs = prefs, onPrefs = { prefs = it(prefs) }) }
        compose.waitForIdle()
    }

    /** The same, on a phone that the test can [turn]. */
    protected fun openToTurn(role: Role, start: Any?, root: RootActions = NoRoot, change: (Repositories) -> Repositories = { it }): StateRestorationTester {
        val ready = ready(role, change = change)
        val phone = StateRestorationTester(compose)
        phone.setContent {
            VoltikTheme(ThemeMode.Light) { Surface(Modifier.fillMaxSize()) { AppShell(ready, root, FIXED_CLOCK, true, ThemeMode.Light, start, false, prefs = prefs, onPrefs = { prefs = it(prefs) }) } }
        }
        compose.waitForIdle()
        return phone
    }

    /** Android builds the screen again, as when the phone turns: only what was saved comes back. */
    protected fun StateRestorationTester.turn() { emulateSavedInstanceStateRestore(); compose.waitForIdle() }

    protected fun ready(role: Role, also: Set<Role> = emptySet(), change: (Repositories) -> Repositories = { it }): RootState.Ready {
        val roles = also + role
        val types = roles.map { when (it) { Role.Patient -> ProfileType.Patient; Role.Caregiver -> ProfileType.Caregiver; Role.Professional -> ProfileType.HealthProfessional } }
        return RootState.Ready(data.user.copy(profileTypes = types.toSet()), data.patient.takeIf { Role.Patient in roles }, role, SessionMode.Api, change(demo))
    }

    protected fun tap(text: String) = compose.onAllNodesWithText(text).onFirst().performScrollTo().performClick().also { compose.waitForIdle() }
    /** A button in the bar at the bottom, in a sheet or in a dialog: always on screen. */
    protected fun press(text: String) = compose.onAllNodesWithText(text).onLast().performClick().also { compose.waitForIdle() }
    protected fun type(label: String, text: String) = compose.onNodeWithContentDescription(label).performTextReplacement(text).also { compose.waitForIdle() }
    protected fun shows(vararg texts: String) = texts.forEach { compose.onAllNodesWithText(it, substring = true).onFirst().assertExists() }
    protected fun hides(vararg texts: String) = texts.forEach { compose.onAllNodesWithText(it, substring = true).assertCountEquals(0) }
    protected fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** The page stays open for so long, and asks again when it is time to. */
    protected fun later(seconds: Long) { compose.mainClock.advanceTimeBy(seconds * 1000); compose.waitForIdle() }
    /** Also with a sheet or a dialog on top, which are windows of their own. */
    protected fun shotTop(name: String) {
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    protected fun Repositories.circle(change: (CircleRepository) -> CircleRepository) = copy(circle = change(circle))
    protected fun Repositories.caregiver(change: (CaregiverRepository) -> CaregiverRepository) = copy(caregiver = change(caregiver))
}

/** Who sees the patient's data, who is told of an alert nobody answers, and the plan. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h1400dp-xxhdpi", application = android.app.Application::class)
class CareTeamTest : PeopleShots() {
    // ---------- who sees my data ----------

    @Test fun `an invitation is made only when asked for, and can be cancelled`() {
        open(Role.Patient, CaregiversRoute)
        press("Convidar alguém")
        tap("Filho/a")
        tap("Só alertas")
        assertTrue("choosing makes no code", data.invites().isEmpty())
        shot("people_invite")
        press("Criar código")
        val code = data.invites().single().code
        waitFor("quer partilhar a glicemia consigo")
        shows("Só funciona uma vez, até", "escolha «Cuido de alguém» e escreva o código ${code.take(4)}")
        shot("people_invite_made")
        compose.onNodeWithContentDescription("Voltar").performClick()
        waitFor("Convites por usar")
        shows("Filho/a, Só alertas", "Válido até")
        shot("people_team")
        tap("Cancelar")
        shows("Cancelar este convite?", "deixa de funcionar. Para convidar outra vez, precisa de um novo.")
        shotTop("people_invite_cancel")
        press("Agora não")
        assertEquals("a touch by mistake cancels nothing", 1, data.invites().size)
        tap("Cancelar")
        press("Sim, cancelar o convite")
        waitFor("Convite cancelado. O código já não funciona.")
        hides("Convites por usar")
        assertTrue(data.invites().isEmpty())
    }

    @Test fun `a health professional has no level to choose`() {
        open(Role.Patient, CaregiversRoute) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun invite(kind: InviteKind, permission: CarePermission?, relation: String) = c.invite(kind, permission, relation).also { sent += "$kind $permission '$relation'" }
            } }
        }
        press("Convidar alguém")
        tap("Profissional de saúde") // the section of the page behind is gone by now
        hides("O que pode ver?", "Filho/a")
        shows("Vê os valores, os alertas, o diário e os relatórios.")
        press("Criar código")
        waitFor("toque em «Juntar doente com código»")
        assertEquals(listOf("Professional null ''"), sent)
    }

    @Test fun `a code used a moment ago cannot be cancelled any more`() {
        data.invite(InviteKind.Caregiver, CarePermission.Full, "Filho/a")
        open(Role.Patient, CaregiversRoute) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun cancelInvite(id: String): Result<Unit> = Result.failure(AppError.Rejected(409, "invalid_state"))
            } }
        }
        tap("Cancelar")
        press("Sim, cancelar o convite")
        waitFor("Este código já foi usado.")
    }

    private val notingRevokes: (Repositories) -> Repositories = { r ->
        r.circle { c -> object : CircleRepository by c {
            override suspend fun revokeCaregiver(caregiverId: String, reason: String?) = c.revokeCaregiver(caregiverId, reason).also { sent += "$caregiverId '$reason'" }
        } }
    }

    @Test fun `a second tap in the same place does not take the access away`() {
        open(Role.Patient, CaregiversRoute, change = notingRevokes)
        tap("Mudar")
        val sheet = compose.onAllNodes(isRoot()).fetchSemanticsNodes().size - 1
        val button = compose.onAllNodesWithText("Tirar o acesso").onLast().fetchSemanticsNode().boundsInRoot.center
        fun touch() { compose.onAllNodes(isRoot())[sheet].performTouchInput { click(button) }; compose.waitForIdle() }
        touch()
        shows("Tirar o acesso a Inês Sousa?")
        touch()
        assertTrue("$sent", sent.isEmpty())
        shows("Tirar o acesso a Inês Sousa?")
    }

    @Test fun `taking the access away asks first, and the reason is optional`() {
        open(Role.Patient, CaregiversRoute, change = notingRevokes)
        tap("Mudar")
        press("Tirar o acesso")
        assertTrue(sent.isEmpty())
        shows("Tirar o acesso a Inês Sousa?", "Deixa de ver os seus dados e de receber os seus alertas.", "Motivo (opcional)", "A pessoa não vê o que escrever aqui.")
        type("Motivo (opcional)", "Mudou de casa")
        shotTop("people_revoke")
        press("Sim, tirar o acesso")
        waitFor("Inês Sousa já não vê os seus dados")
        assertEquals(listOf("l1 'Mudou de casa'"), sent)
        compose.onAllNodesWithText("Mudar").assertCountEquals(1)
    }

    @Test fun `ending the follow-up with a doctor asks first`() {
        open(Role.Patient, CaregiversRoute)
        tap("Terminar acompanhamento")
        shows("Terminar o acompanhamento com Dra. Ana Ribeiro?", "as consultas marcadas ficam canceladas")
        shotTop("people_end_follow_up")
        press("Sim, terminar")
        waitFor("Dra. Ana Ribeiro já não vê os seus dados")
        hides("Profissionais de saúde")
    }

    // ---------- emergency contacts ----------

    @Test fun `without internet the contacts can still be called, but not changed`() {
        prefs = UserPrefs(contacts = listOf(SavedContact("Inês Sousa", "Filho/a", "+351912345678", id = "c1")))
        open(Role.Patient, EmergencyRoute, online = false) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun emergencyContacts(): Result<List<EmergencyContact>> = Result.failure(AppError.Offline)
            } }
        }
        shows("Inês Sousa", "912 345 678", "Pode ligar, mas não a pode mudar agora.")
        compose.onNodeWithContentDescription("Ligar a Inês").assertExists()
        hides("Mudar", "Tirar", "Juntar contacto")
        shot("people_contacts_offline")
    }

    @Test fun `contacts of this phone go to the account only after saying that each one gets a text`() {
        prefs = UserPrefs(contacts = listOf(SavedContact("Rita", "Vizinho/a", "910 000 000"), SavedContact("Zé", "Outra pessoa", "912 34")))
        open(Role.Patient, EmergencyRoute) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun addContact(contact: EmergencyContact) = c.addContact(contact).also { sent += "${contact.name} ${contact.phone}" }
            } }
        }
        shows("Só neste telemóvel", "A Voltik ainda não avisa estas pessoas.")
        shot("people_contacts_local")
        tap("Guardar na conta")
        assertTrue(sent.isEmpty())
        shows("Cada pessoa recebe uma mensagem a dizer que é seu contacto de emergência.")
        shotTop("people_contacts_local_ask")
        press("Guardar na conta")
        waitFor("O número de Zé não está completo.")
        assertEquals("only the number that is right, in the form the API takes", listOf("Rita +351910000000"), sent)
        assertEquals("the account has Rita now, and only Zé is left on the phone", listOf("Zé"), prefs.contacts.filter { it.id == null }.map { it.name })
        assertEquals(listOf("Inês Sousa", "Pedro Sousa", "Rita"), prefs.contacts.filter { it.id != null }.map { it.name })
    }

    @Test fun `a new contact says when it gets a text, and a wrong or repeated number explains itself`() {
        var repeated = true
        open(Role.Patient, EmergencyRoute) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun addContact(contact: EmergencyContact): Result<EmergencyContact> {
                    sent += "${contact.name} ${contact.relation} ${contact.phone} ${contact.sms}"
                    return if (repeated) Result.failure(AppError.Rejected(409, "contact_exists")) else c.addContact(contact)
                }
            } }
        }
        tap("Juntar contacto")
        shows("Ao guardar, esta pessoa recebe uma mensagem")
        type("Nome", "Rita")
        type("Telefone", "912 345 67")
        press("Guardar contacto")
        shows("Faltam números.")
        assertTrue(sent.isEmpty())
        type("Telefone", "912 345 678")
        press("Guardar contacto")
        waitFor("Já tem um contacto com este número.")
        shotTop("people_contact_new")
        repeated = false
        type("Telefone", "910 000 000")
        press("Vizinho/a")
        compose.onNodeWithContentDescription("Avisar por mensagem (SMS)").performClick()
        hides("Ao guardar, esta pessoa recebe uma mensagem")
        press("Guardar contacto")
        waitFor("Só para ligar, sem mensagens")
        assertEquals("Rita Vizinho/a +351910000000 false", sent.last())
    }

    @Test fun `changing a contact keeps their own words and writes to them only when it has to`() {
        open(Role.Patient, EmergencyRoute) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun updateContact(before: EmergencyContact, after: EmergencyContact) = c.updateContact(before, after).also { sent += "${after.id} ${after.name} ${after.relation} ${after.phone}" }
            } }
        }
        tap("Mudar")
        hides("Ao guardar, esta pessoa recebe uma mensagem") // the number is the same
        type("Nome", "Inês S.")
        press("Guardar contacto")
        waitFor("Alterações guardadas")
        assertEquals(listOf("c1 Inês S. Filha +351912345678"), sent)
    }

    @Test fun `turning the phone keeps the contact that was being changed, and never mixes two`() {
        val phone = openToTurn(Role.Patient, EmergencyRoute) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun updateContact(before: EmergencyContact, after: EmergencyContact) = c.updateContact(before, after).also { sent += "${before.name} -> ${after.id} ${after.name} ${after.phone}" }
            } }
        }
        compose.onAllNodesWithText("Mudar")[0].performClick()
        type("Nome", "Inês S.")
        phone.turn()
        waitFor("Guardar contacto")
        compose.onNodeWithContentDescription("Nome").assertTextContains("Inês S.")
        compose.onNodeWithContentDescription("Telefone").assertTextContains("912 345 678")
        press("Guardar contacto")
        waitFor("Alterações guardadas")
        assertEquals(listOf("Inês Sousa -> c1 Inês S. +351912345678"), sent)

        compose.onAllNodesWithText("Mudar")[1].performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Nome").assertTextContains("Pedro Sousa")
        phone.turn()
        compose.onNodeWithContentDescription("Nome").assertTextContains("Pedro Sousa")
    }

    @Test fun `removing a contact asks first`() {
        open(Role.Patient, EmergencyRoute)
        tap("Tirar")
        shows("Tirar Inês Sousa dos contactos?")
        press("Sim, tirar")
        waitFor("Inês Sousa removido dos contactos")
        compose.onAllNodesWithText("Inês Sousa").assertCountEquals(0)
    }

    // ---------- plan ----------

    private fun free(answer: (String) -> Result<Subscription>): (Repositories) -> Repositories = { r ->
        var plan = Subscription("Plano gratuito", null, true, PlanSource.Free)
        r.circle { c -> object : CircleRepository by c {
            override suspend fun subscription() = Result.success(plan)
            override suspend fun redeemCompanyCode(code: String): Result<Subscription> { sent += code; return answer(code).onSuccess { plan = it } }
        } }
    }

    @Test fun `a company code explains why it does not work, and then does`() {
        val answers = ArrayDeque(listOf(AppError.Rejected(404, "code_not_found"), AppError.Rejected(409, "code_unavailable"), AppError.Rejected(429, "rate_limited"), null))
        open(Role.Patient, SubscriptionRoute(), change = free { answers.removeFirst()?.let { Result.failure(it) } ?: Result.success(Subscription("Plano da empresa", "Metalúrgica do Vale", true, PlanSource.Company, LocalDate.of(2027, 6, 30))) })
        shows("Plano gratuito", "Tem um código da empresa?")
        shot("people_plan_free")
        listOf("Este código não existe.", "Este código já não está disponível.", "Tentou demasiados códigos.").forEach { why ->
            type("Código da empresa", "mvale-7q4k")
            tap("Usar código")
            waitFor(why)
        }
        shot("people_plan_code_wrong")
        tap("Usar código")
        waitFor("Oferecido por Metalúrgica do Vale")
        shows("Até 30 de junho de 2027")
        hides("Tem um código da empresa?")
        assertEquals(List(4) { "MVALE-7Q4K" }, sent)
    }

    @Test fun `the company code typed at sign-up is used once, by itself`() {
        open(Role.Patient, SubscriptionRoute("MVALE-7Q4K"), change = free { Result.failure(AppError.Rejected(404, "code_not_found")) })
        waitFor("Este código não existe.")
        assertEquals(listOf("MVALE-7Q4K"), sent)
    }

    @Test fun `a company licence that no longer counts says so`() {
        open(Role.Patient, SubscriptionRoute()) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun subscription() = Result.success(Subscription("Plano gratuito", "Metalúrgica do Vale", true, PlanSource.Free, LocalDate.of(2026, 10, 31)))
            } }
        }
        shows("Plano gratuito", "A licença de Metalúrgica do Vale não está ativa agora.")
        hides("Oferecido por", "Até 31", "Tem um código da empresa?")
    }

    @Test fun `a company licence beside a plan of their own is not said to be off`() {
        open(Role.Patient, SubscriptionRoute()) { r ->
            r.circle { c -> object : CircleRepository by c {
                override suspend fun subscription() = Result.success(Subscription("Premium Familiar", "Metalúrgica do Vale", true, PlanSource.Subscription, sponsorActive = true))
            } }
        }
        shows("Premium Familiar", "A licença de Metalúrgica do Vale também está ativa.")
        hides("não está ativa", "Tem um código da empresa?")
        shot("people_plan_two")
    }
}

/** Following someone, as the API gives it: no phone number, no messages, and only what each level lets see. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class FollowingTest : PeopleShots() {
    private fun value(mgDl: Int, minutesAgo: Long, band: GlucoseStatus = GlucoseStatus.InRange) = LastValue(mgDl, NOW.minusSeconds(minutesAgo * 60), Trend.Stable, band)
    private fun person(id: String, name: String, permission: CarePermission = CarePermission.Full, latest: LastValue? = value(118, 3), pending: Int = 0, critical: Int = 0) =
        FollowedPerson(id, "k-$id", name, "$name Sousa", permission, latest, pending = pending, pendingCritical = critical)
    private fun alert(id: String, hoursAgo: Long, type: String = "critical_low", pending: Boolean = true) =
        Alert(id, type, AlertSeverity.Critical, "Glicemia muito baixa", "Valor de 52 mg/dL.", "Tome 15 g de açúcar e meça outra vez.", NOW.minus(Duration.ofHours(hoursAgo)), pending)

    /** The last 24 hours of Ana, who shares everything; the values are the example's. */
    private fun day(alerts: List<Alert> = emptyList(), forecast: Prediction? = null) = data.followedDay("manuel")!!.copy(name = "Ana Sousa", alerts = alerts, prediction = forecast)
    private fun asked(what: String) = sent.count { it == what }

    /** The people, the page of each one and their alerts, as a test wants them. */
    private inner class Family(var people: List<FollowedPerson>, var days: Map<String, Result<FollowedDay>> = emptyMap(), var alerts: List<FollowedAlert> = emptyList()) {
        /** Why nothing is answered, and why only the alerts still to see are not. */
        var down: AppError? = null
        var pendingDown: AppError? = null
        private fun <T> answer(what: String, error: AppError? = down, value: () -> Result<T>): Result<T> { sent += what; return if (error != null) Result.failure(error) else value() }

        val change: (Repositories) -> Repositories = { r ->
            r.caregiver { c -> object : CaregiverRepository by c {
                override suspend fun followed() = answer("followed") { Result.success(people) }
                override suspend fun day(personId: String) = answer("day $personId") { days[personId] ?: Result.failure(AppError.NoAccess) }
                override suspend fun alerts() = answer("alerts") { Result.success(alerts) }
                override suspend fun pendingOf(personId: String) = answer("pending $personId", down ?: pendingDown) { Result.success(alerts.filter { it.personId == personId && it.alert.pending }.map { it.alert }) }
                override suspend fun leave(person: FollowedPerson): Result<Unit> { sent += "leave ${person.linkId}"; people = people - person; return Result.success(Unit) }
            } }.let { all -> all.copy(alerts = object : AlertRepository by all.alerts {
                override suspend fun acknowledge(id: String): Result<Alert> {
                    sent += "seen $id"
                    val a = alerts.first { it.alert.id == id }.alert.copy(pending = false)
                    alerts = alerts.map { if (it.alert.id == id) it.copy(alert = a) else it }
                    people = people.map { p -> if (alerts.any { it.personId == p.id && it.alert.id == id }) p.copy(pending = p.pending - 1, pendingCritical = p.pendingCritical - 1) else p }
                    return Result.success(a)
                }
            }) }
        }
    }

    @Test fun `the list says who needs a look and never shows what is not shared`() {
        open(Role.Caregiver, null, change = Family(listOf(
            person("a", "Ana"), person("b", "Bento", CarePermission.AlertsOnly, latest = null, pending = 2, critical = 1), person("c", "Carla", latest = value(98, 70)),
        )).change)
        shows("Precisa de atenção: Bento.", "2 alertas por ver", "Só recebe alertas", "118", "Medido há 3 min", "Dentro do intervalo")
        hides("Ligar", "Mensagem", "Mensagens")
        shot("people_family")
    }

    @Test fun `without recent values it never says that all is well`() {
        open(Role.Caregiver, null, change = Family(listOf(person("a", "Ana", latest = value(118, 40)))).change)
        shows("Sem valores recentes: Ana.")
        hides("Está tudo bem", "Dentro do intervalo")
    }

    @Test fun `an old alert nobody confirmed is on the page, and confirming says what it stops`() {
        val family = Family(listOf(person("a", "Ana", pending = 1, critical = 1)), mapOf("a" to Result.success(day())), listOf(FollowedAlert("a", "Ana Sousa", alert("x1", 30)), FollowedAlert("b", "Bento Sousa", alert("x2", 1))))
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Glicemia muito baixa")
        shows("Há 1 dia", "Para Ana: Tome 15 g de açúcar", "a Voltik deixa de avisar as outras pessoas", "Não houve alertas nas últimas 24 horas.")
        compose.onAllNodesWithText("Já vi").assertCountEquals(1)
        shot("people_person_alert")
        tap("Já vi")
        waitFor("Alerta visto.")
        assertTrue("seen x1" in sent)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Já vi").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun `who follows someone with a Dexcom account knows that no alert comes from the sensor`() {
        val family = Family(listOf(person("a", "Ana").copy(fromDexcom = true)), mapOf("a" to Result.success(day())))
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Os valores de Ana vêm da Dexcom, cerca de 3 horas depois. A Voltik não avisa dos valores baixos ou altos do sensor, só das picadas. Combinem quem recebe os alarmes da app da Dexcom.")
        shot("people_person_dexcom")
    }

    @Test fun `the page of one person leaves the data of the others alone`() {
        val family = Family(listOf(person("a", "Ana", pending = 1, critical = 1), person("b", "Bento")), mapOf("a" to Result.success(day(listOf(alert("x1", 2))))))
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Glicemia muito baixa")
        val people = asked("followed")
        repeat(3) { later(61) }
        assertTrue("$sent", asked("day a") >= 4 && asked("pending a") >= 4)
        assertEquals("the list has everyone: once is enough for the name", people, asked("followed"))
        assertEquals(0, asked("alerts"))
    }

    @Test fun `an alert from longer ago than the lists go still has to be confirmed, and is asked for until it comes`() {
        val family = Family(listOf(person("a", "Ana", pending = 1, critical = 1)), mapOf("a" to Result.success(day())), listOf(FollowedAlert("a", "Ana Sousa", alert("x1", 24 * 40))))
        family.pendingDown = AppError.Server
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Não foi possível mostrar os alertas mais antigos por ver.")
        shows("Últimas 3 horas") // the rest of the page is there
        shot("people_person_older_failed")
        val tries = asked("pending a")
        tap("Tentar novamente")
        assertEquals(tries + 1, asked("pending a"))
        shows("Não foi possível mostrar os alertas mais antigos por ver.")

        family.pendingDown = null
        later(61)
        waitFor("Há 40 dias")
        hides("Não foi possível mostrar os alertas mais antigos por ver.")
        tap("Já vi")
        assertTrue("seen x1" in sent)
    }

    @Test fun `what is dangerous interrupts the screen reader, and a warning waits for its turn`() {
        val family = Family(listOf(person("a", "Ana", pending = 2, critical = 1)), mapOf("a" to Result.success(day(listOf(alert("x1", 1), alert("x2", 2, type = "critical_high").copy(severity = AlertSeverity.Warning, title = "Glicemia alta"))))))
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Glicemia muito baixa")
        fun card(text: String, how: LiveRegionMode) =
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, how) and hasAnyDescendant(hasText(text)), useUnmergedTree = true).assertCountEquals(1)
        card("Glicemia muito baixa", LiveRegionMode.Assertive)
        card("Glicemia alta", LiveRegionMode.Polite)
    }

    @Test fun `a calm forecast is one line under the last hours`() {
        val calm = Prediction(121, 30, listOf(114, 118, 121), ciLowMgDl = 104, ciHighMgDl = 138, basedOnAt = NOW.minusSeconds(60), createdAt = NOW)
        open(Role.Caregiver, FollowedPersonRoute("a"), change = Family(listOf(person("a", "Ana")), mapOf("a" to Result.success(day(forecast = calm)))).change)
        waitFor("Previsão experimental: 121 às 14:34. Não a use para decidir doses.")
        hides("Cerca de", "pode baixar", "pode subir")
        shot("people_person_calm")
        tap("24 horas") // which go up to now
        hides("Previsão experimental")
    }

    @Test fun `who sees only alerts gets no gauge, no chart and no diary`() {
        val day = FollowedDay("Bento Sousa", CarePermission.AlertsOnly, alerts = listOf(alert("x1", 5, pending = false).copy(message = "O valor está muito baixo.")))
        open(Role.Caregiver, FollowedPersonRoute("b"), change = Family(listOf(person("b", "Bento", CarePermission.AlertsOnly, latest = null)), mapOf("b" to Result.success(day))).change)
        waitFor("Alertas recentes")
        shows("Só recebe alertas desta pessoa.", "Escolher alertas", "Deixar de acompanhar")
        hides("mg/dL", "Últimas 3 horas", "Esta noite", "Registos das últimas 24 horas", "Relatórios da Iris", "Última leitura")
        shot("people_person_alerts_only")
    }

    @Test fun `when the access ends the data goes away at the next refresh, and nothing brings it back`() {
        val family = Family(listOf(person("a", "Ana")), mapOf("a" to Result.success(day())))
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Últimas 3 horas")
        shows("Vê tudo")
        family.days = emptyMap()
        family.people = emptyList()
        later(61)
        waitFor("Não é possível ver estes dados")
        hides("Últimas 3 horas", "Tentar novamente", "112", "Vê tudo")
        shot("people_person_no_access")
        // The data they no longer share is not there either when the next request fails.
        listOf(AppError.Offline, AppError.Server).forEach { error ->
            family.down = error
            later(61)
            hides("Últimas 3 horas", "112", "Vê tudo", "Registos das últimas 24 horas")
        }
    }

    @Test fun `without internet the last values stay, with their age`() {
        val family = Family(listOf(person("a", "Ana")), mapOf("a" to Result.success(day())))
        open(Role.Caregiver, FollowedPersonRoute("a"), online = false, change = family.change)
        waitFor("Últimas 3 horas")
        family.days = mapOf("a" to Result.failure(AppError.Server))
        later(61)
        shows("Últimas 3 horas", "Sem internet. Os valores podem estar desatualizados. Não foi possível atualizar desde as 14:05.", "Última leitura")
        shot("people_person_offline")
    }

    @Test fun `with the server down nothing says that there are no alerts`() {
        val family = Family(listOf(person("b", "Bento", CarePermission.AlertsOnly, latest = null)), mapOf("b" to Result.success(FollowedDay("Bento Sousa", CarePermission.AlertsOnly))))
        open(Role.Caregiver, null, change = family.change)
        waitFor("Sem alertas por ver.")
        family.down = AppError.Server
        later(301)
        shows("Não foi possível atualizar desde as 14:05.", "Bento", "Só recebe alertas")
        hides("Sem alertas por ver")
        shot("people_family_server_down")
        family.down = null
        later(301)
        shows("Sem alertas por ver.")
        hides("Não foi possível atualizar")

        tap("Bento")
        waitFor("Não houve alertas nas últimas 24 horas.")
        family.down = AppError.Server
        later(61)
        shows("Não foi possível atualizar desde as 14:05.", "Sem alertas até à última atualização.")
        hides("Não houve alertas")
    }

    @Test fun `with the server down the page of alerts does not say that there were none`() {
        val family = Family(listOf(person("a", "Ana")))
        open(Role.Caregiver, CaregiverAlertsRoute, change = family.change)
        waitFor("Não houve alertas nos últimos dias.")
        family.down = AppError.Server
        later(301)
        shows("Não foi possível atualizar desde as 14:05.", "Sem alertas até à última atualização.")
        hides("Não houve alertas")
    }

    /** The screen is drawn before the answer comes: in that moment what it says would be of an hour ago. */
    @Test fun `a phone that slept does not say that there are no alerts until it has an answer`() {
        val clock = MovingClock()
        open(Role.Caregiver, null, clock = clock, change = Family(listOf(person("b", "Bento", CarePermission.AlertsOnly, latest = null))).change)
        waitFor("Sem alertas por ver.")
        val answers = asked("followed")
        clock.now = NOW.plus(Duration.ofHours(1))
        later(31)
        assertEquals("it did not ask again yet", answers, asked("followed"))
        hides("Sem alertas por ver")
        shows("Bento")
        later(301)
        shows("Sem alertas por ver.")
    }

    private class MovingClock(var now: Instant = NOW) : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = LISBON
        override fun withZone(zone: ZoneId) = this
    }

    @Test fun `to stop following asks first`() {
        val family = Family(listOf(person("a", "Ana"), person("b", "Bento")), mapOf("a" to Result.success(day())))
        open(Role.Caregiver, FollowedPersonRoute("a"), change = family.change)
        waitFor("Deixar de acompanhar")
        tap("Deixar de acompanhar")
        shows("Deixar de acompanhar Ana?", "Para voltar, precisa de um novo convite.")
        assertTrue(sent.none { it.startsWith("leave") })
        shotTop("people_leave")
        press("Sim, deixar de acompanhar")
        waitFor("Já não acompanha Ana")
        assertTrue("leave k-a" in sent)
        compose.onAllNodesWithText("Ana").assertCountEquals(0)
    }

    @Test fun `the alerts are apart for each person, with the ones to see first`() {
        val seen = alert("x0", 1, pending = false); val old = alert("x1", 50)
        open(Role.Caregiver, CaregiverAlertsRoute, change = Family(
            listOf(person("a", "Ana"), person("b", "Bento", pending = 1, critical = 1)), alerts = listOf(FollowedAlert("a", "Ana Sousa", seen), FollowedAlert("b", "Bento Sousa", old)),
        ).change)
        waitFor("Por ver")
        val y = listOf("Bento", "Ana").map { compose.onAllNodesWithText(it).onFirst().fetchSemanticsNode().positionInRoot.y }
        assertTrue("Bento has one to see", y[0] < y[1])
        shot("people_family_alerts")
    }

    // ---------- the code ----------

    private val maria = JoinedPatient("p2", "Maria Sousa", InviteKind.Caregiver, CarePermission.AlertsAndValues)
    private val wrong = Result.failure<JoinedPatient>(AppError.Rejected(404, "invite_not_found"))

    /** What the page asks of the root: whether the account has a profile that is not on this phone ([newProfile]), and to open who is followed from now on. */
    private inner class Root(var newProfile: Result<Boolean> = Result.success(false)) : RootActions by NoRoot {
        override suspend fun openNewProfile() = newProfile.also { sent += "new profile?" }
        override fun joined(who: JoinedPatient) { sent += "joined ${who.patientId}" }
    }

    private fun accepting(answer: suspend (String) -> Result<JoinedPatient>): (Repositories) -> Repositories = { r ->
        r.copy(account = object : AccountRepository by r.account { override suspend fun acceptInvite(code: String): Result<JoinedPatient> { sent += code; return answer(code) } })
    }

    private fun join(role: Role, root: RootActions = NoRoot, answer: suspend (String) -> Result<JoinedPatient>) = open(role, JoinRoute(), root = root, change = accepting(answer))

    @Test fun `a code says why it does not work`() {
        val answers = ArrayDeque(listOf(AppError.Rejected(404, "invite_not_found"), AppError.Rejected(422, "self_link"), AppError.Rejected(429, "rate_limited"), AppError.Offline))
        join(Role.Caregiver) { Result.failure(answers.removeFirst()) }
        type("Escreva o código que a pessoa lhe enviou", "k7mq 2xr")
        press("Continuar")
        assertTrue("one letter is missing", sent.isEmpty())
        type("Escreva o código que a pessoa lhe enviou", "k7mq 2xrp")
        listOf("Este código não funciona.", "Este código é seu.", "Tentou demasiados códigos.", "Sem internet.").forEach { press("Continuar"); waitFor(it) }
        assertEquals(List(4) { "K7MQ 2XRP" }, sent)
        shot("people_join_wrong")
    }

    /** The API accepted the code and the answer got lost: to the next try it says that there is no such code. */
    @Test fun `a code whose answer got lost is not called wrong`() {
        val answers = ArrayDeque(listOf(Result.failure(AppError.Offline), wrong, wrong))
        join(Role.Caregiver, Root()) { answers.removeFirst() }
        type("Escreva o código que a pessoa lhe enviou", "k7mq 2xrp")
        press("Continuar")
        waitFor("Sem internet.")
        press("Continuar")
        waitFor("Este código já foi usado. Veja se a pessoa já está na sua lista.")
        hides("Este código não funciona.")
        shot("people_join_used")
        // Another one, that never went before, is just wrong.
        type("Escreva o código que a pessoa lhe enviou", "aaaa bbbb")
        hides("Este código já foi usado.")
        press("Continuar")
        waitFor("Este código não funciona.")
        assertEquals(listOf("K7MQ 2XRP", "K7MQ 2XRP", "new profile?", "AAAA BBBB", "new profile?"), sent)
    }

    @Test fun `before calling a code wrong the account is asked whether it brought a profile`() {
        val root = Root(newProfile = Result.failure(AppError.Offline))
        join(Role.Patient, root) { wrong }
        type("Escreva o código que a pessoa lhe enviou", "k7mq 2xrp")
        press("Continuar")
        waitFor("Sem internet.")
        hides("Este código não funciona.")
        root.newProfile = Result.success(true) // the root opens it
        press("Continuar")
        compose.waitUntil(5_000) { sent.size == 4 }
        compose.waitForIdle()
        hides("Este código não funciona.", "Este código já foi usado.", "Sem internet.")
    }

    @Test fun `turning the phone while a code is on its way does not lose who it brought`() {
        val answer = CompletableDeferred<Result<JoinedPatient>>()
        val phone = openToTurn(Role.Caregiver, JoinRoute(), Root(), accepting { answer.await() })
        type("Escreva o código que a pessoa lhe enviou", "k7mq 2xrp")
        press("Continuar")
        phone.turn()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitForIdle()
        shows("Escreva o código que a pessoa lhe enviou") // leaving now would leave in doubt whether it worked
        assertEquals(listOf("K7MQ 2XRP"), sent)
        answer.complete(Result.success(maria))
        waitFor("Já está a acompanhar Maria Sousa")
        assertEquals("a code works once, so it is sent once", listOf("K7MQ 2XRP", "joined p2"), sent)
        hides("Escreva o código que a pessoa lhe enviou", "Este código não funciona.")
    }

    @Test fun `a health professional joins a patient the same way`() {
        join(Role.Professional) { Result.success(JoinedPatient("p9", "Ana Sousa", InviteKind.Professional, null)) }
        shows("Juntar doente com código", "escolhe «Profissional de saúde»")
        type("Escreva o código que a pessoa lhe enviou", "K7MQ2XRP")
        press("Continuar")
        waitFor("Já está a acompanhar Ana Sousa")
    }

    // ---------- large letters: nothing is cut in two to keep what is at its right ----------

    private fun at(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()

    @Test fun `the value is beside the name, and the buttons beside each other`() {
        open(Role.Caregiver, null)
        assertTrue(at("112").top < at("Medido há 1 min").top)
        assertEquals(at("Ligar").top, at("Mensagem").top)
    }

    @Test fun `with large letters the value goes under the name, and the buttons under each other`() {
        open(Role.Caregiver, null, fontScale = 2f)
        assertTrue(at("112").top >= at("Medido há 1 min").bottom)
        assertTrue(at("Mensagem").top > at("Ligar").bottom)
        shot("people_family_200")
    }

    @Test fun `with large letters the list of patients keeps its names whole`() {
        open(Role.Professional, null, fontScale = 2f)
        assertTrue(at("64%").top >= at("Rui Carvalho").bottom)
        assertTrue(at("Quem precisa primeiro").top >= at("Últimos 14 dias").bottom)
        shot("people_pro_patients_200")
    }

    @Test fun `with large letters the last value of a patient stays in one line`() {
        open(Role.Professional, PatientFileRoute("rui"), fontScale = 2f)
        assertTrue(at("Dados desatualizados").top >= at("74\u00A0mg/dL").bottom)
        shot("people_pro_file_200")
    }

    // ---------- health professional ----------

    private fun patients(vararg list: PatientSummary): (Repositories) -> Repositories = { r ->
        r.copy(professional = object : ProfessionalRepository by r.professional { override suspend fun patients() = Result.success(list.toList()) })
    }

    @Test fun `with no patients yet it says how they come`() {
        open(Role.Professional, null, change = patients())
        shows("Ainda não segue nenhum doente", "É o doente que faz o convite")
        hides("Procurar doente", "Todos (0)")
        shot("people_pro_empty")
        tap("Juntar doente com código")
        shows("Não tem código?")
    }

    @Test fun `the list tells who comes first from their own numbers`() {
        fun patient(id: String, name: String, latest: LastValue?, tir: Int?, below: Int?, pending: Int = 0, week: Int = 0) =
            PatientSummary(id, name, 40, null, latest, tir, below, pending, week)
        open(Role.Professional, null, change = patients(
            patient("a", "Ana Sousa", value(61, 2, GlucoseStatus.Low), 72, 6, pending = 1, week = 2), patient("b", "Bento Lima", null, null, null),
            patient("c", "Carla Reis", value(120, 4), 90, 1), patient("d", "Duarte Melo", value(130, 1), 81, 9),
            patient("e", "Elsa Dias", value(212, 3, GlucoseStatus.High), 71, 2, pending = 1), patient("f", "Filipe Sá", value(291, 5, GlucoseStatus.CriticalHigh), 74, 0),
        ))
        shows("Todos (6)", "Com alertas (2)", "Menos de 70% (0)", "Fora agora (3)", "Sem leituras (1)", "Valor baixo agora", "9% do tempo abaixo de", "2 alertas críticos esta semana", "—")
        // In words too: the colour alone does not tell them apart.
        shows("61\u00A0mg/dL, baixo", "120\u00A0mg/dL, no intervalo", "212\u00A0mg/dL, alto", "291\u00A0mg/dL, muito alto")
        shot("people_pro_patients")
    }

    @Test fun `the search finds a name typed without its accents`() {
        open(Role.Professional, null, change = patients(
            PatientSummary("a", "José Gonçalves", 40, null, value(120, 1), 80, 1, 0, 0), PatientSummary("b", "Ana Sousa", 40, null, value(110, 1), 80, 1, 0, 0),
        ))
        type("Procurar doente", "jose goncalves")
        shows("José Gonçalves")
        hides("Ana Sousa")
        type("Procurar doente", "GONÇ")
        shows("José Gonçalves")
    }

    @Test fun `the alerts of a patient are asked for again with the rest of the page`() {
        var list = emptyList<AlertItem>()
        open(Role.Professional, PatientFileRoute("sofia")) { r ->
            r.copy(professional = object : ProfessionalRepository by r.professional { override suspend fun alerts(patientId: String) = Result.success(list) })
        }
        waitFor("Não houve alertas nos últimos dias.")
        list = listOf(AlertItem(null, "Glicemia muito baixa", "Valor de 52 mg/dL.", AlertLevel.Risk, NOW))
        later(301)
        waitFor("Glicemia muito baixa")
        hides("Não houve alertas")
    }

    // ---------- reports of someone else ----------

    @Test fun `reports that could not be loaded are not taken for none`() {
        var down = true
        val reports: (Repositories) -> Repositories = { r ->
            r.copy(reports = object : ReportRepository by r.reports {
                override suspend fun reportsOf(patientId: String) = if (down) Result.failure(AppError.Server) else r.reports.reportsOf("manuel")
            })
        }
        var role by mutableStateOf(Role.Caregiver)
        val ready = Role.entries.associateWith { ready(it, change = reports) }
        set { androidx.compose.runtime.key(role) { AppShell(ready.getValue(role), NoRoot, FIXED_CLOCK, true, ThemeMode.Light, if (role == Role.Caregiver) FollowedPersonRoute("manuel") else PatientFileRoute("manuel"), false, prefs = prefs) } }
        listOf(Role.Caregiver, Role.Professional).forEach { who ->
            down = true
            role = who
            waitFor("Não foi possível mostrar os relatórios.")
            shot("people_reports_failed_$who")
            down = false
            tap("Tentar novamente")
            waitFor(data.reports.first().title)
            hides("Não foi possível mostrar os relatórios.")
        }
    }

    private fun savingPdf(role: Role, page: ReportRoute, answer: () -> Result<String?>) = open(role, page) { r ->
        r.copy(reports = object : ReportRepository by r.reports { override suspend fun pdfLink(id: String) = answer().also { sent += "pdf $id" } })
    }
    private fun startedApp(): Intent? = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity

    @Test fun `the PDF of someone else's report comes from the server or not at all`() {
        var error: AppError = AppError.NotFound
        savingPdf(Role.Caregiver, ReportRoute("r1", patient = "manuel")) { Result.failure(error) }
        waitFor("Guardar PDF")
        // The access ended, no internet, the server is down: each one says it, and the phone writes no PDF of its own.
        listOf(AppError.NotFound to "Não é possível ver estes dados", AppError.Offline to "Sem ligação à internet", AppError.Server to "Não foi possível guardar o PDF.").forEach { (e, text) ->
            error = e
            press("Guardar PDF")
            waitFor(text)
        }
        assertEquals(List(3) { "pdf r1" }, sent)
        assertNull(startedApp())
    }

    @Test fun `their own report is still written on the phone when the server does not have the PDF`() {
        savingPdf(Role.Patient, ReportRoute("r1")) { Result.failure(AppError.Offline) }
        waitFor("Guardar PDF")
        press("Guardar PDF")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, startedApp()?.action)
    }

    @Test fun `the page of a patient without readings says so and shows no zeros`() {
        val r = demo.professional
        open(Role.Professional, PatientFileRoute("sofia")) { all ->
            all.copy(professional = object : ProfessionalRepository by r {
                override suspend fun file(patientId: String, from: LocalDate, to: LocalDate) = r.file(patientId, from, to).map { it.copy(stats = null, gmi = null, cvPct = null, typicalDay = emptyList()) }
            })
        }
        waitFor("Sem leituras nestes dias.")
        hides("Ligar", "Mensagem", "Tempo em cada intervalo", "Criar relatório destas datas")
        shot("people_pro_no_readings")
    }

    @Test fun `a report that cannot be made explains itself`() {
        val answers = ArrayDeque(listOf(AppError.Rejected(409, "no_readings"), AppError.Rejected(429, "rate_limited")))
        val day = LocalDate.now(FIXED_CLOCK).toEpochDay()
        open(Role.Professional, NewReportRoute(day - 13, day, "sofia")) { r ->
            r.copy(reports = object : ReportRepository by r.reports { override suspend fun createFor(patientId: String, from: LocalDate, to: LocalDate) = Result.failure<Report>(answers.removeFirst()) })
        }
        waitFor("Criar relatório de 14 dias")
        press("Criar relatório de 14 dias"); waitFor("não há nada para o relatório")
        press("Criar relatório de 14 dias"); waitFor("já tem muitos relatórios de hoje")
    }
}
