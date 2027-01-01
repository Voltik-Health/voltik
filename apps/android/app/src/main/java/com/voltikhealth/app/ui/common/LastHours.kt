package com.voltikhealth.app.ui.common

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.ForecastAdvice
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.LastValue
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.SeriesPoint
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.CardHeader
import com.voltikhealth.app.ui.kit.ChartMark
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.root.LocalEnv
import java.time.Duration
import java.time.Instant

// How the glucose of now and of the last hours is shown, the same to the person and to who follows them.

/** One state only, under the ring: colour, icon and words together (accessibility.md §1). [measuredAt] is null without any value. */
@Composable
fun StateChip(status: GlucoseStatus, advice: ForecastAdvice?, measuredAt: Instant?, now: Instant, modifier: Modifier = Modifier) {
    when {
        measuredAt == null -> Chip(s(R.string.state_none), ChipKind.Plain, modifier, icon = VoltikIcons.Clock)
        status == GlucoseStatus.Stale -> Chip(s(R.string.state_old_ago, ago(measuredAt, now)), ChipKind.Plain, modifier, icon = VoltikIcons.Clock)
        status == GlucoseStatus.CriticalLow -> Chip(s(R.string.state_very_low), ChipKind.Risk, modifier, icon = VoltikIcons.Warn)
        status == GlucoseStatus.Low -> Chip(s(R.string.state_low), ChipKind.Risk, modifier, icon = VoltikIcons.Warn)
        status == GlucoseStatus.CriticalHigh -> Chip(s(R.string.state_very_high), ChipKind.Risk, modifier, icon = VoltikIcons.Warn)
        status == GlucoseStatus.High -> Chip(s(R.string.state_high), ChipKind.Warn, modifier, icon = VoltikIcons.ArrowUp)
        advice == ForecastAdvice.MayDrop -> Chip(s(R.string.state_falling), ChipKind.Warn, modifier, icon = VoltikIcons.Warn)
        advice == ForecastAdvice.MayRise -> Chip(s(R.string.state_rising), ChipKind.Warn, modifier, icon = VoltikIcons.Warn)
        else -> Chip(s(R.string.state_ok), ChipKind.Ok, modifier, icon = VoltikIcons.Check)
    }
}

/** "2 alertas por ver"; red when one of them is dangerous. */
@Composable
fun ToSee(count: Int, critical: Boolean, compact: Boolean = false) =
    Chip(pluralStringResource(R.plurals.alerts_to_see, count, count), if (critical) ChipKind.Risk else ChipKind.Warn, icon = if (compact) null else VoltikIcons.Bell, compact = compact)

/** A forecast that asks for nothing: one line, with the hour it is for. */
@Composable
fun ForecastLine(p: Prediction, now: Instant, modifier: Modifier = Modifier) {
    val target = p.targetAt ?: now.plus(Duration.ofMinutes(p.minutesAhead.toLong()))
    Muted(s(R.string.home_forecast_line, glucoseNumber(p.valueMgDl), timeOf(target)), modifier)
}

/** A value of the chart; [loose] is a finger-prick among a sensor's readings: a dot of its own, off the line. */
data class TimedValue(val at: Instant, val mgDl: Int, val loose: Boolean = false)

private val JOINED: Duration = Duration.ofHours(1)

/**
 * The points of someone else's chart, ending in their [latest] value. They come in groups of
 * minutes without the source: one far from all the others is a dot, or it would not be seen.
 */
fun timedValues(series: List<SeriesPoint>, latest: LastValue?, limits: Thresholds): List<TimedValue> {
    val all = series.filter { latest == null || it.at.isBefore(latest.measuredAt) }.map { it.at to it.shown(limits) } + listOfNotNull(latest?.let { it.measuredAt to it.valueMgDl })
    fun far(a: Int, b: Int) = all.getOrNull(a)?.let { (at, _) -> Duration.between(at, all[b].first).abs() > JOINED } ?: true
    return all.mapIndexed { i, (at, value) -> TimedValue(at, value, loose = far(i - 1, i) && far(i + 1, i)) }
}

/**
 * The last 3 or 24 hours, with what was logged on the line; the forecast, dashed, goes with
 * the 3 hours. [foot] is told which of the two is on screen.
 */
@Composable
fun LastHoursCard(
    values: List<TimedValue>,
    marks: List<Pair<Instant, ImageVector>>,
    limits: Thresholds,
    forecast: Prediction?,
    now: Instant,
    action: (@Composable () -> Unit)? = null,
    foot: @Composable ColumnScope.(wholeDay: Boolean) -> Unit,
) {
    val zone = LocalEnv.current.clock.zone
    var chosen by rememberSaveable { mutableStateOf<Boolean?>(null) }
    // With nothing in 3 hours the day comes first: the values of a Dexcom account are always older than that.
    val wholeDay = chosen ?: now.minus(Duration.ofHours(3)).let { start -> values.count { !it.at.isBefore(start) } < 2 && values.size > 1 }
    val from = now.minus(Duration.ofHours(if (wholeDay) 24 else 3))
    val curve = forecast?.curve?.takeIf { it.isNotEmpty() && !wholeDay }
    val total = Duration.between(from, now).seconds + (if (curve != null) forecast.minutesAhead * 60L else 0L)
    fun x(at: Instant) = Duration.between(from, at).seconds.toFloat() / total
    val shown = values.filter { !it.at.isBefore(from) }
    val points = shown.map { ChartPoint(x(it.at), it.mgDl) }
    val joined = shown.any { !it.loose }
    val last = points.lastOrNull()?.x ?: 1f
    val dashed = curve?.mapIndexed { i, v -> ChartPoint(last + (1f - last) * (i + 1) / curve.size, v) }.orEmpty()
    val placed = marks.filter { (at, _) -> at.isAfter(from) && !at.isAfter(now) }.map { (at, icon) -> ChartMark(x(at), icon) }
    // 24 hours: midnight, 6, 12 and 18 below the line, leaving room for "agora".
    val hours = if (!wholeDay) emptyList() else from.atZone(zone).let { start -> (0L..4L).map { start.toLocalDate().atStartOfDay(zone).plusHours(it * 6 + start.hour / 6 * 6).toInstant() } }
        .filter { it.isAfter(from) && x(it) < 0.86f && x(it) > 0.04f }
    VCard(padding = 16.dp) {
        CardHeader(if (wholeDay) s(R.string.home_last_24h) else s(R.string.home_last_3h), action)
        Seg(listOf(s(R.string.hours_3), s(R.string.hours_24)), if (wholeDay) 1 else 0, { chosen = it == 1 }, Modifier.padding(top = 4.dp, bottom = 12.dp))
        if (points.size > 1) {
            // A new period draws its own line.
            key(wholeDay) {
                TimeChart(
                    points, if (wholeDay) s(R.string.chart_last24h_a11y) else s(R.string.chart_last3h_a11y), height = 148.dp,
                    loose = if (joined) shown.indices.filter { shown[it].loose }.toSet() else emptySet(), forecast = dashed, marks = placed,
                    // The forecast's own hour does not fit beside "agora"; it is written in the forecast.
                    xLabels = (if (wholeDay) hours.map { timeOf(it) } else listOf(timeOf(from))) + s(R.string.now),
                    xAt = (if (wholeDay) hours.map { x(it) } else listOf(0f)) + x(now),
                    low = limits.targetMin, high = limits.targetMax,
                    // An hour without the sensor stays a gap. Finger-pricks alone are always far apart.
                    maxGap = if (joined) JOINED.seconds.toFloat() / total else 1f,
                )
            }
        } else Muted(s(R.string.home_chart_none), size = 16)
        foot(wholeDay)
    }
}
