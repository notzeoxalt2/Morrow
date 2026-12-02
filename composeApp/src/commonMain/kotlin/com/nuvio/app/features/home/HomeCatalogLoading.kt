package com.nuvio.app.features.home

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** Deliver each catalog as soon as it finishes, while keeping the number of requests bounded. */
internal suspend fun <T, R> forEachHomeCatalogResult(
    requests: List<T>,
    maxConcurrent: Int,
    requestTimeoutMillis: Long = HOME_CATALOG_REQUEST_TIMEOUT_MILLIS,
    fetch: suspend (T) -> R,
    onResult: (T, Result<R>) -> Unit,
) = coroutineScope {
    require(maxConcurrent > 0)
    require(requestTimeoutMillis > 0)
    val permits = Semaphore(maxConcurrent)
    val completed = Channel<Pair<T, Result<R>>>(Channel.UNLIMITED)
    requests.forEach { request ->
        launch {
            permits.withPermit {
                val result = try {
                    val outcome = withTimeoutOrNull(requestTimeoutMillis) {
                        HomeCatalogFetchValue(fetch(request))
                    }
                    if (outcome == null) {
                        Result.failure(IllegalStateException("Home catalog request timed out after ${requestTimeoutMillis}ms"))
                    } else {
                        Result.success(outcome.value)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Result.failure(error)
                }
                completed.send(request to result)
            }
        }
    }
    repeat(requests.size) {
        val (request, result) = completed.receive()
        onResult(request, result)
    }
}

internal const val HOME_CATALOG_REQUEST_TIMEOUT_MILLIS = 15_000L

private data class HomeCatalogFetchValue<T>(val value: T)
