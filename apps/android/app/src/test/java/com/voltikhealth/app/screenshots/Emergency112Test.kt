package com.voltikhealth.app.screenshots

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.voltikhealth.app.ui.root.AlertsRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Ligar 112" says when to call before it opens the dialler, and never dials by itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-w393dp-h851dp-xxhdpi", application = android.app.Application::class)
class Emergency112Test : ShotsBase() {
    private fun started(): Intent? = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity

    private fun openLow() {
        app(start = AlertsRoute)
        compose.onNodeWithText("Ver um exemplo de valor muito baixo").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ligar 112").performClick()
        compose.waitForIdle()
    }

    @Test fun `asks first, then opens the dialler with 112`() {
        openLow()
        assertNull(started())
        compose.onNodeWithText("Ligar para o 112?").assertIsDisplayed()
        compose.onNodeWithText("Se não tem a certeza de que é grave, ligue na mesma.").assertIsDisplayed()
        compose.onNodeWithText("Fazer uma chamada falsa", substring = true).assertIsDisplayed()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/outputs/roborazzi/80_112.png")
        compose.onNodeWithText("Ligar agora").performClick()
        val i = started()
        assertEquals(Intent.ACTION_DIAL, i?.action)
        assertEquals("tel:112", i?.data.toString())
    }

    @Test fun `going back leaves the low alert on screen`() {
        openLow()
        compose.onNodeWithText("Voltar").performClick()
        compose.onNodeWithText("Glicemia muito baixa").assertIsDisplayed()
        assertNull(started())
    }

    @Test @Config(sdk = [36], qualifiers = "pt-w360dp-h640dp-xhdpi", fontScale = 2f)
    fun `fits a small phone with large text`() {
        openLow()
        compose.onNodeWithText("Ligar agora").performScrollTo().assertIsDisplayed()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/outputs/roborazzi/80_112_font_200.png")
    }
}
