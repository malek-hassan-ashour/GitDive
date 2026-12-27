package com.gitdive.app.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.gitdive.app.AppContainer
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.screens.discover.DiscoverScreen
import com.gitdive.app.ui.screens.downloads.DownloadsScreen
import com.gitdive.app.ui.screens.home.HomeScreen
import com.gitdive.app.ui.screens.library.LibraryScreen
import com.gitdive.app.ui.screens.repo.RepoDetailScreen
import com.gitdive.app.ui.screens.search.SearchScreen
import com.gitdive.app.ui.screens.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover?cat={cat}"
    const val SEARCH = "search"
    const val DOWNLOADS = "downloads"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val REPO = "repo/{owner}/{name}"

    fun discover(cat: String? = null) = if (cat.isNullOrBlank()) "discover?cat=" else "discover?cat=$cat"
    fun repo(owner: String, name: String) = "repo/$owner/$name"

    val topLevel = setOf(HOME, "discover", DOWNLOADS, LIBRARY)
}

@Composable
fun GitDiveApp(container: AppContainer, settings: AppSettings) {
    val navController = rememberNavController()
    val strings = LocalAppStrings.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showBottomBar = currentRoute == Routes.HOME ||
            currentRoute == Routes.DOWNLOADS ||
            currentRoute == Routes.LIBRARY ||
            currentRoute?.startsWith("discover") == true

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = { navController.navigateTop(Routes.HOME) },
                        icon = { Icon(Icons.Rounded.Home, contentDescription = strings.navHome) },
                        label = { Text(strings.navHome, fontWeight = FontWeight.SemiBold) },
                        colors = navItemColors()
                    )
                    NavigationBarItem(
                        selected = currentRoute?.startsWith("discover") == true,
                        onClick = { navController.navigateTop(Routes.discover(null)) },
                        icon = { Icon(Icons.Rounded.Explore, contentDescription = strings.navDiscover) },
                        label = { Text(strings.navDiscover, fontWeight = FontWeight.SemiBold) },
                        colors = navItemColors()
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.DOWNLOADS,
                        onClick = { navController.navigateTop(Routes.DOWNLOADS) },
                        icon = { Icon(Icons.Rounded.Download, contentDescription = strings.navDownloads) },
                        label = { Text(strings.navDownloads, fontWeight = FontWeight.SemiBold) },
                        colors = navItemColors()
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.LIBRARY,
                        onClick = { navController.navigateTop(Routes.LIBRARY) },
                        icon = { Icon(Icons.Rounded.LibraryBooks, contentDescription = strings.navLibrary) },
                        label = { Text(strings.navLibrary, fontWeight = FontWeight.SemiBold) },
                        colors = navItemColors()
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    container = container,
                    onOpenSearch = { navController.navigate(Routes.SEARCH) },
                    onOpenDiscover = { cat -> navController.navigate(Routes.discover(cat)) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenRepo = { owner, name -> navController.navigate(Routes.repo(owner, name)) }
                )
            }

            composable(
                route = Routes.DISCOVER,
                arguments = listOf(navArgument("cat") {
                    type = NavType.StringType
                    defaultValue = ""
                })
            ) { entry ->
                val cat = entry.arguments?.getString("cat")
                DiscoverScreen(
                    container = container,
                    initialCategory = cat?.takeIf { it.isNotBlank() },
                    onOpenRepo = { owner, name -> navController.navigate(Routes.repo(owner, name)) }
                )
            }

            composable(Routes.SEARCH) {
                SearchScreen(
                    container = container,
                    onOpenRepo = { owner, name -> navController.navigate(Routes.repo(owner, name)) }
                )
            }

            composable(Routes.DOWNLOADS) {
                DownloadsScreen(container = container)
            }

            composable(Routes.LIBRARY) {
                LibraryScreen(
                    container = container,
                    onOpenDiscover = { navController.navigate(Routes.discover(null)) },
                    onOpenRepo = { owner, name -> navController.navigate(Routes.repo(owner, name)) }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    container = container,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.REPO,
                arguments = listOf(
                    navArgument("owner") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType }
                )
            ) { entry ->
                val owner = entry.arguments?.getString("owner").orEmpty()
                val name = entry.arguments?.getString("name").orEmpty()
                RepoDetailScreen(
                    container = container,
                    owner = owner,
                    repo = name,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun navItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer
)

private fun NavHostController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
