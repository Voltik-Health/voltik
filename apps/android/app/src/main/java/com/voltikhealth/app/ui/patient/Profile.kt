package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PlanSource
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.domain.step
import com.voltikhealth.app.ui.auth.diabetesFull
import com.voltikhealth.app.ui.auth.therapyLabel
import com.voltikhealth.app.ui.caregiver.typedCode
import com.voltikhealth.app.ui.common.SignOutAndNotice
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.common.lookRows
import com.voltikhealth.app.ui.common.rememberCanNotify
import com.voltikhealth.app.ui.common.rememberContacts
import com.voltikhealth.app.ui.common.switchRow
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loadable
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.LocalUnits
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.OnOpen
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.TOO_MANY
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VListScope
import com.voltikhealth.app.ui.kit.glucoseNumber
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.glucoseUnit
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.CaregiversRoute
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.EmergencyRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonalDataRoute
import com.voltikhealth.app.ui.root.PlanRoute
import com.voltikhealth.app.ui.root.SubscriptionRoute
import com.voltikhealth.app.ui.root.TargetRoute
import com.voltikhealth.app.ui.root.WarningsRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

/** "Perfil": the person and the sensor first, then what protects them, then the app. */
@Composable
fun ProfileScreen() {
    val env = LocalEnv.current
    val contacts = rememberContacts()
    val team = rememberLoad(env.requests.version) { env.repos.circle.team() }
    val plan = rememberLoad(env.requests.version) { env.repos.circle.subscription() }
    val (devices, now) = rememberDevices()
    val t = env.thresholds
    Page(s(R.string.tab_profile), { env.back() }) {
        ProfileCard(
            env.ready.user.fullName, com.voltikhealth.app.domain.initialsOf(env.ready.user.fullName),
            listOfNotNull(env.patient?.diabetesType?.let { diabetesFull(it) }, env.patient?.therapy?.let { therapyLabel(it) }).joinToString("\n").replace(Regex(" (?=\\d)"), "\u00A0"), // "tipo 1" never splits
        )
        VList(Modifier.padding(top = 14.dp)) {
            personalRow(env)
            switchRow(env)
            row { Li(s(R.string.devices_title), devices.value?.let { sensorLine(it, now) }, lead = { LeadIcon(VoltikIcons.Sensor) }, onClick = { env.go(DevicesRoute) }) }
            row {
                Li(
                    s(R.string.profile_caregivers),
                    team.value?.let { if (it.size == 0) s(R.string.people_none) else if (it.size == 1) s(R.string.people_one) else s(R.string.people_many, it.size) } ?: soonText(team),
                    lead = { LeadIcon(VoltikIcons.Users) }, onClick = { env.go(CaregiversRoute) },
                )
            }
            // Who already follows someone does it from that profile, one line above.
            if (!env.isDemo && Role.Caregiver !in env.ready.roles) row { Li(s(R.string.join_title), s(R.string.join_with_code), lead = { LeadIcon(VoltikIcons.Heart) }, onClick = { env.go(JoinRoute()) }) }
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
            row { Li(s(R.string.profile_subscription), plan.value?.planName ?: soonText(plan), lead = { LeadIcon(VoltikIcons.Card) }, onClick = { env.go(SubscriptionRoute()) }) }
        }
        SignOutAndNotice()
    }
}

/** "Disponível em breve" only when the API does not have it yet, not while it loads. */
@Composable
private fun soonText(load: Loadable<*>): String? =
    if ((load.state as? Load.Failed)?.error is AppError.NotFound) s(R.string.soon_short) else null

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
    }) { DexcomNoAlerts(Modifier.padding(bottom = 14.dp)); LimitCards(lo, hi, (env.thresholds.criticalHigh - 5).coerceAtLeast(lo + 20)) { a, b -> lo = a; hi = b } }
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

/** "Subscrição": the plan in force, where it comes from, and the code of a company. The company never sees the values. */
@Composable
fun SubscriptionScreen(code: String? = null) {
    val env = LocalEnv.current
    val load = rememberLoad(env.requests.version) { env.repos.circle.subscription() }
    Page(s(R.string.profile_subscription), { env.back() }) {
        Loaded(load, soon = s(R.string.sub_soon)) { sub ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                VCard {
                    Tag(s(if (sub.active) R.string.sub_active else R.string.sub_inactive))
                    Display(sub.planName, 19, Modifier.padding(top = 10.dp, bottom = 4.dp))
                    if (sub.source == PlanSource.Company) sub.sponsor?.let { Muted(s(R.string.sub_offered_by, it), size = 16) }
                    if (sub.source != PlanSource.Free) sub.endsOn?.let { Muted(s(R.string.sub_until, fullDate(it)), size = 16) }
                }
                // Before the contract starts, after it ends or while it is suspended, the licence is there and does not count.
                if (sub.source != PlanSource.Company && sub.sponsor != null) Note(VoltikIcons.Info, s(if (sub.sponsorActive) R.string.sub_company_on else R.string.sub_company_off, sub.sponsor))
                if (sub.sponsor == null) CompanyCode(code)
                Note(VoltikIcons.Shield, s(R.string.sub_note))
            }
        }
    }
}

/** A company code has up to 30 letters, digits and dashes. */
const val COMPANY_CODE_MAX = 30

/** "Tem um código da empresa?". [first] was typed at sign-up: it is used once, as soon as this opens. */
@Composable
private fun CompanyCode(first: String?) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val done = s(R.string.sub_code_done)
    var code by rememberSaveable { mutableStateOf(first.orEmpty()) }
    var problem by remember { mutableStateOf<Throwable?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun use() {
        busy = true
        problem = null
        env.scope.launch {
            env.repos.circle.redeemCompanyCode(code).onSuccess { toaster.show(done); env.changed() }.onFailure { problem = it }
            busy = false
        }
    }
    OnOpen(!first.isNullOrBlank()) { use() }
    VCard {
        Display(s(R.string.sub_code_title), 19, Modifier.padding(bottom = 4.dp))
        Muted(s(R.string.sub_code_why), Modifier.padding(bottom = 14.dp), size = 16)
        Field(s(R.string.sub_code), code, { code = typedCode(it, COMPANY_CODE_MAX); problem = null }, placeholder = "MVALE-7Q4K", error = problem?.let { companyCodeProblem(it) })
        VButton(s(R.string.sub_code_use), { use() }, enabled = code.any { it.isLetterOrDigit() }, loading = busy, full = true)
    }
}

@Composable
private fun companyCodeProblem(e: Throwable): String = when {
    e is AppError.Rejected && e.code == "already_licensed" -> s(R.string.sub_code_already)
    e is AppError.Rejected && e.code == "code_unavailable" -> s(R.string.sub_code_unavailable)
    e is AppError.Rejected && e.status == TOO_MANY -> s(R.string.join_many)
    e is AppError.Rejected -> s(R.string.sub_code_wrong)
    e is AppError.Offline -> s(R.string.join_offline)
    else -> s(R.string.error_server_body)
}
