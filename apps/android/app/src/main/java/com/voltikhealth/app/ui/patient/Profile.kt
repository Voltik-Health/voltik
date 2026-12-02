package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.ui.auth.diabetesFull
import com.voltikhealth.app.ui.common.AccountBlock
import com.voltikhealth.app.ui.common.ProfileHead
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.ChoiceCard
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Estimate
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.StatusDot
import com.voltikhealth.app.ui.kit.Stepper
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VSwitch
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.root.CaregiversRoute
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.EmergencyRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonalDataRoute
import com.voltikhealth.app.ui.root.SubscriptionRoute
import com.voltikhealth.app.ui.root.TargetRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

@Composable
fun permissionName(p: CarePermission): String = stringResource(
    when (p) {
        CarePermission.AlertsOnly -> R.string.perm_alerts
        CarePermission.AlertsAndValues -> R.string.perm_alerts_values
        CarePermission.Full -> R.string.perm_full
    },
)

/** "Perfil" of the patient: the entries of the prototype, then account and app settings. */
@Composable
fun ProfileScreen() {
    val env = LocalEnv.current
    val data = rememberLoad { env.repos.circle.personalData() }
    val sos = rememberLoad { env.repos.circle.emergencyContacts() }
    val carers = rememberLoad { env.repos.circle.caregivers() }
    val sub = rememberLoad { env.repos.circle.subscription() }
    val t = env.thresholds
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.tab_profile)) { env.back() }
        ScrollBody {
            ProfileHead()
            val p = data.value
            val soon = stringResource(R.string.soon_short)
            VList {
                row {
                    Li(
                        stringResource(R.string.profile_personal),
                        p?.let { listOfNotNull(it.age?.let { a -> stringResource(R.string.age_years, a) }, it.occupation, it.diabetesType?.let { d -> diabetesFull(d) }).joinToString(" · ") } ?: "…",
                        lead = { LeadIcon(VoltikIcons.User) }, onClick = { env.go(PersonalDataRoute) },
                    )
                }
                row { Li(stringResource(R.string.profile_target), stringResource(R.string.range_text, t.targetMin, t.targetMax), lead = { LeadIcon(VoltikIcons.Target) }, onClick = { env.go(TargetRoute) }) }
                row {
                    Li(
                        stringResource(R.string.profile_sos),
                        sos.value?.firstOrNull()?.let { "${it.name} (${it.relation.lowercase()})" } ?: if (sos.value != null) stringResource(R.string.sos_none_short) else soon,
                        lead = { LeadIcon(VoltikIcons.Heart) }, onClick = { env.go(EmergencyRoute) },
                    )
                }
                row { Li(stringResource(R.string.profile_caregivers), carers.value?.let { stringResource(R.string.caregivers_count, it.size) } ?: soon, lead = { LeadIcon(VoltikIcons.Users) }, onClick = { env.go(CaregiversRoute) }) }
                row { Li(stringResource(R.string.profile_devices), stringResource(R.string.profile_devices_sub), lead = { LeadIcon(VoltikIcons.Sensor) }, onClick = { env.go(DevicesRoute) }) }
                row { Li(stringResource(R.string.profile_subscription), sub.value?.planName ?: soon, lead = { LeadIcon(VoltikIcons.Card) }, onClick = { env.go(SubscriptionRoute) }) }
            }
            AccountBlock()
        }
    }
}

/** "Dados pessoais": what the account and the patient profile say; account deletion. */
@Composable
fun PersonalDataScreen() {
    val env = LocalEnv.current
    val load = rememberLoad { env.repos.circle.personalData() }
    var confirm by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val failed = stringResource(R.string.error_server_title)
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_personal)) { env.back() }
        ScrollBody {
            Loaded(load) { p ->
                VList(Modifier.padding(bottom = 14.dp)) {
                    row { Li(stringResource(R.string.data_name), p.name) }
                    p.age?.let { row { Li(stringResource(R.string.data_age), stringResource(R.string.age_years, it)) } }
                    p.occupation?.let { row { Li(stringResource(R.string.data_job), it) } }
                    p.diabetesType?.let { row { Li(stringResource(R.string.field_diabetes_type), diabetesFull(it)) } }
                    p.company?.let { row { Li(stringResource(R.string.data_company), it) } }
                    row { Li(stringResource(R.string.profile_account), p.account) }
                }
                Note(VoltikIcons.Lock, stringResource(R.string.data_note), Modifier.padding(bottom = 14.dp))
                VButton(stringResource(R.string.delete_account), { confirm = true }, variant = BtnVariant.Danger, full = true, icon = VoltikIcons.Trash, loading = deleting)
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton({
                    confirm = false
                    deleting = true
                    scope.launch { env.root.deleteAccount().onFailure { toaster.show(failed) }; deleting = false }
                }) { Text(stringResource(R.string.delete_confirm), color = VoltikTheme.colors.low.fg) }
            },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "Intervalo alvo": the range agreed with the doctor, in steps of 5 mg/dL. */
@Composable
fun TargetScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var lo by rememberSaveable { mutableIntStateOf(env.thresholds.targetMin) }
    var hi by rememberSaveable { mutableIntStateOf(env.thresholds.targetMax) }
    var saving by remember { mutableStateOf(false) }
    val saved = stringResource(R.string.target_saved, lo, hi)
    val failed = stringResource(R.string.error_rejected_title)
    val unit = stringResource(R.string.unit_mgdl)
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_target)) { env.back() }
        ScrollBody {
            Body(stringResource(R.string.target_low), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
            Stepper("$lo", unit, { lo = (lo - 5).coerceAtLeast(60) }, { lo = (lo + 5).coerceAtMost(hi - 20) }, Modifier.padding(bottom = 14.dp))
            Body(stringResource(R.string.target_high), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
            val maxAllowed = (env.thresholds.criticalHigh - 5).coerceAtLeast(lo + 20)
            Stepper("$hi", unit, { hi = (hi - 5).coerceAtLeast(lo + 20) }, { hi = (hi + 5).coerceAtMost(maxAllowed) }, Modifier.padding(bottom = 14.dp))
            Note(VoltikIcons.Target, stringResource(R.string.target_note), Modifier.padding(bottom = 14.dp))
            VButton(stringResource(R.string.target_save), {
                saving = true
                scope.launch {
                    val current = env.thresholds
                    env.repos.account.updateThresholds(Thresholds(lo, hi, current.criticalLow, current.criticalHigh))
                        .onSuccess { env.root.patientUpdated(it); toaster.show(saved); env.back() }
                        .onFailure { toaster.show(failed) }
                    saving = false
                }
            }, full = true, loading = saving)
        }
    }
}

/** "Contactos de emergência": who gets an SMS, in this order, when a critical alert is not confirmed. */
@Composable
fun EmergencyScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad { env.repos.circle.emergencyContacts() }
    var adding by remember { mutableStateOf(false) }
    val removed = stringResource(R.string.sos_removed)
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_sos)) { env.back() }
        ScrollBody {
            Note(VoltikIcons.Bell, stringResource(R.string.sos_note), Modifier.padding(bottom = 14.dp))
            Loaded(load, soon = stringResource(R.string.circle_soon)) { list ->
                VList(Modifier.padding(bottom = 14.dp), empty = { ListEmpty(stringResource(R.string.sos_empty)) }) {
                    list.forEachIndexed { i, c ->
                        row {
                            Li("${i + 1}. ${c.name}", "${c.relation} · ${c.phone}", below = true) {
                                if (i > 0) VButton(stringResource(R.string.sos_up), { scope.launch { env.repos.circle.moveEmergencyContactUp(i).onSuccess { load.reload() } } }, variant = BtnVariant.Soft, small = true)
                                VButton(stringResource(R.string.action_remove), {
                                    scope.launch { env.repos.circle.removeEmergencyContact(i).onSuccess { toaster.show(removed.format(c.name)); load.reload() } }
                                }, variant = BtnVariant.Danger, small = true)
                            }
                        }
                    }
                }
                VButton(stringResource(R.string.sos_add), { adding = true }, full = true, icon = VoltikIcons.Plus)
            }
        }
    }
    if (adding) AddContactSheet(onDone = { adding = false; load.reload() }, onDismiss = { adding = false })
}

@Composable
private fun AddContactSheet(onDone: () -> Unit, onDismiss: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val relations = listOf(stringResource(R.string.rel_child), stringResource(R.string.rel_spouse), stringResource(R.string.rel_sibling), stringResource(R.string.rel_neighbour), stringResource(R.string.rel_colleague))
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var relation by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    val added = stringResource(R.string.sos_added)
    Sheet(onDismiss, stringResource(R.string.sos_add_title)) {
        Field(stringResource(R.string.data_name), name, { name = it.take(80) })
        Body(stringResource(R.string.sos_relation), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
        Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            relations.forEachIndexed { i, r -> ChoiceCard(i == relation, { relation = i }) { Body(r, size = 17, bold = true) } }
        }
        Field(stringResource(R.string.sos_phone), phone, { phone = it.take(20) }, placeholder = "+351 9…", keyboard = KeyboardType.Phone)
        if (error) Note(VoltikIcons.Warn, stringResource(R.string.sos_error), Modifier.padding(bottom = 14.dp), risk = true)
        VButton(stringResource(R.string.sos_save), {
            if (name.isBlank() || phone.isBlank()) { error = true; return@VButton }
            scope.launch {
                env.repos.circle.addEmergencyContact(EmergencyContact(name.trim(), relations[relation], phone.trim()))
                    .onSuccess { toaster.show(added); onDone() }
            }
        }, full = true)
    }
}

/** "Cuidadores": who can see the data, with what access; invite with a code. */
@Composable
fun CaregiversScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad { env.repos.circle.caregivers() }
    var inviting by remember { mutableStateOf(false) }
    val revoked = stringResource(R.string.caregiver_revoked)
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_caregivers)) { env.back() }
        ScrollBody {
            Note(VoltikIcons.Lock, stringResource(R.string.caregivers_note), Modifier.padding(bottom = 14.dp))
            Loaded(load, soon = stringResource(R.string.circle_soon)) { list ->
                VList(Modifier.padding(bottom = 14.dp), empty = { ListEmpty(stringResource(R.string.caregivers_empty)) }) {
                    list.forEachIndexed { i, c ->
                        row {
                            Li(c.name, "${c.relation} · ${permissionName(c.permission)}", lead = { Avatar(initialsOf(c.name), 40.dp) }, below = true) {
                                VButton(stringResource(R.string.caregiver_revoke), {
                                    scope.launch { env.repos.circle.revokeCaregiver(i).onSuccess { toaster.show(revoked.format(c.name)); load.reload() } }
                                }, variant = BtnVariant.Danger, small = true)
                            }
                        }
                    }
                }
                VButton(stringResource(R.string.caregiver_invite), { inviting = true }, full = true, icon = VoltikIcons.Plus)
            }
        }
    }
    if (inviting) InviteSheet { inviting = false }
}

@Composable
private fun InviteSheet(onDismiss: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var permission by rememberSaveable { mutableStateOf(CarePermission.AlertsAndValues) }
    val code = rememberLoad(permission) { env.repos.circle.inviteCaregiver(permission) }
    val shared = stringResource(R.string.invite_shared)
    val context = androidx.compose.ui.platform.LocalContext.current
    val shareText = stringResource(R.string.invite_share_text, code.value?.code ?: "")
    Sheet(onDismiss, stringResource(R.string.invite_title)) {
        Muted(stringResource(R.string.invite_body), size = 16)
        Loaded(code) { c ->
            Estimate(c.code, stringResource(R.string.invite_valid, c.validHours), letterSpacing = true)
        }
        Body(stringResource(R.string.invite_access), Modifier.padding(bottom = 6.dp), size = 16, bold = true)
        Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CarePermission.entries.forEach { p -> ChoiceCard(p == permission, { permission = p }) { Body(permissionName(p), size = 17, bold = true) } }
        }
        VButton(stringResource(R.string.invite_share), {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, shareText)
            runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
            toaster.show(shared)
        }, full = true, icon = VoltikIcons.Share)
    }
}

/** "Dispositivos": the sensor and the watch, and what the watch shares. */
@Composable
fun DevicesScreen() {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val devices = rememberLoad { env.repos.devices.devices() }
    val shared = rememberLoad { env.repos.devices.shared() }
    val searching = stringResource(R.string.devices_searching)
    val now = env.clock.instant()
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_devices)) { env.back() }
        ScrollBody {
            Loaded(devices) { list ->
                VList(Modifier.padding(bottom = 4.dp), empty = { ListEmpty(stringResource(R.string.devices_empty)) }) {
                    list.forEach { d ->
                        row {
                            val ok = d.status == DeviceStatus.Active
                            val title = when (d.kind) {
                                DeviceKind.CgmSensor -> stringResource(R.string.device_sensor)
                                DeviceKind.Smartwatch, DeviceKind.Smartband -> stringResource(R.string.device_watch)
                                DeviceKind.Glucometer -> stringResource(R.string.device_meter)
                                DeviceKind.Unknown -> d.model
                            }
                            val sub = when (d.kind) {
                                DeviceKind.CgmSensor -> d.lastSyncedAt?.let { stringResource(R.string.device_sensor_sub, ago(it, now)) } ?: d.model
                                DeviceKind.Smartwatch, DeviceKind.Smartband -> stringResource(R.string.device_watch_sub)
                                else -> d.model
                            }
                            Li(title, sub, lead = { StatusDot(if (ok) c.inRange.dot else c.low.dot) }) {
                                Chip(stringResource(if (ok) R.string.device_connected else R.string.device_disconnected), if (ok) ChipKind.Ok else ChipKind.Risk, compact = true)
                            }
                        }
                    }
                }
            }
            val toggles = shared.value
            if (toggles != null) {
                Sect(stringResource(R.string.devices_shared))
                VList(Modifier.padding(bottom = 14.dp)) {
                    toggles.forEach { t ->
                        row {
                            Li(t.label) {
                                VSwitch(t.on, { on -> scope.launch { env.repos.devices.setShared(t.key, on).onSuccess { shared.reload() } } }, t.label)
                            }
                        }
                    }
                }
            } else androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 10.dp))
            VButton(stringResource(R.string.devices_add), { toaster.show(searching) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Bt)
        }
    }
}

/** "Subscrição": the company plan (the company never sees the values) and the individual plan. */
@Composable
fun SubscriptionScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val load = rememberLoad { env.repos.circle.subscription() }
    val individual = stringResource(R.string.sub_individual_toast)
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_subscription)) { env.back() }
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.sub_soon)) { s ->
                VCard(Modifier.padding(bottom = 14.dp)) {
                    Tag(stringResource(if (s.active) R.string.sub_active else R.string.sub_inactive))
                    Display(s.planName, 19, Modifier.padding(top = 10.dp, bottom = 4.dp))
                    s.sponsor?.let { Muted(stringResource(R.string.sub_offered_by, it), size = 16) }
                }
                Note(VoltikIcons.Shield, stringResource(R.string.sub_note), Modifier.padding(bottom = 14.dp))
                VCard {
                    Display(stringResource(R.string.sub_individual), 19, Modifier.padding(bottom = 4.dp))
                    Muted(stringResource(R.string.sub_individual_body), Modifier.padding(bottom = 12.dp), size = 16)
                    VButton(stringResource(R.string.sub_individual_see), { toaster.show(individual) }, variant = BtnVariant.Soft, full = true)
                }
            }
        }
    }
}
