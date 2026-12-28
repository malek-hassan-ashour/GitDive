package com.gitdive.app.data.remote

import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class FDroidHeaders : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("User-Agent", "GitDive-Android/1.0 (+discovery client)")
            .header("Accept", "application/json")
            .build()
        return chain.proceed(request)
    }
}

object FDroidClient {
    const val BASE_URL = "https://f-droid.org/"
    const val REPO_BASE_URL = "https://f-droid.org/repo/"

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun create(baseUrl: String = BASE_URL): FDroidApiService {
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(FDroidHeaders())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(FDroidApiService::class.java)
    }
}
