package com.voltikhealth.app.ui.patient

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.SavedFood
import com.voltikhealth.app.domain.toSaved
import com.voltikhealth.app.ui.common.dayName
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.Keypad
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.SearchBox
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.TimeRow
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun mealName(slot: MealSlot): String = when (slot) {
    MealSlot.Breakfast -> s(R.string.meal_breakfast)
    MealSlot.Lunch -> s(R.string.meal_lunch)
    MealSlot.Snack -> s(R.string.meal_snack)
    MealSlot.Dinner -> s(R.string.meal_dinner)
    MealSlot.Other -> s(R.string.meal_other)
}

fun mealIcon(slot: MealSlot): ImageVector = when (slot) {
    MealSlot.Breakfast -> VoltikIcons.Sunrise
    MealSlot.Lunch -> VoltikIcons.Sun
    MealSlot.Snack -> VoltikIcons.Cup
    MealSlot.Dinner -> VoltikIcons.Moon
    MealSlot.Other -> VoltikIcons.Apple
}

/** A meal logged only by its carbohydrates counts in grams, not in portions. */
private const val GRAMS = "g"

/** One step up or down: half a portion, or 5 g. It never changes the amount the other way, also when it is already beyond the end. */
fun more(q: Double, unit: String): Double = if (unit == GRAMS) maxOf(q, (q + 5).coerceAtMost(500.0)) else maxOf(q, (q + 0.5).coerceAtMost(10.0))
fun less(q: Double, unit: String): Double = if (unit == GRAMS) minOf(q, (q - 5).coerceAtLeast(1.0)) else minOf(q, (q - 0.5).coerceAtLeast(0.5))

/** "taça" → "taças", "pão" stays with the API's own wording when it has spaces. */
fun unitText(q: Double, unit: String): String = if (unit != GRAMS && q > 1 && !unit.endsWith("s") && !unit.contains(' ')) unit + "s" else unit

/** "1 unidade", "1,5 pratos". */
@Composable
fun quantityText(q: Double, unit: String): String = "${num(q)} ${unitText(q, unit)}"

private enum class Step { Pick, Amount, Create, Ingredient, Carbs }

/** One food of the meal being put together. */
private class Portion(val food: Food, quantity: Double = 1.0) { var quantity by mutableDoubleStateOf(quantity) }

/**
 * A meal in one flow: pick the food, say how much, add more if needed, and save it as
 * eaten or planned. Carbohydrates are added up along the way and always "about".
 *
 * With [start] (the "+" of a meal in the diary) the meal is already decided, and so is its
 * usual hour when it is not now. With [join] (hour, eaten) the food goes into a meal that
 * is already in the diary; [onClose] leaves without saving.
 */
@Composable
fun MealScreen(date: LocalDate, start: MealSlot?, join: Pair<Instant, Boolean>? = null, onClose: (() -> Unit)? = null) {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    var step by remember { mutableStateOf(Step.Pick) }
    val plate = remember { mutableStateListOf<Portion>() }
    val ingredients = remember { mutableStateListOf<Portion>() }
    val zone = env.clock.zone
    val clock = remember { LocalTime.now(env.clock).truncatedTo(ChronoUnit.MINUTES) }
    var slot by rememberSaveable { mutableStateOf(start ?: slotAt(clock)) }
    var picked by remember { mutableStateOf(join?.first?.atZone(zone)?.toLocalTime()) }
    // Now, unless it is another day or the "+" of a meal that is not at this time of day.
    val isNow = date == env.today && (start == null || start == MealSlot.Other || start == slotAt(clock))
    // Another meal than the one of this hour was eaten before: its usual hour, unless that is still to come.
    val earlier = start == null && slot != MealSlot.Other && slot != slotAt(clock) && usualTime(slot).isBefore(clock)
    val time = picked ?: if (isNow && !earlier) clock else usualTime(slot)
    var saving by remember { mutableStateOf(false) }
    val key = remember { java.util.UUID.randomUUID().toString() }
    val later = momentOf(date, time, zone).isAfter(env.clock.instant())
    val future = s(R.string.time_future)
    val failed = s(R.string.error_rejected_title)
    val meal = mealName(slot)
    fun back() {
        when (step) {
            Step.Pick -> if (plate.isEmpty()) (onClose ?: env::back)() else step = Step.Amount
            Step.Amount -> { plate.removeLastOrNull(); step = if (plate.isEmpty()) Step.Pick else Step.Amount }
            Step.Ingredient -> step = Step.Create
            Step.Create, Step.Carbs -> step = Step.Pick
        }
    }
    fun save(eaten: Boolean, at: Instant = join?.first ?: momentOf(date, time, zone)) {
        if (eaten && at.isAfter(env.clock.instant())) { toaster.show(future); return }
        saving = true
        env.scope.launch {
            val ids = mutableListOf<String>()
            var problem: Throwable? = null
            plate.forEachIndexed { i, p ->
                if (problem == null) env.repos.diary.addFood(date, slot, p.food, p.quantity, eaten, "$key-$i", at).onSuccess { ids += it }.onFailure { problem = it }
            }
            saving = false
            if (ids.isEmpty()) { toaster.show(failed); return@launch }
            env.requests.diaryDay = date
            env.back()
            if (env.nav.currentDestination?.hasRoute(DiaryRoute::class) != true) env.tab(DiaryRoute)
            val total = plate.take(ids.size).sumOf { it.food.carbsPerUnit * it.quantity }.roundToInt()
            val text = if (problem != null) res.getString(R.string.meal_saved_part)
            else if (eaten) res.getString(R.string.meal_saved, meal, total) else res.getString(R.string.meal_planned, meal, total)
            saved(text) {
                env.repos.diary.day(date).mapCatching { d -> d.items.filter { it.id in ids }.distinctBy { it.id to it.itemId }.forEach { env.repos.diary.deleteFood(date, it).getOrThrow() } }
            }
        }
    }
    BackHandler(step != Step.Pick || plate.isNotEmpty() || onClose != null) { back() }
    AnimatedContent(step, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "meal") { st ->
        when (st) {
            Step.Pick, Step.Ingredient -> PickFood(
                title = if (st == Step.Ingredient) s(R.string.dish_add) else if (date == env.today) meal else "$meal, ${dayName(date, env.today).lowercase()}",
                close = st == Step.Pick && plate.isEmpty(),
                onBack = ::back,
                onPick = { f -> if (st == Step.Ingredient) { ingredients += Portion(f); step = Step.Create } else { plate += Portion(f); step = Step.Amount } },
                onCreate = if (st == Step.Pick) ({ ingredients.clear(); step = Step.Create }) else null,
                onCarbs = if (st == Step.Pick) ({ step = Step.Carbs }) else null,
                top = if (st == Step.Pick && start == null) ({ PickChips(MealSlot.entries.map { mealName(it) }, slot.ordinal, Modifier.padding(bottom = 12.dp)) { slot = MealSlot.entries[it] } }) else null,
            )
            Step.Amount -> {
                val current = plate.lastOrNull() ?: return@AnimatedContent
                val total = plate.sumOf { it.food.carbsPerUnit * it.quantity }
                Page(
                    meal, ::back,
                    foot = {
                        val plan = s(R.string.meal_plan_day)
                        val keep = s(R.string.meal_save)
                        if (join != null) VButton(if (join.second) keep else plan, { save(join.second) }, loading = saving, full = true)
                        else if (later) {
                            // The hour has not come: it is a plan. Eaten early, it was now.
                            VButton(plan, { save(false) }, loading = saving, full = true)
                            if (date == env.today) VButton(s(R.string.addmeal_ate), { save(true, env.clock.instant()) }, variant = BtnVariant.Soft, enabled = !saving, full = true, icon = VoltikIcons.Check)
                        } else {
                            VButton(keep, { save(true) }, loading = saving, full = true)
                            if (date == env.today) VButton(s(R.string.meal_plan), { save(false) }, variant = BtnVariant.Soft, enabled = !saving, full = true)
                        }
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (plate.size > 1) VList {
                            plate.dropLast(1).forEach { p ->
                                row {
                                    Li(p.food.name, "${quantityText(p.quantity, p.food.unit)}, ${num(p.food.carbsPerUnit * p.quantity)} g", onClick = { plate.remove(p); plate.add(p) }, chevron = false) {
                                        IconCircle(VoltikIcons.Trash, s(R.string.remove_item, p.food.name), { plate.remove(p) })
                                    }
                                }
                            }
                        }
                        VCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Display(current.food.name, 20, Modifier.weight(1f))
                                if (current.food.id != CARBS_ID) FavouriteButton(current.food)
                            }
                            if (current.food.id != CARBS_ID) {
                                Gap(10.dp)
                                BigStepper(num(current.quantity), unitText(current.quantity, current.food.unit), { current.quantity = less(current.quantity, current.food.unit) }, { current.quantity = more(current.quantity, current.food.unit) })
                                val sizes = listOf(0.5 to "½", 1.0 to "1", 1.5 to "1½", 2.0 to "2")
                                PickChips(sizes.map { it.second }, sizes.indexOfFirst { it.first == current.quantity }.takeIf { it >= 0 }, Modifier.padding(top = 14.dp)) { current.quantity = sizes[it].first }
                            }
                        }
                        VList { row { Li(s(R.string.meal_add_more), lead = { LeadIcon(VoltikIcons.Plus) }, onClick = { step = Step.Pick }) } }
                        VCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Body(s(R.string.meal_total), bold = true)
                                    Muted(s(R.string.meal_estimate))
                                }
                                Display("${num(total)} g", 28)
                            }
                        }
                        if (join == null) TimeRow(dayName(date, env.today), time) { picked = it }
                        if (start == null) PickChips(MealSlot.entries.map { mealName(it) }, slot.ordinal) { slot = MealSlot.entries[it] }
                    }
                }
            }
            Step.Create -> CreateDish(ingredients, ::back, onIngredient = { step = Step.Ingredient }) { dish ->
                env.updatePrefs { it.copy(myFoods = listOf(dish.toSaved()) + it.myFoods) }
                plate += Portion(dish); step = Step.Amount
            }
            Step.Carbs -> OnlyCarbs(::back) { f -> plate += Portion(f); step = Step.Amount }
        }
    }
}

private const val CARBS_ID = "own-carbs"

@Composable
private fun FavouriteButton(food: Food) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val on = env.prefs.favourites.any { it.id == food.id }
    val label = if (on) s(R.string.fav_remove) else s(R.string.fav_add)
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(if (on) c.high.bg else Color.Transparent)
            .clickable(role = Role.Button) { env.updatePrefs { p -> p.copy(favourites = if (on) p.favourites.filter { it.id != food.id } else listOf(food.toSaved()) + p.favourites) } }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(VoltikIcons.Star, null, Modifier.size(26.dp), tint = if (on) c.high.dot else c.textMuted) }
}

/** The food list: what the person eats most often first; searching looks everywhere. */
@Composable
private fun PickFood(title: String, close: Boolean, onBack: () -> Unit, onPick: (Food) -> Unit, onCreate: (() -> Unit)?, onCarbs: (() -> Unit)?, top: (@Composable () -> Unit)? = null) {
    val env = LocalEnv.current
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val q = query.trim()
    val found = rememberLoad(q) { delay(if (q.isEmpty()) 0 else 250); env.repos.diary.foods(q) }
    val recent = rememberLoad(Unit) { env.repos.diary.recentFoods() }
    val catalogue = if (env.isDemo) rememberLoad(Unit) { env.repos.diary.foods("") }.value.orEmpty().associateBy { it.id } else emptyMap()
    // The example dishes follow the language of the app; the person's own keep their words.
    fun List<SavedFood>.shown() = map { f -> catalogue[f.id] ?: f.toFood() }
    val mine = env.prefs.myFoods.shown()
    Page(title, onBack, close = close) {
        top?.invoke()
        SearchBox(query, { query = it }, s(R.string.addmeal_search), Modifier.padding(bottom = 12.dp))
        if (q.isEmpty() && onCreate != null && onCarbs != null) Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton(s(R.string.dish_create), onCreate, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Plus)
            VButton(s(R.string.carbs_only), onCarbs, Modifier.weight(1f), variant = BtnVariant.Soft, small = true)
        }
        if (q.isNotEmpty()) {
            Loaded(found) { list ->
                val own = mine.filter { it.name.contains(q, ignoreCase = true) }
                FoodList(own + list, if (!env.isDemo && q.length < 2) s(R.string.addmeal_type_more) else s(R.string.addmeal_none), onPick)
                if (own.isEmpty() && list.isEmpty() && q.length >= 2 && onCreate != null) VButton(s(R.string.dish_create), onCreate, Modifier.padding(top = 12.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
            }
        } else {
            Seg(listOf(s(R.string.foods_recent), s(R.string.foods_fav), s(R.string.foods_mine)), tab, { tab = it }, Modifier.padding(bottom = 12.dp))
            when (tab) {
                0 -> Loaded(recent) { list ->
                    FoodList(list, s(R.string.foods_recent_none), onPick)
                    val more = catalogue.values.filter { f -> list.none { it.name == f.name } }
                    if (more.isNotEmpty()) { Sect(s(R.string.foods_more)); FoodList(more, "", onPick) }
                }
                1 -> FoodList(env.prefs.favourites.shown(), s(R.string.foods_fav_none), onPick)
                else -> FoodList(mine, s(R.string.foods_mine_none), onPick)
            }
        }
    }
}

@Composable
private fun FoodList(foods: List<Food>, empty: String, onPick: (Food) -> Unit) {
    VList(empty = { ListEmpty(empty) }) {
        foods.distinctBy { it.id + it.name }.forEach { f ->
            row {
                Li(f.name, "1 ${f.unit}, " + s(R.string.carbs_of, num(f.carbsPerUnit)), onClick = { onPick(f) }, chevron = false) {
                    Icon(VoltikIcons.Plus, null, Modifier.size(22.dp), tint = VoltikTheme.colors.interactive)
                }
            }
        }
    }
}

/** A dish made at home: its name, what one portion is, and the carbohydrates, typed or added up from ingredients. */
@Composable
private fun CreateDish(ingredients: MutableList<Portion>, onBack: () -> Unit, onIngredient: () -> Unit, onSave: (Food) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val plateWord = s(R.string.dish_plate)
    var portion by rememberSaveable { mutableStateOf(plateWord) }
    var typed by rememberSaveable { mutableStateOf("") }
    val sum = ingredients.sumOf { it.food.carbsPerUnit * it.quantity }
    val carbs = if (ingredients.isNotEmpty()) sum else typed.replace(',', '.').toDoubleOrNull()
    val ok = name.isNotBlank() && portion.isNotBlank() && carbs != null && carbs in 0.0..400.0
    Page(
        s(R.string.dish_create), onBack,
        foot = { VButton(s(R.string.dish_save), { onSave(Food("my-${java.util.UUID.randomUUID()}", name.trim(), portion.trim(), carbs ?: 0.0)) }, enabled = ok, full = true) },
    ) {
        Field(s(R.string.dish_name), name, { name = it.take(60) }, placeholder = s(R.string.dish_name_hint))
        Field(s(R.string.dish_portion), portion, { portion = it.take(24) }, placeholder = plateWord)
        if (ingredients.isEmpty()) {
            Field(s(R.string.dish_carbs), typed, { v -> typed = v.filter { it.isDigit() || it == ',' || it == '.' }.take(5) }, placeholder = "55", keyboard = KeyboardType.Decimal)
            Note(VoltikIcons.Info, s(R.string.dish_note), Modifier.padding(bottom = 14.dp))
        } else {
            Body(s(R.string.dish_in_portion), Modifier.padding(bottom = 8.dp), bold = true)
            ingredients.forEach { p ->
                VCard(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Body(p.food.name, Modifier.weight(1f), bold = true)
                        IconCircle(VoltikIcons.Trash, s(R.string.remove_item, p.food.name), { ingredients.remove(p) })
                    }
                    BigStepper(num(p.quantity), unitText(p.quantity, p.food.unit), { p.quantity = less(p.quantity, p.food.unit) }, { p.quantity = more(p.quantity, p.food.unit) })
                }
            }
            VCard(Modifier.padding(bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Body(s(R.string.dish_total), Modifier.weight(1f), bold = true)
                    Display("${num(sum)} g", 24)
                }
            }
        }
        VButton(s(R.string.dish_add_ingredients), onIngredient, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
    }
}

/** For who already counts: only the grams. */
@Composable
private fun OnlyCarbs(onBack: () -> Unit, onNext: (Food) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val grams = text.toIntOrNull()
    val label = s(R.string.carbs_name)
    val unit = s(R.string.carbs_unit)
    Page(
        s(R.string.carbs_only), onBack,
        foot = { VButton(if (grams != null && grams > 0) s(R.string.carbs_next, grams) else s(R.string.carbs_type), { onNext(Food(CARBS_ID, label, unit, (grams ?: 0).toDouble())) }, enabled = grams != null && grams > 0, full = true) },
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Display(text.ifEmpty { "–" }, 64)
            Muted(s(R.string.carbs_grams), size = 17)
        }
        Keypad({ d -> if (text.length < 3 && !(text.isEmpty() && d == 0)) text += d }, { text = text.dropLast(1) })
    }
}
