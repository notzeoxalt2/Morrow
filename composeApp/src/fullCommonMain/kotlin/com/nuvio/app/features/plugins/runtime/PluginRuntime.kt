package com.nuvio.app.features.plugins.runtime

import co.touchlab.kermit.Logger
import com.nuvio.app.features.plugins.PluginRuntimeResult
import com.nuvio.app.features.plugins.PluginStorage
import com.nuvio.app.features.plugins.PLUGIN_DEFAULT_EXECUTION_TIMEOUT_MS
import com.nuvio.app.features.plugins.MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS
import com.nuvio.app.features.plugins.MAX_BACKGROUND_PLUGIN_LOOKUPS
import com.nuvio.app.features.plugins.BackgroundPluginLookupKey
import com.nuvio.app.features.plugins.pluginExecutionTimeoutMs
import com.nuvio.app.features.streams.normalizeStreamUrl
import com.nuvio.app.features.plugins.runtime.crypto.CryptoBridge
import com.nuvio.app.features.plugins.runtime.dom.DomBridge
import com.nuvio.app.features.plugins.runtime.host.HostApiRegistry
import com.nuvio.app.features.plugins.runtime.host.HostFunctions
import com.nuvio.app.features.plugins.runtime.js.JsBindings
import com.nuvio.app.features.plugins.runtime.js.JsRuntime
import com.nuvio.app.features.plugins.runtime.network.FetchBridge
import com.nuvio.app.features.plugins.runtime.network.UrlBridge
import com.nuvio.app.features.plugins.runtime.wasm.WasmBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.generic_unknown
import org.jetbrains.compose.resources.getString

// Each plugin owns a native QuickJS context. Keeping the fan-out below the common
// scraper count avoids allocating dozens of native runtimes at once, which can
// starve desktop UI work and push otherwise-fast provider scripts past timeout.
internal const val PLUGIN_TIMEOUT_MS = PLUGIN_DEFAULT_EXECUTION_TIMEOUT_MS

internal object PluginRuntime {
    private val log = Logger.withTag("PluginRuntime")
    private val json = Json { ignoreUnknownKeys = true }
    private val scraperSemaphore = Semaphore(MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS)
    private val backgroundSemaphore = Semaphore(MAX_BACKGROUND_PLUGIN_LOOKUPS)
    private val searchPaused = MutableStateFlow(false)

    fun setSearchPaused(paused: Boolean) {
        searchPaused.value = paused
    }

    suspend fun executePlugin(
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        scraperId: String,
        respectSearchPause: Boolean = true,
        callContext: Map<String, String> = emptyMap(),
    ): List<PluginRuntimeResult> {
        suspend fun run(): List<PluginRuntimeResult> {
            val scraperSettingsJson = PluginStorage.loadScraperSettings(scraperId) ?: "{}"
            val scraperSettingsMap = runCatching {
                json.decodeFromString<Map<String, JsonElement>>(scraperSettingsJson)
            }.getOrElse { emptyMap() }

            val permits = if (currentCoroutineContext()[BackgroundPluginLookupKey] != null) {
                backgroundSemaphore
            } else {
                scraperSemaphore
            }
            return permits.withPermit {
                withContext(pluginDispatcher) {
                    withTimeout(pluginExecutionTimeoutMs(scraperId)) {
                        executePluginInternal(
                            code = code,
                            tmdbId = tmdbId,
                            mediaType = mediaType,
                            season = season,
                            episode = episode,
                            scraperId = scraperId,
                            scraperSettings = scraperSettingsMap,
                            callContext = callContext,
                        )
                    }
                }
            }
        }

        // The pause belongs to the Streams screen (set when the user leaves it). Background
        // warm-ups have their own jobs and pool; gating them on it left every details-page
        // prefetch stuck after the first stream search of a session.
        val isBackground = currentCoroutineContext()[BackgroundPluginLookupKey] != null
        return if (respectSearchPause && !isBackground) {
            runWhenSearchActive { run() }
        } else {
            run()
        }
    }

    suspend fun getPluginSettingsLayout(
        code: String,
        scraperId: String,
    ): String? = scraperSemaphore.withPermit {
        withContext(pluginDispatcher) {
            withTimeout(PLUGIN_TIMEOUT_MS) {
                val jsRuntime = JsRuntime()
                val deferred = CompletableDeferred<String?>()
                try {
                    jsRuntime.use {
                        HostFunctions(
                            scraperId = scraperId,
                            scraperSettingsJson = "{}",
                            onResult = { deferred.complete(it) },
                        ).register(this)
                        FetchBridge().register(this)
                        UrlBridge().register(this)
                        CryptoBridge().register(this)

                        evaluate<Any?>(JsBindings.staticPolyfillCode)
                        evaluate<Any?>(wrapPluginModule(code))
                        evaluate<Any?>(JsBindings.staticSettingsCallCode)
                        deferred.await()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    private suspend fun executePluginInternal(
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        scraperId: String,
        scraperSettings: Map<String, JsonElement>,
        callContext: Map<String, String>,
    ): List<PluginRuntimeResult> {
        val jsRuntime = JsRuntime()
        val deferred = CompletableDeferred<String>()
        val settingsJson = JsonObject(scraperSettings).toString()
        val callArgsJson = JsonObject(
            mapOf(
                "context" to JsonObject(callContext.mapValues { JsonPrimitive(it.value) }),
                "tmdbId" to JsonPrimitive(tmdbId),
                "mediaType" to JsonPrimitive(mediaType),
                "season" to (season?.let(::JsonPrimitive) ?: JsonNull),
                "episode" to (episode?.let(::JsonPrimitive) ?: JsonNull),
            ),
        ).toString()

        val phaseStart = kotlin.time.TimeSource.Monotonic.markNow()
        var readyMs = -1L
        var loadedMs = -1L
        var capturedMs = -1L
        val domBridge = DomBridge()
        val hostRegistry = HostApiRegistry().apply {
            addModule(
                HostFunctions(
                    scraperId = scraperId,
                    scraperSettingsJson = settingsJson,
                    callArgsJson = callArgsJson,
                    onResult = {
                        if (!deferred.isCompleted) {
                            capturedMs = phaseStart.elapsedNow().inWholeMilliseconds
                            deferred.complete(it)
                        }
                    },
                ),
            )
            addModule(FetchBridge())
            addModule(UrlBridge())
            addModule(CryptoBridge())
            addModule(WasmBridge())
            addModule(domBridge)
        }

        try {
            jsRuntime.use {
                readyMs = phaseStart.elapsedNow().inWholeMilliseconds
                hostRegistry.registerAll(this)
                // Parsing ~55 KB of polyfill plus the provider script on every run was most of a
                // provider's time on phones; run cached bytecode instead (compiled once per code).
                evaluateCached("polyfill", JsBindings.staticPolyfillCode)
                evaluateCached(scraperId, wrapPluginModule(code))
                loadedMs = phaseStart.elapsedNow().inWholeMilliseconds
                // Providers often leave fetches or timers running after they hand back their
                // streams; waiting for those kept results off screen for up to ~15 s. Return as
                // soon as the result is captured and cancel whatever the script left running.
                coroutineScope {
                    val call = async {
                        try {
                            evaluateCached("call", JsBindings.staticCallCode)
                        } catch (error: Throwable) {
                            // Leftover work failing after the result is in must not lose it.
                            if (!deferred.isCompleted) throw error
                        }
                    }
                    select<Unit> {
                        deferred.onAwait { }
                        call.onAwait { }
                    }
                    if (deferred.isCompleted) call.cancel()
                }
                deferred.await()
            }
            val raw = deferred.await()
            log.i {
                "PluginTiming ${scraperId.substringAfterLast(':')}: engine=${readyMs}ms " +
                    "loaded=${loadedMs}ms answered=${capturedMs}ms closed=${phaseStart.elapsedNow().inWholeMilliseconds}ms"
            }
            return parseJsonResults(raw)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            log.w(t) { "Plugin runtime failed for $scraperId" }
            throw t
        } finally {
            domBridge.clear()
        }
    }

    private val bytecodeCacheLock = kotlinx.coroutines.sync.Mutex()
    private val bytecodeCache = HashMap<String, ByteArray>()
    private val bytecodeFailures = HashSet<String>()

    /**
     * Runs [source] from cached QuickJS bytecode, compiling it on first use. Bytecode is
     * self-contained, so one compile serves every later runtime. If compiling fails the source
     * is evaluated as before. A run that has started is never repeated: errors propagate exactly
     * as they would from source, and that code simply stops using bytecode afterwards.
     */
    private suspend fun com.dokar.quickjs.QuickJs.evaluateCached(name: String, source: String) {
        val key = "$name:${source.length}:${source.hashCode()}"
        val (cached, failedBefore) = bytecodeCacheLock.withLock { bytecodeCache[key] to (key in bytecodeFailures) }
        val bytecode = when {
            failedBefore -> null
            cached != null -> cached
            else -> runCatching { compile(source, "$name.js", false) }.getOrNull().also { compiled ->
                bytecodeCacheLock.withLock {
                    if (compiled == null) {
                        bytecodeFailures += key
                    } else {
                        if (bytecodeCache.size > 256) bytecodeCache.clear()
                        bytecodeCache[key] = compiled
                    }
                }
            }
        }
        if (bytecode == null) {
            evaluate<Any?>(source)
            return
        }
        try {
            evaluate<Any?>(bytecode)
        } catch (error: Throwable) {
            if (error !is CancellationException && currentCoroutineContext().isActive) {
                bytecodeCacheLock.withLock { bytecodeCache.remove(key); bytecodeFailures += key }
            }
            throw error
        }
    }

    private fun wrapPluginModule(code: String): String = """
        var module = { exports: {} };
        var exports = module.exports;
        (function() {
            $code
        })();
    """.trimIndent()

    private fun parseJsonResults(rawJson: String): List<PluginRuntimeResult> {
        val payload = try {
            json.parseToJsonElement(rawJson)
        } catch (error: Throwable) {
            throw IllegalStateException(
                "Provider returned invalid JSON: ${error.message.orEmpty().take(160)}",
                error,
            )
        }
        val pluginError = (payload as? JsonObject)
            ?.get("__morrow_error")
            ?.jsonPrimitive
            ?.contentOrNull
            ?.trim()
            ?.takeIf(String::isNotBlank)
        if (pluginError != null) {
            throw IllegalStateException(pluginError.take(240))
        }

        val items = extractStreamObjects(payload)
            ?: throw IllegalStateException(
                "Provider returned an unsupported stream result format. Expected an array, a stream object, or a streams/results/sources/data wrapper."
            )
        if (items.isEmpty()) return emptyList()

        var invalidStreamCount = 0
        val results = items.mapNotNull { item ->
            val url = item.streamUrlOrNull() ?: run {
                invalidStreamCount++
                return@mapNotNull null
            }

            val headers = item.extractStreamHeaders()

            val subtitles = (item["subtitles"] as? JsonArray)?.mapNotNull { subElement ->
                val subObj = subElement as? JsonObject ?: return@mapNotNull null
                val subUrl = subObj.streamUrlOrNull() ?: return@mapNotNull null
                val subLang = subObj.stringOrNull("language") ?: subObj.stringOrNull("lang") ?: "Unknown"
                val subName = subObj.stringOrNull("name") ?: subObj.stringOrNull("label")
                val subHeaders = subObj.extractStreamHeaders()
                com.nuvio.app.features.plugins.PluginSubtitleResult(
                    url = subUrl,
                    language = subLang,
                    name = subName,
                    headers = subHeaders
                )
            }?.takeIf { it.isNotEmpty() }

            PluginRuntimeResult(
                title = item.stringOrNull("title") ?: item.stringOrNull("name") ?: runBlocking { getString(Res.string.generic_unknown) },
                name = item.stringOrNull("name"),
                url = url,
                quality = item.stringOrNull("quality"),
                size = item.extractStreamSize(),
                language = item.stringOrNull("language"),
                provider = item.stringOrNull("provider"),
                type = item.stringOrNull("type"),
                seeders = item.intOrNull("seeders"),
                peers = item.intOrNull("peers"),
                infoHash = item.stringOrNull("infoHash"),
                headers = headers,
                subtitles = subtitles,
                morrowCheck = (item["behaviorHints"] as? JsonObject)?.stringOrNull("morrowCheck"),
                seekable = ((item["behaviorHints"] as? JsonObject)?.get("seekable") as? JsonPrimitive)
                    ?.contentOrNull?.toBooleanStrictOrNull(),
                morrowSlow = ((item["behaviorHints"] as? JsonObject)?.get("morrowSlow") as? JsonPrimitive)
                    ?.contentOrNull?.toBooleanStrictOrNull(),
                morrowSpeedMBps = ((item["behaviorHints"] as? JsonObject)?.get("morrowSpeedMBps") as? JsonPrimitive)
                    ?.contentOrNull?.toDoubleOrNull(),
                morrowSeekUrl = (item["behaviorHints"] as? JsonObject)?.stringOrNull("morrowSeekUrl")
                    ?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) },
            )
        }
        if (results.isEmpty() && invalidStreamCount > 0) {
            throw IllegalStateException(
                "Provider returned ${items.size} stream result(s), but none contained a usable URL."
            )
        }
        return results
    }

    /** Accept nested arrays, URL-only entries, quality maps, and common wrappers used by adapters. */
    private fun extractStreamObjects(payload: JsonElement?, depth: Int = 0): List<JsonObject>? {
        if (depth > 4) return null
        return when (payload) {
            is JsonArray -> {
                if (payload.isEmpty()) return emptyList()
                val nested = payload.mapNotNull { value ->
                    extractStreamObjects(value, depth + 1)
                        ?: (value as? JsonObject)?.let(::listOf)
                }
                if (nested.isEmpty()) null else nested.flatten().distinct()
            }
            is JsonObject -> {
                if (payload.streamUrlOrNull() != null) {
                    listOf(payload)
                } else {
                    val wrappers = listOf("streams", "results", "sources", "data", "result", "source", "stream", "links", "files", "playlists")
                        .mapNotNull { wrapper -> payload[wrapper]?.let { extractStreamObjects(it, depth + 1) } }
                    if (wrappers.isNotEmpty()) {
                        wrappers.flatten().distinct()
                    } else {
                        // Some providers return quality-keyed maps, e.g. {"1080p":"https://..."}.
                        val keyedStreams = payload.mapNotNull { (label, value) ->
                            val stream = asStreamObject(value) ?: return@mapNotNull null
                            if (stream["quality"] == null && label.matches(Regex("(?i)(?:auto|\\d{3,4}p|4k|8k)"))) {
                                JsonObject(stream + ("quality" to JsonPrimitive(label)))
                            } else {
                                stream
                            }
                        }
                        keyedStreams.takeIf { it.isNotEmpty() }
                    }
                }
            }
            is JsonPrimitive -> asStreamObject(payload)?.let(::listOf)
            else -> null
        }
    }

    private fun asStreamObject(value: JsonElement): JsonObject? = when (value) {
        is JsonObject -> value.takeIf { it.streamUrlOrNull() != null }
        is JsonPrimitive -> value.contentOrNull
            ?.let(::normalizeStreamUrl)
            ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            ?.let { JsonObject(mapOf("url" to JsonPrimitive(it))) }
        else -> null
    }

    private fun JsonObject.streamUrlOrNull(): String? {
        val isExternalType = stringOrNull("type").equals("external", ignoreCase = true)
        val keys = if (isExternalType) {
            listOf("url", "file", "src", "streamUrl", "stream_url", "link", "href", "stream", "video_url", "playlist", "externalUrl")
        } else {
            listOf("url", "file", "src", "streamUrl", "stream_url", "link", "href", "stream", "video_url", "playlist")
        }
        return keys.firstNotNullOfOrNull { key ->
            when (val value = this[key]) {
                is JsonPrimitive -> value.contentOrNull?.let(::normalizeUsableStreamUrl)
                is JsonObject -> listOf("url", "file", "src", "streamUrl", "stream_url", "link", "href")
                    .firstNotNullOfOrNull { nestedKey ->
                        (value[nestedKey] as? JsonPrimitive)?.contentOrNull?.let(::normalizeUsableStreamUrl)
                    }
                else -> null
            }
        }
    }

    private fun normalizeUsableStreamUrl(raw: String): String? {
        val normalized = normalizeStreamUrl(raw)
        if (normalized.isEmpty()) return null
        if (normalized.equals("false", ignoreCase = true) ||
            normalized.equals("none", ignoreCase = true) ||
            normalized.startsWith("javascript:", ignoreCase = true) ||
            normalized.startsWith("#")
        ) {
            return null
        }
        return normalized
    }

    private fun JsonObject.extractStreamHeaders(): Map<String, String>? {
        val merged = LinkedHashMap<String, String>()
        fun absorbHeaderObject(obj: JsonObject?) {
            obj?.forEach { (key, value) ->
                val cleanKey = key.trim()
                val cleanVal = (value as? JsonPrimitive)?.contentOrNull?.trim()
                if (cleanKey.isNotEmpty() && !cleanVal.isNullOrEmpty()) {
                    merged.keys.removeAll { it.equals(cleanKey, ignoreCase = true) }
                    merged[cleanKey] = cleanVal
                }
            }
        }
        val proxyRequestHeaders = ((this["behaviorHints"] as? JsonObject)?.get("proxyHeaders") as? JsonObject)
            ?.get("request") as? JsonObject
        absorbHeaderObject(proxyRequestHeaders)
        absorbHeaderObject(this["requestHeaders"] as? JsonObject)
        absorbHeaderObject(this["headers"] as? JsonObject)
        return merged.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.extractStreamSize(): String? {
        val raw = stringOrNull("size") ?: return null
        if ('\n' !in raw && '\r' !in raw) return raw
        return Regex("""(?i)\b\d+(?:[.,]\d+)?\s*(?:[KMGTP]i?B|Bytes)\b""").find(raw)?.value
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && !it.contains("[object") }

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private suspend fun <T> runWhenSearchActive(block: suspend () -> T): T {
        while (true) {
            searchPaused.first { !it }
            try {
                return coroutineScope {
                    val watcher = launch {
                        searchPaused.first { it }
                        throw CancellationException(PAUSED_MESSAGE)
                    }
                    try {
                        block()
                    } finally {
                        watcher.cancel()
                    }
                }
            } catch (cancelled: CancellationException) {
                currentCoroutineContext().ensureActive()
                if (searchPaused.value || cancelled.message == PAUSED_MESSAGE) {
                    continue
                }
                throw cancelled
            }
        }
    }

    private const val PAUSED_MESSAGE = "plugin-search-paused"
}
