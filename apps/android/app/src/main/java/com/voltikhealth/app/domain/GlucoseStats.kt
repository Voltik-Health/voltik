package com.voltikhealth.app.domain

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Time-in-range figures for a period, following the international consensus on
 * CGM metrics (Battelino et al., Diabetes Care 2019):
 * - bands with fixed limits: very low < 54, low 54–69, in range 70–180, high 181–250, very high > 250 mg/dL;
 * - each reading counts for the time until the next one, at most [MAX_GAP] (a gap
 *   in the data is not counted as time in any band);
 * - a low episode is at least 15 consecutive minutes below 70 mg/dL, and ends
 *   after at least 15 minutes back at 70 or above.
 * The server computes the official report (DVT-79); this is the quick view on the phone.
 */
data class GlucoseStats(
    val readings: Int,
    val meanMgDl: Int?,
    val veryLowPct: Int,
    val lowPct: Int,
    val inRangePct: Int,
    val highPct: Int,
    val veryHighPct: Int,
    val lowEpisodes: Int,
    /** Share of the period covered by data, 0–100. Under 70 the figures are not reliable. */
    val coveragePct: Int,
    /** At least 15 consecutive minutes above 180 mg/dL, counted like the lows. */
    val highEpisodes: Int = 0,
) {
    val belowRangePct: Int get() = veryLowPct + lowPct
    val aboveRangePct: Int get() = highPct + veryHighPct
    val enoughData: Boolean get() = coveragePct >= MIN_COVERAGE_PCT

    companion object {
        /** A reading stands for at most this long; sensors read every 1–5 minutes. */
        val MAX_GAP: Duration = Duration.ofMinutes(15)
        private val EPISODE: Duration = Duration.ofMinutes(15)
        const val MIN_COVERAGE_PCT = 70

        fun compute(readings: List<GlucoseReading>, from: Instant, to: Instant): GlucoseStats {
            val sorted = readings
                .filter { !it.measuredAt.isBefore(from) && it.measuredAt.isBefore(to) }
                .sortedWith(compareBy<GlucoseReading> { it.measuredAt }.thenBy { it.id })
            if (sorted.isEmpty()) return GlucoseStats(0, null, 0, 0, 0, 0, 0, 0, 0)

            val millis = LongArray(5) // very low, low, in range, high, very high
            var covered = 0L
            var weightedSum = 0.0
            var episodes = 0
            var lowRun = 0L      // ms below 70 in the current run
            var inRangeRun = 0L  // ms back at >= 70 since the run started recovering
            var inEpisode = false
            var highs = 0
            var highRun = 0L
            var calmRun = 0L
            var inHigh = false

            for ((i, r) in sorted.withIndex()) {
                val next = sorted.getOrNull(i + 1)?.measuredAt ?: minOf(to, r.measuredAt.plus(MAX_GAP))
                val span = Duration.between(r.measuredAt, next).coerceAtMost(MAX_GAP).toMillis().coerceAtLeast(0)
                covered += span
                weightedSum += r.valueMgDl * span.toDouble()
                val band = when {
                    r.valueMgDl < Clinical.VERY_LOW -> 0
                    r.valueMgDl < Clinical.DEFAULT_TARGET_MIN -> 1
                    r.valueMgDl <= Clinical.DEFAULT_TARGET_MAX -> 2
                    r.valueMgDl <= Clinical.VERY_HIGH -> 3
                    else -> 4
                }
                millis[band] += span

                if (r.valueMgDl > Clinical.DEFAULT_TARGET_MAX) {
                    highRun += span
                    calmRun = 0
                    if (!inHigh && highRun >= EPISODE.toMillis()) { inHigh = true; highs++ }
                } else {
                    calmRun += span
                    if (calmRun >= EPISODE.toMillis()) { inHigh = false; highRun = 0 }
                }
                if (r.valueMgDl < Clinical.DEFAULT_TARGET_MIN) {
                    lowRun += span
                    inRangeRun = 0
                    if (!inEpisode && lowRun >= EPISODE.toMillis()) {
                        inEpisode = true
                        episodes++
                    }
                } else {
                    inRangeRun += span
                    if (inRangeRun >= EPISODE.toMillis()) {
                        inEpisode = false
                        lowRun = 0
                    }
                }
            }
            val total = covered.coerceAtLeast(1)
            fun pct(ms: Long) = (ms * 100.0 / total).roundToInt()
            val period = Duration.between(from, to).toMillis().coerceAtLeast(1)
            return GlucoseStats(
                readings = sorted.size,
                meanMgDl = if (covered > 0) (weightedSum / covered).roundToInt() else sorted.map { it.valueMgDl }.average().roundToInt(),
                veryLowPct = pct(millis[0]),
                lowPct = pct(millis[1]),
                inRangePct = pct(millis[2]),
                highPct = pct(millis[3]),
                veryHighPct = pct(millis[4]),
                lowEpisodes = episodes,
                coveragePct = (covered * 100.0 / period).roundToInt().coerceIn(0, 100),
                highEpisodes = highs,
            )
        }
    }
}
