package com.voltikhealth.app.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.LISBON
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.DeviceRepository
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.data.repo.IrisRepository
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseUnit
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.Units
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.ui.patient.SensorState
import com.voltikhealth.app.ui.patient.sensorInfo
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.theme.ThemeMode
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant

private fun ago(minutes: Long): Instant = NOW.minus(Duration.ofMinutes(minutes))
private fun inDays(days: Long): Instant = NOW.plus(Duration.ofDays(days))

private fun sensor(status: DeviceStatus = DeviceStatus.Active, synced: Instant? = ago(1), ends: Instant? = inDays(9), started: Instant? = inDays(-5), id: String = "s") =
    Device(id, DeviceKind.CgmSensor, "Libre 3", status, null, synced, ends, started)

private fun reading(value: Int, minutes: Long = 1, trend: Trend = Trend.Stable, source: ReadingSource = ReadingSource.Sensor) =
    GlucoseReading(1, ago(minutes), value, trend, source)

/** The home screen over the example data with some answers changed. */
abstract class HomeShots : ShotsBase() {
    protected var serverDown = false

    protected fun home(
        latest: Result<GlucoseReading?> = Result.success(reading(112)),
        devices: suspend () -> Result<List<Device>> = { Result.success(listOf(sensor())) },
        heart: suspend () -> Result<HeartRate?> = { Result.success(HeartRate(72, ago(4))) },
        insight: suspend () -> Result<String?> = { Result.success(null) },
        alerts: suspend () -> Result<List<Alert>> = { Result.success(emptyList()) },
        prediction: Prediction? = null,
        mode: SessionMode = SessionMode.Api,
        prefs: UserPrefs? = null,
        theme: ThemeMode = ThemeMode.Light,
        pricks: List<GlucoseReading> = emptyList(),
        /** The last 24 hours, instead of the example ones. */
        recent: List<GlucoseReading>? = null,
        online: Boolean = true,
        fontScale: Float = 1f,
    ) {
        val data = DemoData(FIXED_CLOCK)
        val base = demoRepositories(data)
        val repos = base.copy(
            glucose = object : GlucoseRepository by base.glucose {
                override suspend fun latest() = if (serverDown) Result.failure(AppError.Server) else latest
                override suspend fun prediction() = Result.success(prediction)
                override suspend fun range(from: Instant, to: Instant) = recent?.let { Result.success(it) } ?: base.glucose.range(from, to)
                override suspend fun manual(from: Instant, to: Instant) = Result.success(pricks)
            },
            devices = object : DeviceRepository by base.devices {
                override suspend fun devices() = devices()
                override suspend fun latestHeartRate() = heart()
            },
            iris = object : IrisRepository by base.iris { override suspend fun insight() = insight() },
            alerts = object : AlertRepository by base.alerts { override suspend fun pending() = alerts() },
        )
        val ready = RootState.Ready(data.user, data.patient, Role.Patient, mode, repos)
        set(theme, fontScale) { AppShell(ready, NoRoot, FIXED_CLOCK, online, theme, alerts = false, prefs = prefs) }
        compose.waitForIdle()
    }

    protected fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).onFirst().assertExists()
    protected fun hides(text: String) = assertEquals(text, 0, compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size)

    /** Opened something: its title is on screen and the home greeting is not. */
    protected fun opens(title: String) {
        compose.waitForIdle()
        shows(title)
        hides("Olá, Manuel")
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h1500dp-xxhdpi", application = android.app.Application::class)
class HomeTest : HomeShots() {
    // the sensor
    @Test fun `calm day`() {
        home()
        shows("Sensor de glicemia, há 1 min"); shows("Último valor: há 1 min"); shows("Ligado"); shows("Faltam 9 dias para o trocar.")
        shows("Ligada"); shows("72 bpm"); shows("há 4 min")
        shot("home_calm")
    }
    @Test fun `one day to change the sensor`() {
        home(devices = { Result.success(listOf(sensor(ends = inDays(1), started = inDays(-13)))) })
        shows("Trocar amanhã. Tenha um novo à mão.")
        shot("home_sensor_1day")
    }
    @Test fun `sensor disconnected`() {
        home(Result.success(reading(118, 26)), { Result.success(listOf(sensor(DeviceStatus.Disconnected, ago(26)))) })
        shows("Sem ligação"); shows("Último valor: há 26 min"); shows("Aproxime o telemóvel do sensor."); shows("Valor antigo, há 26 min"); shows("O sensor deixou de responder")
        hides("Dentro do intervalo"); hides("Ligado")
        shot("home_sensor_lost")
    }
    @Test fun `sensor warming up`() {
        home(Result.success(null), { Result.success(listOf(sensor(DeviceStatus.WarmingUp, null, inDays(14), NOW))) })
        shows("A aquecer"); shows("O sensor está a aquecer"); hides("deixou de responder")
        shot("home_sensor_warming")
    }
    @Test fun `sensor ended`() {
        home(Result.success(reading(130, 90)), { Result.success(listOf(sensor(DeviceStatus.Expired, ago(90), ago(80)))) })
        shows("Terminou"); shows("O sensor chegou ao fim")
        shot("home_sensor_ended")
    }
    @Test fun `a Dexcom account that works never looks like a lost sensor`() {
        home(Result.success(reading(118, 185)), { Result.success(listOf(sensor(DeviceStatus.Active, ago(5)).copy(fromDexcom = true))) })
        shows("Conta ligada"); shows("Sem valores de agora"); shows("veja a app da Dexcom"); shows("Valor antigo")
        hides("Sem ligação"); hides("deixou de responder"); hides("Aproxime o telemóvel"); hides("Tentar de novo")
        shot("home_sensor_dexcom")
    }
    @Test fun `a Dexcom account that no longer answers says what to do`() {
        home(Result.success(reading(118, 600)), { Result.success(listOf(sensor(DeviceStatus.Disconnected, ago(600)).copy(fromDexcom = true))) })
        shows("Conta desligada"); shows("Volte a ligar a conta Dexcom"); hides("Aproxime o telemóvel")
    }
    @Test fun `no sensor`() {
        home(Result.success(reading(104, 6, Trend.Unknown, ReadingSource.Fingerstick)), { Result.success(emptyList()) }, { Result.success(null) })
        shows("Ainda sem sensor"); shows("Picada no dedo, há 6 min"); hides("Ritmo cardíaco"); hides("Sem ligação")
        shot("home_sensor_none")
    }
    @Test fun `a finger-prick just now does not make the sensor look lost`() {
        home(Result.success(reading(104, 0, Trend.Unknown, ReadingSource.Fingerstick)))
        shows("Ligado"); hides("Sem ligação")
    }
    private val drop = Prediction(78, 30, listOf(100, 90, 78), ciLowMgDl = 58, ciHighMgDl = 96, predictedRisk = "imminent_hypoglycemia")
    @Test fun `sugar at hand is never under a very high finger-prick`() {
        home(Result.success(reading(320, 0, Trend.Unknown, ReadingSource.Fingerstick)), prediction = drop)
        shows("Muito alto"); shows("O valor está muito alto"); shows("O meu plano"); hides("açúcar"); hides("Previsão experimental")
        shot("home_finger_very_high")
    }
    @Test fun `a finger-prick in range keeps the warning of a low`() {
        home(Result.success(reading(104, 0, Trend.Unknown, ReadingSource.Fingerstick)), prediction = drop)
        shows("Tenha açúcar à mão")
    }
    private fun prick(value: Int, minutes: Long) = reading(value, minutes, Trend.Unknown, ReadingSource.Fingerstick)
    @Test fun `the next sensor reading does not take away a very low finger-prick`() {
        home(prediction = drop, pricks = listOf(prick(45, 3)))
        shows("45"); shows("Muito baixo"); shows("Trate agora do valor baixo"); shows("O sensor mostra 112"); shows("Ligar 112"); hides("Previsão experimental"); hides("Dentro do intervalo")
        shot("home_held_low")
    }
    @Test fun `after ten minutes the ring is the sensor's but the card stays`() {
        home(pricks = listOf(prick(45, 25)))
        shows("Volte a fazer uma picada"); shows("A picada das"); shows("Trate agora do valor baixo"); hides("Dentro do intervalo")
        shot("home_held_low_later")
    }
    @Test fun `a very high finger-prick stays too`() {
        home(pricks = listOf(prick(320, 25)))
        shows("O valor está muito alto"); shows("O sensor mostra 112"); hides("Dentro do intervalo")
    }
    @Test fun `another finger-prick or an hour ends it`() {
        home(pricks = listOf(prick(45, 25), prick(98, 5)))
        shows("Dentro do intervalo"); hides("Trate agora")
    }

    @Test fun `the sensor row opens the devices`() {
        home()
        compose.onNode(hasClickAction() and hasText("Sensor de glicemia")).performScrollTo().performClick()
        opens("Relógio e pulseira")
    }
    @Test fun `the heart rate opens the devices`() {
        home()
        compose.onNode(hasClickAction() and hasText("72 bpm")).performScrollTo().performClick()
        opens("Relógio e pulseira")
    }

    @Test fun `the last 24 hours are one touch away`() {
        home()
        compose.onNodeWithText("24 horas").performScrollTo().performClick()
        compose.waitForIdle()
        shows("Últimas 24 horas"); hides("Últimas 3 horas"); shows("O seu intervalo: 70 a 180\u00A0mg/dL")
        shot("home_24h")
    }
    @Test fun `with nothing in the last 3 hours the day comes first`() {
        home(Result.success(reading(118, 185)), recent = listOf(reading(118, 185), reading(112, 200)))
        shows("Últimas 24 horas"); hides("Últimas 3 horas")
    }
    @Test fun `today shows the next planned meal and opens the diary`() {
        app()
        shows("Hoje"); shows("Próxima refeição")
        compose.onNodeWithText("Ver o diário").performScrollTo().performClick()
        opens("Por horas")
    }

    // heart rate, internet, Iris
    @Test fun `an old heart rate is hidden`() { home(heart = { Result.success(HeartRate(72, ago(24 * 60 + 1))) }); hides("72 bpm"); shows("Internet"); shows("Nenhum ligado"); shot("home_no_heart") }
    @Test fun `no internet`() { home(online = false); shows("Sem rede"); shows("só consegue registar quando houver rede"); shot("home_offline") }
    @Test fun `no internet and an old value`() {
        home(Result.success(reading(118, 26)), online = false)
        shows("Sem valores novos"); shows("À espera"); hides("deixou de responder")
        shot("home_offline_old")
    }
    @Test fun `Iris says something and can be talked to`() {
        home(insight = { Result.success("Nas tardes de trabalho a glicemia costuma baixar.") })
        compose.onNodeWithText("Falar com a Iris").performScrollTo().performClick()
        compose.waitForIdle()
        shows("Assistente da Voltik") // the subtitle of Iris; its first message also says "Olá, Manuel"
    }
    @Test fun `the sentence of Iris goes away when there is none any more`() {
        var tip: String? = "A sua média foi 180 mg/dL."
        home(insight = { Result.success(tip) }, prefs = UserPrefs(units = Units(glucose = GlucoseUnit.MmolL)))
        shows("10,0 mmol/L"); hides("180 mg/dL")
        tip = null
        compose.mainClock.advanceTimeBy(61_000)
        compose.waitForIdle()
        hides("A sua média foi")
    }
    @Test fun `without a sentence there is no Iris card`() { home(); hides("Falar com a Iris") }

    // the glucose never waits for the rest
    @Test fun `failures around it never hide the glucose`() {
        val down = AppError.Offline
        home(devices = { Result.failure(down) }, heart = { Result.failure(down) }, insight = { Result.failure(down) }, alerts = { Result.failure(down) })
        shows("Dentro do intervalo"); shows("Sensor de glicemia, há 1 min"); hides("Ainda sem sensor"); hides("Ritmo cardíaco")
    }
    @Test fun `the glucose does not wait for a server that never answers`() {
        home(devices = { awaitCancellation() }, heart = { awaitCancellation() }, insight = { awaitCancellation() }, alerts = { awaitCancellation() })
        shows("Dentro do intervalo"); shows("Últimas 3 horas")
    }

    @Test fun `a refresh that fails keeps the value`() {
        home()
        serverDown = true
        compose.mainClock.advanceTimeBy(61_000)
        compose.waitForIdle()
        shows("Dentro do intervalo"); shows("Sensor de glicemia, há 1 min")
    }

    @Test fun `a refresh that fails keeps the sensor and the heart rate`() {
        home(
            devices = { if (serverDown) Result.failure(AppError.Server) else Result.success(listOf(sensor())) },
            heart = { if (serverDown) Result.failure(AppError.Server) else Result.success(HeartRate(72, ago(4))) },
        )
        serverDown = true
        compose.mainClock.advanceTimeBy(61_000)
        compose.waitForIdle()
        shows("Faltam 9 dias para o trocar."); shows("72 bpm")
    }

    // alerts
    private val low = Alert("a", "low", AlertSeverity.Critical, "Glicemia muito baixa", "", null, ago(3), pending = true)
    @Test fun `the most urgent alert opens the alerts`() {
        home(alerts = { Result.success(listOf(low.copy(id = "b", severity = AlertSeverity.Warning, title = "Glicemia alta"), low)) })
        hides("Glicemia alta")
        shot("home_alert")
        compose.onNodeWithText("Glicemia muito baixa").performClick()
        opens("Escolher alertas")
    }
    @Test fun `no notice in the example`() { home(alerts = { Result.success(listOf(low)) }, mode = SessionMode.Demo); hides("Glicemia muito baixa") }

    @Test fun `with notifications off it says that nothing rings`() {
        notifications(false)
        home()
        shows("As notificações estão desligadas neste telemóvel."); shows("Ligar as notificações")
        shot("home_notifications_off")
    }

    // actions, very low, dark, large
    @Test fun `forecast to confirm by finger-prick`() {
        app()
        shot("home_forecast")
        compose.onNodeWithText("Em dúvida? Meça com uma picada").performClick()
        opens("Picada no dedo")
    }
    @Test fun low() { home(Result.success(reading(48, 2, Trend.FallingFast))); shows("Muito baixo"); shot("home_very_low") }
    @Test fun dark() { app(theme = ThemeMode.Dark); shot("home_dark") }
    @Test fun `dark, sensor to change`() {
        home(devices = { Result.success(listOf(sensor(ends = inDays(1), started = inDays(-13)))) }, insight = { Result.success("Nas tardes de trabalho a glicemia costuma baixar.") }, theme = ThemeMode.Dark)
        shot("home_dark_1day")
    }
    @Test fun big() {
        home(Result.success(reading(286, 1, Trend.RisingFast)), prefs = UserPrefs(bigHome = true))
        shows("Registar refeição"); shows("Ligado"); hides("Ritmo cardíaco"); hides("Últimas 3 horas")
        shot("home_big")
    }
    @Test fun `big, 200 percent`() { home(Result.success(reading(286, 1, Trend.FallingFast)), prefs = UserPrefs(bigHome = true), fontScale = 2f); shot("home_big_font200") }
}

/** Letters at 200 %, from top to bottom. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w360dp-h3000dp-xxhdpi", application = android.app.Application::class)
class HomeLargeTextTest : HomeShots() {
    @Test fun forecast() { app(fontScale = 2f); shot("home_font200") }
    @Test fun `one day left`() {
        home(Result.success(reading(212, 1, Trend.FallingFast)), { Result.success(listOf(sensor(ends = inDays(1), started = inDays(-13)))) }, fontScale = 2f)
        shot("home_font200_1day")
    }
    @Test fun `narrow phone`() { app(); shot("home_360") }
    @Test fun `130 percent`() { app(fontScale = 1.3f); shot("home_font130") }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w360dp-h1500dp-xxhdpi", application = android.app.Application::class)
class HomeEnglishTest : HomeShots() {
    @Test fun forecast() { app(); shows("Risk of a low"); shows("Glucose sensor, 1 min ago"); shot("home_en") }
    @Test fun `one day left`() {
        home(Result.success(reading(143, 2, Trend.RisingFast)), { Result.success(listOf(sensor(ends = inDays(1), started = inDays(-13)))) })
        shows("Change it tomorrow. Keep a new one at hand.")
        compose.onNodeWithText("4 min ago").assertIsDisplayed() // the heart rate always says how old it is
        shot("home_en_1day")
    }
    @Test fun `sensor disconnected`() { home(Result.success(reading(118, 26)), { Result.success(listOf(sensor(DeviceStatus.Disconnected, ago(26)))) }); shows("Disconnected"); shot("home_en_lost") }
}

/** What the home screen says about the sensor, from the devices and the latest value. */
class SensorInfoTest {
    private fun info(devices: List<Device>?, latest: GlucoseReading? = reading(112), online: Boolean = true) = sensorInfo(devices, latest, NOW, LISBON, online)

    @Test fun `connected only with a recent value`() {
        assertEquals(SensorState.Connected, info(listOf(sensor())).state)
        // It syncs, but the last value is old.
        assertEquals(SensorState.Lost, info(listOf(sensor(synced = ago(1))), reading(112, 11)).state)
        assertEquals(SensorState.NoData, info(listOf(sensor()), reading(112, 11), online = false).state)
        assertEquals(SensorState.NoData, info(listOf(sensor(synced = null)), null).state)
        assertEquals(SensorState.Lost, info(listOf(sensor(DeviceStatus.Disconnected))).state)
    }
    @Test fun `not knowing is not the same as having none`() {
        assertEquals(SensorState.Unknown, info(null, null).state)
        assertEquals(SensorState.None, info(emptyList(), null).state)
        assertEquals(SensorState.None, info(emptyList(), reading(112, 1, source = ReadingSource.Fingerstick)).state)
        assertEquals(SensorState.Connected, info(null).state)
    }
    @Test fun `the new sensor counts, not the one it replaced`() {
        val i = info(listOf(sensor(DeviceStatus.Replaced, ends = inDays(-1), id = "old"), sensor(ends = inDays(13), id = "new")))
        assertEquals(SensorState.Connected, i.state)
        assertEquals(13, i.daysLeft)
    }
    @Test fun `the end of the sensor`() {
        assertEquals(SensorState.Ended, info(listOf(sensor(DeviceStatus.Expired))).state)
        assertEquals(SensorState.Ended, info(listOf(sensor(ends = ago(30))), reading(112, 30)).state)
        // Past its date but still sending values: it works, and the change is overdue.
        val late = info(listOf(sensor(ends = ago(30))))
        assertEquals(SensorState.Connected, late.state)
        assertTrue(late.used == 1f)
    }
    @Test fun `days are calendar days and the bar needs both dates`() {
        // 14:05 today to 01:00 tomorrow is "tomorrow".
        assertEquals(1, info(listOf(sensor(ends = Instant.parse("2026-11-28T01:00:00Z")))).daysLeft)
        assertEquals(5f / 14f, info(listOf(sensor())).used!!, 0.001f)
        assertNull(info(listOf(sensor(started = null))).used)
        assertNull(info(listOf(sensor(ends = null))).daysLeft)
    }
}
