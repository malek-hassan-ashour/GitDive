package com.gitdive.app.data.model

import androidx.compose.runtime.Immutable
import com.gitdive.app.util.SmartAbiSelector
import kotlinx.serialization.Serializable

/**
 * Models matching the compressed `index.json.gz` generated every 6 hours
 * by `.github/workflows/build-index.yml` on GitHub Pages.
 */
@Immutable
@Serializable
data class CloudIndexApk(
    val name: String,
    val url: String,
    val size: Long = 0L,
    val sha256: String? = null,
    val abi: String? = null,
    val downloads: Int = 0
)

@Immutable
@Serializable
data class CloudIndexApp(
    val id: String,
    val owner: String,
    val repo: String,
    val name: String,
    val fullName: String,
    val description: String = "",
    val htmlUrl: String,
    val homepage: String? = null,
    val iconUrl: String? = null,
    val source: String = "github",
    val packageName: String? = null,
    val category: String = "android",
    val topics: List<String> = emptyList(),
    val license: String? = null,
    val language: String? = null,
    val stars: Int = 0,
    val forks: Int = 0,
    val openIssues: Int = 0,
    val versionName: String? = null,
    val versionCode: Long = 0L,
    val publishedAt: String = "",
    val updatedAt: String = "",
    val apks: List<CloudIndexApk> = emptyList()
) {
    fun toRepoCard(deviceAbis: List<String> = SmartAbiSelector.deviceAbis()): RepoCard {
        val bestApk = SmartAbiSelector.pickBestCloudApk(apks, deviceAbis)
        val mappedSource = when (source.lowercase()) {
            "fdroid" -> RepoSource.FDROID
            "izzyondroid" -> RepoSource.IZZYONDROID
            "codeberg" -> RepoSource.CODEBERG
            "forgejo" -> RepoSource.FORGEJO
            "gitea" -> RepoSource.GITEA
            "both" -> RepoSource.BOTH
            else -> RepoSource.GITHUB
        }
        val apkAsset = bestApk?.let {
            ApkAsset(
                id = if (versionCode > 0L) versionCode else it.url.hashCode().toLong(),
                name = it.name,
                size = it.size,
                url = it.url,
                downloads = it.downloads,
                sha256 = parseSha256Digest(it.sha256)
            )
        }
        val releaseLite = if (!versionName.isNullOrBlank() || apkAsset != null) {
            ReleaseLite(
                tag = versionName?.ifBlank { "latest" } ?: "latest",
                name = versionName,
                publishedAt = publishedAt.ifBlank { updatedAt.ifBlank { null } },
                prerelease = false,
                htmlUrl = htmlUrl,
                notes = null,
                apk = apkAsset,
                assetsCount = apks.size
            )
        } else {
            null
        }
        val state = when {
            apkAsset != null -> ContentState.READY
            releaseLite != null -> ContentState.RELEASE
            else -> ContentState.SOURCE
        }
        return RepoCard(
            id = id,
            owner = owner,
            repo = repo,
            display = name.ifBlank { repo },
            fullName = fullName.ifBlank { "$owner/$repo" },
            description = description,
            homepage = homepage,
            htmlUrl = htmlUrl,
            stars = stars,
            forks = forks,
            openIssues = openIssues,
            language = language,
            license = license,
            topics = topics,
            createdAt = publishedAt.ifBlank { updatedAt },
            updatedAt = updatedAt.ifBlank { publishedAt },
            pushedAt = updatedAt.ifBlank { publishedAt },
            avatar = iconUrl.orEmpty(),
            defaultBranch = "main",
            archived = false,
            isFork = false,
            kind = if (apkAsset != null || "android" in topics.map { it.lowercase() }) {
                ContentKind.APP
            } else {
                ContentKind.PROJECT
            },
            contentState = state,
            release = releaseLite,
            source = mappedSource,
            fdroidPackage = packageName
        )
    }
}

@Immutable
@Serializable
data class CloudIndexSnapshot(
    val schemaVersion: Int = 1,
    val generatedAt: String = "",
    val sources: Map<String, Int> = emptyMap(),
    val totalApps: Int = 0,
    val apps: List<CloudIndexApp> = emptyList()
)

@Immutable
@Serializable
data class CloudIndexMeta(
    val schemaVersion: Int = 1,
    val generatedAt: String = "",
    val totalApps: Int = 0,
    val gzipBytes: Long = 0L,
    val gzipSha256: String = "",
    val sources: Map<String, Int> = emptyMap()
)
