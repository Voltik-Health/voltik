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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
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
        override suspend fun devices() = Result.success(devices)
        override suspend fun sharing() = Result.success(state)
        override suspend fun setShared(kinds: Set<ShareKind>, on: Boolean): Result<Unit> {
            saved += kinds to on
            state = state.copy(toggles = state.toggles.map { if (it.kind in kinds) it.copy(on = on) else it })
            return Result.success(Unit)
        }
        override suspend fun syncNow(): Result<Unit> { syncs++; return Result.success(Unit) }
        override suspend fun remove(device: Device): Result<Unit> { removed += device.id; devices = emptyList(); return Result.success(Unit) }
        override val sharingChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    }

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

    private fun open(state: WatchSharing, devices: List<Device> = emptyList()): Repo {
        val data = DemoData(FIXED_CLOCK)
        val demo = demoRepositories(data)
        val repo = Repo(state, demo.devices).also { it.devices = devices }
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                @Suppress("UNCHECKED_CAST")
                asked = (input as? Array<String>)?.toSet() ?: input as Set<String>
                answer()
                if (input is Array<*>) dispatchResult(requestCode, emptyMap<String, Boolean>()) else dispatchResult(requestCode, emptySet<String>())
            }
        }
        val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val ready = RootState.Ready(data.user, data.patient, Role.Patient, SessionMode.Api, demo.copy(devices = repo, meters = meters))
        set {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                AppShell(ready, NoRoot, FIXED_CLOCK, true, ThemeMode.Light, DevicesRoute, alerts = false)
            }
        }
        compose.waitForIdle()
        return repo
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
        switch("Nível de esforço").assertIsOn()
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
        switch("Glicemia").performClick()
        compose.waitForIdle()
        switch("Glicemia").performClick()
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
        compose.onNodeWithText("Relógio").performClick()
        compose.waitForIdle()
        assertTrue(repo.removed.isEmpty())
        compose.onNodeWithText("Desligar").performClick()
        compose.waitForIdle()
        assertEquals(listOf("w1"), repo.removed)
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
        compose.onNodeWithText("Ligar medidor de glicemia").performScrollTo().performClick()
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
        compose.onNodeWithText("Ligar medidor de glicemia").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Abrir definições").assertExists()
        compose.onNodeWithText("Ligar medidor").assertDoesNotExist()
    }

    @Test fun `a LO shows as LO, and a shared meter starts from now`() {
        open(WatchSharing(HealthSupport.Available, toggles()))
        meters.nearby.value = listOf(FoundMeter("AA:BB", "Accu-Chek Guide"))
        compose.onNodeWithText("Ligar medidor de glicemia").performScrollTo().performClick()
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
        compose.onNodeWithText("Associado").assertExists()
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
