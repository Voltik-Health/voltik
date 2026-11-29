package com.voltikhealth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.Radius
import com.voltikhealth.app.ui.theme.Touch
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * docs/design/components.md §5. At least 64 dp tall; a tappable row is one
 * button for TalkBack and shows a chevron. [trailing] replaces the chevron (a
 * switch, a value or a status chip).
 */
@Composable
fun VoltikListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    iconBackground: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    destructive: Boolean = false,
    divider: Boolean = false,
) {
    val c = VoltikTheme.colors
    val titleColor = if (destructive) c.low.fg else c.textPrimary
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Touch.listRow)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    Modifier.size(44.dp).background(iconBackground ?: c.surfaceMuted, Radius.sm),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, Modifier.size(22.dp), tint = iconTint ?: if (destructive) c.low.fg else c.interactive) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = VoltikTheme.type.bodyStrong, color = titleColor)
                if (subtitle != null) Text(subtitle, style = VoltikTheme.type.caption, color = c.textSecondary)
            }
            when {
                trailing != null -> trailing()
                onClick != null -> Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
            }
        }
        if (divider) HorizontalDivider(color = c.border)
    }
}
