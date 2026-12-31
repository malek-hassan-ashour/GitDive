package com.gitdive.app.util

import com.gitdive.app.data.model.ObtainiumAppEntry
import com.gitdive.app.data.model.ObtainiumExportBundle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Exports and imports app lists using the Obtainium-compatible JSON schema
 * (`{ "apps": [ { "id": ..., "url": ..., "author": ..., "name": ... } ] }`).
 */
object ObtainiumExporter {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    data class ImportedRepoRef(
        val owner: String,
        val repo: String,
        val name: String,
        val source: String,
        val url: String
    )

    fun exportToJson(
        items: List<ObtainiumAppEntry>
    ): String = json.encodeToString(ObtainiumExportBundle(apps = items))

    fun fromRepoEntry(
        id: String,
        owner: String,
        repo: String,
        display: String,
        source: String,
        packageName: String? = null
    ): ObtainiumAppEntry {
        val url = when {
            source.equals("fdroid", ignoreCase = true) && !packageName.isNullOrBlank() ->
                "https://f-droid.org/packages/$packageName/"
            source.equals("izzyondroid", ignoreCase = true) && !packageName.isNullOrBlank() ->
                "https://apt.izzysoft.de/fdroid/index/apk/$packageName"
            source.equals("codeberg", ignoreCase = true) ->
                "https://codeberg.org/${repo.ifBlank { "$owner/$repo" }}"
            else -> "https://github.com/$owner/$repo"
        }
        return ObtainiumAppEntry(
            id = packageName?.takeIf { it.isNotBlank() } ?: id,
            url = url,
            author = owner,
            name = display.ifBlank { repo },
            preferredApkIndex = 0
        )
    }

    fun parseImportedJson(rawJson: String): List<ImportedRepoRef> {
        val bundle = runCatching {
            json.decodeFromString<ObtainiumExportBundle>(rawJson)
        }.getOrNull() ?: return emptyList()

        return bundle.apps.mapNotNull { entry ->
            val url = entry.url.trim()
            val ghMatch = DeepLinkParser.parse(url)
            when {
                ghMatch is DeepLinkTarget.GitHubRepo -> ImportedRepoRef(
                    owner = ghMatch.owner,
                    repo = ghMatch.repo,
                    name = entry.name.ifBlank { ghMatch.repo },
                    source = "github",
                    url = url
                )
                ghMatch is DeepLinkTarget.CodebergRepo -> ImportedRepoRef(
                    owner = "codeberg",
                    repo = "${ghMatch.owner}/${ghMatch.repo}",
                    name = entry.name.ifBlank { ghMatch.repo },
                    source = "codeberg",
                    url = url
                )
                url.contains("f-droid.org/packages/", ignoreCase = true) -> {
                    val pkg = url.substringAfter("/packages/").substringBefore('/').substringBefore('?')
                    if (pkg.isBlank()) null else ImportedRepoRef(
                        owner = "f-droid",
                        repo = pkg,
                        name = entry.name.ifBlank { pkg },
                        source = "fdroid",
                        url = url
                    )
                }
                else -> null
            }
        }
    }
}
