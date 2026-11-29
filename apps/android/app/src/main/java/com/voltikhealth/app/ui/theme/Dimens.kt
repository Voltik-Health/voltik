package com.voltikhealth.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// Spacing, corner radii and touch targets from docs/design/tokens.json.

object Spacing {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
    val s10 = 40.dp
    val s12 = 48.dp

    /** Side margin of every screen. */
    val screen = 20.dp
}

object Radius {
    val xs = RoundedCornerShape(8.dp)
    val sm = RoundedCornerShape(12.dp)
    val md = RoundedCornerShape(16.dp)
    val lg = RoundedCornerShape(22.dp)
    val hero = RoundedCornerShape(28.dp)
    val pill = RoundedCornerShape(percent = 50)
}

object Touch {
    /** WCAG 2.5.5 / Android: nothing tappable is smaller than this. */
    val minimum = 48.dp
    val primaryButton = 56.dp
    val listRow = 64.dp
    val input = 56.dp
}
