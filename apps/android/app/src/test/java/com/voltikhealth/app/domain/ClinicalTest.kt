package com.voltikhealth.app.domain

import com.voltikhealth.app.NOW
import org.junit.Assert.assertEquals
import org.junit.Test

class ClinicalTest {
    private val t = Thresholds()
    private fun reading(value: Int, minutesAgo: Long) =
        GlucoseReading(1, NOW.minusSeconds(minutesAgo * 60), value, Trend.Stable, ReadingSource.Sensor)

    @Test fun `classifies the bands at their limits`() {
        assertEquals(GlucoseStatus.CriticalLow, classify(55, t))
        assertEquals(GlucoseStatus.Low, classify(56, t))
        assertEquals(GlucoseStatus.Low, classify(69, t))
        assertEquals(GlucoseStatus.InRange, classify(70, t))
        assertEquals(GlucoseStatus.InRange, classify(180, t))
        assertEquals(GlucoseStatus.High, classify(181, t))
        assertEquals(GlucoseStatus.High, classify(249, t))
        assertEquals(GlucoseStatus.CriticalHigh, classify(250, t))
    }

    @Test fun `uses the patient's own thresholds`() {
        val custom = Thresholds(targetMin = 80, targetMax = 160, criticalLow = 60, criticalHigh = 280)
        assertEquals(GlucoseStatus.Low, classify(75, custom))
        assertEquals(GlucoseStatus.High, classify(170, custom))
        assertEquals(GlucoseStatus.CriticalLow, classify(60, custom))
        assertEquals(GlucoseStatus.High, classify(279, custom))
        assertEquals(GlucoseStatus.CriticalHigh, classify(280, custom))
    }

    @Test fun `no reading or an old one is stale, never green`() {
        assertEquals(GlucoseStatus.Stale, statusOf(null, t, NOW))
        assertEquals(GlucoseStatus.InRange, statusOf(reading(110, 10), t, NOW))
        assertEquals(GlucoseStatus.Stale, statusOf(reading(110, 11), t, NOW))
        assertEquals(GlucoseStatus.Stale, statusOf(reading(50, 30), t, NOW))
    }

    @Test fun `minutes ago never goes negative for a clock slightly ahead`() {
        assertEquals(0, minutesAgo(reading(100, -2), NOW))
    }
}
