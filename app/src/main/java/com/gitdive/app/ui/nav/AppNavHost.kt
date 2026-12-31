package com.gitdive.app.ui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
import android.net.Uri
import com.gitdive.app.ui.screens.issues.IssuesScreen
import com.gitdive.app.ui.screens.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover?cat={cat}"
    const val SEARCH = "search"
    const val DOWNLOADS = "downloads"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val REPO = "repo/{owner}/{name}"
    const val ISSUES = "issues/{owner}/{name}"

    fun discover(cat: String? = null) = if (cat.isNullOrBlank()) "discover?cat=" else "discover?cat=${Uri.encode(cat)}"
    fun repo(owner: String, name: String) = "repo/${Uri.encode(owner)}/${Uri.encode(name)}"
    fun issues(owner: String, name: String) = "issues/${Uri.encode(owner)}/${Uri.encode(name)}"

    val topLevel = setOf(HOME, "discover", DOWNLOADS, LIBRARY)
}

@Composable
fun GitDiveApp(
    container: AppContainer,
    settings: AppSettings,
    openDownloadsSignal: Int = 0,
    pendingDeepLink: Pair<String, String>? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Only the two values the nav bar shows are derived here, so a download progress tick no
    // longer recomposes the whole app shell (Scaffold + NavHost) on every byte written.
    val downloadBadges by remember(container) {
        container.downloads.records
            .map { records ->
                DownloadBadges(
                    active = records.count {
                        it.status == DownloadStatusCode.QUEUED ||
                            it.status == DownloadStatusCode.RUNNING ||
                            it.status == DownloadStatusCode.VERIFYING
                    },
                    hasVerified = records.any { it.status == DownloadStatusCode.VERIFIED }
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = DownloadBadges.NONE)
    var homeScrollToTopSignal by remember { mutableIntStateOf(0) }

    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0) {
            navController.navigateTop(Routes.DOWNLOADS)
        }
    }

    LaunchedEffect(pendingDeepLink) {
        if (pendingDeepLink != null) {
            navController.navigateSingle(Routes.repo(pendingDeepLink.first, pendingDeepLink.second))
            onDeepLinkConsumed()
        }
    }

    val activeDownloadCount = downloadBadges.active
    val hasVerifiedDownloads = downloadBadges.hasVerified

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
                    onSelectHome = {
                        if (navController.currentDestination?.route == Routes.HOME) {
                            homeScrollToTopSignal++
                        } else {
                            navController.navigateHome()
                        }
                    },
                    onSelectDiscover = {
                        if (navController.currentDestination?.route?.startsWith("discover") != true) {
                            navController.navigateTop(Routes.discover(null))
                        }
                    },
                    onSelectDownloads = {
                        if (navController.currentDestination?.route != Routes.DOWNLOADS) {
                            navController.navigateTop(Routes.DOWNLOADS)
                        }
                    },
                    onSelectLibrary = {
                        if (navController.currentDestination?.route != Routes.LIBRARY) {
                            navController.navigateTop(Routes.LIBRARY)
                        }
                    }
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
                    scrollToTopSignal = homeScrollToTopSignal,
                    onOpenSearch = { navController.navigateSingle(Routes.SEARCH) },
                    onOpenDiscover = { cat -> navController.navigateSingle(Routes.discover(cat)) },
                    onOpenSettings = { navController.navigateSingle(Routes.SETTINGS) },
                    onOpenRepo = { owner, name -> navController.navigateSingle(Routes.repo(owner, name)) }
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
                    onOpenRepo = { owner, name -> navController.navigateSingle(Routes.repo(owner, name)) }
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
                    onBack = { navController.popBackStack() },
                    onOpenRepo = { owner, name -> navController.navigateSingle(Routes.repo(owner, name)) }
                )
            }

            composable(Routes.DOWNLOADS) {
                DownloadsScreen(container = container)
            }

            composable(Routes.LIBRARY) {
                LibraryScreen(
                    container = container,
                    onOpenDiscover = { navController.navigateTop(Routes.discover(null)) },
                    onOpenRepo = { owner, name -> navController.navigateSingle(Routes.repo(owner, name)) }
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
                val owner = Uri.decode(entry.arguments?.getString("owner").orEmpty())
                val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                RepoDetailScreen(
                    container = container,
                    owner = owner,
                    repo = name,
                    onBack = { navController.popBackStack() },
                    onOpenIssues = { issueOwner, issueRepo ->
                        navController.navigateSingle(Routes.issues(issueOwner, issueRepo))
                    }
                )
            }

            composable(
                route = Routes.ISSUES,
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
                val owner = Uri.decode(entry.arguments?.getString("owner").orEmpty())
                val name = Uri.decode(entry.arguments?.getString("name").orEmpty())
                IssuesScreen(
                    container = container,
                    owner = owner,
                    repo = name,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

internal fun NavHostController.navigateHome() {
    val popped = popBackStack(Routes.HOME, inclusive = false)
    if (!popped) {
        navigate(Routes.HOME) {
            popUpTo(graph.findStartDestination().id) { inclusive = false }
            launchSingleTop = true
        }
    }
}

internal fun NavHostController.navigateSingle(route: String) {
    navigate(route) {
        launchSingleTop = true
    }
}

private fun NavHostController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Immutable badge values for the bottom bar, derived once per download-records change. */
@Immutable
private data class DownloadBadges(val active: Int, val hasVerified: Boolean) {
    companion object {
        val NONE = DownloadBadges(active = 0, hasVerified = false)
    }
}
