package com.voltikhealth.app.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.R
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BarH
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Li
import com.voltikhealth.app.ui.kit.ListEmpty
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Loaded
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.SearchBox
import com.voltikhealth.app.ui.kit.Tag
import com.voltikhealth.app.ui.kit.TopBar
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.VList
import com.voltikhealth.app.ui.kit.rememberLoad
import com.voltikhealth.app.ui.root.LocalEnv
import kotlinx.coroutines.launch

/** "Utilizadores": search accounts, activate or deactivate them. */
@Composable
fun AccountsScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val load = rememberLoad { env.repos.admin.accounts() }
    val activated = stringResource(R.string.admin_activated)
    val deactivated = stringResource(R.string.admin_deactivated)
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_accounts), load.value?.let { stringResource(R.string.admin_count, it.size) })
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.admin_soon)) { accounts ->
                SearchBox(query, { query = it }, stringResource(R.string.admin_search), Modifier.padding(bottom = 14.dp))
                val list = accounts.filter { query.isBlank() || "${it.name} ${it.email}".contains(query.trim(), ignoreCase = true) }
                VList(empty = { ListEmpty(stringResource(R.string.admin_none)) }) {
                    list.forEach { a ->
                        row {
                            Li(a.name, "${a.role} · ${a.organisation}") {
                                VButton(
                                    stringResource(if (a.active) R.string.admin_deactivate else R.string.admin_activate),
                                    {
                                        scope.launch {
                                            env.repos.admin.setActive(a.index, !a.active).onSuccess { toaster.show(if (a.active) deactivated else activated); load.reload() }
                                        }
                                    },
                                    variant = if (a.active) BtnVariant.Soft else BtnVariant.Primary, small = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Organizações": partner companies and the seats they use. */
@Composable
fun OrganisationsScreen() {
    val env = LocalEnv.current
    val toaster = LocalToaster.current
    val load = rememberLoad { env.repos.admin.organisations() }
    val created = stringResource(R.string.admin_org_created)
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.tab_organisations), stringResource(R.string.admin_orgs_sub))
        ScrollBody {
            Loaded(load, soon = stringResource(R.string.admin_soon)) { orgs ->
                orgs.forEach { o ->
                    VCard(Modifier.padding(bottom = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Display(o.name, 19, Modifier.weight(1f))
                            Tag(stringResource(R.string.admin_until, o.until))
                        }
                        Muted(o.sector, Modifier.padding(top = 4.dp, bottom = 12.dp))
                        Row {
                            Body(stringResource(R.string.company_seats), Modifier.weight(1f), size = 15)
                            Body("${o.used}/${o.seats}", size = 15, bold = true)
                        }
                        BarH(o.used.toFloat() / o.seats, Modifier.padding(top = 6.dp))
                    }
                }
                VButton(stringResource(R.string.admin_add_org), { toaster.show(created) }, full = true, icon = VoltikIcons.Plus)
            }
        }
    }
}
