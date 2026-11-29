package com.voltikhealth.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant

/**
 * A glucose line over time with the target band (70–180 by default) behind it,
 * like the prototype's chart. One 2 dp line in the text ink, a green band, two
 * labelled limit lines; points more than 15 minutes apart are not joined, so a
 * gap in the data looks like a gap. [description] is what TalkBack reads (the
 * chart itself is not navigable point by point; the readings list is).
 */
@Composable
fun GlucoseChart(
    readings: List<GlucoseReading>,
    from: Instant,
    to: Instant,
    targetRange: IntRange,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    xLabels: List<String> = emptyList(),
) {
    val c = VoltikTheme.colors
    val maxValue = remember(readings) { maxOf(300, (readings.maxOfOrNull { it.valueMgDl } ?: 0) + 20) }
    val minValue = 40
    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth()) {
            // Y labels sit on the two limit lines. The column is as wide as the widest
            // label, so large text (200%) never wraps "180" onto two lines.
            Box(Modifier.height(height).padding(end = 6.dp)) {
                Text("000", style = VoltikTheme.type.caption, color = Color.Transparent, softWrap = false)
                YLabel(targetRange.last, minValue, maxValue, height)
                YLabel(targetRange.first, minValue, maxValue, height)
            }
            Canvas(Modifier.weight(1f).height(height)) {
                val w = size.width
                val h = size.height
                val span = (to.toEpochMilli() - from.toEpochMilli()).coerceAtLeast(1)
                fun x(t: Instant) = ((t.toEpochMilli() - from.toEpochMilli()).toFloat() / span) * w
                fun y(v: Int) = h - ((v.coerceIn(minValue, maxValue) - minValue).toFloat() / (maxValue - minValue)) * h

                val top = y(targetRange.last)
                val bottom = y(targetRange.first)
                drawRect(c.chartTargetBand, Offset(0f, top), Size(w, bottom - top))
                drawLine(c.chartTargetStroke, Offset(0f, top), Offset(w, top), 1.dp.toPx())
                drawLine(c.chartTargetStroke, Offset(0f, bottom), Offset(w, bottom), 1.dp.toPx())

                val path = Path()
                var previous: GlucoseReading? = null
                for (r in readings) {
                    val px = x(r.measuredAt)
                    val py = y(r.valueMgDl)
                    val joined = previous != null && r.measuredAt.epochSecond - previous.measuredAt.epochSecond <= 15 * 60
                    if (joined) path.lineTo(px, py) else path.moveTo(px, py)
                    previous = r
                }
                drawPath(path, c.chartLine, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                // A single point would be invisible as a path: mark the last reading.
                readings.lastOrNull()?.let {
                    drawCircle(c.surface, 6.dp.toPx(), Offset(x(it.measuredAt), y(it.valueMgDl)))
                    drawCircle(c.chartLine, 4.dp.toPx(), Offset(x(it.measuredAt), y(it.valueMgDl)))
                }
                if (readings.isEmpty()) {
                    drawLine(c.chartGrid, Offset(0f, h / 2), Offset(w, h / 2), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                }
            }
        }
        if (xLabels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                // Same width as the Y label column, so the X labels line up with the plot.
                Text("000", Modifier.padding(end = 6.dp), style = VoltikTheme.type.caption, color = Color.Transparent, softWrap = false)
                SpreadRow(Modifier.weight(1f)) {
                    xLabels.forEach { Text(it, style = VoltikTheme.type.caption, color = c.textMuted, softWrap = false) }
                }
            }
        }
    }
}

@Composable
private fun YLabel(value: Int, min: Int, max: Int, height: Dp) {
    val fraction = 1f - (value - min).toFloat() / (max - min)
    Text(
        value.toString(),
        Modifier.padding(top = (height * fraction - 9.dp).coerceAtLeast(0.dp)),
        style = VoltikTheme.type.caption,
        color = VoltikTheme.colors.textMuted,
        softWrap = false,
    )
}

/**
 * Places its children at equal intervals, first at the start and last at the end.
 * A label that would touch the one before it is left out (the last one always shows).
 */
@Composable
private fun SpreadRow(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val n = placeables.size
        val gap = 8.dp.roundToPx()
        val xs = placeables.mapIndexed { i, p ->
            val center = if (n == 1) 0 else constraints.maxWidth * i / (n - 1)
            (center - p.width / 2).coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0))
        }
        // Walk from the end so the most recent label always stays.
        val shown = BooleanArray(n)
        var limit = Int.MAX_VALUE
        for (i in n - 1 downTo 0) {
            if (xs[i] + placeables[i].width + gap <= limit || i == n - 1) {
                shown[i] = true
                limit = xs[i]
            }
        }
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { i, p -> if (shown[i]) p.place(xs[i], 0) }
        }
    }
}
