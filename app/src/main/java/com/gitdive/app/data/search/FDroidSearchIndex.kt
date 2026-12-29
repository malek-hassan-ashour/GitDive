package com.gitdive.app.data.search

import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.util.Fmt

/**
 * Pre-computed, allocation-free searchable index for F-Droid index-v2 entries.
 * Lowercase strings and epoch timestamps are computed ONCE on Dispatchers.Default
 * so every subsequent search and recency window filter runs in sub-millisecond time.
 */
class FDroidSearchIndex private constructor(
    private val entries: Array<IndexedEntry>,
    private val recencyOrder: IntArray
) {
    private class IndexedEntry(
        val info: FDroidPackageInfo,
        val nameLower: String,
        val summaryLower: String,
        val pkgLower: String,
        val updatedAtMs: Long
    )

    val size: Int get() = entries.size

    fun findByPackage(packageName: String): FDroidPackageInfo? {
        val target = packageName.lowercase()
        for (e in entries) {
            if (e.pkgLower == target) return e.info
        }
        return null
    }

    /** Fast ranked substring search with zero per-item string allocations. */
    fun search(rawQuery: String, limit: Int = 25): List<FDroidPackageInfo> {
        val q = rawQuery.trim().lowercase()
        if (q.length < 2 || entries.isEmpty()) return emptyList()

        val matches = ArrayList<Pair<Int, FDroidPackageInfo>>(limit.coerceAtMost(64))
        for (e in entries) {
            val score = when {
                e.nameLower == q || e.pkgLower == q -> 100
                e.nameLower.startsWith(q) -> 80
                e.pkgLower.endsWith(".$q") -> 75
                e.nameLower.contains(q) -> 55
                e.pkgLower.contains(q) -> 40
                e.summaryLower.contains(q) -> 20
                else -> 0
            }
            if (score > 0) {
                matches.add(score to e.info)
            }
        }
        if (matches.size > 1) {
            matches.sortWith(compareByDescending<Pair<Int, FDroidPackageInfo>> { it.first }
                .thenBy { it.second.name.length })
        }
        return if (matches.size <= limit) matches.map { it.second }
        else matches.subList(0, limit).map { it.second }
    }

    /** Instant recency-window slice using pre-sorted epoch index (O(K) exit on cutoff). */
    fun updatedSince(cutoffEpochMs: Long, limit: Int = 30): List<FDroidPackageInfo> {
        if (recencyOrder.isEmpty() || limit <= 0) return emptyList()
        val out = ArrayList<FDroidPackageInfo>(limit.coerceAtMost(recencyOrder.size))
        for (idx in recencyOrder) {
            val e = entries[idx]
            if (e.updatedAtMs < cutoffEpochMs) break
            out.add(e.info)
            if (out.size >= limit) break
        }
        return out
    }

    fun rawEntries(): List<FDroidPackageInfo> = entries.map { it.info }

    companion object {
        val EMPTY = FDroidSearchIndex(emptyArray(), IntArray(0))

        fun build(items: List<FDroidPackageInfo>): FDroidSearchIndex {
            if (items.isEmpty()) return EMPTY
            val arr = Array(items.size) { i ->
                val info = items[i]
                IndexedEntry(
                    info = info,
                    nameLower = info.name.lowercase(),
                    summaryLower = info.summary.lowercase(),
                    pkgLower = info.packageName.lowercase(),
                    updatedAtMs = Fmt.parseEpochMs(info.lastUpdatedIso)
                )
            }
            val order = Array(arr.size) { it }
            order.sortWith { a, b -> arr[b].updatedAtMs.compareTo(arr[a].updatedAtMs) }
            val primitiveOrder = IntArray(order.size) { order[it] }
            return FDroidSearchIndex(arr, primitiveOrder)
        }
    }
}
