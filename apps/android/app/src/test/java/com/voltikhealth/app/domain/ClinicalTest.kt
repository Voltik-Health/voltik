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

    private fun forecast(value: Int, low: Int, high: Int, risk: String = "none") =
        Prediction(value, 30, ciLowMgDl = low, ciHighMgDl = high, predictedRisk = risk)

    @Test fun `the forecast says "stays in range" only when everything does`() {
        assertEquals(ForecastAdvice.StaysInRange, forecastAdvice(forecast(110, 95, 125), GlucoseStatus.InRange, t))
        // In range now, a forecast in range, but an interval that reaches below the target
        assertEquals(ForecastAdvice.MayDrop, forecastAdvice(forecast(80, 62, 95), GlucoseStatus.InRange, t))
        assertEquals(ForecastAdvice.MayDrop, forecastAdvice(forecast(85, 58, 99, "imminent_hypoglycemia"), GlucoseStatus.InRange, t))
        assertEquals(ForecastAdvice.MayRise, forecastAdvice(forecast(170, 150, 195), GlucoseStatus.InRange, t))
        // Unknown risk: the numbers, no advice
        assertEquals(ForecastAdvice.None, forecastAdvice(forecast(110, 95, 125, "unknown"), GlucoseStatus.InRange, t))
    }

    @Test fun `someone already low is never told to do nothing`() {
        for (now in listOf(GlucoseStatus.Low, GlucoseStatus.CriticalLow)) {
            assertEquals(ForecastAdvice.AlreadyLow, forecastAdvice(forecast(90, 80, 100), now, t))
        }
        assertEquals(ForecastAdvice.None, forecastAdvice(forecast(170, 150, 175), GlucoseStatus.High, t))
        assertEquals(ForecastAdvice.MayDrop, forecastAdvice(forecast(120, 65, 160), GlucoseStatus.High, t))
    }

    @Test fun `a forecast is shown for 15 minutes`() {
        val p = Prediction(100, 30, basedOnAt = NOW.minusSeconds(120), createdAt = NOW.minusSeconds(60))
        assertEquals(true, p.isCurrent(NOW.plusSeconds(13 * 60)))
        assertEquals(false, p.isCurrent(NOW.plusSeconds(15 * 60)))
        assertEquals(NOW.plusSeconds(28 * 60), p.targetAt)
    }

    @Test fun `the most urgent alert comes first and an old predicted low is history`() {
        fun alert(id: String, type: String, severity: AlertSeverity, minutesAgo: Long) =
            Alert(id, type, severity, "", "", null, NOW.minusSeconds(minutesAgo * 60), pending = true)
        val predicted = alert("p", "predicted_low", AlertSeverity.Warning, 1)
        val critical = alert("c", "critical_low", AlertSeverity.Critical, 3)
        assertEquals("c", listOf(predicted, critical).mostUrgent(NOW)?.id)
        assertEquals("p", listOf(predicted, alert("i", "sensor_expiring", AlertSeverity.Info, 0)).mostUrgent(NOW)?.id)
        assertEquals(null, listOf(alert("old", "predicted_low", AlertSeverity.Warning, 45)).mostUrgent(NOW))

        // The open sheet after the pending alerts are asked again
        val pending = listOf(predicted)
        assertEquals("c", nextAlertSheet(predicted, pending + critical, setOf("p"), NOW)?.id) // a critical low replaces the warning
        assertEquals("p", nextAlertSheet(predicted, pending + alert("w", "predicted_low", AlertSeverity.Warning, 0), setOf("p"), NOW)?.id)
        assertEquals("c", nextAlertSheet(critical, listOf(critical, predicted), setOf("c"), NOW)?.id) // never the other way
        assertEquals(null, nextAlertSheet(predicted, emptyList(), setOf("p"), NOW)) // handled elsewhere
        assertEquals("p", nextAlertSheet(predicted, null, setOf("p"), NOW)?.id) // offline: stays
        val old = alert("old", "predicted_low", AlertSeverity.Warning, 31)
        assertEquals(null, nextAlertSheet(old, null, setOf("old"), NOW)) // its half hour has passed
        assertEquals("p", nextAlertSheet(null, pending, emptySet(), NOW)?.id)
        assertEquals(null, nextAlertSheet(null, pending, setOf("p"), NOW)) // shown once already
    }

    @Test fun `a dangerous finger-prick is held for an hour or until the next`() {
        val now = java.time.Instant.parse("2026-11-27T14:05:00Z"); val t = Thresholds()
        fun prick(v: Int, min: Long) = GlucoseReading(min, now.minusSeconds(min * 60), v, Trend.Unknown, ReadingSource.Fingerstick)
        val sensor = GlucoseReading(99, now, 112, Trend.Stable, ReadingSource.Sensor)
        org.junit.Assert.assertEquals(45, heldPrick(listOf(prick(45, 20), sensor), t, now)?.valueMgDl)
        org.junit.Assert.assertEquals(320, heldPrick(listOf(prick(320, 59)), t, now)?.valueMgDl)
        org.junit.Assert.assertNull(heldPrick(listOf(prick(45, 60)), t, now))
        org.junit.Assert.assertNull(heldPrick(listOf(prick(45, 20), prick(90, 2)), t, now))
        org.junit.Assert.assertNull(heldPrick(listOf(prick(200, 2)), t, now))
    }
}
