package com.voltikhealth.app.ui.caregiver

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.ui.common.AlertList
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.GlucoseGauge
import com.voltikhealth.app.ui.kit.GlucoseLineChart
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.StatusChip
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.patient.permissionName
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.theme.VoltikTheme

/** "Acompanhados": the people who let this caregiver follow them. */
@Composable
fun FollowedScreen() {
    val env = LocalEnv.current
    val load = rememberLoad { env.repos.caregiver.followed() }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_followed), stringResource(R.string.followed_sub))
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.caregiver_soon)) { people ->
                people.forEachIndexed { i, p -> FollowedCard(p) { env.go(FollowedPersonRoute(i)) } }
                Note(VoltikIcons.Lock, stringResource(R.string.followed_note))
            }
        }
    }
}

@Composable
private fun FollowedCard(p: FollowedPerson, onClick: () -> Unit) {
    val c = VoltikTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(22.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 96.dp).padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Avatar(p.initials)
        Column(Modifier.weight(1f)) {
            Body(p.shortName, size = 19, bold = true)
            Muted(stringResource(R.string.followed_synced, p.syncedAgo))
            StatusChip(p.status, modifier = Modifier.padding(top = 6.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Display("${p.glucose}", 26, align = TextAlign.End)
            Muted(stringResource(R.string.unit_mgdl), size = 15)
        }
        Icon(VoltikIcons.Chev, null, Modifier.size(20.dp), tint = c.textMuted)
    }
}

/** One followed person: glucose now, last sync, alerts and Iris reports. */
@Composable
fun FollowedPersonScreen(index: Int) {
    val env = LocalEnv.current
    val c = VoltikTheme.colors
    val load = rememberLoad { env.repos.caregiver.followed() }
    val person = load.value?.getOrNull(index)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(com.voltikhealth.app.ui.patient.REFRESH_MS)
            load.reload()
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackHeader(person?.shortName ?: "", person?.let { permissionName(it.permission) }) { env.back() }
        ScrollBody {
            Loaded(load) { people ->
                val p = people.getOrNull(index) ?: return@Loaded
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(28.dp)).background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(28.dp)).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlucoseGauge(p.glucose, p.status, Trend.Stable, Modifier.padding(bottom = 10.dp))
                    StatusChip(p.status)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(c.background).padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(VoltikIcons.Wifi, null, Modifier.size(24.dp), tint = c.textPrimary)
                        Column {
                            Body(stringResource(R.string.followed_synced, p.syncedAgo), bold = true)
                            Muted(stringResource(R.string.followed_sync_note))
                        }
                    }
                    GlucoseLineChart(
                        p.series, Modifier.padding(top = 14.dp), height = 100.dp,
                        xLabels = listOf(stringResource(R.string.ago_h, 3), "", "", stringResource(R.string.now)),
                        description = stringResource(R.string.chart_last3h_a11y),
                    )
                }
                val alerts = rememberLoad(p) { env.repos.caregiver.alertsFor(p) }
                Sect(stringResource(R.string.recent_alerts), top = 8.dp)
                Loaded(alerts) { AlertList(it) }
                val reports = rememberLoad { env.repos.reports.reports() }
                Sect(stringResource(R.string.iris_reports))
                Loaded(reports) { list ->
                    VList {
                        list.take(2).forEach { r ->
                            row { Li(r.title, stringResource(R.string.report_row_short, r.stats.timeInRangePct), lead = { IrisMark(size = 40.dp) }, onClick = { env.go(ReportRoute(r.id)) }) }
                        }
                    }
                }
            }
        }
    }
}

/** "Alertas" of the caregiver: grouped by person. */
@Composable
fun CaregiverAlertsScreen() {
    val env = LocalEnv.current
    val load = rememberLoad { env.repos.caregiver.followed() }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_alerts))
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.caregiver_soon)) { people ->
                people.forEachIndexed { i, p ->
                    // key(): each person gets its own ViewModel inside the loop.
                    androidx.compose.runtime.key(p.fullName) {
                        Sect(p.shortName, top = if (i == 0) 0.dp else 22.dp)
                        val alerts = rememberLoad(p) { env.repos.caregiver.alertsFor(p) }
                        Loaded(alerts) { AlertList(it) }
                    }
                }
            }
        }
    }
}
