package com.nuvio.app.features.anime

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class AnimeMetadataSingleFlightTest {
    @Test
    fun concurrentEnrichmentForSameTitleSharesOneRequest() = runTest {
        val coordinator = AnimeMetadataSingleFlight<String>()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<String?>()
        var loaderCalls = 0

        val first = async {
            coordinator.run("anime:rezero") {
                loaderCalls++
                started.complete(Unit)
                release.await()
            }
        }
        started.await()
        val second = async {
            coordinator.run("anime:rezero") {
                loaderCalls++
                "unexpected duplicate"
            }
        }
        runCurrent()
        release.complete("mapped")

        assertEquals("mapped", first.await())
        assertEquals("mapped", second.await())
        assertEquals(1, loaderCalls)
    }

    @Test
    fun cancellingOneWaiterDoesNotCancelSharedEnrichment() = runTest {
        val coordinator = AnimeMetadataSingleFlight<String>()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<String?>()
        var loaderCalls = 0

        val first = launch {
            coordinator.run("anime:rezero", operationTimeoutMs = 5_000L) {
                loaderCalls++
                started.complete(Unit)
                release.await()
            }
        }
        started.await()
        first.cancelAndJoin()

        val second = async {
            coordinator.run("anime:rezero", operationTimeoutMs = 5_000L) {
                loaderCalls++
                "unexpected duplicate"
            }
        }
        runCurrent()
        release.complete("mapped")

        assertEquals("mapped", second.await())
        assertEquals(1, loaderCalls)
    }

    @Test
    fun failedRequestIsRemovedSoNextLookupCanRetry() = runTest {
        val coordinator = AnimeMetadataSingleFlight<String>()

        assertFailsWith<IllegalStateException> {
            coordinator.run("anime:rezero") { error("temporary API failure") }
        }

        assertEquals("mapped on retry", coordinator.run("anime:rezero") { "mapped on retry" })
    }
}
