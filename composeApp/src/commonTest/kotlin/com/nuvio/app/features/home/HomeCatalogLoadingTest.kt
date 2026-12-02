package com.nuvio.app.features.home

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeCatalogLoadingTest {
    @Test
    fun fastCatalogAppearsWhileAnotherCatalogIsStillLoading() = runBlocking {
        val releaseSlowCatalog = CompletableDeferred<Unit>()
        val firstPublished = CompletableDeferred<String>()
        val published = mutableListOf<String>()

        val loading = launch {
            forEachHomeCatalogResult(
                requests = listOf("slow", "fast"),
                maxConcurrent = 2,
                fetch = { name ->
                    if (name == "slow") releaseSlowCatalog.await()
                    name
                },
            ) { _, result ->
                val value = result.getOrThrow()
                published += value
                firstPublished.complete(value)
            }
        }

        assertEquals("fast", withTimeout(2_000) { firstPublished.await() })
        assertTrue(loading.isActive)
        releaseSlowCatalog.complete(Unit)
        withTimeout(2_000) { loading.join() }
        assertEquals(listOf("fast", "slow"), published)
    }

    @Test
    fun stalledCatalogTimesOutAndDoesNotHoldTheHomeRefreshOpen() = runBlocking {
        val published = mutableMapOf<String, Result<String>>()
        withTimeout(2_000) {
            forEachHomeCatalogResult(
                requests = listOf("stalled", "fast"),
                maxConcurrent = 2,
                requestTimeoutMillis = 50,
                fetch = { name ->
                    if (name == "stalled") delay(5_000)
                    name
                },
            ) { request, result -> published[request] = result }
        }

        assertEquals("fast", published.getValue("fast").getOrThrow())
        assertTrue(published.getValue("stalled").isFailure)
    }
}
