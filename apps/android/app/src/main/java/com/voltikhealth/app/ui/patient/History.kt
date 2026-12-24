package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.ui.kit.glucoseText
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.ui.common.AlertList
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.BarH
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.GlucoseLineChart
import com.voltikhealth.app.ui.kit.Kpis
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.periodDates
import com.voltikhealth.app.ui.kit.periodLabels
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun periodNames(): List<String> = listOf(
    stringResource(R.string.period_day), stringResource(R.string.period_week),
    stringResource(R.string.period_month), stringResource(R.string.period_custom),
)

/** The period selector with the "De / Até" dates of the custom period. Shared with the professional's patient page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodPicker(period: Period, onPeriod: (Period) -> Unit, from: LocalDate, to: LocalDate, onFrom: (LocalDate) -> Unit, onTo: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf<Int?>(null) }
    Seg(periodNames(), period.ordinal, { onPeriod(Period.entries[it]) }, Modifier.padding(bottom = 14.dp))
    if (period == Period.Custom) {
        Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Body(stringResource(R.string.period_from), size = 16, bold = true)
                VButton(shortDate(from), { picking = 0 }, Modifier.padding(top = 6.dp), variant = BtnVariant.Oauth, full = true, icon = VoltikIcons.Cal)
            }
            Column(Modifier.weight(1f)) {
                Body(stringResource(R.string.period_to), size = 16, bold = true)
                VButton(shortDate(to), { picking = 1 }, Modifier.padding(top = 6.dp), variant = BtnVariant.Oauth, full = true, icon = VoltikIcons.Cal)
            }
        }
    }
    picking?.let { which ->
        val initial = if (which == 0) from else to
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (which == 0) {
                            onFrom(d)
                            if (d.isAfter(to)) onTo(d)
                            else if (java.time.temporal.ChronoUnit.DAYS.between(d, to) > 89) onTo(d.plusDays(89))
                        } else {
                            onTo(d)
                            if (d.isBefore(from)) onFrom(d)
                            else if (java.time.temporal.ChronoUnit.DAYS.between(from, d) > 89) onFrom(d.minusDays(89))
                        }
                    }
                    picking = null
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton({ picking = null }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
    }
}

/** The chart and the four numbers of a period. */
@Composable
fun PeriodOverview(period: Period, from: LocalDate, to: LocalDate, chartHeight: Int = 150) {
    val env = LocalEnv.current
    val series = rememberLoad(period, from, to) { env.repos.glucose.series(period, from, to) }
    val stats = rememberLoad(period, from, to) { env.repos.glucose.stats(period, from, to) }
    VCard(Modifier.padding(bottom = 14.dp)) {
        Loaded(series) { pts ->
            if (pts.size < 2) ListEmpty(stringResource(R.string.history_no_data))
            else GlucoseLineChart(
                pts, height = chartHeight.dp, xLabels = periodLabels(period, env.today),
                low = env.thresholds.targetMin, high = env.thresholds.targetMax,
                description = stringResource(R.string.chart_period_a11y, periodNames()[period.ordinal]),
            )
        }
    }
    Loaded(stats) { s -> if (s != null) Kpis(s, Modifier.padding(bottom = 14.dp)) }
}

/** "Histórico": chart and numbers of the period, then readings, meals, alerts and reports. */
@Composable
fun HistoryScreen() {
    val env = LocalEnv.current
    var period by rememberSaveable { mutableStateOf(Period.Day) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var fromDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(24).toEpochDay()) }
    var toDay by rememberSaveable { mutableLongStateOf(env.today.toEpochDay()) }
    LaunchedEffect(env.requests.openHistoryAlerts) {
        if (env.requests.openHistoryAlerts) { period = Period.Day; tab = 2; env.requests.openHistoryAlerts = false }
    }
    val (from, to) = periodDates(period, env.today, LocalDate.ofEpochDay(fromDay) to LocalDate.ofEpochDay(toDay))

    Column(Modifier.fillMaxSize()) {
        PatientTopBar(stringResource(R.string.tab_history))
        OfflineStripIfNeeded()
        ScrollBody {
            PeriodPicker(period, { period = it }, LocalDate.ofEpochDay(fromDay), LocalDate.ofEpochDay(toDay), { fromDay = it.toEpochDay() }, { toDay = it.toEpochDay() })
            PeriodOverview(period, from, to)
            Seg(
                listOf(stringResource(R.string.history_readings), stringResource(R.string.history_meals), stringResource(R.string.history_alerts), stringResource(R.string.history_reports)),
                tab, { tab = it }, Modifier.padding(bottom = 14.dp),
            )
            when (tab) {
                0 -> Readings(from, to)
                1 -> Meals(from, to)
                2 -> {
                    val alerts = rememberLoad { env.repos.alerts.recent() }
                    Loaded(alerts) { AlertList(it) }
                }
                else -> Reports()
            }
        }
    }
}

@Composable
private fun Readings(from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val load = rememberLoad(from, to) {
        val zone = env.clock.zone
        val start = from.atStartOfDay(zone).toInstant()
        val end = minOf(to.plusDays(1).atStartOfDay(zone).toInstant(), env.clock.instant().plusSeconds(1))
        // The list shows the latest 50 readings (about 4 hours of a CGM), so ask only for the
        // last day of the period: a month would page through ~8 600 readings for nothing.
        val dayStart = maxOf(start, end.minus(Duration.ofHours(24)))
        val safeEnd = if (!end.isAfter(dayStart)) dayStart.plusSeconds(1) else end
        env.repos.glucose.range(dayStart, safeEnd)
    }
    Loaded(load) { list ->
        VList(empty = { ListEmpty(stringResource(R.string.history_no_readings)) }) {
            // The finger-pricks of the day always: among a sensor's readings they would soon fall off the list.
            list.sortedByDescending { it.measuredAt }.filterIndexed { i, r -> i < 50 || r.source == ReadingSource.Fingerstick }.forEach { r ->
                row {
                    val day = if (r.measuredAt.atZone(env.clock.zone).toLocalDate() == env.today) stringResource(R.string.today) else shortDate(r.measuredAt.atZone(env.clock.zone).toLocalDate())
                    val whence = if (r.source == ReadingSource.Fingerstick) " · " + stringResource(R.string.history_fingerstick) else ""
                    Li(glucoseText(r.valueMgDl), "$day, ${timeOf(r.measuredAt)}$whence") {
                        when (classify(r.valueMgDl, env.thresholds)) {
                            GlucoseStatus.InRange -> Chip(stringResource(R.string.in_range), ChipKind.Ok, compact = true)
                            GlucoseStatus.High -> Chip(stringResource(R.string.high), ChipKind.Warn, compact = true)
                            GlucoseStatus.CriticalHigh -> Chip(stringResource(R.string.very_high), ChipKind.Risk, compact = true)
                            GlucoseStatus.CriticalLow -> Chip(stringResource(R.string.very_low), ChipKind.Risk, compact = true)
                            else -> Chip(stringResource(R.string.low), ChipKind.Risk, compact = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Meals(from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val days = remember(from, to) {
        val count = java.time.temporal.ChronoUnit.DAYS.between(from, to).coerceIn(0, 6).toInt()
        (0..count).map { to.minusDays(it.toLong()) }
    }
    val load = rememberLoad(from, to) {
        // In parallel, and a failure shows the error state instead of an empty list.
        runCatching {
            kotlinx.coroutines.coroutineScope {
                days.map { d -> async { d to env.repos.diary.day(d).getOrThrow() } }.awaitAll()
            }
        }
    }
    Loaded(load) { list ->
        val todayLabel = stringResource(R.string.today)
        val yesterdayLabel = stringResource(R.string.yesterday)
        val plannedLabel = stringResource(R.string.planned_lower)
        VList(empty = { ListEmpty(stringResource(R.string.history_no_meals)) }) {
            list.forEach { (date, day) ->
                MealSlot.entries.forEach { slot ->
                    day.meals[slot].orEmpty().forEach { item ->
                        row {
                            val label = when (date) {
                                env.today -> todayLabel
                                env.today.minusDays(1) -> yesterdayLabel
                                else -> shortDate(date)
                            }
                            Li(item.foodName, "$label · ${mealName(slot)}${if (item.eaten) "" else " · $plannedLabel"}", value = stringResource(R.string.grams, num(item.carbs)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Reports() {
    val env = LocalEnv.current
    val load = rememberLoad { env.repos.reports.reports() }
    Loaded(load) { list ->
        VList(empty = { ListEmpty(stringResource(R.string.history_no_reports)) }) {
            list.forEach { r ->
                row {
                    Li(r.title, stringResource(R.string.report_row, r.stats.timeInRangePct), lead = { IrisMark(size = 40.dp) }, onClick = { env.go(ReportRoute(r.id)) })
                }
            }
        }
    }
}

/** The four numbers, the time in range bar and Iris's summary of a report. */
@Composable
fun ReportBody(r: Report, technical: Boolean) {
    Kpis(r.stats, Modifier.padding(bottom = 14.dp))
    VCard(Modifier.padding(bottom = 14.dp)) {
        Row {
            Body(stringResource(R.string.kpi_tir), Modifier.weight(1f), bold = true)
            Body("${r.stats.timeInRangePct}%", bold = true)
        }
        BarH(r.stats.timeInRangePct / 100f, Modifier.padding(top = 8.dp))
    }
    if (r.lowCoverage) Note(VoltikIcons.Info, stringResource(R.string.report_low_coverage), Modifier.padding(bottom = 14.dp))
    VCard(Modifier.padding(bottom = 14.dp)) {
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IrisMark(size = 40.dp)
            Column {
                Body(stringResource(R.string.report_iris_summary), bold = true)
                Muted(stringResource(if (technical) R.string.report_technical else R.string.report_simple))
            }
        }
        (if (technical) r.technical else r.simple).forEach { p -> Body(richText(p), Modifier.padding(bottom = 10.dp), lineHeight = 1.5) }
    }
}

/** One report: numbers and Iris's summary; share it with the doctor or export the PDF. */
@Composable
fun ReportScreen(id: String, technical: Boolean) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad(id) { env.repos.reports.report(id) }
    val exported = stringResource(R.string.report_exported)
    val soon = stringResource(R.string.soon_short)
    val sentTo = stringResource(R.string.report_sent)
    Column(Modifier.fillMaxSize()) {
        BackHeader(load.value?.title ?: "") { env.back() }
        ScrollBody {
            Loaded(load) { r ->
                ReportBody(r, technical)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!technical) {
                        VButton(stringResource(R.string.report_share), {
                            scope.launch {
                                env.repos.reports.shareWithDoctor(r.id).onSuccess { toaster.show(sentTo.format(it)) }.onFailure { toaster.show(soon) }
                            }
                        }, full = true, icon = VoltikIcons.Share)
                    }
                    VButton(stringResource(R.string.report_pdf), {
                        scope.launch {
                            env.repos.reports.pdfLink(r.id).onSuccess { link -> if (link == null) toaster.show(exported) else uri.openUri(link) }.onFailure { toaster.show(soon) }
                        }
                    }, full = true, variant = BtnVariant.Soft, icon = VoltikIcons.Download)
                }
            }
        }
    }
}
