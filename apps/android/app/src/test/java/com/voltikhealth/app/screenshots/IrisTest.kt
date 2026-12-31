package com.voltikhealth.app.screenshots

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.IrisAnswer
import com.voltikhealth.app.data.repo.IrisRepository
import com.voltikhealth.app.data.repo.ReportRepository
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.IrisRating
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.IrisRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Iris with the server (DVT-84): the consent comes first, the answers can be rated and the consent taken back. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class IrisTest : ShotsBase() {
    private var consent = false
    private var answer: Result<IrisAnswer> = Result.success(IrisAnswer("m1", "Esteve 72 % do tempo dentro do intervalo."))
    private val rated = mutableListOf<Pair<String, IrisRating>>()
    private var explained = false

    private fun open(start: Any) {
        val data = DemoData(FIXED_CLOCK)
        val base = demoRepositories(data)
        val refused = AppError.Rejected(403, "consent_required")
        val repos = base.copy(
            iris = object : IrisRepository {
                override suspend fun greeting() = if (consent) Result.success("Olá. O que quer saber?") else Result.failure(refused)
                override suspend fun insight() = Result.success<String?>(null)
                override suspend fun ask(question: String) = if (consent) answer else Result.failure(refused)
                override suspend fun rate(id: String, rating: IrisRating) = Result.success(Unit).also { rated += id to rating }
                override suspend fun setConsent(on: Boolean) = Result.success(Unit).also { consent = on }
            },
            reports = object : ReportRepository by base.reports {
                override suspend fun report(id: String) = base.reports.report("r1").map { it.copy(simple = listOf(if (explained) "Correu bem." else "Esteve 72% do tempo."), irisMissing = !explained) }
                override suspend fun explain(id: String) = if (consent) { explained = true; report(id) } else Result.failure(refused)
            },
        )
        val ready = RootState.Ready(data.user, data.patient, Role.Patient, SessionMode.Api, repos)
        set(ThemeMode.Light, 1f) { AppShell(ready, NoRoot, FIXED_CLOCK, true, ThemeMode.Light, alerts = false, start = start) }
        compose.waitForIdle()
    }

    private fun count(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size
    private fun waitFor(text: String) = compose.waitUntil(5_000) { count(text) > 0 }

    @Test fun `asks for the consent, answers, is rated and lets go`() {
        open(IrisRoute)
        waitFor("Google Gemini")
        assertEquals("it says that the conversation is kept", 1, count("ficam guardadas na sua conta"))
        assertEquals("no chat before the consent", 0, count("Como correu a semana?"))
        shot("51_iris_consent")
        compose.onAllNodesWithText("Autorizo e quero começar").onFirst().performScrollTo().performClick()
        waitFor("O que quer saber?")

        compose.onAllNodesWithText("Como correu a semana?").onFirst().performClick()
        waitFor("Esta resposta ajudou?")
        compose.onAllNodesWithText("Não").onFirst().performClick()
        waitFor("Obrigado pela sua opinião.")
        assertEquals(listOf("m1" to IrisRating.NotHelpful), rated)
        shot("52_iris_rated")

        compose.onNodeWithContentDescription("A Iris e os seus dados").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Retirar autorização").onLast().performScrollTo().performClick()
        waitFor("Google Gemini")
        assertEquals(false, consent)
        assertEquals("the conversation is gone from the screen", 0, count("Esteve 72"))
    }

    @Test fun `too many questions says so, and a consent taken back elsewhere is asked again`() {
        consent = true
        answer = Result.failure(AppError.Rejected(429, "rate_limited"))
        open(IrisRoute)
        waitFor("O que quer saber?")
        compose.onAllNodesWithText("Como correu a semana?").onFirst().performClick()
        waitFor("muitas perguntas nesta hora")
        consent = false
        compose.onAllNodesWithText("Como correu a semana?").onLast().performClick()
        waitFor("Autorizo e quero começar")
    }

    @Test fun `a report without a summary asks Iris for it`() {
        consent = true
        open(ReportRoute("r1"))
        waitFor("Pedir resumo simples à Iris")
        compose.onAllNodesWithText("Pedir resumo simples à Iris").onFirst().performScrollTo().performClick()
        waitFor("Correu bem.")
        assertEquals(0, count("Pedir resumo simples à Iris"))
    }

    @Test fun `without the consent the report leads to it`() {
        open(ReportRoute("r1"))
        waitFor("Pedir resumo simples à Iris")
        compose.onAllNodesWithText("Pedir resumo simples à Iris").onFirst().performScrollTo().performClick()
        waitFor("Autorizo e quero começar")
    }
}
