package com.voltikhealth.app.ui.patient

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.domain.datesTitle
import com.voltikhealth.app.domain.periodStats
import com.voltikhealth.app.ui.common.AlertDays
import com.voltikhealth.app.ui.common.dayName
import com.voltikhealth.app.ui.common.ownReportId
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ChartMark
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.GlucoseLineChart
import com.voltikhealth.app.ui.kit.Kpis
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.periodDates
import com.voltikhealth.app.ui.kit.periodLabels
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.root.AlertsRoute
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.min
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private val PERIODS = listOf(Period.Day, Period.Week, Period.Month, Period.Custom)

/** "Histórico": the period in words, its line and four numbers, then readings, meals, alerts and reports. */
@Composable
fun HistoryScreen() {
    val env = LocalEnv.current
    var period by rememberSaveable { mutableStateOf(Period.Week) }
    var dayEpoch by rememberSaveable { mutableLongStateOf(env.today.toEpochDay()) }
    var fromDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(13).toEpochDay()) }
    var toDay by rememberSaveable { mutableLongStateOf(env.today.toEpochDay()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(env.requests.historyDay, env.requests.historyPeriod) {
        env.requests.historyDay?.let { period = Period.Day; dayEpoch = it.toEpochDay(); env.requests.historyDay = null }
        env.requests.historyPeriod?.let { period = it; env.requests.historyPeriod = null }
    }
    Column(Modifier.fillMaxSize()) {
        PatientTopBar(s(R.string.tab_history), if (period == Period.Day) longDate(LocalDate.ofEpochDay(dayEpoch)) else null)
        OfflineStripIfNeeded()
        ScrollBody {
            Seg(listOf(s(R.string.period_day), s(R.string.period_week), s(R.string.period_month), s(R.string.period_custom)), PERIODS.indexOf(period), { period = PERIODS[it] }, Modifier.padding(bottom = 14.dp))
            if (period == Period.Day) {
                val day = LocalDate.ofEpochDay(dayEpoch)
                DayHistory(day) { dayEpoch = it.toEpochDay() }
                HistoryTabs(tab, { tab = it }, day, day)
            } else {
                if (period == Period.Custom) Dates(LocalDate.ofEpochDay(fromDay), LocalDate.ofEpochDay(toDay)) { a, b -> fromDay = a.toEpochDay(); toDay = b.toEpochDay() }
                val (from, to) = periodDates(period, env.today, LocalDate.ofEpochDay(fromDay) to LocalDate.ofEpochDay(toDay))
                PeriodHistory(period, from, to)
                HistoryTabs(tab, { tab = it }, from, to)
            }
        }
    }
}

/** "De" and "Até" of a period chosen by the person, at most 90 days. */
@Composable
fun Dates(from: LocalDate, to: LocalDate, onChange: (LocalDate, LocalDate) -> Unit) {
    val env = LocalEnv.current
    var picking by remember { mutableStateOf<Int?>(null) }
    Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(s(R.string.period_from) to from, s(R.string.period_to) to to).forEachIndexed { i, (label, d) ->
            Column(Modifier.weight(1f)) {
                Body(label, size = 16, bold = true)
                VButton(shortDate(d), { picking = i }, Modifier.padding(top = 6.dp), variant = BtnVariant.Oauth, full = true, icon = VoltikIcons.Cal)
            }
        }
    }
    picking?.let { which ->
        DayPicker(if (which == 0) from else to, env.today, { picking = null }) { d ->
            if (which == 0) onChange(d, if (d.isAfter(to)) d else minOf(to, d.plusDays(89))) else onChange(if (d.isBefore(from)) d else maxOf(from, d.minusDays(89)), d)
        }
    }
}

private data class PeriodData(val now: PeriodStats?, val before: PeriodStats?, val line: List<Int>)

@Composable
fun rangeName(from: LocalDate, to: LocalDate): String = s(R.string.range_dates, shortDate(from), shortDate(to))

@Composable
private fun PeriodHistory(period: Period, from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val days = ChronoUnit.DAYS.between(from, to) + 1
    val load = rememberLoad(period, from, to, env.requests.version) {
        coroutineScope {
            val now = async { env.repos.glucose.stats(period, from, to) }
            val before = async { env.repos.glucose.stats(period, from.minusDays(days), from.minusDays(1)).getOrNull() }
            val line = async { env.repos.glucose.series(period, from, to).getOrNull().orEmpty() }
            now.await().map { PeriodData(it, before.await(), line.await()) }
        }
    }
    Loaded(load) { d ->
        val st = d.now
        if (st == null) {
            VCard { EmptyState(s(R.string.history_none), s(R.string.history_none_sub), icon = VoltikIcons.Chart) }
            return@Loaded
        }
        val b = d.before
        val words = when {
            b == null -> null
            st.timeInRangePct - b.timeInRangePct >= 2 -> when (period) {
                Period.Week -> s(R.string.better_week)
                Period.Month -> s(R.string.better_month)
                else -> s(R.string.better_dates)
            }
            st.timeInRangePct - b.timeInRangePct <= -2 -> when (period) {
                Period.Week -> s(R.string.worse_week)
                Period.Month -> s(R.string.worse_month)
                else -> s(R.string.worse_dates)
            }
            else -> when (period) {
                Period.Week -> s(R.string.same_week)
                Period.Month -> s(R.string.same_month)
                else -> s(R.string.same_dates)
            }
        }
        Display(rangeName(from, to) + (words?.let { ": $it." } ?: ""), 21, Modifier.padding(bottom = 14.dp).semantics { heading() })
        if (d.line.size > 1) VCard(Modifier.padding(bottom = 14.dp), padding = 16.dp) {
            GlucoseLineChart(
                d.line, height = 160.dp, xLabels = if (period == Period.Custom) listOf(shortDate(from), "", shortDate(to)) else periodLabels(period, env.today),
                low = env.thresholds.targetMin, high = env.thresholds.targetMax, description = s(R.string.chart_period, rangeName(from, to)),
            )
        }
        Kpis(st, Modifier.padding(bottom = 14.dp), b)
    }
}

/** What is behind the numbers, in four parts, for the same days. */
@Composable
private fun HistoryTabs(tab: Int, onTab: (Int) -> Unit, from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    // Always in sight, whatever is open below: it is what people take to the doctor.
    VButton(s(R.string.report_new), { env.go(if (from == to) NewReportRoute() else NewReportRoute(from.toEpochDay(), to.toEpochDay())) }, Modifier.padding(bottom = 14.dp), full = true, icon = VoltikIcons.Doc)
    Seg(listOf(s(R.string.history_readings), s(R.string.history_meals), s(R.string.alerts_title), s(R.string.history_reports)), tab, onTab, Modifier.padding(top = 4.dp, bottom = 14.dp))
    when (tab) {
        0 -> {
            if (from != to) PartsCard(from, to)
            Readings(from, to)
        }
        1 -> Meals(from, to)
        2 -> {
            val alerts = rememberLoad(env.requests.version) { env.repos.alerts.recent() }
            Loaded(alerts) { list ->
                AlertDays(list.filter { a -> a.at == null || a.at.atZone(env.clock.zone).toLocalDate() in from..to })
                if (list.isNotEmpty()) VButton(s(R.string.alerts_all_link), { env.go(AlertsRoute) }, Modifier.padding(top = 12.dp), variant = BtnVariant.Ghost, full = true, small = true)
            }
        }
        else -> Reports(from, to)
    }
}

@Composable
private fun PartsCard(from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val p = rememberLoad(from, to, env.requests.version) { env.repos.glucose.dayParts(from, to, env.thresholds) }.value ?: return
    val parts = listOf(s(R.string.part_night) to p.night, s(R.string.part_morning) to p.morning, s(R.string.part_afternoon) to p.afternoon, s(R.string.part_evening) to p.evening)
    if (parts.none { it.second != null }) return
    VCard(Modifier.padding(bottom = 14.dp)) {
        Display(s(R.string.parts_title), 18, Modifier.padding(bottom = 6.dp))
        parts.forEach { (name, pct) ->
            if (pct != null) Row(Modifier.padding(vertical = 6.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Body(name, Modifier.width(92.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), size = 16)
                GrowBar(pct / 100f, if (pct < 70) c.high.dot else c.inRange.dot, Modifier.weight(1f))
                Display("$pct%", 15, Modifier.widthIn(min = 42.dp), align = TextAlign.End)
            }
        }
    }
}

private const val FIRST_READINGS = 12

/** The latest readings of the period, each with its band in words and colour. */
@Composable
private fun Readings(from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val zone = env.clock.zone
    var shown by remember(from, to) { mutableIntStateOf(FIRST_READINGS) }
    val load = rememberLoad(from, to, env.requests.version) {
        val end = minOf(to.plusDays(1).atStartOfDay(zone).toInstant(), env.clock.instant().plusSeconds(1))
        // A month of a sensor is thousands of readings: only the last day of the period, and every finger-prick of it.
        env.repos.glucose.range(maxOf(from.atStartOfDay(zone).toInstant(), end.minus(Duration.ofHours(24))), end)
    }
    Loaded(load) { list ->
        val pricked = s(R.string.history_fingerstick)
        val latest = list.sortedByDescending { it.measuredAt }
        VList(empty = { ListEmpty(s(R.string.history_no_readings)) }) {
            latest.take(shown).forEach { r ->
                row {
                    val day = r.measuredAt.atZone(zone).toLocalDate()
                    val at = "${if (day == env.today) s(R.string.today) else shortDate(day)}, ${timeOf(r.measuredAt)}"
                    Li(glucoseText(r.valueMgDl), if (r.source == ReadingSource.Fingerstick) "$at, $pricked" else at) { BandChip(classify(r.valueMgDl, env.thresholds)) }
                }
            }
        }
        if (latest.size > shown) VButton(s(R.string.show_more), { shown += 24 }, Modifier.padding(top = 10.dp), variant = BtnVariant.Soft, full = true, small = true)
        if (from != to) Muted(s(R.string.readings_last_day), Modifier.padding(top = 10.dp, start = 4.dp), size = 14)
    }
}

/** "No intervalo", "Baixo"… Amber is only out of range; red is what asks for action. */
@Composable
fun BandChip(s: GlucoseStatus) = Chip(
    bandWord(s).replaceFirstChar { it.uppercase() },
    when (s) { GlucoseStatus.InRange -> ChipKind.Ok; GlucoseStatus.High -> ChipKind.Warn; else -> ChipKind.Risk }, compact = true,
)

/** What was eaten, day by day; at most the last seven of the period. */
@Composable
private fun Meals(from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val load = rememberLoad(from, to, env.requests.version) {
        runCatching {
            coroutineScope { (0..ChronoUnit.DAYS.between(from, to).coerceIn(0, 6)).map { n -> async { env.repos.diary.day(to.minusDays(n)).getOrThrow() } }.awaitAll() }
        }
    }
    Loaded(load) { days ->
        val some = days.filter { it.items.isNotEmpty() }
        if (some.isEmpty()) VCard { EmptyState(s(R.string.history_no_meals), s(R.string.history_no_meals_sub), icon = VoltikIcons.Cup) }
        if (some.isEmpty() && from == to) VButton(s(R.string.day_diary), { env.requests.diaryDay = from; env.tab(DiaryRoute) }, variant = BtnVariant.Ghost, small = true)
        some.forEachIndexed { i, day ->
            Sect("${dayName(day.date, env.today)}, " + s(R.string.carbs_day, num(day.eatenCarbs)), top = if (i == 0) 0.dp else 20.dp)
            VList {
                MealSlot.entries.forEach { slot ->
                    day.meals[slot].orEmpty().forEach { item ->
                        row { Li(item.foodName, mealName(slot) + if (item.eaten) "" else ", " + s(R.string.planned_lower), value = "${num(item.carbs)} g") }
                    }
                }
            }
            VButton(s(R.string.day_diary), { env.requests.diaryDay = day.date; env.tab(DiaryRoute) }, variant = BtnVariant.Ghost, small = true)
        }
    }
}

/** The reports of the server, those the person made, and making another with these dates. */
@Composable
private fun Reports(from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val own = env.prefs.reports
    if (own.isNotEmpty()) {
        Sect(s(R.string.reports_own), top = 4.dp)
        VList { own.forEach { r -> row { Li(datesTitle(LocalDate.ofEpochDay(r.from), LocalDate.ofEpochDay(r.to)), s(R.string.days_count, (r.to - r.from + 1).toInt()), lead = { LeadIcon(VoltikIcons.Doc) }, onClick = { env.go(ReportRoute(ownReportId(r.from, r.to))) }) } } }
        Sect(s(R.string.reports_auto))
    }
    val load = rememberLoad(env.requests.version) { env.repos.reports.reports() }
    Loaded(load) { list ->
        VList(empty = { ListEmpty(s(R.string.history_no_reports)) }) {
            list.forEach { r -> row { Li(r.title, s(R.string.report_row, r.stats.timeInRangePct), lead = { IrisMark(size = 40.dp) }, onClick = { env.go(ReportRoute(r.id)) }) } }
        }
    }
}

/** A bar that grows once to its size. */
@Composable
fun GrowBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(fraction) { shown.animateTo(fraction.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing)) }
    Box(modifier.height(12.dp).clip(CircleShape).background(VoltikTheme.colors.gaugeTrack)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shown.value.coerceAtLeast(0.001f)).clip(CircleShape).background(color))
    }
}

private data class DayHist(val readings: List<GlucoseReading>, val diary: DiaryDay?)

/** One day: the line with what was logged on it, and what happened where the finger is. */
@Composable
private fun DayHistory(date: LocalDate, onDate: (LocalDate) -> Unit) {
    val env = LocalEnv.current
    val t = env.thresholds
    val zone = env.clock.zone
    var picking by remember { mutableStateOf(false) }
    var selected by remember(date) { mutableStateOf<Int?>(null) }
    val start = date.atStartOfDay(zone).toInstant()
    val yesterday = env.today.minusDays(1)
    ChipRow(Modifier.padding(bottom = 14.dp)) {
        PickChips(
            listOf(s(R.string.today), s(R.string.yesterday), s(R.string.another_day)),
            when (date) { env.today -> 0; yesterday -> 1; else -> 2 },
        ) { when (it) { 0 -> onDate(env.today); 1 -> onDate(yesterday); else -> picking = true } }
    }
    if (picking) DayPicker(date, env.today, { picking = false }, onPick = onDate)
    val load = rememberLoad(date, env.requests.version) {
        coroutineScope {
            val r = async { env.repos.glucose.range(start, minOf(date.plusDays(1).atStartOfDay(zone).toInstant(), env.clock.instant().plusSeconds(1))) }
            val d = async { env.repos.diary.day(date).getOrNull() }
            r.await().map { DayHist(it, d.await()) }
        }
    }
    Loaded(load) { data ->
        val list = data.readings
        // One finger-prick is a moment, not a share of the day: with a sensor, only its readings count for the time in range.
        val sensor = list.filter { it.source != ReadingSource.Fingerstick }
        val counted = if (sensor.size > 1) sensor else list
        if (list.size < 2) {
            VCard { EmptyState(s(R.string.day_none), s(R.string.day_none_sub), icon = VoltikIcons.Chart) }
            return@Loaded
        }
        fun x(at: Instant) = (Duration.between(start, at).seconds / 86_400f).coerceIn(0f, 1f)
        val points = remember(list) { list.map { ChartPoint(x(it.measuredAt), it.valueMgDl) } }
        val diary = data.diary
        val meals = diary?.items.orEmpty().filter { it.eaten && it.at != null }.groupBy { it.at!! }
        val marks = meals.keys.map { ChartMark(x(it), VoltikIcons.Cup) } + diary?.insulin.orEmpty().map { ChartMark(x(it.at), VoltikIcons.Syringe) } + diary?.activities.orEmpty().map { ChartMark(x(it.startedAt), VoltikIcons.Run) }
        // Without a touch, the lowest reading of the day is the one worth looking at.
        val at = selected ?: list.indices.minByOrNull { list[it].valueMgDl }!!
        val r = list[at.coerceIn(list.indices)]
        VCard(Modifier.padding(bottom = 14.dp), padding = 16.dp) {
            TimeChart(
                points, s(R.string.day_chart), height = 210.dp, marks = marks, xLabels = listOf("0h", "6h", "12h", "18h", "24h"), xAt = listOf(0f, .25f, .5f, .75f, 1f),
                low = t.targetMin, high = t.targetMax, maxGap = 0.03f, loose = if (sensor.size > 1) list.indices.filter { list[it].source == ReadingSource.Fingerstick }.toSet() else emptySet(), selected = at, onSelect = { selected = it },
            )
            Column(Modifier.padding(top = 12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Body("${timeOf(r.measuredAt)}, ${glucoseText(r.valueMgDl)}, ${bandWord(classify(r.valueMgDl, t))}", size = 18, bold = true)
                val near = listOfNotNull(
                    diary?.activities?.firstOrNull { !r.measuredAt.isBefore(it.startedAt) && r.measuredAt.isBefore(it.startedAt.plusSeconds(it.minutes * 60L)) }?.let { s(R.string.during, it.name) },
                    meals.entries.filter { (m, _) -> !r.measuredAt.isBefore(m) && Duration.between(m, r.measuredAt).toMinutes() <= 120 }.maxByOrNull { it.key }?.let { (_, items) -> s(R.string.after_food, items.joinToString(", ") { it.foodName }) },
                )
                Muted(near.joinToString(". ").ifEmpty { s(R.string.day_touch) }, size = 16)
            }
        }
        val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant(), env.clock.instant())
        periodStats(counted, start, end)?.let { Kpis(it, Modifier.padding(bottom = 14.dp)) }
    }
}

/** "baixo", "no intervalo", "alto"… to use inside a sentence. */
@Composable
fun bandWord(s: GlucoseStatus): String = when (s) {
    GlucoseStatus.CriticalLow -> s(R.string.word_very_low)
    GlucoseStatus.Low -> s(R.string.word_low)
    GlucoseStatus.High -> s(R.string.word_high)
    GlucoseStatus.CriticalHigh -> s(R.string.word_very_high)
    else -> s(R.string.word_in)
}
