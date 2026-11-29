package com.voltikhealth.app.ui.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.data.session.Session
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.push.PushRegistrar
import com.voltikhealth.app.ui.theme.ThemeMode
import kotlinx.coroutines.Job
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
    data object Loading : RootState
    data class SignedOut(val notice: Notice? = null) : RootState
    /** Could not load the account (offline or server down). */
    data class LoadFailed(val error: AppError) : RootState
    data class Onboarding(val user: User, val repos: Repositories) : RootState
    /** Signed in as caregiver or professional only: those come later, on the web portal first. */
    data class RoleNotAvailable(val user: User) : RootState
    data class Ready(val user: User, val patient: Patient, val mode: SessionMode, val repos: Repositories) : RootState
}

enum class Notice { SessionExpired, AccountDeleted }

/**
 * Decides which part of the app to show. It follows the stored session: no
 * session → welcome screen; a session → load the account and the patient profile.
 * Sign-in, demo, onboarding, sign-out and account deletion all go through here.
 */
class RootViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<RootState>(RootState.Loading)
    val state: StateFlow<RootState> = _state.asStateFlow()

    val theme: StateFlow<ThemeMode> = container.session.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.System)

    /** The splash screen waits for the first state, but at most once per launch. */
    var hasShownContent = false
        private set

    private var loadJob: Job? = null
    private val push = PushRegistrar(container)

    init {
        viewModelScope.launch {
            container.session.session.distinctUntilChanged { a, b -> a?.mode == b?.mode && a?.token == b?.token }.collect { onSession(it) }
        }
        viewModelScope.launch {
            _state.first { it != RootState.Loading }
            hasShownContent = true
        }
        viewModelScope.launch {
            container.sessionExpired.collect {
                if (_state.value !is RootState.SignedOut) endSession(Notice.SessionExpired, unregisterPush = false)
            }
        }
    }

    private fun onSession(session: Session?) {
        loadJob?.cancel()
        when {
            session == null -> if (_state.value !is RootState.SignedOut) _state.value = RootState.SignedOut()
            session.mode == SessionMode.Demo && !BuildConfig.DEMO_ALLOWED -> viewModelScope.launch { container.session.clear() }
            !session.isValid(container.clock.instant()) -> viewModelScope.launch { endSession(Notice.SessionExpired, unregisterPush = false) }
            else -> loadJob = viewModelScope.launch { load(session.mode) }
        }
    }

    private suspend fun load(mode: SessionMode) {
        _state.value = RootState.Loading
        val repos = container.repositories(mode)
        val user = repos.account.me().getOrElse { return fail(it) }
        _state.value = when {
            user.needsOnboarding -> RootState.Onboarding(user, repos)
            ProfileType.Patient !in user.profileTypes -> RootState.RoleNotAvailable(user)
            else -> {
                val patient = repos.account.patient().getOrElse { return fail(it) }
                if (patient == null) RootState.Onboarding(user, repos) else RootState.Ready(user, patient, mode, repos)
            }
        }
        if (mode == SessionMode.Api && _state.value is RootState.Ready) push.sync()
    }

    private suspend fun fail(error: Throwable) {
        if (error is AppError.SignedOut) endSession(Notice.SessionExpired, unregisterPush = false)
        else _state.value = RootState.LoadFailed(error as? AppError ?: AppError.Server)
    }

    fun retry() {
        viewModelScope.launch { onSession(container.session.session.first()) }
    }

    /** After Credential Manager gave us a Google ID token. */
    suspend fun signInWithGoogle(idToken: String): Result<Unit> =
        container.repositories(SessionMode.Api).account.signInWithGoogle(idToken).map { }

    fun startDemo() {
        if (!BuildConfig.DEMO_ALLOWED) return
        viewModelScope.launch { container.session.startDemo() }
    }

    suspend fun completeOnboarding(patient: NewPatient): Result<Unit> {
        val current = _state.value as? RootState.Onboarding ?: return Result.failure(IllegalStateException())
        return current.repos.account.completeOnboarding(patient).map { created ->
            val user = current.user.copy(profileTypes = current.user.profileTypes + ProfileType.Patient)
            val mode = container.session.session.first()?.mode ?: SessionMode.Api
            _state.value = RootState.Ready(user, created, mode, current.repos)
            if (mode == SessionMode.Api) push.sync()
        }
    }

    fun signOut() {
        viewModelScope.launch { endSession(null, unregisterPush = true) }
    }

    /** GDPR erasure (DELETE /v1/me). The session ends only if the API accepted it. */
    suspend fun deleteAccount(): Result<Unit> {
        val ready = _state.value as? RootState.Ready ?: return Result.failure(IllegalStateException())
        return ready.repos.account.deleteAccount().onSuccess { endSession(Notice.AccountDeleted, unregisterPush = false) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { container.session.setTheme(mode) }
    }

    private suspend fun endSession(notice: Notice?, unregisterPush: Boolean) {
        if (unregisterPush) push.unregister()
        _state.update { RootState.SignedOut(notice) }
        container.session.clear()
        container.forgetDemo()
    }
}
