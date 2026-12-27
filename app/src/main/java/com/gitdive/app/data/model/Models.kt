package com.gitdive.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* =====================================================================
   Domain models — mirror of the approved GitDive spec (web version).
   Honest states only: nothing is marked READY unless a real APK asset
   was found in the repo's latest release.
   ===================================================================== */

enum class ContentKind { APP, PROJECT, UNKNOWN }
enum class ContentState { READY, RELEASE, SOURCE, UNKNOWN }

data class ApkAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val url: String,
    val downloads: Int
)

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
    val release: ReleaseLite?
)

data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val contentType: String,
    val downloads: Int,
    val url: String
)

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

data class RepoDetail(
    val card: RepoCard,
    val releases: List<ReleaseFull>,
    val readme: String?
)

data class DiscoverData(
    val featured: RepoCard?,
    val trending: List<RepoCard>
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
    @SerialName("state") val state: String = ""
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
