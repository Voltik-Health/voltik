package com.voltikhealth.app.domain

import com.voltikhealth.app.LISBON
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.ui.caregiver.typedCode
import com.voltikhealth.app.ui.common.timedValues
import com.voltikhealth.app.ui.kit.Kept
import com.voltikhealth.app.ui.kit.orLast
import com.voltikhealth.app.ui.patient.withContacts
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the app says about someone else's glucose, and about who sees it. */
class FollowedTest {
    @After fun portuguese() { AppLanguage.english = false }

    private fun value(mgDl: Int, minutesAgo: Long, band: GlucoseStatus = GlucoseStatus.InRange) = LastValue(mgDl, NOW.minus(Duration.ofMinutes(minutesAgo)), Trend.Falling, band)
    private fun person(name: String, latest: LastValue? = value(110, 2), permission: CarePermission = CarePermission.Full, pending: Int = 0, critical: Int = 0) =
        FollowedPerson(name, "k", name, name, permission, latest, pending = pending, pendingCritical = critical)

    @Test fun `an old value says nothing about now`() {
        assertEquals(GlucoseStatus.CriticalLow, value(50, 10, GlucoseStatus.CriticalLow).statusAt(NOW))
        assertEquals(GlucoseStatus.Stale, value(110, 11).statusAt(NOW))
        assertEquals("a phone clock a little behind", 0, value(110, -2).minutesAt(NOW))
        assertTrue(person("Ana", value(50, 40, GlucoseStatus.CriticalLow)).run { isSilent(NOW) && !needsLook(NOW) })
        assertTrue(person("Ana", latest = null).isSilent(NOW))
        assertFalse("nobody expects values of who shares only the alerts", person("Ana", null, CarePermission.AlertsOnly).isSilent(NOW))
    }

    @Test fun `who needs a look comes first`() {
        val people = listOf(
            person("Ana"), person("bento", latest = null), person("Carla", value(200, 3, GlucoseStatus.High)), person("Duarte", permission = CarePermission.AlertsOnly, latest = null, pending = 1, critical = 1), person("Abel"),
        )
        assertEquals(listOf("Duarte", "Carla", "bento", "Abel", "Ana"), people.firstWhoNeeds(NOW).map { it.shortName })
    }

    @Test fun `a low is never averaged away`() {
        val t = Thresholds(70, 180, 55, 250)
        assertEquals(62, SeriesPoint(NOW, 90, 62, 200).shown(t))
        assertEquals(200, SeriesPoint(NOW, 150, 80, 200).shown(t))
        assertEquals(120, SeriesPoint(NOW, 120, 90, 140).shown(t))
    }

    // ---------- the night ----------

    /** Every quarter of an hour between two hours of the night of 26 to 27 November. */
    private fun night(from: LocalTime = LocalTime.of(23, 0), to: LocalTime = LocalTime.of(7, 0), low: Int = 100): List<SeriesPoint> {
        val today = LocalDate.of(2026, 11, 27)
        val end = today.atTime(to).atZone(LISBON).toInstant()
        return generateSequence((if (from.hour > 12) today.minusDays(1) else today).atTime(from).atZone(LISBON).toInstant().plusSeconds(450)) { it.plusSeconds(900) }.takeWhile { it.isBefore(end) }
            .mapIndexed { i, at -> SeriesPoint(at, 110, if (i == 5) low else 105, 120) }.toList()
    }

    @Test fun `the night that ended is told only when it was all measured`() {
        val t = Thresholds()
        val calm = lastNight(night(), t, NOW, LISBON)!!
        assertTrue(calm.calm)
        assertEquals(100, calm.lowest)
        assertFalse(lastNight(night(low = 61), t, NOW, LISBON)!!.calm)
        assertNull("the sensor stopped at 4", lastNight(night(to = LocalTime.of(4, 0)), t, NOW, LISBON))
        assertNull("it started at 2", lastNight(night(from = LocalTime.of(2, 0)), t, NOW, LISBON))
        assertNull("two hours are missing", lastNight(night().filterIndexed { i, _ -> i !in 10..18 }, t, NOW, LISBON))
        assertNull(lastNight(emptyList(), t, NOW, LISBON))
        val before = LocalDate.of(2026, 11, 27).atTime(6, 0).atZone(LISBON).toInstant()
        assertNull("at 6 the last whole night is the one before", lastNight(night(), t, before, LISBON))
    }

    // ---------- the forecast ----------

    private fun day(latest: LastValue?, based: Instant = NOW.minusSeconds(120), made: Instant = NOW.minusSeconds(60)) = FollowedDay(
        "Ana", CarePermission.Full, latest = latest,
        prediction = Prediction(72, 30, basedOnAt = based, createdAt = made),
    )

    @Test fun `the forecast goes away when it no longer says anything about now`() {
        assertNotNull(day(value(110, 2)).forecastAt(NOW))
        assertNull("without a value", day(null).forecastAt(NOW))
        assertNull("the value is old", day(value(110, 30)).forecastAt(NOW))
        assertNull("a finger-prick after it found a low", day(value(58, 0, GlucoseStatus.Low)).forecastAt(NOW))
        assertNotNull("the low it was made from", day(value(66, 2, GlucoseStatus.Low)).forecastAt(NOW))
    }

    // ---------- chart, codes and names ----------

    @Test fun `the chart ends in the last value, and one alone is a dot`() {
        val series = listOf(180L, 165, 150).map { SeriesPoint(NOW.minus(Duration.ofMinutes(it)), 100, 95, 105) }
        val shown = timedValues(series, value(118, 3), Thresholds())
        assertEquals(listOf(100, 100, 100, 118), shown.map { it.mgDl })
        assertEquals("two hours from the others", listOf(false, false, false, true), shown.map { it.loose })
        assertEquals("a group of minutes after the last value adds nothing", 1, timedValues(listOf(SeriesPoint(NOW, 90, 90, 90)), value(118, 3), Thresholds()).size)
    }

    @Test fun `codes are typed in any way and shown in two halves`() {
        assertEquals("K7MQ 2XRP", spacedCode("K7MQ2XRP"))
        assertEquals("CUID-4F7K", spacedCode("CUID-4F7K"))
        assertEquals("K7MQ 2XRP", typedCode("k7mq 2xrp", 20))
        assertEquals("MVALE", typedCode("mvale-7q4k", 5))
    }

    @Test fun `a relation follows the language of the app, and what was written stays`() {
        assertEquals("Filho/a", relationName("Child"))
        AppLanguage.english = true
        assertEquals("Daughter", relationName("Filha"))
        assertEquals("Madrinha", relationName("Madrinha"))
        assertEquals("", relationName(""))
    }

    @Test fun `titles are not initials`() {
        assertEquals("AR", initialsOf("Dra. Ana Ribeiro"))
        assertEquals("AR", initialsOf("Dr Ana Ribeiro"))
        assertEquals("MS", initialsOf("Enf.ª Marta Silva"))
        assertEquals("MS", initialsOf("Nurse Marta Silva"))
        assertEquals("MS", initialsOf("Manuel da Silva Sousa"))
        assertEquals("AN", initialsOf("Ana"))
    }

    // ---------- what stays on screen and on the phone ----------

    @Test fun `the last answer stays when the network fails, never when the access ended`() {
        val kept = Kept<String>()
        assertEquals(AppError.Offline, Result.failure<String>(AppError.Offline).orLast(kept).exceptionOrNull())
        assertEquals("a", Result.success("a").orLast(kept).getOrNull())
        assertEquals("a", Result.failure<String>(AppError.Offline).orLast(kept).getOrNull())
        assertEquals("a", Result.failure<String>(AppError.Server).orLast(kept).getOrNull())
        assertEquals(AppError.NoAccess, Result.failure<String>(AppError.NoAccess).orLast(kept).exceptionOrNull())
    }

    @Test fun `the phone keeps the account's contacts and the ones it still does not have`() {
        val prefs = UserPrefs(contacts = listOf(SavedContact("Velha", "", "+351911111111", id = "c0"), SavedContact("Rita", "", "910 000 000"), SavedContact("Zé", "", "912 345 678")))
        val list = listOf(EmergencyContact("Inês", "Filha", "+351912345678", "c1"))
        assertEquals("c0 was removed in another phone, and Zé's number is Inês's", listOf("Inês", "Rita"), prefs.withContacts(list).contacts.map { it.name })
    }

    // ---------- the professional's list ----------

    private fun patient(latest: LastValue? = value(110, 2), pending: Int = 0, week: Int = 0, below: Int? = 1) = PatientSummary("p", "Ana", 40, null, latest, 80, below, pending, week)

    @Test fun `why a patient comes first`() {
        assertEquals(LookFirst.LowNow, patient(value(60, 2, GlucoseStatus.Low), pending = 1, week = 3).lookFirst(NOW))
        assertEquals(LookFirst.VeryHighNow, patient(value(300, 2, GlucoseStatus.CriticalHigh)).lookFirst(NOW))
        assertEquals(LookFirst.PendingAlerts, patient(value(60, 40, GlucoseStatus.Low), pending = 1).lookFirst(NOW))
        assertEquals(LookFirst.CriticalWeek, patient(week = 1).lookFirst(NOW))
        assertEquals(LookFirst.TimeBelow, patient(below = 5).lookFirst(NOW))
        assertNull("the goal of the consensus is under 4 %", patient(below = 3).lookFirst(NOW))
        assertNull(patient(latest = null, below = null).lookFirst(NOW))
    }
}
