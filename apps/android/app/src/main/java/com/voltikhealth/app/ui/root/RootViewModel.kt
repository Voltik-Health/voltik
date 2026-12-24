package com.voltikhealth.app.ui.root

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.data.session.Session
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.devices.HealthSyncWorker
import com.voltikhealth.app.devices.MeterUploadWorker
import com.voltikhealth.app.devices.SyncOutcome
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.push.PushRegistrar
import com.voltikhealth.app.ui.theme.ThemeMode
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the app is, from launch to the main screens. */
sealed interface RootState {
    /** The gradient splash ("Antecipa. Protege. Acompanha.") while the session loads. */
    data object Loading : RootState
    data class SignedOut(val notice: Notice? = null) : RootState
    /** Could not load the account (offline or server down). */
    data class LoadFailed(val error: AppError) : RootState
    data class Onboarding(val user: User, val repos: Repositories) : RootState
    /** Signed in with the API as caregiver, professional, manager or admin only: their API comes later. */
    data class RoleNotAvailable(val user: User) : RootState
    /** [patient] is null for the other profiles (example data only). */
    data class Ready(val user: User, val patient: Patient?, val role: Role, val mode: SessionMode, val repos: Repositories) : RootState
}

enum class Notice { SessionExpired, AccountDeleted }

/** What the signed-in screens may ask of the root (a fake in screenshot tests). */
interface RootActions {
    fun signOut()
    fun setTheme(mode: ThemeMode)
    suspend fun deleteAccount(): Result<Unit>
    fun patientUpdated(patient: Patient)
    fun profileUpdated(user: User, patient: Patient?)
}

/**
 * Decides which part of the app to show. It follows the stored session: no
 * session → sign-in screen; a session → load the account and the patient profile.
 * Sign-in, example data, onboarding, sign-out and account deletion all go through here.
 */
class RootViewModel(private val container: AppContainer) : ViewModel(), RootActions {
    private val _state = MutableStateFlow<RootState>(RootState.Loading)
    val state: StateFlow<RootState> = _state.asStateFlow()

    val theme: StateFlow<ThemeMode> = container.session.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.System)

    /** The system splash waits for the first state, but at most once per launch. */
    var hasShownContent = false
        private set

    private var loadJob: Job? = null
    private val push = PushRegistrar(container)
    private val startedAt = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            container.session.session.distinctUntilChanged { a, b -> a?.mode == b?.mode && a?.token == b?.token && a?.demoRole == b?.demoRole }.collect { onSession(it) }
        }
        viewModelScope.launch {
            hasShownContent = true
        }
        viewModelScope.launch {
            container.sessionExpired.collect {
                // Only expired: the phone keeps getting this person's alerts (SessionStore.clear).
                if (_state.value !is RootState.SignedOut) endSession(Notice.SessionExpired, End.Expired)
            }
        }
    }

    private fun onSession(session: Session?) {
        loadJob?.cancel()
        when {
            session == null -> loadJob = viewModelScope.launch {
                // Also when the stored token can no longer be read, which does not go through endSession.
                stopDevices(forget = false)
                holdSplash()
                if (_state.value !is RootState.SignedOut) _state.value = RootState.SignedOut()
            }
            session.mode == SessionMode.Demo && !BuildConfig.DEMO_ALLOWED -> viewModelScope.launch { container.session.clear() }
            !session.isValid(container.clock.instant()) -> viewModelScope.launch { endSession(Notice.SessionExpired, End.Expired) }
            else -> loadJob = viewModelScope.launch { load(session) }
        }
    }

    /** The gradient splash stays at least a moment at launch, as in the prototype. */
    private suspend fun holdSplash() {
        val left = SPLASH_MS - (System.currentTimeMillis() - startedAt)
        if (left > 0 && _state.value == RootState.Loading) delay(left)
    }

    private suspend fun load(session: Session) {
        if (_state.value !is RootState.SignedOut) _state.value = RootState.Loading
        val mode = session.mode
        val repos = container.repositories(mode)
        val user = repos.account.me().getOrElse { return fail(it) }
        // The choices on this phone belong to one account: someone else starts without them.
        container.session.updatePrefs { p -> if (p.owner == null || p.owner == user.id) p.copy(owner = user.id) else UserPrefs(owner = user.id) }
        val next = when {
            mode == SessionMode.Demo && session.demoRole != Role.Patient -> RootState.Ready(user, null, session.demoRole, mode, repos)
            user.needsOnboarding -> RootState.Onboarding(user, repos)
            ProfileType.Patient !in user.profileTypes -> RootState.RoleNotAvailable(user)
            else -> {
                val patient = repos.account.patient().getOrElse { return fail(it) }
                if (patient == null) RootState.Onboarding(user, repos) else RootState.Ready(user, patient, Role.Patient, mode, repos)
            }
        }
        val startsDevices = mode == SessionMode.Api && next is RootState.Ready
        if (startsDevices) attachDevices(user)
        holdSplash()
        _state.value = next
        if (startsDevices) {
            push.sync() // first: the alerts must not wait for the watch
            syncDevices()
        }
    }

    /** From here on the watch data goes to [user]'s account, if they share it. Before any screen, where they can change it. */
    private suspend fun attachDevices(user: User) {
        try {
            container.meterSync.attach(user.id)
        } catch (e: IOException) {
            Log.w("MeterSync", "store: ${e.javaClass.simpleName}") // the rest works without the meter
        }
        val state = try {
            container.healthSync.attach(user.id)
        } catch (e: IOException) {
            Log.w("HealthSync", "store: ${e.javaClass.simpleName}")
            return // the rest of the app works without the watch
        }
        HealthSyncWorker.update(container.appContext, state)
    }

    private suspend fun stopDevices(forget: Boolean) {
        container.healthSync.detach(forget)
        HealthSyncWorker.cancel(container.appContext)
        container.meterSync.detach(forget)
        MeterUploadWorker.cancel(container.appContext)
    }

    /** Also called each time the app comes to the front, so Início has a fresh heart rate. */
    fun syncDevices() {
        val ready = _state.value as? RootState.Ready ?: return
        if (ready.mode != SessionMode.Api) return
        viewModelScope.launch { container.healthSync.sync() }
        viewModelScope.launch { if (container.meterSync.send() == SyncOutcome.Retry) MeterUploadWorker.schedule(container.appContext) }
    }

    private suspend fun fail(error: Throwable) {
        holdSplash()
        if (error is AppError.SignedOut) endSession(Notice.SessionExpired, End.Expired)
        else _state.value = RootState.LoadFailed(error as? AppError ?: AppError.Server)
    }

    fun retry() {
        viewModelScope.launch { onSession(container.session.session.first()) }
    }

    /** After Credential Manager gave us a Google ID token. */
    suspend fun signInWithGoogle(idToken: String): Result<Unit> =
        container.repositories(SessionMode.Api).account.signInWithGoogle(idToken).map { }

    /** After Microsoft's page gave us an ID token. */
    suspend fun signInWithMicrosoft(idToken: String): Result<Unit> =
        container.repositories(SessionMode.Api).account.signInWithMicrosoft(idToken).map { }

    /** "Explorar com dados de exemplo" (staging only), as the chosen profile. */
    fun startDemo(role: Role) {
        if (!BuildConfig.DEMO_ALLOWED) return
        viewModelScope.launch {
            container.forgetDemo()
            container.session.startDemo(role)
        }
    }

    suspend fun completeOnboarding(patient: NewPatient): Result<Unit> {
        val current = _state.value as? RootState.Onboarding ?: return Result.failure(IllegalStateException())
        return current.repos.account.completeOnboarding(patient).map { created ->
            val user = current.user.copy(profileTypes = current.user.profileTypes + ProfileType.Patient)
            val mode = container.session.session.first()?.mode ?: SessionMode.Api
            if (mode == SessionMode.Api) attachDevices(user)
            _state.value = RootState.Ready(user, created, Role.Patient, mode, current.repos)
            // Not in the caller's scope: the onboarding screen goes away with the line above.
            if (mode == SessionMode.Api) viewModelScope.launch {
                push.sync()
                syncDevices()
            }
        }
    }

    /** The target range changed in the profile: the home screen and charts follow it. */
    override fun patientUpdated(patient: Patient) {
        _state.update { s -> if (s is RootState.Ready) s.copy(patient = patient) else s }
    }

    override fun profileUpdated(user: User, patient: Patient?) {
        _state.update { s -> if (s is RootState.Ready) s.copy(user = user, patient = patient ?: s.patient) else s }
    }

    override fun signOut() {
        viewModelScope.launch { endSession(null, End.SignedOut) }
    }

    /** GDPR erasure (DELETE /v1/me). The session ends only if the API accepted it. */
    override suspend fun deleteAccount(): Result<Unit> {
        val ready = _state.value as? RootState.Ready ?: return Result.failure(IllegalStateException())
        return ready.repos.account.deleteAccount().onSuccess { endSession(Notice.AccountDeleted, End.AccountDeleted) }
    }

    override fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { container.session.setTheme(mode) }
    }

    /** Why a session ends, which decides what happens to this phone's alerts. */
    private enum class End { SignedOut, AccountDeleted, Expired }

    private suspend fun endSession(notice: Notice?, why: End) {
        val wasApi = container.session.session.first()?.mode == SessionMode.Api
        // First of all: no upload may still be running when the next person signs in.
        stopDevices(forget = wasApi && why != End.Expired)
        when (why) {
            // The session still works: tell the API, then delete the FCM token too.
            End.SignedOut -> if (wasApi) push.forgetPhone(tellApi = true)
            // The account is gone, so the API can't be told: deleting the FCM token is enough.
            End.AccountDeleted -> push.forgetPhone(tellApi = false)
            End.Expired -> Unit
        }
        // What was on the way for this person must not reach the next one: the reminder to measure and what is in the shade.
        if (why != End.Expired) {
            Notifications.clearAll(container.appContext)
            container.session.updatePrefs { it.copy(recheckAt = null) }
        }
        _state.update { RootState.SignedOut(notice) }
        container.session.clear(keepAlerts = why == End.Expired)
        container.forgetDemo()
    }

    private companion object {
        const val SPLASH_MS = 1200L
    }
}
