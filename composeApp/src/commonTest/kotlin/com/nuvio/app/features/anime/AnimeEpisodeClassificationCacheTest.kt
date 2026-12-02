package com.nuvio.app.features.anime

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnimeEpisodeClassificationCacheTest {
    @Test
    fun concurrentCallersShareOneEpisodeLookup() = runBlocking {
        val cache = AnimeEpisodeClassificationCache()
        val loaderStarted = CompletableDeferred<Unit>()
        val finishLoader = CompletableDeferred<Unit>()
        var calls = 0

        val requests = List(8) {
            async {
                cache.get("1735:73") {
                    calls += 1
                    loaderStarted.complete(Unit)
                    finishLoader.await()
                    AnimeEpisodeClassificationLookup(AnimeEpisodeClassification.Filler, cacheable = true)
                }
            }
        }

        loaderStarted.await()
        finishLoader.complete(Unit)

        assertEquals(List(8) { AnimeEpisodeClassification.Filler }, requests.awaitAll())
        assertEquals(1, calls)
    }

    @Test
    fun validUnclassifiedEpisodeIsCachedButTransportFailureCanRetry() = runBlocking {
        val cache = AnimeEpisodeClassificationCache()
        var calls = 0

        assertNull(cache.get("1735:1") {
            calls += 1
            AnimeEpisodeClassificationLookup(value = null, cacheable = true)
        })
        assertNull(cache.get("1735:1") {
            calls += 1
            AnimeEpisodeClassificationLookup(value = AnimeEpisodeClassification.Filler, cacheable = true)
        })
        assertEquals(1, calls)

        assertNull(cache.get("1735:2") {
            calls += 1
            AnimeEpisodeClassificationLookup(value = null, cacheable = false)
        })
        assertEquals(AnimeEpisodeClassification.Recap, cache.get("1735:2") {
            calls += 1
            AnimeEpisodeClassificationLookup(value = AnimeEpisodeClassification.Recap, cacheable = true)
        })
        assertEquals(3, calls)
    }
}
