package com.nuvio.app.features.streams

import androidx.compose.runtime.*
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.time.TimeSource

internal enum class SourceReadiness(val label: String) {
    VERIFIED("● Verified by provider"),
    CHECKING("Checking media URL…"),
    REACHABLE("● URL responds · playback unverified"),
    FAILED("● Media URL unavailable"),
    UNKNOWN("○ Could not verify"),
    RESOLVE("○ Checked when resolved"),
    EXTERNAL("○ Opens external page · playback unverified"),
}

// An HTTP media response is not a guarantee that this device can decode it.
internal fun classifySourceResponse(response: RawHttpResponse): SourceReadiness {
    if (response.status !in 200..299) return SourceReadiness.FAILED
    val type = response.headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value.orEmpty().lowercase()
    val text = response.body.trimStart()
    if (type.contains("text/html") || text.startsWith("<!doctype html", true) || text.startsWith("<html", true)) return SourceReadiness.FAILED
    if (text.startsWith("#EXTM3U") || text.contains("<MPD") || type.startsWith("video/") || type.contains("mpegurl") || type.contains("dash+xml")) return SourceReadiness.REACHABLE
    return SourceReadiness.UNKNOWN
}

/** Share concurrent readiness probes for identical URLs and cache recent results. */
internal class SourceReadinessCheckCoordinator(
    maxConcurrentRequests: Int = 4,
    private val cacheTtlSeconds: Long = 60,
    private val maxCacheEntries: Int = 128,
) {
    private data class Cached(val value: SourceReadiness, val time: kotlin.time.TimeMark)
    private data class Decision(
        val cached: SourceReadiness? = null,
        val pending: CompletableDeferred<SourceReadiness>? = null,
        val ownsRequest: Boolean = false,
    )

    private val cache = linkedMapOf<String, Cached>()
    private val inFlight = mutableMapOf<String, CompletableDeferred<SourceReadiness>>()
    private val mutex = Mutex()
    private val requests = Semaphore(maxConcurrentRequests.coerceAtLeast(1))

    suspend fun check(key: String, loader: suspend () -> SourceReadiness): SourceReadiness {
        val decision = mutex.withLock {
            cache[key]?.takeIf { it.time.elapsedNow().inWholeSeconds < cacheTtlSeconds }
                ?.let { return@withLock Decision(cached = it.value) }

            val pending = inFlight[key]
            if (pending != null) {
                Decision(pending = pending)
            } else {
                CompletableDeferred<SourceReadiness>().also { inFlight[key] = it }
                    .let { Decision(pending = it, ownsRequest = true) }
            }
        }
        decision.cached?.let { return it }
        val pending = checkNotNull(decision.pending)
        if (!decision.ownsRequest) return pending.await()

        val result = try {
            requests.withPermit { loader() }
        } catch (cancelled: CancellationException) {
            finish(key, pending, SourceReadiness.UNKNOWN, cacheResult = false)
            throw cancelled
        } catch (_: Exception) {
            SourceReadiness.UNKNOWN
        }
        finish(key, pending, result, cacheResult = true)
        return result
    }

    private suspend fun finish(
        key: String,
        pending: CompletableDeferred<SourceReadiness>,
        result: SourceReadiness,
        cacheResult: Boolean,
    ) {
        mutex.withLock {
            if (inFlight[key] !== pending) return@withLock
            inFlight.remove(key)
            if (cacheResult && maxCacheEntries > 0) {
                while (cache.size >= maxCacheEntries) cache.remove(cache.keys.first())
                cache[key] = Cached(result, TimeSource.Monotonic.markNow())
            }
            pending.complete(result)
        }
    }
}

internal object SourceReadinessChecks {
    private val coordinator = SourceReadinessCheckCoordinator()
    suspend fun check(stream: StreamItem): SourceReadiness {
        if (stream.shouldOpenExternally) return SourceReadiness.EXTERNAL
        val url = stream.playableDirectUrl ?: return SourceReadiness.RESOLVE
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            return SourceReadiness.UNKNOWN
        }
        if (stream.clientResolve != null) return SourceReadiness.RESOLVE
        // The provider already verified this link (e.g. 4KHDHub's ✅): no need to re-check.
        val label = listOfNotNull(stream.name, stream.title, stream.description).joinToString(" ")
        when (stream.behaviorHints.morrowCheck?.lowercase()) {
            "ok" -> return SourceReadiness.VERIFIED
            "responds" -> return SourceReadiness.REACHABLE
        }
        if ("✅" in label) return SourceReadiness.VERIFIED
        // Google "instant" download links only allow a couple of requests before they expire:
        // don't spend one on a check, keep them for playback.
        if (url.contains("video-downloads.googleusercontent.com", ignoreCase = true)) return SourceReadiness.UNKNOWN
        val headers = stream.behaviorHints.proxyHeaders?.request.orEmpty()
        val key = buildString {
            append(url)
            headers.entries.sortedBy { it.key.lowercase() }.forEach { (name, value) ->
                append('|').append(name.length).append(':').append(name)
                append(value.length).append(':').append(value)
            }
        }
        // Cap the whole wait (queue included): with dozens of streams the badge used to sit on
        // "Checking media URL…" for 20 s+ while checks queued behind each other.
        return withTimeoutOrNull(4_000) { coordinator.check(key) {
            try {
                withTimeoutOrNull(1_500) {
                    val response = httpRequestRaw("GET", url,
                        headers.filterKeys { !it.equals("Range", true) } + ("Range" to "bytes=0-2047"),
                        "", maxResponseBodyBytes = 2048)
                    classifySourceResponse(response)
                } ?: SourceReadiness.UNKNOWN
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { SourceReadiness.UNKNOWN }
        } } ?: SourceReadiness.UNKNOWN
    }
}

/** Background link check for one card; never delays showing the card. */
@Composable
internal fun rememberSourceReadiness(stream: StreamItem): SourceReadiness {
    var status by remember(stream.playableDirectUrl, stream.behaviorHints.proxyHeaders?.request) { mutableStateOf(SourceReadiness.CHECKING) }
    LaunchedEffect(stream.playableDirectUrl, stream.behaviorHints.proxyHeaders?.request) { status = SourceReadinessChecks.check(stream) }
    return status
}

/** Whole-card colour: green = works well, yellow = playable with issues, red = known trouble. */
internal enum class StreamHealth { NEUTRAL, GOOD, ISSUES, BAD }

internal fun streamHealth(stream: StreamItem, status: SourceReadiness): StreamHealth = when {
    status == SourceReadiness.FAILED -> StreamHealth.BAD
    (stream.behaviorHints.morrowSpeedMBps ?: Double.MAX_VALUE) < 0.2 -> StreamHealth.BAD
    // Can't skip at all: red, so it reads as a last resort next to links that seek.
    stream.isKnownUnseekable() && stream.behaviorHints.morrowSeekUrl == null -> StreamHealth.BAD
    stream.behaviorHints.morrowSlow == true ||
        (stream.behaviorHints.morrowSpeedMBps ?: Double.MAX_VALUE) < 0.5 -> StreamHealth.ISSUES
    status == SourceReadiness.VERIFIED -> StreamHealth.GOOD
    status == SourceReadiness.REACHABLE || status == SourceReadiness.UNKNOWN -> StreamHealth.ISSUES
    else -> StreamHealth.NEUTRAL
}

internal fun StreamHealth.tint(): Color? = when (this) {
    StreamHealth.GOOD -> Color(0xFF2E9E4F)
    StreamHealth.ISSUES -> Color(0xFFE0A800)
    StreamHealth.BAD -> Color(0xFFD32F2F)
    StreamHealth.NEUTRAL -> null
}

@Composable
internal fun SourceReadinessBadge(stream: StreamItem, status: SourceReadiness = rememberSourceReadiness(stream)) {
    // These hosts ignore byte ranges: the link plays from the start; far jumps switch to another copy.
    val noSeek = if (stream.isKnownUnseekable() && stream.behaviorHints.morrowSeekUrl == null) " · No seek" else ""
    Text(status.label + noSeek, fontSize = 11.sp, color = when {
        noSeek.isNotEmpty() -> Color(0xFFFF6B6B)
        status == SourceReadiness.VERIFIED -> Color(0xFF46D369)
        status == SourceReadiness.REACHABLE -> Color(0xFF83D9A3)
        status == SourceReadiness.FAILED -> Color(0xFFFFA6A6)
        else -> Color(0xFFA8A8A8)
    })
}
