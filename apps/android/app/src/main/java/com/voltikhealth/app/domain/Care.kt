package com.voltikhealth.app.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// The people around a patient, seen from each side: who the patient lets see their data,
// who a caregiver follows, and the patients of a health professional.

// ---------- the patient's side ----------

/** What a caregiver may see. The patient chooses it, and the server is who enforces it. */
enum class CarePermission(val api: String) {
    AlertsOnly("alerts_only"), AlertsAndValues("alerts_and_values"), Full("full_access");

    /** A level this version does not know shows the least. */
    companion object { fun from(api: String?) = entries.firstOrNull { it.api == api } ?: AlertsOnly }
}

/** [id] is null for a contact kept only on this phone, which the account does not have yet. [sms]: gets the texts of an alert nobody answers. */
data class EmergencyContact(val name: String, val relation: String, val phone: String, val id: String? = null, val sms: Boolean = true)

/** Someone the patient lets see their data; [id] is the link's. [relation] is empty when nobody said. */
data class Caregiver(val id: String, val name: String, val relation: String, val permission: CarePermission)

/** A health professional who follows the patient; [id] is the follow-up's. */
data class CareClinician(val id: String, val name: String, val specialty: String, val institution: String?, val since: LocalDate)

/** Only who has access now. */
data class CareTeam(val caregivers: List<Caregiver>, val clinicians: List<CareClinician>) {
    val size: Int get() = caregivers.size + clinicians.size
}

enum class InviteKind(val api: String) { Caregiver("caregiver"), Professional("health_professional") }

/** A code nobody used yet. [permission] is null for a health professional. */
data class CareInvite(val id: String, val kind: InviteKind, val code: String, val permission: CarePermission?, val relation: String, val expiresAt: Instant)

/** The people the patient chooses between when inviting or adding a contact, in both languages. */
val RELATIONS = listOf("Filho/a" to "Child", "Marido/mulher" to "Partner", "Irmão/ã" to "Sibling", "Vizinho/a" to "Neighbour", "Colega de trabalho" to "Colleague", "Outra pessoa" to "Someone else")

/** Relations are kept in one language and shown in the app's; what the person wrote stays as it is. */
fun relationName(kept: String): String =
    (RELATIONS + listOf("Filha" to "Daughter", "Filho" to "Son", "Pai" to "Father", "Mãe" to "Mother")).firstOrNull { it.first == kept || it.second == kept }?.let { tr(it.first, it.second) } ?: kept

/** "K7MQ2XRP" as people read it out: "K7MQ 2XRP". Whoever types it may leave the space out. */
fun spacedCode(code: String): String = if (code.any { !it.isLetterOrDigit() }) code else code.chunked(4).joinToString(" ")

/** Where the plan comes from. */
enum class PlanSource { Free, Company, Subscription }

/**
 * The plan in force. [sponsor]: the company whose code was used, and [sponsorActive]: whether its
 * licence counts now, also when the plan is another one. [endsOn]: when the contract or the subscription ends.
 */
data class Subscription(
    val planName: String, val sponsor: String?, val active: Boolean, val source: PlanSource = PlanSource.Company, val endsOn: LocalDate? = null, val sponsorActive: Boolean = false,
)

// ---------- values of someone else ----------

/**
 * The newest glucose of someone else, with the [band] the server worked out from *their* limits.
 * It comes however old it is, so what to show depends on the moment: an old value is never "Tudo bem".
 */
data class LastValue(val valueMgDl: Int, val measuredAt: Instant, val trend: Trend, val band: GlucoseStatus) {
    fun statusAt(now: Instant): GlucoseStatus = if (minutesAt(now) > Clinical.STALE_MINUTES) GlucoseStatus.Stale else band
    fun minutesAt(now: Instant): Long = Duration.between(measuredAt, now).toMinutes().coerceAtLeast(0)
}

/** Some minutes of readings together. */
data class SeriesPoint(val at: Instant, val mean: Int, val min: Int, val max: Int) {
    /** The value to draw: a low or a high is never averaged away, and the low comes first. */
    fun shown(t: Thresholds): Int = when {
        min < t.targetMin -> min
        max > t.targetMax -> max
        else -> mean
    }
}

/** The points of a chart, with the limits of the person they are about. */
data class DayChart(val thresholds: Thresholds, val points: List<SeriesPoint>)

/** How the last night went, from 23:00 to 07:00. */
data class NightSummary(val points: List<SeriesPoint>, val calm: Boolean, val lowest: Int, val lowestAt: Instant, val from: Instant, val to: Instant)

/**
 * The night that ended last, from [series]; null when the readings do not cover it from one end
 * to the other: half a night must not be told as a quiet one.
 */
fun lastNight(series: List<SeriesPoint>, t: Thresholds, now: Instant, zone: ZoneId): NightSummary? {
    val today = now.atZone(zone).toLocalDate()
    val ended = today.atTime(LocalTime.of(7, 0)).atZone(zone).toInstant()
    val to = if (ended.isAfter(now)) today.minusDays(1).atTime(LocalTime.of(7, 0)).atZone(zone).toInstant() else ended
    val from = to.atZone(zone).toLocalDate().minusDays(1).atTime(LocalTime.of(23, 0)).atZone(zone).toInstant()
    val night = series.filter { !it.at.isBefore(from) && it.at.isBefore(to) }.sortedBy { it.at }
    if (night.size < 2) return null
    val gaps = listOf(Duration.between(from, night.first().at), Duration.between(night.last().at, to)) + night.zipWithNext { a, b -> Duration.between(a.at, b.at) }
    if (gaps.any { it > Duration.ofMinutes(NIGHT_GAP_MINUTES) }) return null
    val lowest = night.minBy { it.min }
    return NightSummary(night, night.all { it.min >= t.targetMin && it.max <= t.targetMax }, lowest.min, lowest.at, from, to)
}

private const val NIGHT_GAP_MINUTES = 60L

// ---------- caregiver ----------

/** Someone the caregiver follows; [id] is the patient's. Without permission for values, [latest] and [series] are empty. */
data class FollowedPerson(
    val id: String,
    val linkId: String,
    val shortName: String,
    val fullName: String,
    val permission: CarePermission,
    val latest: LastValue? = null,
    /** The last 3 hours. */
    val series: List<SeriesPoint> = emptyList(),
    /** Alerts nobody confirmed yet, and how many of them are of a very low or very high value. */
    val pending: Int = 0,
    val pendingCritical: Int = 0,
    /** Their sensor is a Dexcom account: no alert comes from it. */
    val fromDexcom: Boolean = false,
    // Only in the example data: the API has no phone number, no summary and no messages.
    val phone: String? = null,
    val summary: String = "",
    val threadId: String? = null,
    /** Their experimental forecast points to a low, even with the value of now in range. */
    val atRisk: Boolean = false,
) {
    val initials: String get() = initialsOf(fullName)
    val seesValues: Boolean get() = permission != CarePermission.AlertsOnly

    /** Out of their own range now. An old value says nothing about now. */
    private fun isOut(now: Instant): Boolean = seesValues && when (latest?.statusAt(now)) {
        null, GlucoseStatus.InRange, GlucoseStatus.Stale -> false
        else -> true
    }

    /**
     * Whether they need a look: an alert to answer, a value out of range or a risk of a low.
     * Without permission for values only the alerts say it.
     */
    fun needsLook(now: Instant): Boolean = pending > 0 || atRisk || isOut(now)

    /** Nothing recent to say how they are, which is never told as "Está tudo bem". Someone who only measures by finger-prick is often here. */
    fun isSilent(now: Instant): Boolean = seesValues && (latest == null || latest.statusAt(now) == GlucoseStatus.Stale)
}

/** Whom the caregiver looks at first: very low or very high alerts, who needs a look, who has no recent value, then by name. */
fun List<FollowedPerson>.firstWhoNeeds(now: Instant): List<FollowedPerson> = sortedWith(
    compareByDescending<FollowedPerson> { it.pendingCritical > 0 }.thenByDescending { it.needsLook(now) }.thenByDescending { it.isSilent(now) }.thenBy { it.shortName.lowercase() },
)

/** One thing of the diary of a followed person, for a list by hour. */
sealed interface DayRecord {
    val at: Instant

    data class Meal(override val at: Instant, val slot: MealSlot, val items: List<DiaryItem>) : DayRecord
    data class Insulin(override val at: Instant, val dose: InsulinDose) : DayRecord
    data class Activity(override val at: Instant, val activity: ActivityEntry) : DayRecord
}

/** The last 24 hours of a followed person. What is null is not shared with this caregiver, or there is none. */
data class FollowedDay(
    val name: String,
    val permission: CarePermission,
    val thresholds: Thresholds? = null,
    val latest: LastValue? = null,
    val series: List<SeriesPoint> = emptyList(),
    val heartRate: HeartRate? = null,
    val prediction: Prediction? = null,
    /** Newest first. */
    val alerts: List<Alert> = emptyList(),
    /** Newest first; null when the diary is not shared. */
    val records: List<DayRecord>? = null,
)

/**
 * The forecast while it still says something about now: the value is recent, and nothing
 * measured after it is out of range. The API does not tell here a finger-prick from the
 * sensor, so any newer value counts.
 */
fun FollowedDay.forecastAt(now: Instant): Prediction? {
    val value = latest ?: return null
    val status = value.statusAt(now)
    return prediction?.takeIf { p ->
        status != GlucoseStatus.Stale && p.isCurrent(now) &&
            (status == GlucoseStatus.InRange || p.basedOnAt == null || !value.measuredAt.isAfter(p.basedOnAt))
    }
}

/** An alert of one of the followed people. */
data class FollowedAlert(val personId: String, val personName: String, val alert: Alert)

/** What a code opened: whose data, and as what. */
data class JoinedPatient(val patientId: String, val name: String, val kind: InviteKind, val permission: CarePermission?) {
    val role: Role get() = if (kind == InviteKind.Professional) Role.Professional else Role.Caregiver
}
