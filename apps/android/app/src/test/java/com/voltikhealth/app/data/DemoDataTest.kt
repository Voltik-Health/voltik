package com.voltikhealth.app.data

import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.domain.GlucoseStats
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class DemoDataTest {
    private val data = DemoData(FIXED_CLOCK)

    @Test fun `thirty days every five minutes, the last one fresh`() {
        val all = data.all()
        assertEquals(30 * 288 + 1, all.size)
        assertTrue(Duration.between(all.last().measuredAt, NOW) < Duration.ofMinutes(5))
        assertTrue(all.zipWithNext().all { (a, b) -> a.measuredAt < b.measuredAt })
    }

    @Test fun `values look like a real person with type 1`() {
        val month = GlucoseStats.compute(data.all(), NOW.minus(Duration.ofDays(30)), NOW)
        assertTrue(month.readings > 8000)
        assertTrue("mean ${month.meanMgDl}", month.meanMgDl!! in 110..170)
        assertTrue("in range ${month.inRangePct}", month.inRangePct in 55..90)
        assertTrue("some lows", month.lowEpisodes > 0)
        assertTrue(data.all().all { it.valueMgDl in 40..400 })
    }

    @Test fun `same data on every run`() {
        assertEquals(DemoData(FIXED_CLOCK).all().map { it.valueMgDl }, data.all().map { it.valueMgDl })
    }

    @Test fun `acknowledging and adding work in memory`() = runTest {
        val repos = demoRepositories(data)
        assertEquals(1, repos.alerts.pending().getOrThrow().size)
        repos.alerts.acknowledge("demo-predicted-low").getOrThrow()
        assertEquals(0, repos.alerts.pending().getOrThrow().size)

        repos.glucose.addManual(95, NOW, "k")
        assertEquals(95, repos.glucose.latest().getOrThrow()!!.valueMgDl)
    }
}
