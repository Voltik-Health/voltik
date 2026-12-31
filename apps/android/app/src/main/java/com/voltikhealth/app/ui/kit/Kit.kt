package com.voltikhealth.app.ui.kit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.Manrope
import com.voltikhealth.app.ui.theme.VoltikTheme

// The building blocks of the Android prototype (voltik-mobile-app.netlify.app), one per
// CSS class there: .card, .list/.li, .chip, .tag, .seg, .btn, .note, .kpis, .stepper,
// .estimate, .avatar, .days, .search, .field, .switch. Sizes are the prototype's px as dp.

val ScreenPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp)

// ---------- text ----------

/** Lines may break after a slash: "mg/" at the end of one and "dL" on the next is hard to read. */
private fun unbroken(text: String) = text.replace("mg/dL", "mg\u2060/\u2060dL").replace("mmol/L", "mmol\u2060/\u2060L")

/** Screen readers get the text as it was written. */
private fun Modifier.saying(text: String) = if ("mg/dL" in text || "mmol/L" in text) semantics { this.text = AnnotatedString(text) } else this

/** Display text (Manrope ExtraBold), e.g. card titles and big numbers. */
@Composable
fun Display(text: String, size: Int, modifier: Modifier = Modifier, color: Color = VoltikTheme.colors.textPrimary, weight: FontWeight = FontWeight.ExtraBold, align: TextAlign? = null) {
    Text(
        unbroken(text), modifier.saying(text),
        style = TextStyle(fontFamily = Manrope, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.2).sp, letterSpacing = (-0.01).sp * size, color = color, fontFeatureSettings = "tnum"),
        textAlign = align,
    )
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier, size: Int = 17, color: Color = VoltikTheme.colors.textPrimary, bold: Boolean = false, align: TextAlign? = null, lineHeight: Double = 1.42) {
    Text(
        unbroken(text), modifier.saying(text),
        style = VoltikTheme.type.bodyMd.copy(fontSize = size.sp, lineHeight = (size * lineHeight).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, color = color),
        textAlign = align,
    )
}

@Composable
fun Body(text: AnnotatedString, modifier: Modifier = Modifier, size: Int = 17, color: Color = VoltikTheme.colors.textPrimary, lineHeight: Double = 1.45, align: TextAlign? = null) {
    Text(text, modifier, style = VoltikTheme.type.bodyMd.copy(fontSize = size.sp, lineHeight = (size * lineHeight).sp, color = color), textAlign = align)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: Int = 15) =
    Body(text, modifier, size = size, color = VoltikTheme.colors.textMuted, lineHeight = 1.35)

/** "**bold**" in the example and API texts becomes bold. */
fun richText(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { i, p -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p) }
}

/** The prototype's .sect: a section title between cards. */
@Composable
fun Sect(text: String, modifier: Modifier = Modifier, top: Dp = 22.dp) {
    Display(text, 19, modifier.padding(top = top, bottom = 10.dp).semantics { heading() })
}

// ---------- surfaces ----------

/** .card: white, 1 px border, 22 dp corners. */
@Composable
fun VCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    radius: Dp = 22.dp,
    color: Color = VoltikTheme.colors.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = VoltikTheme.colors
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .border(1.dp, c.border, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** A card with its title on the left and an optional action on the right. */
@Composable
fun CardHeader(title: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Display(title, 19, Modifier.weight(1f).semantics { heading() })
        action?.invoke()
    }
}

class VListScope {
    internal val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) { rows += content }
}

/** .list: rows inside one rounded white box, separated by hairlines. */
@Composable
fun VList(modifier: Modifier = Modifier, empty: (@Composable () -> Unit)? = null, build: VListScope.() -> Unit) {
    val c = VoltikTheme.colors
    val scope = VListScope().apply(build)
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape)) {
        if (scope.rows.isEmpty()) empty?.invoke()
        scope.rows.forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(thickness = 1.dp, color = c.border)
            r()
        }
    }
}

/** .empty inside a list. */
@Composable
fun ListEmpty(text: String) {
    Body(text, Modifier.fillMaxWidth().padding(22.dp), size = 16, color = VoltikTheme.colors.textMuted, align = TextAlign.Center)
}

/**
 * .li: a 64 dp row with an optional leading badge, title and subtitle, a value on the
 * right and trailing controls. With [below] the controls wrap onto a second line, as in
 * the prototype's `opts.below`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Li(
    title: String,
    subtitle: String? = null,
    lead: (@Composable () -> Unit)? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
    below: Boolean = false,
    titleStyle: TextStyle? = null,
    background: Color = Color.Transparent,
    trail: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = VoltikTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(background)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            lead?.invoke()
            val words = @Composable {
                Text(title, style = titleStyle ?: VoltikTheme.type.bodyStrong.copy(color = c.textPrimary))
                if (subtitle != null) Body(subtitle, size = 15, color = c.textMuted, lineHeight = 1.35)
            }
            if (value == null) Column(Modifier.weight(1f)) { words() }
            else Beside({ Display(value, 18, align = TextAlign.End) }, Modifier.weight(1f), gap = 14.dp) { words() }
            if (!below && trail != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = trail)
            if (chevron) Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
        }
        if (below && trail != null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = trail)
        }
    }
}

/** A 44 dp rounded badge with an icon (diary sections, profile list). */
@Composable
fun IconBadge(icon: ImageVector, size: Dp = 44.dp, radius: Dp = 14.dp, iconSize: Dp = 24.dp, tint: Color = VoltikTheme.colors.interactive) {
    Box(Modifier.size(size).clip(RoundedCornerShape(radius)).background(VoltikTheme.colors.background), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(iconSize), tint = tint)
    }
}

/** A plain leading icon, as in the profile list. */
@Composable
fun LeadIcon(icon: ImageVector) = Icon(icon, null, Modifier.size(24.dp), tint = VoltikTheme.colors.textPrimary)

// ---------- chips and tags ----------

enum class ChipKind { Ok, Warn, Risk, Plain }

@Composable
fun Chip(text: String?, kind: ChipKind, modifier: Modifier = Modifier, icon: ImageVector? = null, compact: Boolean = false) {
    val c = VoltikTheme.colors
    val (bg, fg) = when (kind) {
        ChipKind.Ok -> c.inRange.bg to c.inRange.fg
        ChipKind.Warn -> c.high.bg to c.high.fg
        ChipKind.Risk -> c.low.bg to c.low.fg
        ChipKind.Plain -> c.background to c.textSecondary
    }
    Row(
        modifier
            .clip(CircleShape)
            .background(bg)
            .then(if (kind == ChipKind.Plain) Modifier.border(1.dp, c.border, CircleShape) else Modifier)
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = fg)
        if (text != null) Text(text, style = VoltikTheme.type.label.copy(color = fg), maxLines = if (compact) 2 else 3)
    }
}

/** What tells a status apart without its colour. */
fun statusIcon(status: GlucoseStatus): ImageVector = when (status) {
    GlucoseStatus.InRange -> VoltikIcons.Check
    GlucoseStatus.High -> VoltikIcons.ArrowUp
    GlucoseStatus.Low -> VoltikIcons.ArrowDown
    GlucoseStatus.CriticalHigh, GlucoseStatus.CriticalLow -> VoltikIcons.Warn
    GlucoseStatus.Stale -> VoltikIcons.Wifioff
}

/** The status of a glucose value, always with colour, icon and words (accessibility.md). */
@Composable
fun StatusChip(status: GlucoseStatus, modifier: Modifier = Modifier, minutesAgo: Long? = null) {
    val (text, kind) = when (status) {
        GlucoseStatus.InRange -> stringResource(R.string.status_ok) to ChipKind.Ok
        GlucoseStatus.High -> stringResource(R.string.status_high) to ChipKind.Warn
        GlucoseStatus.CriticalHigh -> stringResource(R.string.status_very_high) to ChipKind.Risk
        GlucoseStatus.Low -> stringResource(R.string.status_low) to ChipKind.Risk
        GlucoseStatus.CriticalLow -> stringResource(R.string.status_very_low) to ChipKind.Risk
        GlucoseStatus.Stale -> (if (minutesAgo != null) stringResource(R.string.status_stale_ago, minutesAgo.toInt()) else stringResource(R.string.status_stale)) to ChipKind.Plain
    }
    Chip(text, kind, modifier, icon = statusIcon(status))
}

/** .tag: "Planeado", "Ativo". */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Text(
        text,
        modifier.clip(CircleShape).background(c.tagBg).padding(horizontal = 9.dp, vertical = 3.dp),
        style = VoltikTheme.type.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.tagFg),
    )
}

// ---------- segmented control ----------

/**
 * .seg: options share the width like CSS `flex: 1 1 auto` (wider labels get more room);
 * when they do not fit, the bar scrolls sideways instead of cutting a label.
 */
@Composable
fun Seg(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    val shape = RoundedCornerShape(14.dp)
    BoxWithConstraints(modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(4.dp)) {
        val width = maxWidth
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Layout(
                content = {
                    options.forEachIndexed { i, label ->
                        val on = i == selected
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) c.actionPrimaryBg else Color.Transparent)
                                .selectable(on, role = Role.Tab) { onSelect(i) }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = VoltikTheme.type.label.copy(color = if (on) c.actionPrimaryFg else c.textSecondary), maxLines = 1)
                        }
                    }
                },
                modifier = Modifier.widthIn(min = width),
            ) { measurables, constraints ->
                val gap = 4.dp.roundToPx()
                val natural = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
                val total = natural.sum() + gap * (natural.size - 1)
                val extra = ((constraints.minWidth - total).coerceAtLeast(0)) / natural.size.coerceAtLeast(1)
                val placeables = measurables.mapIndexed { i, m ->
                    val w = natural[i] + extra
                    m.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w, minHeight = 48.dp.roundToPx()))
                }
                val h = placeables.maxOf { it.height }
                val w = placeables.sumOf { it.width } + gap * (placeables.size - 1)
                layout(maxOf(w, constraints.minWidth), h) {
                    var x = 0
                    placeables.forEach { p -> p.placeRelative(x, 0); x += p.width + gap }
                }
            }
        }
    }
}

// ---------- buttons ----------

enum class BtnVariant { Primary, Soft, Ghost, Danger, Oauth, Emergency }

/** .btn: 56 dp (large) or 44–48 dp (small); never below 48 dp of touch area. */
@Composable
fun VButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: BtnVariant = BtnVariant.Primary,
    small: Boolean = false,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    full: Boolean = false,
) {
    val c = VoltikTheme.colors
    val (bg, fg, border) = when (variant) {
        BtnVariant.Primary -> Triple(c.actionPrimaryBg, c.actionPrimaryFg, null)
        BtnVariant.Soft -> Triple(c.actionSecondaryBg, c.actionSecondaryFg, BorderStroke(1.dp, c.actionSecondaryBorder))
        BtnVariant.Ghost -> Triple(Color.Transparent, c.interactive, null)
        BtnVariant.Danger -> Triple(c.low.bg, c.low.fg, BorderStroke(1.dp, c.low.border))
        BtnVariant.Emergency -> Triple(Color(0xFFB3261E), Color.White, null)
        BtnVariant.Oauth -> Triple(c.surface, c.textPrimary, BorderStroke(1.5.dp, if (c.isDark) c.borderStrong else c.border))
    }
    val shape = RoundedCornerShape(if (small) 12.dp else if (variant == BtnVariant.Oauth) 14.dp else 16.dp)
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).defaultMinSize(minHeight = if (small) 48.dp else 56.dp),
        shape = shape,
        color = if (enabled) bg else bg.copy(alpha = bg.alpha * 0.48f),
        contentColor = fg,
        border = border,
    ) {
        Row(
            Modifier.padding(horizontal = if (variant == BtnVariant.Ghost) 4.dp else if (small) 16.dp else 22.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (small) 8.dp else 10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
                leading != null -> leading()
                icon != null -> Icon(icon, null, Modifier.size(if (small) 20.dp else 22.dp), tint = fg)
            }
            Text(
                text,
                style = (if (small) VoltikTheme.type.buttonMd else VoltikTheme.type.buttonLg).copy(color = if (enabled) fg else fg.copy(alpha = 0.7f)),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** .iconbtn: the round white bell button of the header. */
@Composable
fun IconCircle(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(c.surface)
            .border(1.dp, c.border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = c.textPrimary) }
}

/** The 52 dp navy "+" of each diary section. */
@Composable
fun PlusButton(label: String, onClick: () -> Unit) {
    val c = VoltikTheme.colors
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(c.actionPrimaryBg)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(VoltikIcons.PlusBold, null, Modifier.size(26.dp), tint = c.actionPrimaryFg) }
}

// ---------- notes, numbers ----------

/** .note: the calm blue information box with an icon. */
@Composable
fun Note(icon: ImageVector, modifier: Modifier = Modifier, risk: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = VoltikTheme.colors
    val bg = if (risk) c.low.bg else c.infoBg
    val fg = if (risk) c.low.fg else c.infoFg
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = fg)
        Column(Modifier.weight(1f)) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg) { content() }
        }
    }
}

@Composable
fun Note(icon: ImageVector, text: String, modifier: Modifier = Modifier, risk: Boolean = false) =
    Note(icon, modifier, risk) { NoteText(richText(text), risk) }

@Composable
fun NoteText(text: AnnotatedString, risk: Boolean = false) {
    val c = VoltikTheme.colors
    Body(text, size = 15, color = if (risk) c.low.fg else c.infoFg, lineHeight = 1.4)
}

/** One number with its label (.kpi). */
@Composable
fun Kpi(value: String, label: String, modifier: Modifier = Modifier, before: String? = null) {
    val c = VoltikTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(14.dp)
            .semantics(mergeDescendants = true) { },
    ) {
        Display(value, 26)
        Muted(label, size = 14)
        if (before != null) Muted(stringResource(R.string.was, before), size = 14)
    }
}

/** .kpis: the four glucose numbers of a period, two per row, each with the one of the period [before]. */
@Composable
fun Kpis(stats: PeriodStats, modifier: Modifier = Modifier, before: PeriodStats? = null) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi("${stats.timeInRangePct}%", stringResource(R.string.kpi_tir), Modifier.weight(1f), before?.let { "${it.timeInRangePct}%" })
            Kpi(glucoseNumber(stats.meanMgDl), stringResource(R.string.kpi_mean, glucoseUnit()), Modifier.weight(1f), before?.let { glucoseNumber(it.meanMgDl) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi("${stats.lowEpisodes}", stringResource(R.string.kpi_lows), Modifier.weight(1f), before?.let { "${it.lowEpisodes}" })
            Kpi("${stats.highEpisodes}", stringResource(R.string.kpi_highs), Modifier.weight(1f), before?.let { "${it.highEpisodes}" })
        }
    }
}

/** .bar-h: a thin gradient progress bar. */
@Composable
fun BarH(fraction: Float, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Box(modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.background)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Brand.Gradient))
    }
}

/** .stepper: − value + with 60 dp buttons. */
@Composable
fun Stepper(value: String, unit: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StepperButton("−", stringResource(R.string.a11y_less), onMinus)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) { }) {
            Display(value, 28)
            Muted(unit, size = 16)
        }
        StepperButton("+", stringResource(R.string.a11y_more), onPlus)
    }
}

@Composable
private fun StepperButton(symbol: String, label: String, onClick: () -> Unit) {
    val c = VoltikTheme.colors
    Box(
        Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(c.background)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Display(symbol, 30, weight = FontWeight.Bold) }
}

/** .estimate: the gradient box with a big number ("≈ 15 g de hidratos", the invite code). */
@Composable
fun Estimate(big: String, small: String, modifier: Modifier = Modifier, letterSpacing: Boolean = false) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 14.dp).clip(RoundedCornerShape(22.dp)).background(Brand.Gradient).padding(18.dp)
            .semantics(mergeDescendants = true) { },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            big,
            style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, color = Brand.OnGradient, letterSpacing = if (letterSpacing) 2.5.sp else 0.sp),
            textAlign = TextAlign.Center,
        )
        Body(small, color = Brand.OnGradient, size = 16, align = TextAlign.Center)
    }
}

// ---------- people ----------

/** .avatar: initials on the brand gradient (or navy for professionals). */
@Composable
fun Avatar(initials: String, size: Dp = 48.dp, navy: Boolean = false, onClick: (() -> Unit)? = null, label: String? = null) {
    val c = VoltikTheme.colors
    // Initials sit inside a fixed circle: they do not grow with the text size (the name next to them does).
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (navy) Modifier.background(if (c.isDark) c.surfaceElevated else Brand.Navy) else Modifier.background(Brand.Gradient))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val fg = if (navy) Color.White else Brand.OnGradient
        Text(initials, style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.37f / fontScale).sp, color = fg), maxLines = 1)
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(10.dp).clip(CircleShape).background(color))

// ---------- inputs ----------

/** .switch: 56 × 32 visual track inside a 48 dp minimum touch target (accessibility.md). */
@Composable
fun VSwitch(checked: Boolean, onChange: (Boolean) -> Unit, label: String) {
    val c = VoltikTheme.colors
    Box(
        Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 56.dp, height = 32.dp)
                .clip(CircleShape)
                .background(if (checked) c.switchOn else c.switchOff)
                .padding(4.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White)) }
    }
}

/** .search: the rounded search box. */
@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.5.dp, c.border, RoundedCornerShape(16.dp))
            .heightIn(min = 56.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(VoltikIcons.Search, null, Modifier.size(22.dp), tint = c.textSecondary)
        PlainInput(value, onChange, placeholder, Modifier.weight(1f), imeAction = ImeAction.Search)
    }
}

@Composable
fun PlainInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
    size: Int = 18,
    lines: Int = 1,
) {
    val c = VoltikTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = placeholder },
        singleLine = lines == 1,
        maxLines = lines,
        textStyle = VoltikTheme.type.bodyLg.copy(fontSize = size.sp, color = c.textPrimary),
        cursorBrush = SolidColor(c.interactive),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onSend = { onDone?.invoke() }, onSearch = { onDone?.invoke() }),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = VoltikTheme.type.bodyLg.copy(fontSize = size.sp, color = c.textMuted), maxLines = 1)
                inner()
            }
        },
    )
}

/**
 * .field: a label above a 56 dp rounded input. [error] turns the border red and says what is
 * wrong right under it; an empty one only paints the border (several inputs, one message).
 */
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", keyboard: KeyboardType = KeyboardType.Text, hint: String? = null, error: String? = null, lines: Int = 1, onDone: (() -> Unit)? = null) {
    val c = VoltikTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Body(label, size = 16, bold = true)
        Box(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(if (error != null) 2.dp else 1.5.dp, if (error != null) c.low.dot else c.border, shape)
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = if (lines > 1) 14.dp else 0.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            // TalkBack reads the label, not the example inside the box.
            val spoken = Modifier.semantics { contentDescription = label; if (!error.isNullOrEmpty()) error(error) }
            PlainInput(value, onChange, placeholder.ifEmpty { label }, spoken.fillMaxWidth(), keyboard = keyboard, onDone = onDone, lines = lines)
        }
        if (!error.isNullOrEmpty()) FieldError(error)
        if (hint != null) Muted(hint)
    }
}

/** What is wrong with a field, with an icon and in words; read aloud when it appears. */
@Composable
fun FieldError(text: String, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(VoltikIcons.Warn, null, Modifier.padding(top = 1.dp).size(20.dp), tint = c.low.fg)
        Body(text, Modifier.weight(1f), size = 16, color = c.low.fg)
    }
}

/** A list of choices drawn as option cards (.rolecards). */
@Composable
fun ChoiceCard(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = VoltikTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(if (selected) 3.dp else 1.5.dp, if (selected) c.textPrimary else c.border, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 76.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** .slots: a 3-column grid of time or duration buttons. */
@Composable
fun Slots(options: List<String>, selected: String?, onSelect: (String) -> Unit) {
    val c = VoltikTheme.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { o ->
                    val on = o == selected
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (on) c.actionPrimaryBg else c.surface)
                            .border(1.5.dp, if (on) c.actionPrimaryBg else c.border, RoundedCornerShape(14.dp))
                            .selectable(on, role = Role.RadioButton) { onSelect(o) }
                            .heightIn(min = 52.dp),
                        contentAlignment = Alignment.Center,
                    ) { Body(o, size = 16, bold = true, color = if (on) c.actionPrimaryFg else c.textPrimary) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A row of chips that wraps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(modifier: Modifier = Modifier, center: Boolean = false, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (center) Alignment.CenterHorizontally else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/**
 * [side] at the right of [main]. With large letters or on a narrow phone, when a word of [main]
 * would be cut in two to make room for it, [side] goes under [main].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Beside(side: @Composable () -> Unit, modifier: Modifier = Modifier, align: Alignment.Vertical = Alignment.CenterVertically, gap: Dp = 12.dp, main: @Composable () -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(gap, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // To decide what fits in the line, a weighted item counts with the width of its longest word.
        Column(Modifier.weight(1f).align(align)) { main() }
        Box(Modifier.align(align)) { side() }
    }
}

/** Buttons side by side, all as wide as each other; one under the other when a word of one of them would be cut in two. */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier.fillMaxWidth()) { buttons, room ->
        val gap = 10.dp.roundToPx()
        val share = (room.maxWidth - gap * (buttons.size - 1)) / buttons.size.coerceAtLeast(1)
        val inLine = buttons.all { it.minIntrinsicWidth(room.maxHeight) <= share }
        val width = if (inLine) share else room.maxWidth
        val height = if (inLine) buttons.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0 else 0
        val placed = buttons.map { it.measure(androidx.compose.ui.unit.Constraints(minWidth = width, maxWidth = width, minHeight = height)) }
        val total = if (inLine) placed.maxOfOrNull { it.height } ?: 0 else placed.sumOf { it.height } + gap * (placed.size - 1)
        layout(room.maxWidth, total) {
            var at = 0
            placed.forEach { p -> if (inLine) p.placeRelative(at, 0) else p.placeRelative(0, at); at += (if (inLine) p.width else p.height) + gap }
        }
    }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HGap(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun rememberIdempotencyKey(vararg keys: Any?): String = remember(*keys) { java.util.UUID.randomUUID().toString() }
