package com.voltikhealth.app.ui.common

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.needsConsent
import com.voltikhealth.app.devices.share
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.domain.SavedReport
import com.voltikhealth.app.domain.datesTitle
import com.voltikhealth.app.domain.number
import com.voltikhealth.app.domain.periodStats
import com.voltikhealth.app.domain.shareText
import com.voltikhealth.app.domain.typicalDay
import com.voltikhealth.app.domain.writeReport
import com.voltikhealth.app.ui.icons.IrisMark
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Kpis
import com.voltikhealth.app.ui.kit.LeadIcon
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.LocalUnits
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Page
import com.voltikhealth.app.ui.kit.PickChips
import com.voltikhealth.app.ui.kit.RadioRow
import com.voltikhealth.app.ui.kit.RangeBar
import com.voltikhealth.app.ui.kit.Sect
import com.voltikhealth.app.ui.kit.Seg
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.TypicalDayChart
import com.voltikhealth.app.ui.kit.TypicalPoint
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.glucoseText
import com.voltikhealth.app.ui.kit.inUnits
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.kit.shortDate
import com.voltikhealth.app.ui.patient.AskDialog
import com.voltikhealth.app.ui.patient.Dates
import com.voltikhealth.app.ui.patient.GrowBar
import com.voltikhealth.app.ui.patient.rangeName
import com.voltikhealth.app.ui.root.AppEnv
import com.voltikhealth.app.ui.root.IrisRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.root.NewReportRoute
import com.voltikhealth.app.ui.root.ReportRoute
import com.voltikhealth.app.ui.root.ThreadRoute
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The id of a report the person made: only its dates, so the numbers are always worked out from the readings. */
fun ownReportId(from: Long, to: Long) = "own:$from:$to"

/** The same, made by a professional about one patient. */
fun patientReportId(index: Int, from: Long, to: Long) = "patient:$index:$from:$to"

private const val OWN = "own:"
private const val PATIENT = "patient:"

/** Whose report it is, when it was made here. */
private fun patientOf(id: String): Int? = if (id.startsWith(PATIENT)) id.split(':')[1].toInt() else null

/** The report sent with a message, found by its title; null when it is not one of this person's. */
suspend fun sentReport(env: AppEnv, title: String): String? {
    if (env.role != UserRole.Patient) return null
    env.prefs.reports.firstOrNull { datesTitle(LocalDate.ofEpochDay(it.from), LocalDate.ofEpochDay(it.to)) == title }?.let { return "$OWN${it.from}:${it.to}" }
    return env.repos.reports.reports().getOrNull()?.firstOrNull { it.title == title }?.id
}

private suspend fun loadReport(env: AppEnv, id: String): Result<Report> {
    val parts = id.split(':')
    val own = id.startsWith(OWN)
    if (!own && !id.startsWith(PATIENT)) return env.repos.reports.report(id)
    val from = LocalDate.ofEpochDay(parts[parts.size - 2].toLong())
    val to = LocalDate.ofEpochDay(parts.last().toLong())
    val zone = env.clock.zone
    val days = ChronoUnit.DAYS.between(from, to) + 1
    val start = from.atStartOfDay(zone).toInstant()
    val end = minOf(to.plusDays(1).atStartOfDay(zone).toInstant(), env.clock.instant())
    return runCatching {
        coroutineScope {
            if (own) {
                val glucose = env.repos.glucose
                val now = async { glucose.stats(Period.Custom, from, to).getOrThrow() }
                val before = async { glucose.stats(Period.Custom, from.minusDays(days), from.minusDays(1)).getOrNull() }
                val readings = async { glucose.range(start, end).getOrThrow() }
                // The server's own numbers; from the readings only what it does not give.
                val seen = periodStats(readings.await(), start, end)
                val s = now.await() ?: seen ?: throw AppError.NotFound
                writeReport(id, from, to, s.copy(veryLowPct = s.veryLowPct ?: seen?.veryLowPct, veryHighPct = s.veryHighPct ?: seen?.veryHighPct, coveragePct = s.coveragePct ?: seen?.coveragePct), before.await(), readings.await(), zone)
            } else {
                val pro = env.repos.professional
                val patient = pro.patients().getOrThrow()[parts[1].toInt()]
                val readings = async { pro.readings(patient, start, end).getOrThrow() }
                val before = async { pro.readings(patient, from.minusDays(days).atStartOfDay(zone).toInstant(), start).getOrThrow() }
                val s = periodStats(readings.await(), start, end) ?: throw AppError.NotFound
                writeReport(id, from, to, s, periodStats(before.await(), from.minusDays(days).atStartOfDay(zone).toInstant(), start), readings.await(), zone)
            }
        }
    }
}

/** "Criar relatório": which days, what the report will say, and it is ready. [patient] is the professional's. */
@Composable
fun NewReportScreen(fromDay: Long?, toDay: Long?, patient: Int?) {
    val env = LocalEnv.current
    var from by rememberSaveable { mutableLongStateOf(fromDay ?: env.today.minusDays(13).toEpochDay()) }
    var to by rememberSaveable { mutableLongStateOf(toDay ?: env.today.toEpochDay()) }
    val start = LocalDate.ofEpochDay(from); val end = LocalDate.ofEpochDay(to)
    val id = if (patient == null) ownReportId(from, to) else patientReportId(patient, from, to)
    val load = rememberLoad(id) { loadReport(env, id) }
    val sizes = listOf(7, 14, 30, 90)
    val length = (to - from + 1).toInt()
    val name = if (patient != null) rememberLoad(Unit) { env.repos.professional.patients() }.value?.getOrNull(patient)?.name else null
    Page(s(R.string.report_new), { env.back() }, subtitle = name, foot = {
        VButton(s(R.string.report_create, length), {
            if (patient == null) env.updatePrefs { p -> SavedReport(from, to).let { r -> p.copy(reports = (listOf(r) + p.reports.filter { it != r }).take(20)) } }
            env.nav.navigate(ReportRoute(id, technical = patient != null)) { popUpTo<NewReportRoute> { inclusive = true } }
        }, full = true, enabled = load.value != null, icon = VoltikIcons.Doc)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(s(R.string.report_which_days), size = 18, bold = true)
            PickChips(sizes.map { s(R.string.last_days, it) }, sizes.indexOf(length).takeIf { it >= 0 && end == env.today }) {
                to = env.today.toEpochDay(); from = to - sizes[it] + 1
            }
            Dates(start, end) { a, b -> from = a.toEpochDay(); to = b.toEpochDay() }
            Loaded(load) { r ->
                VCard {
                    Muted(s(R.string.report_will_say))
                    Display(s(R.string.report_row, r.stats.timeInRangePct), 20, Modifier.padding(top = 4.dp))
                    Body(
                        s(R.string.report_preview, glucoseText(r.stats.meanMgDl), r.stats.lowEpisodes, r.stats.highEpisodes),
                        Modifier.padding(top = 6.dp),
                    )
                    r.stats.coveragePct?.let { Muted(s(R.string.report_coverage, it), Modifier.padding(top = 6.dp)) }
                }
                if (r.lowCoverage) Note(VoltikIcons.Info, s(R.string.report_low_coverage))
            }
            Muted(s(R.string.report_max))
            // Made before: to send one of them there is no need for another.
            if (patient == null && env.prefs.reports.isNotEmpty()) {
                Sect(s(R.string.report_made), top = 4.dp)
                VList {
                    env.prefs.reports.take(3).forEach { r ->
                        val (a, b) = LocalDate.ofEpochDay(r.from) to LocalDate.ofEpochDay(r.to)
                        row { Li(datesTitle(a, b), s(R.string.days_count, (r.to - r.from + 1).toInt()), lead = { LeadIcon(VoltikIcons.Doc) }, onClick = { env.go(ReportRoute("$OWN${r.from}:${r.to}")) }) }
                    }
                }
            }
        }
    }
}

/** The five ranges of the clinical reports: what is dangerous (under 54, over 250) stands apart. */
@Composable
fun FiveRanges(s: PeriodStats, modifier: Modifier = Modifier) {
    val c = VoltikTheme.colors
    val below = s.belowPct ?: return; val above = s.abovePct ?: return
    val veryLow = s.veryLowPct; val veryHigh = s.veryHighPct
    val n = LocalUnits.current.glucose
    // From the top, like the paper reports: very high first.
    val rows = listOfNotNull(
        veryHigh?.let { Triple(s(R.string.band_very_high, n.number(250)), it, c.high.fg) },
        Triple(if (veryHigh != null) s(R.string.band_high, n.number(181), n.number(250)) else s(R.string.band_high_all, n.number(180)), above - (veryHigh ?: 0), c.high.dot),
        Triple(s(R.string.band_in, n.number(70), n.number(180)), s.timeInRangePct, c.inRange.dot),
        Triple(if (veryLow != null) s(R.string.band_low, n.number(54), n.number(69)) else s(R.string.band_low_all, n.number(70)), below - (veryLow ?: 0), c.low.dot),
        veryLow?.let { Triple(s(R.string.band_very_low, n.number(54)), it, c.low.fg) },
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { (label, pct, color) ->
            // Only the band next to the target: whether a very low happened is not known from the count.
            val some = when (color) { c.low.dot -> if (below == 0) s.lowEpisodes else 0; c.high.dot -> if (above == 0) s.highEpisodes else 0; else -> 0 }
            Column(Modifier.semantics(mergeDescendants = true) { }) {
                Row {
                    Body(label, Modifier.weight(1f), size = 16)
                    Display(shareText(pct, some), 16)
                }
                GrowBar(pct / 100f, color, Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

/** One report, in plain or in clinical words; the person sends it, or keeps it as a PDF. */
@Composable
fun ReportScreen(id: String, technical: Boolean) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val res = LocalResources.current
    val load = rememberLoad(id) { loadReport(env, id) }
    val pro = env.role == UserRole.Professional
    var doctor by rememberSaveable { mutableStateOf(technical || pro) }
    var asking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val pros = if (env.role == UserRole.Patient) rememberLoad(Unit) { env.repos.care.professionals() }.value.orEmpty() else emptyList()
    // Who has the next appointment comes first, and says when.
    val visits = if (env.role == UserRole.Patient) rememberLoad(Unit) { env.repos.care.upcoming() }.value.orEmpty() else emptyList()
    fun nextWith(p: Professional) = visits.filter { it.professional.name == p.name }.minOfOrNull { it.at }
    val team = pros.sortedBy { nextWith(it) ?: java.time.Instant.MAX }
    val patient = patientOf(id)?.let { i -> rememberLoad(Unit) { env.repos.professional.patients() }.value?.getOrNull(i) }
    val soon = s(R.string.soon_short)
    val units = LocalUnits.current.glucose
    val r = load.value
    // A caregiver reads the report of the one person who shares everything; with several, no name is better than a wrong one.
    val followed = if (env.role == UserRole.Caregiver) rememberLoad(Unit) { env.repos.caregiver.followed() }.value?.singleOrNull { it.permission == com.voltikhealth.app.domain.CarePermission.Full } else null
    val who = patient?.name ?: followed?.fullName ?: if (env.role == UserRole.Patient) env.ready.user.fullName else ""
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        if (target != null && r != null) env.scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(target)!!.use { ReportPdf(res, units).write(r, who, doctor, it) } } }
            toaster.show(if (ok.isSuccess) res.getString(R.string.pdf_saved) else res.getString(R.string.pdf_failed))
        }
    }
    fun pdf(r: Report) {
        env.scope.launch {
            // The server has its own PDF of its reports; the others are written here.
            val link = if (id.startsWith(OWN) || id.startsWith(PATIENT)) null else env.repos.reports.pdfLink(id).getOrNull()
            if (link != null) uri.openUri(link)
            else runCatching { savePdf.launch(listOfNotNull("Voltik", who.takeIf { env.role != UserRole.Patient && it.isNotEmpty() }, r.title).joinToString(" ", postfix = ".pdf").replace('/', '-')) }.onFailure { toaster.show(soon) }
        }
    }
    val sentText = s(R.string.thread_attachment_text)
    Page(s(R.string.report_title), { env.back() }, subtitle = r?.let { listOfNotNull(patient?.name ?: followed?.shortName, it.title).joinToString(", ") }, foot = if (r == null) null else ({
        when {
            pros.isNotEmpty() -> VButton(s(R.string.report_send_doctor), { asking = true }, full = true, icon = VoltikIcons.Send)
            patient != null -> VButton(s(R.string.report_send_patient), { asking = true }, full = true, icon = VoltikIcons.Send)
        }
        if (patient != null && asking) com.voltikhealth.app.ui.patient.AskDialog(
            s(R.string.report_send_sure), s(R.string.report_send_sure_body, patient.name), { asking = false },
        ) {
            VButton(s(R.string.send), {
                asking = false
                env.scope.launch {
                    env.repos.professional.threadFor(patient).mapCatching { t -> env.repos.care.send(t, sentText, r.title).getOrThrow(); t }
                        .onSuccess { env.changed(); env.go(ThreadRoute(it)) }.onFailure { toaster.show(soon) }
                }
            }, full = true, icon = VoltikIcons.Send)
            VButton(s(R.string.not_now), { asking = false }, variant = BtnVariant.Ghost, full = true)
        }
        VButton(s(R.string.report_pdf), { pdf(r) }, full = true, variant = if (pros.isEmpty() && patient == null) BtnVariant.Primary else BtnVariant.Soft, icon = VoltikIcons.Download)
    })) {
        Loaded(load) { rep ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!pro) Seg(listOf(if (env.role == UserRole.Patient) s(R.string.report_me) else s(R.string.report_plain), s(R.string.report_doctor)), if (doctor) 1 else 0, { doctor = it == 1 })
                if (rep.lowCoverage) Note(VoltikIcons.Info, s(R.string.report_low_coverage))
                Kpis(rep.stats)
                VCard {
                    Display(s(R.string.file_ranges), 18, Modifier.padding(bottom = 12.dp))
                    if (doctor) FiveRanges(rep.stats)
                    else {
                        val below = rep.stats.belowPct; val above = rep.stats.abovePct
                        if (below != null && above != null) RangeBar(below, rep.stats.timeInRangePct, above, lows = rep.stats.lowEpisodes, highs = rep.stats.highEpisodes) else GrowBar(rep.stats.timeInRangePct / 100f, VoltikTheme.colors.inRange.dot, Modifier.fillMaxWidth())
                    }
                }
                if (doctor && rep.typicalDay.isNotEmpty()) TypicalDayCard(rep.typicalDay)
                VCard {
                    Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IrisMark(size = 40.dp)
                        Column {
                            Body(s(R.string.report_iris_summary), bold = true)
                            Muted(if (doctor) s(R.string.report_technical) else s(R.string.report_simple))
                        }
                    }
                    (if (doctor) rep.technical else rep.simple).forEachIndexed { i, p -> Body(richText(inUnits(p)), Modifier.padding(top = if (i == 0) 0.dp else 10.dp), lineHeight = 1.5) }
                    if (!doctor && rep.irisMissing && env.role == UserRole.Patient) ExplainButton(id, load.reload)
                }
                Note(VoltikIcons.Info, if (pro) s(R.string.report_note_pro) else s(R.string.report_note))
                if (id.startsWith(OWN)) VButton(s(R.string.report_delete), { deleting = true }, variant = BtnVariant.Danger, full = true, small = true, icon = VoltikIcons.Trash)
            }
        }
    }
    if (deleting) com.voltikhealth.app.ui.patient.AskDialog(
        s(R.string.report_delete_ask), s(R.string.report_delete_body), { deleting = false },
    ) {
        VButton(s(R.string.report_delete), {
            val (a, b) = id.removePrefix(OWN).split(':').map { it.toLong() }
            deleting = false
            env.updatePrefs { p -> p.copy(reports = p.reports - SavedReport(a, b)) }
            env.back()
        }, variant = BtnVariant.Danger, full = true)
        VButton(s(R.string.not_now), { deleting = false }, variant = BtnVariant.Soft, full = true)
    }
    if (asking && r != null && patient == null) Sheet({ asking = false }, s(R.string.report_ask)) {
        var chosen by remember { mutableIntStateOf(0) }
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VList { team.forEachIndexed { i, p ->
                row { RadioRow(p.name, nextWith(p)?.let { s(R.string.report_next_visit, shortDate(it.atZone(env.clock.zone).toLocalDate())) } ?: p.specialty, i == chosen) { chosen = i } }
            } }
            Muted(s(R.string.report_what))
            VButton(s(R.string.report_send, team[chosen].name), {
                asking = false
                val to = team[chosen]
                env.scope.launch {
                    env.repos.reports.share(r, to).onSuccess { thread ->
                        env.changed()
                        env.go(ThreadRoute(thread))
                    }.onFailure { toaster.show(soon) }
                }
            }, full = true)
            VButton(s(R.string.not_now), { asking = false }, variant = BtnVariant.Soft, full = true)
        }
    }
}

/** A report made before Iris could read the records has no summary yet: the person asks for it. */
@Composable
private fun ExplainButton(id: String, onDone: () -> Unit) {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val failed = s(R.string.iris_failed)
    var asking by remember { mutableStateOf(false) }
    VButton(s(R.string.report_explain), {
        asking = true
        env.scope.launch {
            // Without the consent, the Iris tab is where it is asked for.
            env.repos.reports.explain(id).onSuccess { onDone() }.onFailure { if (it.needsConsent) env.tab(IrisRoute) else toaster.show(failed) }
            asking = false
        }
    }, Modifier.padding(top = 12.dp), variant = BtnVariant.Soft, full = true, loading = asking)
}

/** The ambulatory glucose profile, with what its line and bands are. */
@Composable
fun TypicalDayCard(day: List<List<Int>>) {
    VCard(padding = 16.dp) {
        Display(s(R.string.file_typical), 18)
        Muted(s(R.string.file_typical_sub), Modifier.padding(bottom = 10.dp))
        TypicalDayChart(day.mapIndexed { i, v -> TypicalPoint(i / (day.size - 1f), v[0], v[1], v[2], v[3], v[4]) }, s(R.string.file_typical))
    }
}
