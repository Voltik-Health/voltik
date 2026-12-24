package com.voltikhealth.app.ui.patient

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.api
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.SavedContact
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.domain.step
import com.voltikhealth.app.ui.auth.diabetesFull
import com.voltikhealth.app.ui.auth.therapyLabel
import com.voltikhealth.app.ui.common.SignOutAndNotice
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.lookRows
import com.voltikhealth.app.ui.common.rememberCanNotify
import com.voltikhealth.app.ui.common.rememberContacts
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.IconCircle
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loadable
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.LocalUnits
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.StepNumber
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VListScope
import com.voltikhealth.app.ui.kit.dial
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.glucoseUnit
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.CaregiversRoute
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.EmergencyRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonalDataRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.root.SubscriptionRoute
import com.voltikhealth.app.ui.root.TargetRoute
import com.voltikhealth.app.ui.root.WarningsRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Clock
import kotlinx.coroutines.launch

/** What each access lets the person see, in plain words. */
@Composable
fun permissionName(p: CarePermission): String = when (p) {
    CarePermission.AlertsOnly -> s(R.string.perm_alerts)
    CarePermission.AlertsAndValues -> s(R.string.perm_alerts_values)
    CarePermission.Full -> s(R.string.perm_full)
}

@Composable
private fun permissionInvite(p: CarePermission): String = when (p) {
    CarePermission.AlertsOnly -> s(R.string.perm_alerts_sub)
    CarePermission.AlertsAndValues -> s(R.string.perm_values_sub)
    CarePermission.Full -> s(R.string.perm_full_sub)
}

@Composable
private fun permissionSees(p: CarePermission): String = when (p) {
    CarePermission.AlertsOnly -> s(R.string.sees_alerts)
    CarePermission.AlertsAndValues -> s(R.string.sees_values)
    CarePermission.Full -> s(R.string.sees_all)
}

/** "Perfil": the person and the sensor first, then what protects them, then the app. */
@Composable
fun ProfileScreen() {
    val env = LocalEnv.current
    val contacts = rememberContacts()
    val carers = rememberLoad(env.requests.version) { env.repos.circle.caregivers() }
    val plan = rememberLoad { env.repos.circle.subscription() }
    val (devices, now) = rememberDevices()
    val t = env.thresholds
    Page(s(R.string.tab_profile), { env.back() }) {
        ProfileCard(
            env.ready.user.fullName, com.voltikhealth.app.domain.initialsOf(env.ready.user.fullName),
            listOfNotNull(env.patient?.diabetesType?.let { diabetesFull(it) }, env.patient?.therapy?.let { therapyLabel(it) }).joinToString("\n").replace(Regex(" (?=\\d)"), "\u00A0"), // "tipo 1" never splits
        )
        VList(Modifier.padding(top = 14.dp)) {
            personalRow(env)
            row { Li(s(R.string.devices_title), devices.value?.let { sensorLine(it, now) }, lead = { LeadIcon(VoltikIcons.Sensor) }, onClick = { env.go(DevicesRoute) }) }
            row {
                Li(
                    s(R.string.profile_caregivers),
                    carers.value?.let { if (it.isEmpty()) s(R.string.people_none) else if (it.size == 1) s(R.string.people_one) else s(R.string.people_many, it.size) } ?: soonText(carers),
                    lead = { LeadIcon(VoltikIcons.Users) }, onClick = { env.go(CaregiversRoute) },
                )
            }
        }
        Sect(s(R.string.profile_safety))
        VList {
            row { Li(s(R.string.plan_title), if (env.planLow.isEmpty()) s(R.string.plan_missing) else s(R.string.plan_what), lead = { LeadIcon(VoltikIcons.Doc) }, onClick = { env.go(PlanRoute()) }) }
            row { Li(s(R.string.profile_sos), contacts.joinToString(", ") { firstName(it.name) }.ifEmpty { s(R.string.sos_none_short) }, lead = { LeadIcon(VoltikIcons.Phone) }, onClick = { env.go(EmergencyRoute) }) }
            row { Li(s(R.string.profile_target), s(R.string.range_text, glucoseNumber(t.targetMin), glucoseText(t.targetMax)), lead = { LeadIcon(VoltikIcons.Target) }, onClick = { env.go(TargetRoute) }) }
            row { Li(s(R.string.warnings_title), if (!rememberCanNotify()) s(R.string.notif_off_short) else if (env.prefs.quietNights) s(R.string.quiet_on) else s(R.string.quiet_off), lead = { LeadIcon(VoltikIcons.Bell) }, onClick = { env.go(WarningsRoute) }) }
        }
        Sect(s(R.string.profile_app))
        VList {
            lookRows(env)
            row { Li(s(R.string.profile_subscription), plan.value?.planName ?: soonText(plan), lead = { LeadIcon(VoltikIcons.Card) }, onClick = { env.go(SubscriptionRoute) }) }
        }
        SignOutAndNotice()
    }
}

/** "Disponível em breve" only when the API does not have it yet, not while it loads. */
@Composable
private fun soonText(load: com.voltikhealth.app.ui.kit.Loadable<*>): String? =
    if ((load.state as? com.voltikhealth.app.ui.kit.Load.Failed)?.error is com.voltikhealth.app.data.api.AppError.NotFound) s(R.string.soon_short) else null

/** Who is using the app, at the top of every profile. Touching it opens "Dados pessoais". */
@Composable
fun ProfileCard(name: String, initials: String, subtitle: String, navy: Boolean = false) {
    val env = LocalEnv.current
    VCard(padding = 16.dp, onClick = { env.go(PersonalDataRoute) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(initials, 62.dp, navy = navy)
            Column(Modifier.weight(1f)) {
                Display(name, 21)
                if (subtitle.isNotEmpty()) Muted(subtitle, size = 16)
            }
            Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = VoltikTheme.colors.textMuted)
        }
    }
}

/** The "Dados pessoais" row, the same in every profile. */
fun com.voltikhealth.app.ui.kit.VListScope.personalRow(env: AppEnv) {
    row {
        Li(
            s(R.string.profile_personal),
            if (env.role == com.voltikhealth.app.domain.Role.Patient) s(R.string.personal_sub) else s(R.string.personal_sub_short),
            lead = { LeadIcon(VoltikIcons.User) }, onClick = { env.go(PersonalDataRoute) },
        )
    }
}

/** "Limites": the range agreed with the doctor, in steps of 5 mg/dL. */
@Composable
fun TargetScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var lo by rememberSaveable { mutableIntStateOf(env.thresholds.targetMin) }
    var hi by rememberSaveable { mutableIntStateOf(env.thresholds.targetMax) }
    var saving by remember { mutableStateOf(false) }
    val saved = s(R.string.target_saved, glucoseNumber(lo), glucoseNumber(hi))
    val failed = s(R.string.error_rejected_title)
    val dirty = lo != env.thresholds.targetMin || hi != env.thresholds.targetMax
    Page(s(R.string.profile_target), rememberLeave(dirty, saving) { env.back() }, foot = {
        VButton(s(R.string.target_save), {
            saving = true
            env.scope.launch {
                val current = env.thresholds
                env.repos.account.updateThresholds(Thresholds(lo, hi, current.criticalLow, current.criticalHigh))
                    .onSuccess { env.root.patientUpdated(it); toaster.show(saved); env.back() }
                    .onFailure { toaster.show(failed) }
                saving = false
            }
        }, full = true, loading = saving)
    }) { LimitCards(lo, hi, (env.thresholds.criticalHigh - 5).coerceAtLeast(lo + 20)) { a, b -> lo = a; hi = b } }
}

/** The two limits with big buttons. Shared with the first set-up. */
@Composable
fun LimitCards(lo: Int, hi: Int, maxHigh: Int, onChange: (Int, Int) -> Unit) {
    val unit = glucoseUnit()
    val g = LocalUnits.current.glucose
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Body(s(R.string.limits_intro))
        VCard {
            Body(s(R.string.target_low), Modifier.padding(bottom = 8.dp), bold = true)
            BigStepper(glucoseNumber(lo), unit, { onChange(g.step(lo, false).coerceAtLeast(60), hi) }, { onChange(g.step(lo, true).coerceAtMost(hi - 20), hi) })
        }
        VCard {
            Body(s(R.string.target_high), Modifier.padding(bottom = 8.dp), bold = true)
            BigStepper(glucoseNumber(hi), unit, { onChange(lo, g.step(hi, false).coerceAtLeast(lo + 20)) }, { onChange(lo, g.step(hi, true).coerceAtMost(maxHigh)) })
        }
        Note(VoltikIcons.Info, s(R.string.limits_note, glucoseNumber(70), glucoseNumber(180)))
    }
}

/** "Contactos de emergência": who to call, in order, one tap away. */
@Composable
fun EmergencyScreen() {
    val env = LocalEnv.current
    val context = LocalContext.current
    val list = rememberContacts()
    var adding by remember { mutableStateOf(false) }
    val saved = rememberSaved()
    val res = LocalResources.current
    fun save(all: List<EmergencyContact>) = env.updatePrefs { p -> p.copy(contacts = all.map { SavedContact(it.name, it.relation, it.phone) }) }
    fun remove(i: Int, c: EmergencyContact) {
        env.scope.launch {
            if (env.isDemo) env.repos.circle.removeEmergencyContact(i) else save(list.filterIndexed { j, _ -> j != i })
            saved(res.getString(R.string.sos_removed, c.name)) {
                if (env.isDemo) env.repos.circle.addEmergencyContact(c) else { save(list); Result.success(Unit) }
            }
        }
    }
    fun up(i: Int) {
        env.scope.launch {
            if (env.isDemo) env.repos.circle.moveEmergencyContactUp(i) else save(list.toMutableList().apply { add(i - 1, removeAt(i)) })
            env.changed()
        }
    }
    Page(s(R.string.profile_sos), { env.back() }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(
                if (env.isDemo) s(R.string.sos_note)
                else s(R.string.sos_note_local),
            )
            VList(empty = { ListEmpty(s(R.string.sos_empty)) }) {
                list.forEachIndexed { i, c ->
                    row {
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StepNumber(i + 1)
                                Column(Modifier.weight(1f)) { Body(c.name, bold = true); Muted("${c.relation}, ${c.phone}") }
                                IconCircle(VoltikIcons.Phone, s(R.string.call_person, firstName(c.name)), { dial(context, c.phone) })
                            }
                            Row {
                                if (i > 0) VButton(s(R.string.sos_up), { up(i) }, variant = BtnVariant.Ghost, small = true)
                                VButton(s(R.string.action_remove), { remove(i, c) }, variant = BtnVariant.Ghost, small = true)
                            }
                        }
                    }
                }
            }
            VButton(s(R.string.sos_add), { adding = true }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Plus)
            Note(VoltikIcons.Info, s(R.string.sos_112))
        }
    }
    if (adding) AddContactSheet({ adding = false }) { c ->
        adding = false
        env.scope.launch { if (env.isDemo) env.repos.circle.addEmergencyContact(c) else save(list + c); env.changed() }
    }
}

@Composable
private fun AddContactSheet(onDismiss: () -> Unit, onSave: (EmergencyContact) -> Unit) {
    val relations = listOf(
        s(R.string.rel_child), s(R.string.rel_spouse), s(R.string.rel_sibling), s(R.string.rel_neighbour),
        s(R.string.rel_colleague), s(R.string.rel_other),
    )
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var relation by rememberSaveable { mutableIntStateOf(0) }
    val ok = name.isNotBlank() && phone.count { it.isDigit() } >= 6
    Sheet(onDismiss, s(R.string.sos_add)) {
        Field(s(R.string.data_name), name, { name = it.take(80) })
        Field(s(R.string.sos_phone), phone, { phone = it.take(20) }, placeholder = "912 345 678", keyboard = KeyboardType.Phone)
        Body(s(R.string.sos_relation), Modifier.padding(bottom = 8.dp), bold = true)
        PickChips(relations, relation, Modifier.padding(bottom = 18.dp)) { relation = it }
        VButton(s(R.string.sos_save), { onSave(EmergencyContact(name.trim(), relations[relation], phone.trim())) }, enabled = ok, full = true)
    }
}

/** "Quem vê os meus dados": what each person sees, in words; change it or take it away at any time. */
@Composable
fun CaregiversScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) { env.repos.circle.caregivers() }
    var inviting by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf<Int?>(null) }
    if (inviting) { InviteScreen { inviting = false }; return }
    Page(s(R.string.profile_caregivers), { env.back() }, foot = if (load.value == null) null else ({
        VButton(s(R.string.caregiver_invite), { inviting = true }, full = true, icon = VoltikIcons.Plus)
    })) {
        Loaded(load, soon = s(R.string.circle_soon)) { list ->
            if (list.isEmpty()) VCard { EmptyState(s(R.string.caregivers_empty), s(R.string.caregivers_empty_sub), icon = VoltikIcons.Users) }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                list.forEachIndexed { i, c ->
                    VCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(com.voltikhealth.app.domain.initialsOf(c.name), 46.dp)
                            Column(Modifier.weight(1f)) { Body(c.name, bold = true); Muted(c.relation) }
                            VButton(s(R.string.change), { changing = i }, variant = BtnVariant.Ghost, small = true)
                        }
                        Body(permissionSees(c.permission), Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
    val person = changing?.let { load.value?.getOrNull(it) }
    if (person != null) ChangeAccess(person, changing!!) { changing = null }
}

@Composable
private fun ChangeAccess(c: Caregiver, index: Int, onDone: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var asking by remember { mutableStateOf(false) }
    val gone = s(R.string.caregiver_revoked, c.name)
    val saved = s(R.string.changes_saved)
    Sheet(onDone, c.name) {
        VList(Modifier.padding(top = 6.dp, bottom = 14.dp)) {
            CarePermission.entries.forEach { p ->
                row { RadioRow(permissionName(p), permissionInvite(p), p == c.permission) { env.scope.launch { env.repos.circle.setPermission(index, p).onSuccess { env.changed(); toaster.show(saved) } }; onDone() } }
            }
        }
        // Taking the access away also stops the alerts that person gets: ask once.
        if (asking) Body(s(R.string.revoke_ask), Modifier.padding(bottom = 10.dp))
        VButton(if (asking) s(R.string.revoke_yes) else s(R.string.caregiver_revoke), {
            if (!asking) asking = true else { env.scope.launch { env.repos.circle.revokeCaregiver(index).onSuccess { env.changed(); toaster.show(gone) } }; onDone() }
        }, variant = BtnVariant.Danger, full = true)
    }
}

/** "Convidar alguém": what they will see, and the exact message they will get. */
@Composable
private fun InviteScreen(onBack: () -> Unit) {
    val env = LocalEnv.current
    val context = LocalContext.current
    var permission by rememberSaveable { mutableStateOf(CarePermission.AlertsAndValues) }
    val code = rememberLoad(permission) { env.repos.circle.inviteCaregiver(permission) }
    val text = s(R.string.invite_share_text, env.ready.user.firstName, code.value?.code ?: "…")
    BackHandler { onBack() }
    Page(s(R.string.caregiver_invite), onBack, foot = {
        VButton(s(R.string.invite_share), {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
            runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
        }, enabled = code.value != null, full = true, icon = VoltikIcons.Send)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(s(R.string.invite_access), bold = true)
            VList { CarePermission.entries.forEach { p -> row { RadioRow(permissionName(p), permissionInvite(p), p == permission) { permission = p } } } }
            VCard {
                Display(s(R.string.invite_message), 18, Modifier.padding(bottom = 6.dp))
                Body(text)
            }
            Loaded(code) { Note(VoltikIcons.Clock, s(R.string.invite_valid, it.validHours)) }
        }
    }
}

/** "Subscrição": the company plan (the company never sees the values) and the individual plan. */
@Composable
fun SubscriptionScreen() {
    val env = LocalEnv.current
    val load = rememberLoad { env.repos.circle.subscription() }
    Page(s(R.string.profile_subscription), { env.back() }) {
        Loaded(load, soon = s(R.string.sub_soon)) { sub ->
            VCard(Modifier.padding(bottom = 14.dp)) {
                Tag(stringResource(if (sub.active) R.string.sub_active else R.string.sub_inactive))
                Display(sub.planName, 19, Modifier.padding(top = 10.dp, bottom = 4.dp))
                sub.sponsor?.let { Muted(stringResource(R.string.sub_offered_by, it), size = 16) }
            }
            Note(VoltikIcons.Shield, s(R.string.sub_note))
        }
    }
}
