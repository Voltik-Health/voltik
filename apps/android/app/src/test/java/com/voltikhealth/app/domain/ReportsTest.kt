package com.voltikhealth.app.domain

import com.voltikhealth.app.LISBON
import com.voltikhealth.app.NOW
import com.voltikhealth.app.readings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ReportsTest {
    private val day = LocalDate.of(2026, 11, 27)
    private val start = day.atStartOfDay(LISBON).toInstant()

    @Test fun `very low and very high are apart, and everything adds up`() {
        val list = readings(List(10) { 50 } + List(10) { 65 } + List(60) { 120 } + List(10) { 200 } + List(10) { 300 })
        val s = periodStats(list, start, NOW)!!
        // 99 intervals between 100 readings: one point less at one end.
        assertEquals(20.0, s.belowPct!!.toDouble(), 1.0); assertEquals(10.0, s.veryLowPct!!.toDouble(), 1.0)
        assertEquals(20.0, s.abovePct!!.toDouble(), 1.0); assertEquals(10.0, s.veryHighPct!!.toDouble(), 1.0)
        assertEquals(100, s.belowPct!! + s.timeInRangePct + s.abovePct!!)
        assertEquals(1, s.lowEpisodes); assertEquals(1, s.highEpisodes)
        assertNull(periodStats(emptyList(), start, NOW))
    }

    @Test fun `a report never advises doses and only gives a GMI from 14 days on`() {
        val list = readings(List(120) { 120 })
        val s = periodStats(list, start, NOW)!!
        val week = writeReport("x", day.minusDays(6), day, s, null, list, LISBON)
        val fortnight = writeReport("x", day.minusDays(13), day, s, null, list, LISBON)
        assertTrue(week.technical.none { "GMI" in it })
        assertTrue(fortnight.technical.any { "GMI" in it })
        (week.simple + week.technical).forEach { assertTrue(it, !it.contains("dose", true) && !it.contains("insulina", true)) }
        assertEquals("21 a 27 nov", week.title)
        assertTrue("less than five days has no typical day", week.typicalDay.isEmpty())
    }

    @Test fun `a long chart still shows a short low`() {
        val month = List(8_640) { 120 }.toMutableList().also { it[4_000] = 52; it[7_000] = 260 }
        val line = com.voltikhealth.app.data.repo.RemoteGlucoseRepository.downsample(month, 180)
        assertEquals(180, line.size)
        assertEquals(52, line.min())
        assertEquals(260, line.max())
    }

    @Test fun `lows too short to weigh are never 0 percent`() {
        assertEquals("<1%", shareText(0, 2))
        assertEquals("0%", shareText(0, 0))
        assertEquals("3%", shareText(3, 2))
    }

    @Test fun `the hours of a day follow the availability`() {
        val a = Availability()
        assertEquals(LocalTime.of(9, 0), a.slots(day).first())
        assertEquals(LocalTime.of(16, 30), a.slots(day).last())
        assertTrue(LocalTime.of(13, 0) !in a.slots(day))
        assertTrue(LocalTime.of(13, 0) in a.copy(lunch = false).slots(day))
        assertTrue("Saturday", a.slots(day.plusDays(1)).isEmpty())
        assertTrue(a.copy(daysOff = setOf(day)).slots(day).isEmpty())
        // An hour that would run into lunch is not offered.
        assertTrue(LocalTime.of(12, 45) !in a.copy(minutes = 45).slots(day))
    }
}
