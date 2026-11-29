package com.voltikhealth.app

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.repo.RemoteAccountRepository
import com.voltikhealth.app.data.repo.RemoteAlertRepository
import com.voltikhealth.app.data.repo.RemoteDeviceRepository
import com.voltikhealth.app.data.repo.RemoteGlucoseRepository
import com.voltikhealth.app.data.repo.RemotePushRepository
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.KeystoreTokenCipher
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.system.ConnectivityMonitor
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.time.Clock

private val Context.voltikStore by preferencesDataStore(name = "voltik")

/**
 * Creates the app's long-lived objects once, by hand (no DI framework): the
 * session store, the HTTP client and the repositories. Screens receive only the
 * repositories they need, which keeps them easy to test with fakes.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val clock: Clock = Clock.systemDefaultZone()
    val session = SessionStore(context.voltikStore, KeystoreTokenCipher())
    val connectivity = ConnectivityMonitor(context)

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** Emits when the API answers 401: the token expired or the account was deactivated. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired

    private val api = ApiClient.create(
        baseUrl = BuildConfig.API_BASE_URL,
        token = { session.currentToken },
        onUnauthorized = { _sessionExpired.tryEmit(Unit) },
        userAgent = "Voltik-Android/${BuildConfig.VERSION_NAME}",
    )

    private val remote = Repositories(
        account = RemoteAccountRepository(api, session),
        glucose = RemoteGlucoseRepository(api),
        alerts = RemoteAlertRepository(api),
        devices = RemoteDeviceRepository(api),
        push = RemotePushRepository(api),
    )

    private var demo: Repositories? = null

    fun repositories(mode: SessionMode): Repositories = when (mode) {
        SessionMode.Api -> remote
        SessionMode.Demo -> demo ?: demoRepositories().also { demo = it }
    }

    /** The example data starts fresh on the next demo session. */
    fun forgetDemo() {
        demo = null
    }
}
