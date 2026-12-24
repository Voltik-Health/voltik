package com.voltikhealth.app.ui.kit

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.inText
import com.voltikhealth.app.domain.number
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** The units the person chose; the app shell provides them. */
val LocalUnits = androidx.compose.runtime.staticCompositionLocalOf { com.voltikhealth.app.domain.Units() }

/** "112" or "6,2", without the unit. */
@Composable
@ReadOnlyComposable
fun glucoseNumber(mgDl: Int): String = LocalUnits.current.glucose.number(mgDl)

/** "mg/dL" or "mmol/L". */
@Composable
@ReadOnlyComposable
fun glucoseUnit(): String = LocalUnits.current.glucose.label

/** A text written in mg/dL, in the person's unit. */
@Composable
@ReadOnlyComposable
fun inUnits(text: String): String = LocalUnits.current.glucose.inText(text)

// Dates, numbers and labels in the app's language (Portuguese by default, or English).

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalLocale.current.platformLocale

/** The English of the app is British: "29 November", also on a phone set to American English. */
fun dateLocale(locale: Locale): Locale = if (locale.language == "en") Locale.UK else locale

/** "Domingo, 29 de novembro" / "Sunday 29 November". */
@Composable
@ReadOnlyComposable
fun longDate(date: LocalDate): String {
    val locale = currentLocale()
    val pattern = DateFormat.getBestDateTimePattern(dateLocale(locale), "EEEEdMMMM")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date).replaceFirstChar { it.titlecase(locale) }
}

/** "12 dez" / "12 Dec". */
@Composable
@ReadOnlyComposable
fun shortDate(date: LocalDate): String {
    val locale = currentLocale()
    val pattern = if (locale.language == "pt") "d MMM" else DateFormat.getBestDateTimePattern(dateLocale(locale), "dMMM")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date).replace(".", "")
}

@Composable
@ReadOnlyComposable
fun timeOf(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String = DateTimeFormatter.ofPattern("HH:mm").format(instant.atZone(zone))

/** "dom", "seg" / "Sun", "Mon". */
@Composable
@ReadOnlyComposable
fun weekdayShort(date: LocalDate): String {
    val locale = currentLocale()
    val name = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).replace(".", "")
    return if (locale.language == "pt") name.take(3).lowercase(locale) else name.take(3)
}

/** "12 dez, 10:30". */
@Composable
@ReadOnlyComposable
fun dayAndTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    "${shortDate(instant.atZone(zone).toLocalDate())}, ${timeOf(instant, zone)}"

/** "Hoje, 10:12", "Ontem, 16:40" or "26 nov, 22:05" for an alert. */
@Composable
fun alertWhen(item: AlertItem, today: LocalDate): String {
    item.whenLabel?.let { return it }
    val at = item.at ?: return ""
    val d = at.atZone(ZoneId.systemDefault()).toLocalDate()
    val day = when (d) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> shortDate(d)
    }
    return "$day, ${timeOf(at)}"
}

/** "1,5" in Portuguese, "1.5" in English; whole numbers without decimals. */
@Composable
@ReadOnlyComposable
fun num(value: Double): String {
    val r = (value * 10).roundToInt() / 10.0
    return if (r % 1.0 == 0.0) r.toInt().toString() else String.format(currentLocale(), "%.1f", r)
}

/** The labels under the chart of each period (prototype PERIODS[].x). */
@Composable
fun periodLabels(period: Period, today: LocalDate): List<String> = when (period) {
    Period.Day -> listOf("00h", "06h", "12h", "18h", stringResource(R.string.now))
    Period.Week -> (-6..0).map { weekdayShort(today.plusDays(it.toLong())) }
    Period.Month -> listOf(shortDate(today.minusDays(29)), shortDate(today.minusDays(22)), shortDate(today.minusDays(15)), shortDate(today.minusDays(7)), stringResource(R.string.today_lower))
    Period.Custom -> listOf(stringResource(R.string.chart_start), "", "", "", stringResource(R.string.chart_end))
}

/** The first and last day of a period, for the API. */
fun periodDates(period: Period, today: LocalDate, custom: Pair<LocalDate, LocalDate>): Pair<LocalDate, LocalDate> = when (period) {
    Period.Day -> today to today
    Period.Week -> today.minusDays(6) to today
    Period.Month -> today.minusDays(29) to today
    Period.Custom -> custom
}

/** "agora", "há 4 min", "há 2 h", "há 3 dias". */
@Composable
fun ago(instant: Instant, now: Instant): String {
    val d = java.time.Duration.between(instant, now).coerceAtLeast(java.time.Duration.ZERO)
    return when {
        d.toMinutes() < 1 -> stringResource(R.string.ago_now)
        d.toHours() < 1 -> stringResource(R.string.ago_minutes, d.toMinutes().toInt())
        d.toDays() < 1 -> stringResource(R.string.ago_hours, d.toHours().toInt())
        else -> androidx.compose.ui.res.pluralStringResource(R.plurals.ago_days, d.toDays().toInt(), d.toDays().toInt())
    }
}
