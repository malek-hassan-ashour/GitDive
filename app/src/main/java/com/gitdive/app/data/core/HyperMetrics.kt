package com.gitdive.app.data.core

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, privacy-safe in-memory telemetry for HyperSpeed performance tuning.
 * Never persisted, never sent over the network — used strictly for diagnostics & tests.
 */
data class HyperMetricsSnapshot(
    val l1Hits: Int,
    val l2Hits: Int,
    val networkFetches: Int,
    val coalescedRequests: Int,
    val cancelledJobs: Int,
    val lastSearchFirstResultMs: Long,
    val lastSearchCompleteMs: Long,
    val lastExploreFirstResultMs: Long,
    val lastExploreCompleteMs: Long,
    val rateLimitHits: Int
)

class HyperMetrics {
    private val l1Hits = AtomicInteger(0)
    private val l2Hits = AtomicInteger(0)
    private val networkFetches = AtomicInteger(0)
    private val coalescedRequests = AtomicInteger(0)
    private val cancelledJobs = AtomicInteger(0)
    private val rateLimitHits = AtomicInteger(0)
    private val lastSearchFirstMs = AtomicLong(-1L)
    private val lastSearchCompleteMs = AtomicLong(-1L)
    private val lastExploreFirstMs = AtomicLong(-1L)
    private val lastExploreCompleteMs = AtomicLong(-1L)

    fun recordL1Hit() { l1Hits.incrementAndGet() }
    fun recordL2Hit() { l2Hits.incrementAndGet() }
    fun recordNetworkFetch() { networkFetches.incrementAndGet() }
    fun recordCoalesced() { coalescedRequests.incrementAndGet() }
    fun recordCancelled() { cancelledJobs.incrementAndGet() }
    fun recordRateLimitHit() { rateLimitHits.incrementAndGet() }

    fun recordSearchFirstResult(ms: Long) { lastSearchFirstMs.set(ms) }
    fun recordSearchComplete(ms: Long) { lastSearchCompleteMs.set(ms) }
    fun recordExploreFirstResult(ms: Long) { lastExploreFirstMs.set(ms) }
    fun recordExploreComplete(ms: Long) { lastExploreCompleteMs.set(ms) }

    fun snapshot(): HyperMetricsSnapshot = HyperMetricsSnapshot(
        l1Hits = l1Hits.get(),
        l2Hits = l2Hits.get(),
        networkFetches = networkFetches.get(),
        coalescedRequests = coalescedRequests.get(),
        cancelledJobs = cancelledJobs.get(),
        lastSearchFirstResultMs = lastSearchFirstMs.get(),
        lastSearchCompleteMs = lastSearchCompleteMs.get(),
        lastExploreFirstResultMs = lastExploreFirstMs.get(),
        lastExploreCompleteMs = lastExploreCompleteMs.get(),
        rateLimitHits = rateLimitHits.get()
    )

    fun reset() {
        l1Hits.set(0)
        l2Hits.set(0)
        networkFetches.set(0)
        coalescedRequests.set(0)
        cancelledJobs.set(0)
        rateLimitHits.set(0)
        lastSearchFirstMs.set(-1L)
        lastSearchCompleteMs.set(-1L)
        lastExploreFirstMs.set(-1L)
        lastExploreCompleteMs.set(-1L)
    }
}
