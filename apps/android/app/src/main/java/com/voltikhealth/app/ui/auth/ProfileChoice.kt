package com.voltikhealth.app.ui.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.ui.caregiver.INVITE_LENGTH
import com.voltikhealth.app.ui.caregiver.INVITE_MAX
import com.voltikhealth.app.ui.caregiver.JoinViewModel
import com.voltikhealth.app.ui.caregiver.codeProblem
import com.voltikhealth.app.ui.caregiver.typedCode
import com.voltikhealth.app.ui.common.roleOpens
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.OnOpen
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.SignupChoice
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

/** Where a health professional sends the licence, as on the website. */
internal const val VOLTIK_EMAIL = "voltik.startup@gmail.com"

/**
 * An account with nothing to open yet: "Como vai usar a Voltik?". Someone with diabetes goes on
 * to the questions, a caregiver types the code they were sent, and a professional is told how the
 * profile is activated. [start] is what "Criar conta" already said: its code is used at once.
 * [lost]: they followed someone until now, and no longer do.
 */
@Composable
fun ChooseProfileScreen(
    user: User,
    start: SignupChoice?,
    lost: Boolean,
    onPatient: () -> Unit,
    onCode: suspend (String) -> Result<JoinedPatient>,
    onCheck: suspend () -> Result<Boolean>,
    onSignOut: () -> Unit,
) {
    var role by rememberSaveable { mutableStateOf(start?.role ?: Role.Caregiver.takeIf { lost }) }
    // What is under each answer stays when another one is tried: a code is neither lost nor used by itself again.
    val answers = rememberSaveableStateHolder()
    FirstPage {
        Display(s(R.string.onboarding_hello, user.firstName), 28, Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
        Body(s(R.string.register_subtitle), Modifier.padding(bottom = 14.dp), size = 18)
        if (lost) Note(VoltikIcons.Info, s(R.string.choose_no_one), Modifier.padding(bottom = 14.dp))
        // Company managers and administrators: their work is on the web portal.
        if (user.profileTypes.isNotEmpty()) Note(VoltikIcons.Info, s(R.string.choose_web), Modifier.padding(bottom = 14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 18.dp)) {
            Role.entries.forEach { r -> RoleCard(r, role == r) { role = r } }
        }
        role?.let { r ->
            answers.SaveableStateProvider(r.name) {
                when (r) {
                    Role.Patient -> VButton(s(R.string.action_continue), onPatient, full = true)
                    Role.Caregiver -> FirstCode(user.id, start?.takeIf { it.role == Role.Caregiver }?.code.orEmpty(), onCode, onCheck)
                    Role.Professional -> Activation(user, onCheck)
                }
            }
        }
        VButton(s(R.string.action_sign_out), onSignOut, Modifier.padding(top = 14.dp), variant = BtnVariant.Ghost, full = true, icon = VoltikIcons.Logout)
    }
}

/** The code of the person to follow. [first] was typed at sign-up: it is used once, as soon as this opens. */
@Composable
private fun FirstCode(account: String, first: String, onCode: suspend (String) -> Result<JoinedPatient>, onCheck: suspend () -> Result<Boolean>) {
    val toaster = LocalToaster.current
    val res = LocalResources.current
    // The activity keeps it after this page is gone, so each account has its own, and starts it again.
    val use = viewModel<JoinViewModel>(key = "join-$account")
    var code by rememberSaveable { mutableStateOf(first) }
    fun join() = use.join(code, onCode, onCheck)
    OnOpen(true) { if (first.isNotBlank()) join() else use.clear() }
    LaunchedEffect(use.joined) { use.joined?.let { use.clear(); toaster.show(res.getString(R.string.join_done_name, it.name)) } }
    Field(s(R.string.join_code), code, { code = typedCode(it, INVITE_MAX); use.clear() }, placeholder = "K7MQ 2XRP", hint = s(R.string.join_nocode_body), error = use.problem?.let { codeProblem(it) })
    VButton(s(R.string.action_continue), { join() }, enabled = code.count { it.isLetterOrDigit() } >= INVITE_LENGTH, loading = use.busy, full = true)
    Legal(s(R.string.choose_legal))
}

/** A professional never activates the profile: the Voltik team does, once the licence is confirmed (UC039). */
@Composable
private fun Activation(user: User, onCheck: suspend () -> Result<Boolean>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subject = s(R.string.pro_email_subject)
    val fields = s(R.string.pro_email_body, user.fullName, user.email.orEmpty())
    val notYet = s(R.string.pro_not_yet)
    val offline = s(R.string.error_offline_body)
    val failed = s(R.string.error_server_body)
    val noMail = s(R.string.pro_no_mail, VOLTIK_EMAIL)
    var answer by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Note(VoltikIcons.Shield, s(R.string.pro_activation, VOLTIK_EMAIL), Modifier.padding(bottom = 14.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VButton(s(R.string.pro_write), { if (!context.writeTo(VOLTIK_EMAIL, subject, fields)) answer = noMail }, icon = VoltikIcons.Send, full = true)
        VButton(s(R.string.pro_check), {
            busy = true
            answer = null
            scope.launch {
                onCheck().onSuccess { active -> if (!active) answer = notYet }.onFailure { answer = if (it is AppError.Offline) offline else failed }
                busy = false
            }
        }, variant = BtnVariant.Soft, loading = busy, full = true)
        answer?.let { Note(VoltikIcons.Info, it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    Legal(s(R.string.choose_legal))
}

/** Opens the person's own mail app with the message started; false when the phone has none. */
private fun Context.writeTo(address: String, subject: String, body: String): Boolean = runCatching {
    startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$address?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}".toUri()))
}.isSuccess

/** Several profiles and none chosen on this phone yet: what to open (UC007). The choice stays for the next time. */
@Composable
fun PickRoleScreen(firstName: String, roles: List<Role>, onPick: (Role) -> Unit) = FirstPage {
    Display(s(R.string.onboarding_hello, firstName), 28, Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
    Body(s(R.string.pick_title), Modifier.padding(bottom = 14.dp), size = 18)
    VList { roles.forEach { r -> row { Li(roleOpens(r), roleName(r), lead = { LeadIcon(roleIcon(r)) }, onClick = { onPick(r) }) } } }
    Muted(s(R.string.pick_note), Modifier.padding(top = 12.dp, start = 4.dp))
}

/** A page before the app has a bottom bar, like the ones of the sign-in. */
@Composable
private fun FirstPage(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().background(VoltikTheme.colors.background).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        content()
        Gap(24.dp)
    }
}
