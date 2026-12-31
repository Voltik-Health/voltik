package com.voltikhealth.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.IrisRating
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.LocalEnv
import kotlinx.coroutines.launch

/** The first time: what Iris reads, who answers, and the person's yes. Nothing is sent before it. */
@Composable
fun IrisConsent(onAccepted: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val failed = s(R.string.iris_consent_failed)
    var sending by remember { mutableStateOf(false) }
    VCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            IrisMark(size = 44.dp)
            Display(s(R.string.iris_consent_title), 22, Modifier.semantics { heading() })
            Body(s(R.string.iris_consent_what))
            Body(s(R.string.iris_consent_who))
            Body(s(R.string.iris_consent_kept))
            Note(VoltikIcons.Info, s(R.string.iris_consent_names))
            Muted(s(R.string.iris_consent_back))
            VButton(s(R.string.iris_consent_accept), {
                sending = true
                env.scope.launch {
                    env.repos.iris.setConsent(true).onSuccess { onAccepted() }.onFailure { toaster.show(failed) }
                    sending = false
                }
            }, full = true, loading = sending)
        }
    }
}

/** What Iris reads, again, and the way to take the consent back. */
@Composable
fun IrisPrivacyDialog(onDismiss: () -> Unit, onWithdrawn: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val failed = s(R.string.iris_consent_failed)
    var sending by remember { mutableStateOf(false) }
    AskDialog(s(R.string.iris_privacy_title), listOf(s(R.string.iris_consent_what), s(R.string.iris_consent_kept), s(R.string.iris_withdraw_body)).joinToString("\n\n"), onDismiss) {
        VButton(s(R.string.iris_withdraw), {
            sending = true
            env.scope.launch {
                env.repos.iris.setConsent(false).onSuccess { onWithdrawn() }.onFailure { toaster.show(failed) }
                sending = false
            }
        }, variant = BtnVariant.Danger, full = true, loading = sending)
        VButton(s(R.string.not_now), onDismiss, variant = BtnVariant.Soft, full = true)
    }
}

/** "Esta resposta ajudou?", under each answer. */
@Composable
fun IrisRate(rating: IrisRating?, onRate: (IrisRating) -> Unit) {
    Column(Modifier.padding(start = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Muted(s(if (rating == null) R.string.iris_rate else R.string.iris_rated))
        PickChips(listOf(s(R.string.iris_rate_yes), s(R.string.iris_rate_no), s(R.string.iris_rate_wrong)), rating?.ordinal) { onRate(IrisRating.entries[it]) }
    }
}
