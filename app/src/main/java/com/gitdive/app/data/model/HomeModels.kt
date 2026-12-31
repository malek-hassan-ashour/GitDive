package com.gitdive.app.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Persisted snapshot of the home screen, so a warm start paints the featured card and the
 * trending list before any network call. Cached under the existing multi-layer cache.
 */
@Immutable
@Serializable
data class HomeFeedSnapshot(
    val featured: RepoCard? = null,
    val trending: List<RepoCard> = emptyList(),
    val cachedAtMs: Long = 0L
)
