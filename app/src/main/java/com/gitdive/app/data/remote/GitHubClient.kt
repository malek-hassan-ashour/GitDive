package com.gitdive.app.data.remote

import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.HyperRateLimiter
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Injects GitDive identity headers, optional personal token, and updates rate-limit state. */
class GitDiveHeaders(
    private val tokenProvider: () -> String?,
    private val rateLimiter: HyperRateLimiter? = null
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", "GitDive-Android/1.0 (+discovery client)")
            .header("X-GitHub-Api-Version", "2022-11-28")

        // Per-method Accept headers (e.g. raw README) must win over the default.
        if (original.header("Accept") == null) {
            builder.header("Accept", "application/vnd.github+json")
        }

        tokenProvider()?.takeIf { it.isNotBlank() }?.let { token ->
            builder.header("Authorization", "Bearer ${token.trim()}")
        }

        val response = chain.proceed(builder.build())
        rateLimiter?.updateFromHeaders(
            headers = response.headers,
            isSearchEndpoint = original.url.encodedPath.startsWith("/search/")
        )
        return response
    }
}

object GitHubClient {

    const val BASE_URL = "https://api.github.com/"

    val json: Json get() = HyperNetwork.json

    fun create(
        tokenProvider: () -> String?,
        rateLimiter: HyperRateLimiter? = null
    ): GitHubApiService {
        val okHttp = HyperNetwork.baseOkHttpBuilder(
            connectTimeoutSec = 8,
            readTimeoutSec = 12,
            writeTimeoutSec = 12,
            callTimeoutSec = 16
        )
            .addInterceptor(GitDiveHeaders(tokenProvider, rateLimiter))
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GitHubApiService::class.java)
    }
}
