package com.voltikhealth.app.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.delay

// Loading, error, "coming soon" and toast: how every screen shows the state of its data.

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Failed(val error: Throwable) : Load<Nothing>
}

class Loadable<T>(state: State<Load<T>>, val reload: () -> Unit) {
    val state: Load<T> by state
    val value: T? get() = (state as? Load.Ok<T>)?.value
}

/**
 * Runs [block] when the screen opens and again when [keys] change or [Loadable.reload]
 * is called. The last value stays on screen while a reload runs, so lists do not flash.
 */
@Composable
fun <T> rememberLoad(vararg keys: Any?, block: suspend () -> Result<T>): Loadable<T> {
    var version by remember { mutableIntStateOf(0) }
    val state = produceState<Load<T>>(Load.Loading, *keys, version) {
        if (value !is Load.Ok) value = Load.Loading
        value = block().fold({ Load.Ok(it) }, { Load.Failed(it) })
    }
    return remember(state) { Loadable(state) { version++ } }
}

/** Shows [content] when loaded; a spinner, an error with "Tentar novamente" or "Em breve" otherwise. */
@Composable
fun <T> Loaded(load: Loadable<T>, modifier: Modifier = Modifier, soon: String? = null, content: @Composable (T) -> Unit) {
    when (val s = load.state) {
        Load.Loading -> Box(modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = VoltikTheme.colors.interactive)
        }
        is Load.Failed -> if (s.error is AppError.NotFound) ComingSoon(soon, modifier) else ErrorState(s.error, load.reload, modifier)
        is Load.Ok -> content(s.value)
    }
}

/** The design system's EmptyState: a calm badge, a title and one sentence. */
@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier, icon: ImageVector = VoltikIcons.Info, action: (@Composable () -> Unit)? = null) {
    val c = VoltikTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.background), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(26.dp), tint = c.interactive)
        }
        Display(title, 19, align = TextAlign.Center)
        Body(message, Modifier.widthIn(max = 340.dp), size = 16, color = c.textSecondary, align = TextAlign.Center)
        action?.invoke()
    }
}

@Composable
fun ComingSoon(text: String?, modifier: Modifier = Modifier) {
    VCard(modifier) {
        EmptyState(
            stringResource(R.string.soon_title),
            text ?: stringResource(R.string.soon_body),
            icon = VoltikIcons.Cal,
        )
    }
}

/** The design system's ErrorState: never an HTTP code, always a way to try again. */
@Composable
fun ErrorState(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    val (title, body) = when (error) {
        AppError.Offline -> stringResource(R.string.error_offline_title) to stringResource(R.string.error_offline_body)
        is AppError.Rejected -> stringResource(R.string.error_rejected_title) to stringResource(R.string.error_rejected_body)
        else -> stringResource(R.string.error_server_title) to stringResource(R.string.error_server_body)
    }
    VCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(c.low.bg), contentAlignment = Alignment.Center) {
                Icon(VoltikIcons.Warn, null, Modifier.size(26.dp), tint = c.low.fg)
            }
            Display(title, 19, align = TextAlign.Center)
            Body(body, size = 16, color = c.textSecondary, align = TextAlign.Center)
            VButton(stringResource(R.string.action_retry), onRetry, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Refresh)
        }
    }
}

/** A short message at the bottom of the screen (the prototype's .toast). */
class Toaster {
    internal var message by mutableStateOf<String?>(null)
    internal var serial by mutableIntStateOf(0)
    fun show(text: String) {
        message = text
        serial++
    }
}

val LocalToaster = staticCompositionLocalOf { Toaster() }

@Composable
fun ToastHost(toaster: Toaster, bottom: androidx.compose.ui.unit.Dp, content: @Composable BoxScope.() -> Unit) {
    CompositionLocalProvider(LocalToaster provides toaster) {
        Box(Modifier.fillMaxWidth()) {
            content()
            LaunchedEffect(toaster.serial) {
                if (toaster.message != null) {
                    delay(2200)
                    toaster.message = null
                }
            }
            val c = VoltikTheme.colors
            AnimatedVisibility(
                visible = toaster.message != null,
                enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom, start = 24.dp, end = 24.dp),
            ) {
                Text(
                    toaster.message.orEmpty(),
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (c.isDark) c.surfaceElevated else c.actionPrimaryBg)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = VoltikTheme.type.label.copy(color = if (c.isDark) c.textPrimary else c.actionPrimaryFg, fontSize = androidx.compose.ui.unit.TextUnit(15.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
