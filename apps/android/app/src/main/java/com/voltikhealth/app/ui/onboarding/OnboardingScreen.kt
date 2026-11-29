package com.voltikhealth.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.ui.common.SelectableOption
import com.voltikhealth.app.ui.common.currentLocale
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.components.AlertBanner
import com.voltikhealth.app.ui.components.BannerKind
import com.voltikhealth.app.ui.components.ButtonSize
import com.voltikhealth.app.ui.components.ButtonVariant
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.components.VoltikCard
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.Touch
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class UserRole { Patient, Caregiver, Professional }

/**
 * First use after sign-in, in three steps: who are you, your diabetes, and the
 * two mandatory consents (terms of service and processing of health data,
 * GDPR art. 9). Ends with POST /v1/me/patient.
 */
@Composable
fun OnboardingScreen(firstName: String, onSubmit: suspend (NewPatient) -> Result<Unit>, onSignOut: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var role by rememberSaveable { mutableStateOf<UserRole?>(null) }
    var birthEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var diabetes by rememberSaveable { mutableStateOf<DiabetesType?>(null) }
    var therapy by rememberSaveable { mutableStateOf<Therapy?>(null) }
    var occupation by rememberSaveable { mutableStateOf("") }
    var acceptTerms by rememberSaveable { mutableStateOf(false) }
    var acceptHealth by rememberSaveable { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val scope = rememberCoroutineScope()
    val c = VoltikTheme.colors

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        // Header: back, progress and "Passo 2 de 3".
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) {
                VoltikButton(stringResource(R.string.action_back), { step-- }, variant = ButtonVariant.Ghost, size = ButtonSize.Medium, icon = VoltikIcons.Back)
            } else {
                VoltikButton(stringResource(R.string.action_sign_out), onSignOut, variant = ButtonVariant.Ghost, size = ButtonSize.Medium, icon = VoltikIcons.Logout)
            }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.onboarding_step, step + 1, 3), style = VoltikTheme.type.caption, color = c.textSecondary, modifier = Modifier.padding(end = 12.dp))
        }
        LinearProgressIndicator(
            progress = { (step + 1) / 3f },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            color = c.interactive,
            trackColor = c.gaugeTrack,
            drawStopIndicator = {},
        )

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    0 -> RoleStep(firstName, role) { role = it }
                    1 -> PatientStep(
                        birthEpochDay, { birthEpochDay = it },
                        diabetes, { diabetes = it },
                        therapy, { therapy = it },
                        occupation, { occupation = it.take(80) },
                    )
                    else -> ConsentStep(acceptTerms, { acceptTerms = it }, acceptHealth, { acceptHealth = it })
                }
                error?.let {
                    val text = when ((it as? AppError.Rejected)?.code) {
                        "document_outdated" -> stringResource(R.string.onboarding_error_outdated)
                        "patient_profile_exists" -> stringResource(R.string.onboarding_error_exists)
                        else -> errorText(it).message
                    }
                    AlertBanner(BannerKind.Warning, errorText(it).title, message = text)
                }
            }
        }

        val canContinue = when (step) {
            0 -> role == UserRole.Patient
            1 -> birthEpochDay != null && diabetes != null
            else -> acceptTerms && acceptHealth
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VoltikButton(
                text = stringResource(if (step < 2) R.string.action_continue else R.string.onboarding_create),
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        submitting = true
                        error = null
                        scope.launch {
                            val patient = NewPatient(LocalDate.ofEpochDay(birthEpochDay!!), diabetes!!, therapy, occupation.ifBlank { null })
                            onSubmit(patient).onFailure { error = it }
                            submitting = false
                        }
                    }
                },
                enabled = canContinue,
                loading = submitting,
                fullWidth = true,
                modifier = Modifier.widthIn(max = 560.dp),
            )
        }
    }
}

@Composable
private fun StepTitle(title: String, body: String? = null) {
    Text(title, Modifier.semantics { heading() }, style = VoltikTheme.type.h1, color = VoltikTheme.colors.textPrimary)
    if (body != null) Text(body, style = VoltikTheme.type.bodyMd, color = VoltikTheme.colors.textSecondary)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun RoleStep(firstName: String, role: UserRole?, onRole: (UserRole) -> Unit) {
    StepTitle(stringResource(R.string.onboarding_role_title, firstName), stringResource(R.string.onboarding_role_body))
    SelectableOption(stringResource(R.string.role_patient), role == UserRole.Patient, { onRole(UserRole.Patient) }, subtitle = stringResource(R.string.role_patient_desc), icon = VoltikIcons.Heart)
    SelectableOption(stringResource(R.string.role_caregiver), role == UserRole.Caregiver, { onRole(UserRole.Caregiver) }, subtitle = stringResource(R.string.role_caregiver_desc), icon = VoltikIcons.Users)
    SelectableOption(stringResource(R.string.role_professional), role == UserRole.Professional, { onRole(UserRole.Professional) }, subtitle = stringResource(R.string.role_professional_desc), icon = VoltikIcons.Doc)
    if (role == UserRole.Caregiver || role == UserRole.Professional) {
        AlertBanner(BannerKind.Info, stringResource(R.string.role_soon_title), message = stringResource(R.string.role_soon_body))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatientStep(
    birthEpochDay: Long?, onBirth: (Long) -> Unit,
    diabetes: DiabetesType?, onDiabetes: (DiabetesType) -> Unit,
    therapy: Therapy?, onTherapy: (Therapy?) -> Unit,
    occupation: String, onOccupation: (String) -> Unit,
) {
    val c = VoltikTheme.colors
    var picking by remember { mutableStateOf(false) }
    StepTitle(stringResource(R.string.onboarding_patient_title), stringResource(R.string.onboarding_patient_body))

    SectionLabel(stringResource(R.string.field_birth_date))
    val locale = currentLocale()
    VoltikButton(
        text = birthEpochDay?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(LocalDate.ofEpochDay(it)) }
            ?: stringResource(R.string.field_birth_date_pick),
        onClick = { picking = true },
        variant = ButtonVariant.Secondary,
        icon = VoltikIcons.Cal,
        fullWidth = true,
    )
    if (picking) {
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = birthEpochDay?.let { LocalDate.ofEpochDay(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
            initialDisplayedMonthMillis = (birthEpochDay?.let { LocalDate.ofEpochDay(it) } ?: today.minusYears(40))
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = (today.year - 110)..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onBirth(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()) }
                        picking = false
                    },
                    enabled = state.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
    }

    SectionLabel(stringResource(R.string.field_diabetes_type))
    DiabetesType.entries.forEach { type ->
        SelectableOption(diabetesLabel(type), diabetes == type, { onDiabetes(type) })
    }

    SectionLabel(stringResource(R.string.field_therapy))
    Therapy.entries.forEach { t ->
        SelectableOption(therapyLabel(t), therapy == t, { onTherapy(if (therapy == t) null else t) })
    }

    SectionLabel(stringResource(R.string.field_occupation))
    OutlinedTextField(
        value = occupation,
        onValueChange = onOccupation,
        modifier = Modifier.fillMaxWidth().heightIn(min = Touch.input),
        placeholder = { Text(stringResource(R.string.field_occupation_hint)) },
        supportingText = { Text(stringResource(R.string.field_occupation_why)) },
        singleLine = true,
        textStyle = VoltikTheme.type.bodyLg,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.interactive, unfocusedBorderColor = c.borderStrong, cursorColor = c.interactive),
    )
}

@Composable
private fun ConsentStep(terms: Boolean, onTerms: (Boolean) -> Unit, health: Boolean, onHealth: (Boolean) -> Unit) {
    val uri = LocalUriHandler.current
    StepTitle(stringResource(R.string.onboarding_consent_title), stringResource(R.string.onboarding_consent_body))
    ConsentRow(stringResource(R.string.consent_terms), terms, onTerms)
    ConsentRow(stringResource(R.string.consent_health), health, onHealth)
    VoltikCard(variant = com.voltikhealth.app.ui.components.CardVariant.Muted) {
        Text(stringResource(R.string.consent_note), style = VoltikTheme.type.caption, color = VoltikTheme.colors.textSecondary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        VoltikButton(stringResource(R.string.link_terms), { uri.openUri(BuildConfig.WEB_BASE_URL + "termos") }, variant = ButtonVariant.Ghost, size = ButtonSize.Medium, icon = VoltikIcons.Doc)
        VoltikButton(stringResource(R.string.link_privacy), { uri.openUri(BuildConfig.WEB_BASE_URL + "privacidade") }, variant = ButtonVariant.Ghost, size = ButtonSize.Medium, icon = VoltikIcons.Shield)
    }
}

@Composable
private fun ConsentRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = VoltikTheme.colors
    VoltikCard {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, onValueChange = onChange, role = Role.Checkbox),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.inRange.fg, uncheckedColor = c.borderStrong))
            Text(text, Modifier.weight(1f), style = VoltikTheme.type.bodyMd, color = c.textPrimary)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(text, style = VoltikTheme.type.label, color = VoltikTheme.colors.textSecondary)
}

@Composable
fun diabetesLabel(type: DiabetesType): String = stringResource(
    when (type) {
        DiabetesType.Type1 -> R.string.diabetes_type_1
        DiabetesType.Type2 -> R.string.diabetes_type_2
        DiabetesType.Gestational -> R.string.diabetes_gestational
        DiabetesType.Lada -> R.string.diabetes_lada
        DiabetesType.Mody -> R.string.diabetes_mody
    },
)

@Composable
fun therapyLabel(therapy: Therapy): String = stringResource(
    when (therapy) {
        Therapy.MultipleDailyInjections -> R.string.therapy_injections
        Therapy.InsulinPump -> R.string.therapy_pump
        Therapy.OralMedication -> R.string.therapy_oral
        Therapy.DietOnly -> R.string.therapy_diet
    },
)
