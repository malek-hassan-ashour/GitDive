package com.gitdive.app.data.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Shared networking primitives for GitDive HyperCore:
 * - Single shared ConnectionPool & Dispatcher across GitHub, F-Droid, and Coil.
 * - Optional HTTP disk cache for ETag/304 conditional responses.
 * - Shared kotlinx.serialization Json config (zero duplicate parser state).
 * - Controlled exponential backoff helper (never retries 403/429/404 or cancellation).
 */
object HyperNetwork {

    private const val HTTP_CACHE_BYTES = 16L * 1024L * 1024L // 16 MB

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    val sharedConnectionPool: ConnectionPool = ConnectionPool(16, 5, TimeUnit.MINUTES)

    val sharedDispatcher: Dispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 12
    }

    @Volatile
    private var sharedCache: Cache? = null

    fun ensureHttpCache(context: Context): Cache {
        sharedCache?.let { return it }
        return synchronized(this) {
            sharedCache ?: Cache(File(context.applicationContext.cacheDir, "hyper_http"), HTTP_CACHE_BYTES).also {
                sharedCache = it
            }
        }
    }

    fun baseOkHttpBuilder(
        connectTimeoutSec: Long = 8,
        readTimeoutSec: Long = 12,
        writeTimeoutSec: Long = 12,
        callTimeoutSec: Long = 16,
        httpCache: Cache? = sharedCache
    ): OkHttpClient.Builder {
        val builder = OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSec, TimeUnit.SECONDS)
            .callTimeout(callTimeoutSec, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
        if (httpCache != null) {
            builder.cache(httpCache)
        }
        return builder
    }

    /**
     * Executes [block] with bounded exponential backoff on transient IO / 5xx failures.
     * Immediately aborts on CancellationException, 403/429 rate limits, or 4xx client errors.
     */
    suspend fun <T> withBackoff(
        maxAttempts: Int = 2,
        initialDelayMs: Long = 200L,
        maxDelayMs: Long = 1_200L,
        block: suspend (attempt: Int) -> T
    ): T {
        var attempt = 0
        var delayMs = initialDelayMs
        while (true) {
            attempt++
            try {
                return block(attempt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                val transient = e.code() in 500..599 && e.code() != 501
                if (!transient || attempt >= maxAttempts) throw e
            } catch (e: IOException) {
                if (attempt >= maxAttempts) throw e
            }
            delay(delayMs)
            delayMs = (delayMs * 2).coerceAtMost(maxDelayMs)
        }
    }
}
