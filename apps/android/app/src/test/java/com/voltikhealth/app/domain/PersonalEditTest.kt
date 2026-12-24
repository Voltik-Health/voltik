package com.voltikhealth.app.domain

import com.voltikhealth.app.ui.patient.Checked
import com.voltikhealth.app.ui.patient.FieldProblem
import com.voltikhealth.app.ui.patient.PersonalField
import com.voltikhealth.app.ui.patient.SensorState
import com.voltikhealth.app.ui.patient.checkDraft
import com.voltikhealth.app.ui.patient.currentSensor
import com.voltikhealth.app.ui.patient.draftOf
import com.voltikhealth.app.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

/** What can be typed in "Dados pessoais" and when a sensor counts as connected. */
class PersonalEditTest {
    private val today = LocalDate.of(2026, 11, 27)
    private val user = User("u", "Rosa Lima", "rosa@exemplo.pt", null, setOf(ProfileType.Patient), "+351912000111")
    private val patient = Patient(LocalDate.of(1952, 3, 2), DiabetesType.Type2, Therapy.OralMedication, "Costureira", Thresholds(), Gender.Female, 72.45, 158)

    private fun edit(field: PersonalField, draft: String, p: Patient? = patient) = (checkDraft(field, draft, user, p, today) as Checked.Ok).edit
    private fun wrong(field: PersonalField, draft: String, p: Patient? = patient) = (checkDraft(field, draft, user, p, today) as Checked.Wrong).why

    @Test fun `phones are stored with the country code`() {
        listOf("912 345 678", "912345678", "+351 912 345 678", "00351912345678", "351 912-345-678", "(912) 345.678").forEach {
            assertEquals(it, "+351912345678", edit(PersonalField.Phone, it).phone)
        }
        assertEquals("+351213456789", edit(PersonalField.Phone, "213 456 789").phone)
        assertEquals("+34612345678", edit(PersonalField.Phone, "+34 612 345 678").phone)
        assertEquals("+5511987654321", edit(PersonalField.Phone, "0055 11 98765-4321").phone)
        assertNull(edit(PersonalField.Phone, "  ").phone)
    }

    @Test fun `phones that cannot be right say why`() {
        assertEquals(FieldProblem.PhoneShort, wrong(PersonalField.Phone, "912 345 67"))
        assertEquals(FieldProblem.PhoneShort, wrong(PersonalField.Phone, "+351 91234567"))
        assertEquals(FieldProblem.PhoneLong, wrong(PersonalField.Phone, "912 345 6789"))
        assertEquals(FieldProblem.PhoneUnknown, wrong(PersonalField.Phone, "612 345 678")) // Spanish, without its code
        assertEquals(FieldProblem.PhoneUnknown, wrong(PersonalField.Phone, "91234a678"))
        assertEquals(FieldProblem.PhoneUnknown, wrong(PersonalField.Phone, "+0123456789"))
    }

    @Test fun `opening a field and saving it changes nothing`() {
        val same = edit(PersonalField.Name, user.fullName)
        PersonalField.entries.forEach { f ->
            listOf(true, false).forEach { comma -> assertEquals("$f", same, edit(f, draftOf(f, user, patient, comma))) }
        }
        assertEquals("72,45", draftOf(PersonalField.Weight, user, patient, comma = true))
    }

    @Test fun `weight and height`() {
        assertEquals(72.5, edit(PersonalField.Weight, "72,5").patient!!.weightKg!!, 0.0)
        assertEquals(72.5, edit(PersonalField.Weight, "72.5").patient!!.weightKg!!, 0.0)
        assertNull(edit(PersonalField.Weight, "").patient!!.weightKg)
        listOf("1", "501").forEach { assertEquals(FieldProblem.WeightRange, wrong(PersonalField.Weight, it)) }
        listOf("7,2,5", ",", "72,555").forEach { assertEquals(FieldProblem.WeightInvalid, wrong(PersonalField.Weight, it)) }
        assertEquals(172, edit(PersonalField.Height, "172").patient!!.heightCm)
        assertEquals(172, edit(PersonalField.Height, "1,72").patient!!.heightCm)
        assertNull(edit(PersonalField.Height, "").patient!!.heightCm)
        listOf("29", "261").forEach { assertEquals(FieldProblem.HeightRange, wrong(PersonalField.Height, it)) }
        assertEquals(FieldProblem.HeightInvalid, wrong(PersonalField.Height, "172,5"))
    }

    @Test fun `birth date`() {
        assertEquals(LocalDate.of(1952, 2, 29), edit(PersonalField.Birth, "29/2/1952").patient!!.birthDate)
        assertEquals(today, edit(PersonalField.Birth, "27/11/2026").patient!!.birthDate)
        assertEquals(LocalDate.of(1900, 1, 1), edit(PersonalField.Birth, "01/01/1900").patient!!.birthDate)
        assertEquals(FieldProblem.BirthMissing, wrong(PersonalField.Birth, "2//1952"))
        assertEquals(FieldProblem.BirthYearShort, wrong(PersonalField.Birth, "2/3/52"))
        assertEquals(FieldProblem.BirthInvalid, wrong(PersonalField.Birth, "31/2/1952"))
        assertEquals(FieldProblem.BirthFuture, wrong(PersonalField.Birth, "28/11/2026"))
        assertEquals(FieldProblem.BirthOld, wrong(PersonalField.Birth, "31/12/1899"))
    }

    @Test fun `names, choices and optional things`() {
        assertEquals("Rosa Maria Lima", edit(PersonalField.Name, "  Rosa  Maria Lima ").fullName)
        assertEquals(FieldProblem.NameEmpty, wrong(PersonalField.Name, "   "))
        assertNull(edit(PersonalField.Job, " ").patient!!.occupation)
        assertNull(edit(PersonalField.Therapy, "").patient!!.therapy)
        assertEquals(Gender.Undisclosed, edit(PersonalField.Gender, "Undisclosed").patient!!.gender)
        // A caregiver only has a name and a phone.
        assertNull(edit(PersonalField.Name, "Inês", p = null).patient)
    }

    @Test fun `a type of diabetes this version does not know is never replaced by a guess`() {
        val unknown = patient.copy(diabetesType = null)
        assertEquals(FieldProblem.TypeFirst, wrong(PersonalField.Weight, "70", unknown))
        assertEquals(FieldProblem.TypeMissing, wrong(PersonalField.Diabetes, "", unknown))
        assertNull(edit(PersonalField.Name, "Rosa", unknown).patient)
        assertEquals(DiabetesType.Lada, edit(PersonalField.Diabetes, "Lada", unknown).patient!!.diabetesType)
    }

    private fun sensor(status: DeviceStatus, expires: Duration = Duration.ofDays(9)) =
        Device("s", DeviceKind.CgmSensor, "Sensor", status, 80, NOW, NOW.plus(expires), NOW.minus(Duration.ofDays(5)))
    private fun reading(minutesAgo: Long) = GlucoseReading(1, NOW.minusSeconds(minutesAgo * 60), 112, Trend.Stable, ReadingSource.Sensor)

    private fun sensorState(d: Device, r: GlucoseReading?, now: java.time.Instant) = com.voltikhealth.app.ui.patient.sensorInfo(listOf(d), r, now, java.time.ZoneOffset.UTC, true).state

    @Test fun `a sensor is connected only while its values are recent`() {
        assertEquals(SensorState.Connected, sensorState(sensor(DeviceStatus.Active), reading(10), NOW))
        assertEquals(SensorState.Lost, sensorState(sensor(DeviceStatus.Active), reading(11), NOW))
        assertEquals(SensorState.Lost, sensorState(sensor(DeviceStatus.Active), null, NOW))
        assertEquals(SensorState.Lost, sensorState(sensor(DeviceStatus.Disconnected), reading(1), NOW))
        assertEquals(SensorState.WarmingUp, sensorState(sensor(DeviceStatus.WarmingUp), null, NOW))
        assertEquals(SensorState.Ended, sensorState(sensor(DeviceStatus.Expired), reading(1), NOW))
        assertEquals(SensorState.Ended, sensorState(sensor(DeviceStatus.Active, Duration.ZERO), reading(11), NOW))
    }

    @Test fun `the sensor in use is never one already replaced`() {
        val old = sensor(DeviceStatus.Replaced)
        val ended = sensor(DeviceStatus.Expired)
        val new = sensor(DeviceStatus.WarmingUp).copy(id = "n")
        assertEquals("n", currentSensor(listOf(old, ended, new))?.id)
        assertNull(currentSensor(listOf(old)))
    }
}
