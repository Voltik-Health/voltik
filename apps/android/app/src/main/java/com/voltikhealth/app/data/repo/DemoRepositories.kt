package com.voltikhealth.app.data.repo

import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.User
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Example data for the staging app's "Explorar com dados de exemplo": the same
 * person as the prototype (Manuel, metalworker, type 1), 30 days of readings every
 * 5 minutes with meals, afternoon drops on work days and a few night lows
 * (about 80% of the time in range, like a well-controlled type 1). Nothing is
 * sent anywhere; values typed by the user live in memory until the app closes.
 * Not available in the production app.
 */
class DemoData(private val clock: Clock = Clock.systemDefaultZone(), seed: Int = 7) {
    private val zone: ZoneId = clock.zone
    private val random = Random(seed)
    private val added = mutableListOf<GlucoseReading>()
    private val acknowledged = mutableSetOf<String>()

    val user = User("demo", "Manuel Sousa", "manuel.sousa@exemplo.pt", null, setOf(ProfileType.Patient))
    val patient = Patient(
        birthDate = LocalDate.of(1968, 3, 2),
        diabetesType = DiabetesType.Type1,
        therapy = Therapy.MultipleDailyInjections,
        occupation = "Serralheiro",
        thresholds = Thresholds(),
    )

    /** Generated once, aligned to 5-minute slots ending now. */
    private val readings: List<GlucoseReading> by lazy { generate() }

    private fun generate(): List<GlucoseReading> {
        val now = clock.instant()
        val end = now.minusSeconds(now.epochSecond % 300)
        val start = end.minus(Duration.ofDays(30))
        val out = ArrayList<GlucoseReading>(30 * 288)
        var t = start
        var id = 1L
        var previous = 120.0
        while (!t.isAfter(end)) {
            val local = t.atZone(zone)
            val hour = local.hour + local.minute / 60.0
            val workDay = local.dayOfWeek.value <= 5
            // Meals vary from day to day (dayFactor 0.6–1.4), like real life.
            val dayFactor = 1 + 0.4 * sin(local.toLocalDate().toEpochDay() * 1.7)
            var v = 122 + 12 * sin((hour - 4) / 24 * 2 * PI)
            // Meals: breakfast 8h, lunch 13h, dinner 20h.
            v += dayFactor * (meal(hour, 8.0, 80) + meal(hour, 13.0, 105) + meal(hour, 20.0, 90))
            // Physical work in the afternoon makes it fall on work days (the prototype's story).
            if (workDay) v -= 85 * dayFactor * bump(hour, 15.5, 1.1)
            // A night low every few days.
            if (local.dayOfMonth % 5 == 0) v -= 75 * bump(hour, 3.0, 0.8)
            v += random.nextDouble(-10.0, 10.0)
            val smooth = previous * 0.55 + v * 0.45
            val trend = trendOf(smooth - previous)
            previous = smooth
            out += GlucoseReading(id++, t, smooth.roundToInt().coerceIn(40, 400), trend, ReadingSource.Sensor)
            t = t.plusSeconds(300)
        }
        return out
    }

    private fun meal(hour: Double, at: Double, size: Int): Double {
        val dt = hour - at
        return if (dt < 0) 0.0 else size * (dt / 1.0) * exp(1 - dt / 1.0)
    }

    private fun bump(hour: Double, at: Double, width: Double): Double {
        val d = (hour - at) / width
        return exp(-d * d)
    }

    private fun trendOf(deltaPer5Min: Double) = when {
        deltaPer5Min > 10 -> Trend.RisingFast
        deltaPer5Min > 4 -> Trend.Rising
        deltaPer5Min < -10 -> Trend.FallingFast
        deltaPer5Min < -4 -> Trend.Falling
        else -> Trend.Stable
    }

    fun all(): List<GlucoseReading> = (readings + added).sortedBy { it.measuredAt }

    fun add(value: Int, at: Instant) {
        added += GlucoseReading(1_000_000L + added.size, at, value, Trend.Unknown, ReadingSource.Fingerstick)
    }

    fun alerts(): List<Alert> {
        val now = clock.instant()
        val list = listOf(
            Alert(
                id = "demo-predicted-low",
                type = "predicted_low",
                severity = AlertSeverity.Warning,
                title = "Risco de hipoglicemia em cerca de 25 minutos",
                message = "Com o ritmo de trabalho atual, a glicemia vai descer.",
                suggestedAction = "Faça uma pausa e coma 15 g de hidratos, por exemplo uma maçã.",
                triggeredAt = now.minus(Duration.ofMinutes(4)),
                pending = true,
            ),
            Alert(
                id = "demo-low-yesterday",
                type = "critical_low",
                severity = AlertSeverity.Critical,
                title = "Glicemia muito baixa",
                message = "A glicemia esteve em 52 mg/dL.",
                suggestedAction = null,
                triggeredAt = now.minus(Duration.ofHours(27)),
                pending = false,
            ),
            Alert(
                id = "demo-sensor",
                type = "sensor_expiring",
                severity = AlertSeverity.Info,
                title = "Sensor a expirar",
                message = "O sensor expira daqui a 2 dias.",
                suggestedAction = null,
                triggeredAt = now.minus(Duration.ofHours(50)),
                pending = false,
            ),
        )
        return list.map { if (it.id in acknowledged) it.copy(pending = false) else it }
    }

    fun acknowledge(id: String): Alert? {
        acknowledged += id
        return alerts().firstOrNull { it.id == id }
    }

    fun devices(): List<Device> {
        val now = clock.instant()
        return listOf(
            Device("demo-cgm", DeviceKind.CgmSensor, "Sensor de glicemia (exemplo)", DeviceStatus.Active, 82,
                now.minus(Duration.ofMinutes(1)), now.plus(Duration.ofDays(2))),
            Device("demo-watch", DeviceKind.Smartwatch, "Relógio (exemplo)", DeviceStatus.Active, 64,
                now.minus(Duration.ofMinutes(6)), null),
        )
    }
}

class DemoAccountRepository(private val data: DemoData) : AccountRepository {
    override suspend fun signInWithGoogle(idToken: String) = Result.success(data.user)
    override suspend fun me() = Result.success(data.user)
    override suspend fun patient() = Result.success<Patient?>(data.patient)
    override suspend fun completeOnboarding(patient: NewPatient) = Result.success(data.patient)
    override suspend fun deleteAccount() = Result.success(Unit)
}

class DemoGlucoseRepository(private val data: DemoData) : GlucoseRepository {
    override suspend fun latest() = Result.success(data.all().lastOrNull())
    override suspend fun range(from: Instant, to: Instant) =
        Result.success(data.all().filter { !it.measuredAt.isBefore(from) && it.measuredAt.isBefore(to) })
    override suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String): Result<Unit> {
        data.add(valueMgDl, measuredAt)
        return Result.success(Unit)
    }
}

class DemoAlertRepository(private val data: DemoData) : AlertRepository {
    override suspend fun pending() = Result.success(data.alerts().filter { it.pending })
    override suspend fun since(from: Instant) = Result.success(data.alerts().filter { !it.triggeredAt.isBefore(from) })
    override suspend fun acknowledge(id: String): Result<Alert> =
        data.acknowledge(id)?.let { Result.success(it) } ?: Result.failure(com.voltikhealth.app.data.api.AppError.NotFound)
}

class DemoDeviceRepository(private val data: DemoData) : DeviceRepository {
    override suspend fun devices() = Result.success(data.devices())
}

/** Demo sessions never register for push notifications. */
class DemoPushRepository : PushRepository {
    override suspend fun register(fcmToken: String) = Result.success("demo")
    override suspend fun unregister(id: String) = Result.success(Unit)
}

fun demoRepositories(data: DemoData = DemoData()) = Repositories(
    account = DemoAccountRepository(data),
    glucose = DemoGlucoseRepository(data),
    alerts = DemoAlertRepository(data),
    devices = DemoDeviceRepository(data),
    push = DemoPushRepository(),
)
