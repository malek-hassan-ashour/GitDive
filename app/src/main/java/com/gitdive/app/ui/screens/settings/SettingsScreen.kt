package com.gitdive.app.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Copyright
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.BuildConfig
import com.gitdive.app.data.download.InstallMethod
import com.gitdive.app.data.download.SilentInstaller
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.data.local.StorageLocation
import com.gitdive.app.data.local.ThemeMode
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import com.gitdive.app.ui.AppStrings
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.BackButton
import com.gitdive.app.ui.components.GitDiveLogo
import com.gitdive.app.ui.components.appCardBorder
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.Green
import com.gitdive.app.ui.theme.GreenDarkBg
import com.gitdive.app.ui.theme.GreenDarkFg
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.ui.theme.JetBrainsMonoFontFamily
import com.gitdive.app.ui.theme.LocalIsDarkTheme
import com.gitdive.app.ui.theme.accentSwatchColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class SettingsPage {
    HUB,
    APPEARANCE,
    LANGUAGE,
    NETWORK,
    DOWNLOADS,
    DATA,
    ABOUT
}

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container) })
    val settings by vm.settings.collectAsState()
    val tokenField by vm.tokenField.collectAsState()
    val cloudIndexUrlField by vm.cloudIndexUrlField.collectAsState()
    val syncGistIdField by vm.syncGistIdField.collectAsState()
    val cacheCount by vm.cacheCount.collectAsState()
    val savedTick by vm.savedTick.collectAsState()
    val shizukuAvailable by vm.shizukuAvailable.collectAsState()
    val shizukuGranted by vm.shizukuGranted.collectAsState()
    val rootAvailable by vm.rootAvailable.collectAsState()
    val cloudIndexLoading by vm.cloudIndexLoading.collectAsState()
    val syncBusy by vm.syncBusy.collectAsState()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tokenInvalid by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableStateOf(false) }
    var historyCleared by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = vm.exportLibraryJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, strings.exportDone, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, strings.errorGeneric, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Empty file")
                vm.importLibraryJson(text)
            }.onSuccess { result ->
                Toast.makeText(
                    context,
                    strings.importDone.format(result.favoritesImported, result.collectionsImported),
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure {
                Toast.makeText(context, strings.importFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val obtainiumExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = vm.exportObtainiumJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, strings.obtainiumExportDone, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, strings.errorGeneric, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val obtainiumImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Empty file")
                vm.importObtainiumJson(text)
            }.onSuccess { count ->
                Toast.makeText(
                    context,
                    strings.obtainiumImportDone.format(count),
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure {
                Toast.makeText(context, strings.importFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(savedTick) {
        if (savedTick) {
            delay(1500)
            vm.savedTick.value = false
        }
    }
    LaunchedEffect(cacheCleared) {
        if (cacheCleared) {
            delay(1500)
            cacheCleared = false
        }
    }
    LaunchedEffect(historyCleared) {
        if (historyCleared) {
            delay(1500)
            historyCleared = false
        }
    }

    SettingsScreenContent(
        settings = settings ?: AppSettings(),
        tokenField = tokenField,
        cloudIndexUrlField = cloudIndexUrlField,
        syncGistIdField = syncGistIdField,
        tokenInvalid = tokenInvalid,
        savedTick = savedTick,
        cacheCount = cacheCount,
        apiCalls = container.repository.callsThisHour(),
        cacheCleared = cacheCleared,
        historyCleared = historyCleared,
        shizukuAvailable = shizukuAvailable,
        shizukuGranted = shizukuGranted,
        rootAvailable = rootAvailable,
        cloudIndexLoading = cloudIndexLoading,
        syncBusy = syncBusy,
        onBack = onBack,
        onThemeChange = { vm.setTheme(it) },
        onAccentChange = { vm.setAccentPalette(it) },
        onFontScaleChange = { vm.setFontScalePercent(it) },
        onLanguageChange = { vm.setLanguage(it) },
        onTokenChange = {
            tokenInvalid = false
            vm.tokenField.value = it
        },
        onSaveToken = {
            tokenInvalid = !vm.saveToken(tokenField)
        },
        onCloudIndexUrlChange = { vm.cloudIndexUrlField.value = it },
        onSaveCloudIndex = {
            vm.saveAndLoadCloudIndex(cloudIndexUrlField) { result ->
                result.onSuccess { count ->
                    if (cloudIndexUrlField.isNotBlank()) {
                        Toast.makeText(context, strings.cloudIndexLoaded.format(count), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, strings.actionSaved, Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    Toast.makeText(context, strings.cloudIndexInvalidUrl, Toast.LENGTH_SHORT).show()
                }
            }
        },
        onClearCache = {
            vm.clearCache()
            cacheCleared = true
        },
        onWifiOnlyChange = { vm.setWifiOnly(it) },
        onVerifyChecksumsChange = { vm.setVerifyChecksums(it) },
        onAutoUpdateCheckChange = { vm.setAutoUpdateCheck(it) },
        onInstallMethodChange = { vm.setInstallMethod(it) },
        onRequestShizuku = {
            SilentInstaller.requestShizukuPermission()
            vm.refreshInstallerCapabilities()
        },
        onStorageChange = { vm.setStorageLocation(it) },
        onClearHistory = { vm.clearHistory { historyCleared = true } },
        onExportLibrary = { exportLauncher.launch("gitdive-library.json") },
        onImportLibrary = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
        onExportObtainium = { obtainiumExportLauncher.launch("gitdive-obtainium.json") },
        onImportObtainium = { obtainiumImportLauncher.launch(arrayOf("application/json", "text/plain")) },
        onSyncGistIdChange = { vm.syncGistIdField.value = it },
        onSyncPush = {
            if ((settings?.token).isNullOrBlank()) {
                Toast.makeText(context, strings.syncNeedsToken, Toast.LENGTH_SHORT).show()
            } else {
                vm.pushToSecretGist { res ->
                    res.onSuccess {
                        Toast.makeText(context, strings.syncPushDone, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, strings.syncFailed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        onSyncPull = {
            vm.pullFromSecretGist(syncGistIdField) { res ->
                res.onSuccess { imported ->
                    val total = imported.favoritesImported + imported.collectionsImported
                    Toast.makeText(context, strings.syncPullDone.format(total), Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, strings.syncFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    )
}

@Composable
fun SettingsScreenContent(
    settings: AppSettings,
    tokenField: String,
    cloudIndexUrlField: String = "",
    syncGistIdField: String = "",
    tokenInvalid: Boolean,
    savedTick: Boolean,
    cacheCount: Int,
    apiCalls: Int,
    cacheCleared: Boolean,
    historyCleared: Boolean,
    shizukuAvailable: Boolean = false,
    shizukuGranted: Boolean = false,
    rootAvailable: Boolean = false,
    cloudIndexLoading: Boolean = false,
    syncBusy: Boolean = false,
    initialPage: SettingsPage = SettingsPage.HUB,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onFontScaleChange: (Int) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onTokenChange: (String) -> Unit,
    onSaveToken: () -> Unit,
    onCloudIndexUrlChange: (String) -> Unit = {},
    onSaveCloudIndex: () -> Unit = {},
    onClearCache: () -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onVerifyChecksumsChange: (Boolean) -> Unit,
    onAutoUpdateCheckChange: (Boolean) -> Unit = {},
    onInstallMethodChange: (InstallMethod) -> Unit = {},
    onRequestShizuku: () -> Unit = {},
    onStorageChange: (StorageLocation) -> Unit,
    onClearHistory: () -> Unit,
    onExportLibrary: () -> Unit,
    onImportLibrary: () -> Unit,
    onExportObtainium: () -> Unit = {},
    onImportObtainium: () -> Unit = {},
    onSyncGistIdChange: (String) -> Unit = {},
    onSyncPush: () -> Unit = {},
    onSyncPull: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var currentPage by rememberSaveable { mutableStateOf(initialPage) }

    BackHandler(enabled = currentPage != SettingsPage.HUB) {
        currentPage = SettingsPage.HUB
    }

    val headerTitle = when (currentPage) {
        SettingsPage.HUB -> strings.settings
        SettingsPage.APPEARANCE -> strings.sectionAppearance
        SettingsPage.LANGUAGE -> strings.sectionLanguage
        SettingsPage.NETWORK -> strings.sectionNetwork
        SettingsPage.DOWNLOADS -> strings.sectionDownloads
        SettingsPage.DATA -> strings.sectionData
        SettingsPage.ABOUT -> strings.about
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(
                    onBack = {
                        if (currentPage == SettingsPage.HUB) onBack()
                        else currentPage = SettingsPage.HUB
                    }
                )
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))

        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                val forward = targetState != SettingsPage.HUB
                val dir = if (forward) 1 else -1
                val rtlFactor = if (isRtl) -1 else 1
                (slideInHorizontally { width -> width / 4 * dir * rtlFactor } + fadeIn())
                    .togetherWith(slideOutHorizontally { width -> -width / 4 * dir * rtlFactor } + fadeOut())
            },
            label = "settings_page_transition",
            modifier = Modifier.fillMaxSize()
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (page) {
                    SettingsPage.HUB -> SettingsHubPage(
                        settings = settings,
                        cacheCount = cacheCount,
                        apiCalls = apiCalls,
                        strings = strings,
                        onOpenPage = { currentPage = it }
                    )
                    SettingsPage.APPEARANCE -> AppearancePage(
                        settings = settings,
                        strings = strings,
                        onThemeChange = onThemeChange,
                        onAccentChange = onAccentChange,
                        onFontScaleChange = onFontScaleChange
                    )
                    SettingsPage.LANGUAGE -> LanguagePage(
                        settings = settings,
                        onLanguageChange = onLanguageChange
                    )
                    SettingsPage.NETWORK -> NetworkPage(
                        tokenField = tokenField,
                        cloudIndexUrlField = cloudIndexUrlField,
                        cloudIndexLoading = cloudIndexLoading,
                        tokenInvalid = tokenInvalid,
                        savedTick = savedTick,
                        cacheCount = cacheCount,
                        apiCalls = apiCalls,
                        cacheCleared = cacheCleared,
                        strings = strings,
                        onTokenChange = onTokenChange,
                        onSaveToken = onSaveToken,
                        onCloudIndexUrlChange = onCloudIndexUrlChange,
                        onSaveCloudIndex = onSaveCloudIndex,
                        onClearCache = onClearCache
                    )
                    SettingsPage.DOWNLOADS -> DownloadsSettingsPage(
                        settings = settings,
                        shizukuAvailable = shizukuAvailable,
                        shizukuGranted = shizukuGranted,
                        rootAvailable = rootAvailable,
                        strings = strings,
                        onWifiOnlyChange = onWifiOnlyChange,
                        onVerifyChecksumsChange = onVerifyChecksumsChange,
                        onAutoUpdateCheckChange = onAutoUpdateCheckChange,
                        onInstallMethodChange = onInstallMethodChange,
                        onRequestShizuku = onRequestShizuku,
                        onStorageChange = onStorageChange
                    )
                    SettingsPage.DATA -> DataPage(
                        historyCleared = historyCleared,
                        syncGistIdField = syncGistIdField,
                        syncBusy = syncBusy,
                        strings = strings,
                        onClearHistory = onClearHistory,
                        onExportLibrary = onExportLibrary,
                        onImportLibrary = onImportLibrary,
                        onExportObtainium = onExportObtainium,
                        onImportObtainium = onImportObtainium,
                        onSyncGistIdChange = onSyncGistIdChange,
                        onSyncPush = onSyncPush,
                        onSyncPull = onSyncPull
                    )
                    SettingsPage.ABOUT -> AboutPage(strings = strings)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/* -------------------- Hub -------------------- */

@Composable
private fun SettingsHubPage(
    settings: AppSettings,
    cacheCount: Int,
    apiCalls: Int,
    strings: AppStrings,
    onOpenPage: (SettingsPage) -> Unit
) {
    val themeSummary = when (settings.theme) {
        ThemeMode.SYSTEM -> strings.themeSystem
        ThemeMode.LIGHT -> strings.themeLight
        ThemeMode.DARK -> strings.themeDark
    }
    val accentSummary = when (settings.accentPalette) {
        AccentPalette.OCEAN -> strings.accentOcean
        AccentPalette.EMERALD -> strings.accentEmerald
        AccentPalette.INDIGO -> strings.accentIndigo
        AccentPalette.AMBER -> strings.accentAmber
        AccentPalette.ROSE -> strings.accentRose
    }
    val langSummary = if (settings.language == AppLanguage.ARABIC) "العربية" else "English"
    val downloadsSummary = buildList {
        if (settings.wifiOnlyDownloads) add(strings.wifiOnlyTitle)
        if (settings.verifyChecksums) add("SHA-256")
        add(if (settings.storageLocation == StorageLocation.PUBLIC_DOWNLOADS) strings.storagePublic else strings.storagePrivate)
    }.joinToString(" • ")

    // Compact profile-style brand banner
    AppCard(shape = RoundedCornerShape(20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GitDiveLogo(Modifier.size(46.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "GitDive",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }

    Spacer(Modifier.height(2.dp))

    SettingsCategoryRow(
        icon = Icons.Rounded.Palette,
        iconTint = Color(0xFF6366F1),
        title = strings.sectionAppearance,
        subtitle = "$themeSummary • $accentSummary • ${settings.fontScalePercent}%",
        testTag = "settings_tab_appearance",
        onClick = { onOpenPage(SettingsPage.APPEARANCE) }
    )
    SettingsCategoryRow(
        icon = Icons.Rounded.Language,
        iconTint = Color(0xFF0891B2),
        title = strings.sectionLanguage,
        subtitle = langSummary,
        testTag = "settings_tab_language",
        onClick = { onOpenPage(SettingsPage.LANGUAGE) }
    )
    SettingsCategoryRow(
        icon = Icons.Rounded.Wifi,
        iconTint = Color(0xFF2563EB),
        title = strings.sectionNetwork,
        subtitle = "${strings.cacheEntries}: $cacheCount • ${strings.apiCalls}: $apiCalls",
        testTag = "settings_tab_network",
        onClick = { onOpenPage(SettingsPage.NETWORK) }
    )
    SettingsCategoryRow(
        icon = Icons.Rounded.Download,
        iconTint = Color(0xFF16A34A),
        title = strings.sectionDownloads,
        subtitle = downloadsSummary,
        testTag = "settings_tab_downloads",
        onClick = { onOpenPage(SettingsPage.DOWNLOADS) }
    )
    SettingsCategoryRow(
        icon = Icons.Rounded.Storage,
        iconTint = Color(0xFFD97706),
        title = strings.sectionData,
        subtitle = "${strings.exportLibrary} • ${strings.importLibrary}",
        testTag = "settings_tab_data",
        onClick = { onOpenPage(SettingsPage.DATA) }
    )
    SettingsCategoryRow(
        icon = Icons.Rounded.Info,
        iconTint = Color(0xFF64748B),
        title = strings.about,
        subtitle = "${strings.version} ${BuildConfig.VERSION_NAME}",
        testTag = "settings_tab_about",
        onClick = { onOpenPage(SettingsPage.ABOUT) }
    )
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconTint.copy(alpha = 0.13f))
                    .border(1.dp, iconTint.copy(alpha = 0.2f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/* -------------------- Dedicated Sub-pages -------------------- */

@Composable
private fun AppearancePage(
    settings: AppSettings,
    strings: AppStrings,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onFontScaleChange: (Int) -> Unit
) {
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                text = strings.theme,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            ThemeOption(
                title = strings.themeSystem,
                icon = Icons.Rounded.Tune,
                selected = settings.theme == ThemeMode.SYSTEM
            ) { onThemeChange(ThemeMode.SYSTEM) }
            ThemeOption(
                title = strings.themeLight,
                icon = Icons.Rounded.LightMode,
                selected = settings.theme == ThemeMode.LIGHT
            ) { onThemeChange(ThemeMode.LIGHT) }
            ThemeOption(
                title = strings.themeDark,
                icon = Icons.Rounded.DarkMode,
                selected = settings.theme == ThemeMode.DARK
            ) { onThemeChange(ThemeMode.DARK) }
        }
    }

    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = strings.accentPalette,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentPalette.entries.forEach { palette ->
                    val color = accentSwatchColor(palette)
                    val selected = settings.accentPalette == palette
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onAccentChange(palette) }
                            .testTag("accent_${palette.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (selected) Modifier.border(
                                        3.dp,
                                        MaterialTheme.colorScheme.onSurface,
                                        CircleShape
                                    ) else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.textScale,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${settings.fontScalePercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Slider(
                value = settings.fontScalePercent.toFloat(),
                onValueChange = { onFontScaleChange(it.roundToInt().coerceIn(90, 120)) },
                valueRange = 90f..120f,
                steps = 5,
                modifier = Modifier.testTag("font_scale_slider")
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = strings.heroTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = strings.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguagePage(
    settings: AppSettings,
    onLanguageChange: (AppLanguage) -> Unit
) {
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageOptionCard(
                label = "العربية",
                subtitle = "RTL",
                selected = settings.language == AppLanguage.ARABIC,
                testTag = "lang_arabic",
                onClick = { onLanguageChange(AppLanguage.ARABIC) }
            )
            LanguageOptionCard(
                label = "English",
                subtitle = "LTR",
                selected = settings.language == AppLanguage.ENGLISH,
                testTag = "lang_english",
                onClick = { onLanguageChange(AppLanguage.ENGLISH) }
            )
        }
    }
}

@Composable
private fun LanguageOptionCard(
    label: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        else appCardBorder(alpha = 0.5f),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NetworkPage(
    tokenField: String,
    cloudIndexUrlField: String,
    cloudIndexLoading: Boolean,
    tokenInvalid: Boolean,
    savedTick: Boolean,
    cacheCount: Int,
    apiCalls: Int,
    cacheCleared: Boolean,
    strings: AppStrings,
    onTokenChange: (String) -> Unit,
    onSaveToken: () -> Unit,
    onCloudIndexUrlChange: (String) -> Unit,
    onSaveCloudIndex: () -> Unit,
    onClearCache: () -> Unit
) {
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = strings.cloudIndexTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.cloudIndexDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = cloudIndexUrlField,
                onValueChange = onCloudIndexUrlChange,
                placeholder = { Text(strings.cloudIndexUrlHint) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_index_url_input")
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onSaveCloudIndex,
                enabled = !cloudIndexLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_cloud_index_button")
            ) {
                if (cloudIndexLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(strings.actionSave, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = strings.tokenTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.tokenBody,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = tokenField,
                onValueChange = onTokenChange,
                placeholder = { Text(strings.tokenHint) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.VpnKey,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                isError = tokenInvalid,
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("token_input")
            )
            if (tokenInvalid) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.tokenInvalid,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_token_button"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary,
                onClick = onSaveToken
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = if (savedTick) strings.actionSaved else strings.actionSave,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    AppCard(shape = RoundedCornerShape(18.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.cacheEntries}: $cacheCount",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${strings.apiCalls}: $apiCalls",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (cacheCleared) {
                Text(
                    text = strings.cacheCleared,
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = onClearCache,
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.clearCache,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsSettingsPage(
    settings: AppSettings,
    shizukuAvailable: Boolean,
    shizukuGranted: Boolean,
    rootAvailable: Boolean,
    strings: AppStrings,
    onWifiOnlyChange: (Boolean) -> Unit,
    onVerifyChecksumsChange: (Boolean) -> Unit,
    onAutoUpdateCheckChange: (Boolean) -> Unit,
    onInstallMethodChange: (InstallMethod) -> Unit,
    onRequestShizuku: () -> Unit,
    onStorageChange: (StorageLocation) -> Unit
) {
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            ToggleRow(
                title = strings.wifiOnlyTitle,
                subtitle = strings.wifiOnlyBody,
                checked = settings.wifiOnlyDownloads,
                onCheckedChange = onWifiOnlyChange,
                testTag = "wifi_only_switch"
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
            ToggleRow(
                title = strings.verifyChecksumsTitle,
                subtitle = strings.verifyChecksumsBody,
                checked = settings.verifyChecksums,
                onCheckedChange = onVerifyChecksumsChange,
                testTag = "verify_checksums_switch"
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
            ToggleRow(
                title = strings.autoUpdateCheckTitle,
                subtitle = strings.autoUpdateCheckDesc,
                checked = settings.autoUpdateCheck,
                onCheckedChange = onAutoUpdateCheckChange,
                testTag = "auto_update_check_switch"
            )
        }
    }

    // Silent Installer Method Selector (System / Shizuku / Root)
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = strings.installMethodTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            InstallMethod.entries.forEach { method ->
                val label = when (method) {
                    InstallMethod.SYSTEM -> strings.installSystem
                    InstallMethod.SHIZUKU -> strings.installShizuku
                    InstallMethod.ROOT -> strings.installRoot
                }
                val statusHint = when (method) {
                    InstallMethod.SYSTEM -> null
                    InstallMethod.SHIZUKU -> if (shizukuGranted) strings.shizukuConnected else strings.shizukuUnavailable
                    InstallMethod.ROOT -> if (rootAvailable) strings.rootAvailable else strings.rootUnavailable
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onInstallMethodChange(method) }
                        .padding(vertical = 6.dp)
                        .testTag("install_method_${method.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.installMethod == method,
                        onClick = { onInstallMethodChange(method) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        if (statusHint != null) {
                            Text(
                                text = statusHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (shizukuAvailable && !shizukuGranted) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRequestShizuku,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("request_shizuku_button")
                ) {
                    Text(strings.shizukuGrant)
                }
            }
        }
    }

    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = strings.storageLocationTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onStorageChange(StorageLocation.PUBLIC_DOWNLOADS) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = settings.storageLocation == StorageLocation.PUBLIC_DOWNLOADS,
                    onClick = { onStorageChange(StorageLocation.PUBLIC_DOWNLOADS) }
                )
                Text(strings.storagePublic, style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onStorageChange(StorageLocation.APP_PRIVATE) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = settings.storageLocation == StorageLocation.APP_PRIVATE,
                    onClick = { onStorageChange(StorageLocation.APP_PRIVATE) }
                )
                Text(strings.storagePrivate, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun DataPage(
    historyCleared: Boolean,
    syncGistIdField: String,
    syncBusy: Boolean,
    strings: AppStrings,
    onClearHistory: () -> Unit,
    onExportLibrary: () -> Unit,
    onImportLibrary: () -> Unit,
    onExportObtainium: () -> Unit,
    onImportObtainium: () -> Unit,
    onSyncGistIdChange: (String) -> Unit,
    onSyncPush: () -> Unit,
    onSyncPull: () -> Unit
) {
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DataActionRow(
                icon = Icons.Rounded.History,
                label = if (historyCleared) strings.historyCleared else strings.clearHistory,
                onClick = onClearHistory,
                testTag = "clear_history_button"
            )
            DataActionRow(
                icon = Icons.Rounded.FileUpload,
                label = strings.exportLibrary,
                onClick = onExportLibrary,
                testTag = "export_library_button"
            )
            DataActionRow(
                icon = Icons.Rounded.FileDownload,
                label = strings.importLibrary,
                onClick = onImportLibrary,
                testTag = "import_library_button"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            DataActionRow(
                icon = Icons.Rounded.FileUpload,
                label = strings.exportObtainium,
                onClick = onExportObtainium,
                testTag = "export_obtainium_button"
            )
            DataActionRow(
                icon = Icons.Rounded.FileDownload,
                label = strings.importObtainium,
                onClick = onImportObtainium,
                testTag = "import_obtainium_button"
            )
        }
    }

    // Free Cloud Sync via GitHub Secret Gist API
    AppCard(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.CloudSync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = strings.cloudSyncTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.cloudSyncDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = syncGistIdField,
                onValueChange = onSyncGistIdChange,
                placeholder = { Text(strings.syncGistIdHint) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sync_gist_id_input")
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncPush,
                    enabled = !syncBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sync_gist_push_button")
                ) {
                    if (syncBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.syncPush, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(
                    onClick = onSyncPull,
                    enabled = !syncBusy && syncGistIdField.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sync_gist_pull_button")
                ) {
                    Icon(
                        Icons.Rounded.CloudDone,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(strings.syncPull, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AboutPage(strings: AppStrings) {
    val dark = LocalIsDarkTheme.current
    AppCard(shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GitDiveLogo(Modifier.size(52.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = "GitDive",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${strings.version} ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = strings.aboutBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            val badgeBg = if (dark) GreenDarkBg else GreenSoft
            val badgeFg = if (dark) GreenDarkFg else Green
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.22f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.aboutPrivacy,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeFg,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_copyright_card"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Copyright,
                    contentDescription = strings.aboutCopyrightLabel,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.aboutCopyrightLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = strings.aboutCopyrightOwner,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/* -------------------- Shared Controls -------------------- */

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun DataActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = appCardBorder(alpha = 0.5f),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ThemeOption(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = "  $title",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        RadioButton(selected = selected, onClick = onClick)
    }
}
