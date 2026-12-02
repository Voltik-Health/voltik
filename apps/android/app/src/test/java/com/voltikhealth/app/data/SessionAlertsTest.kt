package com.voltikhealth.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.data.session.TokenCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Which pushes the phone may show after a session ends. A sign-out or an account
 * deletion stops them, so a handed-over phone never shows the previous person's
 * alerts; a session that only expired keeps them, because the phone is still theirs.
 */
class SessionAlertsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun store() = SessionStore(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("s.preferences_pb").also { it.delete() } },
        object : TokenCipher {
            override fun encrypt(plain: String) = "enc:$plain"
            override fun decrypt(stored: String) = stored.removePrefix("enc:")
        },
    )

    @Test fun `nobody ever signed in, no alerts`() = runTest {
        assertFalse(store().receivesAlerts())
    }

    @Test fun `signed in to the API, alerts`() = runTest {
        val s = store()
        s.saveApiSession("t", null)
        assertTrue(s.receivesAlerts())
    }

    @Test fun `signed out or account deleted, no alerts and the push token id is forgotten`() = runTest {
        val s = store()
        s.saveApiSession("t", null)
        s.setPushTokenId("pt1")
        s.clear()
        assertFalse(s.receivesAlerts())
        assertNull(s.pushTokenId())
    }

    @Test fun `the session only expired, alerts keep coming and the push token id is kept`() = runTest {
        val s = store()
        s.saveApiSession("t", null)
        s.setPushTokenId("pt1")
        s.clear(keepAlerts = true)
        assertNull(s.currentToken)
        assertTrue(s.receivesAlerts())
        assertEquals("pt1", s.pushTokenId())
    }

    @Test fun `a sign-out after an expiry stops them`() = runTest {
        val s = store()
        s.saveApiSession("t", null)
        s.clear(keepAlerts = true)
        s.clear()
        assertFalse(s.receivesAlerts())
    }

    @Test fun `the example data never shows the API's alerts`() = runTest {
        val s = store()
        s.startDemo()
        assertFalse(s.receivesAlerts())
    }
}
