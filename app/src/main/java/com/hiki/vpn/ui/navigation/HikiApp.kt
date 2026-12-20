package com.hiki.vpn.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hiki.vpn.di.AppContainer
import com.hiki.vpn.ui.addserver.AddServerScreen
import com.hiki.vpn.ui.addserver.AddServerViewModel
import com.hiki.vpn.ui.hikiViewModel
import com.hiki.vpn.ui.home.HomeScreen
import com.hiki.vpn.ui.home.HomeViewModel
import com.hiki.vpn.ui.servers.ServersScreen
import com.hiki.vpn.ui.servers.ServersViewModel
import com.hiki.vpn.ui.settings.SettingsScreen
import com.hiki.vpn.ui.settings.SettingsViewModel
import com.hiki.vpn.ui.subscriptions.SubscriptionsScreen
import com.hiki.vpn.ui.subscriptions.SubscriptionsViewModel

object HikiRoutes {
    const val HOME = "home"
    const val SERVERS = "servers"
    const val SUBSCRIPTIONS = "subscriptions"
    const val SETTINGS = "settings"
    const val ADD_SERVER = "server?profileId={profileId}"

    fun addServer(profileId: Long? = null): String = "server?profileId=${profileId ?: -1L}"

    val topLevel: Set<String> = setOf(HOME, SERVERS, SUBSCRIPTIONS, SETTINGS)
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(HikiRoutes.HOME, "Главная", Icons.Rounded.Home),
    TopLevelDestination(HikiRoutes.SERVERS, "Серверы", Icons.Rounded.Storage),
    TopLevelDestination(HikiRoutes.SUBSCRIPTIONS, "Подписки", Icons.Rounded.Sync),
    TopLevelDestination(HikiRoutes.SETTINGS, "Настройки", Icons.Rounded.Settings),
)

@Composable
fun HikiApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevel = currentRoute == null || currentRoute in HikiRoutes.topLevel

    val navigateToTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail && isTopLevel) {
                    HikiNavigationBar(currentRoute, navigateToTopLevel)
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && isTopLevel) {
                    HikiNavigationRail(currentRoute, navigateToTopLevel)
                }
                NavHost(
                    navController = navController,
                    startDestination = HikiRoutes.HOME,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    composable(HikiRoutes.HOME) {
                        val viewModel: HomeViewModel = hikiViewModel {
                            HomeViewModel(
                                serverRepository = AppContainer.serverRepository,
                                vpnController = AppContainer.vpnController,
                            )
                        }
                        HomeScreen(
                            viewModel = viewModel,
                            onOpenServers = { navigateToTopLevel(HikiRoutes.SERVERS) },
                        )
                    }

                    composable(HikiRoutes.SERVERS) {
                        val viewModel: ServersViewModel = hikiViewModel {
                            ServersViewModel(AppContainer.serverRepository)
                        }
                        val openAdd: () -> Unit = { navController.navigate(HikiRoutes.addServer()) }
                        ServersScreen(
                            viewModel = viewModel,
                            onAddServer = openAdd,
                            onEditServer = { id -> navController.navigate(HikiRoutes.addServer(id)) },
                        )
                    }

                    composable(HikiRoutes.SUBSCRIPTIONS) {
                        val viewModel: SubscriptionsViewModel = hikiViewModel {
                            SubscriptionsViewModel(
                                subscriptionRepository = AppContainer.subscriptionRepository,
                                serverRepository = AppContainer.serverRepository,
                            )
                        }
                        SubscriptionsScreen(viewModel)
                    }

                    composable(HikiRoutes.SETTINGS) {
                        val viewModel: SettingsViewModel = hikiViewModel {
                            SettingsViewModel(AppContainer.settingsRepository)
                        }
                        SettingsScreen(viewModel)
                    }

                    composable(
                        route = HikiRoutes.ADD_SERVER,
                        arguments = listOf(
                            navArgument("profileId") {
                                type = NavType.LongType
                                defaultValue = -1L
                            },
                        ),
                    ) { entry ->
                        val profileId = entry.arguments?.getLong("profileId") ?: -1L
                        val viewModel: AddServerViewModel = hikiViewModel(key = "add-server-$profileId") {
                            AddServerViewModel(
                                profileId = profileId,
                                serverRepository = AppContainer.serverRepository,
                                parserRegistry = AppContainer.linkParserRegistry,
                            )
                        }
                        AddServerScreen(
                            viewModel = viewModel,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navigateToTopLevel(HikiRoutes.SERVERS)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HikiNavigationBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        topLevelDestinations.forEach { destination ->
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = { onNavigate(destination.route) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.label,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun HikiNavigationRail(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        header = {
            Text(
                text = "H",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
        },
    ) {
        topLevelDestinations.forEach { destination ->
            NavigationRailItem(
                selected = currentRoute == destination.route,
                onClick = { onNavigate(destination.route) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.label,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
