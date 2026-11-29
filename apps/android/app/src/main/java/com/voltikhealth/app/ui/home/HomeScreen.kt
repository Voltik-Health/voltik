package com.voltikhealth.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.minutesAgo
import com.voltikhealth.app.domain.statusOf
import com.voltikhealth.app.ui.common.ScreenHeader
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.common.formatAgo
import com.voltikhealth.app.ui.common.formatLongDate
import com.voltikhealth.app.ui.common.formatTime
import com.voltikhealth.app.ui.components.AlertBanner
import com.voltikhealth.app.ui.components.BannerKind
import com.voltikhealth.app.ui.components.ButtonSize
import com.voltikhealth.app.ui.components.ButtonVariant
import com.voltikhealth.app.ui.components.CurrentGlucoseCard
import com.voltikhealth.app.ui.components.EmptyState
import com.voltikhealth.app.ui.components.GlucoseChart
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.components.VoltikCard
import com.voltikhealth.app.ui.components.VoltikListRow
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.settings.deviceIcon
import com.voltikhealth.app.ui.settings.deviceStatusLabel
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.delay
import java.time.Instant

@Composable
fun HomeScreen(ready: RootState.Ready, container: AppContainer, onAddReading: () -> Unit, onOpenHistory: () -> Unit) {
    val vm: HomeViewModel = viewModel(key = "home-${ready.mode}") {
        HomeViewModel(ready.repos.glucose, ready.repos.alerts, ready.repos.devices, container.clock)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val online by container.connectivity.online.collectAsStateWithLifecycle(initialValue = true)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refresh()
                delay(60_000)
            }
        }
    }
    HomeContent(
        firstName = ready.user.firstName,
        mode = ready.mode,
        thresholds = ready.patient.thresholds,
        state = state,
        online = online,
        onRefresh = vm::refresh,
        onAcknowledge = vm::acknowledge,
        onAddReading = onAddReading,
        onOpenHistory = onOpenHistory,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    firstName: String,
    mode: SessionMode,
    thresholds: Thresholds,
    state: HomeState,
    online: Boolean,
    onRefresh: () -> Unit,
    onAcknowledge: (String) -> Unit,
    onAddReading: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val c = VoltikTheme.colors
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.now) { refreshing = false }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refreshing = true; onRefresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ScreenHeader(stringResource(R.string.home_hello, firstName), mode, subtitle = formatLongDate(state.now))

                if (!online || state.error == AppError.Offline) {
                    AlertBanner(BannerKind.Offline, stringResource(R.string.offline_title), message = stringResource(R.string.offline_body))
                } else if (state.error != null) {
                    val text = errorText(state.error)
                    AlertBanner(BannerKind.Warning, text.title, message = text.message)
                }

                GlucoseSection(state, thresholds, onAddReading)

                state.alerts.forEach { alert -> PendingAlert(alert, state.now, alert.id in state.acknowledging, onAcknowledge) }
                if (state.ackFailed) AlertBanner(BannerKind.Warning, stringResource(R.string.ack_failed))

                VoltikButton(stringResource(R.string.add_reading), onAddReading, icon = VoltikIcons.Plus, fullWidth = true)

                if (state.recent.isNotEmpty()) RecentChart(state, thresholds, onOpenHistory)

                if (state.devices.isNotEmpty()) DevicesCard(state.devices, state.now)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun GlucoseSection(state: HomeState, thresholds: Thresholds, onAddReading: () -> Unit) {
    val latest = state.latest
    when {
        state.loading && latest == null -> VoltikCard(variant = com.voltikhealth.app.ui.components.CardVariant.Hero) {
            Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = VoltikTheme.colors.interactive)
            }
        }
        latest == null && state.error == null -> VoltikCard(variant = com.voltikhealth.app.ui.components.CardVariant.Hero) {
            EmptyState(
                title = stringResource(R.string.home_empty_title),
                message = stringResource(R.string.home_empty_body),
                icon = VoltikIcons.Sensor,
            )
        }
        else -> {
            val status = statusOf(latest, thresholds, state.now)
            CurrentGlucoseCard(
                valueMgDl = latest?.valueMgDl,
                trend = latest?.trend ?: com.voltikhealth.app.domain.Trend.Unknown,
                status = status,
                minutesAgo = latest?.let { minutesAgo(it, state.now) },
                targetRange = thresholds.targetMin..thresholds.targetMax,
            )
        }
    }
}

@Composable
private fun PendingAlert(alert: Alert, now: Instant, acknowledging: Boolean, onAcknowledge: (String) -> Unit) {
    val kind = when (alert.severity) {
        AlertSeverity.Critical -> BannerKind.Critical
        AlertSeverity.Warning -> BannerKind.Warning
        AlertSeverity.Info -> BannerKind.Info
    }
    val message = listOfNotNull(alert.message, alert.suggestedAction).joinToString("\n") + "\n" + formatAgo(alert.triggeredAt, now)
    AlertBanner(kind, alert.title, message = message) {
        VoltikButton(
            stringResource(R.string.ack_action),
            { onAcknowledge(alert.id) },
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Medium,
            icon = VoltikIcons.Check,
            loading = acknowledging,
        )
    }
}

@Composable
private fun RecentChart(state: HomeState, thresholds: Thresholds, onOpenHistory: () -> Unit) {
    val c = VoltikTheme.colors
    val from = state.now.minus(HomeViewModel.WINDOW)
    VoltikCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_last_hours), Modifier.weight(1f).semantics { heading() }, style = VoltikTheme.type.h3, color = c.textPrimary)
            VoltikButton(stringResource(R.string.home_see_history), onOpenHistory, variant = ButtonVariant.Ghost, size = ButtonSize.Medium)
        }
        Spacer(Modifier.height(12.dp))
        val min = state.recent.minOf { it.valueMgDl }
        val max = state.recent.maxOf { it.valueMgDl }
        GlucoseChart(
            readings = state.recent,
            from = from,
            to = state.now,
            targetRange = thresholds.targetMin..thresholds.targetMax,
            description = stringResource(R.string.chart_a11y_recent, min, max),
            height = 150.dp,
            xLabels = (0..3).map { formatTime(from.plus(HomeViewModel.WINDOW.dividedBy(3).multipliedBy(it.toLong()))) },
        )
    }
}

@Composable
private fun DevicesCard(devices: List<Device>, now: Instant) {
    VoltikCard {
        Text(stringResource(R.string.devices_title), Modifier.semantics { heading() }, style = VoltikTheme.type.h3, color = VoltikTheme.colors.textPrimary)
        devices.forEachIndexed { i, d ->
            VoltikListRow(
                title = d.model,
                subtitle = listOfNotNull(
                    deviceStatusLabel(d.status),
                    d.batteryPercent?.let { stringResource(R.string.device_battery, it) },
                    d.lastSyncedAt?.let { stringResource(R.string.device_synced, formatAgo(it, now)) },
                ).joinToString(" · "),
                icon = deviceIcon(d.kind),
                divider = i < devices.lastIndex,
            )
        }
    }
}
