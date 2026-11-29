package com.voltikhealth.app.data

import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.repo.RemoteAccountRepository
import com.voltikhealth.app.data.repo.RemoteGlucoseRepository
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.NOW
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Duration

/** The repositories against a fake API server: real HTTP, real JSON. */
class RemoteRepositoriesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private var unauthorized = 0
    private var token: String? = "session-token"
    private lateinit var api: VoltikApi

    @Before fun setUp() {
        server.start()
        api = ApiClient.create(server.url("/").toString(), { token }, { unauthorized++ }, "test")
    }

    @After fun tearDown() = server.close()

    private fun json(code: Int, body: String = "") =
        MockResponse.Builder().code(code).apply { if (body.isNotEmpty()) addHeader("Content-Type", "application/json").body(body) }.build()

    private fun sessionStore() = SessionStore(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("s.preferences_pb").also { it.delete() } },
        object : TokenCipher {
            override fun encrypt(plain: String) = "enc:$plain"
            override fun decrypt(stored: String) = stored.removePrefix("enc:")
        },
    )

    @Test fun `sends the bearer token and the user agent`() = runTest {
        server.enqueue(json(200, """{"id":"u1","full_name":"Ana","account_status":"active"}"""))
        RemoteAccountRepository(api, sessionStore()).me().getOrThrow()
        val request = server.takeRequest()
        assertEquals("Bearer session-token", request.headers["Authorization"])
        assertEquals("test", request.headers["User-Agent"])
        assertEquals("/v1/me", request.url.encodedPath)
    }

    @Test fun `401 ends the session, except on sign-in`() = runTest {
        server.enqueue(json(401, """{"code":"unauthenticated","message":"x"}"""))
        val result = RemoteAccountRepository(api, sessionStore()).me()
        assertEquals(AppError.SignedOut, result.exceptionOrNull())
        assertEquals(1, unauthorized)

        server.enqueue(json(401, """{"code":"invalid_provider_token","message":"x"}"""))
        RemoteAccountRepository(api, sessionStore()).signInWithGoogle("bad")
        assertEquals(1, unauthorized)
    }

    @Test fun `sign-in stores the session`() = runTest {
        val store = sessionStore()
        server.enqueue(
            json(200, """{"access_token":"new-token","token_type":"Bearer","expires_at":"2026-12-04T14:05:00Z",
                "user":{"id":"u1","full_name":"Ana","account_status":"active"}}"""),
        )
        token = null
        val user = RemoteAccountRepository(api, store).signInWithGoogle("google-id-token").getOrThrow()
        assertEquals("Ana", user.fullName)
        assertEquals("new-token", store.currentToken)
        assertTrue(server.takeRequest().body!!.utf8().contains("\"id_token\":\"google-id-token\""))
    }

    @Test fun `no patient profile yet is null, not an error`() = runTest {
        server.enqueue(json(404, """{"code":"patient_profile_not_found","message":"x"}"""))
        assertNull(RemoteAccountRepository(api, sessionStore()).patient().getOrThrow())
    }

    @Test fun `onboarding sends both consents`() = runTest {
        server.enqueue(
            json(201, """{"id":"p1","birth_date":"1968-03-02","diabetes_type":"type_1",
                "target_min_mg_dl":70,"target_max_mg_dl":180,"critical_low_mg_dl":55,"critical_high_mg_dl":250}"""),
        )
        RemoteAccountRepository(api, sessionStore()).completeOnboarding(
            com.voltikhealth.app.domain.NewPatient(java.time.LocalDate.of(1968, 3, 2), com.voltikhealth.app.domain.DiabetesType.Type1, null, " "),
        ).getOrThrow()
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body.contains("\"terms_of_service\""))
        assertTrue(body.contains("\"health_data_processing\""))
        assertTrue(!body.contains("occupation"))
    }

    @Test fun `latest reading 204 means none yet`() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())
        assertNull(RemoteGlucoseRepository(api).latest().getOrThrow())
    }

    @Test fun `range follows the cursor`() = runTest {
        server.enqueue(json(200, """{"items":[{"id":1,"measured_at":"2026-11-27T13:00:00Z","value_mg_dl":100,"source":"cgm_sensor"}],"next_cursor":"c2"}"""))
        server.enqueue(json(200, """{"items":[{"id":2,"measured_at":"2026-11-27T13:05:00Z","value_mg_dl":110,"source":"cgm_sensor"}]}"""))
        val list = RemoteGlucoseRepository(api).range(NOW.minus(Duration.ofHours(2)), NOW).getOrThrow()
        assertEquals(listOf(100, 110), list.map { it.valueMgDl })
        server.takeRequest()
        assertEquals("c2", server.takeRequest().url.queryParameter("cursor"))
    }

    @Test fun `a rejected manual reading is an error`() = runTest {
        server.enqueue(json(200, """{"inserted":0,"duplicates":0,"rejected":[{"index":0,"code":"value_out_of_range"}]}"""))
        val result = RemoteGlucoseRepository(api).addManual(600, NOW, "k1")
        assertTrue(result.exceptionOrNull() is AppError.Rejected)
    }

    @Test fun `server errors and offline map to calm errors`() = runTest {
        server.enqueue(json(503, """{"code":"service_unavailable","message":"x"}"""))
        assertEquals(AppError.Server, RemoteGlucoseRepository(api).latest().exceptionOrNull())
        server.close()
        assertEquals(AppError.Offline, RemoteGlucoseRepository(api).latest().exceptionOrNull())
    }
}
