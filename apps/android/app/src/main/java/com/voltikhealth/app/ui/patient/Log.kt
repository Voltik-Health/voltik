package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.ActivityEntry
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.GlucoseUnit
import com.voltikhealth.app.domain.InsulinDose
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.domain.heldPrick
import com.voltikhealth.app.domain.parse
import com.voltikhealth.app.domain.statusOf
import com.voltikhealth.app.domain.text
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.ui.common.dayName
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Call112
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.Keypad
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.TimeRow
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.rememberIdempotencyKey
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.root.ActivityRoute
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.HomeRoute
import com.voltikhealth.app.ui.root.InsulinRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.MealRoute
import com.voltikhealth.app.ui.root.PastFingerstickRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [time] on [date], in the phone's time zone. */
internal fun momentOf(date: LocalDate, time: LocalTime, zone: java.time.ZoneId): Instant = date.atTime(time).atZone(zone).toInstant()

/** Which meal it probably is at [t]. The person can change it. */
internal fun slotAt(t: LocalTime): MealSlot = when (t.hour * 60 + t.minute) {
    in 300..659 -> MealSlot.Breakfast
    in 660..914 -> MealSlot.Lunch
    in 915..1109 -> MealSlot.Snack
    in 1110..1379 -> MealSlot.Dinner
    else -> MealSlot.Other
}

/** Back from a record to the diary, on the day it belongs to. */
private fun AppEnv.toDiary(date: LocalDate) {
    requests.diaryDay = date
    back()
    if (nav.currentDestination?.hasRoute(DiaryRoute::class) != true) tab(DiaryRoute)
}

/** Text of a time that has not come yet: nothing eaten, taken or measured can be in the future. */
@Composable
private fun futureText() = s(R.string.time_future)

/** "Picada no dedo": big keys, the time already filled in and the value explained while it is typed. */
@Composable
fun FingerstickScreen(date: LocalDate) {
    val env = LocalEnv.current
    val res = LocalResources.current
    val context = LocalContext.current
    val c = VoltikTheme.colors
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    var text by rememberSaveable { mutableStateOf("") }
    var time by remember { mutableStateOf(LocalTime.now(env.clock).truncatedTo(ChronoUnit.MINUTES)) }
    var touched by rememberSaveable { mutableStateOf(false) }
    var moment by rememberSaveable { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    val today = date == env.today
    val at = momentOf(date, time, env.clock.zone)
    val key = rememberIdempotencyKey(text, time)
    val unit = env.prefs.units.glucose
    val mmol = unit == com.voltikhealth.app.domain.GlucoseUnit.MmolL
    val value = unit.parse(text)
    // Nothing more fits: three digits, or one after the comma.
    val whole = if (mmol) text.indexOfAny(charArrayOf(',', '.')).let { it >= 0 && it < text.length - 1 } else text.length == 3
    val valid = value != null && value in Clinical.MIN_VALUE..Clinical.MAX_VALUE
    val status = value?.takeIf { valid }?.let { classify(it, env.thresholds) }
    // "32" may be on its way to "320": the word waits until the number cannot grow, or typing stops.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(text) { settled = if (mmol) whole else (value ?: 0) * 10 > Clinical.MAX_VALUE; if (!settled) { kotlinx.coroutines.delay(900); settled = true } }
    val future = futureText()
    val failed = s(R.string.error_rejected_title)
    Page(
        s(R.string.finger_title), { env.back() }, close = true,
        foot = {
            VButton(
                if (valid && !today && !touched) s(R.string.finger_when) else if (valid) s(R.string.finger_save, unit.text(value)) else s(R.string.finger_type),
                {
                    val v = value ?: return@VButton
                    val stamp = if (today && !touched) env.clock.instant() else at
                    if (stamp.isAfter(env.clock.instant())) { toaster.show(future); return@VButton }
                    saving = true
                    env.scope.launch {
                        env.repos.glucose.addManual(v, stamp, key).onSuccess {
                            env.updatePrefs { p ->
                                p.copy(
                                    recheckAt = if (today) null else p.recheckAt,
                                    readingContext = if (moment == null) p.readingContext
                                    else (p.readingContext + (stamp.epochSecond.toString() to moment.toString())).entries.toList().takeLast(300).associate { it.key to it.value },
                                )
                            }
                            if (today) Notifications.cancelRecheck(context)
                            // Low or very high now: the home screen says what to do.
                            if (today && Duration.between(stamp, env.clock.instant()).toMinutes() < Clinical.STALE_MINUTES && classify(v, env.thresholds).let { it != GlucoseStatus.InRange && it != GlucoseStatus.High }) { env.back(); env.tab(HomeRoute) }
                            else env.toDiary(date)
                            saved(res.getString(R.string.finger_saved, unit.text(v))) {
                                env.repos.glucose.manual(stamp.minusSeconds(60), stamp.plusSeconds(60)).mapCatching { list ->
                                    env.repos.glucose.deleteManual(list.last { it.valueMgDl == v }.id).getOrThrow()
                                }
                            }
                        }.onFailure { toaster.show(failed) }
                        saving = false
                    }
                },
                enabled = valid && (today || touched), loading = saving, full = true,
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Display(text.ifEmpty { "–" }, 68, color = if (text.isEmpty()) c.textMuted else c.textPrimary)
            Muted(unit.label, size = 17)
            Box(Modifier.heightIn(min = 46.dp).padding(top = 6.dp), contentAlignment = Alignment.Center) {
                when {
                    whole && !valid || (value ?: 0) > Clinical.MAX_VALUE -> Chip(s(R.string.finger_check), ChipKind.Warn, icon = VoltikIcons.Warn)
                    (!mmol && text.length < 2) || status == null || !settled -> Unit
                    else -> ValueChip(status)
                }
            }
        }
        TimeRow(dayName(date, env.today), time, Modifier.padding(bottom = 12.dp)) { time = it; touched = true }
        PickChips(contextNames(), moment, Modifier.padding(bottom = 14.dp)) { moment = if (moment == it) null else it }
        Keypad(
            { d -> if (!whole && !(text.isEmpty() && d == 0) && !(mmol && text.length == 2 && text.all(Char::isDigit))) text += d }, { text = text.dropLast(1) },
            onDecimal = if (mmol) ({ if (text.isNotEmpty() && text.all(Char::isDigit)) text += if (com.voltikhealth.app.domain.AppLanguage.english) '.' else ',' }) else null,
        )
        // Under the keys, so that they never move while someone is typing.
        if (today && settled && (status == GlucoseStatus.Low || status == GlucoseStatus.CriticalLow)) {
            VList(Modifier.padding(top = 14.dp)) {
                row { Li(s(R.string.finger_low), lead = { LeadIcon(VoltikIcons.Doc) }, onClick = { env.go(PlanRoute()) }) }
            }
        }
    }
}

@Composable
fun contextNames() = listOf(s(R.string.ctx_before), s(R.string.ctx_after), s(R.string.ctx_bed))

/** The band of a value that was typed, in words. */
@Composable
fun ValueChip(status: GlucoseStatus) = when (status) {
    GlucoseStatus.CriticalLow -> Chip(s(R.string.state_very_low), ChipKind.Risk, icon = VoltikIcons.Warn)
    GlucoseStatus.Low -> Chip(s(R.string.state_low), ChipKind.Risk, icon = VoltikIcons.Warn)
    GlucoseStatus.High -> Chip(s(R.string.state_high), ChipKind.Warn, icon = VoltikIcons.ArrowUp)
    GlucoseStatus.CriticalHigh -> Chip(s(R.string.state_very_high), ChipKind.Risk, icon = VoltikIcons.Warn)
    else -> Chip(s(R.string.state_ok), ChipKind.Ok, icon = VoltikIcons.Check)
}

@Composable
fun insulinName(k: InsulinKind) = if (k == InsulinKind.Rapid) s(R.string.insulin_rapid) else s(R.string.insulin_long)

/** "Insulina": starts empty, takes half units, and the button repeats what will be saved. Never a suggested dose. */
@Composable
fun InsulinScreen(date: LocalDate, initial: InsulinDose? = null) {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val erased = num(initial?.units ?: 0.0) to timeOf(initial?.at ?: env.clock.instant())
    val saved = rememberSaved()
    val zone = env.clock.zone
    var kind by rememberSaveable { mutableStateOf(initial?.kind) }
    var units by rememberSaveable { mutableDoubleStateOf(initial?.units ?: 0.0) }
    var time by remember { mutableStateOf((initial?.at?.atZone(zone)?.toLocalTime() ?: LocalTime.now(env.clock)).truncatedTo(ChronoUnit.MINUTES)) }
    var saving by remember { mutableStateOf(false) }
    val key = rememberIdempotencyKey(kind, units, time)
    val at = momentOf(date, time, zone)
    val future = futureText()
    val failed = s(R.string.error_rejected_title)
    // Taking the same dose twice by mistake is dangerous: say what is already in the diary.
    val day = rememberLoad(date) { env.repos.diary.day(date) }.value
    val before = day?.insulin?.filter { it.id != initial?.id && it.kind == kind && Duration.between(it.at, at).abs() < Duration.ofHours(3) }?.maxByOrNull { it.at }
    val dayBefore = rememberLoad(date.minusDays(1)) { env.repos.diary.day(date.minusDays(1)) }.value
    val latest = rememberLoad(env.requests.version) { env.repos.glucose.latest() }.value
    // A low finger-prick still counts after the sensor's next reading.
    val pricks = rememberLoad(env.requests.version) { env.clock.instant().let { env.repos.glucose.manual(it.minus(Duration.ofMinutes(Clinical.HOLD_MINUTES)), it.plusSeconds(1)) } }.value.orEmpty()
    // Compared only with what this person logged: the app has no opinion on a dose.
    val most = (day?.insulin.orEmpty() + dayBefore?.insulin.orEmpty()).filter { it.id != initial?.id && it.kind == kind }.maxOfOrNull { it.units }
    val unusual = most != null && units >= most * 2 && units != initial?.units
    val lowest = heldPrick(pricks, env.thresholds, env.clock.instant())?.takeIf { it.valueMgDl < env.thresholds.targetMin }
        ?: latest?.takeIf { statusOf(it, env.thresholds, env.clock.instant()).let { s -> s == GlucoseStatus.Low || s == GlucoseStatus.CriticalLow } }
    val lowNow = lowest?.takeIf { initial == null && kind == InsulinKind.Rapid && date == env.today }
    var asking by rememberSaveable { mutableStateOf(false) }
    val name = when (kind) { InsulinKind.Rapid -> s(R.string.insulin_in_rapid); InsulinKind.Long -> s(R.string.insulin_in_long); null -> "" }
    val amount = num(units)
    val ready = kind != null && units > 0
    val leave = rememberLeave(if (initial == null) units > 0 else units != initial.units || kind != initial.kind || time != initial.at.atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES), saving) { env.back() }
    fun save() {
        val k = kind ?: return
        if (at.isAfter(env.clock.instant())) { toaster.show(future); return }
        saving = true
        env.scope.launch {
            val diary = env.repos.diary
            if (initial != null) {
                diary.updateInsulin(initial.copy(at = at, units = units, kind = k)).onSuccess {
                    env.toDiary(date)
                    saved(res.getString(R.string.changes_saved)) { diary.updateInsulin(initial) }
                }.onFailure { toaster.show(failed) }
            } else {
                diary.addInsulin(at, units, k, key).onSuccess { id ->
                    env.toDiary(date)
                    // What to do about the low matters more than seeing the dose in the diary.
                    if (lowNow != null) env.go(PlanRoute())
                    saved(res.getString(R.string.insulin_saved, amount, name)) { diary.deleteInsulin(id) }
                }.onFailure { toaster.show(failed) }
            }
            saving = false
        }
    }
    if (asking) com.voltikhealth.app.ui.patient.AskDialog(
        if (lowNow != null) s(R.string.insulin_low_title) else s(R.string.insulin_sure_title, amount),
        listOfNotNull(
            lowNow?.let { s(R.string.insulin_low_body, glucoseText(it.valueMgDl), timeOf(it.measuredAt)) },
            if (unusual) s(R.string.insulin_sure_body, num(most ?: 0.0)) else null,
        ).joinToString(" "),
        { asking = false },
    ) {
        VButton(if (lowNow != null) s(R.string.insulin_taken, amount) else s(R.string.insulin_sure_yes, amount), { asking = false; save() }, full = true)
        if (lowNow != null) com.voltikhealth.app.ui.kit.Call112(Modifier.fillMaxWidth())
        VButton(s(R.string.insulin_fix), { asking = false }, variant = BtnVariant.Ghost, full = true)
    }
    Page(
        s(R.string.quick_insulin), leave, close = initial == null,
        foot = {
            VButton(
                when {
                    !ready -> s(R.string.insulin_choose)
                    units == 1.0 -> s(R.string.insulin_save_one, name)
                    else -> s(R.string.insulin_save, amount, name)
                },
                { if (unusual || lowNow != null) asking = true else save() },
                enabled = ready, loading = saving, full = true,
            )
            if (initial != null) DeleteButton(s(R.string.insulin_delete)) {
                env.scope.launch {
                    env.repos.diary.deleteInsulin(initial.id).onSuccess {
                        env.toDiary(date)
                        saved(res.getString(R.string.insulin_deleted, erased.first, erased.second)) { env.repos.diary.addInsulin(initial.at, initial.units, initial.kind, java.util.UUID.randomUUID().toString()) }
                    }.onFailure { toaster.show(failed) }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(s(R.string.insulin_which), bold = true)
            PairCards(
                listOf(insulinName(InsulinKind.Rapid) to s(R.string.insulin_rapid_sub), insulinName(InsulinKind.Long) to s(R.string.insulin_long_sub)),
                kind?.ordinal,
            ) { kind = InsulinKind.entries[it] }
            VCard {
                Body(s(R.string.insulin_howmany), Modifier.padding(bottom = 10.dp), bold = true)
                BigStepper(amount, if (units == 1.0) s(R.string.unit_one) else s(R.string.units), { units = (units - 0.5).coerceAtLeast(0.0) }, { units = (units + 0.5).coerceAtMost(100.0) }, typed = Typed({ it > 0 && it <= 100 && it * 2 % 1.0 == 0.0 }, s(R.string.insulin_wrong)) { units = it })
                Muted(s(R.string.insulin_half), Modifier.padding(top = 10.dp))
            }
            if (before != null) Note(VoltikIcons.Warn, s(R.string.insulin_before, num(before.units), name, timeOf(before.at)), risk = true)
            TimeRow(dayName(date, env.today), time) { time = it }
            Note(VoltikIcons.Doctor, s(R.string.insulin_note))
        }
    }
}

@Composable
internal fun DeleteButton(text: String, onClick: () -> Unit) = VButton(text, onClick, variant = BtnVariant.Danger, full = true, icon = VoltikIcons.Trash)

@Composable
private fun activityNames() = listOf(
    s(R.string.activity_walk), s(R.string.activity_run), s(R.string.activity_bike), s(R.string.activity_gym),
    s(R.string.activity_work), s(R.string.activity_garden), s(R.string.activity_other),
)

@Composable
fun intensityName(i: Intensity): String = when (i) {
    Intensity.Light -> s(R.string.intensity_light)
    Intensity.Moderate -> s(R.string.intensity_moderate)
    Intensity.Vigorous -> s(R.string.intensity_vigorous)
}

/** "Atividade": what, for how long, how hard and when it started. */
@Composable
fun ActivityScreen(date: LocalDate, initial: ActivityEntry? = null) {
    val env = LocalEnv.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val saved = rememberSaved()
    val zone = env.clock.zone
    val base = activityNames()
    val names = if (initial != null && initial.name !in base) listOf(initial.name) + base else base
    var which by rememberSaveable { mutableStateOf(initial?.let { names.indexOf(it.name) }) }
    var minutes by rememberSaveable { mutableIntStateOf(initial?.minutes ?: 30) }
    var effort by rememberSaveable { mutableStateOf(initial?.intensity ?: Intensity.Moderate) }
    // Until the person sets the hour, it started [minutes] ago.
    var picked by remember { mutableStateOf(initial?.startedAt?.atZone(zone)?.toLocalTime()) }
    val time = picked ?: LocalTime.now(env.clock).truncatedTo(ChronoUnit.MINUTES).let { n -> if (n.toSecondOfDay() > minutes * 60) n.minusMinutes(minutes.toLong()) else LocalTime.MIDNIGHT }
    var saving by remember { mutableStateOf(false) }
    val key = rememberIdempotencyKey(which, minutes, effort, picked)
    val at = momentOf(date, time, zone)
    val future = futureText()
    val failed = s(R.string.error_rejected_title)
    val leave = rememberLeave(
        if (initial == null) which != null
        else minutes != initial.minutes || effort != initial.intensity || which != names.indexOf(initial.name) || time.truncatedTo(ChronoUnit.MINUTES) != initial.startedAt.atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES),
        saving,
    ) { env.back() }
    Page(
        s(R.string.quick_activity), leave, close = initial == null,
        foot = {
            VButton(
                if (which == null) s(R.string.activity_choose) else if (initial != null) s(R.string.save_changes) else s(R.string.activity_save),
                {
                    val name = names[which ?: return@VButton]
                    if (at.isAfter(env.clock.instant())) { toaster.show(future); return@VButton }
                    saving = true
                    env.scope.launch {
                        val diary = env.repos.diary
                        if (initial != null) {
                            diary.updateActivity(initial.copy(name = name, startedAt = at, minutes = minutes, intensity = effort)).onSuccess {
                                env.toDiary(date)
                                saved(res.getString(R.string.changes_saved)) { diary.updateActivity(initial) }
                            }.onFailure { toaster.show(failed) }
                        } else {
                            diary.addActivity(name, at, minutes, effort, key).onSuccess { id ->
                                env.toDiary(date)
                                saved(res.getString(R.string.activity_saved, name, minutes)) { diary.deleteActivity(id) }
                            }.onFailure { toaster.show(failed) }
                        }
                        saving = false
                    }
                },
                enabled = which != null, loading = saving, full = true,
            )
            if (initial != null) DeleteButton(s(R.string.activity_delete)) {
                env.scope.launch {
                    env.repos.diary.deleteActivity(initial.id).onSuccess {
                        env.toDiary(date)
                        saved(res.getString(R.string.activity_deleted)) { env.repos.diary.addActivity(initial.name, initial.startedAt, initial.minutes, initial.intensity, java.util.UUID.randomUUID().toString()) }
                    }.onFailure { toaster.show(failed) }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(s(R.string.activity_what), bold = true)
            PickChips(names, which) { which = it }
            Body(s(R.string.activity_long), bold = true)
            VCard { BigStepper("$minutes", s(R.string.minutes_many), { minutes = (minutes - 5).coerceAtLeast(5) }, { minutes = (minutes + 5).coerceAtMost(720) }) }
            Body(s(R.string.activity_effort), bold = true)
            Seg(Intensity.entries.map { intensityName(it) }, effort.ordinal, { effort = Intensity.entries[it] })
            Body(s(R.string.activity_started), bold = true)
            TimeRow(dayName(date, env.today), time) { picked = it }
        }
    }
}

/** The four things to log, from the "+" of the diary. */
@Composable
fun LogSheet(date: LocalDate, onDismiss: () -> Unit) {
    val env = LocalEnv.current
    val day = date.toEpochDay()
    val today = date == env.today
    fun open(route: Any) { onDismiss(); env.go(route) }
    Sheet(onDismiss, s(R.string.log_title)) {
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                listOf(VoltikIcons.Drop, s(R.string.finger_title), s(R.string.log_finger_sub), if (today) FingerstickRoute else PastFingerstickRoute(day)),
                listOf(VoltikIcons.Cup, s(R.string.quick_meal), s(R.string.log_meal_sub), MealRoute(day)),
                listOf(VoltikIcons.Syringe, s(R.string.quick_insulin), s(R.string.log_insulin_sub), InsulinRoute(day)),
                listOf(VoltikIcons.Run, s(R.string.quick_activity), s(R.string.log_activity_sub), ActivityRoute(day)),
            ).forEach { (icon, title, sub, route) ->
                VList { row { Li(title as String, sub as String, lead = { IconBadge(icon as ImageVector) }, onClick = { open(route) }) } }
            }
            VButton(s(R.string.action_cancel), onDismiss, variant = BtnVariant.Soft, full = true)
        }
    }
}
