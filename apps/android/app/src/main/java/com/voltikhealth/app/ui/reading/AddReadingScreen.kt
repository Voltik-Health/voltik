package com.voltikhealth.app.ui.reading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.common.formatTime
import com.voltikhealth.app.ui.components.AlertBanner
import com.voltikhealth.app.ui.components.BannerKind
import com.voltikhealth.app.ui.components.ButtonSize
import com.voltikhealth.app.ui.components.ButtonVariant
import com.voltikhealth.app.ui.components.StatusChip
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.components.VoltikCard
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun AddReadingScreen(ready: RootState.Ready, container: AppContainer, onDone: () -> Unit) {
    val vm: AddReadingViewModel = viewModel(key = "add-${ready.mode}") {
        AddReadingViewModel(ready.repos.glucose, container.clock)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    AddReadingContent(ready.patient.thresholds, state, vm::onText, vm::onMeasuredAt, vm::save, onDone)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddReadingContent(
    thresholds: Thresholds,
    state: AddReadingState,
    onText: (String) -> Unit,
    onMeasuredAt: (java.time.Instant) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    autoFocus: Boolean = true,
) {
    val c = VoltikTheme.colors
    val focus = remember { FocusRequester() }
    var pickingTime by remember { mutableStateOf(false) }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            VoltikButton(stringResource(R.string.action_back), onCancel, variant = ButtonVariant.Ghost, size = ButtonSize.Medium, icon = VoltikIcons.Back)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.add_reading_title), Modifier.semantics { heading() }, style = VoltikTheme.type.h1, color = c.textPrimary)
                Text(stringResource(R.string.add_reading_body), style = VoltikTheme.type.bodyMd, color = c.textSecondary)

                OutlinedTextField(
                    value = state.text,
                    onValueChange = onText,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text(stringResource(R.string.add_reading_value)) },
                    suffix = { Text(stringResource(R.string.unit_mgdl), style = VoltikTheme.type.bodyLg, color = c.textMuted) },
                    isError = state.outOfRange,
                    supportingText = {
                        Text(
                            if (state.outOfRange) stringResource(R.string.add_reading_out_of_range, Clinical.MIN_VALUE, Clinical.MAX_VALUE)
                            else stringResource(R.string.add_reading_hint),
                        )
                    },
                    singleLine = true,
                    textStyle = VoltikTheme.type.kpiValue,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave() }),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.interactive, unfocusedBorderColor = c.borderStrong, cursorColor = c.interactive),
                )

                VoltikCard(variant = com.voltikhealth.app.ui.components.CardVariant.Muted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.add_reading_time), style = VoltikTheme.type.label, color = c.textSecondary)
                            Text(formatTime(state.measuredAt), style = VoltikTheme.type.bodyStrong, color = c.textPrimary)
                        }
                        VoltikButton(stringResource(R.string.add_reading_change_time), { pickingTime = true }, variant = ButtonVariant.Secondary, size = ButtonSize.Medium, icon = VoltikIcons.Edit)
                    }
                }

                state.value?.takeIf { state.valid }?.let { v ->
                    val status = classify(v, thresholds)
                    StatusChip(status)
                    if (status == GlucoseStatus.CriticalLow || status == GlucoseStatus.Low) {
                        AlertBanner(BannerKind.Critical, stringResource(R.string.add_reading_low_title), message = stringResource(R.string.add_reading_low_body))
                    } else if (v >= thresholds.criticalHigh) {
                        AlertBanner(BannerKind.Warning, stringResource(R.string.add_reading_high_title), message = stringResource(R.string.add_reading_high_body))
                    }
                }

                state.error?.let {
                    val text = errorText(it)
                    AlertBanner(BannerKind.Warning, text.title, message = text.message)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VoltikButton(
                stringResource(R.string.action_save),
                onSave,
                enabled = state.valid,
                loading = state.saving,
                fullWidth = true,
                icon = VoltikIcons.Check,
                modifier = Modifier.widthIn(max = 560.dp),
            )
        }
    }

    if (pickingTime) {
        val zone = ZoneId.systemDefault()
        val local = state.measuredAt.atZone(zone)
        val picker = rememberTimePickerState(local.hour, local.minute)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text(stringResource(R.string.add_reading_time)) },
            text = { TimePicker(picker) },
            confirmButton = {
                TextButton({
                    // Today at the chosen time; a time later than now means yesterday.
                    var chosen = local.with(LocalTime.of(picker.hour, picker.minute))
                    if (chosen.toInstant().isAfter(java.time.Instant.now())) chosen = chosen.minusDays(1)
                    onMeasuredAt(chosen.toInstant())
                    pickingTime = false
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton({ pickingTime = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

