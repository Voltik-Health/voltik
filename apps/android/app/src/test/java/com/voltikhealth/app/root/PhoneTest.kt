package com.voltikhealth.app.root

import android.app.Application
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.push.PushTokens
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.RootViewModel
import com.voltikhealth.app.ui.root.SignupChoice
import java.io.File
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.robolectric.Shadows.shadowOf

/**
 * A phone with the real session store, repositories and [RootViewModel], and a fake API
 * server that answers what the test says ([answers]) and notes what it was asked ([asked]).
 */
abstract class PhoneTest {
    @get:Rule val tmp = TemporaryFolder()
    protected val app: Application = ApplicationProvider.getApplicationContext()
    private val server = MockWebServer()
    /** What each endpoint answers, as often as it is asked: "GET /v1/me" to a status and a body. */
    protected val answers = ConcurrentHashMap<String, Pair<Int, String>>()
    /** What changes on the server when it is asked for something. */
    protected val changes = ConcurrentHashMap<String, () -> Unit>()
    protected val asked = CopyOnWriteArrayList<String>()
    /** Where pushes reach this phone; none, as Firebase does not run here, until a test gives it one. */
    @Volatile protected var pushToken: String? = null
    private val files = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val main = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val models = ViewModelStore()
    protected lateinit var container: AppContainer
    protected lateinit var root: RootViewModel

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val call = "${request.method} ${request.url.encodedPath}"
                asked += listOfNotNull(call, request.body?.utf8()?.ifEmpty { null }).joinToString(" ")
                changes[call]?.invoke()
                val (status, body) = answers[call] ?: (404 to """{"code":"not_found","message":"x"}""")
                return MockResponse.Builder().code(status).apply { if (body.isNotEmpty()) addHeader("Content-Type", "application/json").body(body) }.build()
            }
        }
        server.start()
        fun store(name: String) = PreferenceDataStoreFactory.create(scope = files) { File(tmp.root, "$name.preferences_pb") }
        container = AppContainer(app, server.url("/").toString(), store("voltik"), store("devices"), object : TokenCipher {
            override fun encrypt(plain: String) = plain
            override fun decrypt(stored: String) = stored
        }, object : PushTokens {
            override suspend fun current() = pushToken
            override suspend fun delete() { pushToken = null }
        })
        answers["GET /v1/me/patient"] = 200 to PATIENT
        answers["GET /v1/me/emergency-contacts"] = 200 to """{"items":[]}"""
        answers["POST /v1/me/consents"] = 201 to """{"consent_type":"terms_of_service","document_version":"1.0","created_at":"2026-10-16T10:05:00Z","revoked_at":null}"""
    }

    @After fun tearDown() {
        models.clear()
        main.cancel()
        files.cancel()
        server.close()
    }

    // ---------- the phone and the server ----------

    protected fun account(vararg types: String, id: String = ME) =
        """{"id":"$id","email":"manuel.sousa@example.com","full_name":"Manuel Sousa","account_status":"active","profile_types":[${types.joinToString { "\"$it\"" }}],"created_at":"2026-10-01T08:12:00Z"}"""

    /** The profiles the account has from now on. */
    protected fun profiles(vararg types: String, id: String = ME) {
        answers["GET /v1/me"] = 200 to account(*types, id = id)
        answers["POST /v1/auth/google"] = 200 to """{"access_token":"t-$id","token_type":"Bearer","expires_at":"2126-10-23T09:30:00Z","user":${account(*types, id = id)}}"""
    }

    /** Opens the app. The one before, if any, is gone, as after Android closed it. */
    protected fun launch(): RootViewModel {
        models.clear()
        root = ViewModelProvider(models, viewModelFactory { initializer { RootViewModel(container) } })[RootViewModel::class.java]
        return root
    }

    /** The main thread goes on for a moment. */
    protected open fun tick() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))

    /** Waits for the server and the store, which work in other threads, while the main one goes on. */
    protected fun waitFor(what: String, check: () -> Boolean) {
        val end = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (true) {
            tick()
            if (check()) return
            if (System.nanoTime() > end) throw AssertionError("still waiting for $what: ${if (::root.isInitialized) root.state.value else null}, asked $asked")
            Thread.sleep(2)
        }
    }

    protected fun <T> await(block: suspend () -> T): T {
        var result: Result<T>? = null
        main.launch { result = runCatching { block() } }
        waitFor("an answer") { result != null }
        return result!!.getOrThrow()
    }

    protected inline fun <reified S : RootState> state(crossinline check: (S) -> Boolean = { true }): S {
        waitFor(S::class.java.simpleName) { (root.state.value as? S)?.let { check(it) } == true }
        return root.state.value as S
    }

    protected fun signIn(choice: SignupChoice? = null) {
        state<RootState.SignedOut>()
        root.signingIn(choice)
        await { root.signInWithGoogle("google-id-token") }.getOrThrow()
    }

    /** An account that this phone already knows: [saved] is the profile it was last on. */
    protected fun signedInBefore(vararg types: String, saved: Role? = null) {
        profiles(*types)
        await {
            container.session.saveApiSession("t-$ME", null)
            container.session.updatePrefs { it.copy(owner = ME, role = saved) }
        }
    }

    protected val prefs: UserPrefs get() = await { container.session.prefs.first() }
    protected fun askedFor(call: String) = asked.count { it.startsWith(call) }

    protected companion object {
        const val ME = "20000000-0000-4000-8000-000000000001"
        /** The person's own patient profile, and the one of someone they follow. */
        const val P1 = "30000000-0000-4000-8000-000000000001"
        const val P2 = "30000000-0000-4000-8000-000000000002"
        const val PATIENT = """{"id":"$P1","birth_date":"1968-03-02","gender":null,"occupation":null,"diabetes_type":"type_1","current_therapy":null,
            "target_min_mg_dl":70,"target_max_mg_dl":180,"critical_low_mg_dl":55,"critical_high_mg_dl":250,"weight_kg":null,"height_cm":null}"""
        const val JOINED = """{"invite_type":"caregiver","patient_id":"$P2","patient_full_name":"Maria Sousa","link_id":"l1","permission_level":"alerts_and_values","assignment_id":null}"""
    }
}
