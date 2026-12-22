package com.voltikhealth.app.ui.patient

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.voltikhealth.app.R
import com.voltikhealth.app.devices.linkedShares
import com.voltikhealth.app.devices.openHealthConnect
import com.voltikhealth.app.devices.openHealthConnectInStore
import com.voltikhealth.app.devices.permissionsFor
import com.voltikhealth.app.domain.BackgroundRead
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.HealthSupport
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.ShareToggle
import com.voltikhealth.app.domain.WatchSharing
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.StatusDot
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.VSwitch
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "Dispositivos": what is connected, and what the watch shares through Health Connect. */
@Composable
fun DevicesScreen() {
    val env = LocalEnv.current
    val repo = env.repos.devices
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val devices = rememberLoad { repo.devices() }
    val sharing = rememberLoad { repo.sharing() }
    var removing by remember { mutableStateOf<Device?>(null) }
    val searching = stringResource(R.string.devices_searching)
    val removeFailed = stringResource(R.string.device_remove_failed)
    // Permissions can change in the phone's settings while the app is behind.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { sharing.reload() }
    // A sync ended, maybe the background one: there may be a new watch.
    LaunchedEffect(repo) {
        repo.sharingChanges.collect {
            sharing.reload()
            devices.reload()
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.profile_devices)) { env.back() }
        ScrollBody {
            Loaded(devices) { list ->
                VList(Modifier.padding(bottom = 4.dp), empty = { ListEmpty(stringResource(R.string.devices_empty)) }) {
                    list.forEach { d -> row { DeviceRow(d) { removing = d } } }
                }
            }
            Loaded(sharing) { s ->
                val noWatch = devices.value?.none { it.kind.isWearable } == true
                WatchSharingSection(s, noWatch) { sharing.reload() }
            }
            // The example data has no meter to look for.
            if (env.isDemo) VButton(stringResource(R.string.devices_add), { toaster.show(searching) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Bt)
            else MeterSection { devices.reload() }
        }
    }
    removing?.let { d ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.device_remove_title, d.model)) },
            text = { Text(stringResource(if (d.kind.isWearable) R.string.device_remove_body_watch else R.string.device_remove_body)) },
            confirmButton = {
                TextButton({
                    removing = null
                    scope.launch {
                        repo.remove(d).onFailure { toaster.show(removeFailed) }
                        devices.reload()
                        sharing.reload()
                    }
                }) { Text(stringResource(R.string.device_remove), color = VoltikTheme.colors.low.fg) }
            },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** The time, moving: "agora" must not stay on a screen that is left open. */
@Composable
internal fun rememberNow(): Instant {
    val clock = LocalEnv.current.clock
    val now by produceState(clock.instant()) {
        while (true) {
            delay(CLOCK_TICK_MS)
            value = clock.instant()
        }
    }
    return now
}

private const val CLOCK_TICK_MS = 30_000L

private val DeviceKind.isWearable get() = this == DeviceKind.Smartwatch || this == DeviceKind.Smartband

@Composable
private fun DeviceRow(d: Device, onRemove: () -> Unit) {
    val c = VoltikTheme.colors
    val now = rememberNow()
    val ok = d.status == DeviceStatus.Active
    // Only a sensor has a connection to lose. A watch or a meter is "active" in the API until it is
    // removed, also in a drawer: green and "Ligado" would say more than anyone knows.
    val live = d.kind == DeviceKind.CgmSensor || !ok
    val title = when (d.kind) {
        DeviceKind.CgmSensor -> stringResource(R.string.device_sensor)
        DeviceKind.Smartwatch -> stringResource(R.string.device_watch)
        DeviceKind.Smartband -> stringResource(R.string.device_band)
        DeviceKind.Glucometer -> stringResource(R.string.device_meter)
        DeviceKind.Unknown -> d.model
    }
    val sub = when {
        d.lastSyncedAt == null -> d.model
        d.kind == DeviceKind.CgmSensor -> stringResource(R.string.device_sensor_sub, ago(d.lastSyncedAt, now))
        d.kind.isWearable -> stringResource(R.string.device_watch_sub, d.model, ago(d.lastSyncedAt, now))
        else -> d.model
    }
    // Not the sensor: that one is replaced, not removed.
    Li(title, sub, lead = { StatusDot(if (!live) c.stale.dot else if (ok) c.inRange.dot else c.low.dot) }, onClick = onRemove.takeIf { d.kind.isWearable || d.kind == DeviceKind.Glucometer }) {
        Chip(
            stringResource(if (!live) R.string.device_linked else if (ok) R.string.device_connected else R.string.device_disconnected),
            if (!live) ChipKind.Plain else if (ok) ChipKind.Ok else ChipKind.Risk,
            compact = true,
        )
    }
}

/**
 * The switches of what the watch shares. Turning one on asks for its Health Connect
 * permissions first, so a switch that is on is always something the app may read.
 */
@Composable
private fun WatchSharingSection(s: WatchSharing, noWatch: Boolean, reload: () -> Unit) {
    val env = LocalEnv.current
    val now = rememberNow()
    val repo = env.repos.devices
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    // Saved: Android may recreate the screen while the permission dialog is over it.
    var asked by rememberSaveable { mutableStateOf<Set<ShareKind>?>(null) }
    var refused by rememberSaveable { mutableStateOf<Set<ShareKind>>(emptySet()) }
    var backgroundRefused by rememberSaveable { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    val saveFailed = stringResource(R.string.error_rejected_title)
    val syncFailed = stringResource(R.string.devices_sync_failed)
    val cannotOpen = stringResource(R.string.devices_cannot_open)

    fun sync(tell: Boolean) = scope.launch {
        syncing = true
        try {
            repo.syncNow().onFailure { if (tell) toaster.show(syncFailed) }
        } finally {
            syncing = false
        }
        reload()
    }

    fun save(kinds: Set<ShareKind>, on: Boolean) = scope.launch {
        repo.setShared(kinds, on).onSuccess { sync(tell = false) }.onFailure { toaster.show(saveFailed) }
        reload()
    }

    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        val kinds = asked.orEmpty()
        asked = null
        scope.launch {
            // Asked again instead of using the answer, which leaves out what was already allowed.
            val answer = repo.sharing().getOrElse {
                toaster.show(saveFailed)
                return@launch
            }
            backgroundRefused = answer.background == BackgroundRead.Missing
            refused = if (answer.toggles.any { it.kind in kinds && !it.allowed }) kinds else emptySet()
            if (kinds.isNotEmpty() && refused.isEmpty()) save(kinds, on = true) else reload()
        }
    }

    fun ask(kinds: Set<ShareKind>) {
        asked = kinds
        permissions.launch(permissionsFor(kinds, background = s.background == BackgroundRead.Missing))
    }

    fun change(kind: ShareKind, on: Boolean) {
        val kinds = linkedShares(kind, on)
        if (on && s.toggles.any { it.kind in kinds && !it.allowed }) ask(kinds) else save(kinds, on)
    }

    Sect(stringResource(R.string.devices_shared))
    when (s.support) {
        HealthSupport.Unavailable -> {
            Note(VoltikIcons.Info, stringResource(R.string.devices_hc_unavailable), Modifier.padding(bottom = 14.dp))
            return
        }
        HealthSupport.UpdateRequired -> {
            Note(VoltikIcons.Info, stringResource(R.string.devices_hc_update), Modifier.padding(bottom = 10.dp))
            VButton(stringResource(R.string.devices_hc_install), { if (!openHealthConnectInStore(context)) toaster.show(cannotOpen) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Download)
            Gap(14.dp)
            return
        }
        HealthSupport.Available -> Unit
    }
    VList(Modifier.padding(bottom = 10.dp)) {
        s.toggles.forEach { t ->
            row {
                val label = shareName(t.kind)
                Li(label, shareDetail(t)) { VSwitch(t.on && t.allowed, { change(t.kind, it) }, label) }
            }
        }
    }

    val active = s.toggles.filter { it.on && it.allowed }
    val takenAway = s.toggles.filter { it.on && !it.allowed }.map { it.kind }.toSet()
    if (takenAway.isNotEmpty() || s.toggles.any { it.kind in refused && !it.allowed }) {
        Note(VoltikIcons.Lock, stringResource(R.string.devices_not_allowed), Modifier.padding(bottom = 4.dp))
        VButton(stringResource(R.string.devices_open_hc), { if (!openHealthConnect(context)) toaster.show(cannotOpen) }, variant = BtnVariant.Ghost, small = true)
        // Chosen before and taken away in Health Connect: allowed there again, it would go on by itself.
        if (takenAway.isNotEmpty()) VButton(stringResource(R.string.devices_stop_sharing), { save(takenAway, on = false) }, variant = BtnVariant.Ghost, small = true)
    }
    if (active.isEmpty()) {
        Gap(4.dp)
        return
    }
    if (s.background == BackgroundRead.Missing) {
        Note(VoltikIcons.Info, stringResource(R.string.devices_background_missing), Modifier.padding(bottom = 4.dp))
        // After a few refusals Health Connect no longer asks: then only its own settings can allow it.
        if (backgroundRefused) VButton(stringResource(R.string.devices_open_hc), { if (!openHealthConnect(context)) toaster.show(cannotOpen) }, variant = BtnVariant.Ghost, small = true)
        else VButton(stringResource(R.string.devices_background_allow), { ask(emptySet()) }, variant = BtnVariant.Ghost, small = true)
    } else if (s.background == BackgroundRead.Unsupported) {
        Note(VoltikIcons.Info, stringResource(R.string.devices_background_unsupported), Modifier.padding(bottom = 10.dp))
    }
    if (s.removedWatch) {
        Note(VoltikIcons.Watch, stringResource(R.string.devices_removed), Modifier.padding(bottom = 4.dp))
        VButton(stringResource(R.string.devices_reconnect), {
            scope.launch { repo.reconnectWatches().onSuccess { sync(tell = true) }.onFailure { toaster.show(saveFailed) } }
        }, variant = BtnVariant.Ghost, small = true)
    } else if (noWatch && s.lastSyncAt != null) {
        Note(VoltikIcons.Watch, stringResource(R.string.devices_no_watch), Modifier.padding(bottom = 10.dp))
    }
    if (s.failed) Note(VoltikIcons.Warn, stringResource(R.string.devices_failed), Modifier.padding(bottom = 10.dp), risk = true)
    if (s.refused > 0) Note(VoltikIcons.Info, pluralStringResource(R.plurals.devices_refused, s.refused, s.refused), Modifier.padding(bottom = 10.dp))
    Muted(
        s.lastSyncAt?.let { stringResource(R.string.devices_last_sync, ago(it, now)) } ?: stringResource(R.string.devices_never_synced),
        Modifier.padding(bottom = 10.dp),
    )
    VButton(stringResource(R.string.devices_sync), { sync(tell = true) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Refresh, loading = syncing)
    Gap(14.dp)
}

@Composable
private fun shareName(kind: ShareKind): String = stringResource(
    when (kind) {
        ShareKind.HeartRate -> R.string.share_heart_rate
        ShareKind.Steps -> R.string.share_steps
        ShareKind.Effort -> R.string.share_effort
        ShareKind.Glucose -> R.string.share_glucose
        ShareKind.Sleep -> R.string.share_sleep
    },
)

/** What is really sent, where the name alone does not say it. */
@Composable
private fun shareDetail(t: ShareToggle): String? = when (t.kind) {
    ShareKind.Steps -> stringResource(R.string.share_steps_sub)
    ShareKind.Effort -> stringResource(R.string.share_effort_sub)
    ShareKind.Glucose -> stringResource(R.string.share_glucose_sub)
    ShareKind.HeartRate, ShareKind.Sleep -> null
}
