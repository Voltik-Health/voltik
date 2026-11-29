package com.voltikhealth.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.R
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.GlucoseStats
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.ui.common.ScreenHeader
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.common.formatDayTime
import com.voltikhealth.app.ui.common.formatTime
import com.voltikhealth.app.ui.components.AlertBanner
import com.voltikhealth.app.ui.components.BannerKind
import com.voltikhealth.app.ui.components.CardVariant
import com.voltikhealth.app.ui.components.EmptyState
import com.voltikhealth.app.ui.components.ErrorState
import com.voltikhealth.app.ui.components.GlucoseChart
import com.voltikhealth.app.ui.components.StatusChip
import com.voltikhealth.app.ui.components.TimeInRangeBar
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.components.VoltikCard
import com.voltikhealth.app.ui.components.VoltikListRow
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@Composable
fun HistoryScreen(ready: RootState.Ready, container: AppContainer) {
    val vm: HistoryViewModel = viewModel(key = "history-${ready.mode}") {
        HistoryViewModel(ready.repos.glucose, ready.repos.alerts, container.clock)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    HistoryContent(ready.mode, ready.patient.thresholds, state, vm::select, vm::retry)
}

/** How many readings the list shows; the chart and the figures use all of them. */
private const val LIST_LIMIT = 60

@Composable
fun HistoryContent(mode: SessionMode, thresholds: Thresholds, state: HistoryState, onPeriod: (Period) -> Unit, onRetry: () -> Unit) {
    val c = VoltikTheme.colors
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ScreenHeader(stringResource(R.string.tab_history), mode)

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Period.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = state.period == p,
                        onClick = { onPeriod(p) },
                        shape = SegmentedButtonDefaults.itemShape(i, Period.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = c.inRange.bg, activeContentColor = c.inRange.fg, activeBorderColor = c.inRange.border,
                            inactiveContainerColor = c.surface, inactiveContentColor = c.textSecondary, inactiveBorderColor = c.border,
                        ),
                        label = { Text(stringResource(periodLabel(p)), style = VoltikTheme.type.label) },
                    )
                }
            }

            when {
                state.loading -> Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.interactive)
                }
                state.error != null -> {
                    val text = errorText(state.error)
                    ErrorState(text.title, text.message) { VoltikButton(stringResource(R.string.action_retry), onRetry, icon = VoltikIcons.Refresh) }
                }
                state.readings.isEmpty() -> EmptyState(stringResource(R.string.history_empty_title), stringResource(R.string.history_empty_body), icon = VoltikIcons.Chart)
                else -> {
                    ChartCard(state, thresholds)
                    state.stats?.let { StatsCard(it) }
                }
            }

            if (!state.loading && state.error == null) {
                SecondaryTabRow(
                    selectedTabIndex = tab,
                    containerColor = c.background,
                    contentColor = c.interactive,
                    indicator = { TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(tab, matchContentSize = false), color = c.interactive) },
                ) {
                    Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.history_tab_readings), style = VoltikTheme.type.label) }, unselectedContentColor = c.textSecondary)
                    Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.history_tab_alerts, state.alerts.size), style = VoltikTheme.type.label) }, unselectedContentColor = c.textSecondary)
                }
                if (tab == 0) ReadingsList(state, thresholds) else AlertsList(state)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun periodLabel(p: Period) = when (p) {
    Period.Day -> R.string.period_day
    Period.Week -> R.string.period_week
    Period.Month -> R.string.period_month
}

@Composable
private fun ChartCard(state: HistoryState, thresholds: Thresholds) {
    val zone = ZoneId.systemDefault()
    val locale = com.voltikhealth.app.ui.common.currentLocale()
    val steps = when (state.period) {
        Period.Day -> 3   // every 8 hours
        Period.Week -> 7  // every day
        Period.Month -> 5 // every 6 days
    }
    val labels = (0..steps).map { i ->
        val t = state.from.plus(state.period.length.dividedBy(steps.toLong()).multipliedBy(i.toLong()))
        when (state.period) {
            Period.Day -> formatTime(t)
            Period.Week -> t.atZone(zone).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            Period.Month -> DateTimeFormatter.ofPattern("d/M", locale).format(t.atZone(zone))
        }
    }
    val min = state.readings.minOf { it.valueMgDl }
    val max = state.readings.maxOf { it.valueMgDl }
    VoltikCard {
        GlucoseChart(
            readings = state.readings,
            from = state.from,
            to = state.to,
            targetRange = thresholds.targetMin..thresholds.targetMax,
            description = stringResource(R.string.chart_a11y_period, stringResource(periodLabel(state.period)), min, max),
            xLabels = labels,
        )
    }
}

@Composable
private fun StatsCard(stats: GlucoseStats) {
    val c = VoltikTheme.colors
    VoltikCard {
        Text(stringResource(R.string.stats_title), Modifier.semantics { heading() }, style = VoltikTheme.type.h3, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.stats_subtitle), style = VoltikTheme.type.caption, color = c.textSecondary)
        Spacer(Modifier.height(16.dp))
        TimeInRangeBar(stats)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kpi(stats.meanMgDl?.toString() ?: "—", stringResource(R.string.stats_mean), Modifier.weight(1f))
            Kpi(stats.lowEpisodes.toString(), stringResource(R.string.stats_low_episodes), Modifier.weight(1f))
            Kpi("${stats.coveragePct}%", stringResource(R.string.stats_coverage), Modifier.weight(1f))
        }
        if (!stats.enoughData) {
            Spacer(Modifier.height(16.dp))
            AlertBanner(BannerKind.Info, stringResource(R.string.stats_not_enough_title), message = stringResource(R.string.stats_not_enough_body, GlucoseStats.MIN_COVERAGE_PCT))
        }
    }
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    VoltikCard(modifier.semantics(mergeDescendants = true) {}, variant = CardVariant.Muted) {
        BasicText(
            value,
            style = VoltikTheme.type.kpiValue.copy(color = VoltikTheme.colors.textPrimary),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = VoltikTheme.type.kpiValue.fontSize),
        )
        Text(label, style = VoltikTheme.type.caption, color = VoltikTheme.colors.textSecondary)
    }
}

@Composable
private fun ReadingsList(state: HistoryState, thresholds: Thresholds) {
    val shown = state.readings.asReversed().take(LIST_LIMIT)
    VoltikCard {
        shown.forEachIndexed { i, r ->
            VoltikListRow(
                title = stringResource(R.string.reading_value, r.valueMgDl),
                subtitle = formatDayTime(r.measuredAt) + if (r.source == ReadingSource.Fingerstick) " · " + stringResource(R.string.source_fingerstick) else "",
                trailing = { StatusChip(classify(r.valueMgDl, thresholds), compact = true) },
                divider = i < shown.lastIndex,
            )
        }
        if (state.readings.size > LIST_LIMIT) {
            Text(
                stringResource(R.string.history_more, LIST_LIMIT, state.readings.size),
                Modifier.padding(top = 12.dp),
                style = VoltikTheme.type.caption,
                color = VoltikTheme.colors.textMuted,
            )
        }
    }
}

@Composable
private fun AlertsList(state: HistoryState) {
    if (state.alerts.isEmpty()) {
        EmptyState(stringResource(R.string.history_no_alerts_title), stringResource(R.string.history_no_alerts_body), icon = VoltikIcons.Bell)
        return
    }
    val c = VoltikTheme.colors
    VoltikCard {
        state.alerts.forEachIndexed { i, a ->
            val (tint, bg) = when (a.severity) {
                AlertSeverity.Critical -> c.low.fg to c.low.bg
                AlertSeverity.Warning -> c.high.fg to c.high.bg
                AlertSeverity.Info -> c.infoFg to c.infoBg
            }
            VoltikListRow(
                title = a.title,
                subtitle = formatDayTime(a.triggeredAt) + " · " +
                    stringResource(if (a.pending) R.string.alert_pending else R.string.alert_handled),
                icon = if (a.severity == AlertSeverity.Info) VoltikIcons.Info else VoltikIcons.Warn,
                iconTint = tint,
                iconBackground = bg,
                divider = i < state.alerts.lastIndex,
            )
        }
    }
}
