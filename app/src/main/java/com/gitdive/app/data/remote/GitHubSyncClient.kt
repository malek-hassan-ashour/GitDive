package com.gitdive.app.data.remote

import com.gitdive.app.data.LibraryImportResult
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.model.GhGistFileContent
import com.gitdive.app.data.model.GhGistRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Zero-cost personal cloud sync using the user's own GitHub Secret Gist API.
 * Never touches any third-party server — requires only the user's optional GitHub token (with `gist` scope).
 */
class GitHubSyncClient(
    private val api: GitHubApiService,
    private val library: LibraryRepository,
    private val settings: SettingsStore
) {
    companion object {
        const val GIST_FILENAME = "gitdive-library-backup.json"
        private const val GIST_DESCRIPTION = "GitDive Private Library Sync (Secret Gist)"
    }

    data class SyncResult(val gistId: String, val htmlUrl: String)

    /** Creates or updates a private/secret Gist holding the user's favorites & collections JSON. */
    suspend fun pushToSecretGist(): SyncResult = withContext(Dispatchers.IO) {
        val currentSettings = settings.current()
        require(currentSettings.token.isNotBlank()) { "GitHub token required" }

        val jsonPayload = library.exportLibraryJson()
        val request = GhGistRequest(
            description = GIST_DESCRIPTION,
            isPublic = false,
            files = mapOf(GIST_FILENAME to GhGistFileContent(content = jsonPayload))
        )

        val existingGistId = currentSettings.syncGistId.trim()
        val response = if (existingGistId.isNotBlank()) {
            try {
                api.updateGist(existingGistId, request)
            } catch (_: Exception) {
                api.createGist(request)
            }
        } else {
            api.createGist(request)
        }

        if (response.id.isNotBlank()) {
            settings.setSyncGistId(response.id)
        }
        SyncResult(gistId = response.id, htmlUrl = response.htmlUrl)
    }

    /** Restores favorites & collections from the configured secret Gist ID. */
    suspend fun pullFromSecretGist(gistIdOverride: String? = null): LibraryImportResult =
        withContext(Dispatchers.IO) {
            val currentSettings = settings.current()
            val gistId = gistIdOverride?.trim().takeIf { !it.isNullOrBlank() }
                ?: currentSettings.syncGistId.trim()
            require(gistId.isNotBlank()) { "No sync Gist ID configured" }

            val response = api.getGist(gistId)
            val fileContent = response.files[GIST_FILENAME]?.content
                ?: response.files.values.firstOrNull()?.content
                ?: throw IllegalStateException("Sync file missing inside Gist")

            val result = library.importLibraryJson(fileContent)
            if (currentSettings.syncGistId != gistId) {
                settings.setSyncGistId(gistId)
            }
            result
        }
}
