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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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

@Composable
fun VoltikLogo(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        val k = this.size.width / 1024f
        drawRoundRect(gradient(this.size), cornerRadius = CornerRadius(230 * k, 230 * k))
        // translate(512 512) scale(0.78) translate(-512 -522)
        translate(512 * k, 512 * k) {
            scale(0.78f, 0.78f, pivot = Offset.Zero) {
                translate(-512 * k, -522 * k) {
                    val v = Path().apply {
                        moveTo(160 * k, 320 * k)
                        lineTo(464 * k, 768 * k)
                        lineTo(578 * k, 544 * k)
                        quadraticTo(608 * k, 496 * k, 666 * k, 496 * k)
                        lineTo(864 * k, 496 * k)
                    }
                    drawPath(v, Color.White, style = Stroke(78 * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawCircle(Color.White, 62 * k, Offset(800 * k, 300 * k))
                }
            }
        }
    }
}

/** The Iris avatar. [onGradient] false draws the ring alone in brand colours (no badge). */
@Composable
fun IrisMark(modifier: Modifier = Modifier, size: Dp = 36.dp, onGradient: Boolean = true) {
    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        val k = this.size.width / 1024f
        if (onGradient) {
            drawCircle(gradient(this.size))
            // M 741.1 390.2 A 260 260 0 1 0 741.6 634.1: radius 260, open on the right (±28°).
            drawArc(
                Color.White, startAngle = 28f, sweepAngle = 304f, useCenter = false,
                topLeft = Offset(252 * k, 252 * k), size = Size(520 * k, 520 * k),
                style = Stroke(64 * k, cap = StrokeCap.Round),
            )
            drawCircle(Color.White, 42 * k, Offset(700 * k, 330 * k))
        } else {
            drawArc(
                Brush.horizontalGradient(listOf(Color(0xFF5FD0B0), Color(0xFF7FB8E8))),
                startAngle = 25f, sweepAngle = 310f, useCenter = false,
                topLeft = Offset(172 * k, 172 * k), size = Size(680 * k, 680 * k),
                style = Stroke(56 * k, cap = StrokeCap.Round),
            )
            drawCircle(Color(0xFF7FB8E8), 44 * k, Offset(748 * k, 268 * k))
        }
    }
}
