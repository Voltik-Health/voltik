package com.voltikhealth.app.ui.kit

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.coerceIn
import kotlin.math.abs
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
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
    val fontScale = LocalDensity.current.fontScale
    val grow = fontScale.coerceIn(1f, 1.3f)
    val size = baseSize * grow
    val c = VoltikTheme.colors
    val stale = status == GlucoseStatus.Stale
    val trendText = trendText(trend)
    val (from, to) = gaugeColors(status)
    val start by animateColorAsState(from, tween(600), label = "gaugeStart")
    val end by animateColorAsState(to, tween(600), label = "gaugeEnd")
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(850, easing = FastOutSlowInEasing)) }
    val description = if (value == null) stringResource(R.string.gauge_none)
    else stringResource(R.string.gauge_a11y, glucoseText(value), trendText ?: "").trimEnd(',', ' ')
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
                startAngle = -70f, sweepAngle = 360f * 0.86f * drawn.value, useCenter = false, topLeft = topLeft, size = arc,
                style = Stroke(
                    stroke, cap = StrokeCap.Round,
                    pathEffect = if (stale) PathEffect.dashPathEffect(floatArrayOf(10f * k, 14f * k)) else null,
                ),
            )
        }
        // The number sits in the very middle of the ring, whatever is written around it: the unit
        // above and the trend below, at the same distance. A new trend never moves the number.
        val scale = size / 236.dp
        val density = LocalDensity.current
        // From dp, because Android enlarges big letters less than small ones.
        fun letters(design: Float) = with(density) { (design.dp * scale).toSp() }
        val hero = letters(if (limit == null) 68f else 56f)
        val gap = 47.dp * scale
        val word = if ((trendText?.length ?: 0) > LONG_TREND) 14f else 15f
        val centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            Text(
                limit?.let { stringResource(it.word) } ?: value?.let { glucoseNumber(it) } ?: "—",
                style = VoltikTheme.type.glucoseHero.copy(
                    color = if (stale) c.textMuted else c.textPrimary,
                    fontSize = hero, lineHeight = hero, lineHeightStyle = centred,
                ),
                maxLines = 1,
            )
            Text(
                if (limit != null && value != null) stringResource(limit.range, glucoseValue(value)) else glucoseUnit(),
                Modifier.offset(y = -gap),
                style = VoltikTheme.type.bodyMd.copy(fontSize = letters(15f), lineHeight = letters(18f), lineHeightStyle = centred, color = c.textMuted),
                maxLines = 1,
            )
            if (trendText != null) {
                Row(Modifier.offset(y = gap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(trendIcon(trend), null, Modifier.size((word + 2f).dp * scale), tint = c.textSecondary)
                    Text(
                        trendText,
                        style = VoltikTheme.type.label.copy(color = c.textSecondary, fontSize = letters(word), lineHeight = letters(18f), lineHeightStyle = centred, letterSpacing = 0.sp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Longer trends are written a little smaller, so they stay clear of the ring. */
private const val LONG_TREND = 15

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

/** Number and unit, never apart. */
@Composable
private fun glucoseValue(mgDl: Int): String = "${glucoseNumber(mgDl)}\u00A0${glucoseUnit()}"

/** "104 mg/dL", or "LO (20 mg/dL ou menos)" for a value at the limit. */
@Composable
fun glucoseText(mgDl: Int): String {
    val limit = limitOf(mgDl) ?: return glucoseValue(mgDl)
    return "${stringResource(limit.word)} (${stringResource(limit.range, glucoseValue(mgDl))})"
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

/** The line chart of evenly spaced values; see [TimeChart]. */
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
    val n = points.size + (prediction?.size ?: 0)
    fun x(i: Int) = if (n <= 1) 0f else i / (n - 1f)
    TimeChart(
        points.mapIndexed { i, v -> ChartPoint(x(i), v) }, description, modifier, height,
        forecast = prediction.orEmpty().mapIndexed { i, v -> ChartPoint(x(points.size + i), v) },
        xLabels = xLabels, low = low, high = high,
    )
}

/** A value at [x], from 0 (left) to 1 (right). */
data class ChartPoint(val x: Float, val value: Int)

/** Something that happened at [x]: a meal, insulin, activity. */
data class ChartMark(val x: Float, val icon: ImageVector)

/** Room on the left for the limits ("180"), whatever the size of the letters. */
@Composable
private fun gutter() = 34.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)

/**
 * The glucose line: the target band in green, the readings as a navy line, the forecast
 * dashed, the limits on the left and the times below. The scale is fixed (40–250 mg/dL)
 * so charts can be compared. The line draws itself once, from left to right. Readings
 * further apart than [maxGap] are not joined: a gap in the data stays a gap. With
 * [onSelect], touching or dragging picks the nearest reading.
 */
@Composable
fun TimeChart(
    points: List<ChartPoint>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    forecast: List<ChartPoint> = emptyList(),
    marks: List<ChartMark> = emptyList(),
    xLabels: List<String> = emptyList(),
    low: Int = 70,
    high: Int = 180,
    maxGap: Float = 1f,
    /** Positions of the finger-pricks among a sensor's readings: dots of their own, off the line. */
    loose: Set<Int> = emptySet(),
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    /** Where each label goes (0..1); evenly spread without it. */
    xAt: List<Float>? = null,
) {
    val c = VoltikTheme.colors
    val min = 40f
    val maxPoint = (points + forecast).maxOfOrNull { it.value } ?: 250
    val max = maxOf(250f, high + 30f, maxPoint + 15f)
    val label = TextStyle(fontSize = 12.sp, color = c.textMuted, fontFamily = VoltikTheme.type.caption.fontFamily)
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    fun nearest(f: Float) = points.indices.minByOrNull { abs(points[it].x - f) }
    fun valueAt(f: Float): Int {
        val after = points.indexOfFirst { it.x >= f }
        if (after <= 0) return (if (after == 0) points.firstOrNull() else points.lastOrNull())?.value ?: low
        val a = points[after - 1]; val b = points[after]
        return (a.value + (b.value - a.value) * ((f - a.x) / (b.x - a.x).coerceAtLeast(0.0001f))).toInt()
    }
    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
            val h = maxHeight
            val plot = maxWidth - gutter()
            fun yFrac(v: Int) = 1f - (v.toFloat().coerceIn(min, max) - min) / (max - min)
            listOf(high, low).forEach { v ->
                Text(glucoseNumber(v), style = label, modifier = Modifier.offset(y = h * yFrac(v) - 8.dp * LocalDensity.current.fontScale).clearAndSetSemantics { })
            }
            val touch = if (onSelect == null) Modifier else Modifier
                .pointerInput(points) { detectTapGestures { p -> nearest(p.x / size.width)?.let(onSelect) } }
                .pointerInput(points) { detectHorizontalDragGestures { change, _ -> change.consume(); nearest(change.position.x / size.width)?.let(onSelect) } }
            Canvas(Modifier.padding(start = gutter()).fillMaxSize().then(touch).clearAndSetSemantics { }) {
                val w = this.size.width
                val hh = this.size.height
                fun at(p: ChartPoint) = Offset(p.x * w, hh * yFrac(p.value))
                drawRect(c.chartTargetBand, Offset(0f, hh * yFrac(high)), Size(w, hh * (yFrac(low) - yFrac(high))))
                drawLine(c.chartTargetStroke, Offset(0f, hh * yFrac(low)), Offset(w, hh * yFrac(low)), 1.dp.toPx())
                drawLine(c.chartTargetStroke, Offset(0f, hh * yFrac(high)), Offset(w, hh * yFrac(high)), 1.dp.toPx())
                clipRect(left = -8f, top = -8f, right = w * drawn.value + 7.dp.toPx(), bottom = hh + 8f) {
                    val path = Path()
                    var before: ChartPoint? = null
                    points.forEachIndexed { i, p ->
                        if (i in loose) return@forEachIndexed
                        val o = at(p)
                        if (before.let { it == null || p.x - it.x > maxGap }) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                        before = p
                    }
                    drawPath(path, c.chartLine, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    loose.mapNotNull(points::getOrNull).forEach { p ->
                        drawCircle(c.surface, 6.dp.toPx(), at(p))
                        drawCircle(if (p.value < low) c.low.dot else if (p.value > high) c.high.dot else c.chartLine, 4.5.dp.toPx(), at(p))
                    }
                    if (forecast.isNotEmpty() && points.isNotEmpty()) {
                        val f = Path().apply { at(points.last()).let { moveTo(it.x, it.y) }; forecast.forEach { p -> at(p).let { lineTo(it.x, it.y) } } }
                        drawPath(f, c.chartPrediction, style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))))
                    }
                }
                selected?.let(points::getOrNull)?.let { p ->
                    val o = at(p)
                    drawLine(c.textMuted, Offset(o.x, 0f), Offset(o.x, hh), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                    drawCircle(c.surface, 8.dp.toPx(), o)
                    drawCircle(if (p.value < low) c.low.dot else if (p.value > high) c.high.dot else c.chartLine, 6.dp.toPx(), o)
                }
            }
            // Things logged at about the same time go one above the other, never hidden.
            val sorted = marks.sortedBy { it.x }
            val level = IntArray(sorted.size)
            for (i in 1 until sorted.size) if (plot * (sorted[i].x - sorted[i - 1].x) < 24.dp) level[i] = level[i - 1] + 1
            sorted.forEachIndexed { i, m ->
                // One pile starts above the highest value under it and leaves room for its last mark.
                val first = i - level[i]
                var end = i
                while (end + 1 < sorted.size && level[end + 1] > level[end]) end++
                val half = 12.dp / plot
                val foot = (first..end).minOf { k -> listOf(-half, 0f, half).minOf { yFrac(valueAt((sorted[k].x + it).coerceIn(0f, 1f))) } }
                val y = ((h * foot - 34.dp).coerceAtLeast(26.dp * level[end]) - 26.dp * level[i]).coerceIn(0.dp, h - 24.dp)
                Box(
                    Modifier.offset(x = gutter() + (plot * m.x - 12.dp).coerceIn(0.dp, plot - 24.dp), y = y).size(24.dp)
                        .alpha(((drawn.value - m.x) * 6f).coerceIn(0f, 1f)).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(m.icon, null, Modifier.size(15.dp), tint = c.interactive) }
            }
        }
        if (xLabels.isNotEmpty() && xAt != null) {
            Layout(
                { xLabels.forEach { Text(it, style = label.copy(fontSize = 12.5.sp), maxLines = 1) } },
                Modifier.fillMaxWidth().padding(start = gutter(), top = 6.dp).clearAndSetSemantics { },
            ) { labels, constraints ->
                val placed = labels.map { it.measure(constraints.copy(minWidth = 0)) }
                layout(constraints.maxWidth, placed.maxOf { it.height }) {
                    placed.forEachIndexed { i, l -> l.place((constraints.maxWidth * xAt[i] - l.width / 2f).toInt().coerceIn(0, (constraints.maxWidth - l.width).coerceAtLeast(0)), 0) }
                }
            }
        } else if (xLabels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = gutter(), top = 6.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
                xLabels.forEach { Text(it, style = label.copy(fontSize = 12.5.sp)) }
            }
        }
    }
}

/** One moment of the typical day: the median and the bands with 50 % and 80 % of the readings. */
data class TypicalPoint(val x: Float, val p10: Int, val p25: Int, val median: Int, val p75: Int, val p90: Int)

/** The professional's "dia típico" (ambulatory glucose profile) over 24 hours. */
@Composable
fun TypicalDayChart(points: List<TypicalPoint>, description: String, modifier: Modifier = Modifier, height: Dp = 160.dp, low: Int = 70, high: Int = 180) {
    val c = VoltikTheme.colors
    val label = TextStyle(fontSize = 12.sp, color = c.textMuted, fontFamily = VoltikTheme.type.caption.fontFamily)
    // Someone who goes over 250 gets a taller scale instead of a flat top.
    val top = if (points.any { it.p90 > 250 }) 350f else 250f
    fun yFrac(v: Int) = 1f - (v.toFloat().coerceIn(40f, top) - 40f) / (top - 40f)
    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
            val h = maxHeight
            listOf(high, low).forEach { Text(glucoseNumber(it), style = label, modifier = Modifier.offset(y = h * yFrac(it) - 8.dp).clearAndSetSemantics { }) }
            Canvas(Modifier.padding(start = gutter()).fillMaxSize()) {
                fun o(x: Float, v: Int) = Offset(x * size.width, size.height * yFrac(v))
                fun band(lo: (TypicalPoint) -> Int, hi: (TypicalPoint) -> Int, alpha: Float) {
                    val p = Path()
                    points.forEachIndexed { i, t -> o(t.x, hi(t)).let { if (i == 0) p.moveTo(it.x, it.y) else p.lineTo(it.x, it.y) } }
                    points.reversed().forEach { t -> o(t.x, lo(t)).let { p.lineTo(it.x, it.y) } }
                    p.close()
                    drawPath(p, Brand.Sky.copy(alpha = alpha))
                }
                if (points.isNotEmpty()) {
                    band({ it.p10 }, { it.p90 }, 0.25f)
                    band({ it.p25 }, { it.p75 }, 0.45f)
                }
                listOf(low, high).forEach { drawLine(c.chartTargetStroke, o(0f, it), o(1f, it), 1.dp.toPx()) }
                val line = Path()
                points.forEachIndexed { i, t -> o(t.x, t.median).let { if (i == 0) line.moveTo(it.x, it.y) else line.lineTo(it.x, it.y) } }
                drawPath(line, c.chartLine, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = gutter(), top = 6.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0h", "6h", "12h", "18h", "24h").forEach { Text(it, style = label.copy(fontSize = 12.5.sp)) }
        }
    }
}

/** The big number style used outside the gauge (caregiver cards, patient rows). */
val BigNumber: TextStyle @Composable get() = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = VoltikTheme.colors.textPrimary)
