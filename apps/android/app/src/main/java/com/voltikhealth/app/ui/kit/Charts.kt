package com.voltikhealth.app.ui.kit

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.HIGHEST_MGDL
import com.voltikhealth.app.domain.LOWEST_MGDL
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.Manrope
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * The glucose gauge of the home screen, drawn like the Iris avatar: an open ring (86 %
 * of the circle, open at the top). Its colour follows the value, so it changes during
 * the day as new readings arrive, with a short fade between colours:
 * very low → dark red, low → red, in range → the brand gradient, high → amber,
 * very high → deep orange, and a grey dashed ring when the data is out of date (never
 * green for data we do not have). The status chip under it says the same in words.
 */
@Composable
fun GlucoseGauge(
    value: Int?,
    status: GlucoseStatus,
    trend: Trend,
    modifier: Modifier = Modifier,
    baseSize: Dp = 236.dp,
) {
    // A fixed drawing: with large text the whole gauge grows a little (up to 130 %) and
    // its numbers grow with it, so they never spill over the ring.
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val grow = fontScale.coerceIn(1f, 1.3f)
    val size = baseSize * grow
    val k = grow / fontScale * (baseSize.value / 236f)
    val c = VoltikTheme.colors
    val stale = status == GlucoseStatus.Stale
    val trendText = trendText(trend)
    val (from, to) = gaugeColors(status)
    val start by animateColorAsState(from, tween(600), label = "gaugeStart")
    val end by animateColorAsState(to, tween(600), label = "gaugeEnd")
    val description = if (value == null) stringResource(R.string.gauge_none)
    else stringResource(R.string.gauge_a11y, glucoseText(value), trendText ?: "")
    val limit = limitOf(value)
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val k = this.size.width / 236f
            val r = 100f * k
            val stroke = 16f * k
            val topLeft = Offset(118f * k - r, 118f * k - r)
            val arc = Size(2 * r, 2 * r)
            drawCircle(c.gaugeTrack, r, Offset(118f * k, 118f * k), style = Stroke(stroke))
            drawArc(
                Brush.linearGradient(listOf(start, end), start = Offset(0f, this.size.height), end = Offset(this.size.width, 0f)),
                startAngle = -70f, sweepAngle = 360f * 0.86f, useCenter = false, topLeft = topLeft, size = arc,
                style = Stroke(
                    stroke, cap = StrokeCap.Round,
                    pathEffect = if (stale) PathEffect.dashPathEffect(floatArrayOf(10f * k, 14f * k)) else null,
                ),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.offset(y = (-10).dp).clearAndSetSemantics { }) {
            Text(
                limit?.let { stringResource(it.word) } ?: value?.toString() ?: "—",
                style = VoltikTheme.type.glucoseHero.copy(
                    color = if (stale) c.textMuted else c.textPrimary,
                    fontSize = (72 * k).sp,
                    lineHeight = (72 * k).sp,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                        androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                    ),
                ),
            )
            Text(if (limit != null && value != null) stringResource(limit.range, value) else stringResource(R.string.unit_mgdl), Modifier.padding(top = 2.dp), style = VoltikTheme.type.bodyMd.copy(fontSize = (16 * k).sp, lineHeight = (20 * k).sp, color = c.textMuted))
            if (trendText != null) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(trendIcon(trend), null, Modifier.size(17.dp), tint = c.textSecondary)
                    Text(trendText, style = VoltikTheme.type.label.copy(color = c.textSecondary, fontSize = (15 * k).sp, lineHeight = (19 * k).sp, letterSpacing = 0.sp), maxLines = 1)
                }
            }
        }
    }
}

/** The ends of what can be stored: a value there may be a meter's LO or HI, and then the real one is beyond it. */
private enum class Limit(@StringRes val word: Int, @StringRes val range: Int) {
    Low(R.string.glucose_lo, R.string.glucose_or_less),
    High(R.string.glucose_hi, R.string.glucose_or_more),
}

private fun limitOf(mgDl: Int?): Limit? = when {
    mgDl == null -> null
    mgDl <= LOWEST_MGDL -> Limit.Low
    mgDl >= HIGHEST_MGDL -> Limit.High
    else -> null
}

/** "104 mg/dL", or "LO (20 mg/dL ou menos)" for a value at the limit. */
@Composable
fun glucoseText(mgDl: Int): String {
    val limit = limitOf(mgDl) ?: return stringResource(R.string.mgdl_value, mgDl)
    return "${stringResource(limit.word)} (${stringResource(limit.range, mgDl)})"
}

/** The two ends of the ring's gradient for a status (the same colour twice outside the range). */
@Composable
fun gaugeColors(status: GlucoseStatus): Pair<Color, Color> {
    val c = VoltikTheme.colors
    val one = when (status) {
        GlucoseStatus.InRange -> return Brand.Aqua to Brand.Sky
        GlucoseStatus.High -> c.high.dot
        GlucoseStatus.CriticalHigh -> if (c.isDark) Color(0xFFFF8A4C) else Color(0xFFC2410C)
        GlucoseStatus.Low -> c.low.dot
        GlucoseStatus.CriticalLow -> if (c.isDark) Color(0xFFFF9B94) else Color(0xFFA4251C)
        GlucoseStatus.Stale -> c.stale.dot
    }
    return one to one
}

@Composable
fun trendText(trend: Trend): String? = when (trend) {
    Trend.RisingFast -> stringResource(R.string.trend_rising_fast)
    Trend.Rising -> stringResource(R.string.trend_rising)
    Trend.RisingSlow -> stringResource(R.string.trend_rising_slow)
    Trend.Stable -> stringResource(R.string.trend_stable)
    Trend.FallingSlow -> stringResource(R.string.trend_falling_slow)
    Trend.Falling -> stringResource(R.string.trend_falling)
    Trend.FallingFast -> stringResource(R.string.trend_falling_fast)
    Trend.Unknown -> null
}

fun trendIcon(trend: Trend): ImageVector = when (trend) {
    Trend.RisingFast, Trend.Rising -> VoltikIcons.ArrowUp
    Trend.RisingSlow -> VoltikIcons.ArrowUR
    Trend.Stable, Trend.Unknown -> VoltikIcons.ArrowRight
    Trend.FallingSlow -> VoltikIcons.ArrowDR
    Trend.Falling, Trend.FallingFast -> VoltikIcons.ArrowDown
}

/**
 * The prototype's line chart: the target band (70–180) in green, the readings as a
 * navy line, the forecast as a blue dashed line, the band limits on the left and the
 * time labels below. The scale is fixed (40–250 mg/dL) so charts can be compared.
 */
@Composable
fun GlucoseLineChart(
    points: List<Int>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    prediction: List<Int>? = null,
    xLabels: List<String> = emptyList(),
    low: Int = 70,
    high: Int = 180,
    description: String,
) {
    val c = VoltikTheme.colors
    val min = 40f
    val maxPoint = (points + prediction.orEmpty()).maxOrNull() ?: 250
    val max = maxOf(250f, high + 30f, maxPoint + 15f)
    val label = TextStyle(fontSize = 12.sp, color = c.textMuted, fontFamily = VoltikTheme.type.caption.fontFamily)
    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
            val h = maxHeight
            fun yFrac(v: Int) = 1f - (v - min) / (max - min)
            listOf(high, low).forEach { v ->
                Text("$v", style = label, modifier = Modifier.offset(y = h * yFrac(v) - 8.dp).clearAndSetSemantics { })
            }
            Canvas(Modifier.padding(start = 34.dp).fillMaxSize().clearAndSetSemantics { }) {
                val w = this.size.width
                val hh = this.size.height
                fun y(v: Int) = hh * yFrac(v)
                val n = points.size + (prediction?.size ?: 0)
                fun x(i: Int) = if (n <= 1) 0f else i / (n - 1f) * w
                drawRect(c.chartTargetBand, Offset(0f, y(high)), Size(w, y(low) - y(high)))
                drawLine(c.chartTargetStroke, Offset(0f, y(low)), Offset(w, y(low)), 1.dp.toPx())
                drawLine(c.chartTargetStroke, Offset(0f, y(high)), Offset(w, y(high)), 1.dp.toPx())
                if (points.isNotEmpty()) {
                    val path = Path()
                    points.forEachIndexed { i, v -> val p = Offset(x(i), y(v.coerceIn(min.toInt(), max.toInt()))); if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                    drawPath(path, c.chartLine, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    if (!prediction.isNullOrEmpty()) {
                        val st = points.size - 1
                        val p = Path().apply {
                            moveTo(x(st), y(points[st]))
                            prediction.forEachIndexed { j, v -> lineTo(x(st + j + 1), y(v)) }
                        }
                        drawPath(p, c.chartPrediction, style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))))
                    }
                }
            }
        }
        if (xLabels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 6.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
                xLabels.forEach { Text(it, style = label.copy(fontSize = 12.5.sp)) }
            }
        }
    }
}

/** The big number style used outside the gauge (caregiver cards, patient rows). */
val BigNumber: TextStyle @Composable get() = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = VoltikTheme.colors.textPrimary)
