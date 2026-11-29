package com.voltikhealth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * docs/design/components.md §6. Says what is missing and what to do next; never
 * a blank screen. [action] is usually one VoltikButton.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = VoltikIcons.Info,
    action: (@Composable () -> Unit)? = null,
) {
    StateLayout(title, message, icon, modifier, action, error = false)
}

/**
 * docs/design/components.md §7. A calm sentence about what happened and what to
 * do, never an HTTP code or "Erro 500". Retry is the primary action.
 */
@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = VoltikIcons.Warn,
    action: (@Composable () -> Unit)? = null,
) {
    StateLayout(title, message, icon, modifier, action, error = true)
}

@Composable
private fun StateLayout(
    title: String,
    message: String,
    icon: ImageVector,
    modifier: Modifier,
    action: (@Composable () -> Unit)?,
    error: Boolean,
) {
    val c = VoltikTheme.colors
    Column(
        modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(72.dp).background(if (error) c.high.bg else c.surfaceMuted, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(32.dp), tint = if (error) c.high.fg else c.interactive) }
        Text(title, Modifier.semantics { heading() }, style = VoltikTheme.type.h3, color = c.textPrimary, textAlign = TextAlign.Center)
        Text(message, style = VoltikTheme.type.bodyMd, color = c.textSecondary, textAlign = TextAlign.Center)
        if (action != null) Box(Modifier.padding(top = 8.dp)) { action() }
    }
}
