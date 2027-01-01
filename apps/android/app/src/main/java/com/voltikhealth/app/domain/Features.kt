package com.voltikhealth.app.domain

import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

// Types of the screens in the Android prototype (_docs/_Documentação/Protótipo and
// voltik-mobile-app.netlify.app): diary, history, doctor, Iris, profile and the
// other profiles (caregiver, health professional, company manager, administrator).

/**
 * Who is using the app: the patient, a caregiver or a health professional, each with its own
 * bottom bar as in the prototype. Company managers and administrators use the web portal.
 */
enum class Role { Patient, Caregiver, Professional }

/** The person shown in the header and on the profile card. */
data class Person(val name: String, val initials: String, val subtitle: String)

private val TITLES = setOf("Dr", "Dra", "Enf.ª", "Nurse")

/** Titles do not count: "Dra. Ana Ribeiro" and "Dr Ana Ribeiro" are AR. */
fun initialsOf(name: String): String =
    name.split(' ').filter { it.isNotBlank() && it.first().isUpperCase() && !it.endsWith('.') && it !in TITLES }.let { parts ->
        when {
            parts.isEmpty() -> name.take(2).uppercase()
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}"
        }
    }

/** [text] as it is compared in a search: "jose" finds "José". */
fun forSearch(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "")

private val ACCENTS = Regex("\\p{M}")

// ---------- home ----------

/**
 * The server's experimental forecast: about [valueMgDl] at [basedOnAt] + [minutesAhead],
 * with its 80% interval. [basedOnAt] and [createdAt] are null in the example data.
 */
data class Prediction(
    val valueMgDl: Int,
    val minutesAhead: Int,
    val curve: List<Int> = emptyList(),
    val ciLowMgDl: Int? = null,
    val ciHighMgDl: Int? = null,
    val predictedRisk: String = "none",
    val basedOnAt: Instant? = null,
    val createdAt: Instant? = null,
) {
    /** When the forecast is for. */
    val targetAt: Instant? get() = basedOnAt?.plus(Duration.ofMinutes(minutesAhead.toLong()))

    /**
     * A finger-prick out of range taken after the readings behind the forecast proves it wrong:
     * "keep sugar at hand" must never be under a 320. In range, a warning of a low still stands.
     */
    fun contradictedBy(latest: GlucoseReading?, t: Thresholds): Boolean =
        latest?.source == ReadingSource.Fingerstick && (basedOnAt == null || latest.measuredAt.isAfter(basedOnAt)) &&
            (latest.valueMgDl < t.targetMin || latest.valueMgDl > t.targetMax)

    /** A forecast is shown for 15 minutes, like the API serves it: never an old one as current. */
    fun isCurrent(now: Instant): Boolean =
        createdAt == null || Duration.between(createdAt, now) < Duration.ofMinutes(FRESH_MINUTES)

    companion object {
        const val FRESH_MINUTES = 15L
    }
}

/** What the forecast card tells the person, besides the numbers. */
enum class ForecastAdvice { StaysInRange, MayDrop, MayRise, AlreadyLow, None }

/**
 * The advice of the forecast card. It looks at the glucose now and at the whole
 * interval, not only at the point forecast: "stays in range" only when everything
 * says so, and never to someone who is already low.
 */
fun forecastAdvice(p: Prediction, now: GlucoseStatus, t: Thresholds): ForecastAdvice = when {
    now == GlucoseStatus.Low || now == GlucoseStatus.CriticalLow -> ForecastAdvice.AlreadyLow
    p.predictedRisk == "imminent_hypoglycemia" || (p.ciLowMgDl ?: p.valueMgDl) < t.targetMin -> ForecastAdvice.MayDrop
    now == GlucoseStatus.High || now == GlucoseStatus.CriticalHigh -> ForecastAdvice.None
    (p.ciHighMgDl ?: p.valueMgDl) > t.targetMax -> ForecastAdvice.MayRise
    now == GlucoseStatus.InRange && p.predictedRisk == "none" -> ForecastAdvice.StaysInRange
    else -> ForecastAdvice.None
}

// ---------- diary ----------

/** The five sections of the diary. The API has more meal types; they fold into these. */
enum class MealSlot { Breakfast, Lunch, Snack, Dinner, Other }

data class Food(
    val id: String,
    val name: String,
    /** "prato", "taça", "unidade", "copo" or the API's serving description. */
    val unit: String,
    val carbsPerUnit: Double,
    /** The API's serving id; null in the example data. */
    val servingId: String? = null,
)

data class DiaryItem(
    val id: String,
    val foodName: String,
    val quantity: Double,
    val unit: String,
    val carbs: Double,
    /** false: planned for later. "Comi isto" turns it into eaten. */
    val eaten: Boolean,
    /** When it was eaten or is planned for; null when nobody said. */
    val at: Instant? = null,
    /** The item inside the API's meal ([id] is the meal's); null for a meal with only carbohydrates. */
    val itemId: String? = null,
    val servingId: String? = null,
)

enum class InsulinKind { Rapid, Long }

data class InsulinDose(val id: String, val at: Instant, val units: Double, val kind: InsulinKind)

enum class Intensity { Light, Moderate, Vigorous }

/**
 * An estimate of the effort of a session a watch recorded, because Health Connect
 * does not say it: the average heart rate against the usual maximum for the age
 * (220 - age), below 64 % light, below 77 % moderate, vigorous from there.
 * [usual] is the answer without a heart rate or an age.
 */
fun estimateIntensity(avgBpm: Int?, age: Int?, usual: Intensity): Intensity {
    if (avgBpm == null || age == null || age !in 1..120) return usual
    val percent = avgBpm * 100.0 / (220 - age)
    return when {
        percent < 64 -> Intensity.Light
        percent < 77 -> Intensity.Moderate
        else -> Intensity.Vigorous
    }
}

data class ActivityEntry(
    val id: String,
    val name: String,
    val startedAt: Instant,
    val minutes: Int,
    val intensity: Intensity,
    /** "08:00–12:30"-style label of the example data; the API gives start and duration. */
    val label: String? = null,
)

data class DiaryDay(
    val date: LocalDate,
    val meals: Map<MealSlot, List<DiaryItem>>,
    val insulin: List<InsulinDose>,
    val activities: List<ActivityEntry>,
) {
    val items: List<DiaryItem> get() = MealSlot.entries.flatMap { meals[it].orEmpty() }
    val carbs: Double get() = items.sumOf { it.carbs }
    val eatenCarbs: Double get() = items.filter { it.eaten }.sumOf { it.carbs }
    val insulinUnits: Double get() = insulin.sumOf { it.units }
    val activeMinutes: Int get() = activities.sumOf { it.minutes }
    /** The first planned item of the day, in meal order: "Próxima refeição". */
    val nextPlanned: Pair<MealSlot, DiaryItem>? get() =
        MealSlot.entries.firstNotNullOfOrNull { slot -> meals[slot].orEmpty().firstOrNull { !it.eaten }?.let { slot to it } }

    companion object {
        fun empty(date: LocalDate) = DiaryDay(date, emptyMap(), emptyList(), emptyList())
    }
}

// ---------- history ----------

enum class Period { Day, Week, Month, Custom }

/** Glucose metrics of a period (GET /v1/me/stats). */
data class PeriodStats(
    val timeInRangePct: Int,
    val meanMgDl: Int,
    val lowEpisodes: Int,
    val highEpisodes: Int,
    /** Share of the time below and above the range, when known. */
    val belowPct: Int? = null,
    val abovePct: Int? = null,
    /** Under 54 and over 250 mg/dL, inside the two above: what is dangerous, apart from what is only out of range. */
    val veryLowPct: Int? = null,
    val veryHighPct: Int? = null,
    /** Share of the period with readings. */
    val coveragePct: Int? = null,
)

/** Time in range (%) by time of day; null when there are no readings then. */
data class DayParts(val night: Int?, val morning: Int?, val afternoon: Int?, val evening: Int?)

data class Report(
    val id: String,
    val title: String,
    val stats: PeriodStats,
    /** Iris's summary in plain words, one paragraph per item (patient and caregiver). */
    val simple: List<String>,
    /** The same summary in clinical terms (health professional). */
    val technical: List<String>,
    /** Coverage under 70 %: "dados insuficientes para conclusões clínicas". */
    val lowCoverage: Boolean = false,
    /** The days it covers; null when the server only gives a title. */
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    /** See [typicalDay]; empty with too few days. */
    val typicalDay: List<List<Int>> = emptyList(),
    /** A report of the server without the summary of Iris: it can be asked for. */
    val irisMissing: Boolean = false,
)

/** One line of the alert lists. */
enum class AlertLevel { Warn, Risk, Plain }

/** [whenLabel] is ready text ("Hoje, 10:12") in the example data; the API gives [at]. */
data class AlertItem(val whenLabel: String?, val title: String, val detail: String, val level: AlertLevel, val at: Instant? = null)

// ---------- doctor ----------

/** [id] is empty in the example data. */
data class Professional(val name: String, val specialty: String, val id: String = "") {
    val initials: String get() = initialsOf(name)
}

/** [notes] are what the doctor wrote after it; [missed] when the person did not come. */
data class Appointment(
    val id: String, val professional: Professional, val at: Instant, val reason: String? = null,
    val notes: String? = null, val missed: Boolean = false,
) {
    /** The video room opens 10 minutes before and stays open for an hour. */
    val opensAt: Instant get() = at.minus(Duration.ofMinutes(ROOM_MINUTES))
    fun canJoin(now: Instant): Boolean = !now.isBefore(opensAt) && now.isBefore(at.plus(OPEN_AFTER))

    companion object {
        const val ROOM_MINUTES = 10L
        val OPEN_AFTER: Duration = Duration.ofHours(1)
    }
}

/** [id] and [reportId] come from the server; the example data finds the report by its title. */
data class ChatMessage(val fromMe: Boolean, val text: String, val attachment: String? = null, val at: Instant? = null, val read: Boolean = false, val urgent: Boolean = false, val link: ChatLink? = null, /** The answer of Iris it belongs to, when the person can rate it. */ val irisId: String? = null, val rating: IrisRating? = null, val id: String? = null, val reportId: String? = null)

/** What the person thought of an answer of Iris; [code] as in the API. */
enum class IrisRating(val code: String) { Helpful("helpful"), NotHelpful("not_helpful"), Incorrect("incorrect") }

/** Where an answer of Iris can take the person ("Ver a semana"). */
enum class ChatLink { Week, Visits, Alerts, Diary }

/** [ended]: the doctor no longer follows the person, who can still read what was written. */
data class Thread(val id: String, val with: String, val initials: String, val subtitle: String, val messages: List<ChatMessage>, val phone: String? = null, val unread: Int = 0, val ended: Boolean = false)

// ---------- profile ----------

/** What a watch can share. Sleep exists only in the prototype's example data. */
enum class ShareKind { HeartRate, Steps, Effort, Glucose, Sleep }

/** [allowed]: Health Connect lets the app read it. */
data class ShareToggle(val kind: ShareKind, val on: Boolean, val allowed: Boolean = true)

/** [UpdateRequired]: up to Android 13 Health Connect is an app, missing or too old here. */
enum class HealthSupport { Available, UpdateRequired, Unavailable }

/** Reading with the app closed: allowed, not asked or refused, or not offered by this phone. */
enum class BackgroundRead { Allowed, Missing, Unsupported }

data class WatchSharing(
    val support: HealthSupport,
    val toggles: List<ShareToggle>,
    val background: BackgroundRead = BackgroundRead.Allowed,
    val lastSyncAt: Instant? = null,
    /** The last sync ended in an error that will not go away by itself. */
    val failed: Boolean = false,
    /** Readings the API did not accept in the last sync. */
    val refused: Int = 0,
    /** Some watch was removed from the account: what it measures is not sent. */
    val removedWatch: Boolean = false,
)

data class HeartRate(val bpm: Int, val measuredAt: Instant)

data class PersonalData(
    val name: String,
    val age: Int?,
    val occupation: String?,
    val diabetesType: DiabetesType?,
    val company: String?,
    /** "Google · manuel.s@exemplo.pt". */
    val account: String,
)

// ---------- health professional ----------

/** One of the patients of a health professional; [id] is the patient's. The shares are of the last 14 days, null without readings. */
data class PatientSummary(
    val id: String,
    val name: String,
    val age: Int,
    val diabetesType: DiabetesType?,
    val latest: LastValue?,
    val timeInRangePct: Int?,
    val belowPct: Int?,
    /** Alerts nobody confirmed yet. */
    val pending: Int = 0,
    /** Alerts of a very low or very high value in the last 7 days. */
    val criticalWeek: Int = 0,
    // Only in the example data: written from the readings, which the list of the API does not bring.
    val reason: String? = null,
    val note: String = "",
    val lows: Int? = null,
) {
    val initials: String get() = initialsOf(name)
    fun statusAt(now: Instant): GlucoseStatus = latest?.statusAt(now) ?: GlucoseStatus.Stale
}

/** Why a patient comes first in the list, always a fact of their own numbers. */
enum class LookFirst { LowNow, VeryHighNow, PendingAlerts, CriticalWeek, TimeBelow }

/** Under 4 % of the time below 70 mg/dL is the goal of the international consensus (Battelino et al., 2019). */
const val TIME_BELOW_GOAL_PCT = 4

fun PatientSummary.lookFirst(now: Instant): LookFirst? {
    val status = statusAt(now)
    return when {
        status == GlucoseStatus.Low || status == GlucoseStatus.CriticalLow -> LookFirst.LowNow
        status == GlucoseStatus.CriticalHigh -> LookFirst.VeryHighNow
        pending > 0 -> LookFirst.PendingAlerts
        criticalWeek > 0 -> LookFirst.CriticalWeek
        (belowPct ?: 0) >= TIME_BELOW_GOAL_PCT -> LookFirst.TimeBelow
        else -> null
    }
}

/** The chosen days of a patient, as in clinical reports. */
data class PatientFile(
    val from: LocalDate,
    val to: LocalDate,
    /** Null when there are no readings on these days. */
    val stats: PeriodStats?,
    /** Glucose management indicator; null for fewer than 14 days or with too few readings. */
    val gmi: Double?,
    val cvPct: Int?,
    /** Twenty-four hours from midnight: 10th, 25th, 50th, 75th and 90th percentiles. */
    val typicalDay: List<List<Int>>,
    val therapy: Therapy?,
    /** Only in the example data. */
    val pattern: Pair<String, String>? = null,
) {
    val coveragePct: Int get() = stats?.coveragePct ?: 0
}

data class AgendaEntry(val id: String, val date: LocalDate, val time: LocalTime, val patient: PatientSummary, val reason: String = "", val done: Boolean = false)

/**
 * What "Dados pessoais" can change. [patient] is null for a caregiver or a professional,
 * who only have a name and a phone number.
 */
data class ProfileEdit(val fullName: String, val phone: String?, val patient: PatientEdit?)

data class PatientEdit(
    val birthDate: java.time.LocalDate,
    val gender: Gender?,
    val occupation: String?,
    val diabetesType: DiabetesType,
    val therapy: Therapy?,
    val weightKg: Double?,
    val heightCm: Int?,
)
