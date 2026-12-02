package com.nuvio.app.features.plugins.runtime.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Nearly every provider script starts by asking the same metadata APIs (TMDB,
 * AniList, ani.zip, ...) the exact same question. Opening one episode used to
 * fire 30+ identical TMDB requests at once; they queued behind the HTTP
 * client's per-host limit and the plugins' short fetch timeouts expired while
 * waiting, which is why a fresh anime lookup could take minutes.
 *
 * Identical requests to those hosts are now collapsed into one in-flight call
 * (single-flight) and successful answers are reused for a few minutes.
 * The shared request runs in its own scope so one plugin timing out does not
 * cancel the answer every other plugin is waiting for.
 */
internal object SharedPluginFetchCache {
    private const val TTL_MS = 10 * 60 * 1000L
    private const val MAX_ENTRIES = 400
    private const val MAX_CACHED_RESPONSE_CHARS = 2 * 1024 * 1024

    private val shareableHosts = listOf(
        "api.themoviedb.org",
        "graphql.anilist.co",
        "api.ani.zip",
        "api.jikan.moe",
        "kitsu.io",
        "kitsu.app",
        "arm.haglund.dev",
        "api.malsync.moe",
        "raw.githubusercontent.com",
        "v3-cinemeta.strem.io",
        "cinemeta-live.strem.io",
        "api.tvmaze.com",
    )

    private class Entry(val response: String, val storedAt: TimeMark)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val cache = LinkedHashMap<String, Entry>()
    private val inFlight = HashMap<String, Deferred<String>>()

    fun isShareable(url: String, method: String): Boolean {
        val upper = method.uppercase()
        if (upper != "GET" && upper != "POST") return false
        val host = url.substringAfter("://", "").substringBefore('/').substringBefore('?')
            .substringBefore(':').lowercase()
        if (host.isEmpty()) return false
        // AniList is GraphQL over POST; other hosts only cache GETs.
        if (upper == "POST" && host != "graphql.anilist.co") return false
        return shareableHosts.any { host == it || host.endsWith(".$it") }
    }

    suspend fun fetch(
        key: String,
        request: suspend () -> String,
        isCacheable: (String) -> Boolean,
    ): String {
        val deferred = lock.withLock {
            cache[key]?.let { entry ->
                if (entry.storedAt.elapsedNow().inWholeMilliseconds < TTL_MS) return entry.response
                cache.remove(key)
            }
            inFlight[key] ?: scope.async {
                try {
                    val response = request()
                    if (response.length <= MAX_CACHED_RESPONSE_CHARS && isCacheable(response)) {
                        lock.withLock {
                            cache[key] = Entry(response, TimeSource.Monotonic.markNow())
                            while (cache.size > MAX_ENTRIES) {
                                cache.remove(cache.keys.first())
                            }
                        }
                    }
                    response
                } finally {
                    lock.withLock { inFlight.remove(key) }
                }
            }.also { inFlight[key] = it }
        }
        return deferred.await()
    }
}
