package com.voltikhealth.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseStats
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * The international consensus "time in ranges" bar (below / in / above range),
 * with a legend that carries the numbers, so the bar never relies on colour alone.
 */
@Composable
fun TimeInRangeBar(stats: GlucoseStats, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    val below = stats.belowRangePct
    val inRange = stats.inRangePct
    val above = stats.aboveRangePct
    val segments = listOf(below to c.low.dot, inRange to c.inRange.dot, above to c.high.dot)
    val labelBelow = stringResource(R.string.tir_below, below)
    val labelIn = stringResource(R.string.tir_in, inRange)
    val labelAbove = stringResource(R.string.tir_above, above)
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$labelIn. $labelBelow. $labelAbove." },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val gap = 2.dp.toPx()
            val radius = CornerRadius(4.dp.toPx())
            val total = segments.sumOf { it.first }.coerceAtLeast(1).toFloat()
            val visible = segments.filter { it.first > 0 }
            val usable = size.width - gap * (visible.size - 1).coerceAtLeast(0)
            var x = 0f
            visible.forEach { (pct, color) ->
                val w = pct / total * usable
                drawRoundRect(color, Offset(x, 0f), Size(w, size.height), radius)
                x += w + gap
            }
            if (visible.isEmpty()) drawRoundRect(c.gaugeTrack, Offset.Zero, size, radius)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Legend(labelBelow, c.low.dot)
            Legend(labelIn, c.inRange.dot)
            Legend(labelAbove, c.high.dot)
        }
    }
}

@Composable
private fun Legend(text: String, dot: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(dot, CircleShape))
        Text(text, style = VoltikTheme.type.caption, color = VoltikTheme.colors.textSecondary)
    }
}
