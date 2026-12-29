package com.gitdive.app.data.core

import java.util.LinkedHashMap

/**
 * Thread-safe O(1) access-order LRU memory cache (L1).
 * Tracks both fresh expiration and stale-while-revalidate expiration timestamps.
 */
class LruMemoryCache<V>(
    private val maxEntries: Int = 256
) {
    data class Entry<V>(
        val value: V,
        val cachedAt: Long,
        val freshUntil: Long,
        val staleUntil: Long
    )

    private val lock = Any()
    private val map = object : LinkedHashMap<String, Entry<V>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry<V>>?): Boolean {
            return size > maxEntries
        }
    }

    fun get(key: String, nowMs: Long = System.currentTimeMillis()): Entry<V>? = synchronized(lock) {
        val entry = map[key] ?: return null
        if (nowMs >= entry.staleUntil) {
            map.remove(key)
            return null
        }
        entry
    }

    fun put(key: String, value: V, freshTtlMs: Long, staleTtlMs: Long, nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            map[key] = Entry(
                value = value,
                cachedAt = nowMs,
                freshUntil = nowMs + freshTtlMs,
                staleUntil = nowMs + staleTtlMs.coerceAtLeast(freshTtlMs)
            )
        }
    }

    fun remove(key: String) = synchronized(lock) {
        map.remove(key)
    }

    fun clear() = synchronized(lock) {
        map.clear()
    }

    fun size(): Int = synchronized(lock) { map.size }
}
