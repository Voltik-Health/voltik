package com.voltikhealth.app.ui.common

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.GlucoseUnit
import com.voltikhealth.app.domain.HeightUnit
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.domain.Units
import com.voltikhealth.app.domain.WeightUnit
import com.voltikhealth.app.domain.datesTitle
import com.voltikhealth.app.domain.number
import com.voltikhealth.app.domain.text
import com.voltikhealth.app.push.CareNotice
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.push.OpenConversation
import com.voltikhealth.app.ui.auth.roleIcon
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.NoteText
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PlainInput
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VListScope
import com.voltikhealth.app.ui.kit.alertWhen
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.kit.weekdayShort
import com.voltikhealth.app.ui.patient.AskDialog
import com.voltikhealth.app.ui.patient.ProfileCard
import com.voltikhealth.app.ui.patient.personalRow
import com.voltikhealth.app.ui.pro.diabetesInSentence
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.LanguageRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.LookRoute
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.PersonWarningsRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.root.UnitsRoute
import com.voltikhealth.app.ui.root.personFor
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Pieces shared by several profiles: the alert sheet, the teleconsultation, conversations,
// the profile card and the alert list.

/**
 * Carbohydrates suggested for a low until the patient profile has its own amount
 * (the API has none yet; children often use less). Only ever shown as a suggestion.
 */
const val DEFAULT_HYPO_CARBS_G = 15

/** A low has happened or is predicted: the only alerts where carbohydrates are suggested. */
fun Alert.isLow(): Boolean = type == "critical_low" || type == "predicted_low"

/** The teleconsultation (video call) screen of the prototype. */
@Composable
fun CallScreen(who: String, me: String, onEnd: (String) -> Unit) {
    var mic by rememberSaveable { mutableStateOf(true) }
    var cam by rememberSaveable { mutableStateOf(true) }
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    val toaster = LocalToaster.current
    val micOn = stringResource(R.string.call_mic_on)
    val micOff = stringResource(R.string.call_mic_off)
    val camOn = stringResource(R.string.call_cam_on)
    val camOff = stringResource(R.string.call_cam_off)
    val shared = stringResource(R.string.call_shared)
    val ended = stringResource(R.string.call_ended)
    LaunchedEffect(Unit) { while (true) { delay(1000); seconds++ } }
    BackHandler { onEnd(ended) }
    val initials = who.split(' ').filter { it.isNotBlank() }.takeLast(2).joinToString("") { it.take(1) }
    Box(Modifier.fillMaxSize().background(Color(0xFF0D1B26)).clickable(enabled = false) { }) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF2A4A5E), Color(0xFF0D1B26)))), contentAlignment = Alignment.Center) {
            Avatar(initials, 140.dp)
        }
        Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Body(who, size = 18, bold = true, color = Color.White)
            Body(stringResource(R.string.call_status, "%02d:%02d".format(seconds / 60, seconds % 60)), size = 16, color = Color(0xFFBFD3E6))
        }
        Box(
            Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(top = 64.dp, end = 16.dp).size(104.dp, 140.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xFF3A5566)).border(2.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (cam) Display(me, 28, color = Color.White) else Icon(VoltikIcons.Video, null, Modifier.size(26.dp), tint = Color.White)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(top = 22.dp, bottom = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CallButton(VoltikIcons.Mic, stringResource(R.string.call_mic), !mic) { mic = !mic; toaster.show(if (mic) micOn else micOff) }
            CallButton(VoltikIcons.Video, stringResource(R.string.call_cam), !cam) { cam = !cam; toaster.show(if (cam) camOn else camOff) }
            CallButton(VoltikIcons.Doc, stringResource(R.string.call_share), false) { toaster.show(shared) }
            CallButton(VoltikIcons.PhoneOff, stringResource(R.string.call_end), false, end = true) { onEnd(ended) }
        }
    }
}

@Composable
private fun CallButton(icon: ImageVector, label: String, pressed: Boolean, end: Boolean = false, onClick: () -> Unit) {
    val off = stringResource(R.string.call_state_off)
    Box(
        Modifier.size(64.dp).clip(CircleShape)
            .background(if (end) Color(0xFFD9534F) else if (pressed) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label; if (pressed) stateDescription = off },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(26.dp), tint = if (pressed) Color(0xFF0D1B26) else Color.White) }
}

/** How often an open conversation asks for new messages, and the longest one the API takes. */
private const val POLL_MS = 10_000L
private const val MESSAGE_MAX = 2000

/**
 * A conversation: who it is with, each message with its hour and whether it was read. The
 * caregiver gets ready answers and "Ligar"; the professional sees the patient's glucose on top.
 */
@Composable
fun ThreadScreen(id: String) {
    val env = LocalEnv.current
    val repos = env.repos
    val zone = env.clock.zone
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val load = rememberLoad(id, env.requests.version) { repos.care.thread(id) }
    var text by rememberSaveable { mutableStateOf("") }
    var attaching by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val attachText = s(R.string.thread_attachment_text)
    val failed = s(R.string.thread_failed)
    var shown by remember(load.value) { mutableStateOf(load.value) }
    // What the other side writes appears while the conversation is on screen. The example data has no one writing.
    val scope = rememberCoroutineScope()
    LifecycleStartEffect(id) {
        OpenConversation.opened(id)
        Notifications.cancel(context, CareNotice.CHAT + id)
        onStopOrDispose { OpenConversation.closed(id) }
    }
    if (!env.isDemo) RefreshEvery(POLL_MS, id) {
        shown?.let { known -> scope.launch { repos.care.thread(id, known).onSuccess { shown = it } } }
    }
    LaunchedEffect(shown?.messages?.size) { shown?.let { if (it.messages.isNotEmpty()) listState.animateScrollToItem(it.messages.size - 1) } }
    fun send(message: String, attachment: Report? = null) = env.scope.launch { repos.care.send(id, message, attachment).onSuccess { env.changed() }.onFailure { toaster.show(failed); if (attachment == null) text = message } }
    val patient = if (env.role == UserRole.Professional) rememberLoad(Unit) { repos.professional.patients() }.value?.firstOrNull { it.name == shown?.with } else null

    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(shown?.with ?: "", shown?.subtitle, trailing = shown?.phone?.let { number -> { IconCircle(VoltikIcons.Phone, s(R.string.call), { dial(context, number) }) } }) { env.back() }
        if (patient != null) VList(Modifier.padding(horizontal = 16.dp)) {
            row {
                Li(
                    patient.latest?.let { "${glucoseText(it.valueMgDl)}, ${ago(it.measuredAt, env.clock.instant())}" } ?: s(R.string.state_none),
                    listOfNotNull(patient.diabetesType?.let { diabetesInSentence(it) }, patient.timeInRangePct?.let { s(R.string.thread_tir, it) }).joinToString(", ").replaceFirstChar { it.uppercase() },
                    lead = { Avatar(patient.initials, 44.dp) }, onClick = { env.go(PatientFileRoute(patient.id)) },
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Loaded(load) { first ->
                val t = shown ?: first
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(t.messages) { i, m ->
                        val day = m.at?.atZone(zone)?.toLocalDate()
                        if (day != null && day != t.messages.getOrNull(i - 1)?.at?.atZone(zone)?.toLocalDate()) Muted(dayName(day, env.today), Modifier.fillMaxWidth().padding(vertical = 6.dp), center = true)
                        Bubble(m)
                    }
                    if (t.messages.isEmpty()) item { Muted(s(R.string.thread_empty), Modifier.fillMaxWidth().padding(20.dp), center = true) }
                    if (env.role == UserRole.Patient) item { Note(VoltikIcons.Info, s(R.string.thread_note), Modifier.padding(top = 10.dp)) }
                }
            }
        }
        val quick = if (env.role == UserRole.Caregiver) listOf(s(R.string.quick_ok), s(R.string.quick_measure), s(R.string.quick_call)) else emptyList()
        if (shown?.ended == true) Note(VoltikIcons.Info, s(R.string.thread_ended), Modifier.navigationBarsPadding().padding(16.dp))
        else Composer(
            value = text, onChange = { text = it.take(MESSAGE_MAX) }, placeholder = s(R.string.thread_placeholder),
            onAttach = if (env.role == UserRole.Patient) ({ attaching = true }) else null,
            onSend = { val msg = text.trim(); if (msg.isNotEmpty()) { text = ""; send(msg) } },
            top = if (quick.isEmpty()) null else ({ Suggestions(quick) { send(it) } }),
        )
    }
    if (attaching) {
        val reports = rememberLoad(Unit) { repos.reports.reports() }
        com.voltikhealth.app.ui.kit.Sheet({ attaching = false }, s(R.string.thread_pick)) {
            Loaded(reports) { list ->
                VList(Modifier.padding(top = 6.dp), empty = { ListEmpty(s(R.string.thread_no_reports)) }) {
                    env.prefs.reports.forEach { o ->
                        row { Li(datesTitle(LocalDate.ofEpochDay(o.from), LocalDate.ofEpochDay(o.to)), lead = { LeadIcon(VoltikIcons.Doc) }, onClick = {
                            attaching = false
                            env.scope.launch { loadReport(env, ownReportId(o.from, o.to)).onSuccess { send(attachText, it) }.onFailure { toaster.show(failed) } }
                        }) }
                    }
                    list.forEach { r -> row { Li(r.title, lead = { LeadIcon(VoltikIcons.Doc) }, onClick = { attaching = false; send(attachText, r) }) } }
                }
            }
        }
    }
}

@Composable
private fun Muted(text: String, modifier: Modifier, center: Boolean) = Body(text, modifier, size = 15, color = VoltikTheme.colors.textMuted, align = if (center) androidx.compose.ui.text.style.TextAlign.Center else null)

@Composable
fun Bubble(m: ChatMessage, iris: Boolean = false) {
    val c = VoltikTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (iris && !m.fromMe) { IrisMark(size = 32.dp); Box(Modifier.size(8.dp)) }
        val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (m.fromMe) 18.dp else 6.dp, bottomEnd = if (m.fromMe) 6.dp else 18.dp)
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape)
                .background(if (m.fromMe) c.actionPrimaryBg else c.surface)
                .then(if (m.fromMe) Modifier else Modifier.border(1.dp, c.border, shape))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Body(richText(if (iris) inUnits(m.text) else m.text), size = 17, color = if (m.fromMe) c.actionPrimaryFg else c.textPrimary, lineHeight = 1.4)
            m.attachment?.let {
                val env = LocalEnv.current
                val report = m.reportId ?: rememberLoad(it) { runCatching { sentReport(env, it) } }.value
                Row(
                    Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                        .then(if (report == null) Modifier else Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { env.go(ReportRoute(report)) }.heightIn(min = 48.dp))
                        .background(if (m.fromMe) Color.White.copy(alpha = 0.14f) else c.background).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(VoltikIcons.Doc, null, Modifier.size(18.dp), tint = if (m.fromMe) c.actionPrimaryFg else c.textPrimary)
                    Body(it, size = 14, color = if (m.fromMe) c.actionPrimaryFg else c.textPrimary)
                }
            }
        }
    }
        m.at?.let { Muted(if (!m.fromMe) timeOf(it) else if (m.read) s(R.string.msg_read, timeOf(it)) else s(R.string.msg_sent, timeOf(it)), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), size = 14) }
    }
}

/** The bottom input row of the chats (.composer). */
@Composable
fun Composer(value: String, onChange: (String) -> Unit, placeholder: String, onSend: () -> Unit, onAttach: (() -> Unit)? = null, top: (@Composable () -> Unit)? = null) {
    val c = VoltikTheme.colors
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        top?.invoke()
        HorizontalDivider(thickness = 1.dp, color = c.border)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onAttach != null) RoundAction(VoltikIcons.Clip, stringResource(R.string.thread_attach), soft = true, onClick = onAttach)
            Box(
                Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).border(1.5.dp, c.border, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) { PlainInput(value, onChange, placeholder, Modifier.fillMaxWidth(), imeAction = androidx.compose.ui.text.input.ImeAction.Send, onDone = onSend, size = 17, lines = 5) }
            RoundAction(VoltikIcons.Send, stringResource(R.string.action_send), onClick = onSend)
        }
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, soft: Boolean = false, onClick: () -> Unit) {
    val c = VoltikTheme.colors
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(if (soft) c.background else c.actionPrimaryBg)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = if (soft) c.textPrimary else c.actionPrimaryFg) }
}

/** The list of conversations of the caregiver and the professional. */
@Composable
fun MessagesScreen() {
    val env = LocalEnv.current
    if (env.role == UserRole.Professional && !env.isDemo) return OnWebPortal(s(R.string.tab_messages), s(R.string.portal_messages), VoltikIcons.Msg)
    val load = rememberLoad(env.requests.version) {
        if (env.role == UserRole.Caregiver) env.repos.caregiver.threads() else env.repos.professional.threads()
    }
    val waiting = if (env.role == UserRole.Professional) load.value?.count { it.waits() } ?: 0 else 0
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.tab_messages), if (waiting > 0) s(R.string.to_answer, waiting) else null)
        ScrollBody { Loaded(load) { threads -> ThreadList(threads.sortedByDescending { it.messages.lastOrNull()?.at ?: java.time.Instant.MIN }) { env.go(ThreadRoute(it.id)) } } }
    }
}

/** A tab of the professional that only the web portal has (DVT-89). */
@Composable
fun OnWebPortal(title: String, text: String, icon: ImageVector) = Column(Modifier.fillMaxSize()) {
    TopBar(title, null)
    ScrollBody { VCard { EmptyState(s(R.string.portal_title), text, icon = icon) } }
}

/** The last word is the other person's, and nobody read it yet. */
private fun Thread.waits() = messages.lastOrNull()?.let { !it.fromMe && !it.read } == true

@Composable
fun ThreadList(threads: List<Thread>, onOpen: (Thread) -> Unit) {
    val env = LocalEnv.current
    VList {
        threads.forEach { t ->
            row {
                val last = t.messages.lastOrNull()
                val words = last?.text?.replace("**", "").orEmpty()
                Li(t.with, if (words.length > 58) words.take(58) + "…" else words, lead = { Avatar(t.initials, 44.dp, navy = t.phone == null) }, onClick = { onOpen(t) }, chevron = false) {
                    if (t.unread > 0) Chip(s(R.string.thread_unread, t.unread), ChipKind.Warn, compact = true)
                    else if (env.role == UserRole.Professional && t.waits()) Chip(s(R.string.reply), ChipKind.Warn, compact = true)
                    else last?.at?.let { at ->
                        val d = at.atZone(env.clock.zone).toLocalDate()
                        Muted(if (d == env.today) timeOf(at) else if (d == env.today.minusDays(1)) s(R.string.yesterday_lower) else weekdayShort(d), size = 14)
                    }
                }
            }
        }
    }
}

/** The "Aspeto" and "Língua" rows, the same in every profile. */
@Composable
fun lookText(mode: ThemeMode) = when (mode) {
    ThemeMode.System -> s(R.string.theme_system)
    ThemeMode.Light -> s(R.string.theme_light)
    ThemeMode.Dark -> s(R.string.theme_dark)
}

fun VListScope.lookRows(env: AppEnv) {
    row { Li(s(R.string.profile_theme), lookText(env.theme), lead = { LeadIcon(if (env.theme == ThemeMode.Dark) VoltikIcons.Moon else VoltikIcons.Sun) }, onClick = { env.go(LookRoute) }) }
    row { Li(s(R.string.profile_language), s(R.string.language_name), lead = { LeadIcon(VoltikIcons.Globe) }, onClick = { env.go(LanguageRoute) }) }
    row { Li(s(R.string.units_title), unitsLine(env), lead = { LeadIcon(VoltikIcons.Drop) }, onClick = { env.go(UnitsRoute) }) }
}

@Composable
private fun unitsLine(env: AppEnv): String {
    val u = env.prefs.units
    if (env.role != UserRole.Patient) return u.glucose.label
    return listOf(u.glucose.label, u.weight.label, if (u.height == HeightUnit.Cm) "cm" else s(R.string.unit_feet)).joinToString(", ")
}

/** "Unidades": how glucose, weight and height are written. What is saved does not change. */
@Composable
fun UnitsScreen() {
    val env = LocalEnv.current
    val u = env.prefs.units
    fun set(units: Units) = env.updatePrefs { it.copy(units = units) }
    Page(s(R.string.units_title), { env.back() }) {
        Sect(s(R.string.units_glucose), top = 0.dp)
        VList {
            row { RadioRow("mg/dL", s(R.string.units_mgdl), u.glucose == GlucoseUnit.MgDl) { set(u.copy(glucose = GlucoseUnit.MgDl)) } }
            row { RadioRow("mmol/L", s(R.string.units_mmol), u.glucose == GlucoseUnit.MmolL) { set(u.copy(glucose = GlucoseUnit.MmolL)) } }
        }
        val example = listOf(env.thresholds.targetMin, 112, env.thresholds.targetMax).joinToString(", ") { u.glucose.number(it) }
        Muted(s(R.string.units_example, example), Modifier.padding(top = 8.dp, start = 4.dp))
        if (env.role == UserRole.Patient) {
            Sect(s(R.string.data_weight))
            VList {
                row { RadioRow(s(R.string.units_kg), selected = u.weight == WeightUnit.Kg) { set(u.copy(weight = WeightUnit.Kg)) } }
                row { RadioRow(s(R.string.units_lb), selected = u.weight == WeightUnit.Lb) { set(u.copy(weight = WeightUnit.Lb)) } }
            }
            Sect(s(R.string.data_height))
            VList {
                row { RadioRow(s(R.string.units_cm), selected = u.height == HeightUnit.Cm) { set(u.copy(height = HeightUnit.Cm)) } }
                row { RadioRow(s(R.string.units_ft), selected = u.height == HeightUnit.FtIn) { set(u.copy(height = HeightUnit.FtIn)) } }
            }
        }
        Note(VoltikIcons.Info, s(R.string.units_note), Modifier.padding(top = 16.dp))
    }
}

/** "Terminar sessão" and the footer of the settings (DVT-80). */
@Composable
fun SignOutAndNotice() {
    val env = LocalEnv.current
    var asking by remember { mutableStateOf(false) }
    VButton(s(R.string.action_sign_out), { asking = true }, Modifier.padding(top = 18.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Logout)
    if (asking) com.voltikhealth.app.ui.patient.AskDialog(
        s(R.string.signout_title),
        if (env.isDemo) s(R.string.signout_demo) else s(R.string.signout_body),
        { asking = false },
    ) {
        VButton(s(R.string.leave_stay), { asking = false }, full = true)
        VButton(s(R.string.action_sign_out), { asking = false; env.root.signOut() }, variant = BtnVariant.Soft, full = true)
    }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Body(richText(s(R.string.not_medical_device)), size = 14, color = VoltikTheme.colors.textMuted, align = androidx.compose.ui.text.style.TextAlign.Center)
        Muted("Voltik ${com.voltikhealth.app.BuildConfig.VERSION_NAME}", Modifier.padding(top = 6.dp), size = 14)
    }
}

/** "Aspeto": light, dark or like the phone, and a larger home screen. */
@Composable
fun LookScreen() {
    val env = LocalEnv.current
    Page(s(R.string.profile_theme), { env.back() }) {
        VList {
            listOf(ThemeMode.Light to VoltikIcons.Sun, ThemeMode.Dark to VoltikIcons.Moon, ThemeMode.System to VoltikIcons.Refresh).forEach { (m, icon) ->
                row { RadioRow(lookText(m), selected = env.theme == m, icon = icon) { env.root.setTheme(m) } }
            }
        }
        if (env.role == UserRole.Patient) {
            VCard(Modifier.padding(vertical = 14.dp)) {
                Body(s(R.string.home_size), Modifier.padding(bottom = 10.dp), bold = true)
                com.voltikhealth.app.ui.kit.Seg(listOf(s(R.string.size_normal), s(R.string.size_large)), if (env.prefs.bigHome) 1 else 0, { i -> env.updatePrefs { it.copy(bigHome = i == 1) } })
            }
            Note(VoltikIcons.Info, s(R.string.size_note))
        }
    }
}

/** Each language written in its own words. The whole app changes at once. */
@Composable
fun LanguageChoice(onDone: () -> Unit = {}) {
    val english = com.voltikhealth.app.domain.AppLanguage.english
    fun choose(tag: String) { onDone(); AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }
    VList {
        row { RadioRow("Português", selected = !english) { choose("pt-PT") } }
        row { RadioRow("English", selected = english) { choose("en") } }
    }
}

@Composable
fun LanguageScreen() {
    val env = LocalEnv.current
    Page(s(R.string.profile_language), { env.back() }) {
        LanguageChoice()
        Note(VoltikIcons.Globe, s(R.string.language_note), Modifier.padding(top = 14.dp))
    }
}

/**
 * Critical alerts ring with the alarm sound, which "Não incomodar" (Do Not Disturb)
 * lets through by default; stricter settings only let them through if the person
 * gives the app Do Not Disturb access. Until then, this says why it matters and
 * opens the system screen to grant it. Checked again whenever the screen returns,
 * so it goes away once granted.
 */
@Composable
fun DndAccessNote() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(Notifications.canBypassDnd(context)) }
    LifecycleResumeEffect(Unit) {
        granted = Notifications.canBypassDnd(context)
        onPauseOrDispose {}
    }
    if (granted) return
    val warning = s(R.string.dnd_warning)
    val why = s(R.string.dnd_why)
    Note(VoltikIcons.Bell, risk = true) {
        NoteText(richText("**$warning** $why"), risk = true)
        VButton(
            s(R.string.dnd_allow),
            { runCatching { context.startActivity(Notifications.dndAccessSettings()) } },
            Modifier.padding(top = 10.dp),
            small = true,
        )
    }
}

/** Whether this phone shows Voltik's notifications; read again on coming back from its settings. */
@Composable
fun rememberCanNotify(): Boolean {
    val context = LocalContext.current
    var can by remember { mutableStateOf(Notifications.canPost(context)) }
    LifecycleResumeEffect(Unit) {
        can = Notifications.canPost(context)
        onPauseOrDispose {}
    }
    return can
}

/** Without notifications no alert rings, whatever the switches of the app say. */
@Composable
fun NotificationsOffNote(modifier: Modifier = Modifier) {
    if (rememberCanNotify()) return
    val context = LocalContext.current
    Note(VoltikIcons.Bell, modifier, risk = true) {
        NoteText(richText(s(R.string.notif_off)), risk = true)
        VButton(s(R.string.notif_turn_on), { runCatching { context.startActivity(Notifications.settings(context)) } }, Modifier.padding(top = 10.dp), small = true)
    }
}

/** The profile tab of the caregiver and of the professional: only what is theirs. */
@Composable
fun SimpleProfileScreen() {
    val env = LocalEnv.current
    val p = personFor(env.ready)
    val followed = if (env.role == UserRole.Caregiver) rememberLoad(env.requests.version) { env.repos.caregiver.followed() }.value.orEmpty() else emptyList()
    Column(Modifier.fillMaxSize()) {
        TopBar(s(R.string.tab_profile))
        ScrollBody {
            com.voltikhealth.app.ui.patient.ProfileCard(
                p.name, p.initials,
                if (followed.size > 1) s(R.string.cares_for, followed.size) else if (followed.size == 1) s(R.string.cares_for_one) else p.subtitle,
                navy = env.role == UserRole.Professional,
            )
            VList(Modifier.padding(top = 14.dp)) {
                personalRow(env)
                switchRow(env)
                if (!env.isDemo && env.patient == null) row { Li(s(R.string.also_patient), s(R.string.also_patient_sub), lead = { LeadIcon(VoltikIcons.Drop) }, onClick = { env.root.startPatientProfile() }) }
            }
            if (followed.isNotEmpty()) {
                com.voltikhealth.app.ui.kit.Sect(s(R.string.warnings_per_person))
                VList { followed.forEach { f -> row { Li(f.shortName, lead = { Avatar(f.initials, 40.dp) }, onClick = { env.go(PersonWarningsRoute(f.id)) }) } } }
            }
            com.voltikhealth.app.ui.kit.Sect(s(R.string.profile_app))
            VList { lookRows(env) }
            SignOutAndNotice()
        }
    }
}

/** "Mudar de perfil", for who has more than one: the person's own values, whoever they follow, or their patients (UC007). */
fun VListScope.switchRow(env: AppEnv) {
    if (env.ready.roles.size < 2) return
    row {
        var choosing by remember { mutableStateOf(false) }
        Li(s(R.string.switch_profile), s(R.string.switch_now, roleOpens(env.role)), lead = { LeadIcon(VoltikIcons.Refresh) }, onClick = { choosing = true })
        if (choosing) Sheet({ choosing = false }, s(R.string.switch_profile)) {
            VList(Modifier.padding(top = 6.dp, bottom = 12.dp)) {
                env.ready.roles.forEach { r -> row { RadioRow(roleOpens(r), selected = r == env.role, icon = roleIcon(r)) { choosing = false; if (r != env.role) env.root.switchRole(r) } } }
            }
        }
    }
}

/** What a profile shows, said by who has it: "Os meus valores". */
@Composable
fun roleOpens(r: UserRole): String = s(
    when (r) {
        UserRole.Patient -> R.string.opens_patient
        UserRole.Caregiver -> R.string.opens_caregiver
        UserRole.Professional -> R.string.opens_professional
    },
)

/** A horizontally scrolling row of suggestion chips (Iris). */
@Composable
fun Suggestions(items: List<String>, urgent: Int? = null, onPick: (String) -> Unit) {
    val c = VoltikTheme.colors
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, q ->
            val red = i == urgent
            Box(
                Modifier.clip(CircleShape).background(if (red) c.low.bg else c.surface).border(1.dp, if (red) c.low.border else c.border, CircleShape)
                    .clickable(role = Role.Button) { onPick(q) }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Text(q, style = VoltikTheme.type.label.copy(color = if (red) c.low.fg else c.textSecondary, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
        }
    }
}
