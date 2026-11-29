package com.voltikhealth.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.theme.Radius
import com.voltikhealth.app.ui.theme.Touch
import com.voltikhealth.app.ui.theme.VoltikTheme

enum class ButtonVariant { Primary, Secondary, OAuth, Danger, Ghost }
enum class ButtonSize { Large, Medium }

/**
 * docs/design/components.md §1. Never shorter than 48 dp; the label wraps instead
 * of being cut when the font is scaled to 200%. While [loading], the button keeps
 * its label, shows a spinner and ignores taps (no double submissions).
 */
@Composable
fun VoltikButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Primary,
    size: ButtonSize = ButtonSize.Large,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    fullWidth: Boolean = false,
    loadingLabel: String? = null,
) {
    val c = VoltikTheme.colors
    val (bg, fg, border) = when (variant) {
        ButtonVariant.Primary -> Triple(c.actionPrimaryBg, c.actionPrimaryFg, null)
        ButtonVariant.Secondary -> Triple(c.actionSecondaryBg, c.actionSecondaryFg, BorderStroke(1.dp, c.actionSecondaryBorder))
        ButtonVariant.OAuth -> Triple(c.surface, c.textPrimary, BorderStroke(1.5.dp, if (c.isDark) c.borderStrong else c.border))
        ButtonVariant.Danger -> Triple(c.low.bg, c.low.fg, BorderStroke(1.dp, c.low.border))
        ButtonVariant.Ghost -> Triple(Color.Transparent, c.interactive, null)
    }
    val large = size == ButtonSize.Large
    Button(
        onClick = { if (!loading) onClick() },
        enabled = enabled,
        modifier = modifier
            .heightIn(min = if (large) Touch.primaryButton else Touch.minimum)
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .semantics { if (loading) stateDescription = loadingLabel ?: text },
        shape = if (large) Radius.md else Radius.sm,
        colors = ButtonDefaults.buttonColors(
            containerColor = bg, contentColor = fg,
            disabledContainerColor = bg.copy(alpha = bg.alpha * 0.48f), disabledContentColor = fg.copy(alpha = 0.48f),
        ),
        border = border,
        contentPadding = PaddingValues(horizontal = if (variant == ButtonVariant.Ghost) 8.dp else if (large) 22.dp else 16.dp, vertical = 10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(if (large) 10.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val iconSize = if (large) 22.dp else 20.dp
            when {
                loading -> CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.5.dp)
                leading != null -> leading()
                icon != null -> Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
            }
            Text(text, style = if (large) VoltikTheme.type.buttonLg else VoltikTheme.type.buttonMd, textAlign = TextAlign.Center)
        }
    }
}
