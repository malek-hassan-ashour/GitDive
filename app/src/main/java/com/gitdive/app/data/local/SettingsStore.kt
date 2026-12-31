package com.gitdive.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gitdive.app.data.download.InstallMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "gitdive_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AppLanguage { ARABIC, ENGLISH }
enum class AccentPalette { OCEAN, EMERALD, INDIGO, AMBER, ROSE }
enum class StorageLocation { APP_PRIVATE, PUBLIC_DOWNLOADS }

/** Legacy DataStore favorite snapshot kept only for one-time migration into Room. */
@Serializable
data class LegacyFavApp(
    val id: String,
    val owner: String,
    val repo: String,
    val display: String,
    val description: String = "",
    val avatar: String = "",
    val stars: Int = 0,
    val language: String? = null,
    val state: String = "unknown"
)

data class LegacyLibrarySnapshot(
    val favorites: List<LegacyFavApp>,
    val recentSearches: List<String>
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.ARABIC,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.OCEAN,
    val fontScalePercent: Int = 100, // 90..120
    val token: String = "",
    val wifiOnlyDownloads: Boolean = false,
    val verifyChecksums: Boolean = true,
    val storageLocation: StorageLocation = StorageLocation.PUBLIC_DOWNLOADS,
    val installMethod: InstallMethod = InstallMethod.SYSTEM,
    val cloudIndexUrl: String = "",
    val syncGistId: String = "",
    val autoUpdateCheck: Boolean = true
)

/**
 * DataStore Preferences — strictly for app settings.
 * Favorites, collections, follows, search history, and downloads live in Room.
 */
class SettingsStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val ACCENT = stringPreferencesKey("accent_palette")
        val FONT_SCALE = intPreferencesKey("font_scale_percent")
        val TOKEN = stringPreferencesKey("token")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val VERIFY_CHECKSUMS = booleanPreferencesKey("verify_checksums")
        val STORAGE_LOCATION = stringPreferencesKey("storage_location")
        val INSTALL_METHOD = stringPreferencesKey("install_method")
        val CLOUD_INDEX_URL = stringPreferencesKey("cloud_index_url")
        val SYNC_GIST_ID = stringPreferencesKey("sync_gist_id")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")

        // Legacy keys from v1 (read once during migration, then deleted).
        val LEGACY_FAVORITES = stringPreferencesKey("favorites_json")
        val LEGACY_RECENT = stringSetPreferencesKey("recent_searches")
        val ROOM_MIGRATION_DONE = booleanPreferencesKey("room_migration_done")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { p ->
        AppSettings(
            language = when (p[Keys.LANGUAGE]) {
                "en" -> AppLanguage.ENGLISH
                else -> AppLanguage.ARABIC
            },
            theme = when (p[Keys.THEME]) {
                "light" -> ThemeMode.LIGHT
                "dark" -> ThemeMode.DARK
                else -> ThemeMode.SYSTEM
            },
            accentPalette = p[Keys.ACCENT]?.let { name ->
                AccentPalette.entries.firstOrNull { it.name == name }
            } ?: AccentPalette.OCEAN,
            fontScalePercent = (p[Keys.FONT_SCALE] ?: 100).coerceIn(90, 120),
            token = p[Keys.TOKEN] ?: "",
            wifiOnlyDownloads = p[Keys.WIFI_ONLY] ?: false,
            verifyChecksums = p[Keys.VERIFY_CHECKSUMS] ?: true,
            storageLocation = when (p[Keys.STORAGE_LOCATION]) {
                "app_private" -> StorageLocation.APP_PRIVATE
                else -> StorageLocation.PUBLIC_DOWNLOADS
            },
            installMethod = p[Keys.INSTALL_METHOD]?.let { raw ->
                InstallMethod.entries.firstOrNull { it.name == raw }
            } ?: InstallMethod.SYSTEM,
            cloudIndexUrl = p[Keys.CLOUD_INDEX_URL] ?: "",
            syncGistId = p[Keys.SYNC_GIST_ID] ?: "",
            autoUpdateCheck = p[Keys.AUTO_UPDATE_CHECK] ?: true
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit {
            it[Keys.LANGUAGE] = if (language == AppLanguage.ENGLISH) "en" else "ar"
        }
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.settingsDataStore.edit {
            it[Keys.THEME] = when (mode) {
                ThemeMode.LIGHT -> "light"
                ThemeMode.DARK -> "dark"
                ThemeMode.SYSTEM -> "system"
            }
        }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.settingsDataStore.edit {
            it[Keys.ACCENT] = palette.name
        }
    }

    suspend fun setFontScalePercent(percent: Int) {
        context.settingsDataStore.edit {
            it[Keys.FONT_SCALE] = percent.coerceIn(90, 120)
        }
    }

    suspend fun setToken(token: String) {
        context.settingsDataStore.edit { it[Keys.TOKEN] = token.trim() }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setVerifyChecksums(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.VERIFY_CHECKSUMS] = enabled }
    }

    suspend fun setStorageLocation(location: StorageLocation) {
        context.settingsDataStore.edit {
            it[Keys.STORAGE_LOCATION] = when (location) {
                StorageLocation.APP_PRIVATE -> "app_private"
                StorageLocation.PUBLIC_DOWNLOADS -> "public_downloads"
            }
        }
    }

    suspend fun setInstallMethod(method: InstallMethod) {
        context.settingsDataStore.edit { it[Keys.INSTALL_METHOD] = method.name }
    }

    suspend fun setCloudIndexUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.CLOUD_INDEX_URL] = url.trim() }
    }

    suspend fun setSyncGistId(gistId: String) {
        context.settingsDataStore.edit { it[Keys.SYNC_GIST_ID] = gistId.trim() }
    }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_UPDATE_CHECK] = enabled }
    }

    /** Returns legacy DataStore favorites/history if migration to Room has not run yet. */
    suspend fun readLegacyLibraryIfPending(): LegacyLibrarySnapshot? {
        val prefs = context.settingsDataStore.data.first()
        if (prefs[Keys.ROOM_MIGRATION_DONE] == true) return null

        val legacyFavs = prefs[Keys.LEGACY_FAVORITES]?.let { raw ->
            runCatching { json.decodeFromString<List<LegacyFavApp>>(raw) }.getOrNull()
        } ?: emptyList()

        val legacySearches = (prefs[Keys.LEGACY_RECENT] ?: emptySet()).toList()
        return LegacyLibrarySnapshot(
            favorites = legacyFavs,
            recentSearches = legacySearches
        )
    }

    /** Clears legacy library keys after they have been safely persisted to Room. */
    suspend fun markLegacyLibraryMigrated() {
        context.settingsDataStore.edit { p ->
            p.remove(Keys.LEGACY_FAVORITES)
            p.remove(Keys.LEGACY_RECENT)
            p[Keys.ROOM_MIGRATION_DONE] = true
        }
    }
}
