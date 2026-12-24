package com.voltikhealth.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.VoltikTheme

// The frame around the screens: header, "Voltar" header, bottom bar, offline banners, sheets.

/** .topbar of a main screen: title, optional subtitle and actions on the right. */
@Composable
fun TopBar(title: String, subtitle: String? = null, actions: (@Composable RowScope.() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Display(title, 26, Modifier.semantics { heading() })
            if (subtitle != null) Muted(subtitle)
        }
        actions?.invoke(this)
    }
}

/** The header of an inner screen: a round "Voltar" (or "Fechar") button and the title beside it. */
@Composable
fun BackHeader(title: String, subtitle: String? = null, close: Boolean = false, trailing: (@Composable RowScope.() -> Unit)? = null, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconCircle(if (close) VoltikIcons.Close else VoltikIcons.Back, stringResource(if (close) R.string.action_close else R.string.action_back), onBack)
        Column(Modifier.weight(1f)) {
            Display(title, 21, Modifier.semantics { heading() })
            if (subtitle != null) Muted(subtitle)
        }
        trailing?.invoke(this)
    }
}

/** An inner screen: header, a body that scrolls and, with [foot], its buttons always in reach at the bottom. */
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    close: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(title, subtitle, close, trailing, onBack)
        ScrollBody(if (foot != null) Modifier.weight(1f) else Modifier.weight(1f).navigationBarsPadding(), content = content)
        if (foot != null) {
            val toaster = LocalToaster.current
            val density = LocalDensity.current
            val page = remember { Any() }
            DisposableEffect(toaster) { onDispose { toaster.feet.remove(page) } }
            Column(
                Modifier.fillMaxWidth().onSizeChanged { toaster.feet[page] = with(density) { it.height.toDp() } }.background(VoltikTheme.colors.background).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = foot,
            )
        }
    }
}

data class TabItem(val key: String, val label: String, val icon: ImageVector)

/** .tabbar: icons in a 52 × 32 pill when selected, labels always visible. */
@Composable
fun TabBar(items: List<TabItem>, current: String?, onSelect: (String) -> Unit) {
    val c = VoltikTheme.colors
    // Labels grow with the text size up to 130 %, then stay: five tabs must fit on a phone.
    val fontScale = LocalDensity.current.fontScale
    val labelSp = 12.5f * fontScale.coerceAtMost(1.3f) / fontScale
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        HorizontalDivider(thickness = 1.dp, color = c.border)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp)) {
            items.forEach { item ->
                val on = item.key == current
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Tab) { onSelect(item.key) }
                        .semantics { selected = on }
                        .heightIn(min = 58.dp)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier.size(width = 52.dp, height = 32.dp).clip(RoundedCornerShape(16.dp)).background(if (on) c.background else androidx.compose.ui.graphics.Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { Icon(item.icon, null, Modifier.size(24.dp), tint = if (on) c.interactive else c.textMuted) }
                    Text(item.label, style = VoltikTheme.type.caption.copy(fontSize = labelSp.sp, lineHeight = (labelSp * 1.3f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = if (on) c.textPrimary else c.textMuted), maxLines = 1)
                }
            }
        }
    }
}

/** .offline: the navy card at the top of the home screen when there is no internet. */
@Composable
fun OfflineCard(queued: Int?) {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(16.dp)).background(c.offlineBg).padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(VoltikIcons.Wifioff, null, Modifier.size(26.dp), tint = c.offlineFg)
        Column {
            Body(richText(stringResource(R.string.offline_card)), size = 16, color = c.offlineFg, lineHeight = 1.35)
            if (queued != null) Body(stringResource(R.string.offline_queued, queued), Modifier.padding(top = 6.dp), size = 15, color = c.offlineMutedFg)
        }
    }
}

/** .offstrip: the thin banner on the other screens. */
@Composable
fun OffStrip() {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(c.offlineBg)
            .padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(VoltikIcons.Wifioff, null, Modifier.size(20.dp), tint = c.offlineFg)
        Body(stringResource(R.string.offline_strip), size = 15, color = c.offlineFg)
    }
}

/** A screen body that scrolls, with the prototype's padding (.pad). */
@Composable
fun ScrollBody(modifier: Modifier = Modifier, state: androidx.compose.foundation.ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().verticalScroll(state).padding(ScreenPadding), content = content)
}

/** The prototype's bottom sheet (.sheet): 28 dp top corners, title, content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = VoltikTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        scrimColor = c.scrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        contentWindowInsets = { WindowInsets.navigationBars },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 30.dp)) {
            if (title != null) Display(title, 22, Modifier.padding(bottom = 8.dp).semantics { heading() })
            content()
        }
    }
}

@Composable
fun SafeTop(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars), content = content)
