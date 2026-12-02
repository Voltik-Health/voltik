package com.voltikhealth.app

import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Trend
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** A fixed moment so every test (and screenshot) is the same on any machine. */
val NOW: Instant = Instant.parse("2026-11-27T14:05:00Z")
val LISBON: ZoneId = ZoneId.of("Europe/Lisbon")
val FIXED_CLOCK: Clock = Clock.fixed(NOW, LISBON)

/** One reading every [stepMinutes], oldest first, ending at [end]. */
fun readings(values: List<Int>, end: Instant = NOW, stepMinutes: Long = 5): List<GlucoseReading> =
    values.mapIndexed { i, v ->
        GlucoseReading(i.toLong() + 1, end.minusSeconds((values.size - 1 - i) * stepMinutes * 60), v, Trend.Stable, ReadingSource.Sensor)
    }
