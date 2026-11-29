package com.voltikhealth.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.theme.Radius
import com.voltikhealth.app.ui.theme.Touch
import com.voltikhealth.app.ui.theme.VoltikTheme

enum class CardVariant { Standard, Hero, Muted }

/**
 * docs/design/components.md §2. With [onClick] the whole card is one button
 * (one focus stop, one announcement) and is at least 64 dp tall.
 */
@Composable
fun VoltikCard(
    modifier: Modifier = Modifier,
    variant: CardVariant = CardVariant.Standard,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = VoltikTheme.colors
    val shape = when (variant) {
        CardVariant.Standard -> Radius.lg
        CardVariant.Hero -> Radius.hero
        CardVariant.Muted -> Radius.md
    }
    val padding = when (variant) {
        CardVariant.Standard -> PaddingValues(20.dp)
        CardVariant.Hero -> PaddingValues(24.dp)
        CardVariant.Muted -> PaddingValues(16.dp)
    }
    val color = if (variant == CardVariant.Muted) c.surfaceMuted else c.surface
    val border = if (variant == CardVariant.Muted) null else BorderStroke(1.dp, c.border)
    val inner: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(padding), content = content) }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = Touch.listRow),
            shape = shape, color = color, contentColor = c.textPrimary, border = border,
        ) { inner() }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = color, contentColor = c.textPrimary, border = border) { inner() }
    }
}
