package com.voltikhealth.app.ui.caregiver

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.ui.common.AlertRows
import com.voltikhealth.app.ui.common.NotificationsOffNote
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.rememberCanNotify
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.CardHeader
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.QuickActions
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.StatusChip
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.trendIcon
import com.voltikhealth.app.ui.kit.trendText
import com.voltikhealth.app.ui.patient.REFRESH_MS
import com.voltikhealth.app.ui.patient.Toggle
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonWarningsRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.root.personFor
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "Família": answers first what a caregiver wants to know (is everyone fine?), then calling is one tap away. */
@Composable
fun FollowedScreen() {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val load = rememberLoad(env.requests.version) { env.repos.caregiver.followed() }
    LaunchedEffect(Unit) { while (true) { delay(com.voltikhealth.app.ui.patient.REFRESH_MS); load.reload() } }
    val me = personFor(env.ready)
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.home_hello, firstName(me.name))) { Avatar(me.initials, onClick = { env.tab(SimpleProfileRoute) }, label = s(R.string.a11y_profile)) }
        ScrollBody {
            NotificationsOffNote(Modifier.padding(bottom = 14.dp))
            Loaded(load, soon = s(R.string.caregiver_soon)) { people ->
                val worried = people.filter { it.status != GlucoseStatus.InRange || it.atRisk }
                Display(
                    when {
                        people.isEmpty() -> s(R.string.family_none)
                        worried.isEmpty() && people.size == 1 -> s(R.string.family_ok_one)
                        worried.isEmpty() && people.size == 2 -> s(R.string.family_ok_two)
                        worried.isEmpty() -> s(R.string.family_ok)
                        else -> s(R.string.family_look, worried.joinToString(", ") { it.shortName })
                    },
                    24, Modifier.padding(bottom = 14.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Who needs attention comes first.
                    people.withIndex().sortedBy { it.value !in worried }.forEach { (i, p) ->
                        VCard(padding = 16.dp) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { env.go(FollowedPersonRoute(i)) }.semantics(mergeDescendants = true) { },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Avatar(p.initials, 50.dp)
                                Column(Modifier.weight(1f)) {
                                    Display(p.shortName, 19)
                                    Muted(p.summary)
                                    Muted(s(R.string.followed_synced, p.syncedAgo), size = 14)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Display(glucoseNumber(p.glucose), 28, color = when (p.status) { GlucoseStatus.InRange, GlucoseStatus.Stale -> c.textPrimary; GlucoseStatus.High, GlucoseStatus.CriticalHigh -> c.high.fg; else -> c.low.fg })
                                    trendText(p.trend)?.let { t -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) { Icon(trendIcon(p.trend), null, Modifier.size(15.dp), tint = c.textMuted); Muted(t, size = 14) } }
                                }
                            }
                            if (p.status != GlucoseStatus.InRange || p.atRisk) HowIs(p, Modifier.padding(top = 8.dp))
                            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { CallAndWrite(p, context) }
                        }
                    }
                    VButton(s(R.string.follow_more), { env.go(JoinRoute) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
                }
            }
        }
    }
}

/** The same words the person sees: a value in range that may soon be low is not "Tudo bem". */
@Composable
private fun HowIs(p: FollowedPerson, modifier: Modifier = Modifier) {
    if (p.status == GlucoseStatus.InRange && p.atRisk) com.voltikhealth.app.ui.kit.Chip(s(R.string.state_falling), com.voltikhealth.app.ui.kit.ChipKind.Warn, modifier, icon = VoltikIcons.Warn)
    else StatusChip(p.status, modifier)
}

@Composable
private fun RowScope.CallAndWrite(p: FollowedPerson, context: android.content.Context) {
    val env = LocalEnv.current
    p.phone?.let { VButton(s(R.string.call), { dial(context, it) }, Modifier.weight(1f), small = true, icon = VoltikIcons.Phone) }
    p.threadId?.let { VButton(s(R.string.pro_message), { env.go(ThreadRoute(it)) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Msg) }
}

@Composable
private fun permissionText(p: CarePermission): String = when (p) {
    CarePermission.Full -> s(R.string.can_full)
    CarePermission.AlertsAndValues -> s(R.string.can_values)
    CarePermission.AlertsOnly -> s(R.string.can_alerts)
}

/** One followed person, laid out as their own home screen: the value first, what to do, the last hours, their alerts and their reports. */
@Composable
fun FollowedPersonScreen(index: Int) {
    val env = LocalEnv.current
    val context = LocalContext.current
    val load = rememberLoad(env.requests.version) { env.repos.caregiver.followed() }
    val person = load.value?.getOrNull(index)
    LaunchedEffect(Unit) { while (true) { delay(REFRESH_MS); load.reload() } }
    Page(person?.shortName ?: "", { env.back() }, subtitle = person?.let { permissionText(it.permission) }, trailing = person?.let { p -> { Avatar(p.initials) } }) {
        Loaded(load) { people ->
            val p = people.getOrNull(index) ?: return@Loaded
            val values = p.permission != CarePermission.AlertsOnly
            if (values) ValueNow(p)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (values && p.status == GlucoseStatus.InRange && p.atRisk) RiskCard()
                val call = p.phone?.let { number -> Triple(VoltikIcons.Phone, s(R.string.call)) { dial(context, number); Unit } }
                QuickActions(
                    listOfNotNull(
                        call,
                        p.threadId?.let { Triple(VoltikIcons.Msg, s(R.string.pro_message)) { env.go(ThreadRoute(it)) } },
                        Triple(VoltikIcons.Bell, s(R.string.my_warnings)) { env.go(PersonWarningsRoute(index)) },
                    ),
                    Modifier.padding(vertical = 6.dp), firstIsMain = call != null,
                )
                if (values && p.series.size > 1) {
                    val threeHours = s(R.string.home_last_3h)
                    VCard(padding = 16.dp) {
                        CardHeader(threeHours)
                        TimeChart(
                            p.series.mapIndexed { i, v -> ChartPoint(i / (p.series.size - 1f), v) }, threeHours, Modifier.padding(top = 10.dp),
                            height = 148.dp, xLabels = listOf(s(R.string.hours_ago_3), s(R.string.now)),
                        )
                    }
                }
                if (p.permission == CarePermission.Full) p.lastMeal?.let { (meal, what) -> VList { row { Li(meal, what, lead = { IconBadge(VoltikIcons.Cup) }) } } }
                Column {
                    Sect(s(R.string.recent_alerts), top = 10.dp)
                    val alerts = rememberLoad(p.fullName, env.requests.version) { env.repos.caregiver.alertsFor(p) }
                    Loaded(alerts) { list ->
                        AlertRows(list.take(3))
                        if (list.size > 3) VButton(s(R.string.alerts_all_link), { env.tab(CaregiverAlertsRoute) }, Modifier.padding(top = 8.dp), variant = BtnVariant.Ghost, full = true, small = true)
                    }
                }
                if (values && p.night.size > 1) Night(p.night)
                if (p.permission == CarePermission.Full) {
                    val reports = rememberLoad(Unit) { env.repos.reports.reports() }.value.orEmpty()
                    if (reports.isNotEmpty()) Column {
                        Sect(s(R.string.iris_reports), top = 10.dp)
                        VList { reports.take(3).forEach { r -> row { Li(r.title, s(R.string.report_row, r.stats.timeInRangePct), lead = { IrisMark(size = 40.dp) }, onClick = { env.go(ReportRoute(r.id)) }) } } }
                    }
                }
                Note(
                    VoltikIcons.Shield,
                    when (p.permission) {
                        CarePermission.Full -> s(R.string.shares_all)
                        CarePermission.AlertsAndValues -> s(R.string.shares_values)
                        CarePermission.AlertsOnly -> s(R.string.shares_alerts)
                    },
                )
            }
        }
    }
}

/** The gauge straight on the page, as they see it, with its state and how fresh it is. */
@Composable
private fun ValueNow(p: FollowedPerson) {
    val c = VoltikTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlucoseGauge(p.glucose, p.status, p.trend, Modifier.padding(bottom = 10.dp), baseSize = 236.dp)
        HowIs(p)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(VoltikIcons.Wifi, null, Modifier.size(18.dp), tint = c.textSecondary)
            // With large text the age goes to the next line whole.
            Body(s(R.string.followed_last_sync, if (LocalDensity.current.fontScale > 1.2f) p.syncedAgo.replace(' ', '\u00A0') else p.syncedAgo), size = 16, color = c.textSecondary)
        }
        Body(s(R.string.followed_sync_note), size = 15, color = c.textMuted, align = TextAlign.Center)
    }
}

/** In range now, with a forecast that points to a low: what the family can do. */
@Composable
private fun RiskCard() {
    val c = VoltikTheme.colors
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.high.bg).border(1.dp, c.high.border, shape).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Tag(s(R.string.home_forecast_experimental))
        Body(s(R.string.followed_risk))
    }
}

@Composable
private fun Night(night: List<Int>) {
    val title = s(R.string.night_title)
    VCard(padding = 16.dp) {
        val lowest = night.min()
        // The night goes from 23:00 to 07:00, evenly spaced.
        val minute = 23 * 60 + night.indexOf(lowest) * 480 / (night.size - 1)
        val hour = "%02d:%02d".format(minute / 60 % 24, minute % 60)
        CardHeader(title)
        val calm = night.all { it in 70..180 }
        Body((if (calm) s(R.string.night_ok) else s(R.string.night_out)) + " " + s(R.string.night_lowest, glucoseNumber(lowest), hour), Modifier.padding(top = 4.dp, bottom = 10.dp))
        TimeChart(night.mapIndexed { i, v -> ChartPoint(i / (night.size - 1f), v) }, title, height = 130.dp, xLabels = listOf("23:00", "03:00", "07:00"))
    }
}

/** The caregiver's alerts about one person. A very low glucose always rings. */
@Composable
fun PersonWarningsScreen(index: Int) {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) { env.repos.caregiver.followed() }
    val p = load.value?.getOrNull(index)
    fun on(k: String) = p != null && "${p.initials}:$k" !in env.prefs.followedOff
    fun set(k: String, v: Boolean) { val key = "${p?.initials}:$k"; env.updatePrefs { it.copy(followedOff = if (v) it.followedOff - key else it.followedOff + key) } }
    Page(s(R.string.warnings_title), { env.back() }, subtitle = p?.shortName) {
        VList {
            row { Li(s(R.string.warn_very_low), if (rememberCanNotify()) s(R.string.always_rings) else s(R.string.warn_critical_off), lead = { LeadIcon(VoltikIcons.Warn) }) { if (rememberCanNotify()) com.voltikhealth.app.ui.kit.Tag(s(R.string.always)) } }
            row { Toggle(VoltikIcons.ArrowDR, s(R.string.warn_low), null, on("low")) { set("low", it) } }
            row { Toggle(VoltikIcons.ArrowUp, s(R.string.warn_high), null, on("high")) { set("high", it) } }
            row { Toggle(VoltikIcons.Wifioff, s(R.string.warn_nodata), null, on("data")) { set("data", it) } }
        }
    }
}

/** "Alertas" of the caregiver: each person apart, so it is never in doubt whose alert it is. */
@Composable
fun CaregiverAlertsScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) {
        env.repos.caregiver.followed().mapCatching { people -> people.map { it to env.repos.caregiver.alertsFor(it).getOrThrow() } }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.alerts_title))
        ScrollBody {
            Loaded(load, soon = s(R.string.caregiver_soon)) { people ->
                // Whoever had the latest alert comes first; the index is still the one of the list.
                people.withIndex().sortedByDescending { (_, it) -> it.second.maxOfOrNull { a -> a.at ?: java.time.Instant.MIN } ?: java.time.Instant.MIN }.forEachIndexed { place, (i, one) ->
                    val (p, alerts) = one
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (place == 0) 0.dp else 24.dp, bottom = 10.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { env.go(FollowedPersonRoute(i)) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(p.initials, 40.dp)
                        Display(p.shortName, 20, Modifier.weight(1f).semantics { heading() })
                        Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = VoltikTheme.colors.textMuted)
                    }
                    AlertRows(alerts)
                    VButton(s(R.string.my_warnings), { env.go(PersonWarningsRoute(i)) }, Modifier.padding(top = 6.dp), variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Bell)
                }
            }
        }
    }
}

/** Starts to follow someone with the code they sent. */
@Composable
fun JoinScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var code by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val done = s(R.string.join_done)
    Page(s(R.string.join_title), { env.back() }, foot = {
        VButton(s(R.string.action_continue), {
            busy = true
            env.scope.launch {
                env.repos.caregiver.join(code).onSuccess { env.changed(); toaster.show(done); env.back() }.onFailure { wrong = true }
                busy = false
            }
        }, enabled = code.count { it.isLetterOrDigit() } >= 6, loading = busy, full = true)
    }) {
        Field(s(R.string.join_code), code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(9); wrong = false }, placeholder = "4K7-29P")
        if (wrong) Note(VoltikIcons.Warn, s(R.string.join_wrong), Modifier.padding(bottom = 14.dp), risk = true)
        VCard {
            Display(s(R.string.join_nocode), 18, Modifier.padding(bottom = 6.dp))
            Body(s(R.string.join_nocode_body))
        }
    }
}
