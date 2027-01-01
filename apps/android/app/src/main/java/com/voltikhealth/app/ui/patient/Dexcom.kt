package com.voltikhealth.app.ui.patient

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.DexcomAnswer
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.LocalEnv
import kotlinx.coroutines.launch

// The Dexcom account (DVT-85). The person signs in on Dexcom's own page, in the browser: the app
// never sees the password, and the tokens stay in the API.

/** The button that opens the Dexcom page. [replace]: the person agreed to stop using the sensor in use. */
@Composable
private fun DexcomButton(text: String, replace: Boolean, modifier: Modifier = Modifier, onOpened: () -> Unit = {}) {
    val env = LocalEnv.current
    val context = LocalContext.current
    val res = LocalResources.current
    val toaster = LocalToaster.current
    var opening by remember { mutableStateOf(false) }
    VButton(text, {
        opening = true
        env.scope.launch {
            val page = if (env.online) env.repos.devices.startDexcom(replace) else Result.failure(AppError.Offline)
            opening = false
            page.onSuccess { if (openPage(context, it)) onOpened() else toaster.show(res.getString(R.string.dexcom_no_browser)) }
                .onFailure {
                    toaster.show(res.getString(if (env.isDemo) R.string.dexcom_demo else dexcomError(it)))
                    env.changed() // another phone may have connected a sensor
                }
        }
    }, modifier, full = true, loading = opening)
}

private fun openPage(context: Context, address: String): Boolean = try {
    CustomTabsIntent.Builder().build().launchUrl(context, address.toUri())
    true
} catch (e: ActivityNotFoundException) {
    false
}

/** Connects the account when the browser comes back from Dexcom. Returns whether it is doing that now. */
@Composable
internal fun dexcomAnswered(): Boolean {
    val env = LocalEnv.current
    val requests = env.requests
    val answer = requests.dexcom
    LaunchedEffect(answer) {
        if (answer == null) return@LaunchedEffect
        requests.dexcom = null
        requests.dexcomConnecting = true
        val devices = env.repos.devices
        requests.work.launch { // not of this screen: the code works only once
            requests.dexcomMessage = if (answer.code == null || answer.state == null) R.string.dexcom_refused
            else devices.finishDexcom(answer).fold({ R.string.dexcom_connected }, ::dexcomError)
            requests.dexcomConnecting = false
            requests.changed()
        }
    }
    return requests.dexcomConnecting
}

/** Says how it ended, on any screen. */
@Composable
internal fun DexcomMessage() {
    val requests = LocalEnv.current.requests
    val toaster = LocalToaster.current
    val res = LocalResources.current
    val message = requests.dexcomMessage
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        requests.dexcomMessage = null
        toaster.show(res.getString(message))
    }
}

/** With a Dexcom account no alert comes from the sensor. Where the app promises alerts, this says it. */
@Composable
internal fun DexcomNoAlerts(modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val devices = rememberLoad(env.requests.version) { env.repos.devices.devices() }.value
    if (devices?.any { it.fromDexcom && it.status in IN_USE } == true) Note(VoltikIcons.Info, s(R.string.dexcom_no_alerts), modifier)
}

private val IN_USE = setOf(DeviceStatus.Active, DeviceStatus.WarmingUp, DeviceStatus.Disconnected)

internal fun dexcomError(e: Throwable): Int = when {
    e == AppError.Offline -> R.string.dexcom_offline
    e is AppError.Rejected && e.code == "link_expired" -> R.string.dexcom_expired
    e is AppError.Rejected && e.code == "active_sensor_exists" -> R.string.dexcom_other_sensor
    e is AppError.Rejected && e.code == "provider_unavailable" -> R.string.dexcom_unavailable
    else -> R.string.dexcom_failed
}

/** What the person should know before signing in at Dexcom. [current]: the sensor in use. */
@Composable
internal fun DexcomPage(current: Device?, onDismiss: () -> Unit) {
    if (current?.fromDexcom == true && current.status != DeviceStatus.Disconnected) {
        Body(s(R.string.dexcom_has))
        return VButton(s(R.string.action_ok), onDismiss, Modifier.padding(top = 18.dp), full = true)
    }
    val other = current != null && !current.fromDexcom
    Body(s(R.string.dexcom_body))
    Body(s(R.string.dexcom_not_alarms), Modifier.padding(top = 8.dp), bold = true)
    if (other) Note(VoltikIcons.Info, s(R.string.dexcom_replaces), Modifier.padding(top = 12.dp))
    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DexcomButton(s(if (other) R.string.dexcom_replace else R.string.dexcom_go), replace = other, onOpened = onDismiss)
        VButton(s(R.string.action_cancel), onDismiss, variant = BtnVariant.Soft, full = true)
    }
}

/** Dexcom no longer lets Voltik in: what happened, and the way back. */
@Composable
internal fun DexcomAgain() {
    Body(s(R.string.dexcom_off_body), Modifier.padding(top = 12.dp))
    DexcomAgainButton(Modifier.padding(top = 12.dp))
}

@Composable
internal fun DexcomAgainButton(modifier: Modifier = Modifier) = DexcomButton(s(R.string.dexcom_again), replace = false, modifier)
