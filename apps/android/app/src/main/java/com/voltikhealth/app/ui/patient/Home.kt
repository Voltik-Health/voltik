package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.devices.HealthSync
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.ForecastAdvice
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.forecastAdvice
import com.voltikhealth.app.domain.heldPrick
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.domain.mostUrgent
import com.voltikhealth.app.domain.statusOf
import com.voltikhealth.app.ui.common.NotificationsOffNote
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Call112
import com.voltikhealth.app.ui.kit.CardHeader
import com.voltikhealth.app.ui.kit.ChartMark
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.Kept
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.OffStrip
import com.voltikhealth.app.ui.kit.QuickActions
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.dayAndTime
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberClock
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.root.ActivityRoute
import com.voltikhealth.app.ui.root.AlertsRoute
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.HistoryRoute
import com.voltikhealth.app.ui.root.InsulinRoute
import com.voltikhealth.app.ui.root.IrisRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.MealRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.root.ProfileRoute
import com.voltikhealth.app.ui.root.RecheckRoute
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.math.min
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** The header of the patient's main screens: title, bell and the avatar that opens the profile. */
@Composable
fun PatientTopBar(title: String, subtitle: String? = null, actions: (@Composable RowScope.() -> Unit)? = null) {
    val env = LocalEnv.current
    val initials = com.voltikhealth.app.domain.initialsOf(env.ready.user.fullName)
    TopBar(title, subtitle) {
        actions?.invoke(this)
        IconCircle(VoltikIcons.Bell, s(R.string.alerts_title), { env.go(AlertsRoute) })
        Avatar(initials, onClick = { env.go(ProfileRoute) }, label = s(R.string.a11y_profile))
    }
}

/** Banner on every patient screen but the home screen, while offline. */
@Composable
fun OfflineStripIfNeeded() {
    if (!LocalEnv.current.online) OffStrip()
}

/** The value at the top. Everything else on the screen loads on its own and never holds it back. */
private data class HomeData(val latest: GlucoseReading?, val pricks: List<GlucoseReading>, val prediction: Prediction?, /** When this answer came. */ val syncedAt: Instant)

/** The last 24 hours, oldest first, and what was logged today. Null: it could not be loaded, which is not the same as nothing. */
private data class HomeDay(val recent: List<GlucoseReading>?, val diary: DiaryDay?)


/** What the phone is connected to, the pending alerts and the sentence from Iris. */
private data class HomeLinks(
    /** Null when the list could not be loaded, which is not the same as having no sensor. */
    val devices: List<Device>?,
    val heart: HeartRate?,
    val insight: String?,
    val alerts: List<Alert>,
)

/** How often the screens with the live value ask for the latest reading. */
const val REFRESH_MS = 60_000L
private const val CLOCK_TICK_MS = 30_000L
private const val PREDICTION_TIMEOUT_MS = 3_000L
private const val LINKS_TIMEOUT_MS = 5_000L

/** A heart rate older than this says nothing about now. */
private const val HEART_RATE_HOURS = 24L

/** With large text, things that sit side by side go one under the other. */
@Composable
private fun largeText() = LocalDensity.current.fontScale > 1.2f

/** [ask] within the time [limit]; a failure or a slow answer gives [kept]. */
private suspend fun <T> orKept(kept: T?, limit: Long = LINKS_TIMEOUT_MS, ask: suspend () -> Result<T>): T? {
    val answer = withTimeoutOrNull(limit) { ask() }
    return if (answer == null || answer.isFailure) kept else answer.getOrNull()
}

/** "Início": the glucose now, what may happen next, the four things to log, the last hours, the sensor and the day so far. */
@Composable
fun HomeScreen() {
    val env = LocalEnv.current
    val repos = env.repos
    val kept = remember { Kept<HomeData>() }
    val load = rememberLoad(env.requests.version) {
        runCatching {
            coroutineScope {
                val latest = async { repos.glucose.latest().getOrThrow() }
                // A slow forecast must never hold back the glucose value.
                val prediction = async { withTimeoutOrNull(PREDICTION_TIMEOUT_MS) { repos.glucose.prediction().getOrNull() } }
                // Nor may the finger-pricks; without an answer, those already here still count.
                val now = env.clock.instant()
                val pricks = async { withTimeoutOrNull(PREDICTION_TIMEOUT_MS) { repos.glucose.manual(now.minus(Duration.ofMinutes(Clinical.HOLD_MINUTES)), now.plusSeconds(1)).getOrNull() } ?: kept.value?.pricks.orEmpty() }
                HomeData(latest.await(), pricks.await(), prediction.await(), env.clock.instant())
            }
            // A refresh that fails keeps the last value: its age is always on screen.
        }.recoverCatching { error -> kept.value?.takeIf { error != AppError.SignedOut } ?: throw error }
    }
    val keptDay = remember { Kept<HomeDay>() }
    val day = rememberLoad(env.requests.version) {
        runCatching {
            coroutineScope {
                val now = env.clock.instant()
                val before = keptDay.value
                val range = async { repos.glucose.range(now.minus(Duration.ofHours(24)), now.plusSeconds(1)).getOrNull() ?: before?.recent }
                val diary = async { repos.diary.day(env.today).getOrNull() ?: before?.diary?.takeIf { it.date == env.today } }
                HomeDay(range.await(), diary.await())
            }
        }
    }
    val keptLinks = remember { Kept<HomeLinks>() }
    val links = rememberLoad(env.requests.version) {
        runCatching {
            coroutineScope {
                val before = keptLinks.value
                val devices = async { orKept(before?.devices) { repos.devices.devices() } }
                val heart = async { orKept(before?.heart) { repos.devices.latestHeartRate() } }
                // The first request of the day waits for Iris to write the tip: the next refresh brings it.
                val insight = async { orKept(before?.insight, PREDICTION_TIMEOUT_MS) { repos.iris.insight() } }
                val alerts = async { orKept(before?.alerts) { repos.alerts.pending() } }
                val list = devices.await()
                HomeLinks(list, heart.await(), insight.await(), alerts.await().orEmpty())
            }
        }
    }
    // Read here, not inside SideEffect, so that a new answer runs it again.
    val newest = load.value
    val newestLinks = links.value
    val newestDay = day.value
    SideEffect {
        if (newest != null) kept.value = newest
        if (newestLinks != null) keptLinks.value = newestLinks
        if (newestDay != null) keptDay.value = newestDay
    }
    val reload = { load.reload(); day.reload(); links.reload() }
    // A new reading arrives every few minutes: refresh while the screen is open, so the
    // value, the trend and the colour of the ring follow the day. Coming back to the
    // screen, or getting the internet back, refreshes at once.
    // Behind another app it stops asking. The first time, the loads above already ask.
    RefreshEvery(REFRESH_MS, env.online) { if (load.state !is Load.Loading) reload() }
    // The watch data that was waiting when the app opened has just been sent.
    LaunchedEffect(repos.devices) { repos.devices.sharingChanges.collect { links.reload() } }
    // What was logged yesterday only marks the chart of the last 24 hours: asked once, not every minute.
    val yesterday = rememberLoad(env.today, env.requests.version) { repos.diary.day(env.today.minusDays(1)) }
    // The screen's clock: when refreshes fail (no network, the API down) the last data
    // stays on screen, and this is what turns it "out of date" and hides the forecast.
    val now = rememberClock(env.clock, CLOCK_TICK_MS)
    Column(Modifier.fillMaxSize()) {
        PatientTopBar(s(R.string.home_hello, env.ready.user.firstName), longDate(env.today))
        val scroll = rememberScrollState()
        ScrollBody(state = scroll) { Loaded(load) { d -> HomeContent(d, day.value, yesterday.value, links.value, now, reload) { scroll.animateScrollTo(0) } } }
    }
}

@Composable
private fun HomeContent(d: HomeData, day: HomeDay?, yesterday: DiaryDay?, links: HomeLinks?, now: Instant, reload: () -> Unit, toTop: suspend () -> Unit) {
    val env = LocalEnv.current
    val t = env.thresholds
    // A low or very high finger-prick rules the screen until another one is made: see [heldPrick].
    val held = heldPrick(d.pricks + listOfNotNull(d.latest), t, now)
    // What to do about it is at the top, wherever the page had been left.
    LaunchedEffect(held?.measuredAt) { if (held != null) toTop() }
    val shown = held?.takeIf { statusOf(it, t, now) != GlucoseStatus.Stale } ?: d.latest
    val status = statusOf(shown, t, now)
    val prediction = d.prediction?.takeIf { held == null && status != GlucoseStatus.Stale && it.isCurrent(now) && !it.contradictedBy(d.latest, t) }
    val advice = prediction?.let { forecastAdvice(it, status, t) }
    val worrying = advice == ForecastAdvice.MayDrop || advice == ForecastAdvice.MayRise
    val big = env.prefs.bigHome
    // After a finger-prick the latest value is not the sensor's: its own last one says how it is.
    val fromSensor = d.latest?.takeIf { it.source != ReadingSource.Fingerstick } ?: day?.recent?.takeIf { !links?.devices.isNullOrEmpty() }?.lastOrNull { it.source != ReadingSource.Fingerstick }
    val sensor = links?.let { sensorInfo(it.devices, fromSensor, now, env.clock.zone, env.online) }

    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlucoseGauge(shown?.valueMgDl, status, shown?.trend?.takeIf { status != GlucoseStatus.Stale } ?: Trend.Unknown, baseSize = if (big) 268.dp else 236.dp)
        Gap(10.dp)
        if (held != null && (status == GlucoseStatus.InRange || status == GlucoseStatus.High)) Chip(s(R.string.state_held), ChipKind.Risk, icon = VoltikIcons.Warn)
        else StateChip(status, advice, shown, now)
        if (shown != null) SourceLine(shown, status == GlucoseStatus.Stale, now)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RecheckCard(now)
        NotificationsOffNote()
        if (status == GlucoseStatus.Stale && held != null) { if (held.valueMgDl < t.targetMin) LowCard(held, null, held.valueMgDl <= t.criticalLow) else HighCard(held, null) }
        if (status == GlucoseStatus.Stale) StaleCard(d.latest == null, sensor?.state, reload)
        else if (status == GlucoseStatus.Low || status == GlucoseStatus.CriticalLow || held != null && held.valueMgDl < t.targetMin) LowCard(held, d.latest, status == GlucoseStatus.CriticalLow || held != null && held.valueMgDl <= t.criticalLow)
        else if (status == GlucoseStatus.CriticalHigh && !worrying || held != null) HighCard(held, d.latest)
        else if (prediction != null && worrying) ForecastCard(prediction, advice!!, status == GlucoseStatus.InRange)
        // Not in the example data: there the alert arrives by itself a few seconds after
        // entering, and a notice from the start would show the same alert twice.
        if (!env.isDemo) {
            links?.alerts?.filterNot { a ->
                a.type == "predicted_low" && !env.prefs.warnFalling || a.type == "sensor_disconnected" && !env.prefs.warnSensor
            }?.mostUrgent(now)?.let { PendingAlert(it, now) }
        }
        // An old value without internet already says so in its own card.
        val saidAbove = status == GlucoseStatus.Stale && d.latest != null && sensor?.state != SensorState.WarmingUp && sensor?.state != SensorState.Ended
        if (!env.online && !saidAbove) Note(VoltikIcons.Wifioff, s(R.string.home_offline))

        if (big) {
            BigActions()
            if (sensor != null) ConnectionsCard(sensor, null, now, onlySensor = true)
            return@Column
        }
        LogActions(Modifier.padding(vertical = 6.dp))
        if (day != null && day.recent == null) Note(VoltikIcons.Info, s(R.string.home_day_failed))
        if (day?.recent != null && day.recent.size > 1) RecentCard(day.recent, day.diary, yesterday, prediction, now, showForecast = !worrying)
        if (sensor != null) {
            val watch = links.devices?.any { it.kind == DeviceKind.Smartwatch || it.kind == DeviceKind.Smartband }
            ConnectionsCard(sensor, links.heart?.takeIf { Duration.between(it.measuredAt, now).toHours() < HEART_RATE_HOURS }, now, hasWatch = watch, syncedAt = d.syncedAt)
        }
        day?.diary?.let { TodayCard(it) }
        if (sensor != null) {
            links.insight?.let { IrisCard(inUnits(it)) }
        }
    }
}

/** The four things to log. The meal comes first: the glucose arrives from the sensor by itself. */
@Composable
private fun LogActions(modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val day = env.today.toEpochDay()
    QuickActions(
        listOf(
            Triple(VoltikIcons.Cup, s(R.string.quick_meal)) { env.go(MealRoute(day)) },
            Triple(VoltikIcons.Syringe, s(R.string.quick_insulin)) { env.go(InsulinRoute(day)) },
            Triple(VoltikIcons.Run, s(R.string.quick_activity)) { env.go(ActivityRoute(day)) },
            Triple(VoltikIcons.Drop, s(R.string.quick_finger)) { env.go(FingerstickRoute) },
        ),
        modifier,
    )
}

/** Where the value in the ring comes from, and when: nearly always the glucose sensor. */
@Composable
private fun SourceLine(reading: GlucoseReading, stale: Boolean, now: Instant) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val today = reading.measuredAt.atZone(env.clock.zone).toLocalDate() == env.today
    val at = when {
        !stale -> ago(reading.measuredAt, now)
        today -> s(R.string.home_at, timeOf(reading.measuredAt))
        else -> dayAndTime(reading.measuredAt)
    }
    // With large text the age goes to the next line whole.
        .let { if (largeText()) it.replace(' ', '\u00A0') else it }
    val (icon, text) = when (reading.source) {
        ReadingSource.Sensor -> VoltikIcons.Sensor to s(R.string.home_source_sensor, at)
        ReadingSource.Fingerstick -> VoltikIcons.Drop to s(R.string.home_source_finger, at)
        ReadingSource.HealthSync -> VoltikIcons.Refresh to s(R.string.home_source_sync, at)
    }
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = c.textSecondary)
        Body(text, size = 16, color = c.textSecondary)
    }
}

/** One state only, under the ring: colour, icon and words together (accessibility.md §1). */
@Composable
private fun StateChip(status: GlucoseStatus, advice: ForecastAdvice?, latest: GlucoseReading?, now: Instant) {
    when {
        latest == null -> Chip(s(R.string.state_none), ChipKind.Plain, icon = VoltikIcons.Clock)
        status == GlucoseStatus.Stale -> Chip(s(R.string.state_old_ago, ago(latest.measuredAt, now)), ChipKind.Plain, icon = VoltikIcons.Clock)
        status == GlucoseStatus.CriticalLow -> Chip(s(R.string.state_very_low), ChipKind.Risk, icon = VoltikIcons.Warn)
        status == GlucoseStatus.Low -> Chip(s(R.string.state_low), ChipKind.Risk, icon = VoltikIcons.Warn)
        status == GlucoseStatus.CriticalHigh -> Chip(s(R.string.state_very_high), ChipKind.Risk, icon = VoltikIcons.Warn)
        status == GlucoseStatus.High -> Chip(s(R.string.state_high), ChipKind.Warn, icon = VoltikIcons.ArrowUp)
        advice == ForecastAdvice.MayDrop -> Chip(s(R.string.state_falling), ChipKind.Warn, icon = VoltikIcons.Warn)
        advice == ForecastAdvice.MayRise -> Chip(s(R.string.state_rising), ChipKind.Warn, icon = VoltikIcons.Warn)
        else -> Chip(s(R.string.state_ok), ChipKind.Ok, icon = VoltikIcons.Check)
    }
}

/**
 * The experimental forecast when it asks for attention: the value, the hour, the likely
 * interval and what to have at hand. Never a basis for a dose (SRS UC113). TalkBack reads
 * the card again when it changes.
 */
@Composable
private fun ForecastCard(p: Prediction, advice: ForecastAdvice, inRange: Boolean) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val target = p.targetAt ?: env.clock.instant().plus(Duration.ofMinutes(p.minutesAhead.toLong()))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.high.bg).border(1.dp, c.high.border, RoundedCornerShape(22.dp))
            .padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Tag(s(R.string.home_forecast_experimental))
        Display(s(R.string.forecast_about, glucoseNumber(p.valueMgDl), timeOf(target)), 21)
        if (inRange && advice == ForecastAdvice.MayDrop) Body(s(R.string.forecast_now_ok), bold = true)
        val between = if (p.ciLowMgDl != null && p.ciHighMgDl != null) s(R.string.forecast_between, glucoseNumber(p.ciLowMgDl), glucoseNumber(p.ciHighMgDl)) + " " else ""
        Body(
            between + (if (advice == ForecastAdvice.MayDrop) s(R.string.forecast_sugar) + " " else "") +
                s(R.string.home_forecast_no_doses),
        )
        if (advice == ForecastAdvice.MayDrop) VButton(s(R.string.plan_title), { env.go(PlanRoute()) }, Modifier.padding(top = 2.dp), small = true, full = true)
        VButton(s(R.string.home_confirm_finger), { env.go(FingerstickRoute) }, variant = BtnVariant.Ghost, small = true, full = true)
    }
}

/** Already low: no forecast, only what helps now. */
@Composable
private fun LowCard(held: GlucoseReading?, latest: GlucoseReading?, very: Boolean) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.low.bg).border(1.dp, c.low.border, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Display(s(R.string.lowcard_title), 20, color = c.low.fg)
        Body(s(R.string.lowcard_body))
        HeldLine(held, latest)
        ButtonPair(
            { VButton(s(R.string.plan_title), { env.go(PlanRoute()) }, it, small = true) },
            { VButton(s(R.string.alert_measure), { env.go(FingerstickRoute) }, it, variant = BtnVariant.Soft, small = true) },
        )
        if (very) {
            Muted(s(R.string.lowcard_112))
            Call112(Modifier.fillMaxWidth())
        }
    }
}

/** What the finger-prick said, and what the sensor says since, when they do not agree. */
@Composable
private fun HeldLine(held: GlucoseReading?, latest: GlucoseReading?) {
    if (held == null || latest?.measuredAt == held.measuredAt) return
    val prick = s(R.string.held_prick, timeOf(held.measuredAt), glucoseText(held.valueMgDl))
    val other = latest?.takeIf { it.source != ReadingSource.Fingerstick }
    Body(
        if (other == null) prick
        else prick + " " + s(R.string.held_sensor, glucoseText(other.valueMgDl)),
    )
}

/** Very high: what the person agreed with the doctor, never a dose. */
@Composable
private fun HighCard(held: GlucoseReading?, latest: GlucoseReading?) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.low.bg).border(1.dp, c.low.border, RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Display(s(R.string.highcard_title), 20, color = c.low.fg)
        Body(s(R.string.highcard_body))
        HeldLine(held, latest)
        ButtonPair(
            { VButton(s(R.string.plan_title), { env.go(PlanRoute(high = true)) }, it, small = true) },
            { VButton(s(R.string.alert_measure), { env.go(FingerstickRoute) }, it, variant = BtnVariant.Soft, small = true) },
        )
    }
}

/** Two buttons side by side with the same height, or one under the other with large text. */
@Composable
private fun ButtonPair(one: @Composable (Modifier) -> Unit, two: @Composable (Modifier) -> Unit) {
    if (largeText()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { one(Modifier.fillMaxWidth()); two(Modifier.fillMaxWidth()) }
    } else {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { one(Modifier.weight(1f).fillMaxHeight()); two(Modifier.weight(1f).fillMaxHeight()) }
    }
}

/** No value to trust: why, as far as we know, and what the person can do meanwhile. */
@Composable
private fun StaleCard(none: Boolean, sensor: SensorState?, reload: () -> Unit) {
    val env = LocalEnv.current
    val (title, body) = when {
        sensor == SensorState.WarmingUp ->
            s(R.string.stale_warming_title) to
                s(R.string.stale_warming_body)
        sensor == SensorState.Ended ->
            s(R.string.stale_ended_title) to
                s(R.string.stale_ended_body)
        none ->
            s(R.string.stale_none_title) to
                s(R.string.stale_none_body)
        !env.online ->
            s(R.string.stale_offline_title) to
                s(R.string.stale_offline_body)
        else ->
            s(R.string.stale_title) to
                s(R.string.stale_body)
    }
    VCard(padding = 16.dp) {
        Display(title, 19)
        Body(body, Modifier.padding(top = 6.dp, bottom = 12.dp))
        val finger = s(R.string.log_fingerstick)
        // Trying again does not help a sensor that is warming up or has ended.
        if (none || sensor == SensorState.WarmingUp || sensor == SensorState.Ended) VButton(finger, { env.go(FingerstickRoute) }, small = true, full = true)
        else ButtonPair(
            { VButton(s(R.string.stale_retry), reload, it, small = true) },
            { VButton(finger, { env.go(FingerstickRoute) }, it, variant = BtnVariant.Soft, small = true) },
        )
    }
}

/** The most urgent alert still to confirm: one line that opens the alerts. */
@Composable
private fun PendingAlert(alert: Alert, now: Instant) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val tone = if (alert.severity == AlertSeverity.Critical) c.low else c.high
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(tone.bg).border(1.dp, tone.border, shape)
            .clickable(role = Role.Button) { env.go(AlertsRoute) }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(VoltikIcons.Warn, null, Modifier.size(24.dp), tint = tone.fg)
        Column(Modifier.weight(1f)) {
            Body(alert.title, bold = true, color = tone.fg)
            Body(s(R.string.home_alert_pending, ago(alert.triggeredAt, now)), size = 15, color = tone.fg)
        }
        Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = tone.fg)
    }
}

/** While the 15 minutes after a low are running. */
@Composable
private fun RecheckCard(now: Instant) {
    val env = LocalEnv.current
    val at = env.prefs.recheckAt?.let(Instant::ofEpochMilli) ?: return
    // An hour later nobody is waiting any more.
    if (Duration.between(at, now).toMinutes() > 60) return
    VList {
        row {
            Li(
                if (now.isBefore(at)) s(R.string.recheck_at, timeOf(at)) else s(R.string.recheck_now),
                s(R.string.recheck_sub), lead = { LeadIcon(VoltikIcons.Clock) }, onClick = { env.go(RecheckRoute) },
            )
        }
    }
}

/** Fewer and larger choices, for "Tamanho grande". */
@Composable
private fun BigActions() {
    val env = LocalEnv.current
    val day = env.today.toEpochDay()
    listOf(
        Triple(VoltikIcons.Cup, s(R.string.log_meal), MealRoute(day) as Any),
        Triple(VoltikIcons.Syringe, s(R.string.log_insulin), InsulinRoute(day)),
        Triple(VoltikIcons.Run, s(R.string.log_activity), ActivityRoute(day)),
        Triple(VoltikIcons.Drop, s(R.string.log_fingerstick), FingerstickRoute),
    ).forEachIndexed { i, (icon, label, route) ->
        VButton(label, { env.go(route) }, Modifier.heightIn(min = 72.dp), variant = if (i == 0) BtnVariant.Primary else BtnVariant.Soft, full = true, icon = icon)
    }
}

/** The last 3 or 24 hours, with what was logged on the line; the forecast, dashed, goes with the 3 hours. */
@Composable
private fun RecentCard(recent: List<GlucoseReading>, diary: DiaryDay?, yesterday: DiaryDay?, prediction: Prediction?, now: Instant, showForecast: Boolean) {
    val env = LocalEnv.current
    val t = env.thresholds
    var wholeDay by rememberSaveable { mutableStateOf(false) }
    val from = now.minus(Duration.ofHours(if (wholeDay) 24 else 3))
    val curve = prediction?.curve?.takeIf { it.isNotEmpty() && !wholeDay }
    val total = Duration.between(from, now).seconds + (if (curve != null) prediction.minutesAhead * 60L else 0L)
    fun x(at: Instant) = Duration.between(from, at).seconds.toFloat() / total
    val shown = recent.filter { !it.measuredAt.isBefore(from) }
    val points = shown.map { ChartPoint(x(it.measuredAt), it.valueMgDl) }
    val joined = shown.any { it.source != ReadingSource.Fingerstick }
    val last = points.lastOrNull()?.x ?: 1f
    val forecast = curve?.mapIndexed { i, v -> ChartPoint(last + (1f - last) * (i + 1) / curve.size, v) }.orEmpty()
    val marks = listOfNotNull(yesterday?.takeIf { wholeDay }, diary).flatMap { day ->
        day.items.filter { it.eaten }.mapNotNull { it.at }.distinct().map { it to VoltikIcons.Cup } +
            day.insulin.map { it.at to VoltikIcons.Syringe } + day.activities.map { it.startedAt to VoltikIcons.Run }
    }.filter { (at, _) -> at.isAfter(from) && !at.isAfter(now) }.map { (at, icon) -> ChartMark(x(at), icon) }
    // 24 hours: midnight, 6, 12 and 18 below the line, leaving room for "agora".
    val hours = if (!wholeDay) emptyList() else (0L..4L).map { from.atZone(env.clock.zone).toLocalDate().atStartOfDay(env.clock.zone).plusHours(it * 6 + from.atZone(env.clock.zone).hour / 6 * 6) .toInstant() }
        .filter { it.isAfter(from) && x(it) < 0.86f && x(it) > 0.04f }
    VCard(padding = 16.dp) {
        CardHeader(if (wholeDay) s(R.string.home_last_24h) else s(R.string.home_last_3h)) {
            VButton(s(R.string.home_see_day), { env.requests.historyDay = env.today; env.tab(HistoryRoute) }, variant = BtnVariant.Ghost, small = true)
        }
        Seg(listOf(s(R.string.hours_3), s(R.string.hours_24)), if (wholeDay) 1 else 0, { wholeDay = it == 1 }, Modifier.padding(top = 4.dp, bottom = 12.dp))
        if (points.size > 1) {
            // A new period draws its own line.
            key(wholeDay) {
                TimeChart(
                    points, if (wholeDay) s(R.string.chart_last24h_a11y) else s(R.string.chart_last3h_a11y), height = 148.dp, loose = if (joined) shown.indices.filter { shown[it].source == ReadingSource.Fingerstick }.toSet() else emptySet(), forecast = forecast, marks = marks,
                    // The forecast's own hour does not fit beside "agora"; it is written in the forecast.
                    xLabels = (if (wholeDay) hours.map { timeOf(it) } else listOf(timeOf(from))) + s(R.string.now),
                    xAt = (if (wholeDay) hours.map { x(it) } else listOf(0f)) + x(now),
                    low = t.targetMin, high = t.targetMax,
                    // An hour without the sensor stays a gap. Finger-pricks alone are always far apart.
                    maxGap = if (joined) 3_600f / total else 1f,
                )
            }
        } else Muted(s(R.string.home_chart_none), size = 16)
        Muted(s(R.string.home_range, glucoseNumber(t.targetMin), glucoseText(t.targetMax)), Modifier.padding(top = 8.dp))
        if (prediction != null && showForecast && !wholeDay) {
            val target = prediction.targetAt ?: now.plus(Duration.ofMinutes(prediction.minutesAhead.toLong()))
            Muted(s(R.string.home_forecast_line, glucoseNumber(prediction.valueMgDl), timeOf(target)), Modifier.padding(top = 4.dp))
        }
    }
}

// ---------- the day so far ----------

/** "Hoje": what was logged and the next planned meal, on the way to the diary. */
@Composable
private fun TodayCard(day: DiaryDay) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val open = { env.requests.diaryDay = env.today; env.tab(DiaryRoute) }
    val rapid = day.insulin.filter { it.kind == InsulinKind.Rapid }.sumOf { it.units }
    val facts = listOf(
        "${num(day.eatenCarbs)} g" to s(R.string.today_carbs),
        "${num(rapid)} U" to s(R.string.sum_rapid),
        minutesText(day.activeMinutes) to s(R.string.sum_active),
    )
    VCard(padding = 16.dp) {
        CardHeader(s(R.string.today)) { VButton(s(R.string.home_see_diary), open, variant = BtnVariant.Ghost, small = true) }
        val fact: @Composable (Pair<String, String>, Modifier) -> Unit = { (value, label), m ->
            Column(m.semantics(mergeDescendants = true) { }) {
                Display(value, 21)
                Muted(label)
            }
        }
        if (largeText()) Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { facts.forEach { fact(it, Modifier) } }
        else Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { facts.forEach { fact(it, Modifier.weight(1f)) } }
        day.nextPlanned?.let { (slot, _) ->
            val dishes = day.meals[slot].orEmpty().filter { !it.eaten }.joinToString(", ") { it.foodName }
            HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), thickness = 1.dp, color = c.border)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = open).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconBadge(mealIcon(slot))
                Column(Modifier.weight(1f)) {
                    Muted(s(R.string.home_next_meal))
                    Body("${mealName(slot)}: $dishes", bold = true)
                }
                Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
            }
        }
    }
}

// ---------- sensor and connections ----------

/** The sensor, wide and first; the internet and the heart rate under it. Only the sensor with [onlySensor]. */
@Composable
private fun ConnectionsCard(sensor: SensorInfo, heart: HeartRate?, now: Instant, onlySensor: Boolean = false, hasWatch: Boolean? = null, syncedAt: Instant? = null) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape)) {
        SensorBlock(sensor, now)
        if (onlySensor) return@Column
        HorizontalDivider(thickness = 1.dp, color = c.border)
        val internet: @Composable (Modifier) -> Unit = { m ->
            LinkCell(
                if (env.online) VoltikIcons.Wifi else VoltikIcons.Wifioff, s(R.string.home_internet),
                if (env.online) s(R.string.home_internet_on) else s(R.string.home_internet_off),
                syncedAt?.let { s(R.string.home_synced, ago(it, now)) }, m, warn = !env.online,
            )
        }
        // The list of devices could not be loaded: nothing is said about a watch.
        if (heart == null && hasWatch == null) {
            internet(Modifier.fillMaxWidth())
            return@Column
        }
        val rate: @Composable (Modifier) -> Unit = { m ->
            val open = m.clickable(role = Role.Button) { env.go(DevicesRoute) }
            when {
                heart != null -> LinkCell(VoltikIcons.Heart, s(R.string.home_heart), s(R.string.home_bpm, heart.bpm), ago(heart.measuredAt, now), open)
                hasWatch == true -> LinkCell(VoltikIcons.Heart, s(R.string.home_heart), "—", s(R.string.home_heart_none), open)
                else -> LinkCell(VoltikIcons.Watch, s(R.string.home_watch), s(R.string.home_watch_connect), s(R.string.home_watch_none), open)
            }
        }
        if (largeText()) {
            internet(Modifier.fillMaxWidth())
            HorizontalDivider(thickness = 1.dp, color = c.border)
            rate(Modifier.fillMaxWidth())
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                internet(Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
                rate(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SensorBlock(sensor: SensorInfo, now: Instant) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    // The state in words, with its colour and icon.
    val state: Triple<ImageVector, String, Color>? = when (sensor.state) {
        SensorState.Connected -> Triple(VoltikIcons.Check, sensorWord(sensor.state), c.inRange.fg)
        SensorState.WarmingUp -> Triple(VoltikIcons.Clock, sensorWord(sensor.state), c.textSecondary)
        SensorState.NoData -> Triple(VoltikIcons.Clock, sensorWord(sensor.state), c.textSecondary)
        SensorState.Lost -> Triple(VoltikIcons.Warn, sensorWord(sensor.state), c.high.fg)
        SensorState.Ended -> Triple(VoltikIcons.Warn, sensorWord(sensor.state), c.high.fg)
        SensorState.None, SensorState.Unknown -> null
    }
    val last = sensor.lastData?.takeIf { sensor.state != SensorState.WarmingUp && sensor.state != SensorState.Ended }
        ?.let { s(R.string.home_sensor_last, ago(it, now)) }
    val todo = when (sensor.state) {
        SensorState.Connected -> null
        SensorState.None -> s(R.string.home_sensor_none)
        SensorState.Unknown -> s(R.string.home_sensor_unknown)
        SensorState.WarmingUp -> s(R.string.home_sensor_warming_body)
        SensorState.NoData -> if (env.online) null else s(R.string.home_sensor_offline)
        SensorState.Lost -> s(R.string.home_sensor_near)
        SensorState.Ended -> s(R.string.home_sensor_ended_body)
    }
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { env.go(DevicesRoute) }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(VoltikIcons.Sensor)
            Column(Modifier.weight(1f)) {
                Body(if (sensor.state == SensorState.None) s(R.string.home_sensor_none_title) else s(R.string.home_sensor), bold = true)
                if (state != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(state.first, null, Modifier.size(16.dp), tint = state.third)
                            Body(state.second, size = 15, bold = true, color = state.third, lineHeight = 1.35)
                        }
                        if (last != null) Muted(last)
                    }
                } else if (todo != null) Muted(todo)
            }
            Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
        }
        if (state != null && todo != null) Body(todo, Modifier.padding(top = 10.dp), size = 16)
        sensor.daysLeft?.let { days -> SensorLife(days, sensor) }
    }
}

/** How long until the sensor must be changed, with a thin bar for the part already used. */
@Composable
private fun SensorLife(days: Int, sensor: SensorInfo) {
    val c = VoltikTheme.colors
    val soon = days <= CHANGE_SOON_DAYS
    val ready = " " + s(R.string.home_change_ready)
    val past = sensor.changeAt != null && days <= 0 && sensor.used == 1f
    val text = when {
        days < 0 || past -> s(R.string.home_change_past)
        days == 0 -> sensor.changeAt?.let { s(R.string.home_change_today, timeOf(it)) }.orEmpty() + ready
        days == 1 -> s(R.string.home_change_tomorrow) + ready
        days <= CHANGE_SOON_DAYS -> s(R.string.home_change_days, days) + ready
        else -> s(R.string.home_change_days, days)
    }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        sensor.used?.let { used ->
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.gaugeTrack)) {
                Box(Modifier.fillMaxWidth(used.coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).then(if (soon) Modifier.background(c.high.dot) else Modifier.background(Brand.Gradient)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (soon) Icon(VoltikIcons.Warn, null, Modifier.size(20.dp), tint = c.high.fg)
            Body(text, Modifier.weight(1f), size = 15, bold = soon, color = if (soon) c.high.fg else c.textMuted, lineHeight = 1.35)
            if (!soon && !largeText()) sensor.battery?.let { Muted(s(R.string.home_battery, it)) }
        }
    }
}

/** A small fact with its name above it and, for a measurement, how old it is. */
@Composable
private fun LinkCell(icon: ImageVector, label: String, value: String, note: String?, modifier: Modifier = Modifier, warn: Boolean = false) {
    val c = VoltikTheme.colors
    Column(modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 14.dp).semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = if (warn) c.high.fg else c.interactive)
            Muted(label)
        }
        Display(value, 18, color = if (warn) c.high.fg else c.textPrimary)
        if (note != null) Muted(note)
    }
}

/** One sentence from Iris about the person's own records, and the way to talk to it. */
@Composable
private fun IrisCard(text: String) {
    val env = LocalEnv.current
    val shape = RoundedCornerShape(22.dp)
    val tint = Brush.linearGradient(listOf(Brand.Aqua.copy(alpha = 0.16f), Brand.Sky.copy(alpha = 0.20f)))
    Row(Modifier.fillMaxWidth().clip(shape).background(tint).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IrisMark(size = 44.dp)
        Column(Modifier.weight(1f)) {
            Body("Iris", Modifier.semantics { heading() }, bold = true)
            Body(richText(text), Modifier.padding(top = 2.dp), size = 16)
            VButton(s(R.string.iris_talk), { env.tab(IrisRoute) }, Modifier.offset(x = (-4).dp), variant = BtnVariant.Ghost, small = true)
        }
    }
}
