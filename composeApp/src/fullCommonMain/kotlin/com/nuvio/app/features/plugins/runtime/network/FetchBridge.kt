package com.nuvio.app.features.plugins.runtime.network

import co.touchlab.kermit.Logger
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.plugins.runtime.host.HostModule
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_FETCH_HEADER_VALUE_CHARS = 8 * 1024
private const val FETCH_TRUNCATION_SUFFIX = "\n...[truncated]"

internal class FetchBridge : HostModule {
    private val log = Logger.withTag("PluginRuntime")
    private val json = Json { ignoreUnknownKeys = true }

    override fun register(runtime: QuickJs) {
        runtime.asyncFunction("__native_fetch") { args ->
            val url = args.getOrNull(0)?.toString() ?: ""
            val method = args.getOrNull(1)?.toString() ?: "GET"
            val headersJson = args.getOrNull(2)?.toString() ?: "{}"
            val body = args.getOrNull(3)?.toString() ?: ""
            val followRedirects = args.getOrNull(4) as? Boolean ?: true
            // 29 providers never pass a timeout; 5 s dropped their slower mirror requests on busy
            // phones (AnimeSalt: 1 stream instead of 7). Providers hand back results as soon as
            // they have them, so a longer ceiling only costs time on requests that would fail.
            val timeoutMs = (args.getOrNull(5) as? Number)?.toLong()?.coerceIn(1_000L, 20_000L) ?: 10_000L
            try {
                withTimeoutOrNull(timeoutMs) {
                    if (SharedPluginFetchCache.isShareable(url, method)) {
                        SharedPluginFetchCache.fetch(
                            key = "$method|$url|$followRedirects|$body|${headersJson.withoutUserAgent()}",
                            request = { hedgedSharedFetch(url, method, headersJson, body, followRedirects) },
                            isCacheable = { it.contains("\"status\":200") },
                        )
                    } else {
                        performNativeFetch(url, method, headersJson, body, followRedirects)
                    }
                }
                    ?: JsonObject(mapOf("ok" to JsonPrimitive(false), "status" to JsonPrimitive(0),
                        "statusText" to JsonPrimitive("Request timed out"), "url" to JsonPrimitive(url),
                        "body" to JsonPrimitive(""), "headers" to JsonObject(emptyMap()))).toString()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                log.e(t) { "Fetch bridge error for $method $url" }
                JsonObject(
                    mapOf(
                        "ok" to JsonPrimitive(false),
                        "status" to JsonPrimitive(0),
                        "statusText" to JsonPrimitive(t.message ?: "Fetch failed"),
                        "url" to JsonPrimitive(url),
                        "body" to JsonPrimitive(""),
                        "headers" to JsonObject(emptyMap()),
                    ),
                ).toString()
            }
        }
    }

    /**
     * Shared metadata requests (TMDB etc.) are awaited by dozens of providers at once, so one
     * stalled connection used to stall them all. Give the first attempt ~4 s, then retry on a
     * fresh connection (TMDB via its official api.tmdb.org alias), then a last longer try.
     */
    private suspend fun hedgedSharedFetch(
        url: String,
        method: String,
        headersJson: String,
        body: String,
        followRedirects: Boolean,
    ): String {
        withTimeoutOrNull(4_000L) { performNativeFetch(url, method, headersJson, body, followRedirects) }
            ?.let { return it }
        val alternate = if (url.contains("://api.themoviedb.org/")) {
            url.replaceFirst("://api.themoviedb.org/", "://api.tmdb.org/")
        } else {
            url
        }
        log.w { "Shared fetch slow, retrying: ${url.substringBefore('?')}" }
        withTimeoutOrNull(6_000L) { performNativeFetch(alternate, method, headersJson, body, followRedirects) }
            ?.let { return it }
        return performNativeFetch(url, method, headersJson, body, followRedirects)
    }

    private suspend fun performNativeFetch(
        url: String,
        method: String,
        headersJson: String,
        body: String,
        followRedirects: Boolean,
    ): String {
        val headers = parseHeaders(headersJson).toMutableMap()
        if (!headers.containsKey("User-Agent")) {
            headers["User-Agent"] = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        }

        val response = httpRequestRaw(
            method = method,
            url = url,
            headers = headers,
            body = body,
            followRedirects = followRedirects,
            // Long-running anime catalogs exceed the general addon response cap.
            // Keep plugin fetches bounded while allowing complete episode JSON.
            maxResponseBodyBytes = 8 * 1024 * 1024,
        )

        val responseHeaders = response.headers.mapKeys { (key, _) -> key.lowercase() }
            .mapValues { (_, value) -> truncateString(value, MAX_FETCH_HEADER_VALUE_CHARS) }
        val result = JsonObject(
            mapOf(
                "ok" to JsonPrimitive(response.status in 200..299),
                "status" to JsonPrimitive(response.status),
                "url" to JsonPrimitive(response.url),
                "statusText" to JsonPrimitive(response.statusText),
                "body" to JsonPrimitive(response.body),
                "bodyBase64" to JsonPrimitive(response.bodyBase64.orEmpty()),
                "headers" to JsonObject(responseHeaders.mapValues { JsonPrimitive(it.value) }),
            ),
        )
        return result.toString()
    }

    private fun String.withoutUserAgent(): String =
        parseHeaders(this).filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            .entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }

    private fun parseHeaders(headersJson: String): Map<String, String> {
        return runCatching {
            val obj = json.parseToJsonElement(headersJson) as? JsonObject ?: JsonObject(emptyMap())
            obj.entries
                .mapNotNull { (key, value) ->
                    value.jsonPrimitive.contentOrNull?.let { key to it }
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    private fun truncateString(value: String, maxChars: Int): String {
        if (value.length <= maxChars) return value
        val end = maxChars - FETCH_TRUNCATION_SUFFIX.length
        if (end <= 0) return FETCH_TRUNCATION_SUFFIX.take(maxChars)
        return value.substring(0, end) + FETCH_TRUNCATION_SUFFIX
    }
}
