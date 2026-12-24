package com.voltikhealth.app.ui.patient

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.ui.common.dayName
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ChartMark
import com.voltikhealth.app.ui.kit.ChartPoint
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PlusButton
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TimeChart
import com.voltikhealth.app.ui.kit.TimeRow
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.glucoseUnit
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberClock
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.kit.weekdayShort
import com.voltikhealth.app.ui.root.ActivityRoute
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.EditRoute
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.InsulinRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.MealRoute
import com.voltikhealth.app.ui.root.PastFingerstickRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How far ahead a meal can be planned. */
private const val PLAN_DAYS = 60L

/** Above this text size, what sits side by side goes one under the other. */
private const val LARGE_TEXT = 1.3f

/** What happened at one moment of the day, ready to show. */
private data class Entry(val at: Instant, val icon: ImageVector, val title: String, val sub: String, val value: String, val route: Any)

/** One meal: the foods of a section that share the hour and are both eaten or both planned. */
private data class MealGroup(val slot: MealSlot, val at: Instant, val eaten: Boolean, val items: List<DiaryItem>) {
    val carbs get() = items.sumOf { it.carbs }
    /** Someone said the hour: without it, [at] is only the usual one and serves to put the day in order. */
    val timed get() = items.all { it.at != null }
}

private fun DiaryDay.groups(zone: java.time.ZoneId): List<MealGroup> = MealSlot.entries.flatMap { slot ->
    meals[slot].orEmpty().groupBy { (it.at ?: momentOf(date, usualTime(slot), zone)) to it.eaten }
        .map { (k, items) -> MealGroup(slot, k.first, k.second, items) }.sortedBy { it.at }
}

/** The hour a meal usually has, until the person says another. */
internal fun usualTime(slot: MealSlot): LocalTime =
    LocalTime.of(when (slot) { MealSlot.Breakfast -> 8; MealSlot.Lunch -> 13; MealSlot.Snack -> 16; MealSlot.Dinner -> 20; MealSlot.Other -> 11 }, 0)

/** What the glucose sensor measured around a meal: just before it, and two hours later once they have passed. */
private data class Around(val before: Int?, val after: Int?)

private fun List<GlucoseReading>.around(meal: Instant, now: Instant): Around {
    val sensor = filter { it.source == ReadingSource.Sensor }
    val twoHours = meal.plusSeconds(2 * 3600)
    return Around(
        sensor.filter { it.measuredAt in meal.minusSeconds(600)..meal }.maxByOrNull { it.measuredAt }?.valueMgDl,
        if (now.isBefore(twoHours)) null
        else sensor.filter { it.measuredAt in twoHours.minusSeconds(600)..twoHours.plusSeconds(600) }.minByOrNull { Duration.between(twoHours, it.measuredAt).abs() }?.valueMgDl,
    )
}

/** "Sensor: 112 antes, 148 duas horas depois". Only says it: no colour, no judgement, no advice. */
@Composable
private fun Around.text(): String? = when {
    before != null && after != null -> s(R.string.sensor_both, glucoseNumber(before), glucoseNumber(after))
    before != null -> s(R.string.sensor_before, glucoseNumber(before))
    after != null -> s(R.string.sensor_after, glucoseNumber(after))
    else -> null
}

/**
 * "Diário": the day by meals, with insulin, activity and finger-pricks below, or by the
 * hour. What was eaten and what is only planned never add up together.
 */
@Composable
fun DiaryScreen() {
    val env = LocalEnv.current
    val date = env.requests.diaryDay ?: env.today
    var sheet by rememberSaveable { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var byHour by rememberSaveable { mutableStateOf(false) }
    val future = date.isAfter(env.today)
    fun add() { if (future) env.go(MealRoute(date.toEpochDay())) else sheet = true }
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.tab_diary), longDate(date)) {
            IconCircle(VoltikIcons.Cal, s(R.string.diary_pick_day), { calendar = true })
            PlusButton(if (future) s(R.string.diary_plan_meal) else s(R.string.diary_log)) { add() }
        }
        OfflineStripIfNeeded()
        // Another day starts from the top.
        val scroll = rememberSaveable(date, saver = ScrollState.Saver) { ScrollState(0) }
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(top = 6.dp, bottom = 28.dp)) {
            DayStrip(date, env.today) { env.requests.diaryDay = it }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
                // Each day keeps its own data: one day's never shows, or fails, under another's date.
                key(date) { DiaryDayBody(date, byHour, { byHour = it }, ::add) }
            }
        }
    }
    if (sheet) LogSheet(date) { sheet = false }
    if (calendar) DayPicker(date, env.today.plusDays(PLAN_DAYS), { calendar = false }) { env.requests.diaryDay = it }
}

/** The days, side by side, with the chosen one in the middle wherever it was chosen (here, the calendar, the history). */
@Composable
private fun DayStrip(date: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit) {
    val c = VoltikTheme.colors
    val density = LocalDensity.current
    val cell = 58.dp * (1f + (density.fontScale - 1f).coerceAtLeast(0f) * 0.6f)
    val gap = 8.dp
    val side = 20.dp
    val first = minOf(today.minusYears(1), date.minusDays(14))
    val days = ChronoUnit.DAYS.between(first, maxOf(today.plusDays(PLAN_DAYS), date)).toInt() + 1
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The item, and how much of it is hidden, that must come first for [date] to be in the middle.
        val (item, hidden) = with(density) {
            val step = (cell + gap).roundToPx()
            val space = ((maxWidth - cell) / 2 - side).roundToPx().coerceAtLeast(0)
            val before = (space + step - 1) / step
            val i = ChronoUnit.DAYS.between(first, date).toInt() - before
            if (i < 0) 0 to 0 else i to before * step - space
        }
        val state = rememberLazyListState(item, hidden)
        var placed by remember { mutableStateOf(false) }
        LaunchedEffect(date, maxWidth, cell) {
            if (placed) state.animateScrollToItem(item, hidden) else state.scrollToItem(item, hidden)
            placed = true
        }
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(gap)) {
            items(days, key = { first.toEpochDay() + it }) { i ->
                val d = first.plusDays(i.toLong())
                val on = d == date
                val near = d == today || d == today.minusDays(1) || d == today.plusDays(1)
                val label = if (near) "${dayName(d, today)}, ${longDate(d)}" else longDate(d)
                Column(
                    Modifier.width(cell).heightIn(min = 68.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (on) c.actionPrimaryBg else c.surface)
                        .border(1.dp, if (on) c.actionPrimaryBg else c.border, RoundedCornerShape(16.dp))
                        .selectable(on, role = Role.Tab) { onSelect(d) }
                        .semantics { contentDescription = label }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        if (d == today) s(R.string.today_lower) else weekdayShort(d), maxLines = 1,
                        style = VoltikTheme.type.caption.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) c.actionPrimaryFg else if (d == today) c.interactive else c.textMuted),
                    )
                    Display("${d.dayOfMonth}", 20, color = if (on) c.actionPrimaryFg else c.textPrimary)
                }
            }
        }
    }
}

/** The records of [date]. They load by themselves; the glucose around them comes in one request and may be missing. */
@Composable
private fun DiaryDayBody(date: LocalDate, byHour: Boolean, onByHour: (Boolean) -> Unit, onAdd: () -> Unit) {
    val env = LocalEnv.current
    val zone = env.clock.zone
    val future = date.isAfter(env.today)
    val now = rememberClock(env.clock, 60_000)
    // Every five minutes, so that "duas horas depois" shows up by itself.
    val turn = if (date.isBefore(env.today.minusDays(1))) 0 else now.epochSecond / 300
    val load = rememberLoad(date, env.requests.version, turn) { env.repos.diary.day(date) }
    val from = date.atStartOfDay(zone).toInstant()
    val to = date.plusDays(1).atStartOfDay(zone).toInstant()
    val glucose = rememberLoad(date, env.requests.version, turn) {
        // Until 2h10 after midnight: what came after a late dinner.
        if (future) Result.success(emptyList())
        else env.repos.glucose.range(from.minusSeconds(600), minOf(to.plusSeconds(7800), env.clock.instant().plusSeconds(60)))
    }
    val readings = glucose.value.orEmpty()
    val fingers = readings.filter { it.source == ReadingSource.Fingerstick && it.measuredAt >= from && it.measuredAt < to }
    Loaded(load) { day ->
        val groups = day.groups(zone)
        Summary(day)
        Seg(listOf(s(R.string.diary_by_meal), s(R.string.diary_by_hour)), if (byHour) 1 else 0, { onByHour(it == 1) }, Modifier.padding(bottom = 14.dp))
        if (byHour) HourView(day, groups, fingers, { readings.around(it, now) }, onAdd) else MealView(day, groups, fingers) { readings.around(it, now) }
        if (glucose.state is Load.Failed) Muted(s(R.string.finger_failed), Modifier.padding(top = 12.dp, start = 4.dp))
    }
}

/** Up to four numbers, only the ones that say something. Rapid and long-acting insulin are never added together. */
@Composable
private fun Summary(day: DiaryDay) {
    val env = LocalEnv.current
    val planned = day.items.filter { !it.eaten }
    val rapid = day.insulin.filter { it.kind == InsulinKind.Rapid }
    val numbers = listOfNotNull(
        if (day.items.isNotEmpty() && !day.date.isAfter(env.today)) "${num(day.eatenCarbs)} g" to s(R.string.sum_eaten) else null,
        if (planned.isEmpty()) null
        else "${num(planned.sumOf { it.carbs })} g" to if (day.date.isAfter(env.today)) s(R.string.sum_plan_day) else s(R.string.sum_to_eat),
        if (rapid.isNotEmpty()) "${num(rapid.sumOf { it.units })} U" to s(R.string.sum_rapid) else null,
        if (day.activities.isNotEmpty()) minutesText(day.activeMinutes) to s(R.string.sum_active) else null,
    )
    if (numbers.isEmpty()) return
    val perRow = if (LocalDensity.current.fontScale > LARGE_TEXT) 2 else 4
    VCard(Modifier.padding(bottom = 14.dp), padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            numbers.chunked(perRow).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEach { (value, label) ->
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                            Display(value, 20)
                            Muted(label, size = 14)
                        }
                    }
                    if (numbers.size > perRow) repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MealView(day: DiaryDay, groups: List<MealGroup>, fingers: List<GlucoseReading>, around: (Instant) -> Around) {
    val env = LocalEnv.current
    val epoch = day.date.toEpochDay()
    val future = day.date.isAfter(env.today)
    val eat = rememberEat(day.date)
    val before = rememberLoad(day.date, env.requests.version) { env.repos.diary.day(day.date.minusDays(1)) }.value
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MealSlot.entries.forEach { slot ->
            val mine = groups.filter { it.slot == slot }
            val name = mealName(slot)
            // One hour for the whole meal goes on top; more than one goes beside each.
            val single = mine.singleOrNull()?.takeIf { it.timed }
            SectionCard(
                mealIcon(slot), name,
                when {
                    mine.isEmpty() -> if (future) s(R.string.diary_nothing_planned) else s(R.string.diary_nothing)
                    // What was eaten and what is only planned are never one number.
                    mine.any { it.eaten } && mine.any { !it.eaten } -> s(R.string.diary_both, num(mine.filter { it.eaten }.sumOf { it.carbs }), num(mine.filter { !it.eaten }.sumOf { it.carbs }))
                    else -> s(R.string.diary_about, num(mine.sumOf { g -> g.carbs })) + (single?.let { ", ${timeOf(it.at)}" } ?: "")
                },
                if (future) s(R.string.diary_plan_one, name.lowercase()) else s(R.string.diary_log_one, name.lowercase()),
                { env.go(MealRoute(epoch, slot.name)) },
            ) {
                mine.forEach { g ->
                    if (single == null && g.timed) {
                        HorizontalDivider(thickness = 1.dp, color = VoltikTheme.colors.border)
                        Muted(timeOf(g.at), Modifier.padding(start = 16.dp, top = 10.dp), size = 14)
                    }
                    g.items.forEachIndexed { i, item ->
                        if (i > 0 || single != null || !g.timed) HorizontalDivider(thickness = 1.dp, color = VoltikTheme.colors.border)
                        FoodRow(g, item, epoch, future) { eat(g.copy(items = g.items.filter { it.id == item.id })) }
                    }
                    val sensor = if (g.eaten && g.timed) around(g.at).text() else null
                    if (sensor != null) Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(VoltikIcons.Sensor, null, Modifier.size(18.dp), tint = VoltikTheme.colors.interactive)
                        Muted(sensor, size = 14)
                    }
                }
                if (mine.isEmpty() && before != null) RepeatRow(day.date, slot, before)
            }
        }
        // A day still to come only has a plan.
        if (!future) {
            val contexts = contextNames()
            SectionCard(
                VoltikIcons.Syringe, s(R.string.quick_insulin), if (day.insulin.isEmpty()) s(R.string.diary_nothing) else null,
                s(R.string.diary_log_insulin), { env.go(InsulinRoute(epoch)) },
            ) {
                day.insulin.sortedBy { it.at }.forEach { RecordRow(insulinName(it.kind), timeOf(it.at), "${num(it.units)} U", EditRoute(epoch, "insulin", it.id)) }
            }
            SectionCard(
                VoltikIcons.Run, s(R.string.quick_activity), if (day.activities.isEmpty()) s(R.string.diary_nothing) else null,
                s(R.string.diary_log_activity), { env.go(ActivityRoute(epoch)) },
            ) {
                day.activities.sortedBy { it.startedAt }.forEach {
                    RecordRow(it.name, "${timeOf(it.startedAt)}, " + s(R.string.activity_effort_in, intensityName(it.intensity).lowercase()), minutesText(it.minutes), EditRoute(epoch, "activity", it.id))
                }
            }
            SectionCard(
                VoltikIcons.Drop, s(R.string.diary_fingers), if (fingers.isEmpty()) s(R.string.diary_nothing) else null,
                s(R.string.diary_log_finger), { env.go(if (day.date == env.today) FingerstickRoute else PastFingerstickRoute(epoch)) },
            ) {
                fingers.sortedBy { it.measuredAt }.forEach {
                    RecordRow(fingerContext(it, contexts).ifEmpty { s(R.string.finger_title) }, timeOf(it.measuredAt), glucoseText(it.valueMgDl), EditRoute(epoch, "finger", "${it.id}"))
                }
            }
        }
    }
    if (day.date == env.today) Muted(s(R.string.diary_watch_note), Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp))
}

/**
 * The same meal as the day before, in one touch. It keeps the hour of that day; when that
 * hour is still to come it goes in as a plan, never as something already eaten.
 */
@Composable
private fun RepeatRow(date: LocalDate, slot: MealSlot, before: DiaryDay) {
    val env = LocalEnv.current
    // A plan nobody confirmed was not a meal.
    val copy = before.meals[slot].orEmpty().let { items -> if (before.date.isBefore(env.today)) items.filter { it.eaten } else items }
    if (copy.isEmpty()) return
    val (busy, repeat) = rememberRepeat(date, slot, copy)
    val c = VoltikTheme.colors
    HorizontalDivider(thickness = 1.dp, color = c.border)
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !busy, role = Role.Button, onClick = repeat).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Body(
                if (before.date == env.today) s(R.string.repeat_today) else if (before.date == env.today.minusDays(1)) s(R.string.repeat_yesterday)
                else s(R.string.repeat_before),
                size = 16, bold = true, color = c.interactive,
            )
            Muted(copy.joinToString(", ") { it.foodName } + ", ${num(copy.sumOf { it.carbs })} g", size = 14)
        }
        Icon(VoltikIcons.Refresh, null, Modifier.size(22.dp), tint = c.interactive)
    }
}

/** Logs [copy] again in the same meal of [date], at the same hour: a plan while that hour has not come. */
@Composable
private fun rememberRepeat(date: LocalDate, slot: MealSlot, copy: List<DiaryItem>): Pair<Boolean, () -> Unit> {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    val zone = env.clock.zone
    val at = momentOf(date, copy.firstNotNullOfOrNull { it.at }?.atZone(zone)?.toLocalTime() ?: usualTime(slot), zone)
    val eaten = !at.isAfter(env.clock.instant())
    val name = mealName(slot)
    val failed = s(R.string.error_rejected_title)
    var busy by remember { mutableStateOf(false) }
    return busy to {
        busy = true
        env.scope.launch {
            val key = java.util.UUID.randomUUID().toString()
            val ids = mutableListOf<String>()
            var problem = false
            copy.forEachIndexed { i, item -> if (!problem) env.repos.diary.addFood(date, slot, foodFor(env, item), item.quantity, eaten, "$key-$i", at).onSuccess { ids += it }.onFailure { problem = true } }
            if (ids.isEmpty()) toaster.show(failed)
            else saved(
                if (problem) res.getString(R.string.meal_saved_part)
                else if (eaten) res.getString(R.string.meal_saved, name, copy.sumOf { it.carbs }.roundToInt())
                else res.getString(R.string.meal_planned, name, copy.sumOf { it.carbs }.roundToInt()),
            ) { env.repos.diary.day(date).mapCatching { d -> d.items.filter { it.id in ids }.distinctBy { it.id to it.itemId }.forEach { env.repos.diary.deleteFood(date, it).getOrThrow() } } }
            busy = false
        }
    }
}

@Composable
private fun fingerContext(r: GlucoseReading, names: List<String>): String =
    LocalEnv.current.prefs.readingContext[r.measuredAt.epochSecond.toString()]?.toIntOrNull()?.let(names::getOrNull).orEmpty()

/** One part of the day: its icon and name, how much there is, the "+", and each record under a line. */
@Composable
private fun SectionCard(icon: ImageVector, title: String, sub: String?, addLabel: String, onAdd: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val large = LocalDensity.current.fontScale > LARGE_TEXT
    VCard(Modifier.animateContentSize(), padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Large letters need the room of the icon: "Pequeno-almoço" must not be cut in two.
            if (!large) IconBadge(icon)
            Column(Modifier.weight(1f)) {
                Display(title, if (large) 17 else 19, Modifier.semantics { heading() })
                if (sub != null) Muted(sub)
            }
            PlusButton(addLabel, onAdd)
        }
        content()
    }
}

/** One food of a meal: its name, how much below and the grams on the right, or "Já comi" while it is only planned. */
@Composable
private fun FoodRow(g: MealGroup, item: DiaryItem, epoch: Long, future: Boolean, onEat: () -> Unit) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().background(if (g.eaten) androidx.compose.ui.graphics.Color.Transparent else c.plannedRow)
            .clickable(onClickLabel = s(R.string.diary_edit), role = Role.Button) { env.go(EditRoute(epoch, "meal", "${g.slot.name}|${g.at.epochSecond}|${if (g.eaten) 1 else 0}")) }
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Body(item.foodName, bold = true, lineHeight = 1.3)
            // A meal of only carbohydrates has no amount to say.
            val amount = if (item.unit == "g") null else quantityText(item.quantity, item.unit)
            if (g.eaten) { if (amount != null) Muted(amount, size = 14) }
            else ChipRow(Modifier.padding(top = 2.dp)) {
                Muted(listOfNotNull(amount, "${num(item.carbs)} g").joinToString(", "), size = 14)
                Tag(s(R.string.planned))
            }
        }
        if (g.eaten) Display("${num(item.carbs)} g", 16)
        // Only once the day has come: tomorrow's dinner was not eaten yet.
        else if (!future) Box(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(c.surface).border(1.5.dp, c.interactive, RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onEat).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(s(R.string.addmeal_ate), style = VoltikTheme.type.label.copy(fontSize = 15.sp, color = c.interactive)) }
    }
}

/** Room for "08:10" in one line, whatever the size of the letters. */
@Composable
private fun hourWidth() = 44.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)

/** The hour on the left, under the icon of the section; above the text when the letters are large. */
@Composable
private fun Timed(at: Instant?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalDensity.current.fontScale > LARGE_TEXT) Column(modifier.fillMaxWidth()) {
        if (at != null) Hour(at)
        content()
    } else Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(hourWidth()).alignByBaseline()) { if (at != null) Hour(at) }
        Column(Modifier.weight(1f).alignByBaseline(), content = content)
    }
}

/** One meal: its hour, its foods, what the sensor saw around it, and "Já comi" while it is only planned. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealRow(g: MealGroup, epoch: Long, future: Boolean, grams: Boolean, sensor: String?, title: String? = null, onEat: () -> Unit) {
    val env = LocalEnv.current
    Timed(
        g.at.takeIf { g.timed },
        Modifier.clickable(onClickLabel = s(R.string.diary_edit), role = Role.Button) { env.go(EditRoute(epoch, "meal", "${g.slot.name}|${g.at.epochSecond}|${if (g.eaten) 1 else 0}")) }
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp).wrapContentHeight(),
    ) {
        if (title != null) Body(title, bold = true)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            g.items.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Body(foodLine(item), Modifier.weight(1f).alignByBaseline(), size = 16, lineHeight = 1.35)
                    if (grams) Display("${num(item.carbs)} g", 15, Modifier.alignByBaseline(), weight = FontWeight.Bold)
                }
            }
            if (sensor != null) Muted(sensor, size = 14)
            // Only once the day has come: tomorrow's dinner was not eaten yet.
            if (!g.eaten && !future) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (title == null) Tag(s(R.string.planned))
                VButton(s(R.string.addmeal_ate), onEat, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Check)
            }
        }
    }
}

/** "Sopa de legumes, 1 tigela", the amount quieter than the food. A meal of only carbohydrates has no amount to say. */
@Composable
private fun foodLine(i: DiaryItem): AnnotatedString {
    // The number stays on the same line as its unit.
    val amount = if (i.unit == "g") null else quantityText(i.quantity, i.unit).replaceFirst(' ', '\u00A0')
    val quiet = VoltikTheme.colors.textMuted
    return buildAnnotatedString {
        append(i.foodName)
        if (amount != null) withStyle(SpanStyle(color = quiet)) { append(", $amount") }
    }
}

/** A dose, an activity or a finger-prick inside its card, like a food. */
@Composable
private fun RecordRow(title: String, sub: String, value: String, route: Any) {
    val env = LocalEnv.current
    HorizontalDivider(thickness = 1.dp, color = VoltikTheme.colors.border)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = s(R.string.diary_edit), role = Role.Button) { env.go(route) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Body(title, bold = true, lineHeight = 1.3)
            Muted(sub, size = 14)
        }
        Display(value, 16)
    }
}

/** The day in the order it happened, most recent first, and what is still planned below. */
@Composable
private fun HourView(day: DiaryDay, groups: List<MealGroup>, fingers: List<GlucoseReading>, around: (Instant) -> Around, onAdd: () -> Unit) {
    val env = LocalEnv.current
    val epoch = day.date.toEpochDay()
    val future = day.date.isAfter(env.today)
    val contexts = contextNames()
    val eat = rememberEat(day.date)
    val entries = groups.filter { it.eaten }.map { g ->
        val sensor = if (g.timed) around(g.at).text() else null
        Entry(g.at, mealIcon(g.slot), mealName(g.slot), listOfNotNull(g.items.joinToString(", ") { it.foodName }, sensor).joinToString("\n"), "${num(g.carbs)} g", EditRoute(epoch, "meal", "${g.slot.name}|${g.at.epochSecond}|1"))
    } + day.insulin.map {
        Entry(it.at, VoltikIcons.Syringe, if (it.kind == InsulinKind.Rapid) s(R.string.insulin_rapid_full) else s(R.string.insulin_long_full), "", "${num(it.units)} U", EditRoute(epoch, "insulin", it.id))
    } + day.activities.map {
        Entry(it.startedAt, VoltikIcons.Run, it.name, s(R.string.activity_effort_is, intensityName(it.intensity).lowercase()), minutesText(it.minutes), EditRoute(epoch, "activity", it.id))
    } + fingers.map {
        Entry(it.measuredAt, VoltikIcons.Drop, s(R.string.finger_title), fingerContext(it, contexts), glucoseText(it.valueMgDl), EditRoute(epoch, "finger", "${it.id}"))
    }
    val planned = groups.filter { !it.eaten }.sortedBy { it.at }
    if (entries.isEmpty() && planned.isEmpty()) {
        VCard {
            EmptyState(
                if (future) s(R.string.diary_empty_plan) else s(R.string.diary_empty),
                if (future) s(R.string.diary_empty_plan_sub) else s(R.string.diary_empty_sub),
                icon = VoltikIcons.Diary,
            ) { VButton(if (future) s(R.string.diary_plan_meal) else s(R.string.diary_log), onAdd, small = true) }
        }
        return
    }
    if (entries.isNotEmpty()) VList(Modifier.animateContentSize()) {
        entries.sortedByDescending { it.at }.forEach { e -> row { EntryRow(e) } }
    }
    if (planned.isNotEmpty()) {
        if (!future) Sect(s(R.string.planned), top = if (entries.isEmpty()) 4.dp else 20.dp)
        VList(Modifier.animateContentSize()) {
            planned.forEach { g -> row { MealRow(g, epoch, future, grams = true, sensor = null, title = mealName(g.slot)) { eat(g) } } }
        }
    }
}

/** "Já comi": marks a planned meal as eaten and offers to undo it. */
@Composable
private fun rememberEat(date: LocalDate): (MealGroup) -> Unit {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    val failed = s(R.string.error_rejected_title)
    val names = MealSlot.entries.map { mealName(it) }
    var busy by remember { mutableStateOf(false) }
    return { g ->
        if (!busy) {
            busy = true
            env.scope.launch {
                // A meal of another day was eaten then, not now.
                val at = g.at.takeIf { date.isBefore(env.today) }
                if (g.items.map { it.id }.distinct().all { env.repos.diary.markEaten(date, it, at).isSuccess }) {
                    saved(res.getString(R.string.meal_saved, names[g.slot.ordinal], g.carbs.roundToInt())) { unmark(env, date, g) }
                } else { env.changed(); toaster.show(failed) }
                busy = false
            }
        }
    }
}

/** Undo of "Já comi": the API only marks as eaten, so the meal goes back in as a plan. */
private suspend fun unmark(env: AppEnv, date: LocalDate, g: MealGroup): Result<Unit> = runCatching {
    val ids = g.items.map { it.id }.toSet()
    env.repos.diary.day(date).getOrThrow().items.filter { it.id in ids }.forEach { env.repos.diary.deleteFood(date, it).getOrThrow() }
    g.items.forEach { env.repos.diary.addFood(date, g.slot, foodFor(env, it), it.quantity, false, java.util.UUID.randomUUID().toString(), g.at).getOrThrow() }
}

/** The food behind something already in the diary, to add it again. */
private suspend fun foodFor(env: AppEnv, i: DiaryItem): Food =
    (if (env.isDemo) env.repos.diary.foods(i.foodName).getOrNull()?.firstOrNull { it.name == i.foodName } else null)
        ?: Food(i.itemId ?: "own-${i.id}", i.foodName, i.unit, if (i.quantity > 0) i.carbs / i.quantity else i.carbs, i.servingId)

@Composable
private fun Hour(at: Instant) = Display(timeOf(at), 15, weight = FontWeight.Bold)

@Composable
private fun EntryRow(e: Entry) {
    val env = LocalEnv.current
    val large = LocalDensity.current.fontScale > LARGE_TEXT
    Timed(
        e.at,
        Modifier.clickable(onClickLabel = s(R.string.diary_edit), role = Role.Button) { env.go(e.route) }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp).wrapContentHeight(),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!large) Icon(e.icon, null, Modifier.size(24.dp), tint = VoltikTheme.colors.interactive)
            Column(Modifier.weight(1f).alignByBaseline()) {
                Body(e.title, bold = true)
                if (e.sub.isNotEmpty()) Muted(e.sub)
            }
            Display(e.value, 16, Modifier.alignByBaseline())
        }
    }
}

/** "45 min", "4 h 30". */
fun minutesText(m: Int): String = if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${"%02d".format(m % 60)}"

/** Picks a day from [first] (any, when null) up to [last]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPicker(current: LocalDate, last: LocalDate, onDismiss: () -> Unit, first: LocalDate? = null, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().let { !it.isAfter(last) && (first == null || !it.isBefore(first)) }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; onDismiss() }) { Text(s(R.string.action_ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(s(R.string.action_cancel)) } },
    ) { DatePicker(state) }
}

/** Corrects something already in the diary. */
@Composable
fun EditScreen(date: LocalDate, kind: String, id: String) {
    val env = LocalEnv.current
    // Loaded once: a refresh must not throw away what the person is changing.
    val load = rememberLoad(date, id) { env.repos.diary.day(date) }
    when (kind) {
        "finger" -> EditFinger(date, id.toLong())
        else -> Loaded(load, Modifier.fillMaxSize()) { day ->
            when (kind) {
                "insulin" -> day.insulin.firstOrNull { it.id == id }?.let { InsulinScreen(date, it) }
                "activity" -> day.activities.firstOrNull { it.id == id }?.let { ActivityScreen(date, it) }
                else -> {
                    val (slot, at, eaten) = id.split('|')
                    day.groups(env.clock.zone).firstOrNull { it.slot.name == slot && it.at.epochSecond == at.toLong() && it.eaten == (eaten == "1") }?.let { EditMeal(date, it) }
                }
            } ?: Page("", { env.back() }) { EmptyState(s(R.string.edit_gone), s(R.string.edit_gone_sub)) }
        }
    }
}

@Composable
private fun EditFinger(date: LocalDate, id: Long) {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    val zone = env.clock.zone
    val load = rememberLoad(id) { env.repos.glucose.manual(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant()) }
    val failed = s(R.string.error_rejected_title)
    val r = load.value?.firstOrNull { it.id == id }
    Page(s(R.string.finger_title), { env.back() }, foot = {
        if (r != null) DeleteButton(s(R.string.finger_delete)) {
            env.scope.launch {
                env.repos.glucose.deleteManual(id).onSuccess {
                    env.back()
                    saved(res.getString(R.string.finger_deleted)) { env.repos.glucose.addManual(r.valueMgDl, r.measuredAt, java.util.UUID.randomUUID().toString()) }
                }.onFailure { toaster.show(failed) }
            }
        }
    }) {
        Loaded(load) {
            if (r != null) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Display(glucoseNumber(r.valueMgDl), 68)
                Muted(glucoseUnit(), size = 17)
                ValueChip(classify(r.valueMgDl, env.thresholds))
                Body("${dayName(date, env.today)}, ${timeOf(r.measuredAt)}")
                Note(VoltikIcons.Info, s(R.string.finger_edit_note), Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun EditMeal(date: LocalDate, g: MealGroup) {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    val zone = env.clock.zone
    val amounts = remember { mutableStateListOf(*g.items.map { it.quantity }.toTypedArray()) }
    // What was taken out waits for "Guardar", like the amounts: one does not undo the other.
    val gone = remember { mutableStateListOf<Int>() }
    val left = g.items.indices.filter { it !in gone }
    var time by remember { mutableStateOf(g.at.atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES)) }
    var saving by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val at = momentOf(date, time, zone)
    val moved = time != g.at.atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES)
    val changed = moved || gone.isNotEmpty() || g.items.indices.any { amounts[it] != g.items[it].quantity }
    val failed = s(R.string.error_rejected_title)
    val future = s(R.string.time_future)
    val name = mealName(g.slot)
    val total = left.sumOf { i -> if (g.items[i].quantity > 0) g.items[i].carbs / g.items[i].quantity * amounts[i] else g.items[i].carbs }
    val after = if (g.eaten) rememberLoad(g.at) { env.repos.glucose.range(g.at.minusSeconds(900), minOf(g.at.plusSeconds(3 * 3600), env.clock.instant())) }.value.orEmpty() else emptyList()
    suspend fun remove(items: List<DiaryItem>, text: String) {
        val ok = items.distinctBy { it.id to it.itemId }.all { env.repos.diary.deleteFood(date, it).isSuccess }
        if (!ok) { env.changed(); toaster.show(failed); return }
        env.back()
        saved(text) { runCatching { items.forEach { env.repos.diary.addFood(date, g.slot, foodFor(env, it), it.quantity, it.eaten, java.util.UUID.randomUUID().toString(), g.at).getOrThrow() } } }
    }
    // Another food goes into this same meal, at its hour, and not into a new one.
    if (adding) { MealScreen(date, g.slot, join = g.at to g.eaten) { adding = false }; return }
    val (repeating, repeat) = rememberRepeat(env.today, g.slot, g.items)
    val first = s(R.string.save_first)
    val leave = rememberLeave(changed, saving) { env.back() }
    Page(name, leave, foot = {
        VButton(s(R.string.save_changes), {
            if (g.eaten && at.isAfter(env.clock.instant())) { toaster.show(future); return@VButton }
            saving = true
            env.scope.launch {
                val done = left.filter { moved || amounts[it] != g.items[it].quantity }.map { env.repos.diary.updateFood(date, g.items[it], amounts[it], if (moved) at else null) } +
                    gone.map { env.repos.diary.deleteFood(date, g.items[it]) }
                saving = false
                if (done.any { it.isFailure }) { env.changed(); toaster.show(failed); return@launch }
                env.back()
                saved(res.getString(R.string.changes_saved)) {
                    runCatching {
                        left.forEach { i -> g.items[i].let { env.repos.diary.updateFood(date, it, it.quantity, g.at).getOrThrow() } }
                        gone.forEach { i -> g.items[i].let { env.repos.diary.addFood(date, g.slot, foodFor(env, it), it.quantity, it.eaten, java.util.UUID.randomUUID().toString(), g.at).getOrThrow() } }
                    }
                }
            }
        }, enabled = changed, loading = saving, full = true)
        DeleteButton(s(R.string.meal_delete)) { env.scope.launch { remove(g.items, res.getString(R.string.meal_deleted, name)) } }
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            left.forEach { i ->
                val item = g.items[i]
                VCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Body(item.foodName, bold = true)
                            Muted(s(R.string.carbs_of, num(if (item.quantity > 0) item.carbs / item.quantity * amounts[i] else item.carbs)))
                        }
                        if (left.size > 1) IconCircle(VoltikIcons.Trash, s(R.string.remove_item, item.foodName), { gone += i })
                    }
                    Gap(8.dp)
                    BigStepper(num(amounts[i]), unitText(amounts[i], item.unit), { amounts[i] = less(amounts[i], item.unit) }, { amounts[i] = more(amounts[i], item.unit) })
                }
            }
            VList {
                row { Li(s(R.string.meal_total), value = "${num(total)} g") }
                row { Li(s(R.string.meal_add_more), lead = { LeadIcon(VoltikIcons.Plus) }, onClick = { if (changed) toaster.show(first) else adding = true }) }
                if (g.eaten && date.isBefore(env.today)) row { Li(s(R.string.meal_repeat_today), lead = { LeadIcon(VoltikIcons.Refresh) }, onClick = { if (!repeating) { repeat(); env.back() } }, chevron = false) }
            }
            TimeRow(dayName(date, env.today), time) { time = it }
            if (after.size > 2) VCard(padding = 16.dp) {
                Body(s(R.string.meal_after), Modifier.padding(bottom = 8.dp), bold = true)
                val from = after.first().measuredAt
                val span = Duration.between(from, after.last().measuredAt).seconds.coerceAtLeast(1).toFloat()
                TimeChart(
                    after.map { ChartPoint(Duration.between(from, it.measuredAt).seconds / span, it.valueMgDl) }, s(R.string.meal_after), height = 120.dp,
                    marks = listOf(ChartMark((Duration.between(from, g.at).seconds / span).coerceIn(0f, 1f), VoltikIcons.Cup)),
                    xLabels = listOf(timeOf(from), timeOf(after.last().measuredAt)), low = env.thresholds.targetMin, high = env.thresholds.targetMax,
                )
            }
        }
    }
}
