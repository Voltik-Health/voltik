package com.voltikhealth.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.theme.Radius
import com.voltikhealth.app.ui.theme.Touch
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * A big tappable option with a radio button (role choice, diabetes type…). The
 * whole card is the target (≥ 64 dp) and TalkBack reads it as one radio button.
 */
@Composable
fun SelectableOption(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
) {
    val c = VoltikTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Touch.listRow)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        shape = Radius.md,
        color = if (selected) c.inRange.bg else c.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.inRange.border else c.border),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, Modifier.size(26.dp), tint = if (selected) c.inRange.fg else c.interactive)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = VoltikTheme.type.bodyStrong, color = c.textPrimary)
                if (subtitle != null) Text(subtitle, style = VoltikTheme.type.caption, color = c.textSecondary)
            }
            RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.inRange.fg, unselectedColor = c.textMuted))
        }
    }
}
