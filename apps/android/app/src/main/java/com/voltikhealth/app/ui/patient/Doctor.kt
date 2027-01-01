package com.voltikhealth.app.ui.patient

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.needsConsent
import com.voltikhealth.app.data.repo.slotTaken
import com.voltikhealth.app.data.repo.tooManyVisits
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.ChatLink
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.domain.parse
import com.voltikhealth.app.domain.statusOf
import com.voltikhealth.app.domain.text as unitText
import com.voltikhealth.app.ui.common.Bubble
import com.voltikhealth.app.ui.common.Composer
import com.voltikhealth.app.ui.common.Suggestions
import com.voltikhealth.app.ui.common.ThreadList
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.rememberContacts
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Call112
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.ComingSoon
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.dayAndTime
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.kit.weekdayShort
import com.voltikhealth.app.ui.root.AlertsRoute
import com.voltikhealth.app.ui.root.BookRoute
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.DoctorRoute
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.HistoryRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.min
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private data class DoctorData(val upcoming: List<Appointment>, val past: List<Appointment>, val team: List<Professional>)

/** How often the appointments and the list of conversations load again while on screen. */
private const val CARE_REFRESH_MS = 60_000L

/** "Médico": the appointments and everyone who looks after the person, and apart the messages with each of them. */
@Composable
fun DoctorScreen() {
    val env = LocalEnv.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val soon = s(R.string.doctor_soon)
    Column(Modifier.fillMaxSize()) {
        PatientTopBar(s(R.string.tab_doctor))
        OfflineStripIfNeeded()
        ScrollBody {
            Seg(listOf(s(R.string.tab_agenda), s(R.string.tab_messages)), tab, { tab = it }, Modifier.padding(bottom = 14.dp))
            if (tab == 0) Visits(soon) else {
                val load = rememberLoad(env.requests.version) { env.repos.care.threads() }
                if (!env.isDemo) RefreshEvery(CARE_REFRESH_MS, Unit) { load.reload() }
                Loaded(load, soon = soon) { list -> if (list.isEmpty()) NoTeam() else ThreadList(list) { t -> env.go(ThreadRoute(t.id)) } }
            }
        }
    }
}

@Composable
private fun Visits(soon: String) {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) {
        runCatching {
            coroutineScope {
                val u = async { env.repos.care.upcoming().getOrThrow() }
                val p = async { env.repos.care.past().getOrThrow() }
                val t = async { env.repos.care.professionals().getOrThrow() }
                DoctorData(u.await(), p.await(), t.await())
            }
        }
    }
    if (!env.isDemo) RefreshEvery(CARE_REFRESH_MS, Unit) { load.reload() }
    val now by produceState(env.clock.instant()) { while (true) { delay(30_000); value = env.clock.instant() } }
    Loaded(load, soon = soon) { d ->
        if (d.team.isEmpty() && d.upcoming.isEmpty() && d.past.isEmpty()) return@Loaded NoTeam()
        val next = d.upcoming.filter { now.isBefore(it.at.plus(Duration.ofHours(1))) }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton(s(R.string.doctor_book), { env.go(BookRoute()) }, enabled = d.team.isNotEmpty(), modifier = Modifier.weight(1f).fillMaxHeight(), small = true, icon = VoltikIcons.Plus)
            VButton(s(R.string.send_report), { env.go(NewReportRoute()) }, Modifier.weight(1f).fillMaxHeight(), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Doc)
        }
        Sect(s(R.string.doctor_upcoming))
        if (next.isEmpty()) VCard { Body(s(R.string.visit_none), bold = true) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { next.forEachIndexed { i, a -> VisitCard(a, now, first = i == 0) } }
        Muted(s(R.string.doctor_note), Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
        Sect(s(R.string.doctor_team))
        if (d.team.isEmpty()) NoTeam() else VList {
            d.team.forEachIndexed { i, p ->
                row {
                    Li(p.name, p.specialty, lead = { Avatar(p.initials, 46.dp, navy = true) }, below = true) {
                        VButton(s(R.string.pro_message), { env.scope.launch { env.repos.care.threadWith(p).onSuccess { env.go(ThreadRoute(it)) } } }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Msg)
                        VButton(s(R.string.book_short), { env.go(BookRoute(i)) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Cal)
                    }
                }
            }
        }
        if (d.past.isNotEmpty()) {
            Sect(s(R.string.doctor_past))
            VList {
                d.past.forEach { a ->
                    row {
                        val how = if (a.missed) s(R.string.visit_missed) else s(R.string.by_video_short)
                        Li(a.professional.name, listOfNotNull("${dayAndTime(a.at)}, $how", a.notes?.let { s(R.string.visit_notes, it) }).joinToString("\n"), lead = { Avatar(a.professional.initials, 40.dp, navy = true) })
                    }
                }
            }
        }
    }
}

/** Appointments and messages are only with who follows the person. */
@Composable
private fun NoTeam() = VCard { EmptyState(s(R.string.doctor_no_team), s(R.string.doctor_no_team_body), icon = VoltikIcons.Doctor) }

/** One appointment: who, when, why, and what can be done with it. The video room opens 10 minutes before. */
@Composable
private fun VisitCard(a: Appointment, now: Instant, first: Boolean) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val me = com.voltikhealth.app.domain.initialsOf(env.ready.user.fullName)
    val open = a.canJoin(now)
    var cancelling by remember { mutableStateOf(false) }
    val cancelled = s(R.string.visit_cancelled)
    val failed = s(R.string.error_rejected_title)
    val noRoom = s(R.string.join_failed)
    val uri = LocalUriHandler.current
    fun join() {
        env.scope.launch {
            env.repos.care.joinLink(a).mapCatching { if (it == null) env.call(a.professional.name, me) else uri.openUri(it) }.onFailure { toaster.show(noRoom) }
        }
    }
    VCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(a.professional.initials, navy = true)
            Column(Modifier.weight(1f)) {
                Body(a.professional.name, size = 18, bold = true)
                Muted(a.professional.specialty)
            }
        }
        ChipRow(Modifier.padding(vertical = 12.dp)) {
            Chip("${longDate(a.at.atZone(env.clock.zone).toLocalDate())}, ${timeOf(a.at)}", ChipKind.Plain, icon = VoltikIcons.Cal)
            Chip(s(R.string.teleconsult), ChipKind.Plain, icon = VoltikIcons.Video)
        }
        a.reason?.let { Body(it, Modifier.padding(bottom = 12.dp), size = 16) }
        val sameDay = a.at.atZone(env.clock.zone).toLocalDate() == env.today
        if (open || sameDay) VButton(
            if (open) s(R.string.doctor_join) else s(R.string.join_from, timeOf(a.opensAt)),
            ::join, Modifier.padding(bottom = 10.dp), enabled = open, full = true, icon = VoltikIcons.Video,
        )
        if (!open) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton(s(R.string.visit_move), { env.go(BookRoute(move = a.id)) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true)
            VButton(s(R.string.visit_cancel), { cancelling = true }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true)
        }
        if (env.isDemo && !open && first) VButton(s(R.string.call_example), { env.call(a.professional.name, me) }, variant = BtnVariant.Ghost, small = true, full = true)
    }
    if (cancelling) AskDialog(
        s(R.string.visit_cancel_ask), "${a.professional.name}, ${longDate(a.at.atZone(env.clock.zone).toLocalDate())}, ${timeOf(a.at)}.", { cancelling = false },
    ) {
        VButton(s(R.string.visit_cancel_yes), {
            cancelling = false
            env.scope.launch { env.repos.care.cancel(a.id).onSuccess { env.changed(); toaster.show(cancelled) }.onFailure { toaster.show(failed) } }
        }, full = true)
        VButton(s(R.string.visit_keep), { cancelling = false }, variant = BtnVariant.Soft, full = true)
    }
}

/** The next days with appointments: five of the week, from tomorrow. */
@Composable
fun rememberWorkDays(): List<LocalDate> {
    val today = LocalEnv.current.today
    return remember(today) { generateSequence(today.plusDays(1)) { it.plusDays(1) }.filter { it.dayOfWeek.value <= 5 }.take(10).toList() }
}

/** Five days at a time, with arrows to the others. */
@Composable
fun DayPages(days: List<LocalDate>, day: Int, onDay: (Int) -> Unit) {
    val page = day / 5
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Body(longDate(days[day]), Modifier.weight(1f), size = 18, bold = true)
            if (page > 0) IconCircle(VoltikIcons.Back, s(R.string.days_before), { onDay((page - 1) * 5) })
            if ((page + 1) * 5 < days.size) Box(Modifier.padding(start = 8.dp)) { IconCircle(VoltikIcons.Chev, s(R.string.days_after), { onDay((page + 1) * 5) }) }
        }
        PickDays(days.drop(page * 5).take(5), day % 5) { onDay(page * 5 + it) }
    }
}

/** A day, and the hours still free on it. */
@Composable
fun PickSlot(days: List<LocalDate>, day: Int, onDay: (Int) -> Unit, time: LocalTime?, onTime: (LocalTime) -> Unit, slots: suspend (LocalDate) -> Result<List<LocalTime>>) {
    DayPages(days, day, onDay)
    Body(s(R.string.book_time), bold = true)
    val free = rememberLoad(days[day]) { slots(days[day]) }
    Loaded(free) { list ->
        if (list.isEmpty()) Muted(s(R.string.book_full))
        else PickChips(list.map { it.toString() }, list.indexOf(time).takeIf { it >= 0 }) { onTime(list[it]) }
    }
}

/** "Marcar consulta": who, day, time and why, and the button says exactly what will be booked. With [move], the same for one already booked. */
@Composable
fun BookScreen(first: Int = 0, move: String? = null) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var pro by rememberSaveable { mutableIntStateOf(first) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val days = rememberWorkDays()
    var day by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableStateOf<String?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val booked = s(R.string.book_done)
    val moved = s(R.string.visit_moved)
    val failed = s(R.string.error_rejected_title)
    val taken = s(R.string.book_taken)
    val limit = s(R.string.book_limit)
    val oldStays = s(R.string.visit_moved_old_stays)
    var tries by remember { mutableIntStateOf(0) }
    val load = rememberLoad(Unit) {
        env.repos.care.professionals().mapCatching { pros -> pros to move?.let { id -> env.repos.care.upcoming().getOrThrow().firstOrNull { it.id == id } } }
    }
    val pros = load.value?.first
    val old = load.value?.second
    LaunchedEffect(old?.id) { old?.let { o -> day = days.indexOf(o.at.atZone(env.clock.zone).toLocalDate()).coerceAtLeast(0) } }
    Page(if (move != null) s(R.string.visit_move_title) else s(R.string.doctor_book), { env.back() }, foot = {
        VButton(
            slot?.let { if (move != null) s(R.string.visit_move_to, shortDate(days[day]), it) else s(R.string.book_confirm, shortDate(days[day]), it) } ?: s(R.string.book_choose),
            {
                val at = days[day].atTime(LocalTime.parse(slot ?: return@VButton)).atZone(env.clock.zone).toInstant()
                val p = old?.professional ?: pros?.getOrNull(pro) ?: return@VButton
                saving = true
                env.scope.launch {
                    (if (move != null) env.repos.care.reschedule(move, at).map { if (it.oldStays) oldStays else moved }
                    else env.repos.care.book(p, at, reason.trim().ifEmpty { null }).map { booked })
                        .onSuccess { env.changed(); toaster.show(it); env.back() }
                        .onFailure { toaster.show(if (it.slotTaken) taken else if (it.tooManyVisits) limit else failed); if (it.slotTaken) { slot = null; tries++ } }
                    saving = false
                }
            },
            enabled = slot != null && pros != null, loading = saving, full = true,
        )
    }) {
        Loaded(load, soon = s(R.string.doctor_soon)) { (list, visit) ->
            val p = visit?.professional ?: list.getOrNull(pro) ?: return@Loaded NoTeam()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VList(Modifier.animateContentSize()) {
                    if (visit != null) row { Li(p.name, s(R.string.visit_was, dayAndTime(visit.at)), lead = { Avatar(p.initials, 44.dp, navy = true) }) }
                    else if (choosing) list.forEachIndexed { i, x -> row { RadioRow(x.name, x.specialty, i == pro) { pro = i; choosing = false; slot = null } } }
                    else row {
                        Li(p.name, p.specialty, lead = { Avatar(p.initials, 44.dp, navy = true) }, onClick = { choosing = true }, chevron = false) {
                            Text(s(R.string.change), style = VoltikTheme.type.label.copy(color = VoltikTheme.colors.interactive))
                        }
                    }
                }
                androidx.compose.runtime.key(p.name, tries) { PickSlot(days, day, { day = it; slot = null }, slot?.let { LocalTime.parse(it) }, { slot = it.toString() }) { env.repos.care.slots(p, it) } }
                // The API does not keep the reason yet.
                if (move == null && env.isDemo) Field(s(R.string.book_reason), reason, { reason = it.take(200) }, placeholder = s(R.string.book_reason_hint))
                Note(VoltikIcons.Video, s(R.string.book_note))
            }
        }
    }
}

/** Days side by side: weekday on top, number below. */
@Composable
fun PickDays(days: List<LocalDate>, selected: Int, onSelect: (Int) -> Unit) {
    val c = VoltikTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        days.forEachIndexed { i, d ->
            val on = i == selected
            val label = longDate(d)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) c.actionPrimaryBg else c.surface).border(1.dp, if (on) c.actionPrimaryBg else c.border, RoundedCornerShape(16.dp))
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }.semantics { contentDescription = label }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(weekdayShort(d), Modifier.clearAndSetSemantics { }, style = VoltikTheme.type.caption.copy(color = if (on) c.actionPrimaryFg else c.textMuted))
                Display("${d.dayOfMonth}", 20, Modifier.clearAndSetSemantics { }, color = if (on) c.actionPrimaryFg else c.textPrimary)
            }
        }
    }
}

/** Words that mean "I am unwell now". Checked on the phone, so it works whatever Iris answers. */
private val UNWELL = Regex(
    "não me sinto|nao me sinto|sinto-me mal|sinto me mal|estou mal|a tremer|tremores|tont(o|a|ura)|desmai|suores|confus[oa]|" +
        "don.?t feel|do not feel|feel(ing)? (bad|unwell|sick|ill|faint|dizzy)|shaking|shaky|dizzy|fainting|sweating|unwell",
    RegexOption.IGNORE_CASE,
)

/** "Iris": short answers, one after the other. If someone is unwell it does not chat: it shows what to do. */
@Composable
fun IrisScreen() {
    val env = LocalEnv.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val chat = env.requests.iris
    var text by rememberSaveable { mutableStateOf("") }
    val greeting = rememberLoad { env.repos.iris.greeting() }
    val listState = rememberLazyListState()
    val failed = s(R.string.iris_failed)
    val tooMany = s(R.string.iris_too_many)
    var privacy by remember { mutableStateOf(false) }
    val urgent = s(R.string.iris_urgent)
    val week = s(R.string.iris_q_week)
    val lowQ = s(R.string.iris_q_low)
    val visitQ = s(R.string.iris_q_visit)
    val unwell = s(R.string.iris_q_unwell)
    LaunchedEffect(greeting.state) {
        val g = (greeting.state as? Load.Ok)?.value
        if (g != null && chat.none { it.fromMe }) { chat.clear(); chat.add(ChatMessage(false, g)) }
    }
    LaunchedEffect(chat.size, env.requests.irisTyping) { if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size - 1 + if (env.requests.irisTyping) 1 else 0) }
    fun ask(q: String) {
        if (q.isBlank() || env.requests.irisTyping) return
        chat.add(ChatMessage(true, q.trim()))
        if (UNWELL.containsMatchIn(q)) {
            env.scope.launch {
                val last = kotlinx.coroutines.withTimeoutOrNull(1_500) { env.repos.glucose.latest().getOrNull() }
                val low = last?.takeIf { x -> statusOf(x, env.thresholds, env.clock.instant()).let { it == GlucoseStatus.Low || it == GlucoseStatus.CriticalLow } }
                chat.add(ChatMessage(false, low?.let { res.getString(R.string.iris_urgent_low, env.prefs.units.glucose.unitText(it.valueMgDl), java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(it.measuredAt.atZone(env.clock.zone))) } ?: urgent, urgent = true))
            }
            return
        }
        env.requests.irisTyping = true
        env.scope.launch {
            env.repos.iris.ask(q).onSuccess { answer ->
                val parts = answer.text.split("\n\n")
                val link = when (q) { week -> ChatLink.Week; lowQ -> ChatLink.Alerts; visitQ -> ChatLink.Visits; else -> null }
                parts.forEachIndexed { i, p ->
                    chat.add(ChatMessage(false, p, link = link.takeIf { i == parts.lastIndex }, irisId = answer.id.takeIf { i == parts.lastIndex }))
                    if (i < parts.lastIndex) delay(700)
                }
            }.onFailure {
                if (it.needsConsent) { chat.clear(); greeting.reload() }
                else chat.add(ChatMessage(false, if ((it as? AppError.Rejected)?.status == 429) tooMany else failed))
            }
            env.requests.irisTyping = false
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        // Only the API asks for the consent: the example data sends nothing anywhere.
        val asked = env.ready.mode == SessionMode.Api && greeting.state is Load.Ok
        PatientTopBar("Iris", s(R.string.iris_subtitle), if (asked) ({ IconCircle(VoltikIcons.Shield, s(R.string.iris_privacy_title), { privacy = true }) }) else null)
        OfflineStripIfNeeded()
        (greeting.state as? Load.Failed)?.let {
            ScrollBody { if (it.error.needsConsent) IrisConsent(greeting.reload) else Loaded(greeting, soon = s(R.string.iris_soon)) { } }
            return@Column
        }
        if (privacy) IrisPrivacyDialog({ privacy = false }) { privacy = false; chat.clear(); greeting.reload() }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(chat) { i, m ->
                Appear { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Bubble(m, iris = true)
                    m.link?.let { LinkButton(it) }
                    m.irisId?.let { id -> IrisRate(m.rating) { r ->
                        chat[i] = m.copy(rating = r)
                        env.scope.launch { env.repos.iris.rate(id, r).onFailure { if (chat.getOrNull(i)?.irisId == id) chat[i] = m } }
                    } }
                    if (m.urgent) UrgentHelp()
                } }
            }
            if (env.requests.irisTyping) item { Typing() }
        }
        Composer(
            text, { text = it.take(500) }, s(R.string.iris_placeholder), // the longest question the API takes
            onSend = { val q = text; text = ""; ask(q) },
            top = { Suggestions(listOf(unwell, week, lowQ, visitQ), urgent = 0) { ask(it) } },
        )
    }
}

/** A message comes in with a short rise. */
@Composable
private fun Appear(content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 14.dp.toPx() }) { content() }
}

@Composable
private fun LinkButton(link: ChatLink) {
    val env = LocalEnv.current
    val (label, go) = when (link) {
        ChatLink.Week -> s(R.string.iris_link_week) to { env.requests.historyPeriod = Period.Week; env.tab(HistoryRoute) }
        ChatLink.Alerts -> s(R.string.iris_link_alerts) to { env.go(AlertsRoute) }
        ChatLink.Visits -> s(R.string.iris_link_visits) to { env.tab(DoctorRoute) }
        ChatLink.Diary -> s(R.string.home_see_diary) to { env.tab(DiaryRoute) }
    }
    VButton(label, go, Modifier.padding(start = 40.dp), variant = BtnVariant.Soft, small = true)
}

/** Measure, the plan, someone to call and 112. */
@Composable
private fun UrgentHelp() {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val contact = rememberContacts().firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VButton(s(R.string.alert_measure), { env.go(FingerstickRoute) }, full = true, icon = VoltikIcons.Drop)
        VButton(s(R.string.open_plan), { env.go(PlanRoute()) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Doc)
        if (contact != null) VButton(s(R.string.call_person, firstName(contact.name)), { dial(context, contact.phone) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Phone)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.low.bg).border(1.dp, c.low.border, RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Body(s(R.string.iris_worse))
            Call112()
        }
    }
}

@Composable
private fun Typing() {
    val c = VoltikTheme.colors
    val label = s(R.string.iris_typing)
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "typing")
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.semantics { contentDescription = label }) {
        IrisMark(size = 32.dp)
        Row(
            Modifier.clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)).padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(3) { i ->
                val a by transition.animateFloat(
                    0.25f, 1f,
                    androidx.compose.animation.core.infiniteRepeatable(tween(500, delayMillis = i * 200), androidx.compose.animation.core.RepeatMode.Reverse),
                    label = "dot$i",
                )
                Box(Modifier.size(7.dp).alpha(a).clip(CircleShape).background(c.textMuted))
            }
        }
    }
}
