package com.voltikhealth.app.ui.patient

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.apiCall
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.devices.linkedShares
import com.voltikhealth.app.devices.openHealthConnect
import com.voltikhealth.app.devices.openHealthConnectInStore
import com.voltikhealth.app.devices.permissionsFor
import com.voltikhealth.app.domain.BackgroundRead
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.HealthSupport
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.SyncResult
import com.voltikhealth.app.domain.WatchSharing
import com.voltikhealth.app.domain.statusOf
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BarH
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.Kept
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.Loadable
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.RefreshEvery
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.StatusChip
import com.voltikhealth.app.ui.kit.Steps
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.ago
import com.voltikhealth.app.ui.kit.currentLocale
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.rememberClock
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.root.FingerstickRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.SensorRoute
import com.voltikhealth.app.ui.theme.Manrope
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The glucose sensor, its last value, the watch and anything else that is connected. */
class DevicesData(val sensor: Device?, val reading: GlucoseReading?, val others: List<Device>, val heart: HeartRate?) {
    val wearables: List<Device> get() = others.filter { it.kind.isWearable }
    val meters: List<Device> get() = others.filter { it.kind == DeviceKind.Glucometer }
}

private val DeviceKind.isWearable get() = this == DeviceKind.Smartwatch || this == DeviceKind.Smartband

private suspend fun loadDevices(repos: Repositories, now: Instant): Result<DevicesData> = apiCall {
    coroutineScope {
        val devices = async { repos.devices.devices().getOrThrow() }
        val heart = async { repos.devices.latestHeartRate().getOrNull() }
        val all = devices.await()
        val sensor = currentSensor(all)
        // Only values of this sensor count: not a finger-prick, nor what the one before it sent.
        fun ofSensor(r: GlucoseReading) = r.source != ReadingSource.Fingerstick && sensor?.startedAt?.isAfter(r.measuredAt) != true
        val reading = if (sensor == null || sensor.status == DeviceStatus.WarmingUp) null else {
            val latest = repos.glucose.latest().getOrThrow()
            if (latest == null || ofSensor(latest)) latest
            else repos.glucose.range(now.minus(Duration.ofHours(24)), now.plusSeconds(1)).getOrThrow().lastOrNull(::ofSensor)
        }
        DevicesData(sensor, reading, all.filter { it.kind != DeviceKind.CgmSensor }, heart.await())
    }
}

/** The devices, asked again every minute while the screen is open, and the time that makes a value old. */
@Composable
fun rememberDevices(): Pair<Loadable<DevicesData>, Instant> {
    val env = LocalEnv.current
    val kept = remember { Kept<DevicesData>() }
    val load = rememberLoad(env.requests.version) {
        // A refresh that fails keeps what was there: the age of each value is always on screen.
        loadDevices(env.repos, env.clock.instant()).recoverCatching { e -> kept.value?.takeIf { e != AppError.SignedOut } ?: throw e }
    }
    val newest = load.value
    SideEffect { if (newest != null) kept.value = newest }
    RefreshEvery(REFRESH_MS, env.online) { if (load.state !is Load.Loading) load.reload() }
    return load to rememberClock(env.clock, NOW_TICK_MS)
}

/** One line on the sensor, for the profile. */
@Composable
fun sensorLine(d: DevicesData, now: Instant): String {
    val sensor = d.sensor ?: return s(R.string.sensor_line_none)
    return when (sensorInfo(listOf(sensor), d.reading, now, LocalEnv.current.clock.zone, LocalEnv.current.online).state) {
        SensorState.Connected -> sensor.sensorExpiresAt?.let { s(R.string.sensor_line_on, shortDate(it.atZone(LocalEnv.current.clock.zone).toLocalDate())) } ?: s(R.string.sensor_line_on_short)
        SensorState.WarmingUp -> s(R.string.sensor_line_warming)
        SensorState.NoData -> s(R.string.sensor_line_waiting)
        SensorState.None, SensorState.Unknown -> s(R.string.sensor_line_none)
        SensorState.Lost -> s(R.string.sensor_line_lost)
        SensorState.Ended -> s(R.string.sensor_line_ended)
        SensorState.Delayed -> s(R.string.dexcom_line_on)
        SensorState.SignIn -> s(R.string.dexcom_off_title)
    }
}

/** What "Ligar novo dispositivo" can connect. */
enum class NewDevice { Sensor, Dexcom, Wearable, Meter }

/** What was chosen in "Ligar novo dispositivo", until the part of the screen that connects it takes it. */
class ConnectRequest { var asked by mutableStateOf<NewDevice?>(null) }

/**
 * "Dispositivos": the glucose sensor first, then the watch and what it shares, then the
 * finger-prick meter. Everything can be synced now, disconnected and connected again.
 */
@Composable
fun DevicesScreen() {
    val env = LocalEnv.current
    val repo = env.repos.devices
    val (load, now) = rememberDevices()
    val sharing = rememberLoad(env.requests.version) { repo.sharing() }
    var removing by remember { mutableStateOf<Device?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val request = remember { ConnectRequest() }
    val reload = { load.reload(); sharing.reload() }
    // Permissions can change in the phone's settings while the app is behind.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { sharing.reload() }
    val connectingDexcom = dexcomAnswered()
    // A sync ended, maybe the background one: there may be a new watch.
    LaunchedEffect(repo) { repo.sharingChanges.collect { reload() } }
    Page(s(R.string.devices_title), { env.back() }, foot = {
        VButton(s(R.string.devices_add), { choosing = true }, full = true, icon = VoltikIcons.Plus)
    }) {
        if (connectingDexcom) Note(VoltikIcons.Clock, s(R.string.dexcom_finishing), Modifier.padding(bottom = 12.dp))
        Loaded(load) { d -> if (d.sensor != null) SensorCard(d.sensor, d.reading, now) { env.go(SensorRoute) } else NoSensorCard() }
        SyncBlock(sharing.value, load.value?.sensor?.fromDexcom == true, now, reload)
        val d = load.value
        if (d != null) {
            Sect(s(R.string.devices_wearables))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                d.wearables.forEach { w -> WearableCard(w, d.heart.takeIf { d.wearables.size == 1 }, heartShared = sharing.value?.toggles?.firstOrNull { it.kind == ShareKind.HeartRate }?.let { it.on && it.allowed }, now) { removing = w } }
                if (d.wearables.isEmpty()) VList { row { ListEmpty(s(R.string.watch_none)) } }
            }
        }
        // Chosen and kept on the phone: they work without the internet, whatever happened to the list above.
        Loaded(sharing) { WatchSharingSection(it, noWatch = d?.wearables?.isEmpty() == true, request, reload) }
        MeterSection(d?.meters.orEmpty(), request, onRemove = { removing = it }) { load.reload() }
        if (d != null) {
            val rest = d.others.filter { !it.kind.isWearable && it.kind != DeviceKind.Glucometer }
            if (rest.isNotEmpty()) {
                Sect(s(R.string.devices_other))
                VList { rest.forEach { o -> row { Li(o.model, dataLine(o, now), lead = { LeadIcon(VoltikIcons.Bt) }) } } }
            }
        }
    }
    removing?.let { d -> RemoveSheet(d, glucoseShared = sharing.value?.toggles?.any { it.kind == ShareKind.Glucose && it.on } == true, { removing = null }) { env.changed() } }
    if (choosing) NewDeviceSheet(load.value?.sensor, sharing.value, { choosing = false }) { choosing = false; request.asked = it }
}

/** "Relógio", "Pulseira"… the word for the kind of device. */
@Composable
internal fun deviceName(d: Device): String = when (d.kind) {
    DeviceKind.CgmSensor -> s(R.string.sensor_title)
    DeviceKind.Smartwatch -> s(R.string.device_watch)
    DeviceKind.Smartband -> s(R.string.device_band)
    DeviceKind.Glucometer -> s(R.string.device_meter)
    DeviceKind.Unknown -> d.model
}

/** When everything was last brought up to date, and "Sincronizar agora". */
@Composable
private fun SyncBlock(sharing: WatchSharing?, dexcom: Boolean, now: Instant, reload: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var syncing by remember { mutableStateOf(false) }
    // This button asks the watch and the meter. The API is who asks Dexcom.
    val done = s(if (dexcom) R.string.dexcom_synced else R.string.devices_synced)
    val updated = s(if (dexcom) R.string.dexcom_synced else R.string.devices_updated)
    val running = s(R.string.devices_syncing)
    val failed = s(R.string.devices_sync_failed)
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VButton(s(R.string.devices_sync), {
            syncing = true
            env.scope.launch {
                val result = if (env.online) env.repos.devices.syncNow() else Result.failure(AppError.Offline)
                // The sensor's values come from the account: only an answer from it makes this true.
                val answered = result.isSuccess && env.repos.glucose.latest().isSuccess
                syncing = false
                toaster.show(if (!answered) failed else when (result.getOrThrow()) { SyncResult.Done -> done; SyncResult.Nothing -> updated; SyncResult.Running -> running })
                if (result.isSuccess) env.changed() else reload()
            }
        }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Refresh, loading = syncing)
        sharing?.lastSyncAt?.let { Muted(s(R.string.devices_last_sync, ago(it, now)), Modifier.fillMaxWidth().padding(horizontal = 4.dp)) }
    }
}

/** A watch or a band: its last data, the heart rate and the way to disconnect it. */
@Composable
private fun WearableCard(d: Device, heart: HeartRate?, heartShared: Boolean?, now: Instant, onRemove: () -> Unit) {
    val c = VoltikTheme.colors
    // The API keeps a watch as active until it is removed, also in a drawer: only recent data says it is working.
    val recent = d.status == DeviceStatus.Active && d.lastSyncedAt != null && Duration.between(d.lastSyncedAt, now).toHours() < WEARABLE_RECENT_HOURS &&
        // That is when it was sent. Measurements of days ago may only be sent now.
        (heart == null || Duration.between(heart.measuredAt, now).toHours() < WEARABLE_RECENT_HOURS)
    VCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(VoltikIcons.Watch, size = 52.dp, radius = 16.dp, iconSize = 28.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Display(deviceName(d), 19)
                if (recent) Chip(s(R.string.device_connected), ChipKind.Ok, icon = VoltikIcons.Check, compact = true)
                else Chip(s(R.string.device_quiet), ChipKind.Plain, icon = VoltikIcons.Clock, compact = true)
            }
        }
        if (heart != null || heartShared == false) Row(Modifier.padding(top = 14.dp).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(VoltikIcons.Heart, null, Modifier.size(24.dp), tint = c.interactive)
            Column(Modifier.weight(1f)) {
                Muted(s(R.string.heart_title))
                if (heart != null) ValueAndAge(s(R.string.heart_bpm, heart.bpm), 20, ago(heart.measuredAt, now), c.textPrimary)
                else Body(s(R.string.heart_off))
            }
        }
        Muted(listOfNotNull(d.model, dataLine(d, now)).joinToString("\n"), Modifier.padding(top = 12.dp), size = 16)
        VButton(s(R.string.device_remove), onRemove, Modifier.padding(top = 12.dp), variant = BtnVariant.Soft, small = true, full = true)
    }
}

private const val WEARABLE_RECENT_HOURS = 3L

/** Asks before disconnecting, and says what happens to what was already sent. */
@Composable
private fun RemoveSheet(d: Device, glucoseShared: Boolean, onDismiss: () -> Unit, onRemoved: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    var busy by remember { mutableStateOf(false) }
    val title = when (d.kind) {
        DeviceKind.CgmSensor -> s(R.string.dexcom_remove_title)
        DeviceKind.Smartband -> s(R.string.device_off_band)
        DeviceKind.Glucometer -> s(R.string.device_off_meter)
        else -> s(R.string.device_off_watch)
    }
    val done = when (d.kind) {
        DeviceKind.CgmSensor -> s(R.string.dexcom_removed)
        DeviceKind.Smartband -> s(R.string.device_off_band_done)
        DeviceKind.Glucometer -> s(R.string.device_off_meter_done)
        else -> s(R.string.device_off_watch_done)
    }
    val failed = s(R.string.device_remove_failed)
    Sheet(onDismiss, title) {
        Body(s(R.string.device_off_body))
        if (d.fromDexcom) Body(s(R.string.dexcom_remove_there), Modifier.padding(top = 8.dp))
        if (d.kind.isWearable && glucoseShared) Body(s(R.string.device_off_glucose), Modifier.padding(top = 8.dp))
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VButton(s(R.string.device_remove), {
                busy = true
                env.scope.launch {
                    env.repos.devices.remove(d).onSuccess { toaster.show(done); onRemoved() }.onFailure { toaster.show(failed) }
                    onDismiss()
                }
            }, variant = BtnVariant.Danger, full = true, loading = busy)
            VButton(s(R.string.action_cancel), onDismiss, variant = BtnVariant.Soft, full = true)
        }
    }
}

/** "Ligar novo dispositivo": which one, and what has to be done for it. */
@Composable
private fun NewDeviceSheet(current: Device?, sharing: WatchSharing?, onDismiss: () -> Unit, onConnect: (NewDevice) -> Unit) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val cannotOpen = s(R.string.devices_cannot_open)
    var kind by rememberSaveable { mutableStateOf<NewDevice?>(null) }
    val title = when (kind) {
        null -> s(R.string.new_title)
        NewDevice.Sensor -> s(R.string.sensor_title)
        NewDevice.Dexcom -> s(R.string.dexcom_title)
        NewDevice.Wearable -> s(R.string.new_wearable)
        NewDevice.Meter -> s(R.string.device_meter)
    }
    Sheet(onDismiss, title) {
        val chosen = kind
        if (chosen == null) {
            VList(Modifier.padding(top = 6.dp)) {
                row { Li(s(R.string.sensor_title), s(R.string.new_sensor_sub), lead = { LeadIcon(VoltikIcons.Sensor) }, onClick = { kind = NewDevice.Sensor }) }
                row { Li(s(R.string.dexcom_title), s(R.string.dexcom_sub), lead = { LeadIcon(VoltikIcons.Globe) }, onClick = { kind = NewDevice.Dexcom }) }
                row { Li(s(R.string.new_wearable), s(R.string.new_wearable_sub), lead = { LeadIcon(VoltikIcons.Watch) }, onClick = { kind = NewDevice.Wearable }) }
                row { Li(s(R.string.device_meter), s(R.string.new_meter_sub), lead = { LeadIcon(VoltikIcons.Drop) }, onClick = { onConnect(NewDevice.Meter) }) }
            }
            return@Sheet
        }
        if (chosen == NewDevice.Dexcom) return@Sheet DexcomPage(current, onDismiss)
        val sensor = chosen == NewDevice.Sensor
        if (sensor && current != null && (current.fromDexcom || current.status == DeviceStatus.Active || current.status == DeviceStatus.WarmingUp)) {
            Body(s(if (current.fromDexcom) R.string.new_sensor_dexcom else R.string.new_sensor_has))
            VButton(s(R.string.action_ok), onDismiss, Modifier.padding(top = 18.dp), full = true)
            return@Sheet
        }
        if (sensor) {
            Body(s(R.string.new_sensor_how))
            Body(s(R.string.new_sensor_late), Modifier.padding(top = 8.dp), bold = true)
        } else Steps(
            listOf(
                s(R.string.new_wearable_1),
                s(R.string.new_wearable_2),
                s(R.string.new_wearable_3),
            ),
        )
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (sharing?.support) {
                HealthSupport.Available -> VButton(if (sensor) s(R.string.new_sensor_yes) else s(R.string.new_connect), { onConnect(chosen) }, full = true)
                HealthSupport.UpdateRequired -> {
                    Note(VoltikIcons.Info, s(R.string.devices_hc_update))
                    VButton(s(R.string.devices_hc_install), { if (!openHealthConnectInStore(context)) toaster.show(cannotOpen) }, full = true, icon = VoltikIcons.Download)
                }
                HealthSupport.Unavailable -> Note(VoltikIcons.Info, s(R.string.new_no_hc))
                null -> Note(VoltikIcons.Info, s(R.string.new_unknown))
            }
            VButton(s(R.string.action_cancel), onDismiss, variant = BtnVariant.Soft, full = true)
        }
    }
}

/**
 * What the watch shares. Turning a switch on asks for its Health Connect permissions
 * first, so a switch that is on is always something the app may read.
 */
@Composable
private fun WatchSharingSection(sh: WatchSharing, noWatch: Boolean, request: ConnectRequest, reload: () -> Unit) {
    val env = LocalEnv.current
    val repo = env.repos.devices
    val context = LocalContext.current
    val toaster = LocalToaster.current
    // Saved: Android may recreate the screen while the permission dialog is over it.
    var waiting by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var connecting by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var backgroundRefused by rememberSaveable { mutableStateOf(false) }
    val saveFailed = s(R.string.error_rejected_title)
    val syncFailed = s(R.string.devices_sync_failed)
    val cannotOpen = s(R.string.devices_cannot_open)
    val connected = s(R.string.device_sharing_on)

    suspend fun sync(tell: Boolean) {
        repo.syncNow().onFailure { if (tell) toaster.show(syncFailed) }
        env.changed()
    }

    fun save(kinds: Set<ShareKind>, on: Boolean, tell: Boolean = false) = env.scope.launch {
        // Connecting a watch also takes back one that was disconnected.
        if (tell && sh.removedWatch && kinds.any { it != ShareKind.Glucose }) repo.reconnectWatches()
        repo.setShared(kinds, on).onSuccess { if (tell) toaster.show(connected); sync(tell = false) }.onFailure { toaster.show(saveFailed); reload() }
    }

    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        val kinds = waiting.orEmpty().map(ShareKind::valueOf).toSet()
        val tell = connecting
        waiting = null
        connecting = false
        env.scope.launch {
            // Asked again instead of using the answer, which leaves out what was already allowed.
            val answer = repo.sharing().getOrElse {
                toaster.show(saveFailed)
                return@launch
            }
            backgroundRefused = answer.background == BackgroundRead.Missing
            refused = if (answer.toggles.any { it.kind in kinds && !it.allowed }) kinds.map { it.name } else emptyList()
            if (kinds.isNotEmpty() && refused.isEmpty()) save(kinds, on = true, tell) else reload()
        }
    }

    fun ask(kinds: Set<ShareKind>) {
        waiting = kinds.map { it.name }
        permissions.launch(permissionsFor(kinds, background = sh.background == BackgroundRead.Missing))
    }

    fun change(kinds: Set<ShareKind>, on: Boolean, tell: Boolean = false) {
        connecting = tell
        if (on && sh.toggles.any { it.kind in kinds && !it.allowed }) ask(kinds) else save(kinds, on, tell)
    }

    LaunchedEffect(request.asked) {
        val kinds = when (request.asked) {
            NewDevice.Wearable -> setOf(ShareKind.HeartRate, ShareKind.Steps, ShareKind.Effort)
            NewDevice.Sensor -> setOf(ShareKind.Glucose)
            NewDevice.Meter, NewDevice.Dexcom, null -> return@LaunchedEffect
        }
        request.asked = null
        if (sh.support == HealthSupport.Available) change(kinds, on = true, tell = true)
    }

    if (sh.removedWatch) {
        Note(VoltikIcons.Watch, s(R.string.devices_removed), Modifier.padding(top = 12.dp))
        VButton(s(R.string.devices_reconnect), {
            env.scope.launch {
                // Disconnecting the last one also stopped the sharing: both come back.
                val kinds = setOf(ShareKind.HeartRate, ShareKind.Steps, ShareKind.Effort)
                if (sh.toggles.none { it.kind in kinds && it.on }) change(kinds, on = true, tell = true)
                else repo.reconnectWatches().onSuccess { sync(tell = true) }.onFailure { toaster.show(saveFailed) }
            }
        }, Modifier.padding(top = 8.dp), variant = BtnVariant.Soft, small = true, full = true)
    }

    Sect(s(R.string.devices_shared))
    when (sh.support) {
        HealthSupport.Unavailable -> return Note(VoltikIcons.Info, s(R.string.devices_hc_unavailable))
        HealthSupport.UpdateRequired -> {
            Note(VoltikIcons.Info, s(R.string.devices_hc_update), Modifier.padding(bottom = 10.dp))
            return VButton(s(R.string.devices_hc_install), { if (!openHealthConnectInStore(context)) toaster.show(cannotOpen) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Download)
        }
        HealthSupport.Available -> Unit
    }
    VList {
        sh.toggles.forEach { t ->
            row { Toggle(shareIcon(t.kind), shareName(t.kind), shareDetail(t.kind), t.on && t.allowed) { on -> change(linkedShares(t.kind, on), on) } }
        }
    }
    val notes: List<@Composable () -> Unit> = buildList {
        val takenAway = sh.toggles.filter { it.on && !it.allowed }.map { it.kind }.toSet()
        if (takenAway.isNotEmpty() || sh.toggles.any { it.kind.name in refused && !it.allowed }) add {
            Note(VoltikIcons.Lock, s(R.string.devices_not_allowed))
            VButton(s(R.string.devices_open_hc), { if (!openHealthConnect(context)) toaster.show(cannotOpen) }, variant = BtnVariant.Ghost, small = true)
            // Chosen before and taken away in Health Connect: allowed there again, it would go on by itself.
            if (takenAway.isNotEmpty()) VButton(s(R.string.devices_stop_sharing), { save(takenAway, on = false) }, variant = BtnVariant.Ghost, small = true)
        }
        if (sh.toggles.none { it.on && it.allowed }) return@buildList
        if (sh.background == BackgroundRead.Missing) add {
            Note(VoltikIcons.Info, s(R.string.devices_background_missing))
            // After a few refusals Health Connect no longer asks: then only its own settings can allow it.
            if (backgroundRefused) VButton(s(R.string.devices_open_hc), { if (!openHealthConnect(context)) toaster.show(cannotOpen) }, variant = BtnVariant.Ghost, small = true)
            else VButton(s(R.string.devices_background_allow), { ask(emptySet()) }, variant = BtnVariant.Ghost, small = true)
        } else if (sh.background == BackgroundRead.Unsupported) add { Note(VoltikIcons.Info, s(R.string.devices_background_unsupported)) }
        if (noWatch && !sh.removedWatch && sh.lastSyncAt != null) add { Note(VoltikIcons.Watch, s(R.string.devices_no_watch)) }
        if (sh.failed) add { Note(VoltikIcons.Warn, s(R.string.devices_failed), risk = true) }
        if (sh.refused > 0) add { Note(VoltikIcons.Info, pluralStringResource(R.plurals.devices_refused, sh.refused, sh.refused)) }
    }
    notes.forEach { note -> Column(Modifier.padding(top = 10.dp)) { note() } }
}

private fun shareIcon(kind: ShareKind) = when (kind) {
    ShareKind.HeartRate -> VoltikIcons.Heart
    ShareKind.Steps -> VoltikIcons.Run
    ShareKind.Effort -> VoltikIcons.Chart
    ShareKind.Glucose -> VoltikIcons.Sensor
    ShareKind.Sleep -> VoltikIcons.Moon
}

@Composable
private fun shareName(kind: ShareKind): String = when (kind) {
    ShareKind.HeartRate -> s(R.string.share_heart_rate)
    ShareKind.Steps -> s(R.string.share_steps)
    ShareKind.Effort -> s(R.string.share_effort)
    ShareKind.Glucose -> s(R.string.share_glucose)
    ShareKind.Sleep -> s(R.string.share_sleep)
}

/** What is really sent, where the name alone does not say it. */
@Composable
private fun shareDetail(kind: ShareKind): String? = when (kind) {
    ShareKind.Steps -> s(R.string.share_steps_sub)
    ShareKind.Effort -> s(R.string.share_effort_sub)
    ShareKind.Glucose -> s(R.string.share_glucose_sub)
    ShareKind.HeartRate, ShareKind.Sleep -> null
}

/** The time, moving: "agora" must not stay on a screen that is left open. */
@Composable
internal fun rememberNow(): Instant {
    return rememberClock(LocalEnv.current.clock, NOW_TICK_MS)
}

private const val NOW_TICK_MS = 30_000L

/** "Sensor de glicemia": how it is, what to do when it goes quiet and when to change it. */
@Composable
fun SensorScreen() {
    val env = LocalEnv.current
    val context = LocalContext.current
    val (load, now) = rememberDevices()
    var removing by remember { mutableStateOf<Device?>(null) }
    removing?.let { d -> RemoveSheet(d, glucoseShared = false, { removing = null }) { env.changed(); env.back() } }
    Page(s(R.string.sensor_title), { env.back() }) {
        Loaded(load) { d ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (d.sensor != null) SensorCard(d.sensor, d.reading, now) else NoSensorCard(button = false)
                // Nothing near the phone brings back the values of an account.
                if (d.sensor?.fromDexcom == true) VCard {
                    Display(s(R.string.dexcom_how_title), 19, Modifier.padding(bottom = 8.dp).semantics { heading() })
                    Body(s(R.string.dexcom_how_body))
                    Body(s(R.string.dexcom_not_alarms), Modifier.padding(top = 8.dp), bold = true)
                    VButton(s(R.string.log_fingerstick), { env.go(FingerstickRoute) }, Modifier.padding(top = 14.dp), variant = BtnVariant.Soft, small = true, full = true, icon = VoltikIcons.Drop)
                    VButton(s(R.string.dexcom_remove), { removing = d.sensor }, Modifier.padding(top = 8.dp), variant = BtnVariant.Soft, small = true, full = true)
                } else VCard {
                    Display(s(R.string.sensor_lost_title), 19, Modifier.padding(bottom = 12.dp).semantics { heading() })
                    Steps(
                        listOf(
                            s(R.string.sensor_lost_1),
                            s(R.string.sensor_lost_2),
                            s(R.string.sensor_lost_3),
                        ),
                    )
                    VButton(s(R.string.sensor_bluetooth), {
                        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    }, Modifier.padding(top = 8.dp), variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Bt)
                    VButton(s(R.string.log_fingerstick), { env.go(FingerstickRoute) }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Drop)
                }
                VCard {
                    Display(s(R.string.sensor_differs_title), 19, Modifier.padding(bottom = 8.dp).semantics { heading() })
                    Body(s(if (d.sensor?.fromDexcom == true) R.string.dexcom_differs_body else R.string.sensor_differs_body))
                    Body(s(if (d.sensor?.fromDexcom == true) R.string.dexcom_differs_do else R.string.sensor_differs_do), Modifier.padding(top = 8.dp), bold = true)
                }
                VCard {
                    Display(s(R.string.sensor_when_title), 19, Modifier.padding(bottom = 8.dp).semantics { heading() })
                    Body(
                        d.sensor?.sensorExpiresAt?.let { s(R.string.sensor_when_date, dateInSentence(dayOf(it))) }
                            ?: s(R.string.sensor_when_none),
                    )
                    Body(s(R.string.sensor_when_new), Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/** "domingo, 6 de dezembro" in the middle of a sentence; English keeps its capital. */
@Composable
private fun dateInSentence(date: LocalDate): String = longDate(date).let { if (currentLocale().language == "pt") it.replaceFirstChar(Char::lowercase) else it }

/** The sensor: its state, its last value with the age, the days left and the battery. */
@Composable
private fun SensorCard(d: Device, reading: GlucoseReading?, now: Instant, onClick: (() -> Unit)? = null) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val info = sensorInfo(listOf(d), reading, now, env.clock.zone, env.online)
    val state = info.state
    VCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(VoltikIcons.Sensor, size = 52.dp, radius = 16.dp, iconSize = 28.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // On its own screen the title is already at the top: here goes the brand.
                Display(if (onClick != null) s(R.string.sensor_title) else d.model, 19)
                when (state) {
                    SensorState.Connected -> Chip(sensorWord(state), ChipKind.Ok, icon = VoltikIcons.Check, compact = true)
                    SensorState.WarmingUp, SensorState.NoData -> Chip(sensorWord(state), ChipKind.Plain, icon = VoltikIcons.Clock, compact = true)
                    SensorState.Lost -> Chip(sensorWord(state), ChipKind.Warn, icon = VoltikIcons.Wifioff, compact = true)
                    SensorState.Ended, SensorState.SignIn -> Chip(sensorWord(state), ChipKind.Warn, icon = VoltikIcons.Warn, compact = true)
                    SensorState.Delayed -> Chip(sensorWord(state), ChipKind.Ok, icon = VoltikIcons.Check, compact = true)
                    SensorState.None, SensorState.Unknown -> Unit
                }
            }
            if (onClick != null) Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
        }
        when (state) {
            SensorState.WarmingUp -> CardText(s(R.string.sensor_warming_body))
            // On its own screen the steps come right below.
            SensorState.NoData -> if (!env.online) CardText(s(R.string.home_sensor_offline))
            SensorState.Lost -> if (onClick != null) CardText(s(R.string.sensor_lost_body))
            SensorState.Ended -> CardText(s(R.string.sensor_ended_body))
            // On its own screen the card below explains it.
            SensorState.Delayed -> if (onClick != null) CardText(s(R.string.dexcom_late))
            SensorState.SignIn -> DexcomAgain()
            SensorState.Connected, SensorState.None, SensorState.Unknown -> Unit
        }
        if (reading != null) LastValue(reading, now, live = state == SensorState.Connected)
        else if (state != SensorState.WarmingUp) d.lastSyncedAt?.let { Muted(s(R.string.sensor_last_contact, ago(it, now)), Modifier.padding(top = 10.dp), size = 16) }
        if (state != SensorState.Ended) d.sensorExpiresAt?.let { DaysLeft(d.startedAt, it, now, env.today) }
        d.batteryPercent?.takeIf { state != SensorState.Ended }?.let {
            Muted(if (it <= LOW_BATTERY) s(R.string.battery_low, it) else s(R.string.battery, it), Modifier.padding(top = 10.dp), size = 16)
        }
    }
}

private const val LOW_BATTERY = 15

@Composable
private fun CardText(text: String) = Body(text, Modifier.padding(top = 12.dp))

/** "112 mg/dL há 1 min" on one baseline; with large text the age goes to the next line whole. */
@Composable
private fun ValueAndAge(value: String, size: Int, age: String, color: Color) {
    val c = VoltikTheme.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = color, fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = size.sp)) { append(value.replace(' ', '\u00A0')) }
            append("  ")
            append(age.replace(' ', '\u00A0'))
        },
        style = VoltikTheme.type.bodyMd.copy(fontSize = 17.sp, lineHeight = (size * 1.35).sp, color = c.textSecondary),
    )
}

/** The value and its age, always together. An old one is grey and says it is the last. */
@Composable
private fun LastValue(r: GlucoseReading, now: Instant, live: Boolean) {
    val c = VoltikTheme.colors
    val status = statusOf(r, LocalEnv.current.thresholds, now)
    Column(Modifier.padding(top = 14.dp).semantics(mergeDescendants = true) { }) {
        Muted(s(R.string.sensor_last))
        ValueAndAge(glucoseText(r.valueMgDl), 24, ago(r.measuredAt, now), if (live) c.textPrimary else c.textMuted)
        if (live && status != GlucoseStatus.InRange) StatusChip(status, Modifier.padding(top = 6.dp))
    }
}

/** How long until the sensor has to be changed: in days, on a bar and as a date. */
@Composable
private fun DaysLeft(from: Instant?, until: Instant, now: Instant, today: LocalDate) {
    val days = ChronoUnit.DAYS.between(today, dayOf(until)).toInt()
    Column(Modifier.padding(top = 16.dp).semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Body(
            when {
                !now.isBefore(until) -> s(R.string.home_change_past)
                days <= 0 -> s(R.string.sensor_days_today)
                days == 1 -> s(R.string.sensor_days_one)
                else -> s(R.string.sensor_days, days)
            },
            bold = true,
        )
        if (from != null && from.isBefore(until)) BarH(Duration.between(from, now).seconds.toFloat() / Duration.between(from, until).seconds)
        Muted(s(R.string.sensor_change_date, shortDate(dayOf(until))), size = 16)
    }
}

/** Nothing connected yet: say so and leave the finger-prick at hand.  */
@Composable
private fun NoSensorCard(button: Boolean = true) {
    val env = LocalEnv.current
    VCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(VoltikIcons.Sensor, size = 52.dp, radius = 16.dp, iconSize = 28.dp)
            Display(s(R.string.sensor_none), 19, Modifier.weight(1f))
        }
        CardText(s(R.string.sensor_none_body))
        if (button) VButton(s(R.string.log_fingerstick), { env.go(FingerstickRoute) }, Modifier.padding(top = 14.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Drop)
    }
}

/** "Dados: há 4 min, bateria 64%". */
@Composable
private fun dataLine(d: Device, now: Instant): String? = listOfNotNull(
    d.lastSyncedAt?.let { s(R.string.device_data, ago(it, now)) },
    d.batteryPercent?.let { s(R.string.device_battery, it) },
).joinToString(", ").ifEmpty { null }

@Composable
private fun dayOf(at: Instant): LocalDate = at.atZone(LocalEnv.current.clock.zone).toLocalDate()
