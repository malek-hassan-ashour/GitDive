package com.gitdive.app.data.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/**
 * Single-flight request deduplicator.
 * If multiple callers request the exact same key concurrently, only one executes [block]
 * and all waiters receive the shared result or exception.
 */
class RequestCoalescer(
    private val metrics: HyperMetrics? = null
) {
    private val inflight = ConcurrentHashMap<String, CompletableDeferred<Any?>>()

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> coalesce(key: String, block: suspend () -> T): T {
        while (true) {
            val existing = inflight[key]
            if (existing != null) {
                metrics?.recordCoalesced()
                return existing.await() as T
            }
            val deferred = CompletableDeferred<Any?>()
            val raced = inflight.putIfAbsent(key, deferred)
            if (raced != null) {
                metrics?.recordCoalesced()
                return raced.await() as T
            }
            return try {
                val result = block()
                deferred.complete(result)
                result
            } catch (e: CancellationException) {
                deferred.cancel(e)
                throw e
            } catch (t: Throwable) {
                deferred.completeExceptionally(t)
                throw t
            } finally {
                inflight.remove(key, deferred)
            }
        }
    }

    fun inflightCount(): Int = inflight.size
}
