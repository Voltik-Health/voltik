package com.voltikhealth.app.ui.caregiver

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.repo.toAlertItem
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.DayRecord
import com.voltikhealth.app.domain.FollowedDay
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.ForecastAdvice
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.NightSummary
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.forecastAdvice
import com.voltikhealth.app.domain.forecastAt
import com.voltikhealth.app.domain.lastNight
import com.voltikhealth.app.ui.common.AlertRows
import com.voltikhealth.app.ui.common.ForecastLine
import com.voltikhealth.app.ui.common.LastHoursCard
import com.voltikhealth.app.ui.common.ReportsOf
import com.voltikhealth.app.ui.common.StateChip
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.timedValues
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.CardHeader
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loadable
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.NotUpdated
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PartFailed
import com.voltikhealth.app.ui.kit.QuickActions
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberClock
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.patient.AskDialog
import com.voltikhealth.app.ui.patient.HEART_RATE_HOURS
import com.voltikhealth.app.ui.patient.LARGE_TEXT
import com.voltikhealth.app.ui.patient.REFRESH_MS
import com.voltikhealth.app.ui.patient.mealIcon
import com.voltikhealth.app.ui.patient.mealName
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonWarningsRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.launch

@Composable
private fun permissionText(p: CarePermission): String = when (p) {
    CarePermission.Full -> s(R.string.can_full)
    CarePermission.AlertsAndValues -> s(R.string.can_values)
    CarePermission.AlertsOnly -> s(R.string.can_alerts)
}

/**
 * One followed person, laid out as their own home screen: the value first, what to do, the last
 * hours, their alerts and, when they share it, the diary and the reports. What a level does not
 * let see does not come from the API, and is not mentioned.
 */
@Composable
fun FollowedPersonScreen(id: String) {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version, keepLast = env.clock) { env.repos.caregiver.day(id) }
    // The page brings the alerts of 24 hours. An older one that nobody confirmed still counts in the list, so it is here too.
    val pending = rememberLoad(env.requests.version, keepLast = env.clock) { env.repos.caregiver.pendingOf(id) }
    // Everyone is in the list: it is asked for once, for the name and to stop following, and not every minute with the rest (ADR 0011).
    val people = rememberLoad(env.requests.version, keepLast = env.clock) { env.repos.caregiver.followed() }
    RefreshEvery(REFRESH_MS, env.online) {
        load.refresh()
        pending.refresh()
        if (people.value == null) people.refresh()
    }
    val now = rememberClock(env.clock, TICK_MS)
    val person = people.value?.firstOrNull { it.id == id }
    // The list may still be from before the access ended: then what they can see is not said.
    val permission = load.value?.permission ?: person?.permission?.takeIf { load.state is Load.Loading }
    Page(person?.shortName ?: load.value?.name?.let { firstName(it) }.orEmpty(), { env.back() }, subtitle = permission?.let { permissionText(it) }, trailing = person?.let { p -> { Avatar(p.initials) } }) {
        Loaded(load) { day -> PersonDay(id, person, day, pending, now, since = listOfNotNull(load.since, pending.since).minOrNull(), upToDate = load.upToDate(now)) }
    }
}

/** [pending]: what nobody confirmed yet, however old. [since]: see [NotUpdated]. */
@Composable
private fun PersonDay(id: String, person: FollowedPerson?, day: FollowedDay, pending: Loadable<List<Alert>>, now: Instant, since: Instant?, upToDate: Boolean) {
    val env = LocalEnv.current
    val older = pending.value.orEmpty().filter { o -> day.alerts.none { it.id == o.id } }
    val name = person?.shortName ?: firstName(day.name)
    val limits = day.thresholds ?: Thresholds()
    val values = day.permission != CarePermission.AlertsOnly
    val status = day.latest?.statusAt(now) ?: GlucoseStatus.Stale
    val forecast = day.forecastAt(now)
    val advice = forecast?.let { forecastAdvice(it, status, limits) }
    val worrying = advice == ForecastAdvice.MayDrop || advice == ForecastAdvice.MayRise
    val open = (day.alerts.filter { it.pending } + older).sortedWith(compareByDescending<Alert> { it.severity }.thenByDescending { it.triggeredAt })
    // The alert of a low that may come is said once, with the forecast itself.
    val foreseen = if (advice == ForecastAdvice.MayDrop) open.firstOrNull { it.type == "predicted_low" } else null
    var allOpen by rememberSaveable { mutableStateOf(false) }

    if (values) ValueNow(day, status, advice, now)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NotUpdated(since, now, offline = !env.online)
        if (person?.fromDexcom == true) Note(VoltikIcons.Info, s(R.string.person_dexcom, name))
        val cards = open.filter { it != foreseen }
        (if (allOpen) cards else cards.take(OPEN_FIRST)).forEach { a -> key(a.id) { OpenAlert(a, name, now) } }
        if (!allOpen && cards.size > OPEN_FIRST) VButton(s(R.string.pro_all_alerts, cards.size), { allOpen = true }, variant = BtnVariant.Ghost, full = true, small = true)
        if (pending.state is Load.Failed) PartFailed(s(R.string.older_alerts_failed), pending.reload)
        if (forecast != null && worrying) ForecastCard(forecast, status, advice == ForecastAdvice.MayDrop, foreseen, now)
        if (values) {
            Actions(id, person)
            val points = timedValues(day.series, day.latest, limits)
            if (points.size > 1) {
                val marks = day.records.orEmpty().map { it.at to it.icon() }.distinct()
                LastHoursCard(points, marks, limits, forecast, now) { wholeDay ->
                    Muted(s(R.string.person_range, glucoseNumber(limits.targetMin), glucoseText(limits.targetMax)), Modifier.padding(top = 8.dp))
                    if (forecast != null && !worrying && !wholeDay) ForecastLine(forecast, now, Modifier.padding(top = 4.dp))
                }
            }
            day.heartRate?.takeIf { Duration.between(it.measuredAt, now).toHours() < HEART_RATE_HOURS }?.let { h ->
                VList { row { Li(s(R.string.home_heart), ago(h.measuredAt, now).replaceFirstChar { it.uppercase() }, lead = { LeadIcon(VoltikIcons.Heart) }, value = s(R.string.home_bpm, h.bpm)) } }
            }
        }
        Column {
            Sect(s(R.string.recent_alerts), top = 10.dp)
            AlertRows(day.alerts.take(3).map { it.toAlertItem() }, empty = s(if (upToDate) R.string.alerts_empty_24h else R.string.alerts_empty_until))
            VButton(s(R.string.alerts_all_link), { env.tab(CaregiverAlertsRoute) }, Modifier.padding(top = 8.dp), variant = BtnVariant.Ghost, full = true, small = true)
        }
        if (!values) Actions(id, person)
        if (values) lastNight(day.series, limits, now, env.clock.zone)?.let { Night(it, limits) }
        if (day.permission == CarePermission.Full) {
            day.records?.let { Records(it) }
            ReportsOf(id, s(R.string.iris_reports), technical = false, top = 10.dp) { IrisMark(size = 40.dp) }
        }
        Note(
            VoltikIcons.Shield,
            when (day.permission) {
                CarePermission.Full -> s(R.string.shares_all)
                CarePermission.AlertsAndValues -> s(R.string.shares_values)
                CarePermission.AlertsOnly -> s(R.string.shares_alerts)
            },
        )
        if (person != null) Leave(person)
    }
}

/** The gauge straight on the page, as they see it, with its state and how fresh it is. */
@Composable
private fun ValueNow(day: FollowedDay, status: GlucoseStatus, advice: ForecastAdvice?, now: Instant) {
    val c = VoltikTheme.colors
    val latest = day.latest
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlucoseGauge(latest?.valueMgDl, status, latest?.trend?.takeIf { status != GlucoseStatus.Stale } ?: Trend.Unknown, Modifier.padding(bottom = 10.dp), baseSize = 236.dp)
        StateChip(status, advice, latest?.measuredAt, now)
        if (latest != null) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(VoltikIcons.Clock, null, Modifier.size(18.dp), tint = c.textSecondary)
            // With large text the age goes to the next line whole.
            val age = ago(latest.measuredAt, now).let { if (LocalDensity.current.fontScale > 1.2f) it.replace(' ', '\u00A0') else it }
            Body(s(R.string.followed_last_reading, age), size = 16, color = c.textSecondary)
        }
        Body(s(R.string.followed_sync_note), size = 15, color = c.textMuted, align = TextAlign.Center)
    }
}

/** A card that asks for attention: red for what is dangerous now, amber for the rest. TalkBack stops what it is saying for the red one (accessibility.md). */
@Composable
private fun Attention(risk: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val tone = VoltikTheme.colors.run { if (risk) low else high }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(tone.bg).border(1.dp, tone.border, shape).padding(16.dp).semantics { liveRegion = if (risk) LiveRegionMode.Assertive else LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )
}

/**
 * The forecast when it asks for attention, as the person sees it, and what the family can do.
 * [alert] is the one still to confirm about the same.
 */
@Composable
private fun ForecastCard(p: Prediction, status: GlucoseStatus, drop: Boolean, alert: Alert?, now: Instant) = Attention(risk = false) {
    val target = p.targetAt ?: now.plus(Duration.ofMinutes(p.minutesAhead.toLong()))
    Tag(s(R.string.home_forecast_experimental))
    Display(s(R.string.forecast_about, glucoseNumber(p.valueMgDl), timeOf(target)), 21)
    if (drop && status == GlucoseStatus.InRange) Body(s(R.string.followed_risk))
    val between = if (p.ciLowMgDl != null && p.ciHighMgDl != null) s(R.string.forecast_between, glucoseNumber(p.ciLowMgDl), glucoseNumber(p.ciHighMgDl)) + " " else ""
    Muted(between + s(R.string.home_forecast_no_doses))
    alert?.let { Seen(it) }
}

/** An alert nobody confirmed yet: what happened and what may help them. */
@Composable
private fun OpenAlert(a: Alert, name: String, now: Instant) {
    val risk = a.severity == AlertSeverity.Critical
    Attention(risk) {
        val tone = VoltikTheme.colors.run { if (risk) low else high }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(VoltikIcons.Warn, null, Modifier.size(24.dp), tint = tone.fg)
            Column(Modifier.weight(1f)) {
                Display(inUnits(a.title), 20, Modifier.semantics { heading() }, color = tone.fg)
                Body(ago(a.triggeredAt, now).replaceFirstChar { it.uppercase() }, size = 15, color = tone.fg)
            }
        }
        Body(inUnits(a.message))
        // Written for who has the glucose, not for who reads it here.
        a.suggestedAction?.let { Body(s(R.string.alert_for, name, inUnits(it)), bold = true) }
        // Only the person with the sensor answers an alert about it.
        if (!a.type.startsWith("sensor")) Seen(a)
    }
}

/** "Já vi" stops the warnings to everyone, so it says it first. */
@Composable
private fun Seen(a: Alert) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val done = s(R.string.alert_ack_toast_short)
    val failed = s(R.string.alert_ack_failed)
    var busy by remember { mutableStateOf(false) }
    Muted(s(R.string.alert_seen_note))
    VButton(s(R.string.alert_confirm), {
        busy = true
        env.scope.launch {
            env.repos.alerts.acknowledge(a.id).onSuccess { toaster.show(done) }.onFailure { toaster.show(failed) }
            // Also when it failed: the access may have ended, or someone else may have answered.
            env.changed()
            busy = false
        }
    }, full = true, small = true, loading = busy, icon = VoltikIcons.Check)
}

/** Calling and writing come first where there is a number and a conversation; the API gives neither yet. */
@Composable
private fun Actions(id: String, person: FollowedPerson?) {
    val env = LocalEnv.current
    val context = LocalContext.current
    val choose = { env.go(PersonWarningsRoute(id)) }
    val call = person?.phone?.let { number -> Triple(VoltikIcons.Phone, s(R.string.call)) { dial(context, number); Unit } }
    val write = person?.threadId?.let { Triple(VoltikIcons.Msg, s(R.string.pro_message)) { env.go(ThreadRoute(it)) } }
    if (call == null && write == null) VButton(s(R.string.my_warnings), choose, variant = BtnVariant.Soft, full = true, small = true, icon = VoltikIcons.Bell)
    else QuickActions(listOfNotNull(call, write, Triple(VoltikIcons.Bell, s(R.string.my_warnings), choose)), Modifier.padding(vertical = 6.dp), firstIsMain = call != null)
}

@Composable
private fun Night(night: NightSummary, limits: Thresholds) {
    val title = s(R.string.night_title)
    val total = Duration.between(night.from, night.to).seconds.toFloat()
    fun x(at: Instant) = Duration.between(night.from, at).seconds / total
    // The readings come in quarters of an hour: the lowest was in one of them, not at a minute.
    val quarter = Instant.ofEpochSecond(night.lowestAt.epochSecond / 900 * 900)
    VCard(padding = 16.dp) {
        CardHeader(title)
        Body((if (night.calm) s(R.string.night_ok) else s(R.string.night_out)) + " " + s(R.string.night_lowest, glucoseNumber(night.lowest), timeOf(quarter)), Modifier.padding(top = 4.dp, bottom = 10.dp))
        TimeChart(
            night.points.map { ChartPoint(x(it.at), it.shown(limits)) }, title, height = 130.dp, xLabels = listOf(night.from, night.from.plusSeconds((total / 2).toLong()), night.to).map { timeOf(it) },
            low = limits.targetMin, high = limits.targetMax,
        )
    }
}

private fun DayRecord.icon() = when (this) {
    is DayRecord.Meal -> VoltikIcons.Cup
    is DayRecord.Insulin -> VoltikIcons.Syringe
    is DayRecord.Activity -> VoltikIcons.Run
}

private const val RECORDS_FIRST = 5

/** How many alerts still to confirm have a card of their own before the rest is asked for. */
private const val OPEN_FIRST = 3

/** What they logged in the last 24 hours, newest first. */
@Composable
private fun Records(records: List<DayRecord>) {
    var all by rememberSaveable { mutableStateOf(false) }
    val large = LocalDensity.current.fontScale > LARGE_TEXT
    // Large letters need the room of the icon: "Pequeno-almoço" must not be cut in two.
    fun lead(icon: ImageVector): (@Composable () -> Unit)? = if (large) null else ({ LeadIcon(icon) })
    Column {
        Sect(s(R.string.person_records), top = 10.dp)
        VList(empty = { ListEmpty(s(R.string.person_records_none)) }) {
            (if (all) records else records.take(RECORDS_FIRST)).forEach { r ->
                row {
                    when (r) {
                        is DayRecord.Meal -> Li(mealName(r.slot), listOf(timeOf(r.at), r.items.joinToString(", ") { it.foodName }).filter { it.isNotBlank() }.joinToString("\n"), lead = lead(mealIcon(r.slot)), value = "${num(r.items.sumOf { it.carbs })} g")
                        is DayRecord.Insulin -> Li(if (r.dose.kind == InsulinKind.Rapid) s(R.string.insulin_rapid_name) else s(R.string.insulin_long_name), timeOf(r.at), lead = lead(VoltikIcons.Syringe), value = "${num(r.dose.units)} U")
                        is DayRecord.Activity -> Li(r.activity.name, timeOf(r.at), lead = lead(VoltikIcons.Run), value = "${r.activity.minutes} min")
                    }
                }
            }
        }
        if (!all && records.size > RECORDS_FIRST) VButton(s(R.string.person_records_all, records.size), { all = true }, Modifier.padding(top = 8.dp), variant = BtnVariant.Ghost, full = true, small = true)
    }
}

/** Only a new invitation undoes it, so it asks once. */
@Composable
private fun Leave(person: FollowedPerson) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    var asking by remember { mutableStateOf(false) }
    VButton(s(R.string.follow_stop), { asking = true }, variant = BtnVariant.Ghost, full = true, small = true)
    if (asking) AskDialog(s(R.string.follow_stop_ask, person.shortName), s(R.string.follow_stop_body), { asking = false }) {
        VButton(s(R.string.follow_stop_yes), {
            asking = false
            env.scope.launch {
                env.repos.caregiver.leave(person)
                    .onSuccess { toaster.show(res.getString(R.string.follow_stopped, person.shortName)); env.changed(); env.back(); env.root.refreshAccount() }
                    .onFailure { toaster.show(res.getString(R.string.action_failed)) }
            }
        }, variant = BtnVariant.Danger, full = true)
        VButton(s(R.string.not_now), { asking = false }, variant = BtnVariant.Soft, full = true)
    }
}
