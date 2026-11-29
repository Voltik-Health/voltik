package com.voltikhealth.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.GlucoseColors
import com.voltikhealth.app.ui.theme.Radius
import com.voltikhealth.app.ui.theme.VoltikTheme

/** The colours of a glucose state. */
@Composable
fun glucoseColors(status: GlucoseStatus): GlucoseColors {
    val c = VoltikTheme.colors
    return when (status) {
        GlucoseStatus.InRange -> c.inRange
        GlucoseStatus.High -> c.high
        GlucoseStatus.Low, GlucoseStatus.CriticalLow -> c.low
        GlucoseStatus.Stale -> c.stale
    }
}

/** The label of a glucose state, e.g. "Tudo bem" or "Risco · Valor baixo". */
@Composable
fun statusLabel(status: GlucoseStatus, minutesAgo: Long?): String = when (status) {
    GlucoseStatus.InRange -> stringResource(R.string.status_in_range)
    GlucoseStatus.High -> stringResource(R.string.status_high)
    GlucoseStatus.Low -> stringResource(R.string.status_low)
    GlucoseStatus.CriticalLow -> stringResource(R.string.status_critical_low)
    GlucoseStatus.Stale -> if (minutesAgo == null) stringResource(R.string.status_no_data)
    else pluralStringResource(R.plurals.status_stale, minutesAgo.toInt().coerceAtMost(9999), minutesAgo.toInt())
}

/**
 * Triple-coded status: colour, icon and words, so it reads without colour vision
 * (WCAG 1.4.1). [compact] is the small version used in list rows.
 */
@Composable
fun StatusChip(status: GlucoseStatus, modifier: Modifier = Modifier, minutesAgo: Long? = null, compact: Boolean = false) {
    val colors = glucoseColors(status)
    val icon = when (status) {
        GlucoseStatus.InRange -> VoltikIcons.Check
        GlucoseStatus.Stale -> VoltikIcons.Wifioff
        else -> VoltikIcons.Warn
    }
    val label = if (compact) shortStatusLabel(status) else statusLabel(status, minutesAgo)
    Surface(modifier = modifier, shape = Radius.pill, color = colors.bg, contentColor = colors.fg, border = BorderStroke(1.dp, colors.border)) {
        Row(
            Modifier.padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 5.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (compact) 16.dp else 18.dp))
            Text(label, style = if (compact) VoltikTheme.type.caption.copy(fontWeight = VoltikTheme.type.label.fontWeight) else VoltikTheme.type.label)
        }
    }
}

@Composable
fun shortStatusLabel(status: GlucoseStatus): String = when (status) {
    GlucoseStatus.InRange -> stringResource(R.string.band_in_range)
    GlucoseStatus.High -> stringResource(R.string.band_high)
    GlucoseStatus.Low -> stringResource(R.string.band_low)
    GlucoseStatus.CriticalLow -> stringResource(R.string.band_very_low)
    GlucoseStatus.Stale -> stringResource(R.string.status_no_data)
}

/** A neutral pill, e.g. "Intervalo 70–180 mg/dL". */
@Composable
fun PlainChip(text: String, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Surface(modifier = modifier, shape = Radius.pill, color = c.surfaceMuted, contentColor = c.textSecondary, border = BorderStroke(1.dp, c.border)) {
        Text(text, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = VoltikTheme.type.label)
    }
}
