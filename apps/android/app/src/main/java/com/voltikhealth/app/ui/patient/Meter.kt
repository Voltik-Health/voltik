package com.voltikhealth.app.ui.patient

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.voltikhealth.app.R
import com.voltikhealth.app.data.ble.AndroidMeterSource
import com.voltikhealth.app.domain.isSame
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.MeterActivity
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterSkip
import com.voltikhealth.app.domain.MeterStatus
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration

/** Stands for the search where the address of a meter is expected. */
private const val SEARCH = ""
private const val HELP_AFTER_MS = 20_000L
/** So the person who left the screen still finds it, and does not find the one of this morning. */
private val RESULT_SHOWN: Duration = Duration.ofMinutes(10)

/** What stands between the person and their meter, each with its words and its way out. */
private enum class MeterProblem { NotAllowed, BluetoothOff, LocationOff, Unsupported, SearchFailed, OutOfReach, NotPaired, NotSupported, Interrupted }

private fun problemOf(e: Throwable) = when (e) {
    is MeterError.NotAllowed -> MeterProblem.NotAllowed
    is MeterError.BluetoothOff -> MeterProblem.BluetoothOff
    is MeterError.LocationOff -> MeterProblem.LocationOff
    is MeterError.SearchFailed -> MeterProblem.SearchFailed
    is MeterError.OutOfReach -> MeterProblem.OutOfReach
    is MeterError.NotPaired -> MeterProblem.NotPaired
    is MeterError.NotSupported -> MeterProblem.NotSupported
    else -> MeterProblem.Interrupted
}

/**
 * The Bluetooth glucose meter in "Dispositivos": its last reading, "Ler medições" and the search for one,
 * which "Ligar novo dispositivo" starts through [request]. [devices]: the meters of the account.
 */
@Composable
fun MeterSection(devices: List<Device>, request: ConnectRequest, onRemove: (Device) -> Unit, onChanged: () -> Unit) {
    val env = LocalEnv.current
    val meters = env.repos.meters
    val scope = rememberCoroutineScope()
    val status by meters.status.collectAsStateWithLifecycle(MeterStatus())
    var searching by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<MeterProblem?>(null) }
    /** What goes on after Android's own dialogs: a meter's address, or [SEARCH]. Saved, they may recreate the screen. */
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }
    /** A meter found and never read: whose readings it has is asked first. */
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val now = rememberNow()
    val activity = status.activity
    val reading = (activity as? MeterActivity.Reading)?.address
    // The meter shows in the list of devices once the API has it.
    LaunchedEffect(status.meters) { if (status.meters.isNotEmpty()) onChanged() }

    fun start(target: String, fromNow: Boolean = false) {
        problem = null
        if (target == SEARCH) {
            searching = true
            return
        }
        if (reading != null) return
        scope.launch { meters.read(target, fromNow) } // goes on without this screen; how it ends is in the status
    }

    /** Starts when nothing is missing any more; after the person answered a dialog, what is still missing is a problem. */
    fun goOn() {
        val target = waiting ?: return
        waiting = null
        when (meters.readiness(toSearch = target == SEARCH)) {
            MeterReadiness.Ready -> start(target)
            MeterReadiness.NotAllowed -> problem = MeterProblem.NotAllowed
            MeterReadiness.BluetoothOff -> problem = MeterProblem.BluetoothOff
            MeterReadiness.LocationOff -> problem = MeterProblem.LocationOff
            MeterReadiness.Unsupported -> problem = MeterProblem.Unsupported
        }
    }

    // Back from the phone's settings: what was missing there may be given now.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val given = when (problem) {
            MeterProblem.NotAllowed -> meters.readiness(toSearch = true) != MeterReadiness.NotAllowed
            MeterProblem.BluetoothOff -> meters.readiness(toSearch = true) != MeterReadiness.BluetoothOff
            MeterProblem.LocationOff -> meters.readiness(toSearch = true) != MeterReadiness.LocationOff
            else -> false
        }
        if (given) problem = null
    }

    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { goOn() }

    fun askBluetooth() = try {
        turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    } catch (e: ActivityNotFoundException) {
        goOn()
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (meters.readiness(toSearch = waiting == SEARCH) == MeterReadiness.BluetoothOff) askBluetooth() else goOn()
    }

    fun begin(target: String) {
        waiting = target
        when (meters.readiness(toSearch = target == SEARCH)) {
            MeterReadiness.NotAllowed -> permissions.launch(AndroidMeterSource.PERMISSIONS.toTypedArray())
            MeterReadiness.BluetoothOff -> askBluetooth()
            else -> goOn()
        }
    }

    val dialogs: @Composable () -> Unit = {
        if (searching) {
            MeterSearch(
                onDismiss = { searching = false },
                onFound = { searching = false; if (status.meters.any { m -> m.address == it }) start(it) else asking = it },
                onProblem = { searching = false; problem = it },
            )
        }
        asking?.let { address ->
            Sheet({ asking = null }, stringResource(R.string.meter_whose_title)) {
                Body(stringResource(R.string.meter_whose), Modifier.padding(bottom = 14.dp))
                VButton(stringResource(R.string.meter_whose_mine), { asking = null; start(address) }, full = true)
                Gap(10.dp)
                VButton(stringResource(R.string.meter_whose_from_now), { asking = null; start(address, fromNow = true) }, variant = BtnVariant.Soft, full = true)
                Gap(10.dp)
                VButton(stringResource(R.string.action_cancel), { asking = null }, variant = BtnVariant.Ghost, full = true)
            }
        }
    }

    LaunchedEffect(request.asked) {
        if (request.asked != NewDevice.Meter) return@LaunchedEffect
        request.asked = null
        if (reading == null) begin(SEARCH)
    }

    val shown = activity is MeterActivity.Read && activity.at > now - RESULT_SHOWN || activity is MeterActivity.Failed && activity.at > now - RESULT_SHOWN
    if (status.meters.isEmpty() && devices.isEmpty() && reading == null && problem == null && !shown && status.waiting == 0 && status.refused == 0) {
        if (searching || asking != null) dialogs()
        return
    }
    Sect(stringResource(R.string.device_meter))
    // A meter read by this phone and the same one in the account are one card.
    val elsewhere = devices.filter { d -> status.meters.none { it.isSame(d) } }
    status.meters.forEach { m ->
        VCard(Modifier.padding(bottom = 10.dp)) {
            Body(m.model, bold = true)
            Muted(
                if (m.lastValueMgDl != null && m.lastMeasuredAt != null) {
                    stringResource(R.string.meter_last, glucoseText(m.lastValueMgDl), ago(m.lastMeasuredAt, now))
                } else stringResource(R.string.meter_no_readings),
                Modifier.padding(bottom = 12.dp), size = 16,
            )
            VButton(
                stringResource(R.string.meter_read), { begin(m.address) },
                variant = BtnVariant.Soft, small = true, full = true, icon = VoltikIcons.Refresh, loading = reading == m.address, enabled = reading == null,
            )
            devices.firstOrNull { m.isSame(it) }?.let { d ->
                VButton(stringResource(R.string.device_remove), { onRemove(d) }, Modifier.padding(top = 8.dp), variant = BtnVariant.Ghost, small = true, full = true, enabled = reading == null)
            }
        }
    }
    elsewhere.forEach { d ->
        VCard(Modifier.padding(bottom = 10.dp)) {
            Body(d.model, bold = true)
            d.lastSyncedAt?.let { Muted(stringResource(R.string.device_data, ago(it, now)), size = 16) }
            VButton(stringResource(R.string.device_remove), { onRemove(d) }, Modifier.padding(top = 10.dp), variant = BtnVariant.Soft, small = true, full = true)
        }
    }
    if (reading != null) {
        Note(VoltikIcons.Bt, stringResource(R.string.meter_reading), Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
    }
    when {
        problem != null -> problem?.let { Problem(it) }
        activity is MeterActivity.Read && activity.at > now - RESULT_SHOWN -> ReadResult(activity.result)
        activity is MeterActivity.Failed && activity.at > now - RESULT_SHOWN -> Problem(problemOf(activity.error))
    }
    if (status.waiting > 0) {
        Note(VoltikIcons.Info, pluralStringResource(R.plurals.meter_waiting, status.waiting, status.waiting), Modifier.padding(bottom = 10.dp))
    }
    if (status.refused > 0) {
        Note(VoltikIcons.Info, pluralStringResource(R.plurals.meter_refused, status.refused, status.refused), Modifier.padding(bottom = 10.dp))
    }
    dialogs()
}

/** The meters nearby. Searches only while it is open. */
@Composable
private fun MeterSearch(onDismiss: () -> Unit, onFound: (String) -> Unit, onProblem: (MeterProblem) -> Unit) {
    val meters = LocalEnv.current.repos.meters
    var found by remember { mutableStateOf(emptyList<FoundMeter>()) }
    var help by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(meters, lifecycle) {
        // Not while the app is behind: a search uses a lot of battery.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                meters.search().collect { found = it }
            } catch (e: MeterError) {
                onProblem(problemOf(e))
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(HELP_AFTER_MS)
        help = true
    }
    Sheet(onDismiss, stringResource(R.string.meter_search_title)) {
        Body(stringResource(R.string.meter_search_how), Modifier.padding(bottom = 14.dp))
        if (found.isNotEmpty()) {
            VList(Modifier.padding(bottom = 14.dp)) {
                found.forEach { m ->
                    row { Li(m.name ?: stringResource(R.string.device_meter), m.address, onClick = { onFound(m.address) }) }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 14.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(22.dp), color = VoltikTheme.colors.interactive, strokeWidth = 2.dp)
            Muted(stringResource(if (found.isEmpty()) R.string.devices_searching else R.string.meter_search_choose))
        }
        if (help && found.isEmpty()) Note(VoltikIcons.Info, stringResource(R.string.meter_search_help), Modifier.padding(bottom = 14.dp))
        VButton(stringResource(R.string.action_cancel), onDismiss, variant = BtnVariant.Soft, full = true)
    }
}

/** How many readings came, and why others did not: a missing reading is never left unexplained. */
@Composable
private fun ReadResult(r: MeterReadResult) {
    val lines = buildList {
        if (r.new > 0) add(pluralStringResource(R.plurals.meter_new, r.new, r.new))
        else if (r.skipped.isEmpty()) add(stringResource(R.string.meter_nothing_new))
        if (r.atLimit > 0) add(pluralStringResource(R.plurals.meter_at_limit, r.atLimit, r.atLimit))
        MeterSkip.entries.forEach { why ->
            val n = r.skipped[why] ?: return@forEach
            add(
                pluralStringResource(
                    when (why) {
                        MeterSkip.ControlSolution -> R.plurals.meter_skip_control
                        MeterSkip.Unreliable -> R.plurals.meter_skip_unreliable
                        MeterSkip.Unreadable -> R.plurals.meter_skip_unreadable
                        MeterSkip.NoValue -> R.plurals.meter_skip_no_value
                        MeterSkip.WrongClock -> R.plurals.meter_skip_clock
                        MeterSkip.TooOld -> R.plurals.meter_skip_old
                    },
                    n, n,
                ),
            )
        }
    }
    // A tick would say that all is well with a LO, or with a reading that is missing.
    val attention = r.atLimit > 0 || r.skipped.keys.any { it != MeterSkip.ControlSolution && it != MeterSkip.TooOld }
    Note(
        if (attention) VoltikIcons.Warn else VoltikIcons.Check, lines.joinToString("\n"),
        Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, risk = attention,
    )
}

@Composable
private fun Problem(p: MeterProblem) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val cannotOpen = stringResource(R.string.meter_cannot_open)
    Note(
        VoltikIcons.Warn,
        stringResource(
            when (p) {
                MeterProblem.NotAllowed -> if (Build.VERSION.SDK_INT >= 31) R.string.meter_not_allowed else R.string.meter_not_allowed_location
                MeterProblem.SearchFailed -> R.string.meter_search_failed
                MeterProblem.BluetoothOff -> R.string.meter_bluetooth_off
                MeterProblem.LocationOff -> R.string.meter_location_off
                MeterProblem.Unsupported -> R.string.meter_unsupported
                MeterProblem.OutOfReach -> R.string.meter_out_of_reach
                MeterProblem.NotPaired -> R.string.meter_not_paired
                MeterProblem.NotSupported -> R.string.meter_not_supported
                MeterProblem.Interrupted -> R.string.meter_interrupted
            },
        ),
        Modifier.padding(bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        risk = true,
    )
    val settings = when (p) {
        MeterProblem.NotAllowed -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        MeterProblem.BluetoothOff, MeterProblem.NotPaired -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        MeterProblem.LocationOff -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        else -> null
    }
    if (settings != null) {
        VButton(stringResource(R.string.meter_open_settings), { if (!context.opens(settings)) toaster.show(cannotOpen) }, variant = BtnVariant.Ghost, small = true)
    } else Gap(6.dp)
}

private fun Context.opens(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
}
