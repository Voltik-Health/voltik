package com.voltikhealth.app.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.theme.ThemeMode
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The alert sheet over the app while new alerts arrive (review of PR #19). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class PatientAlertsTest : ShotsBase() {
    private val warning = Alert("p", "predicted_low", AlertSeverity.Warning, "Aviso de teste", "Mensagem.", null, NOW, pending = true)
    private val critical = Alert("c", "critical_low", AlertSeverity.Critical, "Alerta de teste", "Mensagem.", null, NOW, pending = true)
    private var answer: suspend () -> List<Alert> = { listOf(warning) }
    private val acknowledged = mutableListOf<String>()

    /** Opens the app and waits for the first alert (15 s in the example data, then every 60 s). */
    private fun openWithWarning() {
        val data = DemoData(FIXED_CLOCK)
        val repos = demoRepositories(data)
        val alerts = object : AlertRepository by repos.alerts {
            override suspend fun pending() = Result.success(answer())
            override suspend fun acknowledge(id: String): Result<Alert> {
                acknowledged += id
                return Result.success(warning.copy(id = id, pending = false))
            }
        }
        val ready = RootState.Ready(data.user, data.patient, Role.Patient, SessionMode.Demo, repos.copy(alerts = alerts))
        set { AppShell(ready, NoRoot, FIXED_CLOCK, true, ThemeMode.Light) }
        compose.mainClock.advanceTimeBy(16_000)
        compose.onNodeWithText("Aviso de teste").assertIsDisplayed()
    }

    @Test fun `a critical low replaces the forecast warning on screen`() {
        openWithWarning()
        answer = { listOf(critical, warning) }
        compose.mainClock.advanceTimeBy(61_000)
        compose.onNodeWithText("Alerta de teste").assertIsDisplayed()
        compose.onNodeWithText("Aviso de teste").assertDoesNotExist()
        compose.onNodeWithText("Confirmar").performClick()
        compose.waitForIdle()
        assertEquals(listOf("c"), acknowledged)
    }

    @Test fun `an alert confirmed while the pending ones are being asked does not open again`() {
        openWithWarning()
        val network = CompletableDeferred<Unit>()
        answer = { network.await(); listOf(warning) } // answered before the confirmation reached the API
        compose.mainClock.advanceTimeBy(61_000)
        compose.onNodeWithText("Confirmar").performClick()
        compose.waitForIdle()
        network.complete(Unit)
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithText("Aviso de teste").assertDoesNotExist()
        assertEquals(listOf("p"), acknowledged)
    }
}
