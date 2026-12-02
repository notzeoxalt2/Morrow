package com.nuvio.app.features.anime

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A valid response may cache an unclassified episode; transport failures remain retryable. */
internal data class AnimeEpisodeClassificationLookup(
    val value: AnimeEpisodeClassification?,
    val cacheable: Boolean,
)

/** Shares one in-flight lookup for an episode across player surfaces and concurrent callers. */
internal class AnimeEpisodeClassificationCache {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val values = HashMap<String, AnimeEpisodeClassification?>()
    private val inFlight = HashMap<String, Deferred<AnimeEpisodeClassificationLookup>>()

    suspend fun get(
        key: String,
        loader: suspend () -> AnimeEpisodeClassificationLookup,
    ): AnimeEpisodeClassification? {
        val lookup = mutex.withLock {
            if (values.containsKey(key)) {
                Cached(values[key])
            } else {
                val request = inFlight[key] ?: scope.async {
                    loader().also { result ->
                        if (result.cacheable) {
                            mutex.withLock { values[key] = result.value }
                        }
                    }
                }.also { inFlight[key] = it }
                Pending(request)
            }
        }

        return when (lookup) {
            is Cached -> lookup.value
            is Pending -> try {
                lookup.request.await().value
            } finally {
                if (lookup.request.isCompleted) {
                    mutex.withLock {
                        if (inFlight[key] === lookup.request) inFlight.remove(key)
                    }
                }
            }
        }
    }

    suspend fun clear() {
        val requests = mutex.withLock {
            values.clear()
            inFlight.values.toList().also { inFlight.clear() }
        }
        requests.forEach { it.cancel() }
    }

    private sealed interface Lookup
    private data class Cached(val value: AnimeEpisodeClassification?) : Lookup
    private data class Pending(val request: Deferred<AnimeEpisodeClassificationLookup>) : Lookup
}
