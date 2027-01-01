package com.voltikhealth.app.screenshots

import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.HealthPrivacy
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.DeviceRepository
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.devices.openHealthConnect
import com.voltikhealth.app.domain.BackgroundRead
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.SyncResult
import com.voltikhealth.app.domain.isSame
import com.voltikhealth.app.ui.patient.less
import com.voltikhealth.app.ui.patient.more
import com.voltikhealth.app.ui.patient.unitText
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DexcomAnswer
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.HealthSupport
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.ShareToggle
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.WatchSharing
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.ShellRequests
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.data.repo.MeterRepository
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.LinkedMeter
import com.voltikhealth.app.domain.MeterActivity
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterSkip
import com.voltikhealth.app.domain.MeterStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Dispositivos" with a real account: permissions, switches and what the screen says about them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h1400dp-xxhdpi", application = android.app.Application::class)
class DevicesTest : ShotsBase() {
    private val all = setOf(ShareKind.HeartRate, ShareKind.Steps, ShareKind.Effort, ShareKind.Glucose)

    private inner class Repo(var state: WatchSharing, demo: DeviceRepository) : DeviceRepository by demo {
        var devices = emptyList<Device>()
        val saved = mutableListOf<Pair<Set<ShareKind>, Boolean>>()
        var syncs = 0
        val removed = mutableListOf<String>()
        override suspend fun devices() = if (down) Result.failure(AppError.Server) else Result.success(devices)
        var down = false
        var reconnected = 0
        var ended = SyncResult.Done
        override suspend fun reconnectWatches(): Result<Unit> { reconnected++; return Result.success(Unit) }
        override suspend fun sharing() = Result.success(state)
        override suspend fun setShared(kinds: Set<ShareKind>, on: Boolean): Result<Unit> {
            saved += kinds to on
            state = state.copy(toggles = state.toggles.map { if (it.kind in kinds) it.copy(on = on) else it })
            return Result.success(Unit)
        }
        override suspend fun syncNow(): Result<SyncResult> { syncs++; return Result.success(ended) }
        override suspend fun remove(device: Device): Result<Unit> { removed += device.id; devices = emptyList(); return Result.success(Unit) }
        override val sharingChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        /** What the API answers about the Dexcom account, and what it was asked. */
        var page: Result<String> = Result.success("https://sandbox-api.dexcom.com/v2/oauth2/login?state=s")
        var connected: Result<Device> = Result.success(dexcom())
        val dexcomAsked = mutableListOf<Any>()
        var waitFor: kotlinx.coroutines.Deferred<Result<Device>>? = null
        override suspend fun startDexcom(replace: Boolean): Result<String> { dexcomAsked += replace; return page }
        override suspend fun finishDexcom(answer: DexcomAnswer): Result<Device> {
            dexcomAsked += answer
            waitFor?.let { return it.await() }
            return connected.onSuccess { devices = listOf(it) }
        }
    }

    private fun dexcom(status: DeviceStatus = DeviceStatus.Active) =
        Device("d1", DeviceKind.CgmSensor, "Dexcom", status, null, NOW.minusSeconds(300), null, startedAt = NOW.minusSeconds(86_400 * 30), fromDexcom = true)
    private val requests = ShellRequests()
    private val opened: String? get() = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity?.dataString

    private fun toggles(on: Set<ShareKind> = emptySet(), allowed: Set<ShareKind> = emptySet()) =
        all.map { ShareToggle(it, it in on, it in allowed) }

    private val meters = object : MeterRepository {
        override val status = MutableStateFlow(MeterStatus())
        var ready = MeterReadiness.Ready
        val nearby = MutableStateFlow(emptyList<FoundMeter>())
        var answer: Result<MeterReadResult> = Result.success(MeterReadResult(0, emptyMap()))
        val read = mutableListOf<String>()
        override fun readiness(toSearch: Boolean) = ready
        override fun search() = nearby
        override suspend fun read(address: String, fromNow: Boolean): Result<MeterReadResult> {
            read += if (fromNow) "$address from now" else address
            status.update { s -> s.copy(activity = answer.fold({ MeterActivity.Read(it, NOW) }, { MeterActivity.Failed(it, NOW) })) }
            return answer
        }
    }

    /** What Health Connect was asked for, and what the person answers. */
    private var asked: Set<String>? = null
    private var answer: () -> Unit = {}

    private var shown by mutableStateOf(true)

    private fun open(state: WatchSharing, devices: List<Device> = emptyList(), down: Boolean = false, start: Any = DevicesRoute): Repo {
        val data = DemoData(FIXED_CLOCK)
        val demo = demoRepositories(data)
        val repo = Repo(state, demo.devices).also { it.devices = devices; it.down = down }
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                @Suppress("UNCHECKED_CAST")
                asked = (input as? Array<String>)?.toSet() ?: input as Set<String>
                answer()
                if (input is Array<*>) dispatchResult(requestCode, emptyMap<String, Boolean>()) else dispatchResult(requestCode, emptySet<String>())
            }
        }
        val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val ready = RootState.Ready(data.user, data.patient, Role.Patient, SessionMode.Api, demo.copy(devices = repo, meters = meters), requests = requests)
        set {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                if (shown) AppShell(ready, NoRoot, FIXED_CLOCK, true, ThemeMode.Light, start, alerts = false)
            }
        }
        compose.waitForIdle()
        return repo
    }

    private fun newDevice(name: String) {
        compose.onNodeWithText("Ligar novo dispositivo").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(name).performClick()
        compose.waitForIdle()
    }

    private fun switch(name: String) = compose.onNodeWithContentDescription(name)

    @Test fun `turning on asks Health Connect first, then shares and syncs`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles(), BackgroundRead.Missing))
        shot("65_devices_nothing_shared")
        answer = { repo.state = repo.state.copy(toggles = toggles(allowed = setOf(ShareKind.Steps, ShareKind.Effort)), background = BackgroundRead.Allowed) }
        switch("Passos").performClick()
        compose.waitForIdle()
        assertEquals(4, asked!!.size) // steps, sessions, calories, background
        assertEquals(listOf(setOf(ShareKind.Steps, ShareKind.Effort) to true), repo.saved)
        assertEquals(1, repo.syncs)
        switch("Passos").assertIsOn()
        switch("Exercício").assertIsOn()
    }

    @Test fun `refused, the switch stays off and the screen says how to allow it`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        switch("Ritmo cardíaco").performClick()
        compose.waitForIdle()
        assertTrue(repo.saved.isEmpty())
        switch("Ritmo cardíaco").assertIsOff()
        compose.onNodeWithText("Abrir o Health Connect").assertExists()
        // Allowed in Health Connect's own settings: the note goes away.
        repo.state = repo.state.copy(toggles = toggles(allowed = all))
        repo.sharingChanges.tryEmit(Unit)
        compose.waitForIdle()
        compose.onNodeWithText("Abrir o Health Connect").assertDoesNotExist()
    }

    @Test fun `background refused, the button leads to Health Connect instead of asking in vain`() {
        open(WatchSharing(HealthSupport.Available, toggles(all, all), BackgroundRead.Missing))
        compose.onNodeWithText("Autorizar em segundo plano").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, asked!!.size)
        compose.onNodeWithText("Autorizar em segundo plano").assertDoesNotExist()
        compose.onNodeWithText("Abrir o Health Connect").assertExists()
    }

    @Test fun `already allowed, nothing is asked, and turning off never asks`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles(allowed = all)))
        switch("Glicemia de outras apps").performClick()
        compose.waitForIdle()
        switch("Glicemia de outras apps").performClick()
        compose.waitForIdle()
        assertEquals(null, asked)
        assertEquals(listOf(setOf(ShareKind.Glucose) to true, setOf(ShareKind.Glucose) to false), repo.saved)
    }

    @Test fun `allowed taken away outside the app shows as off`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles(on = setOf(ShareKind.HeartRate))))
        switch("Ritmo cardíaco").assertIsOff()
        compose.onNodeWithText("Abrir o Health Connect").assertExists()
        compose.onNodeWithText("Deixar de partilhar").performClick()
        compose.waitForIdle()
        assertEquals(listOf(setOf(ShareKind.HeartRate) to false), repo.saved)
    }

    @Test fun `a watch is disconnected only after confirming`() {
        val watch = DemoData(FIXED_CLOCK).devices.first { it.id == "w1" }.copy(model = "Samsung Galaxy Watch6")
        val repo = open(WatchSharing(HealthSupport.Available, toggles(all, all), BackgroundRead.Missing, NOW.minusSeconds(240), refused = 3), listOf(watch))
        shot("65_devices_sharing")
        compose.onNodeWithText("Desligar").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(repo.removed.isEmpty())
        shot("65_devices_disconnect")
        compose.onAllNodesWithText("Desligar").onLast().performClick()
        compose.waitForIdle()
        assertEquals(listOf("w1"), repo.removed)
    }

    @Test fun `sync now syncs, once`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles(all, all), lastSyncAt = NOW.minusSeconds(3600)))
        compose.onNodeWithText("Última sincronização: há 1 h", substring = true).assertExists()
        compose.onNodeWithText("Sincronizar agora").performClick()
        compose.waitForIdle()
        assertEquals(1, repo.syncs)
        compose.onNodeWithText("Tudo sincronizado").assertExists()
    }

    @Test fun `with nothing to send it does not say that everything was synced`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        repo.ended = SyncResult.Nothing
        compose.onNodeWithText("Sincronizar agora").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Valores atualizados").assertExists()
        compose.onNodeWithText("Tudo sincronizado").assertDoesNotExist()
    }

    @Test fun `with the API down, what lives on the phone still works`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles(all, all)), down = true)
        meters.status.value = MeterStatus(listOf(LinkedMeter("AA:BB", "Accu-Chek Guide", 104, NOW)))
        compose.waitForIdle()
        shot("65_devices_api_down")
        compose.onNodeWithText("Ler medições").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("AA:BB"), meters.read)
        switch("Ritmo cardíaco").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(setOf(ShareKind.HeartRate) to false), repo.saved)
    }

    @Test fun `connecting a sensor leaves a disconnected watch alone`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles(allowed = all), removedWatch = true))
        newDevice("Sensor de glicemia")
        compose.onNodeWithText("Receber do Health Connect").performClick()
        compose.waitForIdle()
        assertEquals(listOf(setOf(ShareKind.Glucose) to true), repo.saved)
        assertEquals(0, repo.reconnected)
    }

    @Test fun `two meters of the same model are two meters`() {
        fun meter(id: String, serial: String) = Device(id, DeviceKind.Glucometer, "Guide", DeviceStatus.Active, null, null, null, serial = serial)
        val linked = LinkedMeter("AA", "Guide", null, null, deviceId = "1", serial = "S1")
        assertTrue(linked.isSame(meter("1", "S1")))
        assertFalse(linked.isSame(meter("2", "S2")))
    }

    @Test fun `a meal in grams is changed in grams, and never the wrong way`() {
        assertEquals(50.0, more(45.0, "g"), 0.0)
        assertEquals(40.0, less(45.0, "g"), 0.0)
        assertEquals(1.0, less(3.0, "g"), 0.0)
        assertEquals(600.0, more(600.0, "g"), 0.0)
        assertEquals(12.0, more(12.0, "fatia"), 0.0)
        assertEquals("g", unitText(45.0, "g"))
    }

    @Test fun `a new watch asks for its permissions and starts sharing`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        shot("65_devices_new_before")
        newDevice("Relógio ou pulseira")
        shot("65_devices_new_watch")
        answer = { repo.state = repo.state.copy(toggles = toggles(allowed = all)) }
        compose.onNodeWithText("Ligar").performClick()
        compose.waitForIdle()
        assertEquals(listOf(setOf(ShareKind.HeartRate, ShareKind.Steps, ShareKind.Effort) to true), repo.saved)
        assertEquals(1, repo.syncs)
    }

    @Test fun `a band can be disconnected too`() {
        val band = Device("b", DeviceKind.Smartband, "Mi Band 8", DeviceStatus.Active, 50, NOW.minusSeconds(240), null)
        val repo = open(WatchSharing(HealthSupport.Available, toggles(all, all), lastSyncAt = NOW), listOf(band))
        compose.onNodeWithText("Pulseira").assertExists()
        compose.onNodeWithText("Desligar").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Desligar a pulseira?").assertExists()
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitForIdle()
        assertTrue(repo.removed.isEmpty())
    }

    @Test fun `the sensor's own way in never promises a direct connection`() {
        open(WatchSharing(HealthSupport.Available, toggles()))
        newDevice("Sensor de glicemia")
        compose.onNodeWithText("ainda não se liga diretamente", substring = true).assertExists()
        shot("65_devices_new_sensor")
    }

    @Test fun `a Dexcom account - the person reads what it is, signs in there and comes back`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        newDevice("Conta Dexcom")
        compose.onNodeWithText("Continue a usar os alarmes da app da Dexcom.", substring = true).assertExists()
        compose.onNodeWithText("deixa de ser usado", substring = true).assertDoesNotExist()
        shot("67_dexcom_new")
        compose.onNodeWithText("Entrar na Dexcom").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any>(false), repo.dexcomAsked)
        assertEquals("https://sandbox-api.dexcom.com/v2/oauth2/login?state=s", opened)
        // The browser came back.
        requests.dexcom = DexcomAnswer("c", "s")
        compose.waitForIdle()
        assertEquals(listOf(false, DexcomAnswer("c", "s")), repo.dexcomAsked)
        assertEquals(null, requests.dexcom)
        compose.onNodeWithText("Conta Dexcom ligada.", substring = true).assertExists()
        compose.onNodeWithText("Conta ligada").assertExists()
        shot("67_dexcom_connected")
    }

    @Test fun `a Dexcom account takes the place of another sensor only when the person agrees`() {
        val sensor = DemoData(FIXED_CLOCK).devices.first { it.id == "s1" }
        val repo = open(WatchSharing(HealthSupport.Available, toggles()), listOf(sensor))
        newDevice("Conta Dexcom")
        compose.onNodeWithText("deixa de ser usado", substring = true).assertExists()
        shot("67_dexcom_replace")
        compose.onNodeWithText("Trocar e entrar na Dexcom").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any>(true), repo.dexcomAsked)
    }

    @Test fun `the person said no at Dexcom, and nothing is sent`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        requests.dexcom = DexcomAnswer(null, "s")
        compose.waitForIdle()
        assertTrue(repo.dexcomAsked.isEmpty())
        compose.onNodeWithText("A conta Dexcom não foi ligada.").assertExists()
    }

    @Test fun `turning the phone does not lose the account being connected`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        val answer = kotlinx.coroutines.CompletableDeferred<Result<Device>>()
        repo.waitFor = answer
        requests.dexcom = DexcomAnswer("c", "s")
        compose.waitForIdle()
        compose.onNodeWithText("A ligar a sua conta Dexcom…").assertExists()
        shown = false // what Android does: the whole screen goes away and is built again
        compose.waitForIdle()
        shown = true
        compose.waitForIdle()
        compose.onNodeWithText("A ligar a sua conta Dexcom…").assertExists()
        answer.complete(Result.success(dexcom()))
        compose.waitForIdle()
        compose.onNodeWithText("Conta Dexcom ligada.", substring = true).assertExists()
        assertEquals(listOf<Any>(DexcomAnswer("c", "s")), repo.dexcomAsked)
    }

    @Test fun `where the app promises alerts, a Dexcom account says that none come from the sensor`() {
        open(WatchSharing(HealthSupport.Available, toggles()), listOf(dexcom()), start = com.voltikhealth.app.ui.root.WarningsRoute)
        compose.onNodeWithText("a Voltik não avisa dos valores do sensor", substring = true).assertExists()
        shot("68_warnings_dexcom")
    }

    @Test fun `a server without Dexcom says that it is not available`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()))
        repo.page = Result.failure(com.voltikhealth.app.data.api.httpError(503, """{"code":"provider_unavailable","message":"x","details":[]}"""))
        newDevice("Conta Dexcom")
        compose.onNodeWithText("Entrar na Dexcom").performClick()
        compose.waitForIdle()
        assertEquals(null, opened)
        compose.onNodeWithText("ainda não está disponível", substring = true).assertExists()
    }

    @Test fun `Dexcom stopped letting Voltik in, and one button brings it back`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()), listOf(dexcom(DeviceStatus.Disconnected)))
        compose.onNodeWithText("Conta desligada").assertExists()
        shot("67_dexcom_again")
        compose.onNodeWithText("Entrar na Dexcom outra vez").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any>(false), repo.dexcomAsked)
        assertTrue(opened!!.startsWith("https://sandbox-api.dexcom.com/"))
    }

    @Test fun `the screen of a Dexcom account says how it works and disconnects it`() {
        val repo = open(WatchSharing(HealthSupport.Available, toggles()), listOf(dexcom()))
        compose.onNodeWithText("Conta ligada").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Bluetooth", substring = true).assertDoesNotExist()
        shot("67_dexcom_sensor")
        compose.onNodeWithText("Desligar a conta Dexcom").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(repo.removed.isEmpty())
        shot("67_dexcom_disconnect")
        compose.onNodeWithText("Desligar").performClick()
        compose.waitForIdle()
        assertEquals(listOf("d1"), repo.removed)
        compose.onNodeWithText("Ainda não há um sensor ligado").assertExists()
    }

    @Test fun `a phone without Health Connect gets the way to install it, not dead switches`() {
        open(WatchSharing(HealthSupport.UpdateRequired, toggles()))
        compose.onNodeWithText("Abrir a Play Store").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Passos").assertDoesNotExist()
        shot("65_devices_no_health_connect")
    }

    @Test fun `a meter is found, read, and what stayed out is explained`() {
        open(WatchSharing(HealthSupport.Available, toggles()))
        meters.ready = MeterReadiness.NotAllowed
        answer = { meters.ready = MeterReadiness.Ready }
        newDevice("Medidor de picada")
        compose.waitForIdle()
        assertEquals(2, asked!!.size)
        meters.nearby.value = listOf(FoundMeter("AA:BB", "Accu-Chek Guide"))
        compose.waitForIdle()
        shot("66_meter_search")
        meters.answer = Result.success(MeterReadResult(2, mapOf(MeterSkip.ControlSolution to 1, MeterSkip.NoValue to 1), atLimit = 1))
        compose.onNodeWithText("Accu-Chek Guide").performClick()
        compose.waitForIdle()
        assertTrue("whose it is comes first", meters.read.isEmpty())
        shot("66_meter_whose")
        compose.onNodeWithText("É só meu", substring = true).performClick()
        compose.waitForIdle()
        meters.status.update { it.copy(meters = listOf(LinkedMeter("AA:BB", "Roche Accu-Chek Guide", 104, NOW.minusSeconds(300))), waiting = 2) }
        compose.waitForIdle()
        assertEquals(listOf("AA:BB"), meters.read)
        compose.waitUntil(8_000) { compose.onAllNodesWithText("2 medições novas.", substring = true).fetchSemanticsNodes().size == 1 } // the message goes, the result stays
        compose.onNodeWithText("2 medições novas.", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("1 medição LO ou HI ficou registada", substring = true).assertExists()
        shot("66_meter_read")
        meters.answer = Result.failure(MeterError.OutOfReach())
        compose.onNodeWithText("Ler medições").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Não foi possível ligar ao medidor", substring = true).assertExists()
        compose.onNodeWithText("2 medições novas.", substring = true).assertDoesNotExist()
    }

    @Test fun `without permission there is no search, and the way to give it`() {
        open(WatchSharing(HealthSupport.Available, toggles()))
        meters.ready = MeterReadiness.NotAllowed
        newDevice("Medidor de picada")
        compose.waitForIdle()
        compose.onNodeWithText("Abrir definições").assertExists()
        compose.onNodeWithText("Ligar medidor").assertDoesNotExist()
    }

    @Test fun `a LO shows as LO, and a shared meter starts from now`() {
        open(WatchSharing(HealthSupport.Available, toggles()))
        meters.nearby.value = listOf(FoundMeter("AA:BB", "Accu-Chek Guide"))
        newDevice("Medidor de picada")
        compose.waitForIdle()
        compose.onNodeWithText("Accu-Chek Guide").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Só medições a partir de agora").performClick()
        compose.waitForIdle()
        assertEquals(listOf("AA:BB from now"), meters.read)
        meters.status.value = MeterStatus(listOf(LinkedMeter("AA:BB", "Roche", 20, NOW)))
        compose.waitForIdle()
        compose.onNodeWithText("LO (20", substring = true).assertExists()
    }

    @Test fun `opening Health Connect never crashes, even when the system forbids it`() {
        val forbidding = object : ContextWrapper(null) {
            override fun startActivity(intent: Intent) = throw SecurityException("not for us")
        }
        assertFalse(openHealthConnect(forbidding))
    }

    @Test fun `a watch in a drawer is not shown as connected`() {
        open(WatchSharing(HealthSupport.Available, toggles()), listOf(Device("w", DeviceKind.Smartwatch, "Galaxy Watch6", DeviceStatus.Active, null, NOW.minusSeconds(86_400L * 30), null)))
        compose.onNodeWithText("Sem dados recentes").assertExists()
        compose.onNodeWithText("Ligado").assertDoesNotExist()
    }

    @Test fun `a value at the limit is a LO or a HI on every screen`() {
        set {
            Column {
                GlucoseGauge(20, GlucoseStatus.CriticalLow, Trend.Unknown)
                GlucoseGauge(550, GlucoseStatus.CriticalHigh, Trend.Unknown)
                GlucoseGauge(104, GlucoseStatus.InRange, Trend.Unknown)
                Text(glucoseText(20))
                Text(glucoseText(550))
                Text(glucoseText(104))
            }
        }
        shot("67_gauge_limits")
        compose.onNodeWithText("LO (20\u00a0mg/dL ou menos)").assertExists()
        compose.onNodeWithText("HI (550\u00a0mg/dL ou mais)").assertExists()
        compose.onNodeWithText("104\u00a0mg/dL").assertExists()
        compose.onNodeWithContentDescription("Glicemia LO (20", substring = true).assertExists()
    }

    @Test fun `the page Health Connect opens leads to the privacy policy`() {
        val opened = mutableListOf<String>()
        set {
            CompositionLocalProvider(LocalUriHandler provides object : UriHandler { override fun openUri(uri: String) { opened += uri } }) { HealthPrivacy {} }
        }
        compose.onNodeWithText("Política de privacidade").performScrollTo().performClick()
        assertTrue(opened.single().endsWith("/privacidade"))
    }
}
