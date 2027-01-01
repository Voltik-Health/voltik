package com.voltikhealth.app

import android.content.Intent
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.domain.DexcomAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The way back from the Dexcom sign-in, from the address that the API opens. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class DexcomReturnTest {
    private fun intent(address: String) = Intent(Intent.ACTION_VIEW, address.toUri())

    @Test fun `the answer is read once`() {
        val back = intent("voltik-mock://dexcom?code=a%2Bb&state=s")
        assertEquals(DexcomAnswer("a+b", "s"), dexcomAnswer(back))
        assertNull(dexcomAnswer(back))
        assertEquals(DexcomAnswer(null, "s"), dexcomAnswer(intent("voltik-mock://dexcom?error=access_denied&state=s")))
    }

    @Test fun `anything else is not an answer`() {
        assertNull(dexcomAnswer(null))
        assertNull(dexcomAnswer(Intent(Intent.ACTION_MAIN)))
        assertNull(dexcomAnswer(intent("voltik-mock://other?code=a")))
        assertNull(dexcomAnswer(intent("mailto:someone")))
    }

    @Test fun `the browser opens it, and it goes to the app that was already open`() {
        val app = RuntimeEnvironment.getApplication()
        // Each version has its own address, the one that its API opens: two installed versions never mix.
        val scheme = when (BuildConfig.FLAVOR) { "mock" -> "voltik-mock"; "staging" -> "voltik-staging"; else -> "voltik" }
        val back = intent("$scheme://dexcom?code=c&state=s").addCategory(Intent.CATEGORY_BROWSABLE)
        assertEquals(listOf(DexcomReturnActivity::class.java.name), app.packageManager.queryIntentActivities(back, 0).map { it.activityInfo.name })
        val activity = Robolectric.buildActivity(DexcomReturnActivity::class.java, back).create().get()
        assertTrue(activity.isFinishing)
        with(shadowOf(app).nextStartedActivity) {
            assertEquals(MainActivity::class.java.name, component!!.className)
            assertEquals(DexcomAnswer("c", "s"), dexcomAnswer(this))
            assertTrue(flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0 && flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        }
    }
}
