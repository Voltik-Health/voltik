package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.ForecastAdvice
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.forecastAdvice
import com.voltikhealth.app.domain.mostUrgent
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.minutesAgo
import com.voltikhealth.app.domain.statusOf
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.CardHeader
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.GlucoseLineChart
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.OfflineCard
import com.voltikhealth.app.ui.kit.OffStrip
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.StatusChip
import com.voltikhealth.app.ui.kit.StatusDot
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.HistoryRoute
import com.voltikhealth.app.ui.root.IrisRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.ProfileRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration

/** The header of the patient's main screens: title, bell and the avatar that opens the profile. */
@Composable
fun PatientTopBar(title: String, subtitle: String? = null) {
    val env = LocalEnv.current
    val initials = com.voltikhealth.app.domain.initialsOf(env.ready.user.fullName)
    TopBar(title, subtitle) {
        IconCircle(VoltikIcons.Bell, stringResource(R.string.a11y_notifications), {
            env.requests.openHistoryAlerts = true
            env.tab(HistoryRoute)
        })
        Avatar(initials, onClick = { env.go(ProfileRoute) }, label = stringResource(R.string.a11y_profile))
    }
}

/** Banner on every patient screen but the home screen, while offline. */
@Composable
fun OfflineStripIfNeeded() {
    if (!LocalEnv.current.online) OffStrip()
}

private data class HomeData(
    val latest: com.voltikhealth.app.domain.GlucoseReading?,
    val prediction: com.voltikhealth.app.domain.Prediction?,
    /** The last 24 hours, oldest first, with their times. */
    val day: List<com.voltikhealth.app.domain.GlucoseReading>,
    val sensor: com.voltikhealth.app.domain.Device?,
    val diary: com.voltikhealth.app.domain.DiaryDay?,
    val insight: String?,
    val alerts: List<com.voltikhealth.app.domain.Alert> = emptyList(),
    val heartRate: com.voltikhealth.app.domain.HeartRate? = null,
)

/** How often the screens with the live value ask for the latest reading. */
const val REFRESH_MS = 60_000L
private const val CLOCK_TICK_MS = 30_000L
private val HEART_RATE_SHOWN: Duration = Duration.ofHours(24)
private const val PREDICTION_TIMEOUT_MS = 3_000L

/**
 * The experimental forecast under the gauge: the time it is for, the likely values
 * and what they mean for the person now (forecastAdvice). A risk of a low is shown
 * with the warning colour, icon and words (accessibility.md §1), and TalkBack reads
 * the card again when it changes.
 */
@Composable
private fun ForecastCard(p: Prediction, now: GlucoseStatus, t: com.voltikhealth.app.domain.Thresholds) {
    val c = VoltikTheme.colors
    val advice = forecastAdvice(p, now, t)
    val tone = when (advice) {
        ForecastAdvice.AlreadyLow -> c.low
        ForecastAdvice.MayDrop, ForecastAdvice.MayRise -> c.high
        else -> null
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(tone?.bg ?: c.background)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Tag(stringResource(R.string.home_forecast_experimental))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (tone != null) VoltikIcons.Warn else VoltikIcons.Target, null, Modifier.size(24.dp), tint = tone?.fg ?: c.textPrimary)
            val target = p.targetAt
            Body(
                if (target != null) stringResource(R.string.home_forecast_at, timeOf(target), p.valueMgDl)
                else stringResource(R.string.home_forecast, p.minutesAhead, p.valueMgDl),
                Modifier.weight(1f),
                bold = true,
            )
        }
        if (p.ciLowMgDl != null && p.ciHighMgDl != null) {
            Muted(stringResource(R.string.home_forecast_interval, p.ciLowMgDl, p.ciHighMgDl), size = 14)
        }
        when (advice) {
            ForecastAdvice.StaysInRange -> R.string.home_forecast_ok
            ForecastAdvice.MayDrop -> R.string.home_forecast_low
            ForecastAdvice.MayRise -> R.string.home_forecast_high
            ForecastAdvice.AlreadyLow -> R.string.home_forecast_now_low
            ForecastAdvice.None -> null
        }?.let { Body(stringResource(it), size = 16, bold = tone != null) }
        // SRS UC113: the forecast is never a basis for a dose (docs/prediction.md).
        Muted(stringResource(R.string.home_forecast_no_doses), size = 14)
    }
}

/** "Início": the glucose now, the forecast, the last 3 hours, devices, today and Iris. */
@Composable
fun HomeScreen() {
    val env = LocalEnv.current
    val repos = env.repos
    val load = rememberLoad {
        runCatching {
            coroutineScope {
                val now = env.clock.instant()
                val latest = async { repos.glucose.latest().getOrThrow() }
                // A slow forecast must never hold back the glucose value.
                val prediction = async { withTimeoutOrNull(PREDICTION_TIMEOUT_MS) { repos.glucose.prediction().getOrNull() } }
                val range = async { repos.glucose.range(now.minus(Duration.ofHours(24)), now.plusSeconds(1)).getOrNull().orEmpty() }
                val devices = async { repos.devices.devices().getOrNull().orEmpty() }
                val diary = async { repos.diary.day(env.today).getOrNull() }
                val insight = async { repos.iris.insight().getOrNull() }
                val alerts = async { repos.alerts.pending().getOrNull().orEmpty() }
                val heartRate = async { repos.devices.latestHeartRate().getOrNull() }
                HomeData(
                    latest.await(),
                    prediction.await(),
                    range.await(),
                    devices.await().firstOrNull { it.kind == DeviceKind.CgmSensor },
                    diary.await(),
                    insight.await(),
                    alerts.await(),
                    heartRate.await(),
                )
            }
        }
    }
    // A new reading arrives every few minutes: refresh while the screen is open, so the
    // value, the trend and the colour of the ring follow the day.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(REFRESH_MS)
            load.reload()
        }
    }
    // The watch data that was waiting when the app opened has just been sent.
    androidx.compose.runtime.LaunchedEffect(repos.devices) { repos.devices.sharingChanges.collect { load.reload() } }
    // The screen's clock: when refreshes fail (no network, the API down) the last data
    // stays on screen, and this is what turns it "out of date" and hides the forecast.
    val now by produceState(env.clock.instant()) {
        while (true) {
            kotlinx.coroutines.delay(CLOCK_TICK_MS)
            value = env.clock.instant()
        }
    }
    Column(Modifier.fillMaxSize()) {
        PatientTopBar(stringResource(R.string.home_hello, env.ready.user.firstName), longDate(env.today))
        ScrollBody {
            if (!env.online) OfflineCard(null)
            com.voltikhealth.app.ui.kit.Loaded(load) { d -> HomeContent(d, now) }
        }
    }
}

@Composable
private fun HomeContent(d: HomeData, now: java.time.Instant) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val t = env.thresholds
    val status = statusOf(d.latest, t, now)
    val ago = d.latest?.let { minutesAgo(it, now) }

    // Hero: gauge, status, forecast and the last three hours.
    Column(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(28.dp)).background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(28.dp)).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlucoseGauge(d.latest?.valueMgDl, status, d.latest?.trend ?: Trend.Unknown, Modifier.padding(top = 4.dp, bottom = 10.dp))
        ChipRow(center = true) {
            StatusChip(status, minutesAgo = ago)
            Chip(stringResource(R.string.home_range, t.targetMin, t.targetMax), ChipKind.Plain)
        }
        val prediction = d.prediction?.takeIf { status != GlucoseStatus.Stale && it.isCurrent(now) }
        if (prediction != null) ForecastCard(prediction, status, t)
        // The last 3 hours with the forecast (prototype), or the whole day (DVT-80: 24 h chart).
        var hours by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(3) }
        val shown = d.day.filter { !it.measuredAt.isBefore(now.minus(Duration.ofHours(hours.toLong()))) }.map { it.valueMgDl }
        if (d.day.size > 1) {
            com.voltikhealth.app.ui.kit.Seg(
                listOf(stringResource(R.string.home_last_3h), stringResource(R.string.home_last_24h)),
                if (hours == 3) 0 else 1, { hours = if (it == 0) 3 else 24 },
                Modifier.padding(top = 14.dp),
            )
        }
        if (shown.size > 1) {
            val forecast = prediction?.curve?.takeIf { it.isNotEmpty() && hours == 3 }
            GlucoseLineChart(
                com.voltikhealth.app.data.repo.RemoteGlucoseRepository.downsample(shown, 180),
                Modifier.padding(top = 14.dp),
                height = 110.dp,
                prediction = forecast,
                xLabels = if (hours == 3) {
                    listOf(stringResource(R.string.ago_h, 3), stringResource(R.string.ago_h, 2), stringResource(R.string.ago_h, 1), stringResource(R.string.now)) +
                        (if (forecast != null) listOf(stringResource(R.string.in_min, prediction.minutesAhead)) else emptyList())
                } else {
                    listOf(stringResource(R.string.ago_h, 24), stringResource(R.string.ago_h, 18), stringResource(R.string.ago_h, 12), stringResource(R.string.ago_h, 6), stringResource(R.string.now))
                },
                low = t.targetMin,
                high = t.targetMax,
                description = stringResource(if (hours == 3) R.string.chart_last3h_a11y else R.string.chart_last24h_a11y),
            )
        }
    }

    // Active alerts banner when there is an unacknowledged warning/critical alert.
    // Not in the example data: there the prototype's alert arrives by itself after 15 s
    // (PatientAlerts), and a banner from the start would show the same alert twice.
    d.alerts.takeUnless { env.isDemo }.orEmpty().mostUrgent(now)?.let { active ->
        com.voltikhealth.app.ui.kit.Note(
            VoltikIcons.Warn,
            active.title,
            Modifier.padding(bottom = 14.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) {
                env.requests.openHistoryAlerts = true
                env.tab(HistoryRoute)
            },
            risk = true,
        )
    }

    // Sensor and internet.
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val sensorOk = d.sensor?.status == DeviceStatus.Active && status != GlucoseStatus.Stale
        ConnTile(
            if (sensorOk) c.inRange.dot else if (d.sensor == null) c.stale.dot else c.low.dot,
            stringResource(R.string.home_sensor),
            when {
                d.sensor == null -> stringResource(R.string.home_sensor_none)
                d.sensor.lastSyncedAt != null -> stringResource(R.string.home_sensor_bt, ago(d.sensor.lastSyncedAt, now))
                else -> stringResource(R.string.device_disconnected)
            },
            onClick = { env.go(DevicesRoute) },
        )
        ConnTile(
            if (env.online) c.inRange.dot else c.low.dot,
            stringResource(R.string.home_internet),
            stringResource(if (env.online) R.string.home_synced else R.string.home_no_network),
        )
    }

    // Heart rate of the watch, always with its age: it comes every 15 minutes at best. Not the one of a watch no longer used.
    d.heartRate?.takeIf { it.measuredAt > now.minus(HEART_RATE_SHOWN) }?.let { h ->
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            ConnTile(
                stringResource(R.string.share_heart_rate),
                stringResource(R.string.home_heart_rate, h.bpm, ago(h.measuredAt, now)),
                onClick = { env.go(DevicesRoute) },
            ) { Icon(VoltikIcons.Heart, null, Modifier.size(24.dp), tint = c.interactive) }
        }
    }

    // Today.
    d.diary?.let { day ->
        VCard(Modifier.padding(bottom = 14.dp)) {
            CardHeader(stringResource(R.string.home_today)) {
                VButton(stringResource(R.string.home_see_diary), { env.tab(DiaryRoute) }, variant = BtnVariant.Ghost, small = true)
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Muted(stringResource(R.string.home_carbs))
                    Display(stringResource(R.string.grams, num(day.eatenCarbs)), 24)
                }
                Column(Modifier.weight(1f)) {
                    Muted(stringResource(R.string.home_next_meal))
                    val next = day.nextPlanned
                    if (next != null) {
                        Body("${mealName(next.first)} · ${next.second.foodName}", bold = true)
                        Tag(stringResource(R.string.planned), Modifier.padding(top = 2.dp))
                    } else {
                        Body(stringResource(R.string.home_nothing_planned), bold = true)
                    }
                }
            }
        }
    }

    // Iris.
    d.insight?.let { IrisCard(it) }
}

@Composable
private fun RowScope.ConnTile(dot: androidx.compose.ui.graphics.Color, title: String, sub: String, onClick: (() -> Unit)? = null) =
    ConnTile(title, sub, onClick) { StatusDot(dot) }

@Composable
private fun RowScope.ConnTile(title: String, sub: String, onClick: (() -> Unit)? = null, lead: @Composable () -> Unit) {
    val c = VoltikTheme.colors
    Row(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp).semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Column {
            Body(title, bold = true, size = 16)
            Muted(sub)
        }
    }
}

/** The Iris card: a short insight and "Falar com a Iris". */
@Composable
fun IrisCard(text: String, showAction: Boolean = true) {
    val env = LocalEnv.current
    VCard(Modifier.padding(bottom = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IrisMark(size = 44.dp)
            Column(Modifier.weight(1f)) {
                Body("Iris", bold = true, modifier = Modifier.padding(bottom = 4.dp))
                Body(text, lineHeight = 1.45)
                if (showAction) VButton(stringResource(R.string.iris_talk), { env.tab(IrisRoute) }, variant = BtnVariant.Ghost, small = true)
            }
        }
    }
    Gap(0.dp)
}
