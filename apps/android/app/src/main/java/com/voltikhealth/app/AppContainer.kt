package com.voltikhealth.app

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.ble.AndroidMeterSource
import com.voltikhealth.app.data.healthconnect.AndroidHealthConnectSource
import com.voltikhealth.app.data.healthconnect.exerciseName
import com.voltikhealth.app.data.repo.HealthUploads
import com.voltikhealth.app.data.repo.RemoteAccountRepository
import com.voltikhealth.app.data.repo.RemoteAlertRepository
import com.voltikhealth.app.data.repo.RemoteCareRepository
import com.voltikhealth.app.data.repo.RemoteCaregiverRepository
import com.voltikhealth.app.data.repo.RemoteCircleRepository
import com.voltikhealth.app.data.repo.RemoteDeviceRepository
import com.voltikhealth.app.data.repo.RemoteDiaryRepository
import com.voltikhealth.app.data.repo.RemoteGlucoseRepository
import com.voltikhealth.app.data.repo.RemoteIrisRepository
import com.voltikhealth.app.data.repo.RemoteMeterRepository
import com.voltikhealth.app.data.repo.RemoteProfessionalRepository
import com.voltikhealth.app.data.repo.RemotePushRepository
import com.voltikhealth.app.data.repo.RemoteReportRepository
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.KeystoreTokenCipher
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.devices.DeviceSyncStore
import com.voltikhealth.app.devices.HealthSync
import com.voltikhealth.app.devices.HealthSyncWorker
import com.voltikhealth.app.devices.MeterStore
import com.voltikhealth.app.devices.MeterSync
import com.voltikhealth.app.devices.MeterUploadWorker
import com.voltikhealth.app.push.FirebaseTokens
import com.voltikhealth.app.push.PushTokens
import com.voltikhealth.app.push.Pushed
import com.voltikhealth.app.system.ConnectivityMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import java.time.Clock

private val Context.voltikStore by preferencesDataStore(name = "voltik")
private val Context.deviceSyncStore by preferencesDataStore(
    name = "voltik_devices",
    // A damaged file goes back to "nothing shared" instead of stopping the app at every launch.
    corruptionHandler = ReplaceFileCorruptionHandler {
        Log.w("HealthSync", "store: corrupted, starting again")
        emptyPreferences()
    },
)

/**
 * Creates the app's long-lived objects once, by hand (no DI framework): the
 * session store, the HTTP client and the repositories. Screens receive only the
 * repositories they need, which keeps them easy to test with fakes.
 */
class AppContainer(
    context: Context,
    apiUrl: String = BuildConfig.API_BASE_URL,
    store: DataStore<Preferences> = context.voltikStore,
    deviceStore: DataStore<Preferences> = context.deviceSyncStore,
    cipher: TokenCipher = KeystoreTokenCipher(),
    val pushTokens: PushTokens = FirebaseTokens(context.applicationContext),
) {
    val appContext: Context = context.applicationContext
    val clock: Clock = Clock.systemDefaultZone()
    val session = SessionStore(store, cipher)
    val connectivity = ConnectivityMonitor(context)

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** Emits when the API answers 401: the token expired or the account was deactivated. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired

    private val _pushed = MutableSharedFlow<Pushed>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** A push said that something changed. Only the open app wants to know: a closed one asks when it opens. */
    val pushed: SharedFlow<Pushed> = _pushed
    fun onPushed(what: Pushed) { _pushed.tryEmit(what) }

    private val api = ApiClient.create(
        baseUrl = apiUrl,
        token = { session.currentToken },
        onUnauthorized = { _sessionExpired.tryEmit(Unit) },
        userAgent = "Voltik-Android/${BuildConfig.VERSION_NAME}",
    )

    private val remoteAccount = RemoteAccountRepository(api, session)

    /** Watches and bands, through Health Connect (DVT-82). Only for the API: the example data has its own devices. */
    val healthSync = HealthSync(
        source = AndroidHealthConnectSource(appContext),
        uploads = HealthUploads(api),
        store = DeviceSyncStore(deviceStore) { Log.w("HealthSync", it) },
        clock = clock,
        inForeground = {
            val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
            process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        },
        signedIn = ::signedInToApi,
        birthDate = { remoteAccount.patient().map { it?.birthDate } },
        exerciseName = { appContext.getString(exerciseName(it)) },
        log = { Log.w("HealthSync", it) },
    )

    /** For work that goes on when the person leaves the screen that started it. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val meterSource = AndroidMeterSource(appContext)

    /** The Bluetooth glucose meter (DVT-82). */
    val meterSync = MeterSync(
        source = meterSource,
        uploads = HealthUploads(api),
        store = MeterStore(deviceStore, KeystoreTokenCipher("voltik_meter_key")) { Log.w("MeterSync", it) },
        clock = clock,
        signedIn = ::signedInToApi,
        sendLater = { MeterUploadWorker.schedule(appContext) },
        log = { Log.w("MeterSync", it) },
    )

    private suspend fun signedInToApi(): Boolean =
        session.session.first()?.let { it.mode == SessionMode.Api && it.isValid(clock.instant()) } == true

    private val remoteCare = RemoteCareRepository(api, clock)

    private val remote = Repositories(
        account = remoteAccount,
        glucose = RemoteGlucoseRepository(api, clock),
        alerts = RemoteAlertRepository(api, clock),
        devices = RemoteDeviceRepository(api, healthSync, meterSync, scope) { HealthSyncWorker.update(appContext, it) },
        meters = RemoteMeterRepository(meterSource, meterSync, scope, clock) { Log.w("MeterSync", it) },
        diary = RemoteDiaryRepository(api, clock),
        reports = RemoteReportRepository(api, remoteCare),
        care = remoteCare,
        iris = RemoteIrisRepository(api),
        circle = RemoteCircleRepository(api, remoteAccount, clock),
        caregiver = RemoteCaregiverRepository(api, clock),
        professional = RemoteProfessionalRepository(api, clock),
        push = RemotePushRepository(api),
    )

    private var demo: Repositories? = null

    fun repositories(mode: SessionMode): Repositories = when (mode) {
        SessionMode.Api -> remote
        SessionMode.Demo -> demo ?: demoRepositories(DemoData(clock)).also { demo = it }
    }

    /** The example data starts fresh on the next demo session. */
    fun forgetDemo() {
        demo = null
    }
}
