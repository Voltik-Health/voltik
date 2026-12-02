package com.voltikhealth.app.ui.patient

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.ui.common.Bubble
import com.voltikhealth.app.ui.common.Composer
import com.voltikhealth.app.ui.common.Suggestions
import com.voltikhealth.app.ui.common.ThreadList
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChipRow
import com.voltikhealth.app.ui.kit.ChoiceCard
import com.voltikhealth.app.ui.kit.ComingSoon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Slots
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.dayAndTime
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.weekdayShort
import com.voltikhealth.app.ui.root.BookRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalTime

/** "Médico": teleconsultations with the Voltik clinical team and the messages with them. */
@Composable
fun DoctorScreen() {
    val env = LocalEnv.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val soon = stringResource(R.string.doctor_soon)
    Column(Modifier.fillMaxSize()) {
        PatientTopBar(stringResource(R.string.tab_doctor))
        OfflineStripIfNeeded()
        ScrollBody {
            Seg(listOf(stringResource(R.string.doctor_visits), stringResource(R.string.doctor_messages)), tab, { tab = it }, Modifier.padding(bottom = 14.dp))
            if (tab == 1) {
                val load = rememberLoad { env.repos.care.threads() }
                Loaded(load, soon = soon) { ThreadList(it) { t -> env.go(ThreadRoute(t.id)) } }
            } else {
                val load = rememberLoad {
                    runCatching { coroutineScope { val u = async { env.repos.care.upcoming().getOrThrow() }; val p = async { env.repos.care.past().getOrThrow() }; u.await() to p.await() } }
                }
                Note(VoltikIcons.Video, stringResource(R.string.doctor_note), Modifier.padding(bottom = 14.dp))
                Loaded(load, soon = soon) { (upcoming, past) ->
                    VButton(stringResource(R.string.doctor_book), { env.go(BookRoute) }, Modifier.padding(bottom = 14.dp), full = true, icon = VoltikIcons.Plus)
                    Sect(stringResource(R.string.doctor_next), top = 8.dp)
                    upcoming.forEach { VisitCard(it) }
                    Sect(stringResource(R.string.doctor_past))
                    VList {
                        past.forEach { a ->
                            row { Li(a.professional.name, "${dayAndTime(a.at)} · ${stringResource(R.string.teleconsult)}", lead = { Avatar(a.professional.initials, 40.dp, navy = true) }) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitCard(a: Appointment) {
    val env = LocalEnv.current
    val me = com.voltikhealth.app.domain.initialsOf(env.ready.user.fullName)
    VCard(Modifier.padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(a.professional.initials, navy = true)
            Column(Modifier.weight(1f)) {
                Body(a.professional.name, size = 18, bold = true)
                Muted(a.professional.specialty)
            }
        }
        ChipRow(Modifier.padding(vertical = 12.dp)) {
            Chip(dayAndTime(a.at), ChipKind.Plain, icon = VoltikIcons.Cal)
            Chip(stringResource(R.string.teleconsult), ChipKind.Plain, icon = VoltikIcons.Video)
        }
        VButton(stringResource(R.string.doctor_join), { env.call(a.professional.name, me) }, full = true, icon = VoltikIcons.Video)
    }
}

/** "Marcar consulta": who, which day, what time. Always by video call. */
@Composable
fun BookScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var pro by rememberSaveable { mutableIntStateOf(0) }
    var day by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val booked = stringResource(R.string.book_done)
    val failed = stringResource(R.string.error_rejected_title)
    val load = rememberLoad { env.repos.care.professionals() }
    val days = (3L..7L).toList()
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.book_title)) { env.back() }
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.doctor_soon)) { pros ->
                Sect(stringResource(R.string.book_professional), top = 0.dp)
                Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pros.forEachIndexed { i, p ->
                        ChoiceCard(i == pro, { pro = i }) {
                            Avatar(p.initials, navy = true)
                            Column { Body(p.name, size = 17, bold = true); Muted(p.specialty) }
                        }
                    }
                }
                Sect(stringResource(R.string.book_day))
                DayStrip(days, days[day], env.today, labelOf = { d, _ -> weekdayShort(d) }) { day = days.indexOf(it) }
                Sect(stringResource(R.string.book_time))
                Slots(listOf("09:00", "09:30", "10:30", "11:00", "14:30", "16:00"), slot) { slot = it }
                Note(VoltikIcons.Video, stringResource(R.string.book_note), Modifier.padding(bottom = 14.dp))
                VButton(stringResource(R.string.book_confirm), {
                    val s = slot ?: return@VButton
                    saving = true
                    scope.launch {
                        val at = env.today.plusDays(days[day]).atTime(LocalTime.parse(s)).atZone(env.clock.zone).toInstant()
                        env.repos.care.book(pros[pro], at).onSuccess { toaster.show(booked); env.back() }.onFailure { toaster.show(failed) }
                        saving = false
                    }
                }, full = true, enabled = slot != null, loading = saving)
            }
        }
    }
}

/** "Iris": the assistant's chat, with suggested questions. */
@Composable
fun IrisScreen() {
    val env = LocalEnv.current
    val chat = env.requests.iris
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val greeting = rememberLoad { env.repos.iris.greeting() }
    val listState = rememberLazyListState()
    val failed = stringResource(R.string.iris_failed)
    LaunchedEffect(greeting.state) {
        val g = (greeting.state as? Load.Ok)?.value
        if (g != null && chat.isEmpty()) chat.add(ChatMessage(false, g))
    }
    LaunchedEffect(chat.size, env.requests.irisTyping) { if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size - 1 + if (env.requests.irisTyping) 1 else 0) }
    fun ask(q: String) {
        if (q.isBlank() || env.requests.irisTyping) return
        chat.add(ChatMessage(true, q.trim()))
        env.requests.irisTyping = true
        scope.launch {
            env.repos.iris.ask(q).onSuccess { chat.add(ChatMessage(false, it)) }.onFailure { chat.add(ChatMessage(false, failed)) }
            env.requests.irisTyping = false
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        PatientTopBar("Iris", stringResource(R.string.iris_subtitle))
        OfflineStripIfNeeded()
        if (greeting.state is Load.Failed) {
            ScrollBody { ComingSoon(stringResource(R.string.iris_soon)) }
            return@Column
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(chat) { _, m -> Bubble(m, iris = true) }
            if (env.requests.irisTyping) item { Typing() }
        }
        Composer(
            text, { text = it }, stringResource(R.string.iris_placeholder),
            onSend = { val q = text; text = ""; ask(q) },
            top = {
                Suggestions(
                    listOf(stringResource(R.string.iris_q_week), stringResource(R.string.iris_q_snack), stringResource(R.string.iris_q_low), stringResource(R.string.iris_q_visit)),
                ) { ask(it) }
            },
        )
    }
}

@Composable
private fun Typing() {
    val c = VoltikTheme.colors
    val label = stringResource(R.string.iris_typing)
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
                    androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(500, delayMillis = i * 200), androidx.compose.animation.core.RepeatMode.Reverse),
                    label = "dot$i",
                )
                Box(Modifier.size(7.dp).alpha(a).clip(CircleShape).background(c.textMuted))
            }
        }
    }
}
