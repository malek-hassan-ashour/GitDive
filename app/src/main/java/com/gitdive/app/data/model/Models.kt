package com.gitdive.app.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* =====================================================================
   Domain models — honest states & source labels only.
   - READY is only set when a real APK asset exists (GitHub or F-Droid).
   - RepoSource identifies whether an item comes from GitHub, F-Droid,
     or both (when matched by GitHub source repository URL).
   ===================================================================== */

enum class ContentKind { APP, PROJECT, UNKNOWN }
enum class ContentState { READY, RELEASE, SOURCE, UNKNOWN }
enum class RepoSource {
    GITHUB,
    FDROID,
    IZZYONDROID,
    CODEBERG,
    FORGEJO,
    GITEA,
    BOTH
}

enum class DiscoverWindow {
    JUST_NOW,
    LAST_HOUR,
    TODAY,
    THIS_WEEK,
    NEW_RELEASES,
    RECENTLY_UPDATED
}

enum class CacheFreshness {
    LIVE_NETWORK,
    FRESH_L1,
    FRESH_L2,
    STALE_L1,
    STALE_L2
}

enum class ProviderStatus {
    LOADING,
    OK,
    RATE_LIMITED,
    ERROR,
    SKIPPED
}

@Immutable
@Serializable
data class ApkAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val url: String,
    val downloads: Int,
    val sha256: String? = null
)

@Immutable
@Serializable
data class ReleaseLite(
    val tag: String,
    val name: String?,
    val publishedAt: String?,
    val prerelease: Boolean,
    val htmlUrl: String,
    val notes: String?,
    val apk: ApkAsset?,
    val assetsCount: Int
)

@Immutable
@Serializable
data class FDroidPackageInfo(
    val packageName: String,
    val name: String,
    val summary: String,
    val versionName: String,
    val versionCode: Long,
    val sizeBytes: Long,
    val sha256: String?,
    val downloadUrl: String,
    val apkName: String,
    val license: String?,
    val sourceCodeUrl: String?,
    val iconUrl: String?,
    val lastUpdatedIso: String?
)

@Immutable
@Serializable
data class RepoCard(
    val id: String,
    val owner: String,
    val repo: String,
    val display: String,
    val fullName: String,
    val description: String,
    val homepage: String?,
    val htmlUrl: String,
    val stars: Int,
    val forks: Int,
    val openIssues: Int,
    val language: String?,
    val license: String?,
    val topics: List<String>,
    val createdAt: String,
    val updatedAt: String,
    val pushedAt: String,
    val avatar: String,
    val defaultBranch: String,
    val archived: Boolean,
    val isFork: Boolean,
    val kind: ContentKind,
    val contentState: ContentState,
    val release: ReleaseLite?,
    val source: RepoSource = RepoSource.GITHUB,
    val fdroidPackage: String? = null,
    val fdroidInfo: FDroidPackageInfo? = null
)

@Immutable
@Serializable
data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val contentType: String,
    val downloads: Int,
    val url: String,
    val sha256: String? = null
)

@Immutable
@Serializable
data class ReleaseFull(
    val id: Long,
    val tag: String,
    val name: String?,
    val prerelease: Boolean,
    val publishedAt: String?,
    val htmlUrl: String,
    val notes: String?,
    val assets: List<ReleaseAsset>
)

@Immutable
@Serializable
data class RepoDetail(
    val card: RepoCard,
    val releases: List<ReleaseFull>,
    val readme: String?,
    val fdroidInfo: FDroidPackageInfo? = card.fdroidInfo
)

@Immutable
data class DiscoverData(
    val featured: RepoCard?,
    val trending: List<RepoCard>
)

@Immutable
@Serializable
data class FreshDiscoverResult(
    val items: List<RepoCard>,
    val queryUsed: String,
    val rateLimited: Boolean = false,
    val fdroidIncluded: Boolean = false,
    val freshness: CacheFreshness = CacheFreshness.LIVE_NETWORK,
    val cachedAtMs: Long = 0L
)

/** Error taxonomy shared by ViewModels. */
sealed class AppException(message: String) : Exception(message) {
    class RateLimit : AppException("rate_limit")
    class NotFound : AppException("not_found")
    class Network : AppException("network")
    class Generic : AppException("generic")
}

/* =====================================================================
   GitHub REST API DTOs
   ===================================================================== */

@Serializable
data class GhOwner(
    @SerialName("login") val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = ""
)

@Serializable
data class GhLicense(
    @SerialName("spdx_id") val spdxId: String? = null,
    @SerialName("name") val name: String? = null
)

@Serializable
data class GhRepo(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("owner") val owner: GhOwner = GhOwner(),
    @SerialName("description") val description: String? = null,
    @SerialName("homepage") val homepage: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("stargazers_count") val stars: Int = 0,
    @SerialName("forks_count") val forks: Int = 0,
    @SerialName("open_issues_count") val openIssues: Int = 0,
    @SerialName("language") val language: String? = null,
    @SerialName("license") val license: GhLicense? = null,
    @SerialName("topics") val topics: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("pushed_at") val pushedAt: String = "",
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("archived") val archived: Boolean = false,
    @SerialName("fork") val isFork: Boolean = false
)

@Serializable
data class GhAsset(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("size") val size: Long = 0,
    @SerialName("content_type") val contentType: String = "",
    @SerialName("download_count") val downloads: Int = 0,
    @SerialName("browser_download_url") val downloadUrl: String = "",
    @SerialName("state") val state: String = "",
    @SerialName("digest") val digest: String? = null
)

@Serializable
data class GhRelease(
    @SerialName("id") val id: Long = 0,
    @SerialName("tag_name") val tag: String = "",
    @SerialName("name") val name: String? = null,
    @SerialName("body") val notes: String? = null,
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("assets") val assets: List<GhAsset> = emptyList()
)

@Serializable
data class GhSearchResult(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("items") val items: List<GhRepo> = emptyList()
)

/* =====================================================================
   F-Droid API DTOs (/api/v1/packages/{packageName})
   ===================================================================== */

@Serializable
data class FDroidVersionEntry(
    @SerialName("versionName") val versionName: String = "",
    @SerialName("versionCode") val versionCode: Long = 0L
)

@Serializable
data class FDroidPackageResponse(
    @SerialName("packageName") val packageName: String = "",
    @SerialName("suggestedVersionCode") val suggestedVersionCode: Long = 0L,
    @SerialName("packages") val packages: List<FDroidVersionEntry> = emptyList()
)

fun parseSha256Digest(digest: String?): String? {
    if (digest.isNullOrBlank()) return null
    val trimmed = digest.trim()
    val hex = if (trimmed.startsWith("sha256:", ignoreCase = true)) {
        trimmed.substringAfter(":")
    } else {
        trimmed
    }.trim().lowercase()
    return hex.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
}
