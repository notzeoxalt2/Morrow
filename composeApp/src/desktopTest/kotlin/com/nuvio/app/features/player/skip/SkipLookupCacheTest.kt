package com.nuvio.app.features.player.skip

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SkipLookupCacheTest {
    @Test
    fun emptySkipLookupRemainsRetryable() = runBlocking {
        val cache = SkipLookupCache()

        cache.rememberIntervals("show:1:1", emptyList())
        assertNull(cache.intervals("show:1:1"))

        val recovered = listOf(SkipInterval(90.0, 120.0, "intro", "aniskip"))
        cache.rememberIntervals("show:1:1", recovered)
        assertEquals(recovered, cache.intervals("show:1:1"))
    }

    @Test
    fun cachesOnlyResolvedAnimeSkipIdsAndClearRemovesBothCaches() = runBlocking {
        val cache = SkipLookupCache()
        val segments = listOf(SkipInterval(90.0, 120.0, "intro", "animeskip"))

        cache.rememberAnimeSkipShowId("anilist:21", "show-1")
        cache.rememberIntervals("anilist:21:1:1", segments)
        assertEquals("show-1", cache.animeSkipShowId("anilist:21"))
        assertEquals(segments, cache.intervals("anilist:21:1:1"))

        cache.clear()
        assertNull(cache.animeSkipShowId("anilist:21"))
        assertNull(cache.intervals("anilist:21:1:1"))
    }
}
