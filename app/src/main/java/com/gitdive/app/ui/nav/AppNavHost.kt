package com.gitdive.app.ui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gitdive.app.AppContainer
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.data.local.db.DownloadStatusCode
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
fun GitDiveApp(
    container: AppContainer,
    settings: AppSettings,
    openDownloadsSignal: Int = 0
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val downloads by container.downloads.records.collectAsState(initial = emptyList())

    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0) {
            navController.navigateTop(Routes.DOWNLOADS)
        }
    }

    val activeDownloadCount = downloads.count {
        it.status == DownloadStatusCode.QUEUED ||
            it.status == DownloadStatusCode.RUNNING ||
            it.status == DownloadStatusCode.VERIFYING
    }
    val hasVerifiedDownloads = downloads.any { it.status == DownloadStatusCode.VERIFIED }

    val selectedIndex = when {
        currentRoute == Routes.HOME -> 0
        currentRoute?.startsWith("discover") == true -> 1
        currentRoute == Routes.DOWNLOADS -> 2
        currentRoute == Routes.LIBRARY -> 3
        else -> -1
    }
    val showBottomBar = selectedIndex >= 0

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                GitDiveFloatingNavBar(
                    selectedIndex = selectedIndex,
                    activeDownloadCount = activeDownloadCount,
                    hasVerifiedDownloads = hasVerifiedDownloads,
                    onSelectHome = { navController.navigateTop(Routes.HOME) },
                    onSelectDiscover = { navController.navigateTop(Routes.discover(null)) },
                    onSelectDownloads = { navController.navigateTop(Routes.DOWNLOADS) },
                    onSelectLibrary = { navController.navigateTop(Routes.LIBRARY) }
                )
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(animationSpec = tween(220)) },
            exitTransition = { fadeOut(animationSpec = tween(160)) },
            popEnterTransition = { fadeIn(animationSpec = tween(200)) },
            popExitTransition = { fadeOut(animationSpec = tween(160)) }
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

            composable(
                route = Routes.SEARCH,
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Up, tween(240)) + fadeIn(tween(220))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Down, tween(220)) + fadeOut(tween(180))
                }
            ) {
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

            composable(
                route = Routes.SETTINGS,
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(240)) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(220)) + fadeOut(tween(180))
                }
            ) {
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
                ),
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(240)) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(220)) + fadeOut(tween(180))
                }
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

private fun NavHostController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
