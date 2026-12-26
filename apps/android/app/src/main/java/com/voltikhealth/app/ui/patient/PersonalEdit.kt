package com.voltikhealth.app.ui.patient

import com.voltikhealth.app.data.repo.matches
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.Gender
import com.voltikhealth.app.domain.HeightUnit
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PatientEdit
import com.voltikhealth.app.domain.ProfileEdit
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Units
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.WeightUnit
import com.voltikhealth.app.domain.cmToFeet
import com.voltikhealth.app.domain.feetToCm
import com.voltikhealth.app.domain.kgToLb
import com.voltikhealth.app.domain.lbToKg
import java.time.LocalDate
import kotlinx.coroutines.Job

// The rules of "Dados pessoais", without any screen: what was typed becomes a value the API
// accepts (MeUpdate and PatientUpdate in api/openapi.yaml) or a problem to explain.

/** What can be changed in "Dados pessoais", one thing per screen. */
enum class PersonalField { Name, Phone, Birth, Gender, Job, Diabetes, Therapy, Weight, Height }

/** Why something typed cannot be saved. The screen says it in words, next to the field. */
enum class FieldProblem { NameEmpty, PhoneShort, PhoneLong, PhoneUnknown, BirthMissing, BirthYearShort, BirthInvalid, BirthFuture, BirthOld, TypeMissing, TypeFirst, WeightInvalid, WeightRange, HeightInvalid, HeightRange, InchesRange }

sealed interface Checked {
    data class Ok(val edit: ProfileEdit) : Checked
    data class Wrong(val why: FieldProblem) : Checked
}

const val NAME_MAX = 150
const val JOB_MAX = 100
private val WEIGHT = 2.0..500.0
private val HEIGHT = 30..260
private val OLDEST = LocalDate.of(1900, 1, 1)
private val E164 = Regex("^\\+[1-9][0-9]{7,14}$")

/** What the field shows when it opens. Dates are "day/month/year"; choices are the enum's name. */
fun draftOf(field: PersonalField, user: User, patient: Patient?, comma: Boolean, units: Units = Units()): String = when (field) {
    PersonalField.Name -> user.fullName
    PersonalField.Phone -> user.phone?.let(::showPhone).orEmpty()
    PersonalField.Birth -> patient?.birthDate?.let { "${it.dayOfMonth}/${it.monthValue}/${it.year}" } ?: "//"
    PersonalField.Gender -> patient?.gender?.name.orEmpty()
    PersonalField.Job -> patient?.occupation.orEmpty()
    PersonalField.Diabetes -> patient?.diabetesType?.name.orEmpty()
    PersonalField.Therapy -> patient?.therapy?.name.orEmpty()
    PersonalField.Weight -> patient?.weightKg?.let { showWeight(it, comma, units.weight) }.orEmpty()
    PersonalField.Height ->
        if (units.height == HeightUnit.Cm) patient?.heightCm?.toString().orEmpty() else patient?.heightCm?.let { cmToFeet(it) }?.let { (f, i) -> "$f/$i" } ?: "/"
}

/** The whole profile with only [field] changed to what [draft] says. */
fun checkDraft(field: PersonalField, draft: String, user: User, patient: Patient?, today: LocalDate, units: Units = Units()): Checked {
    val text = draft.trim()
    // A type this version does not know is never replaced by a guess: the person chooses it first.
    val type = if (field == PersonalField.Diabetes) DiabetesType.entries.firstOrNull { it.name == text } else patient?.diabetesType
    val now = if (patient == null || type == null) null
    else PatientEdit(patient.birthDate, patient.gender, patient.occupation, type, patient.therapy, patient.weightKg, patient.heightCm)
    val current = ProfileEdit(user.fullName, user.phone, now)

    if (field == PersonalField.Name) {
        val name = text.replace(Regex("\\s+"), " ")
        return if (name.isEmpty()) Checked.Wrong(FieldProblem.NameEmpty) else Checked.Ok(current.copy(fullName = name))
    }
    if (field == PersonalField.Phone) {
        if (text.isEmpty()) return Checked.Ok(current.copy(phone = null))
        return when (val p = parsePhone(text)) {
            is Phone.Ok -> Checked.Ok(current.copy(phone = p.e164))
            is Phone.Wrong -> Checked.Wrong(p.why)
        }
    }
    if (now == null) return Checked.Wrong(if (field == PersonalField.Diabetes) FieldProblem.TypeMissing else FieldProblem.TypeFirst)
    fun ok(p: PatientEdit) = Checked.Ok(current.copy(patient = p))
    return when (field) {
        PersonalField.Birth -> {
            val parts = draft.split('/').map { it.trim() }
            if (parts.size != 3 || parts.any { it.isEmpty() }) return Checked.Wrong(FieldProblem.BirthMissing)
            if (parts[2].length < 4) return Checked.Wrong(FieldProblem.BirthYearShort)
            val date = birthOf(draft) ?: return Checked.Wrong(FieldProblem.BirthInvalid)
            when {
                date.isAfter(today) -> Checked.Wrong(FieldProblem.BirthFuture)
                date.isBefore(OLDEST) -> Checked.Wrong(FieldProblem.BirthOld)
                else -> ok(now.copy(birthDate = date))
            }
        }
        PersonalField.Gender -> ok(now.copy(gender = Gender.entries.firstOrNull { it.name == text }))
        PersonalField.Job -> ok(now.copy(occupation = text.ifEmpty { null }))
        PersonalField.Therapy -> ok(now.copy(therapy = Therapy.entries.firstOrNull { it.name == text }))
        PersonalField.Weight -> {
            if (text.isEmpty()) return ok(now.copy(weightKg = null))
            val typed = decimal(text) ?: return Checked.Wrong(FieldProblem.WeightInvalid)
            // Untouched, it stays as it was: pounds have fewer decimals than what is kept.
            if (units.weight == WeightUnit.Lb && now.weightKg?.let(::kgToLb) == typed) return ok(now)
            val kg = if (units.weight == WeightUnit.Lb) lbToKg(typed) else typed
            if (kg in WEIGHT) ok(now.copy(weightKg = kg)) else Checked.Wrong(FieldProblem.WeightRange)
        }
        PersonalField.Height -> {
            if (units.height == HeightUnit.FtIn) {
                if (text.isEmpty() || text == "/") return ok(now.copy(heightCm = null))
                val feet = text.substringBefore('/').toIntOrNull()
                val inches = text.substringAfter('/', "").let { if (it.isEmpty()) 0 else it.toIntOrNull() }
                if (feet == null || inches == null || inches > 11) return Checked.Wrong(FieldProblem.InchesRange)
                if (now.heightCm?.let(::cmToFeet) == feet to inches) return ok(now)
                val cm = feetToCm(feet, inches)
                return if (cm in HEIGHT) ok(now.copy(heightCm = cm)) else Checked.Wrong(FieldProblem.HeightRange)
            }
            if (text.isEmpty()) return ok(now.copy(heightCm = null))
            val typed = decimal(text) ?: return Checked.Wrong(FieldProblem.HeightInvalid)
            // "1,72" is a height in metres: nobody is 1.72 cm tall.
            val cm = if (typed < 3) Math.round(typed * 100).toInt() else if (typed % 1.0 == 0.0) typed.toInt() else return Checked.Wrong(FieldProblem.HeightInvalid)
            if (cm in HEIGHT) ok(now.copy(heightCm = cm)) else Checked.Wrong(FieldProblem.HeightRange)
        }
        else -> ok(now)
    }
}

/** The date of a "day/month/year" draft, or null when it does not exist (31 February). */
fun birthOf(draft: String): LocalDate? {
    val (d, m, y) = draft.split('/').map { it.trim().toIntOrNull() }.takeIf { it.size == 3 } ?: return null
    if (d == null || m == null || y == null) return null
    return runCatching { LocalDate.of(y, m, d) }.getOrNull()
}

internal sealed interface Phone {
    data class Ok(val e164: String) : Phone
    data class Wrong(val why: FieldProblem) : Phone
}

/** "912 345 678", "00351 912345678" and "+34 612 345 678" become E.164. Without a country code it is Portuguese. */
internal fun parsePhone(typed: String): Phone {
    if (typed.any { !it.isDigit() && it !in " +-./()\u00A0" } || typed.lastIndexOf('+') > 0) return Phone.Wrong(FieldProblem.PhoneUnknown)
    val digits = typed.filter { it in '0'..'9' }
    val international = when {
        typed.startsWith("+") -> digits
        digits.startsWith("00") -> digits.drop(2)
        digits.length == 12 && digits.startsWith(PT) -> digits
        else -> null
    }
    if (international == null || international.startsWith(PT)) {
        val national = international?.drop(PT.length) ?: digits
        return when {
            national.length < 9 -> Phone.Wrong(FieldProblem.PhoneShort)
            national.length > 9 -> Phone.Wrong(FieldProblem.PhoneLong)
            // 9 mobile, 2 landline, 3 internet. A number of another country must not become a Portuguese one.
            national[0] !in "923" -> Phone.Wrong(FieldProblem.PhoneUnknown)
            else -> Phone.Ok("+$PT$national")
        }
    }
    return when {
        E164.matches("+$international") -> Phone.Ok("+$international")
        international.length < 8 -> Phone.Wrong(FieldProblem.PhoneShort)
        international.length > 15 -> Phone.Wrong(FieldProblem.PhoneLong)
        else -> Phone.Wrong(FieldProblem.PhoneUnknown)
    }
}

private const val PT = "351"

/** "+351912345678" as people write it here: "912 345 678". Other countries keep their code. */
fun showPhone(e164: String): String {
    val national = e164.removePrefix("+$PT")
    return if (national != e164 && national.length == 9) national.chunked(3).joinToString(" ") else e164
}

/** At most two decimals, like the API keeps them. */
private fun decimal(text: String): Double? =
    text.replace(',', '.').takeIf { Regex("\\d{1,4}(\\.\\d{0,2})?").matches(it) }?.toDoubleOrNull()

/** Every decimal that was saved, so opening and saving again changes nothing. */
fun showWeight(kg: Double, comma: Boolean, unit: WeightUnit = WeightUnit.Kg): String =
    java.math.BigDecimal.valueOf(if (unit == WeightUnit.Kg) kg else kgToLb(kg)).stripTrailingZeros().toPlainString().let { if (comma) it.replace('.', ',') else it }
