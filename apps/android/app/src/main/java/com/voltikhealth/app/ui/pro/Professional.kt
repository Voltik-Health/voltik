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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.AgendaEntry
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.Availability
import com.voltikhealth.app.domain.GMI_DAYS
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.WorkDay
import com.voltikhealth.app.domain.parse
import com.voltikhealth.app.domain.typicalDay
import com.voltikhealth.app.ui.auth.diabetesLabel
import com.voltikhealth.app.ui.common.AlertRows
import com.voltikhealth.app.ui.common.FiveRanges
import com.voltikhealth.app.ui.common.TypicalDayCard
import com.voltikhealth.app.ui.common.dayName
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
import com.voltikhealth.app.ui.kit.Kpis
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.RadioRow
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
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.patient.BandChip
import com.voltikhealth.app.ui.patient.Dates
import com.voltikhealth.app.ui.patient.DayPages
import com.voltikhealth.app.ui.patient.DayPicker
import com.voltikhealth.app.ui.patient.PickSlot
import com.voltikhealth.app.ui.patient.Toggle
import com.voltikhealth.app.ui.patient.mealName
import com.voltikhealth.app.ui.patient.rememberLeave
import com.voltikhealth.app.ui.patient.rememberWorkDays
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.AvailabilityRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.MoveVisitRoute
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.SimpleProfileRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.root.personFor
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Order { First, Lows, Range, Name }

/** "Doentes": who needs attention comes first, with the reason written. Filters and order for who follows many. */
@Composable
fun PatientsScreen() {
    val env = LocalEnv.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var order by rememberSaveable { mutableStateOf(Order.First) }
    var ordering by remember { mutableStateOf(false) }
    val load = rememberLoad(env.requests.version) { env.repos.professional.patients() }
    val names = mapOf(
        Order.First to s(R.string.order_first), Order.Lows to s(R.string.order_lows),
        Order.Range to s(R.string.order_range), Order.Name to s(R.string.order_name),
    )
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.tab_patients), load.value?.let { s(R.string.pro_count, it.size) }) { Avatar(personFor(env.ready).initials, navy = true, onClick = { env.tab(SimpleProfileRoute) }, label = s(R.string.a11y_profile)) }
        ScrollBody {
            Loaded(load, soon = s(R.string.pro_soon)) { patients ->
                val tests: List<Pair<String, (PatientSummary) -> Boolean>> = listOf(
                    s(R.string.pro_all) to { _ -> true },
                    s(R.string.pro_with_alerts) to { p -> p.weekAlerts > 0 },
                    s(R.string.pro_out_of_range) to { p -> p.outOfRange() },
                    s(R.string.pro_out_now) to { p -> p.status !in setOf(GlucoseStatus.InRange, GlucoseStatus.Stale) },
                    s(R.string.pro_silent) to { p -> p.status == GlucoseStatus.Stale },
                )
                SearchBox(query, { query = it }, s(R.string.pro_search), Modifier.padding(bottom = 12.dp))
                PickChips(tests.map { (n, ok) -> "$n (${patients.count(ok)})" }, filter, Modifier.padding(bottom = 12.dp)) { filter = it }
                val found = patients.filter { it.name.contains(query.trim(), ignoreCase = true) && tests[filter].second(it) }
                val list = when (order) {
                    Order.First -> found.sortedWith(compareByDescending<PatientSummary> { it.reason != null }.thenByDescending { it.veryLowPct }.thenByDescending { it.lows })
                    Order.Lows -> found.sortedByDescending { it.lows }
                    Order.Range -> found.sortedBy { it.timeInRangePct }
                    Order.Name -> found.sortedBy { it.name }
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Muted(s(R.string.last_14), Modifier.weight(1f))
                    VButton(names.getValue(order), { ordering = true }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.ArrowDown)
                }
                if (list.isEmpty()) VCard { EmptyState(s(R.string.pro_none), s(R.string.pro_none_sub), icon = VoltikIcons.Search) }
                val (first, others) = if (order == Order.First) list.partition { it.reason != null } else emptyList<PatientSummary>() to list
                if (first.isNotEmpty()) { Sect(s(R.string.see_first), top = 0.dp); PatientList(first) }
                if (others.isNotEmpty()) { if (first.isNotEmpty()) Sect(s(R.string.other_patients), top = 20.dp); PatientList(others) }
            }
        }
    }
    if (ordering) Sheet({ ordering = false }, s(R.string.order_title)) {
        VList(Modifier.padding(top = 6.dp, bottom = 12.dp)) { names.forEach { (o, n) -> row { RadioRow(n, selected = o == order) { order = o; ordering = false } } } }
    }
}

/** Under the 70 % of the consensus in the last 14 days. */
private fun PatientSummary.outOfRange() = timeInRangePct < 70

/** Red is kept for what is dangerous: readings under 54 or a low now. A 186 is amber. */
private fun PatientSummary.atRisk() = veryLowPct > 0 || status == GlucoseStatus.Low || status == GlucoseStatus.CriticalLow

@Composable
private fun PatientList(list: List<PatientSummary>) {
    val env = LocalEnv.current
    VList {
        list.forEach { p ->
            row {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { env.go(PatientFileRoute(p.index)) }.padding(horizontal = 16.dp, vertical = 14.dp).semantics(mergeDescendants = true) { },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(p.initials, 46.dp, navy = true)
                    Column(Modifier.weight(1f)) {
                        Body(p.name, size = 18, bold = true)
                        Muted(s(R.string.pro_row, p.age, p.diabetesLabel, p.syncedAgo), size = 14)
                        Body(inUnits(p.reason ?: p.note), Modifier.padding(top = 4.dp), size = 15)
                        ChipRow(Modifier.padding(top = 8.dp)) {
                            val value = glucoseText(p.glucose)
                            when (p.status) {
                                GlucoseStatus.Stale -> Chip(s(R.string.pro_last_value, value), ChipKind.Plain, compact = true)
                                GlucoseStatus.InRange -> Chip(value, ChipKind.Ok, compact = true)
                                GlucoseStatus.High, GlucoseStatus.CriticalHigh -> Chip(value, ChipKind.Warn, compact = true)
                                else -> Chip(value, ChipKind.Risk, compact = true)
                            }
                            if (p.weekAlerts > 0) Chip(if (p.weekAlerts == 1) s(R.string.pro_one_alert) else s(R.string.pro_alerts, p.weekAlerts), if (p.atRisk()) ChipKind.Risk else ChipKind.Warn, compact = true)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) { Display("${p.timeInRangePct}%", 20); Muted(s(R.string.fact_in), size = 13) }
                }
            }
        }
    }
}

private val FILE_DAYS = listOf(7, 14, 30)

/** A patient's page: what to do now, then the days the doctor chose in the shape of the clinical reports. */
@Composable
fun PatientFileScreen(index: Int) {
    val env = LocalEnv.current
    val zone = env.clock.zone
    val me = personFor(env.ready).initials
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var fromDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(14).toEpochDay()) }
    var toDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(1).toEpochDay()) }
    // Whole days: today is not over yet and would weigh as if it were.
    val from = if (mode < FILE_DAYS.size) env.today.minusDays(FILE_DAYS[mode].toLong()) else LocalDate.ofEpochDay(fromDay)
    val to = if (mode < FILE_DAYS.size) env.today.minusDays(1) else LocalDate.ofEpochDay(toDay)
    val who = rememberLoad(env.requests.version) { env.repos.professional.patients().map { it[index] } }
    val p = who.value
    Page(p?.name ?: "", { env.back() }, subtitle = p?.let { s(R.string.pro_row, it.age, it.diabetesLabel, it.syncedAgo) }) {
        Loaded(who) { patient ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                patient.reason?.let { Note(VoltikIcons.Warn, inUnits(it), risk = patient.atRisk()) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VButton(s(R.string.pro_call), { env.call(patient.name, me) }, Modifier.weight(1f), small = true, icon = VoltikIcons.Video)
                    VButton(s(R.string.pro_message), { env.writeTo(patient) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Msg)
                }
                NowCard(patient)
                Column {
                    Seg(FILE_DAYS.map { s(R.string.days_count, it) } + s(R.string.period_custom), mode, { mode = it }, Modifier.padding(bottom = 14.dp))
                    if (mode == FILE_DAYS.size) Dates(from, to) { a, b -> fromDay = a.toEpochDay(); toDay = b.toEpochDay() }
                    Figures(patient, from, to)
                }
                VButton(s(R.string.pro_report), { env.go(NewReportRoute(from.toEpochDay(), to.toEpochDay(), index)) }, full = true, icon = VoltikIcons.Doc)
                PatientDiary(patient)
                Column {
                    Sect(s(R.string.recent_alerts), top = 6.dp)
                    val alerts = rememberLoad(index, env.requests.version) { env.repos.professional.alerts(patient) }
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

private fun AppEnv.writeTo(p: PatientSummary) = scope.launch { repos.professional.threadFor(p).onSuccess { go(ThreadRoute(it)) } }

/** The value now and the last 24 hours. */
@Composable
private fun NowCard(p: PatientSummary) {
    val env = LocalEnv.current
    val now = env.clock.instant()
    val load = rememberLoad(p.index, env.requests.version) { env.repos.professional.readings(p, now.minus(Duration.ofHours(24)), now) }
    VCard(padding = 16.dp) {
        Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Muted(if (p.status == GlucoseStatus.Stale) s(R.string.pro_last_reading, p.syncedAgo) else s(R.string.pro_now, p.syncedAgo))
                Display(glucoseText(p.glucose), 26)
            }
            if (p.status == GlucoseStatus.Stale) StatusChip(p.status) else BandChip(p.status)
        }
        Loaded(load) { list ->
            val start = now.minus(Duration.ofHours(24))
            if (list.size > 1) TimeChart(
                list.map { ChartPoint((Duration.between(start, it.measuredAt).seconds / 86_400f).coerceIn(0f, 1f), it.valueMgDl) }, s(R.string.pro_day_chart), height = 130.dp,
                xLabels = listOf(s(R.string.hours_ago_24), s(R.string.hours_ago_12), s(R.string.now)), maxGap = 0.03f,
            )
        }
    }
}

@Composable
private fun Figures(p: PatientSummary, from: LocalDate, to: LocalDate) {
    val env = LocalEnv.current
    val load = rememberLoad(p.index, from, to, env.requests.version) { env.repos.professional.file(p, from, to) }
    Loaded(load) { f ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (f.coveragePct == 0) { VCard { Body(s(R.string.pro_no_data)) }; return@Column }
            Muted(s(R.string.file_intro, shortDate(f.from), shortDate(f.to), f.coveragePct), size = 16)
            if (f.coveragePct < 70) Note(VoltikIcons.Info, s(R.string.file_low_coverage))
            Kpis(f.stats)
            VCard {
                Display(s(R.string.file_ranges), 18, Modifier.padding(bottom = 12.dp))
                FiveRanges(f.stats)
                val gmi = if (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1 >= GMI_DAYS) s(R.string.file_gmi, num(f.gmi)) + ", " else ""
                Muted(gmi + s(R.string.file_cv, f.cvPct), Modifier.padding(top = 12.dp))
            }
            if (f.typicalDay.isNotEmpty()) TypicalDayCard(f.typicalDay)
            f.pattern?.let { (title, body) -> VCard { Body(title, bold = true); Body(body, Modifier.padding(top = 4.dp)) } }
            VList { row { Li(s(R.string.file_treatment), f.treatment, lead = { LeadIcon(VoltikIcons.Syringe) }) } }
        }
    }
}

/** What the patient logged, one day at a time. */
@Composable
private fun PatientDiary(p: PatientSummary) {
    val env = LocalEnv.current
    var back by rememberSaveable { mutableIntStateOf(0) }
    val day = env.today.minusDays(back.toLong())
    Column {
        Row(Modifier.padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Display(s(R.string.pro_diary, dayName(day, env.today).replaceFirstChar { it.lowercase() }), 19, Modifier.weight(1f).semantics { heading() })
            IconCircle(VoltikIcons.Back, s(R.string.day_before), { back++ })
            if (back > 0) IconCircle(VoltikIcons.Chev, s(R.string.day_after), { back-- })
        }
        val load = rememberLoad(p.index, day, env.requests.version) { env.repos.professional.diary(p, day) }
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
            VButton(s(R.string.pro_availability_title), { env.go(AvailabilityRoute) }, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Cal)
        }
        ScrollBody {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DayPages(days, day) { day = it }
                Loaded(load, soon = s(R.string.pro_soon)) { entries ->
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
                Muted(listOf(s(R.string.teleconsult), e.patient.diabetesLabel).joinToString(", "))
                if (e.reason.isNotEmpty()) Body(e.reason, Modifier.padding(top = 2.dp), size = 16)
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (today && !e.done) VButton(if (open) s(R.string.pro_start) else s(R.string.pro_call_now), { env.call(e.patient.name, me) }, Modifier.weight(1f), variant = if (next) BtnVariant.Primary else BtnVariant.Soft, small = true, icon = VoltikIcons.Video)
            VButton(s(R.string.pro_see_file), { env.go(PatientFileRoute(e.patient.index)) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.User)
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
    if (value == null) Page(s(R.string.pro_availability_title), { env.back() }) { Loaded(load, soon = s(R.string.pro_soon)) { } }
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
