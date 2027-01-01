package com.voltikhealth.app.ui.root

import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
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
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.MeterActivity
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.Person
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.domain.initialsOf
import com.voltikhealth.app.domain.nextAlertSheet
import com.voltikhealth.app.domain.tr
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.ui.caregiver.CaregiverAlertsScreen
import com.voltikhealth.app.ui.caregiver.FollowedPersonScreen
import com.voltikhealth.app.ui.caregiver.FollowedScreen
import com.voltikhealth.app.ui.caregiver.JoinScreen
import com.voltikhealth.app.ui.caregiver.PersonWarningsScreen
import com.voltikhealth.app.ui.common.AlertSheet
import com.voltikhealth.app.ui.common.AlertsScreen
import com.voltikhealth.app.ui.common.CallScreen
import com.voltikhealth.app.ui.common.DEMO_LOW
import com.voltikhealth.app.ui.common.LanguageScreen
import com.voltikhealth.app.ui.common.LookScreen
import com.voltikhealth.app.ui.common.MessagesScreen
import com.voltikhealth.app.ui.common.NewReportScreen
import com.voltikhealth.app.ui.common.RECHECK_MINUTES
import com.voltikhealth.app.ui.common.RecheckScreen
import com.voltikhealth.app.ui.common.ReportScreen
import com.voltikhealth.app.ui.common.SimpleProfileScreen
import com.voltikhealth.app.ui.common.ThreadScreen
import com.voltikhealth.app.ui.common.UnitsScreen
import com.voltikhealth.app.ui.common.rememberContacts
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.LocalUnits
import com.voltikhealth.app.ui.kit.TabBar
import com.voltikhealth.app.ui.kit.TabItem
import com.voltikhealth.app.ui.kit.ToastHost
import com.voltikhealth.app.ui.kit.Toaster
import com.voltikhealth.app.ui.kit.currentLocale
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.patient.ActivityScreen
import com.voltikhealth.app.ui.patient.BookScreen
import com.voltikhealth.app.ui.patient.CaregiversScreen
import com.voltikhealth.app.ui.patient.DevicesScreen
import com.voltikhealth.app.ui.patient.DiaryScreen
import com.voltikhealth.app.ui.patient.DoctorScreen
import com.voltikhealth.app.ui.patient.EditScreen
import com.voltikhealth.app.ui.patient.EmergencyScreen
import com.voltikhealth.app.ui.patient.FingerstickScreen
import com.voltikhealth.app.ui.patient.HistoryScreen
import com.voltikhealth.app.ui.patient.HomeScreen
import com.voltikhealth.app.ui.patient.InsulinScreen
import com.voltikhealth.app.ui.patient.IrisScreen
import com.voltikhealth.app.ui.patient.MealScreen
import com.voltikhealth.app.ui.patient.PersonalDataScreen
import com.voltikhealth.app.ui.patient.PersonalField
import com.voltikhealth.app.ui.patient.PersonalFieldScreen
import com.voltikhealth.app.ui.patient.PlanScreen
import com.voltikhealth.app.ui.patient.ProfileScreen
import com.voltikhealth.app.ui.patient.SensorScreen
import com.voltikhealth.app.ui.patient.SubscriptionScreen
import com.voltikhealth.app.ui.patient.TargetScreen
import com.voltikhealth.app.ui.patient.WarningsScreen
import com.voltikhealth.app.ui.pro.AgendaScreen
import com.voltikhealth.app.ui.pro.AvailabilityScreen
import com.voltikhealth.app.ui.pro.MoveVisitScreen
import com.voltikhealth.app.ui.pro.PatientFileScreen
import com.voltikhealth.app.ui.pro.PatientsScreen
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// ---------- routes (type-safe, Navigation 2.8+) ----------

@Serializable object HomeRoute
@Serializable object DiaryRoute
@Serializable object HistoryRoute
@Serializable object DoctorRoute
@Serializable object IrisRoute
@Serializable object ProfileRoute
@Serializable object PersonalDataRoute
/** Changes one thing of the personal details: [field] is the name of a PersonalField. */
@Serializable data class PersonalFieldRoute(val field: String)
@Serializable object TargetRoute
@Serializable object EmergencyRoute
@Serializable object CaregiversRoute
@Serializable object DevicesRoute
@Serializable object SensorRoute
/** [code]: a company code typed at sign-up, used as soon as the account exists. */
@Serializable data class SubscriptionRoute(val code: String? = null)
/** Books with the doctor [pro], or moves the appointment [move] to another time. */
@Serializable data class BookRoute(val pro: Int = 0, val move: String? = null)
@Serializable data class MealRoute(val epochDay: Long, val slot: String? = null)
@Serializable object FingerstickRoute
/** A finger-prick of an earlier day, from the diary. */
@Serializable data class PastFingerstickRoute(val epochDay: Long)
@Serializable data class InsulinRoute(val epochDay: Long)
@Serializable data class ActivityRoute(val epochDay: Long)
/** Changes something already in the diary: [kind] is "food", "insulin" or "activity". */
@Serializable data class EditRoute(val epochDay: Long, val kind: String, val id: String)
@Serializable object AlertsRoute
@Serializable object RecheckRoute
/** [high]: opened because of a very high value, whose part then comes first. */
@Serializable data class PlanRoute(val high: Boolean = false)
@Serializable object WarningsRoute
@Serializable object LookRoute
@Serializable object LanguageRoute
@Serializable object UnitsRoute
/** [code]: an invitation typed at sign-up, used as soon as this opens. */
@Serializable data class JoinRoute(val code: String? = null)
/** The alerts of one followed person, for a caregiver. [id] is always the patient's, here and below: a place in a list changes. */
@Serializable data class PersonWarningsRoute(val id: String)
/** [patient]: whose report it is, when it is not the person's own. */
@Serializable data class ReportRoute(val id: String, val technical: Boolean = false, val patient: String? = null)
/** Makes a report of the days from [from] to [to]; [patient] when it is the professional's. */
@Serializable data class NewReportRoute(val from: Long? = null, val to: Long? = null, val patient: String? = null)
/** The professional moves an appointment. */
@Serializable data class MoveVisitRoute(val id: String, val epochDay: Long)
@Serializable object AvailabilityRoute
@Serializable data class ThreadRoute(val id: String)
@Serializable object FollowedRoute
@Serializable data class FollowedPersonRoute(val id: String)
@Serializable object CaregiverAlertsRoute
@Serializable object MessagesRoute
@Serializable object SimpleProfileRoute
@Serializable object PatientsRoute
@Serializable data class PatientFileRoute(val id: String)
@Serializable object AgendaRoute

/** What every screen of the signed-in app can use (repositories, navigation, toasts…). */
class AppEnv(
    val ready: RootState.Ready,
    val root: RootActions,
    val nav: NavHostController,
    val clock: Clock,
    val online: Boolean,
    val theme: ThemeMode,
    val requests: ShellRequests,
    private val prefsState: State<UserPrefs>,
    private val onPrefs: ((UserPrefs) -> UserPrefs) -> Unit,
    /** Goes on after the screen that used it is gone, also into another profile: for "Anular", and for an alert being confirmed. */
    val scope: CoroutineScope,
    private val onCall: (String, String) -> Unit,
) {
    val repos: Repositories get() = ready.repos
    val role: Role get() = ready.role
    /** The person's own patient profile, in whatever profile the app is. */
    val patient: Patient? get() = ready.patient
    val thresholds: Thresholds get() = ready.patient?.thresholds ?: Thresholds()
    val isDemo: Boolean get() = ready.mode == SessionMode.Demo
    val today: LocalDate get() = LocalDate.now(clock)

    /** What the person chose on this phone. Reading it in a screen follows its changes. */
    val prefs: UserPrefs get() = prefsState.value
    fun updatePrefs(change: (UserPrefs) -> UserPrefs) = onPrefs(change)

    /** The person's own steps for a low; empty until they write them. The example data brings some. */
    val planLow: List<String> get() = prefs.planLow ?: if (isDemo) DEMO_PLAN.map { tr(it.first, it.second) } else emptyList()
    val planHigh: String get() = prefs.planHigh ?: if (isDemo) tr(DEMO_PLAN_HIGH.first, DEMO_PLAN_HIGH.second) else ""

    /** Something was logged, changed or deleted: the screens that show it load again. */
    fun changed() = requests.changed()

    fun go(route: Any) = nav.navigate(route) { launchSingleTop = true }
    /** Opens something about the person's own diabetes: from another profile, in the one it belongs to. */
    fun mine(route: Any) { if (role == Role.Patient) go(route) else root.switchRole(Role.Patient, route, remember = false) }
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

private val DEMO_PLAN = listOf(
    "Beber o sumo que tenho na mochila: 150 ml, cerca de 15 g de açúcar" to "Drink the juice I keep in my bag: 150 ml, about 15 g of sugar",
    "Esperar 15 minutos sentado" to "Sit down and wait 15 minutes",
    "Medir outra vez. Se continuar baixa, beber outro sumo" to "Measure again. If it is still low, drink another juice",
    "Quando estiver no intervalo, comer pão ou bolachas se faltar mais de uma hora para a refeição" to "Once back in range, eat bread or crackers if the next meal is over an hour away",
)
private val DEMO_PLAN_HIGH = "Beber água\nVer as cetonas, com o aparelho e as tiras que a minha médica me deu\nMedir outra vez ao fim de uma hora. Se continuar alta, ligar à minha médica\nSe tiver vómitos, cetonas altas ou muito sono, ligar para o 112" to
    "Drink water\nCheck my ketones, with the meter and strips my doctor gave me\nMeasure again after an hour. If it is still high, call my doctor\nWith vomiting, high ketones or unusual sleepiness, call 112"

/** One-off requests between screens, and what lives as long as the session, whatever the profile. */
class ShellRequests {
    /** Grows with every change to the records; part of the keys of the screens that show them. */
    var version by mutableIntStateOf(0)
        private set
    fun changed() { version++ }
    /** The day the history should open on ("Ver o dia"). */
    var historyDay by mutableStateOf<LocalDate?>(null)
    var historyPeriod by mutableStateOf<com.voltikhealth.app.domain.Period?>(null)
    /** The day the diary shows, so saving a record of yesterday goes back to yesterday. */
    var diaryDay by mutableStateOf<LocalDate?>(null)
    /** An alert opened by hand from the list. */
    var showAlert by mutableStateOf<Alert?>(null)
    /** The person's own alerts that already opened by themselves, which do not do it again, and the one on screen. */
    var shownAlerts by mutableStateOf(setOf<String>())
    var openAlertId by mutableStateOf<String?>(null)
    /** The conversation with Iris lives as long as the session, as in the prototype. */
    val iris = androidx.compose.runtime.mutableStateListOf<com.voltikhealth.app.domain.ChatMessage>()
    var irisTyping by mutableStateOf(false)
    /** What the Dexcom page brought back, until "Dispositivos" connects the account with it. */
    var dexcom by mutableStateOf<com.voltikhealth.app.domain.DexcomAnswer?>(null)
    var dexcomConnecting by mutableStateOf(false)
    /** What to say about it, when it ends. */
    var dexcomMessage by mutableStateOf<Int?>(null)
    /** For what must end even when the screen is built again (the phone was turned): a Dexcom code works only once. */
    val work = kotlinx.coroutines.MainScope()
}

val LocalEnv = staticCompositionLocalOf<AppEnv> { error("AppEnv missing") }

/**
 * The account of who is using the app. The example data has one account, the patient's: its
 * caregiver and its professional get their own here, until they change it in "Dados pessoais".
 */
@Composable
fun accountOf(ready: RootState.Ready): User = when {
    ready.mode != SessionMode.Demo || ready.user.id != DEMO_PATIENT -> ready.user
    ready.role == Role.Caregiver -> User("demo-caregiver", "Inês Sousa", "ines.s@exemplo.pt", null, setOf(ProfileType.Caregiver), "+351912345678")
    ready.role == Role.Professional -> User("demo-professional", s(R.string.demo_doctor), "ana.r@exemplo.pt", null, setOf(ProfileType.HealthProfessional))
    else -> ready.user
}

private const val DEMO_PATIENT = "demo"

/** The person in the header and on the profile card, per profile (prototype WHO). */
@Composable
fun personFor(ready: RootState.Ready): Person {
    val name = accountOf(ready).fullName
    return when (ready.role) {
        Role.Patient -> Person(name, initialsOf(name), stringResource(R.string.role_name_patient))
        Role.Caregiver -> Person(name, initialsOf(name), stringResource(R.string.role_name_caregiver))
        Role.Professional -> Person(
            name, com.voltikhealth.app.domain.Professional(name, "").initials,
            if (ready.mode == SessionMode.Demo) s(R.string.demo_specialty) else stringResource(R.string.role_name_professional),
        )
    }
}

private data class Tab(val route: Any, val label: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/** [demo]: a caregiver writes messages only in the example, because the API has none for them. */
private fun tabsFor(role: Role, demo: Boolean): List<Tab> = when (role) {
    Role.Patient -> listOf(
        Tab(HomeRoute, R.string.tab_home, VoltikIcons.Home),
        Tab(DiaryRoute, R.string.tab_diary, VoltikIcons.Diary),
        Tab(HistoryRoute, R.string.tab_history, VoltikIcons.Chart),
        Tab(DoctorRoute, R.string.tab_doctor, VoltikIcons.Doctor),
        Tab(IrisRoute, R.string.tab_iris, VoltikIcons.Iris),
    )
    Role.Caregiver -> listOfNotNull(
        Tab(FollowedRoute, R.string.tab_followed, VoltikIcons.Users),
        Tab(CaregiverAlertsRoute, R.string.tab_alerts, VoltikIcons.Bell),
        if (demo) Tab(MessagesRoute, R.string.tab_messages, VoltikIcons.Msg) else null,
        Tab(SimpleProfileRoute, R.string.tab_profile, VoltikIcons.User),
    )
    Role.Professional -> listOf(
        Tab(PatientsRoute, R.string.tab_patients, VoltikIcons.Users),
        Tab(AgendaRoute, R.string.tab_agenda, VoltikIcons.Cal),
        Tab(MessagesRoute, R.string.tab_messages, VoltikIcons.Msg),
        Tab(SimpleProfileRoute, R.string.tab_profile, VoltikIcons.User),
    )
}

/**
 * The signed-in app of one profile: its bottom bar, its screens and the overlays.
 * [start] opens another screen first (screenshot tests); [alerts] off stops the alert
 * sheet from arriving by itself (screenshot tests). [toaster] and [scope] come from outside
 * because they go on when the profile changes.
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
    prefs: UserPrefs? = null,
    onPrefs: (((UserPrefs) -> UserPrefs) -> Unit)? = null,
    toaster: Toaster = remember { Toaster() },
    scope: CoroutineScope = rememberCoroutineScope(),
) {
    AppLanguage.english = currentLocale().language == "en"
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val tabs = remember(ready.role, ready.mode) { tabsFor(ready.role, ready.mode == SessionMode.Demo) }
    val current = tabs.firstOrNull { t -> entry?.destination?.hasRoute(t.route::class) == true }
    var call by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val requests = ready.requests
    // Without a store (screenshot tests) the choices live as long as the screen.
    val local = remember { mutableStateOf(UserPrefs()) }
    val stored = rememberUpdatedState(prefs ?: UserPrefs())
    val save by rememberUpdatedState(onPrefs)
    val env = remember(ready, root, nav, clock, online, theme, scope) {
        AppEnv(ready, root, nav, clock, online, theme, requests, if (prefs != null) stored else local, { change ->
            save?.invoke(change) ?: run { local.value = change(local.value) }
        }, scope) { who, me -> call = listOf(who, me) }
    }

    // Asked from outside the screens: a tapped alert, a code typed at sign-up, someone who is followed from now on.
    LaunchedEffect(ready.open) {
        val route = ready.open ?: return@LaunchedEffect
        if (tabs.any { it.route == route }) env.tab(route) else env.go(route)
        root.opened()
    }

    // What a meter brings, even after its screen is gone, shows up in the Início and in the Diário.
    val res = androidx.compose.ui.platform.LocalResources.current
    var told by remember { mutableStateOf<java.time.Instant?>(null) }
    if (ready.role == Role.Patient) LaunchedEffect(ready.repos) {
        env.repos.meters.status.map { (it.activity as? MeterActivity.Read) to it.waiting }.distinctUntilChanged().drop(1).collect { (read, _) ->
            env.changed()
            if (read != null && read.at != told) {
                told = read.at
                toaster.show(if (read.result.new > 0) res.getQuantityString(R.plurals.meter_new, read.result.new, read.result.new) else res.getString(R.string.meter_nothing_new))
            }
        }
    }

    CompositionLocalProvider(LocalEnv provides env, LocalToaster provides toaster, com.voltikhealth.app.ui.kit.LocalUnits provides env.prefs.units) {
        com.voltikhealth.app.ui.patient.DexcomMessage()
        ToastHost(toaster, bottom = if (current != null) 108.dp else 32.dp) {
            Wash(entry?.destination?.let { d -> WASHED.any { d.hasRoute(it) } } == true)
            // The keyboard covers the tab bar: a screen only makes room for what is left of it.
            var bar by remember { mutableStateOf(0.dp) }
            val density = LocalDensity.current
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(PaddingValues(bottom = if (current != null) bar else 0.dp)).statusBarsPadding()) {
                    // Tabs cross-fade; inner screens come from the right and go back there; the
                    // screens that log something rise from the bottom and drop back down.
                    val tabRoutes = remember(tabs) { tabs.mapNotNull { it.route::class.qualifiedName }.toSet() }
                    fun NavBackStackEntry.isTab() = destination.route?.substringBefore('/')?.substringBefore('?') in tabRoutes
                    fun NavBackStackEntry.rises() = RISING.any { destination.hasRoute(it) }
                    NavHost(
                        nav,
                        startDestination = tabs.first().route,
                        enterTransition = {
                            when {
                                targetState.isTab() && initialState.isTab() -> fadeIn(tween(180))
                                targetState.rises() -> slideInVertically(tween(340, easing = EaseOutCubic)) { it / 3 } + fadeIn(tween(240))
                                else -> slideInHorizontally(tween(280, easing = EaseOutCubic)) { it / 5 } + fadeIn(tween(220))
                            }
                        },
                        exitTransition = { fadeOut(tween(150)) },
                        popEnterTransition = { fadeIn(tween(200)) },
                        popExitTransition = {
                            when {
                                targetState.isTab() && initialState.isTab() -> fadeOut(tween(150))
                                initialState.rises() -> slideOutVertically(tween(280, easing = EaseInCubic)) { it / 3 } + fadeOut(tween(220))
                                else -> slideOutHorizontally(tween(240, easing = EaseInCubic)) { it / 5 } + fadeOut(tween(200))
                            }
                        },
                    ) { graph() }
                }
                if (current != null) Box(Modifier.onSizeChanged { bar = with(density) { it.height.toDp() } }) {
                    TabBar(
                        tabs.map { TabItem(it.route::class.qualifiedName.orEmpty(), stringResource(it.label), it.icon) },
                        current.route::class.qualifiedName,
                    ) { key -> tabs.first { it.route::class.qualifiedName == key }.let {
                        // From the bar the diary is always today; other days are opened from inside it or from the history.
                        if (it.route == DiaryRoute) env.requests.diaryDay = null
                        env.tab(it.route)
                    } }
                }
            }
            // The person's own low matters more than who they are looking at.
            if (ready.patient != null) PatientAlerts(env, polls = alerts)
            call?.let { (who, me) -> CallScreen(who, me) { call = null; toaster.show(it) } }
        }
    }
    if (start != null) LaunchedEffect(start) { if (tabs.any { it.route == start }) env.tab(start) else env.go(start) }
}

private val WASHED = listOf(HomeRoute::class, HistoryRoute::class, FingerstickRoute::class, FollowedRoute::class, FollowedPersonRoute::class)
private val RISING = listOf(FingerstickRoute::class, PastFingerstickRoute::class, MealRoute::class, InsulinRoute::class, ActivityRoute::class, RecheckRoute::class, PlanRoute::class)

/** The light brand gradient at the top of the main screens, behind the status bar. */
@Composable
private fun Wash(on: Boolean) {
    val c = VoltikTheme.colors
    val alpha by animateFloatAsState(if (on) 1f else 0f, tween(260), label = "wash")
    val from = if (c.isDark) Color(0xFF14352F) else Color(0xFFDDF6EE)
    val to = if (c.isDark) Color(0xFF14293C) else Color(0xFFE1F0FC)
    Box(
        Modifier.fillMaxWidth().height(430.dp).graphicsLayer { this.alpha = alpha }
            .background(Brush.linearGradient(listOf(from, to)))
            .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to c.background)),
    )
}

/**
 * A page about one person. Opening it for someone else reuses the same page (launchSingleTop):
 * it starts again from nothing, so the values of one are never under the name of the other.
 */
@Composable
private fun AboutOne(id: String, content: @Composable (String) -> Unit) = key(id) { content(id) }

private fun androidx.navigation.NavGraphBuilder.graph() {
    // patient
    composable<HomeRoute> { HomeScreen() }
    composable<DiaryRoute> { DiaryScreen() }
    composable<HistoryRoute> { HistoryScreen() }
    composable<DoctorRoute> { DoctorScreen() }
    composable<IrisRoute> { IrisScreen() }
    composable<ProfileRoute> { ProfileScreen() }
    composable<PersonalDataRoute> { PersonalDataScreen() }
    composable<PersonalFieldRoute> { e -> PersonalFieldScreen(enumValueOf<PersonalField>(e.toRoute<PersonalFieldRoute>().field)) }
    composable<TargetRoute> { TargetScreen() }
    composable<EmergencyRoute> { EmergencyScreen() }
    composable<CaregiversRoute> { CaregiversScreen() }
    composable<DevicesRoute> { DevicesScreen() }
    composable<SensorRoute> { SensorScreen() }
    composable<SubscriptionRoute> { e -> SubscriptionScreen(e.toRoute<SubscriptionRoute>().code) }
    composable<BookRoute> { e -> e.toRoute<BookRoute>().let { BookScreen(it.pro, it.move) } }
    composable<MealRoute> { e -> val r = e.toRoute<MealRoute>(); MealScreen(LocalDate.ofEpochDay(r.epochDay), r.slot?.let { enumValueOf<MealSlot>(it) }) }
    composable<FingerstickRoute> { FingerstickScreen(LocalEnv.current.today) }
    composable<PastFingerstickRoute> { FingerstickScreen(LocalDate.ofEpochDay(it.toRoute<PastFingerstickRoute>().epochDay)) }
    composable<InsulinRoute> { e -> InsulinScreen(LocalDate.ofEpochDay(e.toRoute<InsulinRoute>().epochDay)) }
    composable<ActivityRoute> { e -> ActivityScreen(LocalDate.ofEpochDay(e.toRoute<ActivityRoute>().epochDay)) }
    composable<EditRoute> { e -> val r = e.toRoute<EditRoute>(); EditScreen(LocalDate.ofEpochDay(r.epochDay), r.kind, r.id) }
    composable<AlertsRoute> { AlertsScreen() }
    composable<RecheckRoute> { RecheckScreen() }
    composable<PlanRoute> { e -> PlanScreen(e.toRoute<PlanRoute>().high) }
    composable<WarningsRoute> { WarningsScreen() }
    composable<ReportRoute> { e -> val r = e.toRoute<ReportRoute>(); key(r.patient, r.id) { ReportScreen(r.id, r.technical, r.patient) } }
    composable<ThreadRoute> { e -> ThreadScreen(e.toRoute<ThreadRoute>().id) }
    // caregiver
    composable<FollowedRoute> { FollowedScreen() }
    composable<FollowedPersonRoute> { e -> AboutOne(e.toRoute<FollowedPersonRoute>().id) { FollowedPersonScreen(it) } }
    composable<CaregiverAlertsRoute> { CaregiverAlertsScreen() }
    composable<JoinRoute> { e -> JoinScreen(e.toRoute<JoinRoute>().code) }
    composable<PersonWarningsRoute> { e -> AboutOne(e.toRoute<PersonWarningsRoute>().id) { PersonWarningsScreen(it) } }
    // shared by every profile
    composable<LookRoute> { LookScreen() }
    composable<LanguageRoute> { LanguageScreen() }
    composable<UnitsRoute> { com.voltikhealth.app.ui.common.UnitsScreen() }
    composable<MessagesRoute> { MessagesScreen() }
    composable<SimpleProfileRoute> { SimpleProfileScreen() }
    // professional
    composable<PatientsRoute> { PatientsScreen() }
    composable<PatientFileRoute> { e -> AboutOne(e.toRoute<PatientFileRoute>().id) { PatientFileScreen(it) } }
    composable<AgendaRoute> { AgendaScreen() }
    composable<NewReportRoute> { e -> e.toRoute<NewReportRoute>().let { NewReportScreen(it.from, it.to, it.patient) } }
    composable<MoveVisitRoute> { e -> e.toRoute<MoveVisitRoute>().let { MoveVisitScreen(it.id, it.epochDay) } }
    composable<AvailabilityRoute> { AvailabilityScreen() }
}

/**
 * A pending warning or critical alert opens as a sheet over any screen ("Risco de
 * hipoglicemia"). Pushes reach the phone through Firebase; this catches the ones the
 * person has not seen yet when the app is open, and keeps asking while a sheet is open:
 * a more severe alert replaces it, and one handled elsewhere or past its time closes it
 * (nextAlertSheet). With the example data, the prototype's alert arrives by itself 15
 * seconds after entering.
 */
@Composable
private fun PatientAlerts(env: AppEnv, polls: Boolean) {
    var alert by remember { mutableStateOf<Alert?>(null) }
    var shown by env.requests::shownAlerts
    // What was on screen when Android rebuilt the app (dark mode, language, rotation) or the profile changed: it must come back.
    var openId by env.requests::openAlertId
    val scope = env.scope
    val toaster = LocalToaster.current
    val context = LocalContext.current
    val ackText = stringResource(R.string.alert_ack_toast)
    val ackShort = stringResource(R.string.alert_ack_toast_short)
    val remind = s(R.string.alert_remind)
    val reminded = s(R.string.alert_reminded)
    val exampleText = s(R.string.alert_example_end)
    val errorText = stringResource(R.string.error_offline_body)
    LaunchedEffect(env.ready.mode) {
        if (!polls) return@LaunchedEffect
        val interrupted = openId
        if (interrupted != null) shown = shown - interrupted else if (env.isDemo) delay(15_000)
        while (true) {
            // Asked also while a sheet is open: a critical low replaces a forecast warning.
            // The open sheet is read after the answer: it may have been confirmed meanwhile.
            val pending = env.repos.alerts.pending().getOrNull()?.filterNot { a ->
                a.type == "predicted_low" && !env.prefs.warnFalling || a.type == "sensor_disconnected" && !env.prefs.warnSensor
            }
            val next = nextAlertSheet(alert, pending, shown, env.clock.instant())
            if (next != null && next.id != alert?.id) shown = shown + next.id
            alert = next
            openId = next?.id
            delay(if (env.isDemo) 60_000 else 30_000)
        }
    }
    // Opened by hand from the list of alerts, it is confirmed like any other.
    // A very low glucose always stays in front of any other alert.
    val byHand = env.requests.showAlert
    val critical = com.voltikhealth.app.domain.AlertSeverity.Critical
    val open = if (byHand?.severity == critical && alert?.severity != critical) byHand else alert ?: byHand
    open?.let { a ->
        val pending = a.pending
        fun close() {
            if (byHand?.id == a.id) env.requests.showAlert = null
            if (alert?.id == a.id) { alert = null; openId = null }
            shown = shown + a.id
        }
        fun recheck() {
            val at = env.clock.instant().plusSeconds(RECHECK_MINUTES * 60)
            env.updatePrefs { it.copy(recheckAt = at.toEpochMilli()) }
            Notifications.scheduleRecheck(context, at.toEpochMilli())
        }
        /** Tells the API, and the screens underneath: the home screen shows what is still to confirm. */
        suspend fun acknowledge() = env.repos.alerts.acknowledge(a.id).onSuccess { env.changed() }.onFailure {
            toaster.show(errorText)
            // A very low glucose nobody confirmed has to come back.
            if (a.severity == critical) shown = shown - a.id
        }
        AlertSheet(
            alert = a,
            onConfirm = {
                close()
                if (pending) scope.launch {
                    val ack = acknowledge()
                    // "Volte a medir" only makes sense for a glucose alert, not a sensor one.
                    val glucose = a.type.endsWith("_low") || a.type.endsWith("_high")
                    if (ack.isSuccess && glucose) toaster.show(ackText, remind) { recheck(); toaster.show(reminded) }
                    else if (ack.isSuccess) toaster.show(ackShort)
                }
            },
            onLogCarbs = {
                close()
                if (pending) scope.launch { acknowledge() }
                env.mine(MealRoute(env.today.toEpochDay()))
            },
            onDetails = {
                close()
                if (pending) scope.launch { acknowledge() }
                env.mine(AlertsRoute)
            },
            onDismiss = {
                close()
                // Do not permanently suppress an unacknowledged critical alert if dismissed by mistake.
                if (a.severity == com.voltikhealth.app.domain.AlertSeverity.Critical) shown = shown - a.id
            },
            plan = env.planLow,
            contact = rememberContacts().firstOrNull(),
            onTreated = treated@{
                close()
                // The example ends here: it never leaves a reminder behind.
                if (a.id == DEMO_LOW) { toaster.show(exampleText); return@treated }
                if (pending) scope.launch { acknowledge() }
                recheck()
                env.mine(RecheckRoute)
            },
            onFingerstick = finger@{
                close()
                if (a.id == DEMO_LOW) { toaster.show(exampleText); return@finger }
                if (pending) scope.launch { acknowledge() }
                env.mine(FingerstickRoute)
            },
            onPlan = { close(); env.mine(PlanRoute(high = a.type == "critical_high" || a.type == "predicted_high")) },
            // Over someone else's values, "48 mg/dL" alone could be taken for theirs.
            aboutYou = env.role != Role.Patient,
        )
    }
}
