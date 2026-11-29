package com.voltikhealth.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.Radius
import com.voltikhealth.app.ui.theme.VoltikTheme

enum class BannerKind { Critical, Warning, Success, Info, Offline }

/**
 * docs/design/components.md §4. Critical and warning banners are announced by
 * TalkBack as soon as they appear (live region); the action buttons go in [actions].
 */
@Composable
fun AlertBanner(
    kind: BannerKind,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val c = VoltikTheme.colors
    data class Style(val bg: Color, val fg: Color, val body: Color, val border: Color?)
    val style = when (kind) {
        BannerKind.Critical -> Style(c.low.bg, c.low.fg, c.textPrimary, c.low.border)
        BannerKind.Warning -> Style(c.high.bg, c.high.fg, c.textPrimary, c.high.border)
        BannerKind.Success -> Style(c.inRange.bg, c.inRange.fg, c.textPrimary, c.inRange.border)
        BannerKind.Info -> Style(c.infoBg, c.infoFg, c.textPrimary, c.infoBorder)
        BannerKind.Offline -> Style(c.offlineBg, c.offlineFg, c.offlineMutedFg, null)
    }
    val icon = when (kind) {
        BannerKind.Critical, BannerKind.Warning -> VoltikIcons.Warn
        BannerKind.Success -> VoltikIcons.Check
        BannerKind.Info -> VoltikIcons.Info
        BannerKind.Offline -> VoltikIcons.Wifioff
    }
    val live = kind == BannerKind.Critical || kind == BannerKind.Warning || kind == BannerKind.Offline
    Surface(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = actions == null) {
            if (live) liveRegion = if (kind == BannerKind.Critical) LiveRegionMode.Assertive else LiveRegionMode.Polite
        },
        shape = Radius.md,
        color = style.bg,
        border = style.border?.let { BorderStroke(if (kind == BannerKind.Critical) 2.dp else 1.dp, it) },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Icon(icon, null, Modifier.size(24.dp), tint = style.fg)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = VoltikTheme.type.bodyStrong, color = style.fg)
                    if (message != null) Text(message, style = VoltikTheme.type.bodyMd, color = style.body)
                }
            }
            if (actions != null) {
                Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
            }
        }
    }
}
