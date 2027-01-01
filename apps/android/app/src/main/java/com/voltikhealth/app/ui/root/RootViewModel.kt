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
import com.voltikhealth.app.domain.DexcomAnswer
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.push.CareNotice
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.push.OpenAlert
import com.voltikhealth.app.push.PushRegistrar
import com.voltikhealth.app.push.Pushed
import com.voltikhealth.app.ui.patient.withContacts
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
    /**
     * An account with nothing to open yet: is it for the person's own diabetes, for someone they care
     * for, or for their patients? [start] is what "Criar conta" already said. [lost]: they followed
     * someone until now, and no longer do.
     */
    data class ChooseProfile(val user: User, val repos: Repositories, val start: SignupChoice? = null, val lost: Boolean = false) : RootState
    /** The first questions of a patient. [code]: of a company, typed at sign-up. [back]: what was open before. */
    data class Onboarding(val user: User, val repos: Repositories, val code: String = "", val back: RootState) : RootState
    /** Several profiles, and none chosen on this phone yet (UC007). */
    data class PickRole(val ready: Ready) : RootState

    /**
     * The app of one of the account's profiles. [patient] is the person's own, also when they are
     * looking at someone else; null for who has none. [open]: a screen to open now, asked from
     * outside the screens. [requests] is the same while the session lasts, whatever the profile.
     */
    data class Ready(
        val user: User, val patient: Patient?, val role: Role, val mode: SessionMode, val repos: Repositories,
        val open: Any? = null, val requests: ShellRequests = ShellRequests(),
    ) : RootState {
        /** What this account can change to. Without the limits of the patient profile the person's own values are not shown. */
        val roles: List<Role> get() = if (mode == SessionMode.Demo) listOf(role) else user.roles.filter { it != Role.Patient || patient != null }
    }
}

enum class Notice { SessionExpired, AccountDeleted }

/** "Criar conta": what the account is for, with the code of a company (patient) or of an invitation (caregiver). */
data class SignupChoice(val role: Role, val code: String = "")

/** What the signed-in screens may ask of the root (a fake in screenshot tests). */
interface RootActions {
    fun signOut()
    fun setTheme(mode: ThemeMode)
    suspend fun deleteAccount(): Result<Unit>
    fun patientUpdated(patient: Patient)
    fun profileUpdated(user: User, patient: Patient?)
    /** Another profile of the account, on the screen [open]. [remember]: it is also what opens the next time. */
    fun switchRole(role: Role, open: Any? = null, remember: Boolean = true)
    /** The first questions, for someone who already uses the app to follow others. */
    fun startPatientProfile()
    /** [who] is followed from now on. */
    fun joined(who: JoinedPatient)
    /** Asks which profiles the account has now: they change with who follows whom. */
    fun refreshAccount()
    /** The same, and opens the profile that was not here before, if there is one (true). Fails without an answer. */
    suspend fun openNewProfile(): Result<Boolean>
    /** What [RootState.Ready.open] asked for is on screen. */
    fun opened()
}

/**
 * Decides which part of the app to show. It follows the stored session: no
 * session → sign-in screen; a session → load the account, its patient profile and
 * the profile it opens as (UC007). Sign-in, example data, onboarding, changing
 * profile, a tapped notification, sign-out and account deletion all go through here.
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
    /** What "Criar conta" said, until the new account loads. */
    private var signup: SignupChoice? = null
    /** A tapped notification, until there is an account to open it in. */
    private var tapped: OpenAlert? = null
    /** The answer of Dexcom, until the account is loaded: Android may have closed the app meanwhile. */
    private var dexcom: DexcomAnswer? = null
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
        viewModelScope.launch {
            container.pushed.collect {
                if (it == Pushed.CareTeam) refreshAccount()
                _state.value.ready()?.requests?.changed()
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
        // Also for who has no profile yet: until the API knows, the alerts of the account before still come to this phone.
        if (mode == SessionMode.Api) viewModelScope.launch { push.sync() }
        // The choices on this phone belong to one account: someone else starts without them.
        val before = container.session.prefs.first().owner
        if (before != null && before != user.id) { tapped = null; dexcom = null }
        container.session.updatePrefs { p -> if (p.owner == null || p.owner == user.id) p.copy(owner = user.id) else UserPrefs(owner = user.id) }
        val demoAs = session.demoRole.takeIf { mode == SessionMode.Demo }
        val patient = if (Role.Patient == demoAs || demoAs == null && Role.Patient in user.roles) repos.account.patient().getOrElse { return fail(it) } else null
        val choice = signup
        // "Criar conta" says that it accepts the terms; who has diabetes accepts them with the questions. If it fails, they are accepted with the code.
        if (choice != null && choice.role != Role.Patient && user.roles.isEmpty()) repos.account.acceptTerms()
        signup = null
        val account = RootState.Ready(user, patient, demoAs ?: Role.Patient, mode, repos)
        val next = if (demoAs != null) account else firstScreen(account, container.session.prefs.first().role, choice)
        val ready = next.ready()
        if (ready != null) keep(ready, role = ready.role.takeIf { next is RootState.Ready })
        if (ready?.patient != null && mode == SessionMode.Api) attachDevices(user)
        holdSplash()
        _state.value = withDexcom(opening(next))
        if (ready != null) startWork(ready)
    }

    /** What [account] opens on. [saved]: the profile last used on this phone. */
    private fun firstScreen(account: RootState.Ready, saved: Role?, choice: SignupChoice?): RootState {
        val roles = account.roles
        val usual = when {
            roles.isEmpty() -> RootState.ChooseProfile(account.user, account.repos, choice, lost = choice == null && saved == Role.Caregiver)
            choice != null && choice.role in roles -> account.copy(role = choice.role, open = askedAtSignup(choice, roles))
            // A profile that is gone is not asked about: the first one of the account opens (UC007 A1).
            saved != null || roles.size == 1 -> account.copy(role = saved?.takeIf { it in roles } ?: roles.first(), open = askedAtSignup(choice, roles))
            else -> RootState.PickRole(account.copy(role = roles.first(), open = askedAtSignup(choice, roles)))
        }
        val questions = account.patient == null && (choice?.role == Role.Patient || Role.Patient in account.user.roles)
        return if (questions) RootState.Onboarding(account.user, account.repos, choice?.code.orEmpty(), usual) else usual
    }

    /** "Criar conta" with an account that already exists: the code still counts. */
    private fun askedAtSignup(choice: SignupChoice?, roles: List<Role>): Any? = when {
        choice == null -> null
        choice.role == Role.Patient && choice.code.isNotBlank() -> SubscriptionRoute(choice.code)
        choice.role == Role.Caregiver && (choice.code.isNotBlank() || Role.Caregiver !in roles) -> JoinRoute(choice.code.ifBlank { null })
        else -> null
    }

    /** The account behind a state, for who already has a profile to open. */
    private fun RootState.ready(): RootState.Ready? = when (this) {
        is RootState.Ready -> this
        is RootState.PickRole -> ready
        is RootState.Onboarding -> back.ready()
        else -> null
    }

    /** The account behind a state, for who has none yet. */
    private fun RootState.choosing(): RootState.ChooseProfile? = when (this) {
        is RootState.ChooseProfile -> this
        is RootState.Onboarding -> back.choosing()
        else -> null
    }

    /** What the phone has to know with the app closed: whose alert a push is about, and what to open next time ([role]; null leaves it). */
    private suspend fun keep(account: RootState.Ready, role: Role?) = container.session.updatePrefs { p ->
        if (p.owner == account.user.id) p.copy(role = role ?: p.role, patientId = account.patient?.id?.ifEmpty { null }) else p
    }

    /** What goes on behind the screens, for the person's own diabetes: the watch, the meter and who to call. */
    private suspend fun startWork(account: RootState.Ready) {
        if (account.mode != SessionMode.Api || account.patient == null) return
        syncDevices()
        // Calling someone in a low must not need the internet.
        account.repos.circle.emergencyContacts().onSuccess { list ->
            container.session.updatePrefs { p -> if (p.owner == account.user.id) p.withContacts(list) else p }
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
        val ready = _state.value.ready() ?: return
        if (ready.mode != SessionMode.Api || ready.patient == null) return
        viewModelScope.launch { container.healthSync.sync() }
        viewModelScope.launch { if (container.meterSync.send() == SyncOutcome.Retry) MeterUploadWorker.schedule(container.appContext) }
    }

    private suspend fun fail(error: Throwable) {
        holdSplash()
        if (error is AppError.SignedOut) endSession(Notice.SessionExpired, End.Expired)
        else _state.value = RootState.LoadFailed(error as? AppError ?: AppError.Server)
    }

    fun retry() {
        _state.value = RootState.Loading
        viewModelScope.launch { onSession(container.session.session.first()) }
    }

    /** A provider was touched, in "Criar conta" with [choice] or in "Entrar". */
    fun signingIn(choice: SignupChoice?) {
        signup = choice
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
        signup = null
        viewModelScope.launch {
            container.forgetDemo()
            container.session.startDemo(role)
        }
    }

    suspend fun completeOnboarding(patient: NewPatient): Result<Unit> {
        val current = _state.value as? RootState.Onboarding ?: return Result.failure(IllegalStateException())
        return current.repos.account.completeOnboarding(patient).map { created ->
            val user = current.user.copy(profileTypes = current.user.profileTypes + ProfileType.Patient)
            attachDevices(user)
            open(
                RootState.Ready(
                    user, created, Role.Patient, SessionMode.Api, current.repos,
                    open = current.code.ifBlank { null }?.let(::SubscriptionRoute), requests = current.back.ready()?.requests ?: ShellRequests(),
                ),
            )
        }
    }

    /** "Voltar" on the first of the questions. */
    fun leaveOnboarding() {
        _state.update { s -> if (s is RootState.Onboarding) s.back else s }
    }

    /** From [RootState.ChooseProfile]: the person has diabetes. */
    fun startOnboarding() {
        _state.update { s ->
            if (s !is RootState.ChooseProfile) return@update s
            val start = s.start?.takeIf { it.role == Role.Patient } ?: SignupChoice(Role.Patient)
            RootState.Onboarding(s.user, s.repos, start.code, back = s.copy(start = start))
        }
    }

    /** From [RootState.ChooseProfile]: the [code] someone sent. Going on accepts the terms, which come first. */
    suspend fun joinFirst(code: String): Result<JoinedPatient> {
        val current = _state.value as? RootState.ChooseProfile ?: return Result.failure(IllegalStateException())
        val account = current.repos.account
        account.acceptTerms().onFailure { return Result.failure(it) }
        return account.acceptInvite(code).onSuccess { who ->
            // They may have signed out while the answer was on its way.
            if (_state.value.choosing()?.user?.id == current.user.id) {
                open(RootState.Ready(current.user.following(who), null, who.role, SessionMode.Api, current.repos, who.page))
            }
        }
    }

    /**
     * From [RootState.ChooseProfile]: whether the account has a profile by now, and then it opens. The
     * Voltik team activated the professional one, or a code had worked and only its answer got lost.
     */
    suspend fun checkProfile(): Result<Boolean> {
        val current = _state.value as? RootState.ChooseProfile ?: return Result.failure(IllegalStateException())
        current.repos.account.acceptTerms().onFailure { return Result.failure(it) }
        return openNewProfile()
    }

    /** The first profile of an account, just made. */
    private fun open(ready: RootState.Ready) {
        _state.value = ready
        // Not in the caller's scope: the screen that asked goes away with the line above.
        viewModelScope.launch {
            keep(ready, ready.role)
            push.sync() // again: this account has alerts from now on, and at sign-in it may have failed
            startWork(ready)
        }
    }

    override fun startPatientProfile() {
        _state.update { s -> if (s is RootState.Ready && s.patient == null) RootState.Onboarding(s.user, s.repos, back = s) else s }
    }

    override fun switchRole(role: Role, open: Any?, remember: Boolean) {
        val ready = _state.value.ready()?.takeIf { role in it.roles } ?: return
        _state.value = ready.copy(role = role, open = open ?: ready.open)
        if (remember) viewModelScope.launch { keep(ready, role) }
    }

    /** Someone who only had another profile gets the one for [who], open on them. What opens the next time stays. */
    override fun joined(who: JoinedPatient) {
        _state.update { s ->
            if (s !is RootState.Ready) return@update s
            val ready = s.copy(user = s.user.following(who))
            if (s.role == who.role) ready else ready.copy(role = who.role, open = who.page)
        }
    }

    private fun User.following(who: JoinedPatient) =
        copy(profileTypes = profileTypes + if (who.role == Role.Professional) ProfileType.HealthProfessional else ProfileType.Caregiver)

    private val JoinedPatient.page: Any get() = if (role == Role.Professional) PatientFileRoute(patientId) else FollowedPersonRoute(patientId)

    override fun refreshAccount() {
        viewModelScope.launch { askAccount() }
    }

    /**
     * Fails without an answer, which leaves everything as it was. Following no one any more takes
     * that profile away; the first one of the account opens (UC007 A1).
     */
    private suspend fun askAccount(): Result<Unit> {
        val asked = _state.value.ready()?.takeIf { it.mode == SessionMode.Api } ?: return Result.success(Unit)
        return asked.repos.account.me().map { user ->
            val s = _state.value
            // The person may have changed the screen meanwhile, or the account.
            val ready = (if (s is RootState.PickRole) s.ready else s as? RootState.Ready)?.takeIf { it.user.id == user.id }?.copy(user = user) ?: return@map
            when {
                ready.roles.isEmpty() -> _state.value = RootState.ChooseProfile(user, ready.repos, lost = ready.role == Role.Caregiver)
                s is RootState.PickRole && ready.roles.size > 1 -> _state.value = RootState.PickRole(ready.copy(role = ready.roles.first()))
                s is RootState.Ready && ready.role in ready.roles -> _state.value = ready
                else -> switchTo(ready, ready.roles.first())
            }
        }
    }

    override suspend fun openNewProfile(): Result<Boolean> {
        val before = _state.value
        val none = before.choosing()
        if (none != null) return none.repos.account.me().map { user ->
            (_state.value == before && user.roles.any { it !in none.user.roles }).also { if (it) retry() }
        }
        return askAccount().map {
            val now = _state.value as? RootState.Ready ?: return@map false
            val new = now.roles.firstOrNull { it !in before.ready()?.roles.orEmpty() } ?: return@map false
            _state.value = now.copy(role = new, open = null)
            true
        }
    }

    private suspend fun switchTo(ready: RootState.Ready, role: Role) {
        _state.value = ready.copy(role = role, open = null)
        keep(ready, role)
    }

    override fun opened() {
        _state.update { s -> if (s is RootState.Ready) s.copy(open = null) else s }
    }

    /** A notification was tapped. The account may still be loading, or signed out. */
    fun openAlert(alert: OpenAlert) {
        tapped = alert
        _state.value = opening(_state.value, last = false)
        if (tapped == null || !_state.value.known) return
        // The profile it belongs to is not here. The account may have it by now: a code used on another phone.
        viewModelScope.launch {
            val asked = openNewProfile()
            // Only expired: it opens once they sign in again.
            if (asked.exceptionOrNull() !is AppError.SignedOut) _state.value = opening(_state.value)
        }
    }

    /** The browser came back from the Dexcom sign-in. */
    fun openDexcom(answer: DexcomAnswer) {
        dexcom = answer
        _state.value = withDexcom(_state.value)
    }

    /** [state] in "Dispositivos", which connects the account. It is the patient's own, whatever profile was open. */
    private fun withDexcom(state: RootState): RootState {
        val answer = dexcom ?: return state
        val ready = state.ready() ?: return state
        dexcom = null
        if (Role.Patient !in ready.roles) return state
        ready.requests.dexcom = answer
        return ready.copy(role = Role.Patient, open = DevicesRoute)
    }

    /** Whether the account behind the state is known: an alert can open, or not be for it. */
    private val RootState.known: Boolean get() = ready() != null || choosing() != null

    /**
     * [state] with the tapped alert open, in the profile it belongs to: the person's own values, or
     * whoever they follow. What the app opens as the next time does not change. An alert for none of
     * the profiles waits until the account was asked for them again, and with [last] it is forgotten.
     */
    private fun opening(state: RootState, last: Boolean = true): RootState {
        val alert = tapped ?: return state
        if (!state.known) return state
        val ready = state.ready()
        val roles = ready?.roles.orEmpty()
        val mine = alert.personId == null || alert.personId == ready?.patient?.id
        val opened = when {
            // Messages and appointments (DVT-89): one person can be the patient of one and the professional of another.
            CareNotice.isOne(alert.alertId) -> {
                val role = if (alert.alertId.startsWith(CareNotice.PRO)) Role.Professional else Role.Patient
                if (role in roles) ready?.copy(role = role, open = careRoute(alert.alertId)) else null
            }
            mine && Role.Patient in roles -> ready?.copy(role = Role.Patient, open = if (alert.alertId == Notifications.RECHECK_ID) RecheckRoute else AlertsRoute)
            Role.Caregiver !in roles -> null
            alert.personId == null -> ready?.copy(role = Role.Caregiver, open = CaregiverAlertsRoute)
            else -> ready?.copy(role = Role.Caregiver, open = FollowedPersonRoute(alert.personId))
        }
        if (opened != null || last) tapped = null
        return opened ?: state
    }

    /** The conversation of a message, or "Médico" for an appointment that changed. For the professional, the tab of each. */
    private fun careRoute(id: String): Any = when {
        id.startsWith(CareNotice.PRO + CareNotice.CHAT) -> MessagesRoute
        id.startsWith(CareNotice.PRO) -> AgendaRoute
        id.startsWith(CareNotice.CHAT) -> ThreadRoute(id.removePrefix(CareNotice.CHAT))
        else -> DoctorRoute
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
        signup = null
        // Only expired: the alert opens once they sign in again.
        if (why != End.Expired) { tapped = null; dexcom = null }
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
