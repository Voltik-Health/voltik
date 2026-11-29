package com.voltikhealth.app.ui.company

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.CodeState
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BarH
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.CardHeader
import com.voltikhealth.app.ui.kit.Chip
import com.voltikhealth.app.ui.kit.ChipKind
import com.voltikhealth.app.ui.kit.Kpi
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.root.CodesRoute
import com.voltikhealth.app.ui.root.LocalEnv
import com.voltikhealth.app.ui.theme.Manrope
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

/** "Painel" of the company manager: only aggregated, anonymous numbers. */
@Composable
fun PanelScreen() {
    val env = LocalEnv.current
    val load = rememberLoad { env.repos.company.panel() }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_panel), load.value?.company)
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.company_soon)) { p ->
                Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Kpi("${p.seatsUsed}/${p.seats}", stringResource(R.string.company_seats), Modifier.weight(1f))
                        Kpi("${p.unusedCodes}", stringResource(R.string.company_unused), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Kpi("${p.daysWithoutAccidents}", stringResource(R.string.company_days), Modifier.weight(1f))
                        Kpi("${if (p.sickLeaveChangePct < 0) "−" else "+"}${kotlin.math.abs(p.sickLeaveChangePct)}%", stringResource(R.string.company_leave), Modifier.weight(1f))
                    }
                }
                VCard(Modifier.padding(bottom = 14.dp)) {
                    CardHeader(stringResource(R.string.company_alerts_by_team))
                    p.alertsByTeam.forEach { (team, n) ->
                        Column(Modifier.padding(vertical = 12.dp)) {
                            Row {
                                Body(team, Modifier.weight(1f), size = 15)
                                Body("$n", size = 15, bold = true)
                            }
                            BarH(n / 10f, Modifier.padding(top = 6.dp))
                        }
                    }
                }
                Note(VoltikIcons.Shield, stringResource(R.string.company_privacy))
                VButton(stringResource(R.string.company_manage_codes), { env.tab(CodesRoute) }, Modifier.padding(top = 14.dp), full = true, icon = VoltikIcons.Key)
            }
        }
    }
}

/** "Códigos de convite": each code gives one worker access. */
@Composable
fun CodesScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad { env.repos.company.codes() }
    val generated = stringResource(R.string.codes_generated)
    val revoked = stringResource(R.string.codes_revoked)
    val codeStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, letterSpacing = 0.7.sp, color = VoltikTheme.colors.textPrimary)
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.codes_title), stringResource(R.string.codes_sub))
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.company_soon)) { codes ->
                VButton(stringResource(R.string.codes_generate), {
                    scope.launch { env.repos.company.generateCodes(3).onSuccess { toaster.show(generated); load.reload() } }
                }, Modifier.padding(bottom = 14.dp), full = true, icon = VoltikIcons.Plus)
                VList {
                    codes.forEach { c ->
                        row {
                            Li(
                                c.code,
                                stringResource(R.string.codes_row, c.usedBy ?: "—", c.validUntil),
                                titleStyle = codeStyle,
                                below = c.state == CodeState.Unused,
                            ) {
                                when (c.state) {
                                    CodeState.Used -> Chip(stringResource(R.string.code_used), ChipKind.Ok, compact = true)
                                    CodeState.Unused -> Chip(stringResource(R.string.code_unused), ChipKind.Plain, compact = true)
                                    CodeState.Expired -> Chip(stringResource(R.string.code_expired), ChipKind.Warn, compact = true)
                                }
                                if (c.state == CodeState.Unused) VButton(stringResource(R.string.codes_revoke), {
                                    scope.launch { env.repos.company.revokeCode(c.code).onSuccess { toaster.show(revoked); load.reload() } }
                                }, variant = BtnVariant.Danger, small = true)
                            }
                        }
                    }
                }
            }
        }
    }
}
