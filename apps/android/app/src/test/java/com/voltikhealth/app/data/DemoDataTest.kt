package com.voltikhealth.app.data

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
        assertEquals(84, data.stats(Period.Day).timeInRangePct)
        assertEquals(79, data.stats(Period.Week).timeInRangePct)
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

    @Test fun `Iris never gives doses`() {
        assertTrue(data.irisReply("Quanta insulina devo dar?").startsWith("Não posso sugerir doses"))
        assertTrue(data.irisReply("O que devo lanchar hoje?").contains("15 a 20 g"))
        assertTrue(data.irisReply("olá").startsWith("Posso ajudar"))
    }

    @Test fun `emergency contacts and caregivers can change`() = runTest {
        val repos = demoRepositories(data)
        repos.circle.addEmergencyContact(EmergencyContact("Rita", "Vizinho/a", "+351 910 000 000"))
        repos.circle.moveEmergencyContactUp(2)
        assertEquals("Rita", repos.circle.emergencyContacts().getOrThrow()[1].name)
        repos.circle.revokeCaregiver(1)
        assertEquals(listOf("Inês Sousa"), repos.circle.caregivers().getOrThrow().map { it.name })
    }

    @Test fun `reports have plain and clinical words`() {
        val r = data.reports.first()
        assertTrue(r.title.startsWith("Semana de"))
        assertTrue(r.simple.first().contains("79% do tempo"))
        assertTrue(r.technical.first().startsWith("TIR 70–180"))
    }
}
