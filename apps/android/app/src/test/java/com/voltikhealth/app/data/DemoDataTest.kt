package com.voltikhealth.app.data

import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.Period
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The example data must be the prototype's (voltik-mobile-app.netlify.app). */
class DemoDataTest {
    private val data = DemoData(FIXED_CLOCK)
    private val today = LocalDate.now(FIXED_CLOCK)

    @Test fun `random numbers and curves are the prototype's`() {
        // Values printed by the prototype's own JavaScript: rng(7) and series(36, 7, 124, 14, 112).
        val r = DemoData.rng(7)
        assertEquals(0.011704753153026104, r(), 1e-15)
        assertEquals(0.06195825757458806, r(), 1e-15)
        assertEquals(0.97690763277933, r(), 1e-15)
        assertEquals(
            listOf(121, 121, 130, 133, 132, 129, 125, 119, 117, 118, 116, 115, 123, 126, 126, 127, 125, 125, 120, 123, 117, 120, 117, 116, 117, 120, 125, 130, 123, 124, 120, 118, 116, 115, 114, 112),
            DemoData.series(36, 7, 124, 14, 112),
        )
        val day = DemoData.series(96, 11, 128, 34, 112)
        assertEquals(listOf(120, 114, 111, 109, 111, 111, 108, 112, 117, 121), day.take(10))
        assertEquals(112, day.last())
    }

    @Test fun `home shows 112 falling slowly with a forecast of a drop to 78`() {
        assertEquals(112, data.latest().valueMgDl)
        assertEquals(78, data.prediction.valueMgDl)
        assertEquals("imminent_hypoglycemia", data.prediction.predictedRisk)
        assertEquals(listOf(125, 122, 120, 117, 115, 112), data.range(NOW.minusSeconds(3600 * 3L), NOW).takeLast(6).map { it.valueMgDl })
        // The Início 24 h chart: the day curve before the last 3 hours, oldest first.
        val day = data.range(NOW.minusSeconds(3600 * 24L), NOW)
        assertTrue(day.size > 100)
        assertTrue(day.zipWithNext().all { (a, b) -> a.measuredAt.isBefore(b.measuredAt) })
        assertTrue(data.stats(Period.Day).timeInRangePct in 60..100)
        assertEquals(2, data.stats(Period.Week).lowEpisodes)
    }

    @Test fun `the curve tells the same as the alerts, whatever the hour of the day`() {
        fun value(d: DemoData, days: Long, h: Int, m: Int) = today.minusDays(days).atTime(h, m).atZone(java.time.ZoneId.of("Europe/Lisbon")).toInstant().let { at -> d.range(at, at.plusSeconds(1)).single().valueMgDl }
        listOf(NOW, NOW.plusSeconds(6 * 3600)).forEach { now ->
            val d = DemoData(java.time.Clock.fixed(now, java.time.ZoneId.of("Europe/Lisbon")))
            assertEquals(68, value(d, 1, 16, 40))
            assertTrue("back in range in 20 minutes", value(d, 1, 17, 0) >= 70)
            assertEquals(212, value(d, 3, 22, 5))
            assertTrue(value(d, 3, 23, 40) in 170..180)
            val week = d.range(today.minusDays(6).atStartOfDay(java.time.ZoneId.of("Europe/Lisbon")).toInstant(), now)
            val lows = week.map { it.valueMgDl < 70 }.zipWithNext().count { (a, b) -> !a && b }
            assertEquals("the summary says 2 lows this week", 2, lows)
        }
    }

    @Test fun `Iris says what was logged and never what to take`() {
        assertTrue(data.irisReply("Quanta insulina rapida tomei hoje?").contains("14 U"))
        listOf("Quanta insulina devo tomar?", "Tomei 4 unidades, posso tomar mais?", "Quantas unidades tomo agora?", "How much insulin should I take?", "Já tomei insulina, quantas mais unidades?").forEach {
            assertTrue(it, data.irisReply(it).startsWith("Não posso sugerir doses"))
        }
    }

    @Test fun `today's diary adds up like the prototype`() {
        val d = data.diaryDay(today)
        assertEquals(190.0, d.carbs, 0.0)
        assertEquals(121.0, d.eatenCarbs, 0.0)
        assertEquals(4, d.items.count { it.eaten })
        assertEquals(7, d.items.size)
        assertEquals(14.0, d.insulinUnits, 0.0)
        assertEquals(270, d.activeMinutes)
        assertEquals(MealSlot.Snack to "Maçã", d.nextPlanned?.let { it.first to it.second.foodName })
    }

    @Test fun `diary changes stay in memory`() = runTest {
        val repos = demoRepositories(data)
        val apple = repos.diary.foods("maç").getOrThrow().single()
        repos.diary.addFood(today, MealSlot.Other, apple, 1.5, eaten = true, idempotencyKey = "k")
        val snack = repos.diary.day(today).getOrThrow().meals.getValue(MealSlot.Snack).single()
        repos.diary.markEaten(today, snack.id)
        repos.diary.addInsulin(NOW, 4.0, InsulinKind.Long, "k2")
        val d = repos.diary.day(today).getOrThrow()
        assertEquals(22.5, d.meals.getValue(MealSlot.Other).single().carbs, 0.0)
        assertTrue(d.meals.getValue(MealSlot.Snack).single().eaten)
        assertEquals(18.0, d.insulinUnits, 0.0)
    }

    @Test fun `the predicted low is pending once`() = runTest {
        val repos = demoRepositories(data)
        val a = repos.alerts.pending().getOrThrow().single()
        repos.alerts.acknowledge(a.id).getOrThrow()
        assertTrue(repos.alerts.pending().getOrThrow().isEmpty())
    }

    @Test fun `a finger-prick of a low is the last low everywhere`() {
        val at = NOW
        val before = data.stats(Period.Week).lowEpisodes
        data.addManual(45, at)
        assertEquals(45, data.latest().valueMgDl)
        assertTrue(data.irisReply("Quando foi o último valor baixo?").contains("45 mg/dL"))
        assertTrue(data.recentAlerts().any { it.title == "Valor baixo, 45 mg/dL" })
        assertEquals(1, data.loggedLows(today.minusDays(6)))
        assertEquals("the period's own number is untouched", before, data.stats(Period.Week).lowEpisodes)
    }

    @Test fun `no warning of a low after a finger-prick that is very high`() {
        assertTrue(data.predictedLow != null)
        data.addManual(320, NOW)
        assertEquals(null, data.predictedLow)
    }

    @Test fun `every number of a patient comes from the same readings`() {
        val from = today.minusDays(14); val to = today.minusDays(1)
        data.patients.forEach { p ->
            val f = data.file(data.indexOf(p.id), from, to)
            val s = f.stats!!
            val r = data.patientRange(data.indexOf(p.id), data.start(from), data.start(today))
            assertEquals(p.name, 100, s.belowPct!! + s.timeInRangePct + s.abovePct!!)
            assertEquals(p.name, r.count { it.valueMgDl in 70..180 } * 100.0 / r.size, s.timeInRangePct.toDouble(), 1.0)
            assertEquals("${p.name}, the list says the same as the file", s.timeInRangePct, p.timeInRangePct)
            assertEquals(p.name, s.lowEpisodes, p.lows)
            assertTrue(p.name, s.veryLowPct!! <= s.belowPct!! && s.veryHighPct!! <= s.abovePct!!)
            assertEquals(p.name, 25, f.typicalDay.size)
        }
    }

    @Test fun `the list, the week and the reports agree about yesterday`() {
        val manuel = data.patients.first()
        assertTrue(data.recentAlerts().any { it.title == "Valor baixo, 68 mg/dL" })
        assertTrue(data.patientAlerts(0).any { it.title == "Valor baixo, 68 mg/dL" })
        assertTrue(data.followedAlerts(data.followed[1]).any { it.title == "Valor baixo, 68 mg/dL" })
        assertEquals(data.stats(today.minusDays(14), today.minusDays(1))!!.timeInRangePct, manuel.timeInRangePct)
        assertEquals(68, data.range(data.start(today.minusDays(1)), data.start(today)).minOf { it.valueMgDl })
    }

    @Test fun `an appointment moved or cancelled by the doctor changes for the patient too`() = runTest {
        val repos = demoRepositories(data)
        val visit = data.upcoming.first()
        val day = generateSequence(today.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek.value <= 5 && data.slots(0, it).isNotEmpty() }
        val free = repos.professional.slots(day).getOrThrow()
        repos.professional.reschedule(visit.id, day, free.first()).getOrThrow()
        assertEquals(day.atTime(free.first()).atZone(data.zone).toInstant(), repos.care.upcoming().getOrThrow().first { it.id == visit.id }.at)
        assertTrue("the hour is taken", free.first() !in repos.professional.slots(day).getOrThrow())
        assertTrue("the patient is told", repos.care.thread("p_manuel").getOrThrow().messages.last().text.startsWith("A sua consulta passou para"))
        repos.professional.cancel(visit.id, "Marque outra hora.").getOrThrow()
        assertTrue(repos.care.upcoming().getOrThrow().none { it.id == visit.id })
        assertEquals("Marque outra hora.", repos.care.thread("p_manuel").getOrThrow().messages.last().text)
    }

    @Test fun `a day off has no hours to book`() = runTest {
        val repos = demoRepositories(data)
        val day = generateSequence(today.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek.value <= 5 }
        val doctor = repos.care.professionals().getOrThrow().first()
        assertTrue(repos.care.slots(doctor, day).getOrThrow().isNotEmpty())
        repos.professional.setAvailability(data.availability.copy(daysOff = setOf(day))).getOrThrow()
        assertTrue(repos.care.slots(doctor, day).getOrThrow().isEmpty())
    }

    @Test fun `Iris never gives doses`() {
        assertTrue(data.irisReply("Quanta insulina devo dar?").startsWith("Não posso sugerir doses"))
        assertTrue(data.irisReply("Tive um valor baixo, quantas unidades tomo?").startsWith("Não posso sugerir doses"))
        // Nor how much to eat: that is in the plan agreed with the doctor.
        assertTrue(data.irisReply("O que devo lanchar hoje?").startsWith("Não lhe posso dizer quanto comer"))
        assertTrue(data.irisReply("olá").startsWith("Ainda não sei responder"))
    }

    @Test fun `what was just logged can be undone`() = runTest {
        val repos = demoRepositories(data)
        val today = LocalDate.now(FIXED_CLOCK)
        val before = repos.diary.day(today).getOrThrow()
        val food = repos.diary.foods("maç").getOrThrow().single()
        val meal = repos.diary.addFood(today, MealSlot.Snack, food, 1.0, true, "k1", FIXED_CLOCK.instant()).getOrThrow()
        val dose = repos.diary.addInsulin(FIXED_CLOCK.instant(), 6.5, InsulinKind.Rapid, "k2").getOrThrow()
        val walk = repos.diary.addActivity("Caminhar", FIXED_CLOCK.instant(), 30, Intensity.Light, "k3").getOrThrow()
        val logged = repos.diary.day(today).getOrThrow()
        assertEquals(before.eatenCarbs + food.carbsPerUnit, logged.eatenCarbs, 0.01)
        repos.diary.deleteFood(today, logged.items.single { it.id == meal }).getOrThrow()
        repos.diary.deleteInsulin(dose).getOrThrow()
        repos.diary.deleteActivity(walk).getOrThrow()
        assertEquals(before, repos.diary.day(today).getOrThrow())
    }

    @Test fun `emergency contacts and caregivers can change`() = runTest {
        val repos = demoRepositories(data)
        val (ines, pedro) = repos.circle.emergencyContacts().getOrThrow()
        val rita = repos.circle.addContact(EmergencyContact("Rita", "Vizinho/a", "+351910000000")).getOrThrow()
        repos.circle.orderContacts(listOf(ines, rita, pedro).map { it.id!! }).getOrThrow()
        assertEquals("Rita", repos.circle.emergencyContacts().getOrThrow()[1].name)
        repos.circle.revokeCaregiver("l2").getOrThrow()
        assertEquals(listOf("Inês Sousa"), repos.circle.team().getOrThrow().caregivers.map { it.name })
    }

    /** Seven months after July is February, which has no 30th. */
    @Test fun `the company plan has a last day in every month`() {
        (1..12).forEach { month ->
            val day = LocalDate.of(2026, month, 15)
            val ends = DemoData(java.time.Clock.fixed(day.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC), java.time.ZoneId.of("Europe/Lisbon"))).subscription.endsOn!!
            assertEquals("$day", java.time.YearMonth.from(day).plusMonths(7).atEndOfMonth(), ends)
        }
    }

    @Test fun `reports have plain and clinical words`() {
        val r = data.reports.first()
        assertTrue(r.title.startsWith("Semana de"))
        assertTrue(r.simple.first().contains("${r.stats.timeInRangePct}% do tempo"))
        assertTrue(r.technical.first().startsWith("TIR 70–180"))
    }

    @Test fun `the past stays the same while the example is open`() {
        var now = java.time.Instant.parse("2026-11-27T14:05:00Z")
        val moving = object : java.time.Clock() {
            override fun getZone() = java.time.ZoneId.of("Europe/Lisbon")
            override fun withZone(zone: java.time.ZoneId) = this
            override fun instant() = now
        }
        val data = DemoData(moving)
        val from = now.minusSeconds(12 * 3600); val to = now
        val first = data.range(from, to).map { it.measuredAt to it.valueMgDl }
        val patient = data.patientRange(4, from, to.minusSeconds(600)).map { it.measuredAt to it.valueMgDl }
        now = now.plusSeconds(40 * 60)
        org.junit.Assert.assertEquals(first, data.range(from, to).map { it.measuredAt to it.valueMgDl })
        org.junit.Assert.assertEquals(patient, data.patientRange(4, from, to.minusSeconds(600)).map { it.measuredAt to it.valueMgDl })
        org.junit.Assert.assertTrue(data.range(to, now).size >= 7)
    }

    @Test fun `the food search minds neither accents nor plurals, and starts at a word`() {
        org.junit.Assert.assertTrue(com.voltikhealth.app.data.repo.matches("Boiled egg", "eggs"))
        org.junit.Assert.assertTrue(com.voltikhealth.app.data.repo.matches("Maçã", "maca"))
        org.junit.Assert.assertTrue(com.voltikhealth.app.data.repo.matches("Chá sem açúcar", "cha"))
        org.junit.Assert.assertFalse(com.voltikhealth.app.data.repo.matches("Steak with chips", "tea"))
    }
}
