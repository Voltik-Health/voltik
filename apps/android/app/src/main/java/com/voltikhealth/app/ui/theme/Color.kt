package com.voltikhealth.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Colours from docs/design/tokens.json (color.light / color.dark). Every pair of
// text and background used together passes WCAG 2.1 AA (docs/design/tokens.md).

/** The brand colours: the same in light and dark mode. */
object Brand {
    val Aqua = Color(0xFF4FCFB0)
    val Sky = Color(0xFF7DB9EC)
    val AquaDeep = Color(0xFF1EA885)
    val SkyDeep = Color(0xFF2B8BE6)
    val Navy = Color(0xFF0B2545)
    val NavyDeep = Color(0xFF08243A)
    /** Text and icons on the brand gradient (the "estimate" box, the Iris badge). */
    val OnGradient = Color(0xFF08243A)
    val Gradient: Brush = Brush.linearGradient(listOf(Aqua, Sky))
}

/** Foreground, background, border and dot (chart/gauge) colours of one glucose state. */
@Immutable
data class GlucoseColors(val fg: Color, val bg: Color, val border: Color, val dot: Color)

@Immutable
data class VoltikColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundSubtle: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceMuted: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val interactive: Color,
    val actionPrimaryBg: Color,
    val actionPrimaryFg: Color,
    val actionSecondaryBg: Color,
    val actionSecondaryFg: Color,
    val actionSecondaryBorder: Color,
    val focusRing: Color,
    val inRange: GlucoseColors,
    val high: GlucoseColors,
    val low: GlucoseColors,
    val stale: GlucoseColors,
    val infoFg: Color,
    val infoBg: Color,
    val infoBorder: Color,
    val offlineBg: Color,
    val offlineFg: Color,
    val offlineMutedFg: Color,
    val chartLine: Color,
    val chartPrediction: Color,
    val chartTargetBand: Color,
    val chartTargetStroke: Color,
    val chartGrid: Color,
    /** The gauge's background ring (components.md, CurrentGlucose). */
    val gaugeTrack: Color,
    /** The small blue tag ("Planeado", "Ativo", "até dez 2026"). */
    val tagBg: Color,
    val tagFg: Color,
    /** The bottom sheet's dimmed background. */
    val scrim: Color,
    /** The switch track when on (prototype .switch). */
    val switchOn: Color,
    val switchOff: Color,
    /** Items planned for later in the diary. */
    val plannedRow: Color,
)

val LightColors = VoltikColors(
    isDark = false,
    background = Color(0xFFF2F7F8),
    backgroundSubtle = Color(0xFFE4ECEE),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFEEF4F7),
    border = Color(0xFFDCE6EA),
    borderStrong = Color(0xFF9CB8C4),
    textPrimary = Color(0xFF0B2545),
    textSecondary = Color(0xFF3C5068),
    textMuted = Color(0xFF54667A),
    interactive = Color(0xFF0E6E62),
    actionPrimaryBg = Color(0xFF0B2545),
    actionPrimaryFg = Color(0xFFFFFFFF),
    actionSecondaryBg = Color(0xFFF2F7F8),
    actionSecondaryFg = Color(0xFF0B2545),
    actionSecondaryBorder = Color(0xFFDCE6EA),
    focusRing = Color(0xFF1F6FB2),
    inRange = GlucoseColors(Color(0xFF146C50), Color(0xFFE3F5EE), Color(0xFF9CCDBB), Color(0xFF1FA37A)),
    high = GlucoseColors(Color(0xFF8A5300), Color(0xFFFFF1DA), Color(0xFFF0C882), Color(0xFFE0A020)),
    low = GlucoseColors(Color(0xFFA4251C), Color(0xFFFDE8E6), Color(0xFFF3B1AB), Color(0xFFD9534F)),
    stale = GlucoseColors(Color(0xFF3C5068), Color(0xFFE9EFF2), Color(0xFFC9D6DA), Color(0xFF647A90)),
    infoFg = Color(0xFF1B4468),
    infoBg = Color(0xFFEEF6FB),
    infoBorder = Color(0xFFC4DDF0),
    offlineBg = Color(0xFF0B2545),
    offlineFg = Color(0xFFFFFFFF),
    offlineMutedFg = Color(0xFFBFD3E6),
    chartLine = Color(0xFF0B2545),
    chartPrediction = Color(0xFF1F6FB2),
    chartTargetBand = Color(0xFFE3F5EE),
    chartTargetStroke = Color(0xFF9CCDBB),
    chartGrid = Color(0xFFE4ECEE),
    gaugeTrack = Color(0xFFEEF3F5),
    tagBg = Color(0xFFE8F1FB),
    tagFg = Color(0xFF1F5C92),
    scrim = Color(0x730B2545),
    switchOn = Color(0xFF17775A),
    switchOff = Color(0xFFC9D6DA),
    plannedRow = Color(0xFFFAFCFD),
)

val DarkColors = VoltikColors(
    isDark = true,
    background = Color(0xFF0F1B24),
    backgroundSubtle = Color(0xFF0B141C),
    surface = Color(0xFF162733),
    surfaceElevated = Color(0xFF1D3242),
    surfaceMuted = Color(0xFF13222D),
    border = Color(0xFF27394A),
    borderStrong = Color(0xFF3D566C),
    textPrimary = Color(0xFFE6EEF2),
    textSecondary = Color(0xFFB8CAD6),
    textMuted = Color(0xFF96AFC0),
    interactive = Color(0xFF4FCFB0),
    actionPrimaryBg = Color(0xFF4FCFB0),
    actionPrimaryFg = Color(0xFF08243A),
    actionSecondaryBg = Color(0xFF1D3242),
    actionSecondaryFg = Color(0xFFE6EEF2),
    actionSecondaryBorder = Color(0xFF27394A),
    focusRing = Color(0xFF7DB9EC),
    inRange = GlucoseColors(Color(0xFF6CE3BE), Color(0xFF11332B), Color(0xFF1E5C4D), Color(0xFF4FCFB0)),
    high = GlucoseColors(Color(0xFFFFC46B), Color(0xFF38260B), Color(0xFF6B4915), Color(0xFFFFB03A)),
    low = GlucoseColors(Color(0xFFFF9B94), Color(0xFF3B1617), Color(0xFF732A2C), Color(0xFFFF6B63)),
    stale = GlucoseColors(Color(0xFFC3D2DC), Color(0xFF1E303D), Color(0xFF334B5E), Color(0xFF8DA5B6)),
    infoFg = Color(0xFF9ED0F6),
    infoBg = Color(0xFF142B3E),
    infoBorder = Color(0xFF254B6B),
    offlineBg = Color(0xFF1D3242),
    offlineFg = Color(0xFFE6EEF2),
    offlineMutedFg = Color(0xFFB8CAD6),
    chartLine = Color(0xFFE6EEF2),
    chartPrediction = Color(0xFF7DB9EC),
    chartTargetBand = Color(0x244FCFB0), // rgba(79, 207, 176, 0.14)
    chartTargetStroke = Color(0xFF2A6B5C),
    chartGrid = Color(0xFF213342),
    gaugeTrack = Color(0xFF213342),
    tagBg = Color(0xFF142B3E),
    tagFg = Color(0xFF9ED0F6),
    scrim = Color(0x99000000),
    switchOn = Color(0xFF4FCFB0),
    switchOff = Color(0xFF3D566C),
    plannedRow = Color(0xFF13222D),
)
