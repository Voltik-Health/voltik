package com.voltikhealth.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ChoiceCard
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Stepper
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VSwitch
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.patient.LimitCards
import com.voltikhealth.app.ui.patient.PlanFields
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.max
import kotlinx.coroutines.launch

/**
 * First use after signing in with the API as a patient: the diabetes, the limits, the
 * plan for a low (it can be written later) and the two mandatory consents (terms
 * of service and processing of health data, GDPR art. 9). Ends with POST /v1/me/patient.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(firstName: String, onSubmit: suspend (NewPatient) -> Result<Unit>, onSignOut: () -> Unit, onPlan: (List<String>) -> Unit = {}) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var birthEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var diabetes by rememberSaveable { mutableStateOf<DiabetesType?>(null) }
    var therapy by rememberSaveable { mutableStateOf<Therapy?>(null) }
    var occupation by rememberSaveable { mutableStateOf("") }
    var targetMin by rememberSaveable { mutableIntStateOf(70) }
    var targetMax by rememberSaveable { mutableIntStateOf(180) }
    var acceptTerms by rememberSaveable { mutableStateOf(false) }
    var acceptHealth by rememberSaveable { mutableStateOf(false) }
    val plan = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableStateListOf("", "", "") }
    var picking by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current

    BackHandler(step > 0) { step-- }

    Column(Modifier.fillMaxSize().background(VoltikTheme.colors.background).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) VButton(stringResource(R.string.action_back), { step-- }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Back)
            else VButton(stringResource(R.string.action_sign_out), onSignOut, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Logout)
            Text(stringResource(R.string.onboarding_step, step + 1, 4), Modifier.weight(1f).padding(end = 8.dp), style = VoltikTheme.type.bodyMd.copy(color = VoltikTheme.colors.textMuted), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(key(step) { rememberScrollState() }).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                if (step == 0) {
                    Display(stringResource(R.string.onboarding_hello, firstName), 28, Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
                    Muted(stringResource(R.string.onboarding_patient_body), Modifier.padding(bottom = 6.dp), size = 17)

                    Sect(stringResource(R.string.field_birth_date), top = 14.dp)
                    VButton(
                        birthEpochDay?.let { longDate(LocalDate.ofEpochDay(it)) } ?: stringResource(R.string.field_birth_date_pick),
                        { picking = true }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Cal,
                    )

                    Sect(stringResource(R.string.field_diabetes_type))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DiabetesType.entries.forEach { t ->
                            ChoiceCard(diabetes == t, { diabetes = t }) { Body(diabetesLabel(t), size = 18, bold = true) }
                        }
                    }

                    Sect(stringResource(R.string.field_therapy))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Therapy.entries.forEach { t ->
                            ChoiceCard(therapy == t, { therapy = if (therapy == t) null else t }) { Body(therapyLabel(t), size = 18, bold = true) }
                        }
                    }
                    Sect(stringResource(R.string.field_occupation))
                    Field(stringResource(R.string.field_occupation_why), occupation, { occupation = it.take(80) }, placeholder = stringResource(R.string.field_occupation_hint))
                } else if (step == 1) {
                    Display(s(R.string.limits_title), 28, Modifier.padding(top = 6.dp, bottom = 10.dp).semantics { heading() })
                    LimitCards(targetMin, targetMax, 245) { a, b -> targetMin = a; targetMax = b }
                } else if (step == 2) {
                    Display(s(R.string.plan_low), 28, Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
                    Muted(s(R.string.plan_start), Modifier.padding(bottom = 14.dp), size = 17)
                    PlanFields(plan, title = false)
                    Note(VoltikIcons.Doctor, s(R.string.plan_later))
                } else {
                    Display(stringResource(R.string.onboarding_consent_title), 28, Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
                    Muted(stringResource(R.string.onboarding_consent_body), Modifier.padding(bottom = 14.dp), size = 17)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ConsentCard(stringResource(R.string.consent_terms), acceptTerms) { acceptTerms = it }
                        ConsentCard(stringResource(R.string.consent_health), acceptHealth) { acceptHealth = it }
                        Note(VoltikIcons.Shield, stringResource(R.string.consent_note))
                        Row {
                            VButton(stringResource(R.string.link_terms), { uri.openUri(BuildConfig.WEB_BASE_URL + "termos") }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Doc)
                            VButton(stringResource(R.string.link_privacy), { uri.openUri(BuildConfig.WEB_BASE_URL + "privacidade") }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Shield)
                        }
                    }
                }
                error?.let {
                    val text = when ((it as? AppError.Rejected)?.code) {
                        "document_outdated" -> stringResource(R.string.onboarding_error_outdated)
                        "patient_profile_exists" -> stringResource(R.string.onboarding_error_exists)
                        else -> stringResource(if (it is AppError.Offline) R.string.error_offline_body else R.string.error_server_body)
                    }
                    Note(VoltikIcons.Warn, text, Modifier.padding(top = 14.dp), risk = true)
                }
            }
        }
        val canContinue = when (step) { 0 -> birthEpochDay != null && diabetes != null; 3 -> acceptTerms && acceptHealth; else -> true }
        VButton(
            stringResource(if (step < 3) R.string.action_continue else R.string.onboarding_create),
            {
                if (step < 3) step++ else {
                    submitting = true
                    error = null
                    scope.launch {
                        onSubmit(NewPatient(LocalDate.ofEpochDay(birthEpochDay!!), diabetes!!, therapy, occupation.ifBlank { null }, targetMin, targetMax))
                            .onSuccess { onPlan(plan.map { it.trim() }.filter { it.isNotEmpty() }) }.onFailure { error = it }
                        submitting = false
                    }
                }
            },
            Modifier.padding(20.dp),
            enabled = canContinue,
            loading = submitting,
            full = true,
        )
    }

    if (picking) {
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = birthEpochDay?.let { LocalDate.ofEpochDay(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
            initialDisplayedMonthMillis = (birthEpochDay?.let { LocalDate.ofEpochDay(it) } ?: today.minusYears(40)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = (today.year - 110)..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { birthEpochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                        picking = false
                    },
                    enabled = state.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun ConsentCard(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    VCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(text, Modifier.weight(1f), size = 16)
            VSwitch(checked, onChange, text)
        }
    }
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

/** "Diabetes tipo 1" / "Type 1 diabetes". */
@Composable
fun diabetesFull(type: DiabetesType): String = stringResource(
    when (type) {
        DiabetesType.Type1 -> R.string.diabetes_full_type_1
        DiabetesType.Type2 -> R.string.diabetes_full_type_2
        DiabetesType.Gestational -> R.string.diabetes_full_gestational
        DiabetesType.Lada -> R.string.diabetes_full_lada
        DiabetesType.Mody -> R.string.diabetes_full_mody
    },
)
