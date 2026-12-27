package com.gitdive.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gitdive.app.data.model.ContentState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "gitdive_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AppLanguage { ARABIC, ENGLISH }

/** Snapshot of a repo saved to the user's library (offline-friendly). */
@Serializable
data class FavApp(
    val id: String,          // "owner/repo"
    val owner: String,
    val repo: String,
    val display: String,
    val description: String = "",
    val avatar: String = "",
    val stars: Int = 0,
    val language: String? = null,
    val state: String = "unknown"
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.ARABIC,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val token: String = "",
    val favorites: List<FavApp> = emptyList(),
    val recentSearches: List<String> = emptyList()
)

class SettingsStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val TOKEN = stringPreferencesKey("token")
        val FAVORITES = stringPreferencesKey("favorites_json")
        val RECENT = stringSetPreferencesKey("recent_searches")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { p ->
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
            token = p[Keys.TOKEN] ?: "",
            favorites = p[Keys.FAVORITES]?.let {
                runCatching { json.decodeFromString<List<FavApp>>(it) }.getOrNull()
            } ?: emptyList(),
            recentSearches = (p[Keys.RECENT] ?: emptySet()).sorted()
        )
    }

    val favorites: Flow<List<FavApp>> =
        settings.map { it.favorites }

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

    suspend fun setToken(token: String) {
        context.settingsDataStore.edit { it[Keys.TOKEN] = token.trim() }
    }

    suspend fun toggleFavorite(
        id: String,
        owner: String,
        repo: String,
        display: String,
        description: String,
        avatar: String,
        stars: Int,
        language: String?,
        state: ContentState
    ): Boolean {
        var nowFavorite = false
        context.settingsDataStore.edit { p ->
            val current = p[Keys.FAVORITES]?.let {
                runCatching { json.decodeFromString<List<FavApp>>(it) }.getOrNull()
            } ?: emptyList()

            val next = if (current.any { it.id == id }) {
                current.filterNot { it.id == id }
            } else {
                nowFavorite = true
                current + FavApp(
                    id = id, owner = owner, repo = repo, display = display,
                    description = description, avatar = avatar, stars = stars,
                    language = language, state = state.name.lowercase()
                )
            }
            p[Keys.FAVORITES] = json.encodeToString(next)
        }
        return nowFavorite
    }

    suspend fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        context.settingsDataStore.edit { p ->
            val current = (p[Keys.RECENT] ?: emptySet()).toMutableSet()
            current.remove(trimmed)
            current.add(trimmed)
            val list = current.toList()
            p[Keys.RECENT] = if (list.size > 8) list.takeLast(8).toSet() else list.toSet()
        }
    }

    suspend fun clearRecentSearches() {
        context.settingsDataStore.edit { it.remove(Keys.RECENT) }
    }
}
