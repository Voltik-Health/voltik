package com.voltikhealth.app.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.ui.theme.Brand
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
import java.time.Instant
import java.time.Clock
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voltikhealth.app.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
 * The ViewModel behind every screen's data (MVVM): it asks the repository (the model),
 * keeps the result as state, and survives rotation and the trip to another tab and back
 * (it belongs to the screen's back stack entry). The screen (the view) only observes it.
 */
class LoadViewModel : ViewModel() {
    private val _state = MutableStateFlow<Load<Any?>>(Load.Loading)
    val state: StateFlow<Load<Any?>> = _state.asStateFlow()
    private var job: Job? = null
    private var loadedFor: List<Any?>? = null
    private var last: (suspend () -> Result<Any?>)? = null

    /** Loads for [keys] unless it already did; a new set of keys loads again. */
    fun start(keys: List<Any?>, block: suspend () -> Result<Any?>) {
        last = block
        if (keys == loadedFor) return
        loadedFor = keys
        run(block)
    }

    /** Loads again with the latest request; the current value stays on screen meanwhile. */
    fun reload() {
        last?.let(::run)
    }

    private fun run(block: suspend () -> Result<Any?>) {
        job?.cancel()
        job = viewModelScope.launch {
            val previous = _state.value
            if (previous !is Load.Ok) _state.value = Load.Loading
            val result = block()
            ensureActive() // a newer load took over: what this one got, maybe just its own cancellation, does not count
            _state.value = result.fold(
                onSuccess = { Load.Ok(it) },
                // Keep the last known reading/data on screen when a background refresh fails offline (accessibility.md §2.4).
                onFailure = { err -> if (previous is Load.Ok && err is AppError.Offline) previous else Load.Failed(err) },
            )
        }
    }
}

/**
 * The data of a screen, through its [LoadViewModel]: loaded when the screen opens and
 * again when [keys] change or [Loadable.reload] is called. The last value stays on screen
 * while a reload runs, so lists do not flash.
 */
@Composable
fun <T> rememberLoad(vararg keys: Any?, block: suspend () -> Result<T>): Loadable<T> {
    // Two calls in one composable share the composite key hash, so the call site
    // (the class of its lambda) is part of the key too.
    val vm: LoadViewModel = viewModel(key = "load-$currentCompositeKeyHash-${block.javaClass.name}")
    val latest by rememberUpdatedState(block)
    // The language is part of the key: changing it loads the texts again in the new one.
    val keyList = keys.toList() + AppLanguage.english
    LaunchedEffect(vm, keyList) { vm.start(keyList) { latest() } }
    @Suppress("UNCHECKED_CAST")
    val state = vm.state.collectAsStateWithLifecycle() as State<Load<T>>
    return remember(vm, state) { Loadable(state) { vm.reload() } }
}

/** The last answer that worked, for when the next one does not. */
class Kept<T>(var value: T? = null)

/**
 * The last answer again when the network or the server fail: its age is always on screen. Any
 * other failure goes through: who lost the access to someone's data must not go on seeing it.
 */
fun <T> Result<T>.orLast(kept: Kept<T>): Result<T> {
    onSuccess { kept.value = it }
    val error = exceptionOrNull()
    val last = kept.value
    return if (last != null && (error is AppError.Offline || error is AppError.Server)) Result.success(last) else this
}

/** How often a list with the values of other people asks again, only while it is in front: a sensor sends one every 5 minutes (ADR 0011). */
const val LIST_REFRESH_MS = 5 * 60_000L

/**
 * The time now, for "há 2 min" and for what becomes old. It moves only while the screen is
 * in front, and is right again the moment the person comes back: a phone that slept for an
 * hour must not show the value of an hour ago as if it were new.
 */
@Composable
fun rememberClock(clock: Clock, tickMs: Long): Instant {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(clock.instant(), clock, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = clock.instant()
                delay(tickMs)
            }
        }
    }
    return now
}

/** Calls [block] every [everyMs] while the screen is in front, and at once when the person comes back to it or [key] changes. */
@Composable
fun RefreshEvery(everyMs: Long, key: Any?, block: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latest by rememberUpdatedState(block)
    LaunchedEffect(lifecycle, key) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                latest()
                delay(everyMs)
            }
        }
    }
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

/** HTTP 429: the API asks to wait. */
const val TOO_MANY = 429

/** The design system's ErrorState: never an HTTP code, always a way to try again. */
@Composable
fun ErrorState(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    // Nothing went wrong and trying again does not help: the person does not share this, or no longer does.
    if (error is AppError.NoAccess) {
        VCard(modifier) { EmptyState(stringResource(R.string.no_access_title), stringResource(R.string.no_access_body), icon = VoltikIcons.Shield) }
        return
    }
    val (title, body) = when {
        error is AppError.Offline -> stringResource(R.string.error_offline_title) to stringResource(R.string.error_offline_body)
        error is AppError.Rejected && error.status == TOO_MANY -> stringResource(R.string.error_busy_title) to stringResource(R.string.error_busy_body)
        error is AppError.Rejected -> stringResource(R.string.error_rejected_title) to stringResource(R.string.error_rejected_body)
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

/** Does [action] by itself when the screen opens, if [wanted]; not again when Android rebuilds the screen. */
@Composable
fun OnOpen(wanted: Boolean, action: () -> Unit) {
    var done by rememberSaveable { mutableStateOf(!wanted) }
    LaunchedEffect(Unit) { if (!done) { done = true; action() } }
}

/**
 * A short message at the bottom of the screen (the prototype's .toast). With an [Toaster.show]
 * action ("Anular") it stays 6 seconds, so there is time to read it and undo.
 */
class Toaster {
    internal var message by mutableStateOf<String?>(null)
    internal var action by mutableStateOf<Pair<String, () -> Unit>?>(null)
    internal var serial by mutableIntStateOf(0)
    /** Nobody had the time to read it yet. When the profile changes the message goes on there, and an old one does not come back. */
    internal var unread = false
    /** The height of the buttons at the bottom of the screen: a message goes above them, never over them. */
    internal val feet = mutableStateMapOf<Any, Dp>()
    internal val footHeight: Dp get() = feet.values.maxOrNull() ?: 0.dp
    fun show(text: String) = show(text, null, null)
    fun show(text: String, actionLabel: String?, onAction: (() -> Unit)?) {
        message = text
        action = if (actionLabel != null && onAction != null) actionLabel to onAction else null
        unread = true
        serial++
    }
}

val LocalToaster = staticCompositionLocalOf { Toaster() }

@Composable
fun ToastHost(toaster: Toaster, bottom: androidx.compose.ui.unit.Dp, content: @Composable BoxScope.() -> Unit) {
    CompositionLocalProvider(LocalToaster provides toaster) {
        Box(Modifier.fillMaxWidth()) {
            content()
            var visible by remember { mutableStateOf(false) }
            LaunchedEffect(toaster.serial) {
                if (toaster.unread) {
                    visible = true
                    delay(if (toaster.action != null) 10_000 else 2600)
                    visible = false
                    toaster.unread = false
                }
            }
            val c = VoltikTheme.colors
            val fg = if (c.isDark) c.textPrimary else c.actionPrimaryFg
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(tween(260)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(bottom, toaster.footHeight + 8.dp), start = 16.dp, end = 16.dp),
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(if (c.isDark) c.surfaceElevated else c.actionPrimaryBg).padding(start = 18.dp, end = if (toaster.action == null) 18.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        toaster.message.orEmpty(),
                        Modifier.weight(1f, fill = false).padding(vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = VoltikTheme.type.label.copy(color = fg, fontSize = 15.5.sp),
                    )
                    toaster.action?.let { (label, run) ->
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { visible = false; run() }
                                .heightIn(min = 48.dp).padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, style = VoltikTheme.type.label.copy(color = Brand.Aqua, fontSize = 16.sp, fontWeight = FontWeight.Bold)) }
                    }
                }
            }
        }
    }
}
