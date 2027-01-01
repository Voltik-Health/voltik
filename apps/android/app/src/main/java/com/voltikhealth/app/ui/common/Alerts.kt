package com.voltikhealth.app.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.repo.glucoseIn
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.domain.minutesAgo
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Call112
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.Steps
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.alertWhen
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.glucoseUnit
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.kit.trendText
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.WarningsRoute
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.Manrope
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay

/**
 * The people to call first. With the API it is the copy kept on the phone, so that calling
 * someone in a low never waits for the network; "Contactos de emergência" keeps it up to date.
 */
@Composable
fun rememberContacts(): List<EmergencyContact> {
    val env = LocalEnv.current
    if (!env.isDemo) return env.prefs.contacts.map { it.toContact() }
    if (env.role != UserRole.Patient) return emptyList()
    return rememberLoad(env.requests.version) { env.repos.circle.emergencyContacts() }.value.orEmpty()
}

fun firstName(name: String) = name.trim().substringBefore(' ')

/**
 * A pending alert over any screen. A very low glucose takes the whole screen
 * ([LowAlert]); everything else is a sheet that says what happened and what the person
 * may do. Never a dose, and never an order (RNF07). "Confirmar" only acknowledges the
 * alert; nothing is logged for the person. For a low, "Registar hidratos" opens the
 * normal diary entry, where the person picks what and how much they ate.
 */
@Composable
fun AlertSheet(
    alert: Alert,
    onConfirm: () -> Unit,
    onLogCarbs: () -> Unit,
    onDetails: () -> Unit,
    onDismiss: () -> Unit,
    plan: List<String> = emptyList(),
    contact: EmergencyContact? = null,
    onTreated: () -> Unit = onConfirm,
    onFingerstick: () -> Unit = onLogCarbs,
    onPlan: () -> Unit = onDetails,
    aboutYou: Boolean = false,
) {
    if (alert.type == "critical_low") {
        LowAlert(alert, plan, contact, onTreated, onFingerstick, onDismiss, aboutYou)
        return
    }
    val c = VoltikTheme.colors
    val critical = alert.severity == AlertSeverity.Critical
    val low = alert.isLow()
    val glucose = low || alert.type.endsWith("_high")
    Sheet(onDismiss) {
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(if (critical) c.low.bg else c.high.bg),
                contentAlignment = Alignment.Center,
            ) { Icon(VoltikIcons.Warn, null, Modifier.size(30.dp), tint = if (critical) c.low.fg else c.high.fg) }
            Column(Modifier.weight(1f)) {
                Display(inUnits(alert.title), 23, Modifier.semantics { heading() })
                if (aboutYou) Body(s(R.string.alert_about_you), bold = true)
                Muted(s(R.string.alert_raised_at, timeOf(alert.triggeredAt)))
            }
        }
        Body(inUnits(alert.message), Modifier.padding(bottom = 8.dp), size = 18, lineHeight = 1.45)
        // The API's own wording (iris_suggested_action), the same as the push; for a low
        // without it, the reminder of the plan agreed with the doctor.
        val action = alert.suggestedAction ?: if (low) s(R.string.alert_follow_plan) else null
        action?.let { Body(inUnits(it), Modifier.padding(bottom = 18.dp), size = 18, bold = true) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton(s(R.string.alert_confirm), onConfirm, icon = VoltikIcons.Check, full = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (glucose) VButton(s(R.string.alert_measure), onFingerstick, Modifier.weight(1f), variant = BtnVariant.Soft)
                if (low) VButton(s(R.string.plan_title), onPlan, Modifier.weight(1f), variant = BtnVariant.Soft)
                if (!glucose) VButton(s(R.string.alert_details), onDetails, Modifier.weight(1f), variant = BtnVariant.Soft)
            }
            if (low) VButton(s(R.string.alert_log_carbs), onLogCarbs, variant = BtnVariant.Soft, full = true)
        }
    }
}

/**
 * A very low glucose: the value, the person's own plan, someone to call and 112, always
 * on screen. "Já tratei" acknowledges the alert and counts 15 minutes; it logs nothing.
 */
@Composable
private fun LowAlert(alert: Alert, plan: List<String>, contact: EmergencyContact?, onTreated: () -> Unit, onFingerstick: () -> Unit, onDismiss: () -> Unit, aboutYou: Boolean) {
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val value = remember(alert.message) { glucoseIn(alert.message) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(280)) }
    BackHandler { onDismiss() }
    Column(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 60.dp.toPx() }
            .background(c.background).pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().background(c.low.bg).statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 16.dp)
                    .semantics { liveRegion = LiveRegionMode.Assertive },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(VoltikIcons.Warn, null, Modifier.size(26.dp), tint = c.low.fg)
                    Display(s(R.string.low_title), 20, Modifier.weight(1f).semantics { heading() }, color = c.low.fg)
                    IconCircle(VoltikIcons.Close, s(R.string.action_close), onDismiss)
                }
                if (alert.id == DEMO_LOW) com.voltikhealth.app.ui.kit.Tag(s(R.string.alert_example))
                if (aboutYou) Body(s(R.string.alert_about_you), size = 19, color = c.low.fg, bold = true)
                if (value != null) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Display(glucoseNumber(value), 76, color = c.low.fg)
                        Column(Modifier.padding(bottom = 14.dp)) {
                            Body(glucoseUnit(), color = c.low.fg, bold = true)
                            Body(s(R.string.low_at, timeOf(alert.triggeredAt)), color = c.low.fg)
                        }
                    }
                } else {
                    Body(inUnits(alert.message), Modifier.padding(top = 8.dp), size = 19, color = c.low.fg)
                }
            }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VCard(padding = 16.dp) {
                    Display(s(R.string.plan_title), 19, Modifier.padding(bottom = 10.dp))
                    if (plan.isNotEmpty()) {
                        Steps(plan)
                    } else {
                        Body(s(R.string.alert_hypo_suggestion, DEFAULT_HYPO_CARBS_G), Modifier.padding(bottom = 8.dp), size = 18)
                        Body(alert.suggestedAction ?: s(R.string.alert_follow_plan), size = 18, bold = true)
                    }
                }
                VButton(s(R.string.low_treated), onTreated, full = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (contact != null) VButton(s(R.string.call_person, firstName(contact.name)), { dial(context, contact.phone) }, Modifier.weight(1.25f), variant = BtnVariant.Soft, icon = VoltikIcons.Phone)
                    VButton(s(R.string.log_fingerstick), onFingerstick, Modifier.weight(1f), variant = BtnVariant.Soft)
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Body(s(R.string.low_severe), size = 16)
            Call112()
        }
    }
}

/** The very low value shown on request in the example data. */
internal const val DEMO_LOW = "demo-low"

const val RECHECK_MINUTES = 15L

/** After treating a low: the minutes left to measure again, and who to call meanwhile. */
@Composable
fun RecheckScreen() {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val at = env.prefs.recheckAt?.let(Instant::ofEpochMilli)
    val now by produceState(env.clock.instant()) { while (true) { delay(1000); value = env.clock.instant() } }
    val contact = rememberContacts().firstOrNull()
    val latest = rememberLoad(env.requests.version) { env.repos.glucose.latest() }.value
    val left = at?.let { Duration.between(now, it).seconds.coerceAtLeast(0) } ?: 0
    val minutes = ((left + 59) / 60).toInt()
    fun stop() { env.updatePrefs { it.copy(recheckAt = null) }; Notifications.cancelRecheck(context) }
    Page(
        if (left > 0) s(R.string.recheck_title) else s(R.string.recheck_now), { env.back() }, close = true,
        foot = {
            VButton(s(R.string.alert_measure), { env.go(FingerstickRoute) }, full = true, icon = VoltikIcons.Drop)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (contact != null) VButton(s(R.string.call_person, firstName(contact.name)), { dial(context, contact.phone) }, Modifier.weight(1.25f), variant = BtnVariant.Soft, icon = VoltikIcons.Phone)
                Call112(Modifier.weight(1f))
            }
        },
    ) {
        NotificationsOffNote()
        val progress by animateFloatAsState(left / (RECHECK_MINUTES * 60f), tween(900), label = "recheck")
        Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(220.dp)) {
                val w = 16.dp.toPx()
                val tl = Offset(w / 2, w / 2)
                val sz = Size(size.width - w, size.height - w)
                drawArc(c.gaugeTrack, 0f, 360f, false, tl, sz, style = Stroke(w))
                drawArc(Brand.Gradient, -90f, 360f * progress, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (left > 0) {
                    Display("$minutes", 68)
                    Muted(if (minutes == 1) s(R.string.minute_one) else s(R.string.minutes_many), size = 17)
                } else {
                    Icon(VoltikIcons.Drop, null, Modifier.size(64.dp), tint = c.interactive)
                }
            }
        }
        if (at != null && left > 0) Body(s(R.string.recheck_at, timeOf(at)), Modifier.fillMaxWidth().padding(bottom = 18.dp), size = 18, align = TextAlign.Center)
        VList {
            if (latest != null && latest.source == ReadingSource.Sensor) row {
                val ago = minutesAgo(latest, now)
                Li(s(R.string.sensor_value, glucoseText(latest.valueMgDl)), listOfNotNull(trendText(latest.trend), s(R.string.ago_min, ago.toInt())).joinToString(", "), lead = { LeadIcon(VoltikIcons.Sensor) })
            }
            row { Li(s(R.string.recheck_stop), lead = { LeadIcon(VoltikIcons.Close) }, onClick = { stop(); env.back() }, chevron = false) }
        }
    }
}

/** The bell: every alert, most recent first, and how each one ended. */
@Composable
fun AlertsScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) { env.repos.alerts.recent() }
    val pending = rememberLoad(env.requests.version) { env.repos.alerts.pending() }
    val now = env.clock.instant()
    Page(s(R.string.alerts_title), { env.back() }) {
        pending.value.orEmpty().filter { it.severity != AlertSeverity.Info }.takeIf { it.isNotEmpty() && !env.isDemo }?.let { list ->
            Sect(s(R.string.alerts_open), top = 0.dp)
            VList { list.forEach { a -> row { Li(inUnits(a.title), "${timeOf(a.triggeredAt)}, ${inUnits(a.message)}", lead = { AlertIcon(if (a.severity == AlertSeverity.Critical) AlertLevel.Risk else AlertLevel.Warn, a.title) }, onClick = { env.requests.showAlert = a }) } } }
        }
        if (pending.state is Load.Failed && load.state !is Load.Failed) Note(VoltikIcons.Warn, s(R.string.alerts_open_failed), Modifier.padding(bottom = 12.dp))
        Loaded(load) { AlertDays(it) }
        VButton(s(R.string.alerts_choose), { env.go(WarningsRoute) }, Modifier.padding(top = 18.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Bell)
        if (env.isDemo) {
            val message = s(R.string.demo_low_message)
            VButton(s(R.string.demo_low), {
                env.requests.showAlert = Alert(DEMO_LOW, "critical_low", AlertSeverity.Critical, "", message, null, now, pending = false)
            }, Modifier.padding(top = 6.dp), variant = BtnVariant.Ghost, full = true)
        }
    }
}

@Composable
private fun AlertIcon(level: AlertLevel, title: String) {
    val c = VoltikTheme.colors
    val tone = when (level) { AlertLevel.Risk -> c.low; AlertLevel.Warn -> c.high; AlertLevel.Plain -> c.stale }
    val high = Regex("alto|high|subir|rise", RegexOption.IGNORE_CASE).containsMatchIn(title)
    val silent = level == AlertLevel.Plain || Regex("sem leituras|no readings", RegexOption.IGNORE_CASE).containsMatchIn(title)
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(tone.bg), contentAlignment = Alignment.Center) {
        Icon(if (silent) VoltikIcons.Wifioff else if (high) VoltikIcons.ArrowUp else VoltikIcons.ArrowDown, null, Modifier.size(22.dp), tint = tone.fg)
    }
}

/** One alert, with its day and hour under the title and [tag] below the text. */
@Composable
fun AlertRow(a: AlertItem, onClick: (() -> Unit)? = null, tag: (@Composable RowScope.() -> Unit)? = null) =
    Li(inUnits(a.title), listOf(alertWhen(a, LocalEnv.current.today), inUnits(a.detail)).filter { it.isNotEmpty() }.joinToString("\n"), lead = { AlertIcon(a.level, a.title) }, onClick = onClick, below = true, trail = tag)

/** Alerts grouped by day, with the hour first. */
@Composable
fun AlertDays(items: List<AlertItem>) {
    val env = LocalEnv.current
    if (items.isEmpty()) {
        VCard { EmptyState(s(R.string.alerts_none_title), s(R.string.alerts_empty), icon = VoltikIcons.Check) }
        return
    }
    items.sortedByDescending { it.at }.groupBy { it.at?.atZone(env.clock.zone)?.toLocalDate() }.entries.forEachIndexed { i, (day, list) ->
        Sect(day?.let { dayName(it, env.today) }.orEmpty(), top = if (i == 0) 0.dp else 20.dp)
        VList {
            list.forEach { a ->
                row { Li(inUnits(a.title), listOfNotNull(a.at?.let { timeOf(it) }, inUnits(a.detail)).joinToString(". "), lead = { AlertIcon(a.level, a.title) }) }
            }
        }
    }
}

/** The alerts of one person in one list, each with its day. */
@Composable
fun AlertRows(items: List<AlertItem>, empty: String = s(R.string.alerts_empty)) {
    VList(empty = { ListEmpty(empty) }) { items.sortedByDescending { it.at }.forEach { a -> row { AlertRow(a) } } }
}

/** "Hoje", "Ontem", "Amanhã", "Segunda, 14 de dezembro". */
@Composable
fun dayName(d: LocalDate, today: LocalDate): String = when (d) {
    today -> s(R.string.today)
    today.minusDays(1) -> s(R.string.yesterday)
    today.plusDays(1) -> s(R.string.tomorrow)
    else -> longDate(d)
}
