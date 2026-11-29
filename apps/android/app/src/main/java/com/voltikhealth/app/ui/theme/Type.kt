package com.voltikhealth.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R

// Typography from docs/design/tokens.json (typography.scale). Manrope for headings,
// numbers and buttons; Atkinson Hyperlegible for everything people read, chosen for
// older adults and low vision. Both are bundled (SIL Open Font License, see
// res/font/OFL.txt), so the app looks the same offline and on first launch.

val Manrope = FontFamily(
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

val Atkinson = FontFamily(
    Font(R.font.atkinson_regular, FontWeight.Normal),
    Font(R.font.atkinson_bold, FontWeight.Bold),
)

/** Same-width digits, so a value that changes does not make the layout jump. */
private const val TABULAR = "tnum"

@Immutable
data class VoltikTypography(
    val glucoseHero: TextStyle,
    val displayHero: TextStyle,
    val h1: TextStyle,
    val h2: TextStyle,
    val h3: TextStyle,
    val kpiValue: TextStyle,
    val buttonLg: TextStyle,
    val buttonMd: TextStyle,
    val bodyLg: TextStyle,
    val bodyMd: TextStyle,
    val bodyStrong: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
)

private fun display(size: Int, lineHeight: Double, weight: FontWeight, letterSpacingEm: Double, tabular: Boolean = false) =
    TextStyle(
        fontFamily = Manrope,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * lineHeight).sp,
        letterSpacing = letterSpacingEm.em,
        fontFeatureSettings = if (tabular) TABULAR else null,
    )

private fun body(size: Int, lineHeight: Double, weight: FontWeight) =
    TextStyle(fontFamily = Atkinson, fontWeight = weight, fontSize = size.sp, lineHeight = (size * lineHeight).sp)

val Typography = VoltikTypography(
    glucoseHero = display(72, 1.0, FontWeight.ExtraBold, -0.03, tabular = true),
    displayHero = display(40, 1.15, FontWeight.ExtraBold, -0.02),
    h1 = display(28, 1.22, FontWeight.ExtraBold, -0.015),
    h2 = display(22, 1.28, FontWeight.ExtraBold, -0.01),
    h3 = display(19, 1.32, FontWeight.ExtraBold, -0.005),
    kpiValue = display(26, 1.15, FontWeight.ExtraBold, -0.01, tabular = true),
    buttonLg = display(18, 1.2, FontWeight.Bold, 0.0),
    buttonMd = display(16, 1.2, FontWeight.Bold, 0.0),
    bodyLg = body(18, 1.5, FontWeight.Normal),
    bodyMd = body(16, 1.5, FontWeight.Normal),
    bodyStrong = body(17, 1.4, FontWeight.Bold),
    label = body(15, 1.35, FontWeight.Bold),
    caption = body(14, 1.35, FontWeight.Normal),
)
