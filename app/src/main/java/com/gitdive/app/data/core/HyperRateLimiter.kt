package com.gitdive.app.data.core

import okhttp3.Headers
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Header-driven rate-limit tracker shared across HyperSearch and HyperExplore.
 * Prevents aggressive retry loops when GitHub's anonymous or token quota is exhausted.
 */
class HyperRateLimiter {

    private val remaining = AtomicInteger(Int.MAX_VALUE)
    private val resetAtMs = AtomicLong(0L)
    private val searchRemaining = AtomicInteger(Int.MAX_VALUE)
    private val searchResetAtMs = AtomicLong(0L)

    fun updateFromHeaders(headers: Headers, isSearchEndpoint: Boolean) {
        val rem = headers["X-RateLimit-Remaining"]?.toIntOrNull()
        val resetSec = headers["X-RateLimit-Reset"]?.toLongOrNull()
        val retryAfterSec = headers["Retry-After"]?.toLongOrNull()

        val computedResetMs = when {
            retryAfterSec != null && retryAfterSec > 0L ->
                System.currentTimeMillis() + retryAfterSec * 1000L
            resetSec != null && resetSec > 0L ->
                resetSec * 1000L
            else -> 0L
        }

        if (isSearchEndpoint) {
            if (rem != null) searchRemaining.set(rem)
            if (computedResetMs > 0L) searchResetAtMs.set(computedResetMs)
        } else {
            if (rem != null) remaining.set(rem)
            if (computedResetMs > 0L) resetAtMs.set(computedResetMs)
        }
    }

    fun markLimited(isSearchEndpoint: Boolean, fallbackWaitMs: Long = 30_000L) {
        val until = System.currentTimeMillis() + fallbackWaitMs
        if (isSearchEndpoint) {
            searchRemaining.set(0)
            if (searchResetAtMs.get() < System.currentTimeMillis()) {
                searchResetAtMs.set(until)
            }
        } else {
            remaining.set(0)
            if (resetAtMs.get() < System.currentTimeMillis()) {
                resetAtMs.set(until)
            }
        }
    }

    fun isBlocked(isSearchEndpoint: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        val rem = if (isSearchEndpoint) searchRemaining.get() else remaining.get()
        val reset = if (isSearchEndpoint) searchResetAtMs.get() else resetAtMs.get()
        if (reset > 0L && nowMs >= reset) {
            // Reset window elapsed — allow requests again.
            if (isSearchEndpoint) {
                searchRemaining.set(Int.MAX_VALUE)
                searchResetAtMs.set(0L)
            } else {
                remaining.set(Int.MAX_VALUE)
                resetAtMs.set(0L)
            }
            return false
        }
        return rem == 0 && nowMs < reset
    }

    fun remainingWaitMs(isSearchEndpoint: Boolean, nowMs: Long = System.currentTimeMillis()): Long {
        if (!isBlocked(isSearchEndpoint, nowMs)) return 0L
        val reset = if (isSearchEndpoint) searchResetAtMs.get() else resetAtMs.get()
        return (reset - nowMs).coerceAtLeast(0L)
    }

    fun reset() {
        remaining.set(Int.MAX_VALUE)
        resetAtMs.set(0L)
        searchRemaining.set(Int.MAX_VALUE)
        searchResetAtMs.set(0L)
    }
}
