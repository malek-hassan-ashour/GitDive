package com.gitdive.app.data.core

import com.gitdive.app.data.model.CacheFreshness
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.KSerializer

/**
 * One emission of a cache-first flow.
 *
 * - [data] is what the UI should render right now. It is never null when a snapshot existed,
 *   even if the network refresh behind it failed.
 * - [isRefreshing] means a network refresh is still running behind the data already shown.
 * - [error] is set only when the refresh failed; a caller that already has data should keep it.
 */
data class CacheFirstEmission<out T>(
    val data: T?,
    val freshness: CacheFreshness,
    val isRefreshing: Boolean,
    val error: Throwable? = null
)

/**
 * Cache-first (offline-first) flow contract used by the screens.
 *
 * Emission order:
 * 1. The persisted snapshot from the multi-layer cache, immediately. A fresh snapshot ends
 *    the flow here; a stale one is shown while the refresh runs (stale-while-revalidate).
 * 2. The refreshed value, after it has been written back to the cache.
 *
 * Nothing here invents a second cache: it reads and writes the existing [MultiLayerCache]
 * (L1 memory + L2 Room `hyper_cache`), so a warm start paints before any network call and
 * an offline start still paints what the user saw last time.
 */
object CacheFirst {

    fun <T : Any> flow(
        cache: MultiLayerCache?,
        key: String,
        serializer: KSerializer<T>,
        policy: CachePolicy,
        forceRefresh: Boolean = false,
        refresh: suspend () -> T
    ): Flow<CacheFirstEmission<T>> = channelFlow {
        val cached = if (cache == null) {
            null
        } else {
            try {
                cache.get(key, serializer)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

        if (cached != null) {
            if (cached.isFresh && !forceRefresh) {
                send(CacheFirstEmission(cached.value, cached.freshness, isRefreshing = false))
                return@channelFlow
            }
            send(CacheFirstEmission(cached.value, cached.freshness, isRefreshing = true))
        }

        val fresh = try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(
                CacheFirstEmission(
                    data = cached?.value,
                    freshness = cached?.freshness ?: CacheFreshness.LIVE_NETWORK,
                    isRefreshing = false,
                    error = e
                )
            )
            return@channelFlow
        }

        cache?.put(key, fresh, serializer, policy)
        send(CacheFirstEmission(fresh, CacheFreshness.LIVE_NETWORK, isRefreshing = false))
    }.flowOn(Dispatchers.IO)
}
