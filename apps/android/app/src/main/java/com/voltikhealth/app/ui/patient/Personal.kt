package com.voltikhealth.app.ui.patient

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.Gender
import com.voltikhealth.app.domain.HeightUnit
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.WeightUnit
import com.voltikhealth.app.domain.feetText
import com.voltikhealth.app.domain.text
import com.voltikhealth.app.ui.auth.diabetesLabel
import com.voltikhealth.app.ui.auth.therapyLabel
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.FieldError
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.LocalUnits
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VListScope
import com.voltikhealth.app.ui.kit.currentLocale
import com.voltikhealth.app.ui.kit.dateLocale
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PersonalFieldRoute
import com.voltikhealth.app.ui.root.accountOf
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * "Dados pessoais": everything Voltik knows about the person, in a list that is easy to read.
 * Touching a line changes only that, on a screen of its own. Deleting the account comes last.
 */
@Composable
fun PersonalDataScreen() {
    val env = LocalEnv.current
    val user = accountOf(env.ready)
    val p = env.patient
    val company = if (p != null) rememberLoad { env.repos.circle.personalData() }.value?.company else null
    Page(s(R.string.profile_personal), { env.back() }) {
        Body(s(R.string.data_intro), Modifier.padding(bottom = 12.dp), color = VoltikTheme.colors.textSecondary)
        VList {
            field(PersonalField.Name, user.fullName)
            field(PersonalField.Phone, user.phone?.let(::showPhone))
        }
        if (p != null) {
            Sect(s(R.string.data_about))
            VList {
                field(PersonalField.Birth) { s(R.string.birth_and_age, fullDate(p.birthDate), yearsOld(p.birthDate, env.today)) }
                field(PersonalField.Gender) { p.gender?.let { genderLabel(it) } }
                field(PersonalField.Job, p.occupation)
                field(PersonalField.Weight) { p.weightKg?.let { "${showWeight(it, decimalComma(), env.prefs.units.weight)} ${env.prefs.units.weight.label}" } }
                field(PersonalField.Height) { p.heightCm?.let { if (env.prefs.units.height == com.voltikhealth.app.domain.HeightUnit.Cm) "$it cm" else com.voltikhealth.app.domain.feetText(it) } }
            }
            Sect(s(R.string.data_diabetes))
            VList(Modifier.padding(bottom = 12.dp)) {
                field(PersonalField.Diabetes) { p.diabetesType?.let { diabetesLabel(it) } }
                field(PersonalField.Therapy) { p.therapy?.let { therapyLabel(it) } }
            }
            Note(VoltikIcons.Info, s(R.string.data_no_effect))
        }
        Sect(s(R.string.data_account))
        VList(Modifier.padding(bottom = 10.dp)) {
            user.email?.let { row { DataRow(s(R.string.data_google), it) } }
            company?.let { row { DataRow(s(R.string.data_company), it) } }
        }
        Muted(
            s(R.string.data_google_note) +
                if (company != null) " " + s(R.string.data_company_note) else "",
        )
        DeleteAccount()
    }
}

private fun VListScope.field(field: PersonalField, value: String?) = field(field) { value }

private fun VListScope.field(field: PersonalField, value: @Composable () -> String?) = row {
    val env = LocalEnv.current
    DataRow(fieldName(field), value()) { env.go(PersonalFieldRoute(field.name)) }
}

/** What it is, small, and what it says, large. */
@Composable
private fun DataRow(label: String, value: String?, onClick: (() -> Unit)? = null) {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { })
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Muted(label)
            if (value != null) Body(value, size = 18, bold = true) else Body(s(R.string.data_missing), size = 18, color = c.interactive)
        }
        if (onClick != null) Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
    }
}

@Composable
private fun DeleteAccount() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var asking by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val failed = s(R.string.delete_failed)
    Sect(s(R.string.delete_account), top = 40.dp)
    Muted(s(R.string.delete_short), Modifier.padding(bottom = 12.dp), size = 16)
    VButton(s(R.string.delete_account), { asking = true }, variant = BtnVariant.Danger, full = true, icon = VoltikIcons.Trash, loading = deleting)
    if (asking) AskDialog(s(R.string.delete_title), s(R.string.delete_body), { asking = false }) {
        VButton(s(R.string.delete_confirm), {
            asking = false
            deleting = true
            env.scope.launch { env.root.deleteAccount().onFailure { toaster.show(failed) }; deleting = false }
        }, variant = BtnVariant.Danger, full = true)
        VButton(s(R.string.action_cancel), { asking = false }, variant = BtnVariant.Soft, full = true)
    }
}

/** One thing of the personal details: the field, its rule in words and "Guardar". */
@Composable
fun PersonalFieldScreen(field: PersonalField) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val user = accountOf(env.ready)
    val patient = env.patient
    val units = env.prefs.units
    val before = draftOf(field, user, patient, decimalComma(), units)
    var draft by rememberSaveable { mutableStateOf(before) }
    var problem by rememberSaveable { mutableStateOf<FieldProblem?>(null) }
    var failure by remember { mutableStateOf<Throwable?>(null) }
    var saving by remember { mutableStateOf(false) }
    val saved = s(R.string.changes_saved)
    val leave = rememberLeave(dirty = draft.trim() != before.trim(), busy = saving) { env.back() }

    fun save() {
        if (saving) return
        failure = null
        when (val r = checkDraft(field, draft, user, patient, env.today, units)) {
            is Checked.Wrong -> problem = r.why
            is Checked.Ok -> {
                saving = true
                env.scope.launch {
                    env.repos.account.updateProfile(user, patient, r.edit)
                        .onSuccess { (u, p) ->
                            env.root.profileUpdated(u, p)
                            toaster.show(saved)
                            // An alert may have opened another screen meanwhile: that one stays.
                            if (env.nav.currentDestination?.hasRoute<PersonalFieldRoute>() == true) env.back()
                        }
                        .onFailure { failure = it }
                    saving = false
                }
            }
        }
    }
    fun type(text: String) { draft = text; problem = null; failure = null }

    Page(fieldName(field), leave, foot = {
        failure?.let {
            Note(VoltikIcons.Warn, failureText(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, risk = true)
        }
        VButton(s(R.string.action_save), ::save, full = true, loading = saving)
    }) {
        val error = problem?.let { problemText(it) }
        when (field) {
            PersonalField.Name -> Field(
                s(R.string.name_label), draft, { type(it.take(NAME_MAX)) }, error = error, onDone = ::save,
                hint = s(R.string.name_hint),
            )
            PersonalField.Phone -> Field(
                s(R.string.phone_label), draft, { type(it.take(24)) }, placeholder = "912 345 678", keyboard = KeyboardType.Phone, error = error, onDone = ::save,
                hint = s(R.string.phone_hint),
            )
            PersonalField.Birth -> BirthFields(draft, error, ::type, ::save)
            PersonalField.Gender -> Choices(Gender.entries.map { it.name to genderLabel(it) }, draft, ::type)
            PersonalField.Job -> Field(
                s(R.string.job_label), draft, { type(it.take(JOB_MAX)) }, placeholder = s(R.string.field_occupation_hint), error = error, onDone = ::save,
                hint = s(R.string.blank_ok),
            )
            PersonalField.Diabetes -> {
                Choices(DiabetesType.entries.map { it.name to diabetesLabel(it) }, draft, ::type)
                error?.let { com.voltikhealth.app.ui.kit.FieldError(it, Modifier.padding(top = 12.dp)) }
                NoEffect(s(R.string.type_no_effect))
            }
            PersonalField.Therapy -> {
                Choices(Therapy.entries.map { it.name to therapyLabel(it) } + ("" to s(R.string.prefer_not)), draft, ::type)
                NoEffect(s(R.string.therapy_no_effect))
            }
            PersonalField.Weight -> Field(
                if (units.weight == com.voltikhealth.app.domain.WeightUnit.Kg) s(R.string.weight_label) else s(R.string.weight_label_lb), draft, { v -> type(v.filter { it.isDigit() || it == ',' || it == '.' }.take(6)) },
                placeholder = if (units.weight == com.voltikhealth.app.domain.WeightUnit.Kg) s(R.string.weight_example) else "160", keyboard = KeyboardType.Decimal, error = error, onDone = ::save, hint = s(R.string.blank_ok),
            )
            PersonalField.Height -> if (units.height == com.voltikhealth.app.domain.HeightUnit.FtIn) FeetFields(draft, error, ::type, ::save) else Field(
                s(R.string.height_label), draft, { v -> type(v.filter { it.isDigit() || it == ',' || it == '.' }.take(5)) },
                placeholder = "172", keyboard = KeyboardType.Decimal, error = error, onDone = ::save, hint = s(R.string.blank_ok),
            )
        }
        // The rules of the type come first for the other choices too (see checkDraft).
        if (field == PersonalField.Gender || field == PersonalField.Therapy) error?.let { com.voltikhealth.app.ui.kit.FieldError(it, Modifier.padding(top = 12.dp)) }
    }
}

@Composable
private fun NoEffect(text: String) = Note(VoltikIcons.Info, text, Modifier.padding(top = 14.dp))

@Composable
private fun Choices(options: List<Pair<String, String>>, chosen: String, onChoose: (String) -> Unit) =
    VList { options.forEach { (key, label) -> row { RadioRow(label, selected = key == chosen) { onChoose(key) } } } }

/** Feet and inches, side by side. The draft is "5/8". */
@Composable
private fun FeetFields(draft: String, error: String?, onType: (String) -> Unit, onDone: () -> Unit) {
    val parts = draft.split('/').let { p -> List(2) { p.getOrElse(it) { "" } } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(s(R.string.height_ft), parts[0], { v -> onType(v.filter(Char::isDigit).take(1) + "/" + parts[1]) }, Modifier.weight(1f), placeholder = "5", keyboard = KeyboardType.Number, error = if (error != null) "" else null, onDone = onDone)
        Field(s(R.string.height_in), parts[1], { v -> onType(parts[0] + "/" + v.filter(Char::isDigit).take(2)) }, Modifier.weight(1f), placeholder = "8", keyboard = KeyboardType.Number, error = if (error != null) "" else null, onDone = onDone)
    }
    if (error != null) com.voltikhealth.app.ui.kit.FieldError(error)
    else Muted(s(R.string.blank_ok))
}

/** Day, month and year as numbers: much faster than a calendar for someone born in 1952. */
@Composable
private fun BirthFields(draft: String, error: String?, onType: (String) -> Unit, onDone: () -> Unit) {
    val env = LocalEnv.current
    val parts = draft.split('/').let { p -> List(3) { p.getOrElse(it) { "" } } }
    fun set(i: Int, v: String, max: Int) = onType(parts.toMutableList().also { it[i] = v.filter(Char::isDigit).take(max) }.joinToString("/"))
    val red = if (error != null) "" else null
    val day: @Composable (Modifier) -> Unit = { m -> Field(s(R.string.birth_day), parts[0], { set(0, it, 2) }, m, placeholder = "2", keyboard = KeyboardType.Number, error = red, onDone = onDone) }
    val month: @Composable (Modifier) -> Unit = { m -> Field(s(R.string.birth_month), parts[1], { set(1, it, 2) }, m, placeholder = "3", keyboard = KeyboardType.Number, error = red, onDone = onDone) }
    val year: @Composable (Modifier) -> Unit = { m -> Field(s(R.string.birth_year), parts[2], { set(2, it, 4) }, m, placeholder = "1952", keyboard = KeyboardType.Number, error = red, onDone = onDone) }
    if (LocalDensity.current.fontScale > 1.4f) { day(Modifier); month(Modifier); year(Modifier) }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { day(Modifier.weight(1f)); month(Modifier.weight(1f)); year(Modifier.weight(1.4f)) }
    // The date in words, to check at a glance that day and month are not swapped.
    val date = birthOf(draft)?.takeIf { parts[2].length == 4 && !it.isAfter(env.today) && it.year >= 1900 }
    when {
        error != null -> com.voltikhealth.app.ui.kit.FieldError(error)
        date != null -> Body(s(R.string.birth_and_age, fullDate(date), yearsOld(date, env.today)), size = 18)
    }
}

/**
 * What "Voltar" does on a screen that saves: with something not saved yet it asks first, both
 * for the button and for the phone's back gesture. While [busy] it waits.
 */
@Composable
fun rememberLeave(dirty: Boolean, busy: Boolean = false, leave: () -> Unit): () -> Unit {
    var asking by rememberSaveable { mutableStateOf(false) }
    BackHandler(dirty || busy) { if (!busy) asking = true }
    if (asking) AskDialog(s(R.string.leave_title), s(R.string.leave_body), { asking = false }) {
        VButton(s(R.string.leave_stay), { asking = false }, full = true)
        VButton(s(R.string.leave_yes), { asking = false; leave() }, variant = BtnVariant.Soft, full = true)
    }
    return { if (!busy) { if (dirty) asking = true else leave() } }
}

/** What Android gives a dialog on a phone. Without a limit of its own, a text field in one is measured at two widths and the screen tests never settle. */
private val DIALOG_WIDTH = 320.dp

/** A question with large buttons, one under the other. */
@Composable
fun AskDialog(title: String, body: String, onDismiss: () -> Unit, buttons: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(onDismiss) {
        Column(
            Modifier.widthIn(max = DIALOG_WIDTH).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(VoltikTheme.colors.surface).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Display(title, 22, Modifier.semantics { heading() })
            Body(body, Modifier.padding(bottom = 6.dp), size = 18)
            buttons()
        }
    }
}

@Composable
private fun fieldName(field: PersonalField): String = when (field) {
    PersonalField.Name -> s(R.string.data_name)
    PersonalField.Phone -> s(R.string.data_phone)
    PersonalField.Birth -> s(R.string.field_birth_date)
    PersonalField.Gender -> s(R.string.data_gender)
    PersonalField.Job -> s(R.string.data_job)
    PersonalField.Diabetes -> s(R.string.field_diabetes_type)
    PersonalField.Therapy -> s(R.string.data_therapy)
    PersonalField.Weight -> s(R.string.data_weight)
    PersonalField.Height -> s(R.string.data_height)
}

@Composable
private fun genderLabel(g: Gender): String = when (g) {
    Gender.Female -> s(R.string.gender_female)
    Gender.Male -> s(R.string.gender_male)
    Gender.Other -> s(R.string.gender_other)
    Gender.Undisclosed -> s(R.string.prefer_not)
}

@Composable
internal fun problemText(p: FieldProblem): String = when (p) {
    FieldProblem.NameEmpty -> s(R.string.err_name)
    FieldProblem.PhoneShort -> s(R.string.err_phone_short)
    FieldProblem.PhoneLong -> s(R.string.err_phone_long)
    FieldProblem.PhoneUnknown -> s(R.string.err_phone_unknown)
    FieldProblem.BirthMissing -> s(R.string.err_birth_missing)
    FieldProblem.BirthYearShort -> s(R.string.err_birth_year)
    FieldProblem.BirthInvalid -> s(R.string.err_birth_invalid)
    FieldProblem.BirthFuture -> s(R.string.err_birth_future)
    FieldProblem.BirthOld -> s(R.string.err_birth_old)
    FieldProblem.TypeMissing -> s(R.string.err_type)
    FieldProblem.TypeFirst -> s(R.string.err_type_first)
    FieldProblem.WeightInvalid -> s(R.string.err_weight)
    FieldProblem.WeightRange -> if (LocalUnits.current.weight == com.voltikhealth.app.domain.WeightUnit.Kg) s(R.string.err_weight_range) else s(R.string.err_weight_range_lb)
    FieldProblem.InchesRange -> s(R.string.err_inches)
    FieldProblem.HeightInvalid -> s(R.string.err_height)
    FieldProblem.HeightRange -> if (LocalUnits.current.height == com.voltikhealth.app.domain.HeightUnit.Cm) s(R.string.err_height_range) else s(R.string.err_height_range_ft)
}

@Composable
private fun failureText(e: Throwable): String = when (e) {
    AppError.Offline -> s(R.string.save_offline)
    is AppError.Rejected -> s(R.string.save_rejected)
    else -> s(R.string.save_server)
}

private fun yearsOld(birth: LocalDate, today: LocalDate): Int = java.time.Period.between(birth, today).years

/** "2 de março de 1968" / "March 2, 1968". */
@Composable
internal fun fullDate(date: LocalDate): String {
    val locale = currentLocale()
    return java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(com.voltikhealth.app.ui.kit.dateLocale(locale), "dMMMMyyyy"), locale).format(date)
}

@Composable
private fun decimalComma(): Boolean = java.text.DecimalFormatSymbols.getInstance(currentLocale()).decimalSeparator == ','
