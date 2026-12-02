package com.voltikhealth.app.ui.patient

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Estimate
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.PlusButton
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.SearchBox
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.Slots
import com.voltikhealth.app.ui.kit.Stepper
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.kit.weekdayShort
import com.voltikhealth.app.ui.root.AddMealRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Composable
fun mealName(slot: MealSlot): String = stringResource(
    when (slot) {
        MealSlot.Breakfast -> R.string.meal_breakfast
        MealSlot.Lunch -> R.string.meal_lunch
        MealSlot.Snack -> R.string.meal_snack
        MealSlot.Dinner -> R.string.meal_dinner
        MealSlot.Other -> R.string.meal_other
    },
)

fun mealIcon(slot: MealSlot): ImageVector = when (slot) {
    MealSlot.Breakfast -> VoltikIcons.Sunrise
    MealSlot.Lunch -> VoltikIcons.Sun
    MealSlot.Snack -> VoltikIcons.Cup
    MealSlot.Dinner -> VoltikIcons.Moon
    MealSlot.Other -> VoltikIcons.Apple
}

/** "1 unidade", "1,5 pratos". */
@Composable
fun quantityText(q: Double, unit: String): String = "${num(q)} ${if (q > 1 && !unit.endsWith("s") && !unit.contains(' ')) unit + "s" else unit}"

/** The moment of a dose or an activity logged for [date]: now today, the same time on another day. */
private fun momentOn(date: LocalDate, now: Instant, zone: java.time.ZoneId): Instant =
    if (date == now.atZone(zone).toLocalDate()) now else date.atTime(LocalTime.from(now.atZone(zone))).atZone(zone).toInstant()

/** "Diário": meals planned and eaten, insulin and activity, day by day. */
@Composable
fun DiaryScreen() {
    val env = LocalEnv.current
    var offset by rememberSaveable { mutableLongStateOf(0L) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val date = env.today.plusDays(offset)
    val load = rememberLoad(date) { env.repos.diary.day(date) }

    Column(Modifier.fillMaxSize()) {
        PatientTopBar(stringResource(R.string.tab_diary))
        OfflineStripIfNeeded()
        ScrollBody {
            DayStrip((-3L..4L).toList(), offset, env.today) { offset = it }
            if (offset > 0) Note(VoltikIcons.Cal, stringResource(R.string.diary_planning, shortDate(date)), Modifier.padding(bottom = 14.dp))
            Loaded(load) { day ->
                Summary(day)
                MealSlot.entries.forEach { slot -> MealCard(day, slot, onAdd = { env.go(AddMealRoute(date.toEpochDay(), slot.name)) }, onEaten = { load.reload() }) }
                SectionCard(
                    VoltikIcons.Syringe, stringResource(R.string.diary_insulin),
                    day.insulin.map { "${timeOf(it.at)} · ${num(it.units)} U" }.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: stringResource(R.string.diary_nothing),
                    stringResource(R.string.diary_add_insulin),
                ) { sheet = "insulin" }
                SectionCard(
                    VoltikIcons.Run, stringResource(R.string.diary_activity),
                    day.activities.map { "${it.name} · ${intensityName(it.intensity)}" }.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: stringResource(R.string.diary_nothing),
                    stringResource(R.string.diary_add_activity),
                ) { sheet = "activity" }
                Note(VoltikIcons.Watch, stringResource(R.string.diary_watch_note))
            }
        }
    }
    when (sheet) {
        "insulin" -> InsulinSheet(date, onDone = { sheet = null; load.reload() }, onDismiss = { sheet = null })
        "activity" -> ActivitySheet(date, onDone = { sheet = null; load.reload() }, onDismiss = { sheet = null })
    }
}

@Composable
fun intensityName(i: Intensity): String = stringResource(
    when (i) { Intensity.Light -> R.string.intensity_light; Intensity.Moderate -> R.string.intensity_moderate; Intensity.Vigorous -> R.string.intensity_vigorous },
)

/** .days: the strip of days, future days marked with a dot. */
@Composable
fun DayStrip(offsets: List<Long>, selected: Long, today: LocalDate, labelOf: (@Composable (LocalDate, Long) -> String)? = null, onSelect: (Long) -> Unit) {
    val c = VoltikTheme.colors
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        offsets.forEach { o ->
            val d = today.plusDays(o)
            val on = o == selected
            val label = labelOf?.invoke(d, o) ?: if (o == 0L) stringResource(R.string.today_lower) else weekdayShort(d)
            val a11y = if (o == 0L) stringResource(R.string.today) else shortDate(d)
            Column(
                Modifier.size(width = 58.dp, height = 72.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) c.actionPrimaryBg else c.surface)
                    .border(1.dp, if (on) c.actionPrimaryBg else c.border, RoundedCornerShape(16.dp))
                    .selectable(on, role = Role.Tab) { onSelect(o) }
                    .semantics { contentDescription = a11y },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row {
                    Text(label, style = VoltikTheme.type.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) (if (c.isDark) c.actionPrimaryFg else androidx.compose.ui.graphics.Color(0xFFBFD3E6)) else c.textMuted))
                    if (o > 0 && labelOf == null) Text(" •", style = VoltikTheme.type.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Aqua))
                }
                Display(d.dayOfMonth.toString(), 20, color = if (on) c.actionPrimaryFg else c.textPrimary)
            }
        }
    }
}

@Composable
private fun Summary(day: DiaryDay) {
    val c = VoltikTheme.colors
    val all = day.items
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = 14.dp),
    ) {
        listOf(
            stringResource(R.string.grams, num(day.carbs)) to stringResource(R.string.diary_sum_carbs),
            "${all.count { it.eaten }}/${all.size}" to stringResource(R.string.diary_sum_meals),
            "${num(day.insulinUnits)} U" to stringResource(R.string.diary_sum_insulin),
            "${day.activeMinutes / 60}h${(day.activeMinutes % 60).toString().padStart(2, '0')}" to stringResource(R.string.diary_sum_activity),
        ).forEach { (n, l) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
                Display(n, 20, align = TextAlign.Center)
                Text(l, style = VoltikTheme.type.caption.copy(fontSize = 12.5.sp, color = c.textMuted), textAlign = TextAlign.Center)
            }
        }
    }
}

/** .meal: one section of the day with its items and the "+" to add. */
@Composable
private fun MealCard(day: DiaryDay, slot: MealSlot, onAdd: () -> Unit, onEaten: () -> Unit) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val items = day.meals[slot].orEmpty()
    val carbs = items.sumOf { it.carbs }
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val confirmed = stringResource(R.string.diary_confirmed)
    val name = mealName(slot)
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp))) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(mealIcon(slot))
            Column(Modifier.weight(1f)) {
                Display(name, 19)
                Muted(if (items.isEmpty()) stringResource(R.string.diary_nothing) else stringResource(R.string.diary_about_carbs, num(carbs)), size = 15)
            }
            PlusButton(stringResource(R.string.diary_add_to, name)) { onAdd() }
        }
        items.forEach { it ->
            HorizontalDivider(thickness = 1.dp, color = c.border)
            ItemRow(it) {
                scope.launch {
                    env.repos.diary.markEaten(day.date, it.id).onSuccess { toaster.show(confirmed); onEaten() }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(it: DiaryItem, onAte: () -> Unit) {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().background(if (it.eaten) androidx.compose.ui.graphics.Color.Transparent else c.plannedRow).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Body(it.foodName, size = 17, bold = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Muted(quantityText(it.quantity, it.unit), size = 14)
                if (!it.eaten) { Muted("·", size = 14); Tag(stringResource(R.string.planned)) }
            }
        }
        if (it.eaten) Display(stringResource(R.string.grams, num(it.carbs)), 16)
        else Box(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).border(1.5.dp, Brand.Aqua, RoundedCornerShape(12.dp))
                .background(c.surface).clickable(role = Role.Button, onClick = onAte).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.diary_ate_this), style = VoltikTheme.type.label.copy(fontSize = 14.sp, color = c.interactive)) }
    }
}

@Composable
private fun SectionCard(icon: ImageVector, title: String, sub: String, addLabel: String, onAdd: () -> Unit) {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp))
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(icon)
        Column(Modifier.weight(1f)) {
            Display(title, 19)
            Muted(sub, size = 15)
        }
        PlusButton(addLabel, onAdd)
    }
}

@Composable
private fun InsulinSheet(date: LocalDate, onDone: () -> Unit, onDismiss: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(InsulinKind.Rapid) }
    var units by rememberSaveable { mutableIntStateOf(6) }
    var saving by remember { mutableStateOf(false) }
    val key = remember { UUID.randomUUID().toString() }
    val kinds = listOf(stringResource(R.string.insulin_rapid), stringResource(R.string.insulin_long))
    val saved = stringResource(R.string.insulin_saved, kinds[kind.ordinal].lowercase(), units)
    val failed = stringResource(R.string.error_rejected_title)
    Sheet(onDismiss, stringResource(R.string.insulin_title)) {
        Muted(stringResource(R.string.insulin_hint), Modifier.padding(bottom = 14.dp), size = 16)
        Body(stringResource(R.string.insulin_type), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
        Seg(kinds, kind.ordinal, { kind = InsulinKind.entries[it] }, Modifier.padding(bottom = 14.dp))
        Stepper("$units", stringResource(R.string.units), { units = (units - 1).coerceAtLeast(1) }, { units = (units + 1).coerceAtMost(100) }, Modifier.padding(bottom = 14.dp))
        VButton(stringResource(R.string.action_save), {
            saving = true
            scope.launch {
                env.repos.diary.addInsulin(momentOn(date, env.clock.instant(), env.clock.zone), units.toDouble(), kind, key)
                    .onSuccess { toaster.show(saved); onDone() }
                    .onFailure { toaster.show(failed) }
                saving = false
            }
        }, full = true, loading = saving)
    }
}

@Composable
private fun ActivitySheet(date: LocalDate, onDone: () -> Unit, onDismiss: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val names = listOf(stringResource(R.string.activity_work), stringResource(R.string.activity_walk), stringResource(R.string.activity_gym), stringResource(R.string.activity_garden))
    val durations = listOf("30 min", "1 h", "2 h", "4 h", "6 h", "8 h")
    var name by rememberSaveable { mutableIntStateOf(0) }
    var duration by rememberSaveable { mutableStateOf("1 h") }
    var saving by remember { mutableStateOf(false) }
    val key = remember { UUID.randomUUID().toString() }
    val saved = stringResource(R.string.activity_saved, names[name], duration)
    val failed = stringResource(R.string.error_rejected_title)
    Sheet(onDismiss, stringResource(R.string.activity_title)) {
        Body(stringResource(R.string.activity_label), Modifier.padding(top = 6.dp, bottom = 6.dp), size = 16, bold = true)
        Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, n -> com.voltikhealth.app.ui.kit.ChoiceCard(i == name, { name = i }) { Body(n, size = 17, bold = true) } }
        }
        Body(stringResource(R.string.activity_duration), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
        Slots(durations, duration) { duration = it }
        VButton(stringResource(R.string.action_save), {
            saving = true
            val minutes = if (duration == "30 min") 30 else duration.substringBefore(' ').toInt() * 60
            val end = momentOn(date, env.clock.instant(), env.clock.zone)
            scope.launch {
                env.repos.diary.addActivity(names[name], end.minusSeconds(minutes * 60L), minutes, Intensity.Moderate, key)
                    .onSuccess { toaster.show(saved); onDone() }
                    .onFailure { toaster.show(failed) }
                saving = false
            }
        }, full = true, loading = saving)
    }
}

/** "Adicionar ao almoço": search a dish, then how much and whether it was eaten or is planned. */
@Composable
fun AddMealScreen(date: LocalDate, slot: MealSlot) {
    val env = LocalEnv.current
    var query by rememberSaveable { mutableStateOf("") }
    var food by remember { mutableStateOf<Food?>(null) }
    val future = date.isAfter(env.today)

    BackHandler(food != null) { food = null }
    Column(Modifier.fillMaxSize()) {
        val f = food
        if (f == null) {
            BackHeader(stringResource(R.string.addmeal_title, mealName(slot).lowercase())) { env.back() }
            val load = rememberLoad(query) { env.repos.diary.foods(query) }
            ScrollBody {
                SearchBox(query, { query = it }, stringResource(R.string.addmeal_search), Modifier.padding(bottom = 14.dp))
                Loaded(load) { foods ->
                    VList(empty = { ListEmpty(stringResource(if (!env.isDemo && query.trim().length < 2) R.string.addmeal_type_more else R.string.addmeal_none)) }) {
                        foods.forEach { item ->
                            row {
                                Li(
                                    item.name,
                                    stringResource(R.string.addmeal_per_unit, "1 ${item.unit}", num(item.carbsPerUnit)),
                                    lead = { FoodBadge(item.name) },
                                    onClick = { food = item },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            FoodDetail(date, slot, f, future) { food = null }
        }
    }
}

@Composable
private fun FoodBadge(name: String) {
    val c = VoltikTheme.colors
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(c.background), contentAlignment = Alignment.Center) {
        Display(name.take(1), 18, color = c.interactive)
    }
}

@Composable
private fun FoodDetail(date: LocalDate, slot: MealSlot, food: Food, future: Boolean, onBack: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableDoubleStateOf(1.0) }
    var eaten by rememberSaveable { mutableStateOf(!future && !date.isAfter(env.today)) }
    var saving by remember { mutableStateOf(false) }
    val key = remember { UUID.randomUUID().toString() }
    val meal = mealName(slot).lowercase()
    val done = stringResource(if (eaten) R.string.addmeal_saved_eaten else R.string.addmeal_saved_planned, food.name, meal)
    val failed = stringResource(R.string.error_rejected_title)
    BackHeader(food.name, onBack = onBack)
    ScrollBody {
        Muted("${mealName(slot)} · ${shortDate(date)}", Modifier.padding(bottom = 10.dp), size = 16)
        Body(stringResource(R.string.addmeal_quantity), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
        Stepper(num(q), quantityText(q, food.unit).substringAfter(' '), { q = (q - 0.5).coerceAtLeast(0.5) }, { q = (q + 0.5).coerceAtMost(6.0) })
        Estimate(stringResource(R.string.addmeal_estimate, num(food.carbsPerUnit * q)), stringResource(R.string.addmeal_estimate_sub))
        Note(VoltikIcons.Heart, stringResource(R.string.addmeal_note), Modifier.padding(bottom = 14.dp))
        if (future) {
            Note(VoltikIcons.Cal, stringResource(R.string.addmeal_future), Modifier.padding(bottom = 14.dp))
        } else {
            Seg(listOf(stringResource(R.string.addmeal_ate), stringResource(R.string.addmeal_plan)), if (eaten) 0 else 1, { eaten = it == 0 }, Modifier.padding(bottom = 14.dp))
        }
        VButton(stringResource(R.string.addmeal_save), {
            saving = true
            scope.launch {
                env.repos.diary.addFood(date, slot, food, q, eaten && !future, key)
                    .onSuccess { toaster.show(done); env.back() }
                    .onFailure { toaster.show(failed) }
                saving = false
            }
        }, full = true, loading = saving)
    }
}
