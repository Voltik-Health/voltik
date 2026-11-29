package com.voltikhealth.app.ui.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.voltikhealth.app.R
import com.voltikhealth.app.data.repo.Repositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Person
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.ui.admin.AccountsScreen
import com.voltikhealth.app.ui.admin.OrganisationsScreen
import com.voltikhealth.app.ui.caregiver.CaregiverAlertsScreen
import com.voltikhealth.app.ui.caregiver.FollowedPersonScreen
import com.voltikhealth.app.ui.caregiver.FollowedScreen
import com.voltikhealth.app.ui.common.AlertSheet
import com.voltikhealth.app.ui.common.CallScreen
import com.voltikhealth.app.ui.common.MessagesScreen
import com.voltikhealth.app.ui.common.SimpleProfileScreen
import com.voltikhealth.app.ui.common.ThreadScreen
import com.voltikhealth.app.ui.company.CodesScreen
import com.voltikhealth.app.ui.company.PanelScreen
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.TabBar
import com.voltikhealth.app.ui.kit.TabItem
import com.voltikhealth.app.ui.kit.ToastHost
import com.voltikhealth.app.ui.kit.Toaster
import com.voltikhealth.app.ui.patient.AddMealScreen
import com.voltikhealth.app.ui.patient.BookScreen
import com.voltikhealth.app.ui.patient.CaregiversScreen
import com.voltikhealth.app.ui.patient.DevicesScreen
import com.voltikhealth.app.ui.patient.DiaryScreen
import com.voltikhealth.app.ui.patient.DoctorScreen
import com.voltikhealth.app.ui.patient.EmergencyScreen
import com.voltikhealth.app.ui.patient.HistoryScreen
import com.voltikhealth.app.ui.patient.HomeScreen
import com.voltikhealth.app.ui.patient.IrisScreen
import com.voltikhealth.app.ui.patient.PersonalDataScreen
import com.voltikhealth.app.ui.patient.ProfileScreen
import com.voltikhealth.app.ui.patient.ReportScreen
import com.voltikhealth.app.ui.patient.SubscriptionScreen
import com.voltikhealth.app.ui.patient.TargetScreen
import com.voltikhealth.app.ui.pro.AgendaScreen
import com.voltikhealth.app.ui.pro.PatientFileScreen
import com.voltikhealth.app.ui.pro.PatientsScreen
import com.voltikhealth.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.LocalDate

// ---------- routes (type-safe, Navigation 2.8+) ----------

@Serializable object HomeRoute
@Serializable object DiaryRoute
@Serializable object HistoryRoute
@Serializable object DoctorRoute
@Serializable object IrisRoute
@Serializable object ProfileRoute
@Serializable object PersonalDataRoute
@Serializable object TargetRoute
@Serializable object EmergencyRoute
@Serializable object CaregiversRoute
@Serializable object DevicesRoute
@Serializable object SubscriptionRoute
@Serializable object BookRoute
@Serializable data class AddMealRoute(val epochDay: Long, val slot: String)
@Serializable data class ReportRoute(val id: String, val technical: Boolean = false)
@Serializable data class ThreadRoute(val id: String)
@Serializable object FollowedRoute
@Serializable data class FollowedPersonRoute(val index: Int)
@Serializable object CaregiverAlertsRoute
@Serializable object MessagesRoute
@Serializable object SimpleProfileRoute
@Serializable object PatientsRoute
@Serializable data class PatientFileRoute(val index: Int)
@Serializable object AgendaRoute
@Serializable object PanelRoute
@Serializable object CodesRoute
@Serializable object AccountsRoute
@Serializable object OrganisationsRoute

/** What every screen of the signed-in app can use (repositories, navigation, toasts…). */
class AppEnv(
    val ready: RootState.Ready,
    val root: RootActions,
    val nav: NavHostController,
    val clock: Clock,
    val online: Boolean,
    val theme: ThemeMode,
    val requests: ShellRequests,
    private val onCall: (String, String) -> Unit,
) {
    val repos: Repositories get() = ready.repos
    val role: Role get() = ready.role
    val patient: Patient? get() = ready.patient
    val thresholds: Thresholds get() = ready.patient?.thresholds ?: Thresholds()
    val isDemo: Boolean get() = ready.mode == SessionMode.Demo
    val today: LocalDate get() = LocalDate.now(clock)

    fun go(route: Any) = nav.navigate(route) { launchSingleTop = true }
    fun back() { if (!nav.popBackStack()) Unit }

    /** Switches tab like the bottom bar: one copy of each tab, state kept. */
    fun tab(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    /** Opens the teleconsultation screen with [who] (the other person) and [me] (own initials). */
    fun call(who: String, me: String) = onCall(who, me)
}

/** One-off requests between screens, e.g. "Ver detalhes" of an alert opens the alert history. */
class ShellRequests {
    var openHistoryAlerts by mutableStateOf(false)
    /** The conversation with Iris lives as long as the session, as in the prototype. */
    val iris = androidx.compose.runtime.mutableStateListOf<com.voltikhealth.app.domain.ChatMessage>()
    var irisTyping by mutableStateOf(false)
}

val LocalEnv = staticCompositionLocalOf<AppEnv> { error("AppEnv missing") }

/** The person in the header and on the profile card, per profile (prototype WHO). */
@Composable
fun personFor(ready: RootState.Ready): Person = when (ready.role) {
    Role.Patient -> Person(ready.user.fullName, initialsOf(ready.user.fullName), stringResource(R.string.role_name_patient))
    Role.Caregiver -> Person("Inês Sousa", "IS", stringResource(R.string.role_caregiver_female))
    Role.Professional -> Person("Dra. Ana Ribeiro", "AR", "Endocrinologia")
    Role.Manager -> Person("Luís Teixeira", "LT", "Metalúrgica do Vale")
    Role.Admin -> Person("Equipa Voltik", "VK", stringResource(R.string.role_name_admin))
}

private data class Tab(val route: Any, val label: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private fun tabsFor(role: Role): List<Tab> = when (role) {
    Role.Patient -> listOf(
        Tab(HomeRoute, R.string.tab_home, VoltikIcons.Home),
        Tab(DiaryRoute, R.string.tab_diary, VoltikIcons.Diary),
        Tab(HistoryRoute, R.string.tab_history, VoltikIcons.Chart),
        Tab(DoctorRoute, R.string.tab_doctor, VoltikIcons.Doctor),
        Tab(IrisRoute, R.string.tab_iris, VoltikIcons.Iris),
    )
    Role.Caregiver -> listOf(
        Tab(FollowedRoute, R.string.tab_followed, VoltikIcons.Users),
        Tab(CaregiverAlertsRoute, R.string.tab_alerts, VoltikIcons.Bell),
        Tab(MessagesRoute, R.string.tab_messages, VoltikIcons.Msg),
        Tab(SimpleProfileRoute, R.string.tab_profile, VoltikIcons.User),
    )
    Role.Professional -> listOf(
        Tab(PatientsRoute, R.string.tab_patients, VoltikIcons.Users),
        Tab(AgendaRoute, R.string.tab_agenda, VoltikIcons.Cal),
        Tab(MessagesRoute, R.string.tab_messages, VoltikIcons.Msg),
        Tab(SimpleProfileRoute, R.string.tab_profile, VoltikIcons.User),
    )
    Role.Manager -> listOf(
        Tab(PanelRoute, R.string.tab_panel, VoltikIcons.Chart),
        Tab(CodesRoute, R.string.tab_codes, VoltikIcons.Key),
        Tab(SimpleProfileRoute, R.string.tab_profile, VoltikIcons.User),
    )
    Role.Admin -> listOf(
        Tab(AccountsRoute, R.string.tab_accounts, VoltikIcons.Users),
        Tab(OrganisationsRoute, R.string.tab_organisations, VoltikIcons.Building),
        Tab(SimpleProfileRoute, R.string.tab_profile, VoltikIcons.User),
    )
}

/**
 * The signed-in app of one profile: its bottom bar, its screens and the overlays.
 * [start] opens another screen first (screenshot tests); [alerts] off stops the alert
 * sheet from arriving by itself (screenshot tests).
 */
@Composable
fun AppShell(
    ready: RootState.Ready,
    root: RootActions,
    clock: Clock,
    online: Boolean,
    theme: ThemeMode,
    start: Any? = null,
    alerts: Boolean = true,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val tabs = remember(ready.role) { tabsFor(ready.role) }
    val current = tabs.firstOrNull { t -> entry?.destination?.hasRoute(t.route::class) == true }
    val toaster = remember { Toaster() }
    var call by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val requests = remember { ShellRequests() }
    val env = AppEnv(ready, root, nav, clock, online, theme, requests) { who, me -> call = listOf(who, me) }

    CompositionLocalProvider(LocalEnv provides env, LocalToaster provides toaster) {
        ToastHost(toaster, bottom = if (current != null) 108.dp else 32.dp) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
                    NavHost(nav, startDestination = tabs.first().route) { graph() }
                }
                if (current != null) {
                    TabBar(
                        tabs.map { TabItem(it.route::class.qualifiedName.orEmpty(), stringResource(it.label), it.icon) },
                        current.route::class.qualifiedName,
                    ) { key -> tabs.first { it.route::class.qualifiedName == key }.let { env.tab(it.route) } }
                }
            }
            if (ready.role == Role.Patient && alerts) PatientAlerts(env)
            call?.let { (who, me) -> CallScreen(who, me) { call = null; toaster.show(it) } }
        }
    }
    if (start != null) LaunchedEffect(start) { if (tabs.any { it.route == start }) env.tab(start) else env.go(start) }
}

private fun androidx.navigation.NavGraphBuilder.graph() {
    // patient
    composable<HomeRoute> { HomeScreen() }
    composable<DiaryRoute> { DiaryScreen() }
    composable<HistoryRoute> { HistoryScreen() }
    composable<DoctorRoute> { DoctorScreen() }
    composable<IrisRoute> { IrisScreen() }
    composable<ProfileRoute> { ProfileScreen() }
    composable<PersonalDataRoute> { PersonalDataScreen() }
    composable<TargetRoute> { TargetScreen() }
    composable<EmergencyRoute> { EmergencyScreen() }
    composable<CaregiversRoute> { CaregiversScreen() }
    composable<DevicesRoute> { DevicesScreen() }
    composable<SubscriptionRoute> { SubscriptionScreen() }
    composable<BookRoute> { BookScreen() }
    composable<AddMealRoute> { e -> val r = e.toRoute<AddMealRoute>(); AddMealScreen(LocalDate.ofEpochDay(r.epochDay), enumValueOf(r.slot)) }
    composable<ReportRoute> { e -> val r = e.toRoute<ReportRoute>(); ReportScreen(r.id, r.technical) }
    composable<ThreadRoute> { e -> ThreadScreen(e.toRoute<ThreadRoute>().id) }
    // caregiver
    composable<FollowedRoute> { FollowedScreen() }
    composable<FollowedPersonRoute> { e -> FollowedPersonScreen(e.toRoute<FollowedPersonRoute>().index) }
    composable<CaregiverAlertsRoute> { CaregiverAlertsScreen() }
    // shared by caregiver and professional
    composable<MessagesRoute> { MessagesScreen() }
    composable<SimpleProfileRoute> { SimpleProfileScreen() }
    // professional
    composable<PatientsRoute> { PatientsScreen() }
    composable<PatientFileRoute> { e -> PatientFileScreen(e.toRoute<PatientFileRoute>().index) }
    composable<AgendaRoute> { AgendaScreen() }
    // company manager
    composable<PanelRoute> { PanelScreen() }
    composable<CodesRoute> { CodesScreen() }
    // administrator
    composable<AccountsRoute> { AccountsScreen() }
    composable<OrganisationsRoute> { OrganisationsScreen() }
}

/**
 * A pending warning or critical alert opens as a sheet over any screen ("Risco de
 * hipoglicemia em cerca de 25 minutos"). Pushes reach the phone through Firebase; this
 * catches the ones the person has not seen yet when the app is open. With the example
 * data, the prototype's alert arrives by itself 15 seconds after entering.
 */
@Composable
private fun PatientAlerts(env: AppEnv) {
    var alert by remember { mutableStateOf<Alert?>(null) }
    var shown by rememberSaveable { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val ackText = stringResource(R.string.alert_ack_toast)
    LaunchedEffect(env.ready.mode) {
        if (env.isDemo) delay(15_000)
        while (true) {
            if (alert == null) {
                env.repos.alerts.pending().getOrNull()
                    ?.firstOrNull { it.severity != com.voltikhealth.app.domain.AlertSeverity.Info && it.id !in shown }
                    ?.let { alert = it; shown = shown + it.id }
            }
            delay(if (env.isDemo) 60_000 else 30_000)
        }
    }
    alert?.let { a ->
        AlertSheet(
            alert = a,
            onAte = {
                alert = null
                scope.launch {
                    env.repos.alerts.acknowledge(a.id)
                    env.repos.diary.quickCarbs(15, env.clock.instant(), "alert-${a.id}")
                    toaster.show(ackText)
                }
            },
            onDetails = {
                alert = null
                scope.launch { env.repos.alerts.acknowledge(a.id) }
                env.tab(HistoryRoute)
                env.requests.openHistoryAlerts = true
            },
            onDismiss = { alert = null },
        )
    }
}
