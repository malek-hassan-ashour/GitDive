package com.gitdive.app.data.core

import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.explore.HyperExploreEngine
import com.gitdive.app.data.model.DiscoverWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Silent warm-up of the side screens while the user is still reading Home.
 *
 * Two things make the first tap on Discover or Search feel slow:
 * 1. the F-Droid pre-index download (one HTTP fetch, then cached for 30 minutes), which every
 *    local search and every Discover section needs before it can answer;
 * 2. the first Discover section, which has no snapshot on a cold start.
 *
 * Both are warmed here, off the visible path, and written into the existing multi-layer cache so
 * the tab renders from the snapshot instead of a spinner. Requests are coalesced with the ones a
 * visible screen makes, so this never doubles a network call.
 *
 * Best effort by design: failures are swallowed, nothing is retried, and cancelling the app
 * cancels the warm-up. Library, Downloads and collections already read straight from Room, so
 * there is nothing to prefetch for them.
 */
class StartupPrefetcher(
    private val repository: AppRepository,
    private val explore: HyperExploreEngine? = null,
    private val startDelayMs: Long = DEFAULT_START_DELAY_MS
) {

    suspend fun warm() {
        if (startDelayMs > 0L) delay(startDelayMs)

        quietly { repository.getFDroidFresh(window = DiscoverWindow.THIS_WEEK, limit = 10) }

        val engine = explore ?: return
        quietly {
            engine.loadExplore(
                slug = "all",
                type = CategoryType.ALL,
                window = null,
                page = 1
            ).collect { }
        }
    }

    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A warm-up that fails is the same as one that never ran: never surface it.
        }
    }

    companion object {
        /** Long enough that the home screen's own first requests get the connection pool first. */
        const val DEFAULT_START_DELAY_MS = 1_500L
    }
}
