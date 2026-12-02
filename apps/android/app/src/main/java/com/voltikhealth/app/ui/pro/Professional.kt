package com.voltikhealth.app.ui.pro

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.ui.common.AlertList
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Avatar
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.SearchBox
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.longDate
import com.voltikhealth.app.ui.kit.num
import com.voltikhealth.app.ui.kit.periodDates
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.patient.PeriodOverview
import com.voltikhealth.app.ui.patient.PeriodPicker
import com.voltikhealth.app.ui.patient.mealName
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "Pacientes": search and filter the patients who gave access. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatientsScreen() {
    val env = LocalEnv.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val load = rememberLoad { env.repos.professional.patients() }
    val filters = listOf(stringResource(R.string.pro_all), stringResource(R.string.pro_with_alerts), stringResource(R.string.pro_out_of_range))
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_patients), load.value?.let { stringResource(R.string.pro_count, it.size) })
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.pro_soon)) { patients ->
                SearchBox(query, { query = it }, stringResource(R.string.pro_search), Modifier.padding(bottom = 14.dp))
                FlowRow(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEachIndexed { i, f ->
                        Chip(f, if (i == filter) ChipKind.Ok else ChipKind.Plain, modifier = Modifier.clip(CircleShape).heightIn(min = 44.dp).clickable(role = Role.Tab) { filter = i })
                    }
                }
                val list = patients.filter { p ->
                    (query.isBlank() || p.name.contains(query.trim(), ignoreCase = true)) &&
                        when (filter) { 1 -> p.weekAlerts > 0; 2 -> p.timeInRangePct < 70; else -> true }
                }
                VList(empty = { ListEmpty(stringResource(R.string.pro_none)) }) {
                    list.forEach { p ->
                        row {
                            Li(p.name, stringResource(R.string.pro_row, p.age, p.diabetesLabel, p.syncedAgo), lead = { Avatar(p.initials, 40.dp, navy = true) }, value = "${p.timeInRangePct}%", onClick = { env.go(PatientFileRoute(p.index)) })
                        }
                    }
                }
            }
        }
    }
}

/** A patient's page: call, message, export; chart, numbers, Iris (technical), diary and alerts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatientFileScreen(index: Int) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad { env.repos.professional.patients() }
    val p = load.value?.getOrNull(index)
    var period by rememberSaveable { mutableStateOf(Period.Week) }
    var fromDay by rememberSaveable { mutableLongStateOf(env.today.minusDays(24).toEpochDay()) }
    var toDay by rememberSaveable { mutableLongStateOf(env.today.toEpochDay()) }
    val exported = stringResource(R.string.report_exported)
    Column(Modifier.fillMaxSize()) {
        BackHeader(p?.name ?: "", p?.let { stringResource(R.string.pro_sub, it.age, it.diabetesLabel) }) { env.back() }
        ScrollBody {
            Loaded(load) { list ->
                val patient = list.getOrNull(index) ?: return@Loaded
                FlowRow(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VButton(stringResource(R.string.teleconsult), { env.call(patient.name, "AR") }, small = true, icon = VoltikIcons.Video)
                    VButton(stringResource(R.string.pro_message), {
                        scope.launch { env.repos.professional.threadFor(patient).onSuccess { env.go(ThreadRoute(it)) } }
                    }, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Msg)
                    VButton(stringResource(R.string.report_pdf), { toaster.show(exported) }, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Download)
                }
                val (from, to) = periodDates(period, env.today, LocalDate.ofEpochDay(fromDay) to LocalDate.ofEpochDay(toDay))
                PeriodPicker(period, { period = it }, LocalDate.ofEpochDay(fromDay), LocalDate.ofEpochDay(toDay), { fromDay = it.toEpochDay() }, { toDay = it.toEpochDay() })
                PeriodOverview(period, from, to, chartHeight = 170)

                Sect(stringResource(R.string.pro_iris_report), top = 8.dp)
                val reports = rememberLoad { env.repos.reports.reports() }
                Loaded(reports) { rs ->
                    rs.firstOrNull()?.let { r ->
                        VCard(Modifier.padding(bottom = 14.dp)) {
                            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                IrisMark(size = 40.dp)
                                Column {
                                    Body(stringResource(R.string.report_iris_summary), bold = true)
                                    Muted(stringResource(R.string.report_technical))
                                }
                            }
                            r.technical.forEach { Body(richText(it), Modifier.padding(bottom = 10.dp), lineHeight = 1.5) }
                        }
                    }
                }
                Sect(stringResource(R.string.pro_diary_today))
                val diary = rememberLoad { env.repos.diary.day(env.today) }
                val plannedLabel = stringResource(R.string.planned_lower)
                Loaded(diary) { d ->
                    VList(empty = { ListEmpty(stringResource(R.string.history_no_meals)) }) {
                        MealSlot.entries.forEach { slot ->
                            d.meals[slot].orEmpty().forEach { it ->
                                row { Li(it.foodName, mealName(slot) + if (it.eaten) "" else " · $plannedLabel", value = stringResource(R.string.grams, num(it.carbs))) }
                            }
                        }
                    }
                }
                Sect(stringResource(R.string.history_alerts))
                val alerts = rememberLoad { env.repos.alerts.recent() }
                Loaded(alerts) { AlertList(it.take(3)) }
            }
        }
    }
}

/** "Consultas": the day's teleconsultations. */
@Composable
fun AgendaScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val load = rememberLoad { env.repos.professional.agenda() }
    val updated = stringResource(R.string.pro_availability_done)
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_agenda), load.value?.first?.let { longDate(it) })
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.pro_soon)) { (_, entries) ->
                VList(Modifier.padding(bottom = 14.dp), empty = { ListEmpty(stringResource(R.string.pro_no_visits)) }) {
                    entries.forEach { e ->
                        row {
                            Li(
                                "${e.time.format(DateTimeFormatter.ofPattern("HH:mm"))} · ${e.patient.name}",
                                "${stringResource(R.string.teleconsult)} · ${e.patient.diabetesLabel}",
                                lead = { Avatar(e.patient.initials, 40.dp, navy = true) },
                                below = true,
                            ) {
                                VButton(stringResource(R.string.pro_see_file), { env.go(PatientFileRoute(e.patient.index)) }, Modifier.weight(1f), variant = BtnVariant.Soft, small = true)
                                VButton(stringResource(R.string.pro_start), { env.call(e.patient.name, "AR") }, Modifier.weight(1f), small = true, icon = VoltikIcons.Video)
                            }
                        }
                    }
                }
                VButton(stringResource(R.string.pro_availability), { toaster.show(updated) }, variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Cal)
            }
        }
    }
}
