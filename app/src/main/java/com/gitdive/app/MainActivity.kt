package com.gitdive.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.gitdive.app.data.download.DownloadNotificationHelper
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.data.local.ThemeMode
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.nav.GitDiveApp
import com.gitdive.app.ui.stringsFor
import com.gitdive.app.ui.theme.GitDiveTheme

import com.gitdive.app.util.DeepLinkParser
import com.gitdive.app.util.DeepLinkTarget

class MainActivity : ComponentActivity() {

    private val openDownloadsSignal = mutableIntStateOf(0)
    private val pendingDeepLink = mutableStateOf<Pair<String, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val container = (application as GitDiveApplication).container

        setContent {
            val current by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

            RootContent(
                container = container,
                settings = current,
                openDownloadsSignal = openDownloadsSignal.intValue,
                pendingDeepLink = pendingDeepLink.value,
                onDeepLinkConsumed = { pendingDeepLink.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(DownloadNotificationHelper.EXTRA_OPEN_DOWNLOADS, false) == true) {
            intent.removeExtra(DownloadNotificationHelper.EXTRA_OPEN_DOWNLOADS)
            openDownloadsSignal.intValue++
            return
        }
        if (intent?.action == Intent.ACTION_VIEW) {
            val target = DeepLinkParser.parse(intent.data?.toString())
            if (target != null) {
                pendingDeepLink.value = when (target) {
                    is DeepLinkTarget.GitHubRepo -> target.owner to target.repo
                    is DeepLinkTarget.CodebergRepo -> "codeberg" to "${target.owner}/${target.repo}"
                }
                intent.data = null
            }
        }
    }
}

@Composable
private fun RootContent(
    container: AppContainer,
    settings: AppSettings,
    openDownloadsSignal: Int,
    pendingDeepLink: Pair<String, String>?,
    onDeepLinkConsumed: () -> Unit
) {
    val strings = stringsFor(settings.language)
    val dark = when (settings.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val view = LocalView.current
    LaunchedEffect(dark) {
        val window = (view.context as? ComponentActivity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale * (settings.fontScalePercent.coerceIn(90, 120) / 100f)
    )

    GitDiveTheme(
        mode = settings.theme,
        accentPalette = settings.accentPalette,
        language = settings.language
    ) {
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalAppLanguage provides settings.language,
            LocalDensity provides scaledDensity,
            LocalLayoutDirection provides if (settings.language == AppLanguage.ARABIC) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                GitDiveApp(
                    container = container,
                    settings = settings,
                    openDownloadsSignal = openDownloadsSignal,
                    pendingDeepLink = pendingDeepLink,
                    onDeepLinkConsumed = onDeepLinkConsumed
                )
            }
        }
    }
}
