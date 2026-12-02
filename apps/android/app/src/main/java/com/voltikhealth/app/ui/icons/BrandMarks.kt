package com.voltikhealth.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.theme.Brand

// The two brand marks of docs/design/assets, drawn from their SVG geometry (1024 x 1024)
// so they stay sharp at any size: the Voltik badge (white "V" with a dot on the gradient
// squircle) and the Iris avatar (white open ring with a node dot on the gradient circle).
// Decorative: the text next to them names them.

private fun gradient(size: Size) = Brush.linearGradient(
    listOf(Brand.Aqua, Brand.Sky),
    start = Offset(0f, size.height),
    end = Offset(size.width, 0f),
)

/** The Voltik badge, from docs/design/assets/voltik-logo.svg. */
@Composable
fun VoltikLogo(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        val k = this.size.width / 1024f
        drawRoundRect(gradient(this.size), cornerRadius = CornerRadius(224 * k, 224 * k))
        val v = Path().apply {
            moveTo(237.4f * k, 354.4f * k)
            lineTo(474.6f * k, 703.9f * k)
            lineTo(563.5f * k, 529.2f * k)
            quadraticTo(586.9f * k, 491.7f * k, 632.1f * k, 491.7f * k)
            lineTo(786.6f * k, 491.7f * k)
        }
        drawPath(v, Color.White, style = Stroke(61 * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color.White, 48.4f * k, Offset(736.6f * k, 338.8f * k))
    }
}

/**
 * The Iris avatar, from docs/design/assets/iris-logo.svg (and the original
 * _docs/Logos/Iris/iris_avatar.png): an almost closed ring with a small opening at the
 * top right and the node dot sitting in it. [onGradient] false draws iris-ring.svg:
 * the ring alone in the brand gradient, for light backgrounds.
 */
@Composable
fun IrisMark(modifier: Modifier = Modifier, size: Dp = 36.dp, onGradient: Boolean = true) {
    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        val k = this.size.width / 1024f
        if (onGradient) {
            drawCircle(gradient(this.size))
            // M 619.0 274.9 A 260 260 0 1 0 741.6 390.2: open between -65.7° and -27.9°.
            drawArc(
                Color.White, startAngle = -27.9f, sweepAngle = 322.2f, useCenter = false,
                topLeft = Offset(252 * k, 252 * k), size = Size(520 * k, 520 * k),
                style = Stroke(46 * k, cap = StrokeCap.Round),
            )
            drawCircle(Color.White, 38 * k, Offset(691.5f * k, 322.5f * k))
        } else {
            val ring = Brush.linearGradient(listOf(Brand.Aqua, Brand.Sky), start = Offset(172 * k, 760 * k), end = Offset(852 * k, 264 * k))
            // M 652.0 202.5 A 340 340 0 1 0 812.3 353.3: radius 340, same opening.
            drawArc(
                ring, startAngle = -27.9f, sweepAngle = 322.2f, useCenter = false,
                topLeft = Offset(172 * k, 172 * k), size = Size(680 * k, 680 * k),
                style = Stroke(42 * k, cap = StrokeCap.Round),
            )
            drawCircle(ring, 42 * k, Offset(746.5f * k, 264.5f * k))
        }
    }
}
