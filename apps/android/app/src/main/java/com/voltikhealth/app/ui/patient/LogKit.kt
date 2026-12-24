package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.text
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.PlainInput
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Minus and plus around a big number. Keeping a finger on a button repeats it, faster and faster. */
@Composable
fun BigStepper(value: String, unit: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, typed: Typed? = null) {
    var typing by rememberSaveable { mutableStateOf(false) }
    if (typing && typed != null) TypeNumber(typed, unit) { typing = false }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        HoldButton("−", s(R.string.a11y_less), onMinus)
        val write = s(R.string.stepper_type)
        Column(Modifier.weight(1f).then(if (typed != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = write, role = Role.Button) { typing = true } else Modifier).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Display(value, 44, align = TextAlign.Center)
            Muted(unit, size = 16)
        }
        HoldButton("+", s(R.string.a11y_more), onPlus)
    }
}

/** A number that can also be typed: what is allowed, what to say when it is not, and where it goes. */
class Typed(val ok: (Double) -> Boolean, val problem: String, val onType: (Double) -> Unit)

/** Starts empty: the number is the person's, never one already there. */
@Composable
private fun TypeNumber(typed: Typed, unit: String, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    fun done() {
        val v = text.replace(',', '.').toDoubleOrNull()
        if (v != null && typed.ok(v)) { typed.onType(v); onClose() } else wrong = true
    }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AskDialog(unit.replaceFirstChar { it.uppercase() }, if (wrong) typed.problem else s(R.string.stepper_type), onClose) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VoltikTheme.colors.background).border(1.5.dp, if (wrong) VoltikTheme.colors.low.fg else VoltikTheme.colors.border, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 14.dp)) {
            com.voltikhealth.app.ui.kit.PlainInput(text, { text = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(5); wrong = false }, unit, Modifier.fillMaxWidth().focusRequester(focus), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal, onDone = ::done, size = 30)
        }
        VButton(s(R.string.action_ok), ::done, full = true)
        VButton(s(R.string.action_cancel), onClose, variant = BtnVariant.Ghost, full = true)
    }
}

@Composable
private fun HoldButton(sign: String, label: String, onStep: () -> Unit) {
    val c = VoltikTheme.colors
    val haptic = LocalHapticFeedback.current
    val step by rememberUpdatedState(onStep)
    Box(
        Modifier.size(58.dp).clip(CircleShape).background(c.background).border(1.5.dp, c.border, CircleShape)
            .semantics { role = Role.Button; contentDescription = label; onClick { step(); true } }
            .pointerInput(Unit) {
                coroutineScope {
                    detectTapGestures(onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        // The first step comes on release, so scrolling over the button changes nothing.
                        var held = false
                        val repeat = launch {
                            delay(450)
                            held = true
                            var wait = 160L
                            while (true) { step(); delay(wait); wait = (wait * 9 / 10).coerceAtLeast(50) }
                        }
                        val released = tryAwaitRelease()
                        repeat.cancel()
                        if (released && !held) step()
                    })
                }
            },
        contentAlignment = Alignment.Center,
    ) { Display(sign, 28, Modifier.clearAndSetSemantics { }) }
}

/** Two or more cards side by side, one of them chosen. */
@Composable
fun PairCards(options: List<Pair<String, String>>, selected: Int?, onSelect: (Int) -> Unit) {
    val c = VoltikTheme.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEachIndexed { i, (title, sub) ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(if (on) c.tagBg else c.surface)
                    .border(if (on) 2.dp else 1.dp, if (on) c.interactive else c.border, RoundedCornerShape(18.dp))
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }.padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Body(title, Modifier.weight(1f), size = 18, bold = true)
                    if (on) Icon(VoltikIcons.Check, null, Modifier.size(22.dp), tint = c.interactive)
                }
                Muted(sub)
            }
        }
    }
}

/** What to do with a record that was just saved, changed or deleted: say so and offer "Anular". */
@Composable
fun rememberSaved(): (String, suspend () -> Result<Any?>) -> Unit {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val undo = s(R.string.action_undo)
    val undone = s(R.string.undone)
    val failed = s(R.string.undo_failed)
    return { text, back ->
        env.changed()
        toaster.show(text, undo) {
            env.scope.launch {
                back().onSuccess { env.changed(); toaster.show(undone) }.onFailure { toaster.show(failed) }
            }
        }
    }
}
