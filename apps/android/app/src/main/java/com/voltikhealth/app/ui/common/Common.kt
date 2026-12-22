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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.NoteText
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.timeOf
import com.voltikhealth.app.ui.kit.PlainInput
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.alertWhen
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.root.personFor
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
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

/**
 * The prototype's alert sheet: what is about to happen and what the person may do.
 * Never a dose, and never an order (RNF07): for a low it suggests carbohydrates and
 * points to the plan agreed with the doctor. "Confirmar" only acknowledges the alert;
 * nothing is logged for the person. For a low, "Registar hidratos" opens the normal
 * diary entry, where the person picks what and how much they ate.
 */
@Composable
fun AlertSheet(alert: Alert, onConfirm: () -> Unit, onLogCarbs: () -> Unit, onDetails: () -> Unit, onDismiss: () -> Unit) {
    val c = VoltikTheme.colors
    val critical = alert.severity == AlertSeverity.Critical
    Sheet(onDismiss) {
        Box(
            Modifier.padding(bottom = 12.dp).size(64.dp).clip(RoundedCornerShape(20.dp)).background(if (critical) c.low.bg else c.high.bg),
            contentAlignment = Alignment.Center,
        ) { Icon(VoltikIcons.Warn, null, Modifier.size(34.dp), tint = if (critical) c.low.fg else c.high.fg) }
        Display(alert.title, 22, Modifier.padding(bottom = 8.dp))
        Body(alert.message, Modifier.padding(bottom = 6.dp), size = 18, lineHeight = 1.45)
        val low = alert.isLow()
        // A predicted low is a warning, not a low yet: its advice (confirm with a
        // fingerstick, then the hypo plan) comes from the API, with no quantities.
        if (alert.type == "critical_low") Body(stringResource(R.string.alert_hypo_suggestion, DEFAULT_HYPO_CARBS_G), Modifier.padding(bottom = 6.dp), size = 18, lineHeight = 1.45)
        Muted(stringResource(R.string.alert_raised_at, timeOf(alert.triggeredAt)), Modifier.padding(bottom = 6.dp))
        // The API's own wording (iris_suggested_action), the same as the push; for a low
        // without it, the reminder of the plan agreed with the doctor.
        val action = alert.suggestedAction ?: if (low) stringResource(R.string.alert_follow_plan) else null
        action?.let { Body(richText("**$it**"), Modifier.padding(bottom = 18.dp), size = 18) }
        VButton(stringResource(R.string.alert_confirm), onConfirm, icon = VoltikIcons.Check, full = true)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (low) VButton(stringResource(R.string.alert_log_carbs), onLogCarbs, Modifier.weight(1f), variant = BtnVariant.Soft)
            VButton(stringResource(R.string.alert_details), onDetails, Modifier.weight(1f), variant = BtnVariant.Soft)
        }
    }
}

/** The teleconsultation (video call) screen of the prototype. */
@Composable
fun CallScreen(who: String, me: String, onEnd: (String) -> Unit) {
    var mic by rememberSaveable { mutableStateOf(true) }
    var cam by rememberSaveable { mutableStateOf(true) }
    var seconds by rememberSaveable { mutableIntStateOf(252) }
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

/** A conversation: bubbles, then the composer (attach a report, write, send). */
@Composable
fun ThreadScreen(id: String) {
    val env = LocalEnv.current
    val repos = env.repos
    var thread by remember { mutableStateOf<Thread?>(null) }
    val load = rememberLoad(id) { repos.care.thread(id) }
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val attachText = stringResource(R.string.thread_attachment_text)
    val shown = thread ?: load.value
    LaunchedEffect(shown?.messages?.size) { shown?.let { if (it.messages.isNotEmpty()) listState.animateScrollToItem(it.messages.size - 1) } }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(shown?.with ?: "", shown?.subtitle) { env.back() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Loaded(load) { _ ->
                val t = shown ?: return@Loaded
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(t.messages) { m -> Bubble(m) }
                }
            }
        }
        Composer(
            value = text, onChange = { text = it }, placeholder = stringResource(R.string.thread_placeholder),
            onAttach = {
                scope.launch {
                    val title = repos.reports.reports().getOrNull()?.firstOrNull()?.title
                    repos.care.send(id, attachText, title ?: attachText).onSuccess { thread = it }
                }
            },
            onSend = {
                val msg = text.trim()
                if (msg.isNotEmpty()) {
                    text = ""
                    scope.launch { repos.care.send(id, msg).onSuccess { thread = it } }
                }
            },
        )
    }
}

@Composable
fun Bubble(m: ChatMessage, iris: Boolean = false) {
    val c = VoltikTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (iris && !m.fromMe) { IrisMark(size = 32.dp); Box(Modifier.size(8.dp)) }
        val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (m.fromMe) 18.dp else 6.dp, bottomEnd = if (m.fromMe) 6.dp else 18.dp)
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape)
                .background(if (m.fromMe) c.actionPrimaryBg else c.surface)
                .then(if (m.fromMe) Modifier else Modifier.border(1.dp, c.border, shape))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Body(richText(m.text), size = 17, color = if (m.fromMe) c.actionPrimaryFg else c.textPrimary, lineHeight = 1.4)
            m.attachment?.let {
                Row(
                    Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (m.fromMe) Color.White.copy(alpha = 0.14f) else c.background).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(VoltikIcons.Doc, null, Modifier.size(18.dp), tint = if (m.fromMe) c.actionPrimaryFg else c.textPrimary)
                    Body(it, size = 14, color = if (m.fromMe) c.actionPrimaryFg else c.textPrimary)
                }
            }
        }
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
                Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).border(1.5.dp, c.border, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) { PlainInput(value, onChange, placeholder, Modifier.fillMaxWidth(), imeAction = androidx.compose.ui.text.input.ImeAction.Send, onDone = onSend, size = 17) }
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
    val load = rememberLoad {
        if (env.role == UserRole.Caregiver) env.repos.caregiver.threads() else env.repos.professional.threads()
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_messages))
        ScrollBody {
            Loaded(load) { threads -> ThreadList(threads) { env.go(ThreadRoute(it.id)) } }
        }
    }
}

@Composable
fun ThreadList(threads: List<Thread>, onOpen: (Thread) -> Unit) {
    VList {
        threads.forEach { t ->
            row {
                val last = t.messages.lastOrNull()?.text?.replace("**", "").orEmpty()
                Li(t.with, if (last.length > 58) last.take(58) + "…" else last, lead = { Avatar(t.initials, 40.dp, navy = true) }, onClick = { onOpen(t) })
            }
        }
    }
}

/** The profile card at the top of each profile screen. */
@Composable
fun ProfileHead() {
    val env = LocalEnv.current
    val p = personFor(env.ready)
    VCard(Modifier.padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(p.initials, 64.dp)
            Column(Modifier.weight(1f)) {
                Display(p.name, 21)
                Muted(p.subtitle, size = 16)
            }
        }
    }
}

/** "Conta", "Notificações", appearance, language and "Terminar sessão" (prototype demoBlock). */
@Composable
fun AccountBlock() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val critical = stringResource(R.string.profile_notifications_locked)
    val themeLabels = listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark))
    val lang = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val english = lang.startsWith("en")
    DndAccessNote()
    VList(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        row { Li(stringResource(R.string.profile_account), stringResource(if (env.isDemo) R.string.profile_account_demo else R.string.profile_account_google)) }
        row { Li(stringResource(R.string.profile_notifications), critical, lead = { LeadIcon(VoltikIcons.Bell) }, onClick = { toaster.show(critical) }) }
        row {
            Li(stringResource(R.string.profile_theme), themeLabels[env.theme.ordinal], lead = { LeadIcon(if (env.theme == ThemeMode.Dark) VoltikIcons.Moon else VoltikIcons.Sun) }, onClick = {
                env.root.setTheme(ThemeMode.entries[(env.theme.ordinal + 1) % ThemeMode.entries.size])
            })
        }
        row {
            Li(stringResource(R.string.profile_language), if (english) "English" else "Português", lead = { LeadIcon(VoltikIcons.Globe) }, onClick = {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(if (english) "pt-PT" else "en"))
            })
        }
    }
    VButton(stringResource(R.string.action_sign_out), { env.root.signOut() }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Logout)
    // DVT-80: the footer of the settings.
    Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Body(richText(stringResource(R.string.not_medical_device)), size = 14, color = VoltikTheme.colors.textMuted, align = androidx.compose.ui.text.style.TextAlign.Center)
        Muted("Voltik ${com.voltikhealth.app.BuildConfig.VERSION_NAME}", Modifier.padding(top = 6.dp), size = 13)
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
private fun DndAccessNote() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(Notifications.canBypassDnd(context)) }
    LifecycleResumeEffect(Unit) {
        granted = Notifications.canBypassDnd(context)
        onPauseOrDispose {}
    }
    if (granted) return
    val warning = stringResource(R.string.dnd_warning)
    val why = stringResource(R.string.dnd_why)
    Note(VoltikIcons.Bell, Modifier.padding(top = 14.dp), risk = true) {
        NoteText(richText("**$warning** $why"), risk = true)
        VButton(
            stringResource(R.string.dnd_allow),
            { runCatching { context.startActivity(Notifications.dndAccessSettings()) } },
            Modifier.padding(top = 10.dp),
            small = true,
        )
    }
}

/** The profile tab of the caregiver, professional, manager and administrator. */
@Composable
fun SimpleProfileScreen() {
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_profile))
        ScrollBody {
            ProfileHead()
            AccountBlock()
        }
    }
}

/** The alert list of the history and of the caregiver (.li with a coloured badge). */
@Composable
fun AlertList(items: List<AlertItem>) {
    val env = LocalEnv.current
    VList(empty = { com.voltikhealth.app.ui.kit.ListEmpty(stringResource(R.string.alerts_empty)) }) {
        items.forEach { a ->
            row {
                val kind = when (a.level) { AlertLevel.Warn -> ChipKind.Warn; AlertLevel.Risk -> ChipKind.Risk; AlertLevel.Plain -> ChipKind.Plain }
                Li(
                    a.title,
                    "${alertWhen(a, env.today)} · ${a.detail}",
                    lead = { Chip(null, kind, icon = if (a.level == AlertLevel.Plain) VoltikIcons.Bt else VoltikIcons.Warn) },
                )
            }
        }
    }
}

/** A horizontally scrolling row of suggestion chips (Iris). */
@Composable
fun Suggestions(items: List<String>, onPick: (String) -> Unit) {
    val c = VoltikTheme.colors
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { q ->
            Box(
                Modifier.clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
                    .clickable(role = Role.Button) { onPick(q) }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Text(q, style = VoltikTheme.type.label.copy(color = c.textSecondary, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
        }
    }
}
