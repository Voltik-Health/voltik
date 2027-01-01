package com.voltikhealth.app.ui.patient

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.ui.common.DndAccessNote
import com.voltikhealth.app.ui.common.NotificationsOffNote
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.rememberCanNotify
import com.voltikhealth.app.ui.common.rememberContacts
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Call112
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Steps
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VSwitch
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.VoltikTheme

/** The person's own plan, agreed with the doctor. Voltik only keeps it and shows it when it is needed. */
@Composable
fun PlanScreen(highFirst: Boolean = false) {
    val env = LocalEnv.current
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val steps = env.planLow
    val high = env.planHigh
    var editing by rememberSaveable { mutableStateOf(false) }
    val contact = rememberContacts().firstOrNull()
    val saved = s(R.string.plan_saved)
    if (editing) {
        EditPlan(steps, high, { editing = false }) { low, up ->
            env.updatePrefs { it.copy(planLow = low, planHigh = up) }
            editing = false
            toaster.show(saved)
        }
        return
    }
    Page(
        s(R.string.plan_title), { env.back() },
        trailing = { VButton(s(R.string.edit), { editing = true }, variant = BtnVariant.Ghost, small = true) },
        foot = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (contact != null) VButton(s(R.string.call_person, firstName(contact.name)), { dial(context, contact.phone) }, Modifier.weight(1.25f), variant = BtnVariant.Soft, icon = VoltikIcons.Phone)
                Call112(Modifier.weight(1f))
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Read in a hurry: what fits the value of now comes first.
            val low = @Composable {
            VCard {
                Display(s(R.string.plan_low), 19)
                Muted(s(R.string.plan_below, glucoseText(env.thresholds.targetMin)), Modifier.padding(top = 2.dp, bottom = 12.dp))
                if (steps.isNotEmpty()) Steps(steps) else {
                    Body(s(R.string.plan_none), Modifier.padding(bottom = 12.dp))
                    VButton(s(R.string.plan_write), { editing = true }, small = true)
                }
            }
            }
            val veryHigh = @Composable {
            VCard {
                Display(s(R.string.plan_high), 19)
                Muted(s(R.string.plan_above, glucoseText(env.thresholds.criticalHigh)), Modifier.padding(top = 2.dp, bottom = 12.dp))
                // One line of the text, one step.
                val lines = high.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.size > 1) Steps(lines) else Body(high.ifEmpty { s(R.string.plan_high_none) })
            }
            }
            if (highFirst) { veryHigh(); low() } else { low(); veryHigh() }
            VCard {
                Display(s(R.string.plan_faint), 19, Modifier.padding(bottom = 4.dp))
                Muted(s(R.string.plan_faint_sub), Modifier.padding(bottom = 12.dp))
                Steps(listOf(
                    s(R.string.plan_faint_1),
                    s(R.string.plan_faint_2),
                    s(R.string.plan_faint_3),
                    s(R.string.plan_faint_4),
                ))
            }
            Note(VoltikIcons.Doctor, s(R.string.plan_note))
        }
    }
}

@Composable
private fun EditPlan(low: List<String>, high: String, onBack: () -> Unit, onSave: (List<String>, String) -> Unit) {
    val steps = remember { mutableStateListOf(*low.ifEmpty { listOf("", "", "") }.toTypedArray()) }
    val up = remember { mutableStateListOf(*high.lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("") }.toTypedArray()) }
    BackHandler { onBack() }
    Page(s(R.string.plan_edit), onBack, foot = {
        VButton(s(R.string.plan_save), { onSave(steps.map { it.trim() }.filter { it.isNotEmpty() }, up.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")) }, full = true)
    }) {
        PlanFields(steps)
        Body(s(R.string.plan_high), Modifier.padding(bottom = 10.dp), size = 18, bold = true)
        StepFields(up, emptyList())
    }
}

/** The steps for a low. Shared with the first set-up. */
@Composable
fun PlanFields(steps: MutableList<String>, title: Boolean = true) {
    val hints = listOf(s(R.string.plan_hint_1), s(R.string.plan_hint_2), s(R.string.plan_hint_3), s(R.string.plan_hint_4))
    if (title) Body(s(R.string.plan_low), Modifier.padding(bottom = 10.dp), size = 18, bold = true)
    StepFields(steps, hints)
}

@Composable
private fun StepFields(steps: MutableList<String>, hints: List<String>) {
    steps.forEachIndexed { i, t ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(s(R.string.plan_step, i + 1), t, { steps[i] = it.replace("\n", " ").take(140) }, Modifier.weight(1f), placeholder = hints.getOrElse(i) { "" }, lines = 4)
            if (steps.size > 1) IconCircle(VoltikIcons.Trash, s(R.string.plan_remove, i + 1), { steps.removeAt(i) })
        }
    }
    if (steps.size < 8) VButton(s(R.string.plan_add), { steps.add("") }, Modifier.padding(bottom = 18.dp), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Plus)
}

/** "Avisos": what rings, when, and what shows on the lock screen. The very low and very high alerts have no switch. */
@Composable
fun WarningsScreen() {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val p = env.prefs
    val testTitle = s(R.string.test_title)
    val testBody = s(R.string.test_body)
    val blocked = s(R.string.notif_blocked)
    Page(s(R.string.warnings_title), { env.back() }) {
        val rings = rememberCanNotify()
        if (rings) DndAccessNote() else NotificationsOffNote()
        DexcomNoAlerts(Modifier.padding(vertical = 8.dp))
        VList(Modifier.padding(top = 8.dp)) {
            row { Li(s(R.string.warn_critical, glucoseNumber(env.thresholds.criticalLow), glucoseNumber(env.thresholds.criticalHigh)), if (rings) s(R.string.warn_critical_sub) else s(R.string.warn_critical_off), lead = { Icon(VoltikIcons.Warn, null, Modifier.size(24.dp), tint = c.low.fg) }) { if (rememberCanNotify()) Tag(s(R.string.always)) } }
            row { Toggle(VoltikIcons.ArrowDR, s(R.string.warn_falling), s(R.string.home_forecast_experimental), p.warnFalling) { on -> env.updatePrefs { it.copy(warnFalling = on) } } }
            row { Toggle(VoltikIcons.Sensor, s(R.string.warn_sensor), null, p.warnSensor) { on -> env.updatePrefs { it.copy(warnSensor = on) } } }
            if (env.isDemo) row { Toggle(VoltikIcons.Cal, s(R.string.warn_visits), null, p.warnVisits) { on -> env.updatePrefs { it.copy(warnVisits = on) } } }
        }
        Sect(s(R.string.warn_privacy))
        VList {
            row { Toggle(VoltikIcons.Lock, s(R.string.warn_hide), null, p.hideOnLockScreen) { on -> env.updatePrefs { it.copy(hideOnLockScreen = on) } } }
            row { Toggle(VoltikIcons.Moon, s(R.string.warn_quiet), s(R.string.warn_quiet_sub), p.quietNights) { on -> env.updatePrefs { it.copy(quietNights = on) } } }
        }
        VButton(s(R.string.warn_test), {
            if (Notifications.canPost(context)) Notifications.showAlert(context, Notifications.TEST_ID, testTitle, testBody, critical = true) else toaster.show(blocked)
        }, Modifier.padding(top = 18.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Bell)
    }
}

/** One setting with its switch. */
@Composable
fun Toggle(icon: ImageVector, title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) =
    Li(title, sub, lead = { LeadIcon(icon) }) { VSwitch(on, onChange, title) }
