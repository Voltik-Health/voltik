package com.voltikhealth.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * docs/design/components.md §3, the centre of the home screen: value, unit, trend,
 * status chip, target range and (optionally) the 30-minute forecast.
 *
 * Safety rules: a reading older than 10 minutes, or no reading at all, is shown as
 * "Dados desatualizados" with a grey dashed ring, never green; and the whole card
 * is read by TalkBack as one sentence (accessibility.md §5.1).
 */
@Composable
fun CurrentGlucoseCard(
    valueMgDl: Int?,
    trend: Trend,
    status: GlucoseStatus,
    minutesAgo: Long?,
    targetRange: IntRange,
    modifier: Modifier = Modifier,
    predictedMgDl: Int? = null,
) {
    val c = VoltikTheme.colors
    val stale = status == GlucoseStatus.Stale
    val trendText = trendPhrase(trend)
    val chip = statusLabel(status, minutesAgo)
    val range = stringResource(R.string.target_range, targetRange.first, targetRange.last)
    val forecast = predictedMgDl?.let { stringResource(R.string.forecast_30, it) }
    val spoken = if (valueMgDl == null) {
        stringResource(R.string.a11y_glucose_none)
    } else {
        listOfNotNull(
            stringResource(R.string.a11y_glucose_value, valueMgDl) + (trendText?.takeIf { !stale }?.let { ", $it" } ?: ""),
            stringResource(R.string.a11y_status, chip),
            minutesAgo?.let { if (it < 1) stringResource(R.string.a11y_measured_now) else pluralStringResource(R.plurals.a11y_measured, it.toInt(), it.toInt()) },
            stringResource(R.string.a11y_target, targetRange.first, targetRange.last),
            forecast?.takeIf { !stale },
        ).joinToString(". ", postfix = ".")
    }

    VoltikCard(modifier.clearAndSetSemantics { contentDescription = spoken }, variant = CardVariant.Hero) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(236.dp), contentAlignment = Alignment.Center) {
                GlucoseGauge(valueMgDl, status, Modifier.size(236.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        valueMgDl?.toString() ?: "—",
                        style = VoltikTheme.type.glucoseHero,
                        color = if (stale) c.textMuted else c.textPrimary,
                    )
                    Text(stringResource(R.string.unit_mgdl), style = VoltikTheme.type.bodyMd, color = c.textMuted)
                    if (trendText != null && !stale) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            trendIcon(trend)?.let { Icon(it, null, Modifier.size(18.dp), tint = c.textSecondary) }
                            Text(trendText, style = VoltikTheme.type.caption, color = c.textSecondary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(status, minutesAgo = minutesAgo)
                PlainChip(range)
            }
            if (forecast != null && !stale) {
                Spacer(Modifier.height(14.dp))
                VoltikCard(variant = CardVariant.Muted) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(VoltikIcons.Target, null, Modifier.size(26.dp), tint = c.interactive)
                        Text(forecast, style = VoltikTheme.type.bodyStrong)
                    }
                }
            }
        }
    }
}

@Composable
fun trendPhrase(trend: Trend): String? = when (trend) {
    Trend.RisingFast -> stringResource(R.string.trend_rising_fast)
    Trend.Rising -> stringResource(R.string.trend_rising)
    Trend.Stable -> stringResource(R.string.trend_stable)
    Trend.Falling -> stringResource(R.string.trend_falling)
    Trend.FallingFast -> stringResource(R.string.trend_falling_fast)
    Trend.Unknown -> null
}

fun trendIcon(trend: Trend): ImageVector? = when (trend) {
    Trend.RisingFast, Trend.Rising -> VoltikIcons.ArrowUp
    Trend.Stable -> VoltikIcons.ArrowRight
    Trend.Falling, Trend.FallingFast -> VoltikIcons.ArrowDown
    Trend.Unknown -> null
}

/** The ring: a 300° track with an arc that grows with the value, 40 to 250 mg/dL as in the prototype. */
@Composable
private fun GlucoseGauge(valueMgDl: Int?, status: GlucoseStatus, modifier: Modifier) {
    val c = VoltikTheme.colors
    val colors = glucoseColors(status)
    Canvas(modifier) {
        val stroke = 16.dp.toPx()
        val inset = stroke / 2 + 2.dp.toPx()
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)
        val start = 120f
        val sweep = 300f
        if (status == GlucoseStatus.Stale || valueMgDl == null) {
            drawArc(
                colors.border, start, sweep, false, topLeft, arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 16f))),
            )
            return@Canvas
        }
        drawArc(c.gaugeTrack, start, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        val fraction = ((valueMgDl - 40f) / (250f - 40f)).coerceIn(0.04f, 1f)
        val brush = if (status == GlucoseStatus.InRange) Brush.linearGradient(listOf(Brand.Aqua, Brand.Sky)) else Brush.linearGradient(listOf(colors.dot, colors.dot))
        drawArc(brush, start, sweep * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}
