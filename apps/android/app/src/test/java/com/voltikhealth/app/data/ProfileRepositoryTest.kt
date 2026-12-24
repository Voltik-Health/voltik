package com.voltikhealth.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.RemoteAccountRepository
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.Gender
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PatientEdit
import com.voltikhealth.app.domain.ProfileEdit
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import java.time.Instant
import java.time.LocalDate

/** "Dados pessoais" and the watch's heart rate against a fake API server. */
class ProfileRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val api by lazy { ApiClient.create(server.url("/").toString(), { "t" }, { }, "test") }
    private val account by lazy {
        RemoteAccountRepository(
            api,
            SessionStore(
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("s.preferences_pb").also { it.delete() } },
                object : TokenCipher {
                    override fun encrypt(plain: String) = plain
                    override fun decrypt(stored: String) = stored
                },
            ),
        )
    }

    private val user = User("u1", "Manuel Sousa", "m@exemplo.pt", null, setOf(ProfileType.Patient), "+351912000111")
    private val patient = Patient(LocalDate.of(1968, 3, 2), DiabetesType.Type1, Therapy.InsulinPump, "Serralheiro", Thresholds(), Gender.Male, 78.0, 172)
    private val same = PatientEdit(patient.birthDate, patient.gender, patient.occupation, patient.diabetesType!!, patient.therapy, patient.weightKg, patient.heightCm)

    @Before fun setUp() = server.start()
    @After fun tearDown() = server.close()

    private fun json(code: Int, body: String) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
    private fun me(name: String) = json(200, """{"id":"u1","full_name":"$name","account_status":"active","phone":"+351912000111","profile_types":["patient"]}""")
    private fun patientJson(extra: String = "") = json(200, """{"id":"p1","birth_date":"1968-03-02","diabetes_type":"type_1","target_min_mg_dl":70,"target_max_mg_dl":180,"critical_low_mg_dl":55,"critical_high_mg_dl":250$extra}""")

    @Test fun `only what changed is sent, to the part of the profile it belongs to`() = runTest {
        server.enqueue(me("Manuel Lopes"))
        val (u, p) = account.updateProfile(user, patient, ProfileEdit("Manuel Lopes", user.phone, same)).getOrThrow()
        val request = server.takeRequest()
        assertEquals(1, server.requestCount)
        assertEquals("PATCH", request.method)
        assertEquals("/v1/me", request.url.encodedPath)
        assertEquals("""{"full_name":"Manuel Lopes"}""", request.body!!.utf8())
        assertEquals("Manuel Lopes", u.fullName)
        assertEquals(patient, p)

        server.enqueue(patientJson(""","weight_kg":72.5"""))
        val (_, changed) = account.updateProfile(user, patient, ProfileEdit(user.fullName, user.phone, same.copy(weightKg = 72.5))).getOrThrow()
        val second = server.takeRequest()
        assertEquals("/v1/me/patient", second.url.encodedPath)
        assertEquals("""{"weight_kg":72.5}""", second.body!!.utf8())
        assertEquals(72.5, changed!!.weightKg!!, 0.0)
    }

    @Test fun `null clears what is optional`() = runTest {
        server.enqueue(patientJson())
        server.enqueue(me("Manuel Sousa"))
        val none = same.copy(gender = null, occupation = null, therapy = null, weightKg = null, heightCm = null)
        account.updateProfile(user, patient, ProfileEdit(user.fullName, null, none)).getOrThrow()
        assertEquals("""{"gender":null,"occupation":null,"current_therapy":null,"weight_kg":null,"height_cm":null}""", server.takeRequest().body!!.utf8())
        assertEquals("""{"phone":null}""", server.takeRequest().body!!.utf8())
    }

    @Test fun `nothing changed asks nothing, and a caregiver never touches a patient profile`() = runTest {
        assertEquals(user to patient, account.updateProfile(user, patient, ProfileEdit(user.fullName, user.phone, same)).getOrThrow())
        assertEquals(0, server.requestCount)
        server.enqueue(me("Inês Lima"))
        assertNull(account.updateProfile(user, null, ProfileEdit("Inês Lima", user.phone, null)).getOrThrow().second)
        assertEquals("/v1/me", server.takeRequest().url.encodedPath)
        assertEquals(1, server.requestCount)
    }

    @Test fun `a refused value and no network are different errors`() = runTest {
        server.enqueue(json(422, """{"code":"validation_failed","message":"x","details":[{"field":"weight_kg","issue":"too big"}]}"""))
        val edit = ProfileEdit(user.fullName, user.phone, same.copy(weightKg = 499.0))
        val refused = account.updateProfile(user, patient, edit).exceptionOrNull()
        assertTrue("$refused", refused is AppError.Rejected && refused.fields.containsKey("weight_kg"))
        server.close()
        assertEquals(AppError.Offline, account.updateProfile(user, patient, edit).exceptionOrNull())
    }
}
