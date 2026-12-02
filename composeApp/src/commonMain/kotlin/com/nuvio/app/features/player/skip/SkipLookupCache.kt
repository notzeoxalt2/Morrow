package com.nuvio.app.features.player.skip

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Thread-safe positive cache for skip segments and resolved AnimeSkip identities. */
internal class SkipLookupCache {
    private val mutex = Mutex()
    private val intervals = HashMap<String, List<SkipInterval>>()
    private val animeSkipShowIds = HashMap<String, String>()

    suspend fun intervals(key: String): List<SkipInterval>? = mutex.withLock { intervals[key] }

    /** Empty results may mean an upstream outage, so they must remain retryable. */
    suspend fun rememberIntervals(key: String, value: List<SkipInterval>) {
        if (value.isEmpty()) return
        mutex.withLock { intervals[key] = value }
    }

    suspend fun animeSkipShowId(anilistId: String): String? = mutex.withLock { animeSkipShowIds[anilistId] }

    suspend fun rememberAnimeSkipShowId(anilistId: String, showId: String) {
        if (showId.isBlank()) return
        mutex.withLock { animeSkipShowIds[anilistId] = showId }
    }

    suspend fun clear() = mutex.withLock {
        intervals.clear()
        animeSkipShowIds.clear()
    }
}
