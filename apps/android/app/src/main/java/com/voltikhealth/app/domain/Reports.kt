package com.voltikhealth.app.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Reports of the days the person (or the doctor) chose, written on the phone only from
// their own readings: every sentence is a number of that period, never an opinion.

/** The figures of a period from its sensor readings; null without any. Finger-pricks are moments, not a share of the time. */
fun periodStats(readings: List<GlucoseReading>, from: Instant, to: Instant): PeriodStats? {
    val sensor = readings.filter { it.source != ReadingSource.Fingerstick }
    val s = GlucoseStats.compute(sensor.ifEmpty { readings }, from, to)
    val mean = s.meanMgDl ?: return null
    // Rounded one by one the shares could add up to 99 or 101.
    val below = s.belowRangePct
    val above = s.aboveRangePct
    return PeriodStats((100 - below - above).coerceIn(0, 100), mean, s.lowEpisodes, s.highEpisodes, below, above, s.veryLowPct, s.veryHighPct, s.coveragePct)
}

/** Share of the readings in range by time of day. */
fun dayPartsOf(readings: List<GlucoseReading>, t: Thresholds, zone: ZoneId): DayParts {
    val parts = readings.groupBy { it.measuredAt.atZone(zone).hour / 6 }
    fun pct(i: Int) = parts[i]?.takeIf { it.isNotEmpty() }?.let { p -> p.count { it.valueMgDl in t.targetMin..t.targetMax } * 100 / p.size }
    return DayParts(pct(0), pct(1), pct(2), pct(3))
}

/** The days a typical day needs, as in the clinical reports. */
const val TYPICAL_DAYS = 5

/**
 * The ambulatory glucose profile: from midnight to midnight, hour by hour, the 10th, 25th,
 * 50th, 75th and 90th percentiles. Empty with fewer than [TYPICAL_DAYS] days or an hour without data.
 */
fun typicalDay(readings: List<GlucoseReading>, zone: ZoneId): List<List<Int>> {
    val sensor = readings.filter { it.source != ReadingSource.Fingerstick }.map { it.measuredAt.atZone(zone) to it.valueMgDl }
    if (sensor.map { it.first.toLocalDate() }.distinct().size < TYPICAL_DAYS) return emptyList()
    // Around each full hour: from half an hour before to half an hour after.
    val hours = sensor.groupBy({ (at, _) -> ((at.hour * 60 + at.minute + 30) / 60) % 24 }, { it.second })
    val out = (0..23).map { h ->
        val v = hours[h]?.sorted() ?: return emptyList()
        listOf(.10, .25, .50, .75, .90).map { v[((v.size - 1) * it).roundToInt()] }
    }
    return out + listOf(out.first())
}

/** A share of the time in words: "0%" beside "2 lows" would read as a contradiction, so it says "<1%". */
fun shareText(pct: Int, episodes: Int): String = if (pct == 0 && episodes > 0) "<1%" else "$pct%"

/** Coefficient of variation, in %; null with too few readings. */
fun variationPct(readings: List<GlucoseReading>): Int? {
    val v = readings.filter { it.source != ReadingSource.Fingerstick }.map { it.valueMgDl.toDouble() }
    if (v.size < 100) return null
    val mean = v.average()
    return (sqrt(v.sumOf { (it - mean) * (it - mean) } / v.size) / mean * 100).roundToInt()
}

/** Glucose management indicator: 3.31 + 0.02392 × mean (Bergenstal et al., 2018). It needs 14 days. */
fun gmi(meanMgDl: Int): Double = 3.31 + 0.02392 * meanMgDl

const val GMI_DAYS = 14L

private fun oneDecimal(v: Double) = "%.1f".format(Locale.ROOT, v).let { if (AppLanguage.english) it else it.replace('.', ',') }

/** How the id of a report the person made begins: it is only on this phone. */
const val OWN_REPORT = "own:"

/** "6 a 12 dez", "28 nov a 4 dez". */
fun datesTitle(from: LocalDate, to: LocalDate): String {
    fun short(d: LocalDate) = DateTimeFormatter.ofPattern("d MMM", if (AppLanguage.english) Locale.UK else Locale.forLanguageTag("pt-PT")).format(d).replace(".", "")
    val first = if (from.month == to.month && from.year == to.year) "${from.dayOfMonth}" else short(from)
    return if (from == to) short(to) else tr("$first a ${short(to)}", "$first to ${short(to)}")
}

/** When most of the lows were; null without lows or spread over the day. */
private fun lowPart(readings: List<GlucoseReading>, zone: ZoneId): Int? {
    val lows = readings.filter { it.valueMgDl < Clinical.DEFAULT_TARGET_MIN }.groupingBy { it.measuredAt.atZone(zone).hour / 6 }.eachCount()
    val (part, n) = lows.maxByOrNull { it.value } ?: return null
    return part.takeIf { n * 2 > lows.values.sum() }
}

/** Whether every low was in this quarter of the day. */
private fun allIn(part: Int, readings: List<GlucoseReading>, zone: ZoneId) =
    readings.all { it.valueMgDl >= Clinical.DEFAULT_TARGET_MIN || it.measuredAt.atZone(zone).hour / 6 == part }

/** The report of a period, in plain and in clinical words. [before] is the period of the same length before it. */
fun writeReport(id: String, from: LocalDate, to: LocalDate, stats: PeriodStats, before: PeriodStats?, readings: List<GlucoseReading>, zone: ZoneId): Report {
    val s = stats
    val lows = s.lowEpisodes
    val part = lowPart(readings, zone)
    val plainPart = part?.let { listOf(tr("de madrugada", "at night"), tr("de manhã", "in the morning"), tr("à tarde", "in the afternoon"), tr("à noite", "in the evening"))[it] }
    val clinicalPart = part?.let { listOf("00:00–06:00", "06:00–12:00", "12:00–18:00", "18:00–24:00")[it] }
    val days = ChronoUnit.DAYS.between(from, to) + 1
    val veryLow = s.veryLowPct; val veryHigh = s.veryHighPct
    val cv = variationPct(readings)
    return Report(
        id, datesTitle(from, to), s,
        simple = listOfNotNull(
            tr("Esteve **${s.timeInRangePct}% do tempo** no intervalo.", "In range **${s.timeInRangePct}% of the time**.") +
                (before?.let { tr(" Nos $days dias antes tinham sido ${it.timeInRangePct}%.", " In the $days days before it was ${it.timeInRangePct}%.").takeIf { days > 1 } ?: "" }.orEmpty()),
            when {
                lows == 0 -> tr("Não teve valores baixos.", "No lows.")
                lows == 1 -> tr("Teve 1 valor baixo", "1 low") + (plainPart?.let { ", $it" } ?: "") + "."
                lows == 2 && plainPart != null && allIn(part, readings, zone) -> tr("Teve 2 valores baixos, os dois $plainPart.", "2 lows, both $plainPart.")
                else -> tr("Teve $lows valores baixos", "$lows lows") + (plainPart?.let { tr(", a maioria $it", ", most of them $it") } ?: "") + "."
            },
            when {
                s.highEpisodes == 0 -> null
                s.highEpisodes == 1 -> tr("Teve 1 valor alto", "1 high") + (s.abovePct?.let { ": " + shareText(it, 1) + tr(" do tempo.", " of the time.") } ?: ".")
                else -> tr("Teve ${s.highEpisodes} valores altos", "${s.highEpisodes} highs") + (s.abovePct?.let { ": " + shareText(it, s.highEpisodes) + tr(" do tempo.", " of the time.") } ?: ".")
            },
            tr("A média foi ${s.meanMgDl} mg/dL.", "The average was ${s.meanMgDl} mg/dL."),
            if (lows > 0) tr("Fale destes valores baixos na consulta.", "Talk about these lows at the next appointment.") else null,
        ),
        technical = listOfNotNull(
            "TIR 70–180 mg/dL: ${s.timeInRangePct}%" + (s.belowPct?.let { b -> "; TBR <70: ${shareText(b, lows)}" + (veryLow?.let { " (<54: $it%)" } ?: "") } ?: "") +
                (s.abovePct?.let { a -> "; TAR >180: ${shareText(a, s.highEpisodes)}" + (veryHigh?.let { " (>250: $it%)" } ?: "") } ?: "") + ".",
            listOfNotNull(
                tr("Glicemia média ${s.meanMgDl} mg/dL", "Mean glucose ${s.meanMgDl} mg/dL"),
                if (days >= GMI_DAYS) tr("GMI estimado ${oneDecimal(gmi(s.meanMgDl))}%", "estimated GMI ${oneDecimal(gmi(s.meanMgDl))}%") else null,
                cv?.let { "CV $it%" },
                s.coveragePct?.let { tr("dados em $it% do tempo", "data for $it% of the time") },
            ).joinToString("; ") + ".",
            (if (lows == 1) tr("1 episódio de hipoglicemia (15 minutos ou mais)", "1 hypoglycaemia episode (15 minutes or longer)") else tr("$lows episódios de hipoglicemia (15 minutos ou mais)", "$lows hypoglycaemia episodes (15 minutes or longer)")) +
                (clinicalPart?.takeIf { lows > 0 }?.let { tr(", sobretudo entre as ${it.replace("–", " e as ")}", ", mostly ${it.replace("–", " to ")}") } ?: "") + ".",
            before?.let { tr("Período anterior: TIR ${it.timeInRangePct}%, média ${it.meanMgDl} mg/dL.", "Previous period: TIR ${it.timeInRangePct}%, mean ${it.meanMgDl} mg/dL.") },
        ),
        lowCoverage = (s.coveragePct ?: 100) < GlucoseStats.MIN_COVERAGE_PCT,
        from = from, to = to, typicalDay = typicalDay(readings, zone),
    )
}

// ---------- appointments: when a professional is available ----------

/** One day of the week; [on] false: no appointments. */
data class WorkDay(val on: Boolean, val from: LocalTime = LocalTime.of(9, 0), val to: LocalTime = LocalTime.of(17, 0))

/** [week] from Monday to Sunday; [lunch] keeps the hours from [lunchFrom] to [lunchTo] free; [daysOff] beats the week. */
data class Availability(
    val week: List<WorkDay> = List(7) { WorkDay(it < 5) },
    val minutes: Int = 30,
    val lunch: Boolean = true,
    val daysOff: Set<LocalDate> = emptySet(),
    val lunchFrom: LocalTime = LocalTime.of(13, 0),
    val lunchTo: LocalTime = LocalTime.of(14, 0),
) {
    fun day(d: DayOfWeek): WorkDay = week[d.value - 1]

    /** The hours an appointment can start on [date], before taking out the ones already booked. */
    fun slots(date: LocalDate): List<LocalTime> {
        val w = day(date.dayOfWeek)
        if (!w.on || date in daysOff) return emptyList()
        val end = w.to.toSecondOfDay() / 60
        return generateSequence(w.from.toSecondOfDay() / 60) { it + minutes }.takeWhile { it + minutes <= end }
            .filterNot { lunch && it < lunchTo.toSecondOfDay() / 60 && it + minutes > lunchFrom.toSecondOfDay() / 60 }.map { LocalTime.of(it / 60, it % 60) }.toList()
    }
}
