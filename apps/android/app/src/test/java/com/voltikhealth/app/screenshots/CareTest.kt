package com.voltikhealth.app.screenshots

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.ui.root.AgendaRoute
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.DoctorRoute
import com.voltikhealth.app.ui.root.HistoryRoute
import com.voltikhealth.app.ui.root.PatientFileRoute
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What people do with appointments, reports, patients and units, tapping like they would. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class CareTest : ShotsBase() {
    private fun tap(text: String) = compose.onAllNodesWithText(text).onFirst().performScrollTo().performClick().also { compose.waitForIdle() }
    /** A button in the bar at the bottom, or in a sheet: always on screen. */
    private fun press(text: String) = compose.onAllNodesWithText(text).onLast().performClick().also { compose.waitForIdle() }
    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).onFirst().assertExists()
    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `the patient makes a report from the history and it stays there`() {
        app(start = HistoryRoute)
        tap("Relatórios")
        tap("Criar relatório")
        tap("Últimos 30 dias")
        press("Criar relatório de 30 dias")
        waitFor("Resumo da Iris")
        tap("Para o médico")
        shows("Muito baixo, menos de 54")
        shows("Dia típico")
        press("Enviar ao médico")
        listOf("Dra. Ana Ribeiro", "Dr. Tiago Moura", "Enf.ª Carla Lopes").forEach { shows(it) }
        press("Dr. Tiago Moura")
        press("Enviar: Dr. Tiago Moura")
        waitFor("Envio o relatório.")
        shot("90_report_sent")
    }

    @Test fun `the patient cancels one appointment and keeps the other`() {
        app(start = DoctorRoute)
        compose.onAllNodesWithText("Desmarcar").assertCountEquals(2)
        tap("Desmarcar")
        press("Sim, desmarcar")
        waitFor("Consulta desmarcada")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Desmarcar").fetchSemanticsNodes().size == 1 }
    }

    @Test fun `each person's alerts are apart`() {
        app(Role.Caregiver, CaregiverAlertsRoute)
        compose.onNodeWithText("Avó Maria").assertIsDisplayed()
        compose.onNodeWithText("Pai").assertIsDisplayed()
        shows("Valor baixo, 68 mg/dL")
    }

    @Test fun `the doctor filters and searches the patients`() {
        app(Role.Professional)
        shows("Todos (6)")
        compose.onNodeWithText("Sem leituras (1)").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Rui Carvalho").assertExists()
        compose.onAllNodesWithText("Joana Pires").assertCountEquals(0)
        compose.onNodeWithText("Todos (6)").performClick()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("joana")
        compose.waitForIdle()
        compose.onNodeWithText("Joana Pires").assertExists()
        compose.onAllNodesWithText("Rui Carvalho").assertCountEquals(0)
    }

    @Test fun `the doctor can call, write and make a report from the file`() {
        app(Role.Professional, PatientFileRoute("rui"))
        listOf("Ligar", "Mensagem", "Criar relatório destas datas").forEach { compose.onNodeWithText(it).assertIsEnabled() }
        tap("Criar relatório destas datas")
        press("Criar relatório de 14 dias")
        waitFor("Linguagem clínica")
        shows("Enviar ao doente")
    }

    @Test fun `the doctor cancels with a message`() {
        app(Role.Professional, AgendaRoute)
        shows("Maria Fernandes")
        tap("Desmarcar")
        shows("Mensagem para o doente")
        press("Sim, desmarcar")
        waitFor("Consulta desmarcada")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Maria Fernandes", substring = true)).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun `mmol per litre reaches every number`() {
        app()
        compose.onNodeWithContentDescription("Perfil").performClick()
        compose.waitForIdle()
        tap("Unidades")
        tap("mmol/L")
        shows("3,9")
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitForIdle(); shot("91_home_mmol"); compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("6,2", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("mg/dL", substring = true).assertCountEquals(0)
        shows("Entre 3,2 e 5,3")
        shot("91_home_mmol")
    }

    @Test fun `yesterday's meal is repeated with one tap and can be undone`() {
        app(start = DiaryRoute)
        compose.onNodeWithText("Amanhã", substring = true).assertDoesNotExist()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Amanhã", substring = true)).performClick()
        compose.waitForIdle()
        shows("Repetir a refeição de hoje")
        val rows = compose.onAllNodesWithText("Repetir a refeição de hoje").fetchSemanticsNodes().size
        tap("Repetir a refeição de hoje")
        waitFor("planeado: ")
        shot("92_diary_repeat")
        press("Anular")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Repetir a refeição de hoje").fetchSemanticsNodes().size == rows }
    }
}
