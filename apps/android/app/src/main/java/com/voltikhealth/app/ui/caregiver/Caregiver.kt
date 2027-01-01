package com.voltikhealth.app.ui.caregiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.codeNotFound
import com.voltikhealth.app.data.repo.toAlertItem
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.FollowedAlert
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.ForecastAdvice
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.domain.firstWhoNeeds
import com.voltikhealth.app.ui.common.AlertRow
import com.voltikhealth.app.ui.common.NotificationsOffNote
import com.voltikhealth.app.ui.common.StateChip
import com.voltikhealth.app.ui.common.ToSee
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.rememberCanNotify
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Beside
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ButtonRow
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.LIST_REFRESH_MS
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.NotUpdated
import com.voltikhealth.app.ui.kit.OnOpen
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.TOO_MANY
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.rememberClock
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.trendIcon
import com.voltikhealth.app.ui.kit.trendText
import com.voltikhealth.app.ui.patient.OfflineStripIfNeeded
import com.voltikhealth.app.ui.patient.Toggle
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonWarningsRoute
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.root.personFor
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** How often "há 2 min" is worked out again. */
internal const val TICK_MS = 30_000L

/** "Família": answers first what a caregiver wants to know (is everyone fine?), then who needs a look, one tap away. */
@Composable
fun FollowedScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version, keepLast = env.clock) { env.repos.caregiver.followed() }
    RefreshEvery(LIST_REFRESH_MS, env.online) { load.refresh() }
    val now = rememberClock(env.clock, TICK_MS)
    val me = personFor(env.ready)
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.home_hello, firstName(me.name))) { Avatar(me.initials, onClick = { env.tab(SimpleProfileRoute) }, label = s(R.string.a11y_profile)) }
        OfflineStripIfNeeded()
        ScrollBody {
            NotificationsOffNote(Modifier.padding(bottom = 14.dp))
            Loaded(load) { people ->
                val upToDate = load.upToDate(now)
                NotUpdated(load.since, now, Modifier.padding(bottom = 14.dp))
                headline(people, now, upToDate)?.let { Display(it, 24, Modifier.padding(bottom = 14.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite }) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    people.firstWhoNeeds(now).forEach { p -> key(p.id) { PersonCard(p, now, upToDate) } }
                    VButton(if (people.isEmpty()) s(R.string.join_title) else s(R.string.follow_more), { env.go(JoinRoute()) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
                }
            }
        }
    }
}

/**
 * "Está tudo bem" only when it is known: not without recent values, nor for who shares only the
 * alerts. Null when the list is not [upToDate]: that nothing is wrong was only true back then.
 */
@Composable
private fun headline(people: List<FollowedPerson>, now: Instant, upToDate: Boolean): String? {
    val look = people.filter { it.needsLook(now) }
    val silent = people.filter { it.isSilent(now) }
    fun names(list: List<FollowedPerson>) = list.joinToString(", ") { it.shortName }
    return when {
        people.isEmpty() -> s(R.string.family_none)
        look.isNotEmpty() -> s(R.string.family_look, names(look))
        silent.isNotEmpty() -> s(R.string.family_silent, names(silent))
        !upToDate -> null
        people.any { !it.seesValues } -> s(R.string.family_no_alerts)
        people.size == 1 -> s(R.string.family_ok_one)
        people.size == 2 -> s(R.string.family_ok_two)
        else -> s(R.string.family_ok)
    }
}

@Composable
private fun PersonCard(p: FollowedPerson, now: Instant, upToDate: Boolean) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val latest = p.latest.takeIf { p.seesValues }
    val status = latest?.statusAt(now)
    VCard(padding = 16.dp) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { env.go(FollowedPersonRoute(p.id)) }.semantics(mergeDescendants = true) { }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(p.initials, 50.dp)
                Beside(
                    side = {
                        if (latest != null) Column(horizontalAlignment = Alignment.End) {
                            Display(
                                glucoseNumber(latest.valueMgDl), 28,
                                color = when (status) { GlucoseStatus.InRange -> c.textPrimary; GlucoseStatus.Stale -> c.textMuted; GlucoseStatus.High, GlucoseStatus.CriticalHigh -> c.high.fg; else -> c.low.fg },
                            )
                            // The trend of an old value says nothing about now.
                            if (status != GlucoseStatus.Stale) trendText(latest.trend)?.let { t ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) { Icon(trendIcon(latest.trend), null, Modifier.size(15.dp), tint = c.textMuted); Muted(t, size = 14) }
                            }
                        }
                    },
                    Modifier.weight(1f),
                ) {
                    Display(p.shortName, 19)
                    if (p.summary.isNotEmpty()) Muted(p.summary)
                    // The chip of an old value says its age already.
                    if (latest != null && status != GlucoseStatus.Stale) Muted(s(R.string.followed_synced, ago(latest.measuredAt, now)), size = 14)
                    else if (!p.seesValues) Muted(s(R.string.can_alerts), size = 14)
                }
            }
            if (p.seesValues || p.pending > 0 || upToDate) ChipRow(Modifier.padding(top = 10.dp)) {
                if (p.seesValues) StateChip(status ?: GlucoseStatus.Stale, if (p.atRisk) ForecastAdvice.MayDrop else null, latest?.measuredAt, now)
                if (p.pending > 0) ToSee(p.pending, p.pendingCritical > 0)
                else if (!p.seesValues) Chip(s(R.string.alerts_to_see_none), ChipKind.Plain, icon = VoltikIcons.Check)
            }
        }
        if (p.phone != null || p.threadId != null) ButtonRow(Modifier.padding(top = 12.dp)) {
            p.phone?.let { VButton(s(R.string.call), { dial(context, it) }, small = true, icon = VoltikIcons.Phone) }
            p.threadId?.let { VButton(s(R.string.pro_message), { env.go(ThreadRoute(it)) }, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Msg) }
        }
    }
}

/** The caregiver's alerts about one person. A very low or a very high glucose always rings. */
@Composable
fun PersonWarningsScreen(id: String) {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) { env.repos.caregiver.followed() }
    val p = load.value?.firstOrNull { it.id == id }
    val can = rememberCanNotify()
    val low = "$id:low"
    Page(s(R.string.warnings_title), { env.back() }, subtitle = p?.shortName) {
        NotificationsOffNote(Modifier.padding(bottom = 14.dp))
        if (p?.fromDexcom == true) Note(VoltikIcons.Info, s(R.string.person_dexcom, p.shortName), Modifier.padding(bottom = 14.dp))
        VList {
            row { Li(s(R.string.warn_critical_family), if (can) s(R.string.always_rings) else s(R.string.warn_critical_off), lead = { LeadIcon(VoltikIcons.Warn) }) { if (can) Tag(s(R.string.always)) } }
            row { Toggle(VoltikIcons.ArrowDR, s(R.string.warn_falling), null, low !in env.prefs.followedOff) { on -> env.updatePrefs { it.copy(followedOff = if (on) it.followedOff - low else it.followedOff + low) } } }
        }
    }
}

private data class FamilyAlerts(val people: List<FollowedPerson>, val alerts: List<FollowedAlert>)

private const val ALERTS_EACH = 5

/** "Alertas" of the caregiver: each person apart, so it is never in doubt whose alert it is. Whoever has one still to see comes first. */
@Composable
fun CaregiverAlertsScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version, keepLast = env.clock) {
        coroutineScope {
            val people = async { env.repos.caregiver.followed() }
            val alerts = async { env.repos.caregiver.alerts() }
            runCatching { FamilyAlerts(people.await().getOrThrow(), alerts.await().getOrThrow()) }
        }
    }
    RefreshEvery(LIST_REFRESH_MS, env.online) { load.refresh() }
    val now = rememberClock(env.clock, TICK_MS)
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.alerts_title))
        OfflineStripIfNeeded()
        ScrollBody {
            NotificationsOffNote(Modifier.padding(bottom = 14.dp))
            Loaded(load) { (people, alerts) ->
                NotUpdated(load.since, now, Modifier.padding(bottom = 14.dp))
                if (people.isEmpty()) {
                    Display(s(R.string.family_none), 24, Modifier.padding(bottom = 14.dp).semantics { heading() })
                    VButton(s(R.string.join_title), { env.go(JoinRoute()) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
                }
                val each = alerts.groupBy({ it.personId }, { it.alert })
                people.sortedWith(compareByDescending<FollowedPerson> { each[it.id].orEmpty().any { a -> a.pending } }.thenByDescending { each[it.id]?.maxOf { a -> a.triggeredAt } ?: Instant.MIN }).forEachIndexed { place, p ->
                    key(p.id) {
                        val list = each[p.id].orEmpty().sortedWith(compareByDescending<Alert> { it.pending }.thenByDescending { it.triggeredAt })
                        var all by rememberSaveable { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth().padding(top = if (place == 0) 0.dp else 24.dp, bottom = 10.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { env.go(FollowedPersonRoute(p.id)) }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(p.initials, 40.dp)
                            Display(p.shortName, 20, Modifier.weight(1f).semantics { heading() })
                            Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = VoltikTheme.colors.textMuted)
                        }
                        VList(empty = { ListEmpty(s(if (load.upToDate(now)) R.string.alerts_empty else R.string.alerts_empty_until)) }) {
                            (if (all) list else list.take(ALERTS_EACH)).forEach { a ->
                                val tag: (@Composable RowScope.() -> Unit)? =
                                    if (a.pending) ({ Chip(s(R.string.alerts_open), if (a.severity == AlertSeverity.Critical) ChipKind.Risk else ChipKind.Warn, compact = true) }) else null
                                row { AlertRow(a.toAlertItem(), onClick = { env.go(FollowedPersonRoute(p.id)) }, tag) }
                            }
                        }
                        if (!all && list.size > ALERTS_EACH) VButton(s(R.string.pro_all_alerts, list.size), { all = true }, Modifier.padding(top = 6.dp), variant = BtnVariant.Ghost, full = true, small = true)
                        VButton(s(R.string.my_warnings), { env.go(PersonWarningsRoute(p.id)) }, Modifier.padding(top = 6.dp), variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Bell)
                    }
                }
            }
        }
    }
}

/**
 * A code on its way to the API. It lives in a ViewModel, not in the screen, so that turning the
 * phone does not lose the answer: a code works once, and the next try would say that it is wrong.
 */
class JoinViewModel : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Throwable?>(null)
        private set
    /** Who is followed from now on, until the screen says it. */
    var joined by mutableStateOf<JoinedPatient?>(null)
        private set
    /** The code did not work, but an earlier try with it had no answer: the API may have accepted it then. */
    var maybeUsed by mutableStateOf(false)
        private set
    private var unanswered: String? = null

    /**
     * [accept]s the code. Before saying that it is wrong, [newProfile] asks whether the account has
     * a profile that was not here, and opens it (true): the code had worked already.
     */
    fun join(code: String, accept: suspend (String) -> Result<JoinedPatient>, newProfile: suspend () -> Result<Boolean>) {
        if (busy) return
        clear()
        busy = true
        viewModelScope.launch {
            accept(code).onSuccess { joined = it }.onFailure { e ->
                if (e is AppError.Offline || e is AppError.Server) unanswered = code
                if (!e.codeNotFound) problem = e
                else newProfile().onSuccess { opened -> if (!opened) { maybeUsed = code == unanswered; problem = e } }.onFailure { problem = it }
            }
            busy = false
        }
    }

    fun clear() { problem = null; joined = null; maybeUsed = false }
}

/** What to do about a code that did not work. The API never says whether it is wrong, used or out of date. */
@Composable
fun codeProblem(e: Throwable): String = when {
    e is AppError.Rejected && e.code == "self_link" -> s(R.string.join_own)
    e is AppError.Rejected && e.code == "document_outdated" -> s(R.string.onboarding_error_outdated)
    e is AppError.Rejected && e.status == TOO_MANY -> s(R.string.join_many)
    e is AppError.Rejected -> s(R.string.join_wrong)
    e is AppError.Offline -> s(R.string.join_offline)
    else -> s(R.string.error_server_body)
}

/** As people type it: in capitals, with the spaces and dashes they like. The API leaves those out. */
fun typedCode(typed: String, max: Int): String = typed.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(max)

/** An invitation has 8 letters and digits; the field takes some more, for the spaces. */
const val INVITE_LENGTH = 8
const val INVITE_MAX = 20

/**
 * Starts to follow someone with the code they sent: a relative, or a patient for a health
 * professional. [first] was typed at sign-up: it is used once, as soon as this opens.
 */
@Composable
fun JoinScreen(first: String? = null) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    val pro = env.role == UserRole.Professional
    val use = viewModel<JoinViewModel>()
    var code by rememberSaveable { mutableStateOf(first.orEmpty()) }
    fun join() = use.join(code, env.repos.account::acceptInvite, env.root::openNewProfile)
    OnOpen(!first.isNullOrBlank()) { join() }
    LaunchedEffect(use.joined) {
        val who = use.joined ?: return@LaunchedEffect
        use.clear()
        toaster.show(res.getString(R.string.join_done_name, who.name))
        env.changed()
        env.back()
        env.root.joined(who)
    }
    // Then the person is on the list by now.
    LaunchedEffect(use.maybeUsed) { if (use.maybeUsed) env.changed() }
    // Whether the code worked is known in a moment: leaving now would leave it in doubt.
    BackHandler(use.busy) { }
    Page(if (pro) s(R.string.pro_join) else s(R.string.join_title), { if (!use.busy) env.back() }, foot = {
        VButton(s(R.string.action_continue), { join() }, enabled = code.count { it.isLetterOrDigit() } >= INVITE_LENGTH, loading = use.busy, full = true)
    }) {
        Field(s(R.string.join_code), code, { code = typedCode(it, INVITE_MAX); use.clear() }, placeholder = "K7MQ 2XRP", error = use.problem?.let { if (use.maybeUsed) s(R.string.join_used) else codeProblem(it) })
        VCard {
            Display(s(R.string.join_nocode), 18, Modifier.padding(bottom = 6.dp))
            Body(s(if (pro) R.string.join_nocode_pro else R.string.join_nocode_body))
        }
    }
}
