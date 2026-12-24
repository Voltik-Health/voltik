package com.voltikhealth.app.ui.kit

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Short for stringResource: these screens are mostly text. */
@Composable
fun s(@StringRes id: Int, vararg args: Any): String = if (args.isEmpty()) stringResource(id) else stringResource(id, *args)

const val EMERGENCY_NUMBER = "112"

/** Opens the phone's dialler with [number] typed in; the person presses call. No permission needed. */
fun dial(context: Context, number: String): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number.filter { it.isDigit() || it == '+' }, null))
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}.isSuccess

/** "Ligar 112", always red, always the same. It asks once, saying when to call. */
@Composable
fun Call112(modifier: Modifier = Modifier) {
    var asking by remember { mutableStateOf(false) }
    VButton(s(R.string.call_112), { asking = true }, modifier, variant = BtnVariant.Emergency, full = true, icon = VoltikIcons.Phone)
    if (asking) Confirm112 { asking = false }
}

/**
 * Before the dialler opens with 112. When to call comes first and "in doubt, call" is as
 * visible as the warning about false calls (Código Penal, artigo 306.º): nobody with a
 * real low may be put off from asking for help.
 */
@Composable
fun Confirm112(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = VoltikTheme.colors
    androidx.compose.ui.window.Dialog(onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surface)
                .verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Display(s(R.string.confirm_112_title), 24, Modifier.semantics { heading() })
            Body(s(R.string.confirm_112_when), size = 18)
            Body(s(R.string.confirm_112_doubt), size = 18, bold = true)
            VButton(s(R.string.confirm_112_yes), { onDismiss(); dial(context, EMERGENCY_NUMBER) }, variant = BtnVariant.Emergency, full = true, icon = VoltikIcons.Phone)
            VButton(s(R.string.confirm_112_no), onDismiss, variant = BtnVariant.Soft, full = true)
            Muted(s(R.string.confirm_112_law), size = 15)
        }
    }
}

/** The four things people log, one tap away on the home screen; two per row when their names do not fit in four. */
@Composable
fun QuickActions(items: List<Triple<ImageVector, String, () -> Unit>>, modifier: Modifier = Modifier, /** The first one stands out, in the colour of the main button. */ firstIsMain: Boolean = false) {
    val c = VoltikTheme.colors
    val style = VoltikTheme.type.label.copy(color = c.textPrimary, textAlign = TextAlign.Center)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cell = with(LocalDensity.current) { ((maxWidth - 8.dp * (items.size - 1)) / items.size).roundToPx() }
        fun fits(text: String) = measurer.measure(text, style).size.width <= cell
        // A long name breaks after its hyphen ("Finger-prick") or its space, never in the middle of a word.
        val names = items.map { (_, label, _) -> if (fits(label)) label else label.replace("-", "-\n").replace(" ", "\n") }
        val oneRow = names.all(::fits)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.zip(names).chunked(if (oneRow) items.size else 2).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { (item, name) ->
                        val (icon, label, onClick) = item
                        val main = firstIsMain && item === items.first()
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(if (main) c.actionPrimaryBg else c.surface).border(1.dp, if (main) c.actionPrimaryBg else c.border, RoundedCornerShape(20.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(icon, null, Modifier.size(26.dp), tint = if (main) c.actionPrimaryFg else c.interactive) }
                            Text(if (oneRow) name else label, style = style, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

/** A choice in a list, with its round mark on the right. */
@Composable
fun RadioRow(title: String, subtitle: String? = null, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) LeadIcon(icon)
        Column(Modifier.weight(1f)) {
            Body(title, bold = true)
            if (subtitle != null) Muted(subtitle)
        }
        Box(Modifier.size(26.dp).border(2.dp, if (selected) c.interactive else c.borderStrong, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(14.dp).clip(CircleShape).background(c.interactive))
        }
    }
}

/** Chips to pick one of a few words. */
@Composable
fun PickChips(options: List<String>, selected: Int?, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = VoltikTheme.colors
    ChipRow(modifier) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.clip(CircleShape).background(if (on) c.actionPrimaryBg else c.surface)
                    .border(1.5.dp, if (on) c.actionPrimaryBg else c.border, CircleShape)
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(o, style = VoltikTheme.type.label.copy(color = if (on) c.actionPrimaryFg else c.textPrimary)) }
        }
    }
}

/** "Hoje, 14:08 · Mudar hora": the time of a record, and two big boxes to type another one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeRow(day: String, time: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    VList(modifier) {
        row {
            Li("$day, ${time.format(DateTimeFormatter.ofPattern("HH:mm"))}", lead = { LeadIcon(VoltikIcons.Clock) }, onClick = { open = true }, chevron = false) {
                Text(s(R.string.change_time), style = VoltikTheme.type.label.copy(color = VoltikTheme.colors.interactive))
            }
        }
    }
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton({ open = false; onChange(LocalTime.of(state.hour, state.minute)) }) { Text(s(R.string.action_ok)) } },
            dismissButton = { TextButton({ open = false }) { Text(s(R.string.action_cancel)) } },
            title = { Text(s(R.string.change_time)) },
            text = { TimeInput(state) },
        )
    }
}

private const val DECIMAL = 10

/** Big number keys, so a value can be typed without the small system keyboard. */
@Composable
fun Keypad(onDigit: (Int) -> Unit, onErase: () -> Unit, modifier: Modifier = Modifier, onDecimal: (() -> Unit)? = null) {
    val c = VoltikTheme.colors
    val haptic = LocalHapticFeedback.current
    val erase = s(R.string.a11y_erase)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(if (onDecimal != null) DECIMAL else null, 0, -1)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(1f).heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).then(
                            if (k == null) Modifier else Modifier.background(if (k < 0) Color.Transparent else c.surface)
                                .border(1.dp, if (k < 0) Color.Transparent else c.border, RoundedCornerShape(16.dp))
                                .clickable(role = Role.Button) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (k < 0) onErase() else if (k == DECIMAL) onDecimal?.invoke() else onDigit(k)
                                }.then(if (k < 0) Modifier.semantics { contentDescription = erase } else Modifier),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            k == null -> Unit
                            k < 0 -> Icon(VoltikIcons.Erase, null, Modifier.size(28.dp), tint = c.textPrimary)
                            k == DECIMAL -> Display(if (com.voltikhealth.app.domain.AppLanguage.english) "." else ",", 26)
                            else -> Display("$k", 26)
                        }
                    }
                }
            }
        }
    }
}

/** The person's numbered steps. */
@Composable
fun Steps(steps: List<String>, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, t ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepNumber(i + 1)
                Body(t, Modifier.weight(1f).padding(top = 3.dp), size = 18, color = c.textPrimary)
            }
        }
    }
}

@Composable
fun StepNumber(n: Int) {
    val c = VoltikTheme.colors
    Box(Modifier.size(30.dp).clip(CircleShape).background(c.tagBg), contentAlignment = Alignment.Center) { Display("$n", 15, color = c.tagFg) }
}

/** Below, in and above the range, as one bar with its three numbers in words. */
@Composable
fun RangeBar(below: Int, within: Int, above: Int, modifier: Modifier = Modifier, lows: Int = 0, highs: Int = 0) {
    val c = VoltikTheme.colors
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(below to c.low.dot, within to c.inRange.dot, above to c.high.dot).forEach { (v, color) ->
                if (v > 0) Box(Modifier.weight(v.toFloat()).heightIn(min = 18.dp).background(color))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(s(R.string.bar_low, com.voltikhealth.app.domain.shareText(below, lows))); Muted(s(R.string.bar_in, within)); Muted(s(R.string.bar_high, com.voltikhealth.app.domain.shareText(above, highs)))
        }
    }
}
