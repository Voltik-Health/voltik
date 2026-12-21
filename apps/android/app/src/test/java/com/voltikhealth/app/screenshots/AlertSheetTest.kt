package com.voltikhealth.app.screenshots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.NOW
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.ui.common.AlertSheet
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The alert sheet suggests, never instructs, and logs nothing by itself (PR #15
 * review): "Confirmar" only acknowledges; carbohydrates are only offered to log for
 * a low, and a quantity is only suggested once glucose is very low (DVT-81).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class AlertSheetTest : ShotsBase() {
    private fun alert(type: String, severity: AlertSeverity, action: String? = null) =
        Alert("a1", type, severity, "Título", "Mensagem.", action, NOW, pending = true)

    @Test fun `a predicted low shows the API's advice without quantities, offers to log carbs, and confirms without logging`() {
        val calls = mutableListOf<String>()
        val advice = "Confirme a glicemia com uma picada no dedo e siga o plano para hipoglicemia combinado com o seu médico."
        set {
            AlertSheet(
                alert("predicted_low", AlertSeverity.Warning, advice),
                onConfirm = { calls += "confirm" }, onLogCarbs = { calls += "log" }, onDetails = { calls += "details" }, onDismiss = {},
            )
        }
        compose.onNodeWithText(advice).assertIsDisplayed()
        compose.onNodeWithText("Se ingerir cerca de", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Enviado às", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Já comi").assertDoesNotExist()
        compose.onNodeWithText("Registar hidratos").assertIsDisplayed()
        compose.onNodeWithText("Confirmar").performClick()
        assertEquals(listOf("confirm"), calls)
    }

    @Test fun `a very low glucose suggests fast-acting carbs`() {
        set { AlertSheet(alert("critical_low", AlertSeverity.Critical), {}, {}, {}, {}) }
        compose.onNodeWithText("Se ingerir cerca de 15 g de hidratos de absorção rápida, poderá evitar a hipoglicemia.").assertIsDisplayed()
    }

    @Test fun `without the API's action, a low points to the plan agreed with the doctor`() {
        set { AlertSheet(alert("critical_low", AlertSeverity.Critical), {}, {}, {}, {}) }
        compose.onNodeWithText("Siga o plano combinado com o seu médico.").assertIsDisplayed()
    }

    @Test fun `a high or a sensor alert suggests no carbs and offers no carbs entry`() {
        var type by mutableStateOf("critical_high")
        set { AlertSheet(alert(type, AlertSeverity.Critical), {}, {}, {}, {}) }
        for (t in listOf("critical_high", "predicted_high", "sensor_disconnected")) {
            type = t
            compose.waitForIdle()
            compose.onNodeWithText("Confirmar").assertIsDisplayed()
            compose.onNodeWithText("Registar hidratos").assertDoesNotExist()
            compose.onNodeWithText("hidratos de absorção rápida", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Já comi").assertDoesNotExist()
        }
    }

    @Test fun `in the app, the example predicted low opens the sheet without "Já comi"`() {
        app(alerts = true)
        compose.mainClock.advanceTimeBy(16_000)
        compose.onNodeWithText("Confirmar").assertIsDisplayed()
        compose.onNodeWithText("Já comi").assertDoesNotExist()
        compose.onNodeWithText("Confirmar").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Alerta confirmado. Volte a medir daqui a 15 minutos.").assertIsDisplayed()
    }
}
