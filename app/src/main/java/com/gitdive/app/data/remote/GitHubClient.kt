package com.gitdive.app.data.remote

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

/** Injects GitDive identity headers and the optional personal access token. */
class GitDiveHeaders(private val tokenProvider: () -> String?) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val builder = chain.request().newBuilder()
            .header("User-Agent", "GitDive-Android/1.0 (+discovery client)")
            .header("X-GitHub-Api-Version", "2022-11-28")

        // Per-method Accept headers (e.g. raw README) must win over the default.
        if (chain.request().header("Accept") == null) {
            builder.header("Accept", "application/vnd.github+json")
        }

        tokenProvider()?.takeIf { it.isNotBlank() }?.let { token ->
            builder.header("Authorization", "Bearer ${token.trim()}")
        }

        return chain.proceed(builder.build())
    }
}

object GitHubClient {

    const val BASE_URL = "https://api.github.com/"

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun create(tokenProvider: () -> String?): GitHubApiService {
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(GitDiveHeaders(tokenProvider))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GitHubApiService::class.java)
    }
}
