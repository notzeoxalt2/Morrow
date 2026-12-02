package com.nuvio.app.features.anime

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Coalesces concurrent enrichment work for the same title without caching stale results. */
internal class AnimeMetadataSingleFlight<T> {
    private data class Decision<T>(
        val deferred: CompletableDeferred<T?>,
        val ownsRequest: Boolean,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<T?>>()

    suspend fun run(
        key: String,
        operationTimeoutMs: Long? = null,
        loader: suspend () -> T?,
    ): T? {
        val decision = mutex.withLock {
            inFlight[key]?.let { return@withLock Decision(it, ownsRequest = false) }
            CompletableDeferred<T?>().also { inFlight[key] = it }
                .let { Decision(it, ownsRequest = true) }
        }

        if (decision.ownsRequest) {
            scope.launch {
                try {
                    val value = if (operationTimeoutMs != null) {
                        withTimeoutOrNull(operationTimeoutMs.coerceAtLeast(1L)) { loader() }
                    } else {
                        loader()
                    }
                    decision.deferred.complete(value)
                } catch (_: CancellationException) {
                    // The shared operation is detached from an individual waiter. If its own
                    // dependency cancels, report a retryable miss to every waiter instead of
                    // propagating cancellation into whichever caller happened to start it.
                    decision.deferred.complete(null)
                } catch (error: Throwable) {
                    decision.deferred.completeExceptionally(error)
                } finally {
                    mutex.withLock {
                        if (inFlight[key] === decision.deferred) inFlight.remove(key)
                    }
                }
            }
        }

        // Cancelling a caller only cancels its wait; the shared request keeps its own lifetime.
        return decision.deferred.await()
    }
}
