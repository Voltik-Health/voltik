package com.voltikhealth.app.ui.patient

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.CareClinician
import com.voltikhealth.app.domain.CareInvite
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.RELATIONS
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.domain.spacedCode
import com.voltikhealth.app.domain.tr
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.dayAndTime
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.LocalEnv
import kotlinx.coroutines.launch

/** What each access lets the person see, in plain words. */
@Composable
private fun permissionName(p: CarePermission): String = when (p) {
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

/** Why something about the team did not work; the lists load again, because it may have changed meanwhile. */
private fun failure(e: Throwable): Int = if (e is AppError.Offline) R.string.error_offline_title else R.string.action_failed

/** "Quem vê os meus dados": what each person sees, in words; change it or take it away at any time. */
@Composable
fun CaregiversScreen() {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) { env.repos.circle.team() }
    val invites = rememberLoad(env.requests.version) { env.repos.circle.invites() }
    var inviting by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf<String?>(null) }
    var ending by remember { mutableStateOf<CareClinician?>(null) }
    if (inviting) { InviteScreen { inviting = false }; return }
    Page(s(R.string.profile_caregivers), { env.back() }, foot = if (load.value == null) null else ({
        VButton(s(R.string.caregiver_invite), { inviting = true }, full = true, icon = VoltikIcons.Plus)
    })) {
        Loaded(load, soon = s(R.string.circle_soon)) { team ->
            val waiting = invites.value.orEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (team.size == 0) VCard { EmptyState(s(R.string.caregivers_empty), s(R.string.caregivers_empty_sub), icon = VoltikIcons.Users) }
                if (team.caregivers.isNotEmpty() && team.clinicians.isNotEmpty()) Sect(s(R.string.team_caregivers), top = 0.dp)
                team.caregivers.forEach { c ->
                    VCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(initialsOf(c.name), 46.dp)
                            Column(Modifier.weight(1f)) { Body(c.name, bold = true); if (c.relation.isNotEmpty()) Muted(c.relation) }
                            VButton(s(R.string.change), { changing = c.id }, variant = BtnVariant.Ghost, small = true)
                        }
                        Body(permissionSees(c.permission), Modifier.padding(top = 8.dp))
                    }
                }
                if (team.clinicians.isNotEmpty()) Sect(s(R.string.team_clinicians), top = if (team.caregivers.isEmpty()) 0.dp else 10.dp)
                team.clinicians.forEach { c ->
                    VCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(initialsOf(c.name), 46.dp, navy = true)
                            Column(Modifier.weight(1f)) { Body(c.name, bold = true); Muted(listOfNotNull(c.specialty, c.institution).joinToString(", ")) }
                        }
                        Body(s(R.string.sees_all), Modifier.padding(top = 8.dp))
                        Muted(s(R.string.clinician_since, fullDate(c.since)), Modifier.padding(top = 2.dp))
                        VButton(s(R.string.clinician_end), { ending = c }, Modifier.padding(top = 4.dp), variant = BtnVariant.Ghost, small = true)
                    }
                }
                if (waiting.isNotEmpty()) Sect(s(R.string.team_invites), top = 10.dp)
                waiting.forEach { key(it.id) { InviteCard(it) } }
                if (invites.state is Load.Failed) Note(VoltikIcons.Info, s(R.string.team_invites_failed))
            }
        }
    }
    changing?.let { id -> load.value?.caregivers?.firstOrNull { it.id == id } }?.let { key(it.id) { ChangeAccess(it) { changing = null } } }
    ending?.let { EndFollowUp(it) { ending = null } }
}

/** A code still to be used: whoever has it could see the data, so it can be cancelled. */
@Composable
private fun InviteCard(i: CareInvite) {
    val env = LocalEnv.current
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    val text = inviteText(i)
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    VCard {
        Display(spacedCode(i.code), 24)
        val what = if (i.kind == InviteKind.Professional) s(R.string.invite_kind_pro) else listOfNotNull(i.relation.ifEmpty { null }, i.permission?.let { permissionName(it) }).joinToString(", ")
        Body(what, Modifier.padding(top = 4.dp))
        Muted(s(R.string.invite_until, dayAndTime(i.expiresAt)))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton(s(R.string.invite_share), { send(context, text) }, Modifier.weight(1.6f), variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Send)
            VButton(s(R.string.action_cancel), { asking = true }, Modifier.weight(1f), variant = BtnVariant.Ghost, small = true, loading = busy)
        }
    }
    // The person may be about to type it: only a new invitation undoes this.
    if (asking) AskDialog(s(R.string.invite_cancel_ask), s(R.string.invite_cancel_body, spacedCode(i.code)), { asking = false }) {
        VButton(s(R.string.invite_cancel_yes), {
            asking = false
            busy = true
            env.scope.launch {
                env.repos.circle.cancelInvite(i.id)
                    .onSuccess { toaster.show(res.getString(R.string.invite_cancelled)) }
                    // Someone used it a moment ago: the list says who.
                    .onFailure { toaster.show(res.getString(if (it is AppError.Rejected) R.string.invite_used else failure(it))) }
                env.changed()
                busy = false
            }
        }, variant = BtnVariant.Danger, full = true)
        VButton(s(R.string.not_now), { asking = false }, variant = BtnVariant.Soft, full = true)
    }
}

@Composable
private fun ChangeAccess(c: Caregiver, onDone: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    var asking by remember { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    fun tell(result: Result<Unit>, done: String) {
        result.onSuccess { toaster.show(done) }.onFailure { toaster.show(res.getString(failure(it))) }
        env.changed()
    }
    Sheet(onDone, c.name) {
        VList(Modifier.padding(top = 6.dp, bottom = 14.dp)) {
            CarePermission.entries.forEach { p ->
                row { RadioRow(permissionName(p), permissionInvite(p), p == c.permission) { if (p != c.permission) env.scope.launch { tell(env.repos.circle.setPermission(c.id, p), res.getString(R.string.changes_saved)) }; onDone() } }
            }
        }
        VButton(s(R.string.caregiver_revoke), { asking = true }, variant = BtnVariant.Danger, full = true)
    }
    // Taking the access away also stops the alerts that person gets. The question is in another place, so that a second tap does not answer it.
    if (asking) AskDialog(s(R.string.revoke_title, c.name), s(R.string.revoke_ask), { asking = false }) {
        Field(s(R.string.revoke_reason), reason, { reason = it.take(255) }, hint = s(R.string.revoke_reason_hint), lines = 3)
        VButton(s(R.string.revoke_yes), {
            env.scope.launch { tell(env.repos.circle.revokeCaregiver(c.id, reason), res.getString(R.string.caregiver_revoked, c.name)) }
            onDone()
        }, variant = BtnVariant.Danger, full = true)
        VButton(s(R.string.not_now), { asking = false }, variant = BtnVariant.Soft, full = true)
    }
}

@Composable
private fun EndFollowUp(c: CareClinician, onDone: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    AskDialog(s(R.string.clinician_end_ask, c.name), s(R.string.clinician_end_body), onDone) {
        VButton(s(R.string.clinician_end_yes), {
            env.scope.launch {
                env.repos.circle.endFollowUp(c.id).onSuccess { toaster.show(res.getString(R.string.caregiver_revoked, c.name)) }.onFailure { toaster.show(res.getString(failure(it))) }
                env.changed()
            }
            onDone()
        }, variant = BtnVariant.Danger, full = true)
        VButton(s(R.string.not_now), onDone, variant = BtnVariant.Soft, full = true)
    }
}

/** The message with the code, for who receives it to know what to do. */
@Composable
private fun inviteText(i: CareInvite): String =
    s(if (i.kind == InviteKind.Professional) R.string.invite_share_text_pro else R.string.invite_share_text, LocalEnv.current.ready.user.firstName, spacedCode(i.code))

private fun send(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(intent, null)) }
}

/** "Convidar alguém": who, what they will see and, once there is a code, the exact message they will get. */
@Composable
private fun InviteScreen(onBack: () -> Unit) {
    val env = LocalEnv.current
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val res = LocalResources.current
    var kind by rememberSaveable { mutableStateOf(InviteKind.Caregiver) }
    var relation by rememberSaveable { mutableIntStateOf(-1) }
    var permission by rememberSaveable { mutableStateOf(CarePermission.AlertsAndValues) }
    var made by remember { mutableStateOf<CareInvite?>(null) }
    var busy by remember { mutableStateOf(false) }
    val text = made?.let { inviteText(it) }
    BackHandler { onBack() }
    Page(s(R.string.caregiver_invite), onBack, foot = {
        if (text != null) VButton(s(R.string.invite_share), { send(context, text) }, full = true, icon = VoltikIcons.Send)
        // A code lets whoever has it see the data: there is one only when it is asked for.
        else VButton(s(R.string.invite_create), {
            busy = true
            env.scope.launch {
                env.repos.circle.invite(kind, permission.takeIf { kind == InviteKind.Caregiver }, RELATIONS.getOrNull(relation)?.let { tr(it.first, it.second) }.orEmpty())
                    .onSuccess { made = it; env.changed() }
                    .onFailure { toaster.show(res.getString(if (it is AppError.Rejected && it.code == "invite_limit_reached") R.string.invite_limit else failure(it))) }
                busy = false
            }
        }, loading = busy, full = true)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val invite = made
            if (invite != null && text != null) {
                VCard {
                    Muted(s(R.string.invite_code))
                    Display(spacedCode(invite.code), 34, Modifier.padding(top = 2.dp))
                }
                Note(VoltikIcons.Clock, s(R.string.invite_until_once, dayAndTime(invite.expiresAt)))
                VCard {
                    Display(s(R.string.invite_message), 18, Modifier.padding(bottom = 6.dp))
                    Body(text)
                }
                return@Column
            }
            Body(s(R.string.invite_who), bold = true)
            VList {
                row { RadioRow(s(R.string.invite_kind_family), s(R.string.invite_kind_family_sub), kind == InviteKind.Caregiver) { kind = InviteKind.Caregiver } }
                row { RadioRow(s(R.string.invite_kind_pro), s(R.string.invite_kind_pro_sub), kind == InviteKind.Professional) { kind = InviteKind.Professional } }
            }
            if (kind == InviteKind.Caregiver) {
                Body(s(R.string.sos_relation), bold = true)
                PickChips(RELATIONS.map { tr(it.first, it.second) }, relation.takeIf { it >= 0 }) { relation = it }
                Body(s(R.string.invite_access), bold = true)
                VList { CarePermission.entries.forEach { p -> row { RadioRow(permissionName(p), permissionInvite(p), p == permission) { permission = p } } } }
            } else Note(VoltikIcons.Shield, s(R.string.sees_all))
        }
    }
}
