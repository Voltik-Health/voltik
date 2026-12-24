package com.voltikhealth.app.ui.pro

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.AgendaEntry
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.Availability
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.DayChart
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.LookFirst
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.WorkDay
import com.voltikhealth.app.domain.lookFirst
import com.voltikhealth.app.domain.parse
import com.voltikhealth.app.domain.typicalDay
import com.voltikhealth.app.ui.auth.diabetesLabel
import com.voltikhealth.app.ui.auth.therapyLabel
import com.voltikhealth.app.ui.caregiver.TICK_MS
import com.voltikhealth.app.ui.common.AlertRows
import com.voltikhealth.app.ui.common.FiveRanges
import com.voltikhealth.app.ui.common.ToSee
import com.voltikhealth.app.ui.common.TypicalDayCard
import com.voltikhealth.app.ui.common.dayName
import com.voltikhealth.app.ui.common.timedValues
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.FieldError
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.Kept
import com.voltikhealth.app.ui.kit.Kpis
import com.voltikhealth.app.ui.kit.LIST_REFRESH_MS
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loadable
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.SearchBox
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.StatusChip
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.TimeRow
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VSwitch
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.orLast
import com.voltikhealth.app.ui.kit.rememberClock
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.patient.BandChip
import com.voltikhealth.app.ui.patient.Dates
import com.voltikhealth.app.ui.patient.DayPages
import com.voltikhealth.app.ui.patient.DayPicker
import com.voltikhealth.app.ui.patient.OfflineStripIfNeeded
import com.voltikhealth.app.ui.patient.PickSlot
import com.voltikhealth.app.ui.patient.Toggle
import com.voltikhealth.app.ui.patient.mealName
import com.voltikhealth.app.ui.patient.rememberLeave
import com.voltikhealth.app.ui.patient.rememberWorkDays
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.AvailabilityRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.MoveVisitRoute
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.root.personFor
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Order { First, Lows, Range, Name }

/**
 * "Doentes": who needs attention comes first, with the reason written. Filters and order for
 * who follows many. What is out of date is told by its age, so an open list asks again.
 */
@Composable
fun PatientsScreen() {
    val env = LocalEnv.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var order by rememberSaveable { mutableStateOf(Order.First) }
    var ordering by remember { mutableStateOf(false) }
    val kept = remember { Kept<List<PatientSummary>>() }
    val load = rememberLoad(env.requests.version) { env.repos.professional.patients().orLast(kept) }
    RefreshEvery(LIST_REFRESH_MS, env.online) { if (load.state !is Load.Loading) load.reload() }
    val now = rememberClock(env.clock, TICK_MS)
    val names = mapOf(
        Order.First to s(R.string.order_first), Order.Lows to s(R.string.order_lows),
        Order.Range to s(R.string.order_range), Order.Name to s(R.string.order_name),
    )
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.tab_patients), load.value?.let { s(R.string.pro_count, it.size) }) { Avatar(personFor(env.ready).initials, navy = true, onClick = { env.tab(SimpleProfileRoute) }, label = s(R.string.a11y_profile)) }
        OfflineStripIfNeeded()
        ScrollBody {
            Loaded(load) { patients ->
                if (patients.isEmpty()) {
                    VCard { EmptyState(s(R.string.pro_empty), s(R.string.pro_empty_sub), icon = VoltikIcons.Users) { VButton(s(R.string.pro_join), { env.go(JoinRoute) }, icon = VoltikIcons.Plus) } }
                    return@Loaded
                }
                val tests: List<Pair<String, (PatientSummary) -> Boolean>> = listOf(
                    s(R.string.pro_all) to { _ -> true },
                    s(R.string.pro_with_alerts) to { p -> p.pending > 0 },
                    s(R.string.pro_out_of_range) to { p -> p.timeInRangePct != null && p.timeInRangePct < TIME_IN_RANGE_GOAL_PCT },
                    s(R.string.pro_out_now) to { p -> p.statusAt(now) !in setOf(GlucoseStatus.InRange, GlucoseStatus.Stale) },
                    s(R.string.pro_silent) to { p -> p.statusAt(now) == GlucoseStatus.Stale },
                )
                SearchBox(query, { query = it }, s(R.string.pro_search), Modifier.padding(bottom = 12.dp))
                PickChips(tests.map { (n, ok) -> "$n (${patients.count(ok)})" }, filter, Modifier.padding(bottom = 12.dp)) { filter = it }
                val found = patients.filter { it.name.contains(query.trim(), ignoreCase = true) && tests[filter].second(it) }
                val list = when (order) {
                    Order.First -> found.sortedWith(compareBy<PatientSummary> { it.lookFirst(now)?.ordinal ?: Int.MAX_VALUE }.thenByDescending { it.belowPct ?: 0 }.thenBy { it.name })
                    Order.Lows -> found.sortedByDescending { it.belowPct ?: -1 }
                    Order.Range -> found.sortedBy { it.timeInRangePct ?: 101 }
                    Order.Name -> found.sortedBy { it.name }
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Muted(s(R.string.last_14), Modifier.weight(1f))
                    VButton(names.getValue(order), { ordering = true }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.ArrowDown)
                }
                if (list.isEmpty()) VCard { EmptyState(s(R.string.pro_none), s(R.string.pro_none_sub), icon = VoltikIcons.Search) }
                val (first, others) = if (order == Order.First) list.partition { it.reason != null || it.lookFirst(now) != null } else emptyList<PatientSummary>() to list
                if (first.isNotEmpty()) { Sect(s(R.string.see_first), top = 0.dp); PatientList(first, now) }
                if (others.isNotEmpty()) { if (first.isNotEmpty()) Sect(s(R.string.other_patients), top = 20.dp); PatientList(others, now) }
                VButton(s(R.string.pro_join), { env.go(JoinRoute) }, Modifier.padding(top = 16.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
            }
        }
    }
    if (ordering) Sheet({ ordering = false }, s(R.string.order_title)) {
        VList(Modifier.padding(top = 6.dp, bottom = 12.dp)) { names.forEach { (o, n) -> row { RadioRow(n, selected = o == order) { order = o; ordering = false } } } }
    }
}

/** The goal of the international consensus: over 70 % of the time between 70 and 180 mg/dL. */
private const val TIME_IN_RANGE_GOAL_PCT = 70

/** Red is kept for what is dangerous now: a low. A 186 is amber. */
private fun PatientSummary.isLow(now: Instant) = statusAt(now).let { it == GlucoseStatus.Low || it == GlucoseStatus.CriticalLow }

/** Why this patient comes first, always a fact of their own numbers. */
@Composable
private fun whyFirst(p: PatientSummary, now: Instant): String? = p.reason?.let { inUnits(it) } ?: when (p.lookFirst(now)) {
    LookFirst.LowNow -> s(R.string.look_low_now)
    LookFirst.VeryHighNow -> s(R.string.look_very_high_now)
    LookFirst.PendingAlerts -> pluralStringResource(R.plurals.alerts_to_see, p.pending, p.pending)
    LookFirst.CriticalWeek -> pluralStringResource(R.plurals.critical_week, p.criticalWeek, p.criticalWeek)
    LookFirst.TimeBelow -> s(R.string.look_time_below, p.belowPct ?: 0, glucoseText(Clinical.DEFAULT_TARGET_MIN))
    null -> null
}

/** "tipo 1", for the middle of a sentence. LADA and MODY keep their capitals. */
@Composable
fun diabetesInSentence(type: DiabetesType): String =
    diabetesLabel(type).let { if (type == DiabetesType.Lada || type == DiabetesType.Mody) it else it.replaceFirstChar { c -> c.lowercase() } }

/** "58 anos, tipo 1, há 2 min": what is not known is left out. */
@Composable
private fun aboutLine(p: PatientSummary, now: Instant): String =
    listOfNotNull(s(R.string.pro_age, p.age), p.diabetesType?.let { diabetesInSentence(it) }, p.latest?.let { ago(it.measuredAt, now) }).joinToString(", ")

@Composable
private fun PatientList(list: List<PatientSummary>, now: Instant) {
    val env = LocalEnv.current
    VList {
        list.forEach { p ->
            row {
                val status = p.statusAt(now)
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { env.go(PatientFileRoute(p.id)) }.padding(horizontal = 16.dp, vertical = 14.dp).semantics(mergeDescendants = true) { }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(p.initials, 46.dp, navy = true)
                        Column(Modifier.weight(1f)) {
                            Body(p.name, size = 18, bold = true)
                            Muted(aboutLine(p, now), size = 14)
                            // The chips below say how many alerts there are: it is not said twice.
                            val why = whyFirst(p, now).takeIf { p.reason != null || p.lookFirst(now) !in COUNTED } ?: inUnits(p.note)
                            if (why.isNotEmpty()) Body(why, Modifier.padding(top = 4.dp), size = 15)
                        }
                        Column(horizontalAlignment = Alignment.End) { Display(p.timeInRangePct?.let { "$it%" } ?: "—", 20); Muted(s(R.string.fact_in), size = 13) }
                    }
                    // Under the name and over the whole width, so two of them fit side by side.
                    ChipRow(Modifier.padding(start = 58.dp, top = 8.dp)) {
                        val value = p.latest?.let { glucoseText(it.valueMgDl) }
                        when {
                            value == null -> Chip(s(R.string.pro_silent), ChipKind.Plain, compact = true)
                            status == GlucoseStatus.Stale -> Chip(s(R.string.pro_last_value, value), ChipKind.Plain, compact = true)
                            status == GlucoseStatus.InRange -> Chip(value, ChipKind.Ok, compact = true)
                            p.isLow(now) -> Chip(value, ChipKind.Risk, compact = true)
                            else -> Chip(value, ChipKind.Warn, compact = true)
                        }
                        if (p.pending > 0) ToSee(p.pending, p.isLow(now), compact = true)
                        if (p.criticalWeek > 0) Chip(pluralStringResource(R.plurals.critical_week, p.criticalWeek, p.criticalWeek), ChipKind.Risk, compact = true)
                    }
                }
            }
        }
    }
}

/** The reasons that the chips of the row already give. */
private val COUNTED = setOf(LookFirst.PendingAlerts, LookFirst.CriticalWeek)

private val FILE_DAYS = listOf(7, 14, 30)

/** A patient's page: what to do now, then the days the doctor chose in the shape of the clinical reports. */
@Composable
fun PatientFileScreen(id: String) {
    val env = LocalEnv.current
    val me = personFor(env.ready).initials
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var fromDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(14).toEpochDay()) }
    var toDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(1).toEpochDay()) }
    // Whole days: today is not over yet and would weigh as if it were.
    val from = if (mode < FILE_DAYS.size) env.today.minusDays(FILE_DAYS[mode].toLong()) else LocalDate.ofEpochDay(fromDay)
    val to = if (mode < FILE_DAYS.size) env.today.minusDays(1) else LocalDate.ofEpochDay(toDay)
    val kept = remember { Kept<List<PatientSummary>>() }
    // Who is no longer in the list no longer shares their data.
    val who = rememberLoad(env.requests.version) { env.repos.professional.patients().orLast(kept).mapCatching { list -> list.firstOrNull { it.id == id } ?: throw AppError.NoAccess } }
    val day = rememberLoad(env.requests.version) { env.repos.professional.lastDay(id) }
    RefreshEvery(LIST_REFRESH_MS, env.online) { if (who.state !is Load.Loading) { who.reload(); day.reload() } }
    val now = rememberClock(env.clock, TICK_MS)
    val p = who.value
    Page(p?.name ?: "", { env.back() }, subtitle = p?.let { aboutLine(it, now) }) {
        Loaded(who) { patient ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!env.online) Note(VoltikIcons.Wifioff, s(R.string.person_offline))
                whyFirst(patient, now)?.let { Note(VoltikIcons.Warn, it, risk = patient.isLow(now)) }
                // Video calls and messages come with the teleconsultations (DVT-89).
                if (env.isDemo) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VButton(s(R.string.pro_call), { env.call(patient.name, me) }, Modifier.weight(1f), small = true, icon = VoltikIcons.Video)
                    VButton(s(R.string.pro_message), { env.writeTo(patient) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Msg)
                }
                NowCard(patient, day, now)
                Column {
                    Seg(FILE_DAYS.map { s(R.string.days_count, it) } + s(R.string.period_custom), mode, { mode = it }, Modifier.padding(bottom = 14.dp))
                    if (mode == FILE_DAYS.size) Dates(from, to) { a, b -> fromDay = a.toEpochDay(); toDay = b.toEpochDay() }
                    Figures(id, from, to)
                }
                PatientReports(id)
                PatientDiary(id)
                Column {
                    Sect(s(R.string.recent_alerts), top = 6.dp)
                    val alerts = rememberLoad(env.requests.version) { env.repos.professional.alerts(id) }
                    var all by rememberSaveable { mutableStateOf(false) }
                    Loaded(alerts) { list ->
                        AlertRows(if (all) list else list.sortedByDescending { it.at }.take(3))
                        if (!all && list.size > 3) VButton(s(R.string.pro_all_alerts, list.size), { all = true }, variant = BtnVariant.Ghost, full = true, small = true)
                    }
                }
            }
        }
    }
}

private fun AppEnv.writeTo(p: PatientSummary) = scope.launch { repos.professional.threadFor(p.id).onSuccess { go(ThreadRoute(it)) } }

/** The value now and the last 24 hours, against the patient's own limits. */
@Composable
private fun NowCard(p: PatientSummary, load: Loadable<DayChart>, now: Instant) {
    val latest = p.latest
    val status = p.statusAt(now)
    VCard(padding = 16.dp) {
        Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (latest == null) Body(s(R.string.state_none), bold = true)
                else {
                    val age = ago(latest.measuredAt, now)
                    Muted(if (status == GlucoseStatus.Stale) s(R.string.pro_last_reading, age) else if (latest.minutesAt(now) < 1) age.replaceFirstChar { it.uppercase() } else s(R.string.pro_now, age))
                    Display(glucoseText(latest.valueMgDl), 26)
                }
            }
            if (latest != null) { if (status == GlucoseStatus.Stale) StatusChip(status) else BandChip(status) }
        }
        Loaded(load) { day ->
            val start = now.minus(Duration.ofHours(24))
            val points = timedValues(day.points, latest, day.thresholds).filter { !it.at.isBefore(start) }
            val joined = points.any { !it.loose }
            if (points.size > 1) TimeChart(
                points.map { ChartPoint((Duration.between(start, it.at).seconds / 86_400f).coerceIn(0f, 1f), it.mgDl) }, s(R.string.pro_day_chart), height = 130.dp,
                xLabels = listOf(s(R.string.hours_ago_24), s(R.string.hours_ago_12), s(R.string.now)), low = day.thresholds.targetMin, high = day.thresholds.targetMax,
                maxGap = if (joined) 1 / 24f else 1f, loose = if (joined) points.indices.filter { points[it].loose }.toSet() else emptySet(),
            )
        }
    }
}

/** Time in range, below and above, and the rest of the numbers of the chosen days, which a report can keep. */
@Composable
private fun Figures(id: String, from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val load = rememberLoad(from, to, env.requests.version) { env.repos.professional.file(id, from, to) }
    Loaded(load) { f ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val stats = f.stats
            if (stats == null) VCard { Body(s(R.string.pro_no_data)) }
            else {
                Muted(s(R.string.file_intro, shortDate(f.from), shortDate(f.to), f.coveragePct), size = 16)
                if (f.coveragePct < 70) Note(VoltikIcons.Info, s(R.string.file_low_coverage))
                Kpis(stats)
                VCard {
                    Display(s(R.string.file_ranges), 18, Modifier.padding(bottom = 12.dp))
                    FiveRanges(stats)
                    val more = listOfNotNull(f.gmi?.let { s(R.string.file_gmi, num(it)) }, f.cvPct?.let { s(R.string.file_cv, it) }).joinToString(", ")
                    if (more.isNotEmpty()) Muted(more.replaceFirstChar { it.uppercase() }, Modifier.padding(top = 12.dp))
                }
                if (f.typicalDay.isNotEmpty()) TypicalDayCard(f.typicalDay)
                f.pattern?.let { (title, body) -> VCard { Body(title, bold = true); Body(body, Modifier.padding(top = 4.dp)) } }
            }
            f.therapy?.let { VList { row { Li(s(R.string.file_treatment), therapyLabel(it), lead = { LeadIcon(VoltikIcons.Syringe) }) } } }
            if (stats != null) VButton(s(R.string.pro_report), { env.go(NewReportRoute(from.toEpochDay(), to.toEpochDay(), id)) }, full = true, icon = VoltikIcons.Doc)
        }
    }
}

/** The reports the patient has, made by them or by the doctor. */
@Composable
private fun PatientReports(id: String) {
    val env = LocalEnv.current
    val reports = rememberLoad(env.requests.version) { env.repos.reports.reportsOf(id) }.value.orEmpty()
    if (reports.isEmpty()) return
    Column {
        Sect(s(R.string.history_reports), top = 6.dp)
        VList { reports.take(3).forEach { r -> row { Li(r.title, s(R.string.report_row, r.stats.timeInRangePct), lead = { LeadIcon(VoltikIcons.Doc) }, onClick = { env.go(ReportRoute(r.id, technical = true, patient = id)) }) } } }
    }
}

/** What the patient logged, one day at a time. */
@Composable
private fun PatientDiary(id: String) {
    val env = LocalEnv.current
    var back by rememberSaveable { mutableIntStateOf(0) }
    val day = env.today.minusDays(back.toLong())
    Column {
        Row(Modifier.padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Display(s(R.string.pro_diary, dayName(day, env.today).replaceFirstChar { it.lowercase() }), 19, Modifier.weight(1f).semantics { heading() })
            IconCircle(VoltikIcons.Back, s(R.string.day_before), { back++ })
            if (back > 0) IconCircle(VoltikIcons.Chev, s(R.string.day_after), { back-- })
        }
        val load = rememberLoad(day, env.requests.version) { env.repos.professional.diary(id, day) }
        Loaded(load) { d ->
            VList(empty = { ListEmpty(s(R.string.pro_diary_none)) }) {
                MealSlot.entries.forEach { slot ->
                    val eaten = d.meals[slot].orEmpty().filter { it.eaten }
                    if (eaten.isNotEmpty()) row { Li(mealName(slot), eaten.joinToString(", ") { it.foodName }, value = "${num(eaten.sumOf { it.carbs })} g") }
                }
                d.insulin.sortedBy { it.at }.forEach { i -> row { Li(if (i.kind == InsulinKind.Rapid) s(R.string.insulin_rapid_name) else s(R.string.insulin_long_name), timeOf(i.at), value = "${num(i.units)} U") } }
                // An empty line says it: nobody knows whether it was not taken or not logged.
                if (d.insulin.isEmpty() && d.items.isNotEmpty()) row { Li(s(R.string.pro_no_insulin), s(R.string.pro_no_insulin_sub)) }
                d.activities.sortedBy { it.startedAt }.forEach { a -> row { Li(a.name, timeOf(a.startedAt), value = "${a.minutes} min") } }
            }
        }
    }
}

/** "Consultas": a day at a time; each appointment with everything that can be done about it. */
@Composable
fun AgendaScreen() {
    val env = LocalEnv.current
    val days = remember(env.today) { listOf(env.today) + generateSequence(env.today.plusDays(1)) { it.plusDays(1) }.filter { it.dayOfWeek.value <= 5 }.take(9) }
    var day by rememberSaveable { mutableIntStateOf(0) }
    val date = days[day.coerceIn(days.indices)]
    val load = rememberLoad(date, env.requests.version) { env.repos.professional.agenda(date) }
    val now by produceState(LocalTime.now(env.clock)) { while (true) { delay(30_000); value = LocalTime.now(env.clock) } }
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.tab_agenda), load.value?.let { if (it.size == 1) s(R.string.agenda_one) else s(R.string.agenda_many, it.size) }) {
            if (env.isDemo) VButton(s(R.string.pro_availability_title), { env.go(AvailabilityRoute) }, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Cal)
        }
        ScrollBody {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (load.state !is Load.Failed) DayPages(days, day) { day = it }
                Loaded(load, soon = s(R.string.agenda_soon)) { entries ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (entries.isEmpty()) VCard { EmptyState(s(R.string.pro_no_visits), s(R.string.pro_no_visits_sub), icon = VoltikIcons.Cal) }
                        val next = entries.firstOrNull { !it.done }
                        // What is still to come first; what is over goes to the end.
                        entries.sortedBy { it.done }.forEach { e -> androidx.compose.runtime.key(e.id) { VisitCard(e, now, today = date == env.today, next = e == next && date == env.today) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitCard(e: AgendaEntry, now: LocalTime, today: Boolean, next: Boolean) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val me = personFor(env.ready).initials
    val opens = e.time.minusMinutes(Appointment.ROOM_MINUTES)
    val open = today && !e.done && !now.isBefore(opens)
    var cancelling by remember { mutableStateOf(false) }
    VCard {
        if (e.done) Muted(s(R.string.visit_done), Modifier.padding(bottom = 8.dp))
        if (next) Muted(if (open) s(R.string.room_open) else s(R.string.room_opens, hour(opens)), Modifier.padding(bottom = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(e.patient.initials, navy = true)
            Column(Modifier.weight(1f)) {
                Display("${hour(e.time)}, ${e.patient.name}", 18)
                Muted(listOfNotNull(s(R.string.teleconsult), e.patient.diabetesType?.let { diabetesInSentence(it) }).joinToString(", "))
                if (e.reason.isNotEmpty()) Body(e.reason, Modifier.padding(top = 2.dp), size = 16)
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (today && !e.done) VButton(if (open) s(R.string.pro_start) else s(R.string.pro_call_now), { env.call(e.patient.name, me) }, Modifier.weight(1f), variant = if (next) BtnVariant.Primary else BtnVariant.Soft, small = true, icon = VoltikIcons.Video)
            VButton(s(R.string.pro_see_file), { env.go(PatientFileRoute(e.patient.id)) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.User)
        }
        ChipRow(Modifier.padding(top = 6.dp)) {
            VButton(s(R.string.pro_message), { env.writeTo(e.patient) }, variant = BtnVariant.Ghost, small = true)
            if (!e.done) {
                VButton(s(R.string.visit_move), { env.go(MoveVisitRoute(e.id, e.date.toEpochDay())) }, variant = BtnVariant.Ghost, small = true)
                VButton(s(R.string.visit_cancel), { cancelling = true }, variant = BtnVariant.Ghost, small = true)
            }
        }
    }
    if (cancelling) {
        val done = s(R.string.visit_cancelled)
        val failed = s(R.string.error_rejected_title)
        val first = s(R.string.cancel_message, shortDate(e.date), hour(e.time))
        var message by rememberSaveable { mutableStateOf(first) }
        Sheet({ cancelling = false }, s(R.string.visit_cancel_ask)) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Body("${e.patient.name}, ${longDate(e.date)}, ${hour(e.time)}.")
                Field(s(R.string.cancel_tell), message, { message = it.take(400) }, lines = 5)
                VButton(s(R.string.visit_cancel_yes), {
                    cancelling = false
                    env.scope.launch { env.repos.professional.cancel(e.id, message.trim()).onSuccess { env.changed(); toaster.show(done) }.onFailure { toaster.show(failed) } }
                }, full = true)
                VButton(s(R.string.visit_keep), { cancelling = false }, variant = BtnVariant.Soft, full = true)
            }
        }
    }
}

/** The doctor moves an appointment to one of the hours still free. */
@Composable
fun MoveVisitScreen(id: String, epochDay: Long) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val days = rememberWorkDays()
    var day by rememberSaveable { mutableIntStateOf(days.indexOf(LocalDate.ofEpochDay(epochDay)).coerceAtLeast(0)) }
    var slot by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val done = s(R.string.visit_moved_told)
    val failed = s(R.string.error_rejected_title)
    val load = rememberLoad(id) { env.repos.professional.agenda(LocalDate.ofEpochDay(epochDay)).map { l -> l.first { it.id == id } } }
    Page(s(R.string.visit_move_title), { env.back() }, foot = {
        VButton(slot?.let { s(R.string.visit_move_to, shortDate(days[day]), it) } ?: s(R.string.book_choose), {
            val t = LocalTime.parse(slot ?: return@VButton)
            saving = true
            env.scope.launch {
                env.repos.professional.reschedule(id, days[day], t).onSuccess { env.changed(); toaster.show(done); env.back() }.onFailure { toaster.show(failed) }
                saving = false
            }
        }, enabled = slot != null, loading = saving, full = true)
    }) {
        Loaded(load) { e ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VList { row { Li(e.patient.name, s(R.string.visit_was, "${longDate(e.date)}, ${hour(e.time)}"), lead = { Avatar(e.patient.initials, 44.dp, navy = true) }) } }
                PickSlot(days, day, { day = it; slot = null }, slot?.let { LocalTime.parse(it) }, { slot = it.toString() }) { env.repos.professional.slots(it) }
            }
        }
    }
}

/** "Disponibilidade": the days and hours patients can book, how long each appointment is, and days off. */
@Composable
fun AvailabilityScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(Unit) { env.repos.professional.availability() }
    val value = load.value
    if (value == null) Page(s(R.string.pro_availability_title), { env.back() }) { Loaded(load, soon = s(R.string.agenda_soon)) { } }
    else EditAvailability(value)
}

@Composable
private fun EditAvailability(first: Availability) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var a by remember { mutableStateOf(first) }
    var openDay by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val done = s(R.string.pro_availability_done)
    val failed = s(R.string.error_rejected_title)
    val wrong = a.week.any { it.on && !it.from.isBefore(it.to) } || a.lunch && !a.lunchFrom.isBefore(a.lunchTo)
    val leave = com.voltikhealth.app.ui.patient.rememberLeave(a != first, saving) { env.back() }
    fun day(i: Int, change: (WorkDay) -> WorkDay) { a = a.copy(week = a.week.mapIndexed { n, d -> if (n == i) change(d) else d }) }
    Page(s(R.string.pro_availability_title), leave, foot = {
        VButton(s(R.string.save), {
            saving = true
            env.scope.launch {
                env.repos.professional.setAvailability(a).onSuccess { env.changed(); toaster.show(done); env.back() }.onFailure { toaster.show(failed) }
                saving = false
            }
        }, enabled = a != first && !wrong, loading = saving, full = true)
    }) {
        Muted(s(R.string.avail_intro), Modifier.padding(bottom = 14.dp))
        VList(Modifier.animateContentSize()) {
            a.week.forEachIndexed { i, d ->
                row {
                    val name = java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).replaceFirstChar { it.uppercase() }
                    Column {
                        Li(name, if (d.on) s(R.string.avail_hours, hour(d.from), hour(d.to)) else s(R.string.avail_off), onClick = if (d.on) ({ openDay = if (openDay == i) null else i }) else null, chevron = false) {
                            VSwitch(d.on, { on -> day(i) { it.copy(on = on) }; openDay = if (on) i else null }, name)
                        }
                        if (d.on && openDay == i) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TimeRow(s(R.string.avail_from), d.from) { t -> day(i) { it.copy(from = t) } }
                            TimeRow(s(R.string.avail_to), d.to) { t -> day(i) { it.copy(to = t) } }
                            if (!d.from.isBefore(d.to)) com.voltikhealth.app.ui.kit.FieldError(s(R.string.avail_wrong))
                        }
                    }
                }
            }
        }
        Sect(s(R.string.avail_length))
        val lengths = listOf(15, 20, 30, 45, 60)
        PickChips(lengths.map { "$it min" }, lengths.indexOf(a.minutes).takeIf { it >= 0 }) { a = a.copy(minutes = lengths[it]) }
        VList(Modifier.padding(top = 14.dp)) { row { com.voltikhealth.app.ui.patient.Toggle(VoltikIcons.Cup, s(R.string.avail_lunch), s(R.string.avail_hours, hour(a.lunchFrom), hour(a.lunchTo)), a.lunch) { a = a.copy(lunch = it) } } }
        if (a.lunch) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeRow(s(R.string.avail_from), a.lunchFrom) { t -> a = a.copy(lunchFrom = t) }
            TimeRow(s(R.string.avail_to), a.lunchTo) { t -> a = a.copy(lunchTo = t) }
            if (!a.lunchFrom.isBefore(a.lunchTo)) com.voltikhealth.app.ui.kit.FieldError(s(R.string.avail_wrong))
        }
        Sect(s(R.string.avail_days_off))
        a.daysOff.filter { !it.isBefore(env.today) }.sorted().let { off ->
            if (off.isNotEmpty()) VList(Modifier.padding(bottom = 12.dp)) {
                off.forEach { d ->
                    row {
                        val booked = rememberLoad(d, env.requests.version) { env.repos.professional.agenda(d) }.value.orEmpty().size
                        Li(longDate(d), if (booked == 1) s(R.string.avail_booked_one) else if (booked > 1) s(R.string.avail_booked, booked) else null) {
                            IconCircle(VoltikIcons.Trash, s(R.string.remove_item, longDate(d)), { a = a.copy(daysOff = a.daysOff - d) })
                        }
                    }
                }
            }
        }
        VButton(s(R.string.avail_add_day), { picking = true }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
    }
    if (picking) DayPicker(env.today.plusDays(1), env.today.plusYears(1), { picking = false }, first = env.today) { a = a.copy(daysOff = a.daysOff + it) }
}

private fun hour(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
