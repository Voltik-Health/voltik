package com.voltikhealth.app.screenshots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.CareRepository
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.Moved
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.push.CareNotice
import com.voltikhealth.app.push.OpenConversation
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.BookRoute
import com.voltikhealth.app.ui.root.DoctorRoute
import com.voltikhealth.app.ui.root.MessagesRoute
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.ShellRequests
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.theme.ThemeMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Médico" tab of someone signed in to the API (DVT-89): real links, polling, and hours that others take. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class TelemedicineTest : ShotsBase() {
    private val rita = Professional("Rita Carvalho", "Endocrinologia", "h1")

    private inner class FakeCare(var team: List<Professional> = listOf(rita), var ended: Boolean = false) : CareRepository {
        val messages = mutableListOf(ChatMessage(false, "Bom dia, Manuel.", at = NOW.minusSeconds(600), id = "m1"))
        var taken = false
        var refused = "slot_taken"
        var moved: Result<Moved>? = null
        override suspend fun professionals() = Result.success(team)
        override suspend fun upcoming() = Result.success(team.map { Appointment("v1", it, NOW.plusSeconds(300)) })
        override suspend fun past() = Result.success(team.map { Appointment("v0", it, NOW.minusSeconds(864_000), notes = "Rever em 3 meses.") })
        override suspend fun book(professional: Professional, at: Instant, reason: String?): Result<Appointment> { taken = true; return Result.failure(AppError.Rejected(409, refused)) }
        override suspend fun threads() = Result.success(team.map { Thread("a1", it.name, it.initials, it.specialty, messages.toList(), unread = 1) })
        override suspend fun thread(id: String, known: Thread?) = Result.success(Thread(id, rita.name, rita.initials, rita.specialty, messages.toList(), ended = ended))
        override suspend fun send(threadId: String, text: String, attachment: Report?): Result<Unit> { messages += ChatMessage(true, text, at = NOW, id = "m${messages.size + 1}"); return Result.success(Unit) }
        override suspend fun slots(professional: Professional, date: LocalDate) = Result.success(if (taken) listOf(LocalTime.of(11, 0)) else listOf(LocalTime.of(10, 30), LocalTime.of(11, 0)))
        override suspend fun reschedule(id: String, at: Instant) = moved ?: book(rita, at, null).map { Moved(it) }
        override suspend fun cancel(id: String) = Result.success(Unit)
        override suspend fun threadWith(professional: Professional) = Result.success("a1")
        override suspend fun joinLink(visit: Appointment) = Result.success("https://meet.ffmuc.net/voltik-abc")
    }

    private var opened: String? = null

    private val requests = ShellRequests()

    private fun signedIn(care: CareRepository, start: Any, role: Role = Role.Patient) {
        val data = DemoData(FIXED_CLOCK)
        val ready = RootState.Ready(data.user, data.patient, role, SessionMode.Api, demoRepositories(data).copy(care = care), requests = requests)
        set {
            CompositionLocalProvider(LocalUriHandler provides object : UriHandler { override fun openUri(uri: String) { opened = uri } }) {
                AppShell(ready, NoRoot, FIXED_CLOCK, true, ThemeMode.Light, start, alerts = false)
            }
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun waitGone(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    @Test fun `joining opens the video room in the browser`() {
        signedIn(FakeCare(), DoctorRoute)
        waitFor("Entrar na consulta")
        waitFor("Notas: Rever em 3 meses.")
        shot("120_doctor_api")
        compose.onNodeWithText("Entrar na consulta").performScrollTo().performClick()
        compose.waitUntil(5_000) { opened != null }
        assertEquals("https://meet.ffmuc.net/voltik-abc", opened)
        compose.onNodeWithText("Mensagens").performClick()
        waitFor("Por ler: 1")
        shot("121_messages_api")
    }

    @Test fun `an open conversation shows what arrives, and what was sent`() {
        val care = FakeCare()
        signedIn(care, ThreadRoute("a1"))
        waitFor("Bom dia, Manuel.")
        care.messages += ChatMessage(false, "Falamos na consulta.", at = NOW, id = "m2")
        compose.mainClock.advanceTimeBy(10_500)
        waitFor("Falamos na consulta.")
        compose.onNode(hasSetTextAction()).performTextInput("Obrigado, doutora.")
        compose.onNodeWithContentDescription("Enviar").performClick()
        waitFor("Obrigado, doutora.")
        assertEquals("Obrigado, doutora.", care.messages.last().text)
    }

    @Test fun `a message that arrives in the open conversation shows at once and needs no notification`() {
        val care = FakeCare()
        fun notice(id: String) = CareNotice.of(mapOf("type" to "chat_message", "conversation_id" to id))!!
        assertFalse(OpenConversation.shows(notice("a1")))
        signedIn(care, ThreadRoute("a1"))
        waitFor("Bom dia, Manuel.")
        assertTrue(OpenConversation.shows(notice("a1")))
        assertFalse(OpenConversation.shows(notice("a2")))
        care.messages += ChatMessage(false, "Falamos na consulta.", at = NOW, id = "m2")
        requests.changed() // what a push does
        waitFor("Falamos na consulta.")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) { !OpenConversation.shows(notice("a1")) }
    }

    @Test fun `the professional is told that messages and appointments are on the web portal`() {
        signedIn(FakeCare(), MessagesRoute, Role.Professional)
        waitFor("Leia e responda às mensagens dos seus doentes no portal web da Voltik.")
        shot("122_pro_messages_api")
        compose.onNodeWithText("Consultas").performClick()
        waitFor("As consultas por vídeo e as suas notas estão no portal web da Voltik.")
        compose.onAllNodesWithText("em breve", substring = true).assertCountEquals(0)
        shot("123_pro_agenda_api")
    }

    @Test fun `with 3 appointments the person is told to cancel one`() {
        signedIn(FakeCare().apply { refused = "consultation_limit_reached" }, BookRoute())
        waitFor("10:30")
        compose.onNodeWithText("10:30").performClick()
        compose.onAllNodesWithText("Marcar:", substring = true).onFirst().performClick()
        waitFor("Já tem 3 consultas marcadas.")
    }

    @Test fun `when the old appointment stays, the person is told`() {
        signedIn(FakeCare().apply { moved = Result.success(Moved(Appointment("v2", rita, NOW.plusSeconds(90_000)), oldStays = true)) }, BookRoute(move = "v1"))
        waitFor("10:30")
        compose.onNodeWithText("10:30").performClick()
        compose.onAllNodesWithText("Mudar para", substring = true).onFirst().performClick()
        waitFor("a consulta antiga não foi desmarcada")
    }

    @Test fun `after the follow-up ends the conversation can only be read`() {
        signedIn(FakeCare(ended = true), ThreadRoute("a1"))
        waitFor("Este acompanhamento terminou.")
        compose.onNodeWithText("Bom dia, Manuel.").assertExists()
        compose.onAllNodesWithText("Escrever mensagem").assertCountEquals(0)
    }

    @Test fun `an hour that someone took first leaves the list, and the reason is not asked for`() {
        signedIn(FakeCare(), BookRoute())
        waitFor("10:30")
        compose.onAllNodesWithText("Motivo (se quiser)").assertCountEquals(0)
        compose.onNodeWithText("10:30").performClick()
        compose.onAllNodesWithText("Marcar:", substring = true).onFirst().performClick()
        waitFor("Essa hora já não está livre.")
        waitGone("10:30")
        compose.onNodeWithText("11:00").assertExists()
    }

    @Test fun `someone no doctor follows is told so`() {
        signedIn(FakeCare(team = emptyList()), DoctorRoute)
        waitFor("Ainda não tem médicos associados")
        compose.onAllNodesWithText("Marcar consulta").assertCountEquals(0)
    }

    @Test fun `booking with no doctor does not break`() {
        signedIn(FakeCare(team = emptyList()), BookRoute())
        waitFor("Ainda não tem médicos associados")
    }
}
