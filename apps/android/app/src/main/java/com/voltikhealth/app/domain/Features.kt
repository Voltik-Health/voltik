package com.voltikhealth.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

// Types of the screens in the Android prototype (_docs/_Documentação/Protótipo and
// voltik-mobile-app.netlify.app): diary, history, doctor, Iris, profile and the
// other profiles (caregiver, health professional, company manager, administrator).

/** Who is using the app. Each role has its own bottom bar, as in the prototype. */
enum class Role { Patient, Caregiver, Professional, Manager, Admin }

/** The person shown in the header and on the profile card. */
data class Person(val name: String, val initials: String, val subtitle: String)

fun initialsOf(name: String): String =
    name.split(' ').filter { it.isNotBlank() && it.first().isUpperCase() }.let { parts ->
        when {
            parts.isEmpty() -> name.take(2).uppercase()
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}"
        }
    }

// ---------- home ----------

/** The server's forecast of the glucose in [minutesAhead] minutes. */
data class Prediction(val valueMgDl: Int, val minutesAhead: Int, val curve: List<Int>)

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
)

enum class InsulinKind { Rapid, Long }

data class InsulinDose(val id: String, val at: Instant, val units: Double, val kind: InsulinKind)

enum class Intensity { Light, Moderate, Vigorous }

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
)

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
)

/** One line of the alert lists. */
enum class AlertLevel { Warn, Risk, Plain }

/** [whenLabel] is ready text ("Hoje, 10:12") in the example data; the API gives [at]. */
data class AlertItem(val whenLabel: String?, val title: String, val detail: String, val level: AlertLevel, val at: Instant? = null)

// ---------- doctor ----------

data class Professional(val name: String, val specialty: String) {
    val initials: String get() = initialsOf(name.removePrefix("Dra. ").removePrefix("Dr. ").removePrefix("Enf.ª "))
}

data class Appointment(val id: String, val professional: Professional, val at: Instant)

data class ChatMessage(val fromMe: Boolean, val text: String, val attachment: String? = null)

data class Thread(val id: String, val with: String, val initials: String, val subtitle: String, val messages: List<ChatMessage>)

// ---------- profile ----------

data class EmergencyContact(val name: String, val relation: String, val phone: String)

enum class CarePermission { AlertsOnly, AlertsAndValues, Full }

data class Caregiver(val name: String, val relation: String, val permission: CarePermission)

data class InviteCode(val code: String, val validHours: Int)

data class ShareToggle(val key: String, val label: String, val on: Boolean)

data class Subscription(val planName: String, val sponsor: String?, val active: Boolean)

data class PersonalData(
    val name: String,
    val age: Int?,
    val occupation: String?,
    val diabetesType: DiabetesType?,
    val company: String?,
    /** "Google · manuel.s@exemplo.pt". */
    val account: String,
)

// ---------- caregiver ----------

data class FollowedPerson(
    val shortName: String,
    val fullName: String,
    val initials: String,
    val glucose: Int,
    val status: GlucoseStatus,
    val syncedAgo: String,
    val permission: CarePermission,
    val series: List<Int>,
)

// ---------- health professional ----------

data class PatientSummary(
    val index: Int,
    val name: String,
    val initials: String,
    val age: Int,
    val diabetesLabel: String,
    val timeInRangePct: Int,
    val weekAlerts: Int,
    val syncedAgo: String,
    val glucose: Int,
    val status: GlucoseStatus,
)

data class AgendaEntry(val time: LocalTime, val patient: PatientSummary)

// ---------- company manager ----------

enum class CodeState { Used, Unused, Expired }

data class CompanyCode(val code: String, val state: CodeState, val usedBy: String?, val validUntil: String)

data class CompanyPanel(
    val company: String,
    val seatsUsed: Int,
    val seats: Int,
    val unusedCodes: Int,
    val daysWithoutAccidents: Int,
    val sickLeaveChangePct: Int,
    val alertsByTeam: List<Pair<String, Int>>,
)

// ---------- administrator ----------

data class AccountRow(val index: Int, val name: String, val email: String, val role: String, val organisation: String, val active: Boolean)

data class Organisation(val name: String, val sector: String, val seats: Int, val used: Int, val until: String)
