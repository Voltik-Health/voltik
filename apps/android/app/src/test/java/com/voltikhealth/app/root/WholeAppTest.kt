package com.voltikhealth.app.root

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.push.Pushed
import com.voltikhealth.app.ui.root.SignupChoice
import com.voltikhealth.app.ui.root.VoltikApp
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app over the fake API server: from the code someone sent to that person on screen, and until they take the access away. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h1100dp-xxhdpi", application = Application::class)
class WholeAppTest : PhoneTest() {
    @get:Rule val compose = createComposeRule()

    override fun tick() {
        super.tick()
        compose.mainClock.advanceTimeBy(100) // the screens have a clock of their own
        compose.waitForIdle()
    }

    private fun open() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        launch()
        compose.setContent { VoltikTheme(ThemeMode.Light) { VoltikApp(root, container) } }
    }

    private fun waitForText(text: String) = try {
        waitFor("«$text»") { onScreen(text) > 0 }
    } catch (e: AssertionError) {
        shot("whole_app_failed")
        throw AssertionError("«$text» is not on screen, but ${texts()}", e)
    }
    /** Written, or said by the screen reader: the value in the gauge is drawn. */
    private fun onScreen(text: String) = compose.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true)).fetchSemanticsNodes().size
    private fun texts() = compose.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap(::allOf).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
    private fun allOf(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::allOf)
    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    /** What the server says about Maria, whose glucose is [value] now. [alert]: one that nobody confirmed yet. */
    private fun maria(value: Int, trend: String, status: String, alert: String? = null) {
        val now = Instant.now()
        val alerts = alert?.let { """{"id":"$it","alert_type":"critical_low","severity":"critical","title":"Glicemia muito baixa","message":"A glicemia está em $value mg/dL.",
            "iris_suggested_action":null,"triggered_at":"${now.minusSeconds(60)}","ack_status":"pending"}""" }.orEmpty()
        val latest = """{"value_mg_dl":$value,"trend":"$trend","measured_at":"${now.minusSeconds(60)}","range_status":"$status"}"""
        answers["GET /v1/caregiving/patients"] = 200 to """{"items":[{"link_id":"l1","patient_id":"$P2","full_name":"Maria Sousa","permission_level":"alerts_and_values","linked_at":"${now.minusSeconds(3600)}",
            "latest_glucose":$latest,"recent_series":[],"pending_alerts":0,"pending_critical_alerts":0}]}"""
        answers["GET /v1/patients/$P2/dashboard"] = 200 to """{"patient_id":"$P2","full_name":"Maria Sousa","permission_level":"alerts_and_values","from":"${now.minusSeconds(86_400)}","to":"$now",
            "limits":{"target_min_mg_dl":70,"target_max_mg_dl":180,"critical_low_mg_dl":55,"critical_high_mg_dl":250},"alerts":[$alerts],"latest_glucose":$latest,
            "glucose_series":{"resolution":"15m","items":[]},"latest_heart_rate":null,"latest_prediction":null,"meals":null,"insulin_logs":null,"activities":null}"""
        answers["GET /v1/caregiving/alerts"] = 200 to """{"items":[],"next_cursor":null}"""
        answers["GET /v1/patients/$P2/alerts"] = 200 to """{"items":[$alerts],"next_cursor":null}"""
    }

    @Test fun `with the code someone sent, that person is on screen until they take the access away`() {
        profiles()
        answers["POST /v1/care-invites/accept"] = 200 to JOINED
        changes["POST /v1/care-invites/accept"] = { profiles("caregiver") }
        maria(142, "stable", "in_range")
        open()
        waitForText("Entrar na Voltik")
        signIn(SignupChoice(Role.Caregiver, "K7MQ 2XRP"))
        waitForText("Já está a acompanhar Maria Sousa")
        waitForText("Vê os valores e os alertas") // her page, with her value
        waitForText("142")
        assertEquals("the code is used once", 1, askedFor("POST /v1/care-invites/accept"))
        shot("whole_app_joined")

        compose.onNodeWithContentDescription("Voltar").performClick()
        waitForText("Acompanhar outra pessoa") // the list, with her in it
        waitForText("142")

        // Maria takes the access away on her phone: the server answers without her, and a push says that something changed.
        profiles()
        answers["GET /v1/caregiving/patients"] = 200 to """{"items":[]}"""
        answers["GET /v1/patients/$P2/dashboard"] = 404 to """{"code":"not_found","message":"x"}"""
        container.onPushed(Pushed.CareTeam)
        waitForText("De momento, não acompanha ninguém.")
        waitFor("nothing about Maria") { onScreen("Maria") == 0 }
        shot("whole_app_access_taken_away")
    }

    @Test fun `the notification about someone they follow opens that person, over their own values`() {
        signedInBefore("patient", "caregiver", saved = Role.Patient)
        maria(48, "falling", "critical_low", alert = "a1")
        open()
        waitForText("Diário") // their own app
        Notifications.createChannels(app)
        Notifications.showAlert(app, "a1", "Glicemia muito baixa", "Maria Sousa: A glicemia está em 48 mg/dL.", critical = true, personId = P2)
        val tap = shadowOf(shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single().contentIntent).savedIntent
        root.openAlert(Notifications.tapped(tap)!!)
        waitForText("Vê os valores e os alertas")
        waitForText("48")
        shot("whole_app_alert_opened")
        answers["POST /v1/me/alerts/a1/acknowledge"] = 200 to """{"id":"a1","alert_type":"critical_low","severity":"critical","title":"Glicemia muito baixa","message":"x","triggered_at":"${Instant.now()}","ack_status":"acknowledged"}"""
        changes["POST /v1/me/alerts/a1/acknowledge"] = { maria(48, "falling", "critical_low") }
        compose.onAllNodesWithText("Já vi").onFirst().performClick()
        waitForText("Não houve alertas nas últimas 24 horas.")
        assertEquals("the texts to the family stop", 1, askedFor("POST /v1/me/alerts/a1/acknowledge"))

        compose.onNodeWithContentDescription("Voltar").performClick()
        waitForText("Acompanhar outra pessoa")
        // And back to their own values, where they were before the alert.
        compose.onAllNodesWithText("Perfil").onFirst().performClick()
        waitForText("Mudar de perfil")
        compose.onAllNodesWithText("Mudar de perfil").onFirst().performClick()
        waitForText("Os meus valores")
        compose.onAllNodesWithText("Os meus valores").onFirst().performClick()
        waitForText("Diário")
    }
}
