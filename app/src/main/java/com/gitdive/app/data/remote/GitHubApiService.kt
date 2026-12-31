package com.gitdive.app.data.remote

import com.gitdive.app.data.model.GhContentEntry
import com.gitdive.app.data.model.GhCreateCommentRequest
import com.gitdive.app.data.model.GhGistRequest
import com.gitdive.app.data.model.GhGistResponse
import com.gitdive.app.data.model.GhIssue
import com.gitdive.app.data.model.GhIssueComment
import com.gitdive.app.data.model.GhRelease
import com.gitdive.app.data.model.GhRepo
import com.gitdive.app.data.model.GhSearchResult
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApiService {

    @GET("search/repositories")
    suspend fun searchRepos(
        @Query("q") query: String,
        @Query("sort") sort: String? = null,
        @Query("order") order: String = "desc",
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1
    ): GhSearchResult

    @GET("repos/{owner}/{repo}")
    suspend fun getRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): GhRepo

    @GET("repos/{owner}/{repo}/releases")
    suspend fun getReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 20
    ): List<GhRelease>

    @GET("repos/{owner}/{repo}/readme")
    @Headers("Accept: application/vnd.github.raw")
    suspend fun getReadme(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): ResponseBody

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getRepoContents(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String
    ): List<GhContentEntry>

    @GET("repos/{owner}/{repo}/issues")
    suspend fun getIssues(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("state") state: String = "open",
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1
    ): List<GhIssue>

    @GET("repos/{owner}/{repo}/issues/{issueNumber}/comments")
    suspend fun getIssueComments(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("issueNumber") issueNumber: Int,
        @Query("per_page") perPage: Int = 50
    ): List<GhIssueComment>

    @POST("repos/{owner}/{repo}/issues/{issueNumber}/comments")
    suspend fun createIssueComment(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("issueNumber") issueNumber: Int,
        @Body request: GhCreateCommentRequest
    ): GhIssueComment

    @POST("gists")
    suspend fun createGist(@Body request: GhGistRequest): GhGistResponse

    @PATCH("gists/{gistId}")
    suspend fun updateGist(
        @Path("gistId") gistId: String,
        @Body request: GhGistRequest
    ): GhGistResponse

    @GET("gists/{gistId}")
    suspend fun getGist(@Path("gistId") gistId: String): GhGistResponse
}
