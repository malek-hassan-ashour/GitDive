package com.gitdive.app.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* =====================================================================
   Extended DTOs & Domain Models for:
   - Codeberg / Forgejo / Gitea v1 API
   - GitHub Issues & Comments
   - GitHub Secret Gists Sync
   - Exodus Privacy API & Local APK Security Scanner
   - Automatic App Update Tracker
   - Obtainium JSON Import / Export
   ===================================================================== */

@Serializable
data class ForgejoOwner(
    @SerialName("login") val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = ""
)

@Serializable
data class ForgejoRepo(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("owner") val owner: ForgejoOwner = ForgejoOwner(),
    @SerialName("description") val description: String = "",
    @SerialName("website") val website: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("stars_count") val stars: Int = 0,
    @SerialName("forks_count") val forks: Int = 0,
    @SerialName("open_issues_count") val openIssues: Int = 0,
    @SerialName("language") val language: String = "",
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("archived") val archived: Boolean = false,
    @SerialName("fork") val isFork: Boolean = false,
    @SerialName("has_releases") val hasReleases: Boolean = false
)

@Serializable
data class ForgejoSearchResponse(
    @SerialName("ok") val ok: Boolean = true,
    @SerialName("data") val data: List<ForgejoRepo> = emptyList()
)

@Serializable
data class ForgejoAsset(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String = "",
    @SerialName("size") val size: Long = 0L,
    @SerialName("download_count") val downloads: Int = 0,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

@Serializable
data class ForgejoRelease(
    @SerialName("id") val id: Long = 0L,
    @SerialName("tag_name") val tag: String = "",
    @SerialName("name") val name: String? = null,
    @SerialName("body") val notes: String? = null,
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("assets") val assets: List<ForgejoAsset> = emptyList()
)

@Serializable
data class GhContentEntry(
    @SerialName("name") val name: String = "",
    @SerialName("path") val path: String = "",
    @SerialName("type") val type: String = "",
    @SerialName("download_url") val downloadUrl: String? = null
)

/* -------------------- GitHub Issues & Comments -------------------- */

@Immutable
@Serializable
data class GhIssue(
    @SerialName("id") val id: Long = 0L,
    @SerialName("number") val number: Int = 0,
    @SerialName("title") val title: String = "",
    @SerialName("body") val body: String? = null,
    @SerialName("state") val state: String = "open",
    @SerialName("comments") val commentsCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("user") val user: GhOwner = GhOwner(),
    @SerialName("pull_request") val pullRequest: kotlinx.serialization.json.JsonElement? = null
) {
    val isPullRequest: Boolean get() = pullRequest != null
}

@Immutable
@Serializable
data class GhIssueComment(
    @SerialName("id") val id: Long = 0L,
    @SerialName("body") val body: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("user") val user: GhOwner = GhOwner()
)

@Serializable
data class GhCreateCommentRequest(
    @SerialName("body") val body: String
)

/* -------------------- GitHub Secret Gist Sync -------------------- */

@Serializable
data class GhGistFileContent(
    @SerialName("content") val content: String = "",
    @SerialName("raw_url") val rawUrl: String? = null
)

@Serializable
data class GhGistRequest(
    @SerialName("description") val description: String,
    @SerialName("public") val isPublic: Boolean = false,
    @SerialName("files") val files: Map<String, GhGistFileContent>
)

@Serializable
data class GhGistResponse(
    @SerialName("id") val id: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("public") val isPublic: Boolean = false,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("files") val files: Map<String, GhGistFileContent> = emptyMap()
)

/* -------------------- Security & Exodus Privacy -------------------- */

enum class PermissionRiskLevel { LOW, MEDIUM, HIGH }

@Immutable
@Serializable
data class ApkPermissionFinding(
    val permission: String,
    val labelEn: String,
    val labelAr: String,
    val risk: PermissionRiskLevel
)

@Immutable
@Serializable
data class ApkSecurityReport(
    val packageName: String,
    val versionName: String,
    val dangerousPermissions: List<ApkPermissionFinding>,
    val totalPermissions: Int,
    val riskLevel: PermissionRiskLevel
)

@Immutable
@Serializable
data class ExodusReport(
    val packageName: String,
    val trackerCount: Int,
    val trackers: List<String> = emptyList(),
    val versionName: String? = null,
    val reportUrl: String = "",
    val found: Boolean = false
)

/* -------------------- Automatic Update Tracker -------------------- */

@Immutable
data class AppUpdateItem(
    val id: String,
    val owner: String,
    val repo: String,
    val display: String,
    val packageName: String,
    val installedVersion: String,
    val latestVersion: String,
    val source: RepoSource,
    val downloadUrl: String,
    val assetName: String,
    val sizeBytes: Long,
    val expectedSha256: String?
)

/* -------------------- Obtainium JSON Format -------------------- */

@Serializable
data class ObtainiumAppEntry(
    val id: String,
    val url: String,
    val author: String = "",
    val name: String = "",
    val preferredApkIndex: Int = 0,
    val additionalSettings: String = "{}",
    val overrideSource: String? = null
)

@Serializable
data class ObtainiumExportBundle(
    val apps: List<ObtainiumAppEntry> = emptyList()
)
