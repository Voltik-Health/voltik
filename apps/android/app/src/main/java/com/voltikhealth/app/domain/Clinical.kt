package com.voltikhealth.app.domain

import java.time.Duration
import java.time.Instant

/** What the API takes. "When the meter shows LO or HI, send 20 or 550" (createGlucoseReading in the contract). */
const val LOWEST_MGDL = 20
const val HIGHEST_MGDL = 550

/** Clinical constants from docs/design/tokens.json (clinicalThresholds) and the API defaults. */
object Clinical {
    const val CRITICAL_LOW = 55
    const val DEFAULT_TARGET_MIN = 70
    const val DEFAULT_TARGET_MAX = 180
    const val CRITICAL_HIGH = 250
    /** International consensus (Battelino et al., Diabetes Care 2019): level 2 lows and highs. */
    const val VERY_LOW = 54
    const val VERY_HIGH = 250
    /** A reading older than this is "out of date": never shown as fine (components.md). */
    const val STALE_MINUTES = 10L
    /** How long a dangerous finger-prick stays on the home screen, unless another one is made. */
    const val HOLD_MINUTES = 60L
    const val MIN_VALUE = 20
    const val MAX_VALUE = 550
}

/** The band of a value, from very low to very high, plus "out of date". */
enum class GlucoseStatus { InRange, High, CriticalHigh, Low, CriticalLow, Stale }

/**
 * The status shown for the most recent reading. A missing or old reading is
 * always [GlucoseStatus.Stale]: we never show green for data we don't have.
 */
fun statusOf(reading: GlucoseReading?, thresholds: Thresholds, now: Instant): GlucoseStatus {
    if (reading == null) return GlucoseStatus.Stale
    if (Duration.between(reading.measuredAt, now).toMinutes() > Clinical.STALE_MINUTES) return GlucoseStatus.Stale
    return classify(reading.valueMgDl, thresholds)
}

/** The band of one value, without looking at its age (lists, charts). */
fun classify(valueMgDl: Int, thresholds: Thresholds): GlucoseStatus = when {
    valueMgDl <= thresholds.criticalLow -> GlucoseStatus.CriticalLow
    valueMgDl < thresholds.targetMin -> GlucoseStatus.Low
    valueMgDl >= thresholds.criticalHigh -> GlucoseStatus.CriticalHigh
    valueMgDl > thresholds.targetMax -> GlucoseStatus.High
    else -> GlucoseStatus.InRange
}

/**
 * The last finger-prick, while it asks for care: low or very high, up to an hour ago, with no other after it.
 * A sensor runs minutes behind the blood, so its next reading, however good it looks, does not take this one away.
 */
fun heldPrick(readings: List<GlucoseReading>, thresholds: Thresholds, now: Instant): GlucoseReading? =
    readings.filter { it.source == ReadingSource.Fingerstick && !it.measuredAt.isAfter(now) }.maxByOrNull { it.measuredAt }
        ?.takeIf { it.valueMgDl < thresholds.targetMin || it.valueMgDl >= thresholds.criticalHigh }
        ?.takeIf { Duration.between(it.measuredAt, now).toMinutes() < Clinical.HOLD_MINUTES }

fun minutesAgo(reading: GlucoseReading, now: Instant): Long =
    Duration.between(reading.measuredAt, now).toMinutes().coerceAtLeast(0)

/** A predicted-low alert is about the next 30 minutes: after that it is history, not a warning. */
const val PREDICTED_ALERT_MINUTES = 30L

/**
 * The pending alert to show first: the most severe, then the newest. Information
 * alerts never pop up, and an old predicted low is left to the history.
 */
fun List<Alert>.mostUrgent(now: Instant): Alert? = asSequence()
    .filter { it.severity != AlertSeverity.Info }
    .filterNot { it.type == "predicted_low" && Duration.between(it.triggeredAt, now).toMinutes() >= PREDICTED_ALERT_MINUTES }
    .sortedWith(compareByDescending<Alert> { it.severity }.thenByDescending { it.triggeredAt })
    .firstOrNull()

/**
 * The alert the open sheet shows after the pending alerts are asked again
 * ([pending] is null when that failed). The open one closes once it is handled
 * elsewhere (no longer pending) or, for a predicted low, after its half hour; a
 * more severe new one replaces it, so a critical low never waits behind a forecast
 * warning. Alerts in [shown] were already shown and do not open again.
 */
fun nextAlertSheet(open: Alert?, pending: List<Alert>?, shown: Set<String>, now: Instant): Alert? {
    val current = open?.takeIf { a ->
        listOf(a).mostUrgent(now) != null && (pending == null || pending.any { it.id == a.id })
    }
    val next = pending?.filter { it.id !in shown }?.mostUrgent(now) ?: return current
    return if (current == null || next.severity > current.severity) next else current
}
