package com.voltikhealth.app.ui.root

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.R
import com.voltikhealth.app.ui.history.HistoryScreen
import com.voltikhealth.app.ui.home.HomeScreen
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.reading.AddReadingScreen
import com.voltikhealth.app.ui.settings.SettingsScreen
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.serialization.Serializable

// Screens of the signed-in app. Type-safe routes (Navigation 2.8+).
@Serializable object HomeRoute
@Serializable object HistoryRoute
@Serializable object SettingsRoute
@Serializable object AddReadingRoute

private data class Tab(val route: Any, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, R.string.tab_home, VoltikIcons.Home),
    Tab(HistoryRoute, R.string.tab_history, VoltikIcons.Chart),
    Tab(SettingsRoute, R.string.tab_profile, VoltikIcons.User),
)

/** Bottom navigation (Início, Histórico, Perfil) and the screens behind it. */
@Composable
fun MainScaffold(ready: RootState.Ready, root: RootViewModel, container: AppContainer) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val showBar = destination?.hasRoute(AddReadingRoute::class) != true
    val c = VoltikTheme.colors

    Scaffold(
        containerColor = c.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = c.surface, contentColor = c.textPrimary) {
                    tabs.forEach { tab ->
                        val selected = destination?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.label), style = VoltikTheme.type.caption) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.interactive,
                                selectedTextColor = c.interactive,
                                indicatorColor = c.inRange.bg,
                                unselectedIconColor = c.textSecondary,
                                unselectedTextColor = c.textSecondary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = HomeRoute, modifier = Modifier.padding(bottom = padding.calculateBottomPadding())) {
            composable<HomeRoute> {
                HomeScreen(ready, container, onAddReading = { nav.navigate(AddReadingRoute) }, onOpenHistory = {
                    nav.navigate(HistoryRoute) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                })
            }
            composable<HistoryRoute> { HistoryScreen(ready, container) }
            composable<SettingsRoute> { SettingsScreen(ready, root, container) }
            composable<AddReadingRoute> { AddReadingScreen(ready, container, onDone = { nav.popBackStack() }) }
        }
    }
}
