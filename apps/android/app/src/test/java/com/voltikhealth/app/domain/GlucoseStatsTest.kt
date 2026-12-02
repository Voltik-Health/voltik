package com.voltikhealth.app.domain

import com.voltikhealth.app.NOW
import com.voltikhealth.app.readings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class GlucoseStatsTest {
    private val from = NOW.minus(Duration.ofHours(1))

    @Test fun `empty period`() {
        val s = GlucoseStats.compute(emptyList(), from, NOW)
        assertEquals(0, s.readings)
        assertNull(s.meanMgDl)
        assertEquals(0, s.coveragePct)
        assertFalse(s.enoughData)
    }

    @Test fun `an hour fully in range`() {
        // 12 readings 5 min apart starting at `from`: covers the whole hour.
        val r = readings(List(12) { 120 }, end = NOW.minusSeconds(300))
        val s = GlucoseStats.compute(r, from, NOW)
        assertEquals(100, s.inRangePct)
        assertEquals(120, s.meanMgDl)
        assertEquals(100, s.coveragePct)
        assertEquals(0, s.lowEpisodes)
        assertTrue(s.enoughData)
    }

    @Test fun `time is weighted by duration, not by number of readings`() {
        // 6 readings in range in the first half hour, then one low reading that lasts 15 min (MAX_GAP).
        val first = readings(List(6) { 100 }, end = from.plusSeconds(25 * 60))
        val low = readings(listOf(60), end = from.plusSeconds(30 * 60)).map { it.copy(id = 99) }
        val s = GlucoseStats.compute(first + low, from, NOW)
        // 30 min in range, 15 min low → 67% / 33% of the covered time.
        assertEquals(67, s.inRangePct)
        assertEquals(33, s.lowPct)
        assertEquals(75, s.coveragePct)
    }

    @Test fun `a low episode needs 15 minutes below 70`() {
        val shortDip = readings(listOf(100, 100, 65, 100, 100, 100, 100, 100, 100, 100, 100, 100), end = NOW.minusSeconds(300))
        assertEquals(0, GlucoseStats.compute(shortDip, from, NOW).lowEpisodes)

        val episode = readings(listOf(100, 65, 62, 60, 64, 100, 100, 100, 100, 100, 100, 100), end = NOW.minusSeconds(300))
        assertEquals(1, GlucoseStats.compute(episode, from, NOW).lowEpisodes)
    }

    @Test fun `two lows with less than 15 minutes in between are one episode`() {
        val values = listOf(65, 64, 63, 62, 100, 100, 64, 63, 62, 61, 100, 100)
        assertEquals(1, GlucoseStats.compute(readings(values, end = NOW.minusSeconds(300)), from, NOW).lowEpisodes)
    }

    @Test fun `very low and very high use the consensus limits`() {
        val values = listOf(50, 50, 50, 260, 260, 260)
        val s = GlucoseStats.compute(readings(values, end = NOW.minusSeconds(300)), NOW.minus(Duration.ofMinutes(30)), NOW)
        assertEquals(50, s.veryLowPct)
        assertEquals(50, s.veryHighPct)
        assertEquals(50, s.belowRangePct)
        assertEquals(50, s.aboveRangePct)
    }

    @Test fun `readings outside the period are ignored`() {
        val outside = readings(listOf(300, 300), end = from.minusSeconds(60))
        val inside = readings(List(12) { 120 }, end = NOW.minusSeconds(300)).map { it.copy(id = it.id + 100) }
        assertEquals(100, GlucoseStats.compute(outside + inside, from, NOW).inRangePct)
    }
}
