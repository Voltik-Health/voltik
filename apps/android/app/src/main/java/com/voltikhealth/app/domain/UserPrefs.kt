package com.voltikhealth.app.domain

import kotlinx.serialization.Serializable

/** A dish the person created ("Os meus") or marked as a favourite. */
@Serializable
data class SavedFood(val id: String, val name: String, val unit: String, val carbs: Double, val servingId: String? = null) {
    fun toFood() = Food(id, name, unit, carbs, servingId)
}

fun Food.toSaved() = SavedFood(id, name, unit, carbsPerUnit, servingId)

/** [id] is the account's; null for one that is only on this phone, which the account does not have. */
@Serializable
data class SavedContact(val name: String, val relation: String, val phone: String, val id: String? = null, val sms: Boolean = true) {
    fun toContact() = EmergencyContact(name, relation, phone, id, sms)
}

fun EmergencyContact.toSaved() = SavedContact(name, relation, phone, id, sms)

/** The first and last day of a report the person made (epoch days). */
@Serializable
data class SavedReport(val from: Long, val to: Long)

/**
 * What the person chose on this phone. The API has no place for these yet, so they stay
 * on the phone, belong to one account ([owner]) and go away on sign-out.
 */
@Serializable
data class UserPrefs(
    val owner: String? = null,
    /** What the app opens as, chosen by someone with more than one profile. */
    val role: Role? = null,
    /** The person's own patient profile: an alert about another patient is about someone they follow. */
    val patientId: String? = null,
    /** The person's own steps for a low, agreed with the doctor. Null: never written. */
    val planLow: List<String>? = null,
    val planHigh: String? = null,
    val warnFalling: Boolean = true,
    val warnSensor: Boolean = true,
    val warnVisits: Boolean = true,
    val hideOnLockScreen: Boolean = true,
    /** 23:00–07:00 without sound, except the alerts that always ring. */
    val quietNights: Boolean = false,
    val bigHome: Boolean = false,
    val favourites: List<SavedFood> = emptyList(),
    val myFoods: List<SavedFood> = emptyList(),
    /** "Antes de comer", "Depois de comer", "Ao deitar" of a fingerstick, by its time (epoch seconds). */
    val readingContext: Map<String, String> = emptyMap(),
    /** When to measure again after treating a low (epoch milliseconds). */
    val recheckAt: Long? = null,
    /** Who to call: a copy of the account's, for a low without internet, and the ones only on this phone. */
    val contacts: List<SavedContact> = emptyList(),
    /** Per followed person (caregiver): the optional alerts that are off, as "<patient id>:low". */
    val followedOff: Set<String> = emptySet(),
    /** How values are written on screen. */
    val units: Units = Units(),
    /** The reports the person made, by their dates; the numbers are worked out again each time. */
    val reports: List<SavedReport> = emptyList(),
)
