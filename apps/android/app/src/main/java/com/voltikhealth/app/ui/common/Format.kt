package com.voltikhealth.app.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// Dates, times and error texts in the app's language (Português or English).

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalLocale.current.platformLocale

@Composable
@ReadOnlyComposable
fun formatTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(currentLocale()).format(instant.atZone(zone))

/** "sábado, 29 de novembro" / "Saturday, November 29". */
@Composable
@ReadOnlyComposable
fun formatLongDate(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
    val locale = currentLocale()
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
    return DateTimeFormatter.ofPattern(pattern, locale).format(instant.atZone(zone)).replaceFirstChar { it.titlecase(locale) }
}

/** "29/11, 14:05" style, for list rows. */
@Composable
@ReadOnlyComposable
fun formatDayTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
    val locale = currentLocale()
    val pattern = DateFormat.getBestDateTimePattern(locale, "dMMM jj:mm")
    return DateTimeFormatter.ofPattern(pattern, locale).format(instant.atZone(zone))
}

/** "agora", "há 4 min", "há 2 h", "há 3 dias". */
@Composable
fun formatAgo(instant: Instant, now: Instant): String {
    val d = Duration.between(instant, now).coerceAtLeast(Duration.ZERO)
    return when {
        d.toMinutes() < 1 -> stringResource(R.string.ago_now)
        d.toHours() < 1 -> stringResource(R.string.ago_minutes, d.toMinutes().toInt())
        d.toDays() < 1 -> stringResource(R.string.ago_hours, d.toHours().toInt())
        else -> pluralStringResource(R.plurals.ago_days, d.toDays().toInt(), d.toDays().toInt())
    }
}

data class ErrorText(val title: String, val message: String)

/** A calm title and sentence for any failure; never an HTTP code (components.md §7). */
@Composable
fun errorText(error: Throwable?): ErrorText = when (error) {
    AppError.Offline -> ErrorText(stringResource(R.string.error_offline_title), stringResource(R.string.error_offline_body))
    is AppError.Rejected -> ErrorText(stringResource(R.string.error_rejected_title), stringResource(R.string.error_rejected_body))
    // The server does not have this feature yet (e.g. readings before DVT-79 is deployed).
    AppError.NotFound -> ErrorText(stringResource(R.string.error_unavailable_title), stringResource(R.string.error_unavailable_body))
    else -> ErrorText(stringResource(R.string.error_server_title), stringResource(R.string.error_server_body))
}
