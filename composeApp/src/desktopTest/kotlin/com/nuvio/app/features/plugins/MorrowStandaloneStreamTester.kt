package com.nuvio.app.features.plugins

import com.nuvio.app.features.player.LocalStreamProxy
import com.nuvio.app.features.player.sanitizePlaybackHeaders
import com.nuvio.app.features.player.skip.SkipIntroRepository
import com.nuvio.app.features.streams.SourceReadiness
import com.nuvio.app.features.streams.SourceReadinessChecks
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.filterPluginEpisodeResults
import com.nuvio.app.features.streams.failureMessage
import com.nuvio.app.features.streams.toStreamItem
import java.io.File
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue

private val testerJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

internal enum class DecodeMode {
    NONE,
    FIRST,
    ALL_FORMATS,
    ALL;

    companion object {
        fun parse(raw: String?): DecodeMode = when (raw?.trim()?.lowercase()) {
            "none", "off" -> NONE
            "all-formats", "formats", "multi" -> ALL_FORMATS
            "all" -> ALL
            else -> FIRST
        }
    }
}

internal data class TesterConfig(
    val moviesManifestPaths: List<File>,
    val animeManifestPaths: List<File>,
    val extraProviders: List<ExtraProviderSpec>,
    val includeDisabled: Boolean,
    val providerFilter: Set<String>,
    val kindFilter: Set<String>,
    val catalogFile: File?,
    val limit: Int,
    val concurrency: Int,
    val timeoutOverrideMs: Long,
    val strictAppGuards: Boolean,
    val decodeMode: DecodeMode,
    val maxDecodePerPair: Int,
    val decodeCapPerProvider: Int,
    val audioLanguageTargets: String,
    val checkSkipIntro: Boolean,
    val outDir: File,
    val resume: Boolean,
    val lavfCompat: Boolean,
)

internal data class ExtraProviderSpec(
    val id: String,
    val repoTag: String,
    val scriptFile: File,
    val supportedTypes: List<String>,
    val numbering: String?,
)

internal data class CatalogEntry(
    val kind: String,
    val id: String,
    val title: String,
    val season: Int?,
    val episode: Int?,
    val absoluteEpisode: Int?,
    val numbering: String?,
    val source: String?,
    val entryEpisode: Int?,
    val malId: Int?,
    val aliases: List<String>,
) {
    val key: String
        get() = "$kind|$id|${season ?: 0}|${episode ?: 0}"
}

@Serializable
internal data class DecodedStreamSample(
    val title: String,
    val declaredQuality: String,
    val declaredLanguage: String,
    val host: String,
    val format: String,
    val hasRequestHeaders: Boolean,
    val usesProxy: Boolean,
    val readiness: String,
    val subtitleCount: Int,
    val subtitleLanguages: List<String>,
    val excludedReason: String? = null,
    val decoded: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val audioTracks: List<String> = emptyList(),
    val selectedAudioLanguage: String? = null,
    val decodeError: String? = null,
)

@Serializable
internal data class TesterRecord(
    val providerKey: String,
    val providerId: String,
    val providerName: String,
    val repoTag: String,
    val enabledInManifest: Boolean,
    val catalogKey: String,
    val kind: String,
    val catalogId: String,
    val title: String,
    val season: Int?,
    val episode: Int?,
    val absoluteEpisode: Int?,
    val entryEpisode: Int?,
    val elapsedMs: Long,
    val status: String,
    val rawResultCount: Int,
    val filteredResultCount: Int,
    val excludedCount: Int,
    val playableAttemptedCount: Int,
    val playableDecodedCount: Int,
    val skipIntroCount: Int = 0,
    val skipIntroProviders: List<String> = emptyList(),
    val error: String? = null,
    val samples: List<DecodedStreamSample> = emptyList(),
)

internal data class LoadedProvider(
    val key: String,
    val repoTag: String,
    val scraper: PluginScraper,
)

class MorrowStandaloneStreamTester {
    @Test
    fun runStandaloneAuditFromEnvironment() {
        assumeTrue("Standalone stream tester is opt-in", System.getenv("MORROW_STREAM_TESTER") == "1")
        val args = buildList {
            System.getenv("MORROW_TESTER_ARGS")
                ?.takeIf { it.isNotBlank() }
                ?.let { addAll(splitCommandLineArgs(it)) }
        }.toTypedArray()
        runTester(args)
    }
}

fun main(args: Array<String>) {
    runTester(args)
}

internal fun runTester(args: Array<String>) = runBlocking {
    val config = parseTesterConfig(args)
    config.outDir.mkdirs()

    val providers = loadProviders(config)
    val catalog = loadCatalog(config)
    val decodeScript = resolveDecodeScript()
    val mpvDll = resolveMpvLibrary()

    require(providers.isNotEmpty()) { "No providers selected/loaded." }
    require(catalog.isNotEmpty()) { "No catalog entries loaded." }
    if (config.decodeMode != DecodeMode.NONE) {
        require(decodeScript.isFile) { "Missing decode helper script: ${decodeScript.absolutePath}" }
        require(mpvDll.isFile) { "Missing libmpv library: ${mpvDll.absolutePath}" }
    }

    val jsonlFile = File(config.outDir, "results.jsonl")
    val completedKeys = linkedSetOf<String>()
    val existingRecords = mutableListOf<TesterRecord>()
    if (config.resume && jsonlFile.isFile) {
        jsonlFile.forEachLine(StandardCharsets.UTF_8) { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachLine
            runCatching { testerJson.decodeFromString<TesterRecord>(trimmed) }.getOrNull()?.let { rec ->
                completedKeys += "${rec.providerKey}::${rec.catalogKey}"
                existingRecords += rec
            }
        }
        println("[Tester] Resume enabled: loaded ${existingRecords.size} completed records from ${jsonlFile.name}.")
    } else {
        jsonlFile.writeText("", StandardCharsets.UTF_8)
    }

    val jobs = buildList {
        for (provider in providers) {
            for (item in catalog) {
                if (!providerMatchesCatalogItem(provider.scraper, item)) continue
                val pairKey = "${provider.key}::${item.key}"
                if (pairKey in completedKeys) continue
                add(provider to item)
            }
        }
    }

    println(
        "[Tester] Providers=${providers.size}, Catalog=${catalog.size}, PendingChecks=${jobs.size}, " +
            "DecodeMode=${config.decodeMode}, Concurrency=${config.concurrency}, OutDir=${config.outDir.absolutePath}",
    )

    val semaphore = Semaphore(max(1, config.concurrency))
    val decodeCountsByProvider = providers.associate { it.key to AtomicInteger(0) }
    val skipCache = mutableMapOf<String, Pair<Int, List<String>>>()
    val skipCacheMutex = Mutex()
    val fileMutex = Mutex()
    val progressCounter = AtomicInteger(0)
    val newRecords = mutableListOf<TesterRecord>()

    coroutineScope {
        jobs.chunked(max(16, config.concurrency * 4)).forEach { chunk ->
            val chunkResults = chunk.map { (provider, entry) ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val rec = executeSingleCheck(
                            provider = provider,
                            entry = entry,
                            config = config,
                            decodeScript = decodeScript,
                            mpvDll = mpvDll,
                            decodeCounter = decodeCountsByProvider.getValue(provider.key),
                            skipCache = skipCache,
                            skipCacheMutex = skipCacheMutex,
                        )
                        val serialized = testerJson.encodeToString(rec)
                        fileMutex.withLock {
                            jsonlFile.appendText(serialized + "\n", StandardCharsets.UTF_8)
                            newRecords += rec
                            val done = progressCounter.incrementAndGet()
                            if (done % 25 == 0 || done == jobs.size) {
                                println("[Tester] Progress: $done/${jobs.size} (${rec.providerKey} | ${rec.title} -> ${rec.status})")
                            }
                        }
                        rec
                    }
                }
            }.awaitAll()
            // Keep memory bounded while retaining full summaries from jsonl at end.
            newRecords.clear()
            chunkResults.size
        }
    }

    val allRecords = buildList {
        jsonlFile.forEachLine(StandardCharsets.UTF_8) { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                runCatching { testerJson.decodeFromString<TesterRecord>(trimmed) }.getOrNull()?.let(::add)
            }
        }
    }
    writeReports(config.outDir, providers, allRecords)
    println("[Tester] Done. Total records=${allRecords.size}. Reports written to ${config.outDir.absolutePath}")
}

private suspend fun executeSingleCheck(
    provider: LoadedProvider,
    entry: CatalogEntry,
    config: TesterConfig,
    decodeScript: File,
    mpvDll: File,
    decodeCounter: AtomicInteger,
    skipCache: MutableMap<String, Pair<Int, List<String>>>,
    skipCacheMutex: Mutex,
): TesterRecord {
    val scraper = provider.scraper
    val isAnime = entry.kind == "anime-series" || entry.kind == "anime-film"
    val isSeries = entry.kind == "anime-series" || entry.kind == "tv-series"

    val skipInfo = if (config.checkSkipIntro && isAnime && isSeries) {
        resolveSkipInfoForTester(entry, skipCache, skipCacheMutex)
    } else 0 to emptyList()

    if (config.strictAppGuards && isAnime && isSeries && scraper.isAnimeProvider()) {
        val season = entry.season ?: 1
        val needsEntry = season > 1 && scraper.usesAniListEntryEpisodeNumbering()
        if (scraper.requiresVerifiedAnimeEpisodeNumbering(entry.season, true)) {
            return TesterRecord(
                providerKey = provider.key,
                providerId = scraper.id,
                providerName = scraper.name,
                repoTag = provider.repoTag,
                enabledInManifest = scraper.enabled,
                catalogKey = entry.key,
                kind = entry.kind,
                catalogId = entry.id,
                title = entry.title,
                season = entry.season,
                episode = entry.episode,
                absoluteEpisode = entry.absoluteEpisode,
                entryEpisode = entry.entryEpisode,
                elapsedMs = 0L,
                status = "SKIPPED_NUMBERING_GUARD",
                rawResultCount = 0,
                filteredResultCount = 0,
                excludedCount = 0,
                playableAttemptedCount = 0,
                playableDecodedCount = 0,
                skipIntroCount = skipInfo.first,
                skipIntroProviders = skipInfo.second,
                error = PLUGIN_ANIME_EPISODE_FORMAT_UNVERIFIED,
            )
        }
        if (needsEntry && entry.entryEpisode == null) {
            return TesterRecord(
                providerKey = provider.key,
                providerId = scraper.id,
                providerName = scraper.name,
                repoTag = provider.repoTag,
                enabledInManifest = scraper.enabled,
                catalogKey = entry.key,
                kind = entry.kind,
                catalogId = entry.id,
                title = entry.title,
                season = entry.season,
                episode = entry.episode,
                absoluteEpisode = entry.absoluteEpisode,
                entryEpisode = entry.entryEpisode,
                elapsedMs = 0L,
                status = "SKIPPED_NUMBERING_GUARD",
                rawResultCount = 0,
                filteredResultCount = 0,
                excludedCount = 0,
                playableAttemptedCount = 0,
                playableDecodedCount = 0,
                skipIntroCount = skipInfo.first,
                skipIntroProviders = skipInfo.second,
                error = "Could not match this episode to the provider's anime entry.",
            )
        }
        if (!needsEntry && scraper.requiresVerifiedAbsoluteAnimeEpisode(entry.season, entry.absoluteEpisode, true)) {
            return TesterRecord(
                providerKey = provider.key,
                providerId = scraper.id,
                providerName = scraper.name,
                repoTag = provider.repoTag,
                enabledInManifest = scraper.enabled,
                catalogKey = entry.key,
                kind = entry.kind,
                catalogId = entry.id,
                title = entry.title,
                season = entry.season,
                episode = entry.episode,
                absoluteEpisode = entry.absoluteEpisode,
                entryEpisode = entry.entryEpisode,
                elapsedMs = 0L,
                status = "SKIPPED_NUMBERING_GUARD",
                rawResultCount = 0,
                filteredResultCount = 0,
                excludedCount = 0,
                playableAttemptedCount = 0,
                playableDecodedCount = 0,
                skipIntroCount = skipInfo.first,
                skipIntroProviders = skipInfo.second,
                error = PLUGIN_VERIFIED_ANIME_MAPPING_REQUIRED,
            )
        }
    }

    val targetContentId = pluginContentId(
        videoId = entry.id,
        season = entry.season,
        episode = entry.episode,
        preferredLookupId = entry.id,
    )
    val mediaType = if (isAnime) {
        scraper.animeRequestType(isSeries) ?: if (isSeries) "tv" else "movie"
    } else if (isSeries) {
        "tv"
    } else {
        "movie"
    }
    val effectiveEpisode = if (isAnime && isSeries) {
        entry.entryEpisode.takeIf { scraper.usesAniListEntryEpisodeNumbering() && (entry.season ?: 1) > 1 }
            ?: scraper.episodeArgument(entry.episode, entry.absoluteEpisode, true, entry.season)
    } else {
        entry.episode
    }

    val timeoutMs = if (config.timeoutOverrideMs > 0L) {
        config.timeoutOverrideMs
    } else {
        pluginExecutionTimeoutMs(scraper.id) + 1_000L
    }

    val startNs = System.nanoTime()
    val executionResult = withTimeoutOrNull(timeoutMs) {
        PluginRepository.executeScraper(
            scraper = scraper,
            tmdbId = targetContentId,
            mediaType = mediaType,
            season = entry.season,
            episode = effectiveEpisode,
            animeEpisodeNumber = entry.absoluteEpisode.takeIf { isAnime },
            animeTitle = entry.title.takeIf { isAnime },
            animeSeasonEpisodeNumber = entry.episode.takeIf { isAnime },
            animeMalId = entry.malId.takeIf { isAnime },
            animeEpisodeMalId = null,
            animeEntryEpisodeNumber = entry.entryEpisode.takeIf { isAnime },
            animeTitleAliases = entry.aliases.takeIf { isAnime } ?: emptyList(),
        )
    } ?: Result.failure(IllegalStateException("Timed out after ${timeoutMs}ms"))
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

    val rawResults = executionResult.getOrElse { err ->
        return TesterRecord(
            providerKey = provider.key,
            providerId = scraper.id,
            providerName = scraper.name,
            repoTag = provider.repoTag,
            enabledInManifest = scraper.enabled,
            catalogKey = entry.key,
            kind = entry.kind,
            catalogId = entry.id,
            title = entry.title,
            season = entry.season,
            episode = entry.episode,
            absoluteEpisode = entry.absoluteEpisode,
            entryEpisode = entry.entryEpisode,
            elapsedMs = elapsedMs,
            status = "EXECUTION_ERROR",
            rawResultCount = 0,
            filteredResultCount = 0,
            excludedCount = 0,
            playableAttemptedCount = 0,
            playableDecodedCount = 0,
            skipIntroCount = skipInfo.first,
            skipIntroProviders = skipInfo.second,
            error = sanitizeError(err.message ?: err.javaClass.simpleName),
        )
    }

    if (rawResults.isEmpty()) {
        return TesterRecord(
            providerKey = provider.key,
            providerId = scraper.id,
            providerName = scraper.name,
            repoTag = provider.repoTag,
            enabledInManifest = scraper.enabled,
            catalogKey = entry.key,
            kind = entry.kind,
            catalogId = entry.id,
            title = entry.title,
            season = entry.season,
            episode = entry.episode,
            absoluteEpisode = entry.absoluteEpisode,
            entryEpisode = entry.entryEpisode,
            elapsedMs = elapsedMs,
            status = "ZERO_RESULTS",
            rawResultCount = 0,
            filteredResultCount = 0,
            excludedCount = 0,
            playableAttemptedCount = 0,
            playableDecodedCount = 0,
            skipIntroCount = skipInfo.first,
            skipIntroProviders = skipInfo.second,
        )
    }

    val filtered = filterPluginEpisodeResults(
        results = rawResults,
        scraper = scraper,
        isAnime = isAnime,
        season = entry.season,
        episode = entry.episode,
        absoluteEpisode = entry.absoluteEpisode,
        entryEpisode = entry.entryEpisode,
    )
    if (filtered.matched.isEmpty()) {
        return TesterRecord(
            providerKey = provider.key,
            providerId = scraper.id,
            providerName = scraper.name,
            repoTag = provider.repoTag,
            enabledInManifest = scraper.enabled,
            catalogKey = entry.key,
            kind = entry.kind,
            catalogId = entry.id,
            title = entry.title,
            season = entry.season,
            episode = entry.episode,
            absoluteEpisode = entry.absoluteEpisode,
            entryEpisode = entry.entryEpisode,
            elapsedMs = elapsedMs,
            status = "FILTERED_EPISODE_MISMATCH",
            rawResultCount = rawResults.size,
            filteredResultCount = 0,
            excludedCount = 0,
            playableAttemptedCount = 0,
            playableDecodedCount = 0,
            skipIntroCount = skipInfo.first,
            skipIntroProviders = skipInfo.second,
            error = filtered.failureMessage(entry.season, entry.episode),
        )
    }

    val inspected = filtered.matched.map { runtimeResult ->
        val stream = runtimeResult.toStreamItem(scraper = scraper)
        val exclusion = detectExcludedUrlReason(stream)
        runtimeResult to (stream to exclusion)
    }
    val excludedCount = inspected.count { it.second.second != null }
    val candidates = inspected.filter { it.second.second == null }

    if (candidates.isEmpty()) {
        val sampleExcluded = inspected.take(3).map { (rt, pair) ->
            val stream = pair.first
            DecodedStreamSample(
                title = rt.title,
                declaredQuality = rt.quality.orEmpty().ifBlank { extractQualityBucket(rt.title) },
                declaredLanguage = rt.language.orEmpty(),
                host = extractHost(stream.playableDirectUrl ?: stream.externalOpenUrl ?: rt.url),
                format = detectFormat(rt.url, rt.type, rt.headers),
                hasRequestHeaders = !stream.behaviorHints.proxyHeaders?.request.isNullOrEmpty(),
                usesProxy = !stream.behaviorHints.proxyHeaders?.request.isNullOrEmpty(),
                readiness = "EXCLUDED",
                subtitleCount = stream.externalSubtitles.size,
                subtitleLanguages = stream.externalSubtitles.map { it.language }.distinct(),
                excludedReason = pair.second,
            )
        }
        return TesterRecord(
            providerKey = provider.key,
            providerId = scraper.id,
            providerName = scraper.name,
            repoTag = provider.repoTag,
            enabledInManifest = scraper.enabled,
            catalogKey = entry.key,
            kind = entry.kind,
            catalogId = entry.id,
            title = entry.title,
            season = entry.season,
            episode = entry.episode,
            absoluteEpisode = entry.absoluteEpisode,
            entryEpisode = entry.entryEpisode,
            elapsedMs = elapsedMs,
            status = "EXCLUDED_BAD_URL",
            rawResultCount = rawResults.size,
            filteredResultCount = filtered.matched.size,
            excludedCount = excludedCount,
            playableAttemptedCount = 0,
            playableDecodedCount = 0,
            skipIntroCount = skipInfo.first,
            skipIntroProviders = skipInfo.second,
            error = sampleExcluded.firstOrNull()?.excludedReason,
            samples = sampleExcluded,
        )
    }

    val selectedForProbe = selectSamplesToProbe(candidates, config.decodeMode, config.maxDecodePerPair)
    val samples = mutableListOf<DecodedStreamSample>()
    var decodeAttempts = 0
    var decodeSuccess = 0
    var readinessFailures = 0

    for ((rt, pair) in selectedForProbe) {
        val stream = pair.first
        val directUrl = stream.playableDirectUrl ?: continue
        val reqHeaders = sanitizePlaybackHeaders(stream.behaviorHints.proxyHeaders?.request)
        val usesProxy = reqHeaders.isNotEmpty()
        val readiness = SourceReadinessChecks.check(stream)
        val format = detectFormat(directUrl, rt.type, rt.headers)
        val quality = rt.quality.orEmpty().ifBlank { extractQualityBucket(rt.title + " " + (rt.name ?: "")) }

        val shouldDecodeNow = config.decodeMode != DecodeMode.NONE &&
            (config.decodeCapPerProvider < 0 || decodeCounter.get() < config.decodeCapPerProvider)

        var decoded = false
        var width = 0
        var height = 0
        var audioTracks = emptyList<String>()
        var selectedAudio: String? = null
        var decodeError: String? = null

        if (readiness == SourceReadiness.FAILED) {
            readinessFailures++
        }

        if (shouldDecodeNow && readiness != SourceReadiness.FAILED) {
            if (config.decodeCapPerProvider < 0 || decodeCounter.incrementAndGet() <= config.decodeCapPerProvider) {
                decodeAttempts++
                val playbackUrl = if (usesProxy) LocalStreamProxy.wrapUrl(directUrl, reqHeaders) else directUrl
                val decodeResult = decodeWithLibmpv(
                    script = decodeScript,
                    library = mpvDll,
                    url = playbackUrl,
                    audioTargets = config.audioLanguageTargets,
                    lavfCompat = config.lavfCompat,
                )
                decoded = decodeResult.decoded
                width = decodeResult.width
                height = decodeResult.height
                audioTracks = decodeResult.audioTracks
                selectedAudio = decodeResult.selectedAudioLanguage
                decodeError = decodeResult.error
                if (decoded) {
                    decodeSuccess++
                }
            }
        }

        samples += DecodedStreamSample(
            title = rt.title,
            declaredQuality = quality,
            declaredLanguage = rt.language.orEmpty(),
            host = extractHost(directUrl),
            format = format,
            hasRequestHeaders = reqHeaders.isNotEmpty(),
            usesProxy = usesProxy,
            readiness = readiness.name,
            subtitleCount = stream.externalSubtitles.size,
            subtitleLanguages = stream.externalSubtitles.map { it.language }.distinct(),
            decoded = decoded,
            width = width,
            height = height,
            audioTracks = audioTracks,
            selectedAudioLanguage = selectedAudio,
            decodeError = decodeError,
        )
        if (config.decodeMode == DecodeMode.FIRST && decoded) {
            break
        }
    }

    val status = when {
        decodeSuccess > 0 -> "OK_PLAYABLE"
        decodeAttempts > 0 -> "MPV_DECODE_FAILED"
        readinessFailures > 0 && samples.all { it.readiness == SourceReadiness.FAILED.name } -> "HTTP_READINESS_FAILED"
        else -> "OK_EXTRACTED_NOT_DECODED"
    }

    return TesterRecord(
        providerKey = provider.key,
        providerId = scraper.id,
        providerName = scraper.name,
        repoTag = provider.repoTag,
        enabledInManifest = scraper.enabled,
        catalogKey = entry.key,
        kind = entry.kind,
        catalogId = entry.id,
        title = entry.title,
        season = entry.season,
        episode = entry.episode,
        absoluteEpisode = entry.absoluteEpisode,
        entryEpisode = entry.entryEpisode,
        elapsedMs = elapsedMs,
        status = status,
        rawResultCount = rawResults.size,
        filteredResultCount = filtered.matched.size,
        excludedCount = excludedCount,
        playableAttemptedCount = decodeAttempts,
        playableDecodedCount = decodeSuccess,
        skipIntroCount = skipInfo.first,
        skipIntroProviders = skipInfo.second,
        error = if (status == "MPV_DECODE_FAILED") samples.firstNotNullOfOrNull { it.decodeError } else null,
        samples = samples,
    )
}

private suspend fun resolveSkipInfoForTester(
    entry: CatalogEntry,
    cache: MutableMap<String, Pair<Int, List<String>>>,
    mutex: Mutex,
): Pair<Int, List<String>> {
    val key = "${entry.id}:${entry.season ?: 0}:${entry.episode ?: 0}:${entry.malId ?: 0}"
    mutex.withLock { cache[key]?.let { return it } }
    val ep = entry.entryEpisode ?: entry.episode ?: entry.absoluteEpisode ?: 1
    val intervals = runCatching {
        when {
            entry.malId != null -> SkipIntroRepository.getSkipIntervalsForMal(
                malId = entry.malId.toString(),
                episode = ep,
                requireSkipIntroEnabled = false,
            )
            entry.id.startsWith("anilist:", ignoreCase = true) -> SkipIntroRepository.getSkipIntervalsForAniList(
                anilistId = entry.id.removePrefix("anilist:"),
                episode = ep,
                requireSkipIntroEnabled = false,
            )
            entry.id.startsWith("imdb:", ignoreCase = true) && entry.season != null && entry.episode != null ->
                SkipIntroRepository.getSkipIntervals(
                    imdbId = entry.id.removePrefix("imdb:"),
                    season = entry.season,
                    episode = entry.episode,
                    requireSkipIntroEnabled = false,
                )
            else -> emptyList()
        }
    }.getOrDefault(emptyList())
    val result = intervals.size to intervals.map { "${it.type}:${it.provider}" }.distinct()
    mutex.withLock { cache[key] = result }
    return result
}

private fun selectSamplesToProbe(
    candidates: List<Pair<PluginRuntimeResult, Pair<StreamItem, String?>>>,
    decodeMode: DecodeMode,
    maxDecodePerPair: Int,
): List<Pair<PluginRuntimeResult, Pair<StreamItem, String?>>> {
    if (decodeMode == DecodeMode.ALL) {
        return candidates.take(maxDecodePerPair.coerceAtLeast(1))
    }
    if (decodeMode == DecodeMode.ALL_FORMATS) {
        val seenBuckets = linkedSetOf<String>()
        val selected = mutableListOf<Pair<PluginRuntimeResult, Pair<StreamItem, String?>>>()
        for (item in candidates) {
            val (rt, pair) = item
            val url = pair.first.playableDirectUrl ?: continue
            val host = extractHost(url)
            val format = detectFormat(url, rt.type, rt.headers)
            val lang = rt.language.orEmpty().lowercase()
            val qual = rt.quality.orEmpty().ifBlank { extractQualityBucket(rt.title + " " + (rt.name ?: "")) }.lowercase()
            val bucket = "$host|$format|$lang|$qual"
            if (seenBuckets.add(bucket)) {
                selected += item
                if (selected.size >= maxDecodePerPair.coerceAtLeast(1)) break
            }
        }
        return selected
    }
    return candidates.take(3)
}

private data class NativeDecodeResult(
    val decoded: Boolean,
    val width: Int = 0,
    val height: Int = 0,
    val audioTracks: List<String> = emptyList(),
    val selectedAudioLanguage: String? = null,
    val error: String? = null,
)

private fun decodeWithLibmpv(
    script: File,
    library: File,
    url: String,
    audioTargets: String,
    lavfCompat: Boolean,
): NativeDecodeResult {
    return try {
        val pb = ProcessBuilder("python", script.absolutePath, library.absolutePath, url, audioTargets)
            .redirectErrorStream(true)
        if (lavfCompat) {
            pb.environment()["MORROW_LAVF_COMPAT"] = "1"
        }
        val proc = pb.start()
        val finished = proc.waitFor(45, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return NativeDecodeResult(decoded = false, error = "libmpv decode timed out after 45s")
        }
        val raw = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }.trim()
        val jsonLine = raw.lineSequence().lastOrNull { it.trimStart().startsWith("{") }
            ?: return NativeDecodeResult(decoded = false, error = "Unexpected libmpv output: ${raw.take(200)}")
        val obj = testerJson.parseToJsonElement(jsonLine).jsonObject
        val decoded = (obj["decoded"] as? JsonPrimitive)?.booleanOrNull == true
        val width = (obj["width"] as? JsonPrimitive)?.intOrNull ?: 0
        val height = (obj["height"] as? JsonPrimitive)?.intOrNull ?: 0
        val tracks = obj["audioTracks"]?.jsonArray?.mapNotNull { el ->
            val t = el as? JsonObject ?: return@mapNotNull null
            val lang = (t["language"] as? JsonPrimitive)?.content?.ifBlank { "und" } ?: "und"
            val sel = (t["selected"] as? JsonPrimitive)?.booleanOrNull == true
            if (sel) "$lang*" else lang
        } ?: emptyList()
        val selectedLang = (obj["selectedAudioLanguage"] as? JsonPrimitive)?.content
        val diags = obj["diagnostics"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()
        val error = if (!decoded) {
            diags.firstOrNull { !it.contains("deprecated", ignoreCase = true) } ?: diags.firstOrNull()
                ?: "exit=${proc.exitValue()}"
        } else null
        NativeDecodeResult(
            decoded = decoded && width > 0 && height > 0,
            width = width,
            height = height,
            audioTracks = tracks,
            selectedAudioLanguage = selectedLang,
            error = error?.let(::sanitizeError),
        )
    } catch (t: Throwable) {
        NativeDecodeResult(decoded = false, error = sanitizeError(t.message ?: t.javaClass.simpleName))
    }
}

private fun detectExcludedUrlReason(stream: StreamItem): String? {
    if (stream.shouldOpenExternally) return "external_only"
    val rawUrl = stream.playableDirectUrl ?: return "no_playable_url"
    val lower = rawUrl.lowercase()
    val combined = listOfNotNull(stream.name, stream.title, stream.description, rawUrl).joinToString(" ").lowercase()
    if ("youtube.com" in lower || "youtu.be" in lower) return "excluded_youtube"
    if ("dailymotion.com" in lower || "dai.ly" in lower) return "excluded_dailymotion"
    if ("/notice.mp4" in lower ||
        "1c7de0bd3393702d9191801f15f88f8d" in lower ||
        "9a0461bc39da389663bf3dbb17091d3f" in lower ||
        "b164fbfb4347792950bdfbfb563d39d9" in lower ||
        ("macdn.aoneroom.com" in lower && "/other/" in lower) ||
        "upgrade to watch" in combined ||
        "download app" in combined
    ) {
        return "excluded_notice_placeholder"
    }
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return "unsupported_scheme"
    return null
}

private fun detectFormat(url: String, declaredType: String?, headers: Map<String, String>?): String {
    val lower = url.lowercase()
    val hasXor = headers?.keys?.any { it.equals("X-Morrow-Playlist-Xor", ignoreCase = true) } == true
    return when {
        hasXor -> "HLS_XOR"
        ".m3u8" in lower || "/m3u8/" in lower || "t.m3u8" in lower || declaredType.equals("hls", true) -> "HLS"
        ".mpd" in lower || declaredType.equals("dash", true) -> "DASH"
        ".mp4" in lower || declaredType.equals("mp4", true) -> "MP4"
        ".mkv" in lower || declaredType.equals("mkv", true) -> "MKV"
        ".webm" in lower -> "WEBM"
        !headers.isNullOrEmpty() -> "HTTP_WITH_HEADERS"
        else -> "DIRECT"
    }
}

private fun extractHost(url: String): String =
    runCatching { URI(url).host.orEmpty() }.getOrDefault("").ifBlank { "unknown" }

private fun extractQualityBucket(text: String): String =
    Regex("(?i)\\b(2160p|4k|1440p|1080p|720p|480p|360p|240p)\\b").find(text)?.value ?: "Unknown"

private fun sanitizeError(raw: String): String =
    raw.replace(Regex("https?://[^\\s\\]]+"), "[URL]")
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .trim()
        .take(240)

private fun providerMatchesCatalogItem(scraper: PluginScraper, entry: CatalogEntry): Boolean {
    return when (entry.kind) {
        "anime-series" -> scraper.supportsAnimeRoute(isSeries = true) || scraper.supportsType("anime")
        "anime-film" -> scraper.supportsAnimeRoute(isSeries = false) || scraper.supportsType("anime")
        "tv-series" -> scraper.supportsType("tv")
        "movie" -> scraper.supportsType("movie")
        else -> false
    }
}

private fun loadProviders(config: TesterConfig): List<LoadedProvider> {
    val result = mutableListOf<LoadedProvider>()
    fun loadManifest(file: File, repoTag: String) {
        if (!file.isFile) {
            println("[Tester] Warning: manifest not found: ${file.absolutePath}")
            return
        }
        val manifest = testerJson.decodeFromString<PluginManifest>(file.readText(StandardCharsets.UTF_8))
        val rootDir = file.parentFile
        for (ms in manifest.scrapers) {
            if (!config.includeDisabled && !ms.enabled) continue
            if (config.providerFilter.isNotEmpty() && ms.id.lowercase() !in config.providerFilter) continue
            val scriptFile = File(rootDir, ms.filename.trimStart('/'))
            if (!scriptFile.isFile) {
                println("[Tester] Warning: missing script file ${scriptFile.absolutePath} for ${ms.id}")
                continue
            }
            val key = "$repoTag:${ms.id}"
            result += LoadedProvider(
                key = key,
                repoTag = repoTag,
                scraper = PluginScraper(
                    id = ms.id,
                    repositoryUrl = "local://$repoTag/manifest.json",
                    name = ms.name,
                    description = ms.description.orEmpty(),
                    version = ms.version,
                    filename = ms.filename,
                    supportedTypes = ms.supportedTypes,
                    enabled = ms.enabled,
                    manifestEnabled = ms.enabled,
                    hasSettings = ms.hasSettings,
                    logo = ms.logo,
                    contentLanguage = ms.contentLanguage.orEmpty(),
                    formats = ms.formats,
                    animeEpisodeNumbering = ms.animeEpisodeNumbering,
                    code = scriptFile.readText(StandardCharsets.UTF_8),
                ),
            )
        }
    }

    config.moviesManifestPaths.forEachIndexed { idx, file ->
        val tag = if (config.moviesManifestPaths.size == 1) "movies" else "movies-$idx"
        loadManifest(file, tag)
    }
    config.animeManifestPaths.forEachIndexed { idx, file ->
        val tag = if (config.animeManifestPaths.size == 1) "anime" else "anime-$idx"
        loadManifest(file, tag)
    }
    for (extra in config.extraProviders) {
        if (config.providerFilter.isNotEmpty() && extra.id.lowercase() !in config.providerFilter) continue
        if (!extra.scriptFile.isFile) continue
        result += LoadedProvider(
            key = "${extra.repoTag}:${extra.id}",
            repoTag = extra.repoTag,
            scraper = PluginScraper(
                id = extra.id,
                repositoryUrl = "local://${extra.repoTag}/manifest.json",
                name = "${extra.id} (${extra.repoTag})",
                description = "Candidate script test",
                version = "candidate",
                filename = extra.scriptFile.name,
                supportedTypes = extra.supportedTypes,
                enabled = true,
                manifestEnabled = true,
                animeEpisodeNumbering = extra.numbering,
                code = extra.scriptFile.readText(StandardCharsets.UTF_8),
            ),
        )
    }
    return result
}

private fun loadCatalog(config: TesterConfig): List<CatalogEntry> {
    val lines = if (config.catalogFile != null) {
        require(config.catalogFile.isFile) { "Catalog file not found: ${config.catalogFile.absolutePath}" }
        config.catalogFile.readLines(StandardCharsets.UTF_8)
    } else {
        requireNotNull(MorrowStandaloneStreamTester::class.java.classLoader.getResourceAsStream("real-catalog-routing.tsv")) {
            "Bundled real-catalog-routing.tsv missing"
        }.bufferedReader(StandardCharsets.UTF_8).readLines()
    }
    val nonCommentLines = lines.filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
    if (nonCommentLines.isEmpty()) return emptyList()
    val header = nonCommentLines.first().split('\t').map { it.trim() }
    val idxKind = header.indexOf("kind")
    val idxId = header.indexOf("ID").takeIf { it >= 0 } ?: header.indexOf("id")
    val idxTitle = header.indexOf("title")
    val idxSeason = header.indexOf("season")
    val idxEpisode = header.indexOf("episode")
    val idxAbsolute = header.indexOf("absolute")
    val idxNumbering = header.indexOf("numbering")
    val idxSource = header.indexOf("source")
    val idxEntryEp = header.indexOf("entryEpisode")
    val idxMalId = header.indexOf("malId")
    val idxAliases = header.indexOf("aliases")

    val parsed = nonCommentLines.drop(1).mapNotNull { row ->
        val cols = row.split('\t')
        fun col(i: Int): String? = cols.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() }
        val kind = col(idxKind) ?: return@mapNotNull null
        val id = col(idxId) ?: return@mapNotNull null
        val title = col(idxTitle) ?: return@mapNotNull null
        if (config.kindFilter.isNotEmpty() && kind.lowercase() !in config.kindFilter) return@mapNotNull null
        CatalogEntry(
            kind = kind,
            id = id,
            title = title,
            season = col(idxSeason)?.toIntOrNull(),
            episode = col(idxEpisode)?.toIntOrNull(),
            absoluteEpisode = col(idxAbsolute)?.toIntOrNull(),
            numbering = col(idxNumbering),
            source = col(idxSource),
            entryEpisode = col(idxEntryEp)?.toIntOrNull(),
            malId = col(idxMalId)?.toIntOrNull(),
            aliases = col(idxAliases)?.split('|')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
        )
    }
    return if (config.limit > 0) parsed.take(config.limit) else parsed
}

private fun writeReports(outDir: File, providers: List<LoadedProvider>, records: List<TesterRecord>) {
    val tsvHeader = listOf(
        "providerKey", "repo", "enabled", "kind", "catalogId", "title", "season", "episode",
        "elapsedMs", "status", "rawCount", "filteredCount", "excludedCount",
        "decodeAttempted", "decodePassed", "formats", "qualities", "declaredLangs",
        "decodedAudioTracks", "selectedAudio", "subtitleLangs", "skipIntroCount", "hosts", "error",
    ).joinToString("\t")
    val tsvRows = records.map { r ->
        listOf(
            r.providerKey,
            r.repoTag,
            r.enabledInManifest.toString(),
            r.kind,
            r.catalogId,
            r.title.replace("\t", " "),
            r.season?.toString().orEmpty(),
            r.episode?.toString().orEmpty(),
            r.elapsedMs.toString(),
            r.status,
            r.rawResultCount.toString(),
            r.filteredResultCount.toString(),
            r.excludedCount.toString(),
            r.playableAttemptedCount.toString(),
            r.playableDecodedCount.toString(),
            r.samples.map { it.format }.distinct().joinToString(","),
            r.samples.map { it.declaredQuality }.distinct().joinToString(","),
            r.samples.map { it.declaredLanguage }.filter { it.isNotBlank() }.distinct().joinToString(","),
            r.samples.flatMap { it.audioTracks }.distinct().joinToString(","),
            r.samples.mapNotNull { it.selectedAudioLanguage }.distinct().joinToString(","),
            r.samples.flatMap { it.subtitleLanguages }.distinct().joinToString(","),
            r.skipIntroCount.toString(),
            r.samples.map { it.host }.distinct().joinToString(","),
            r.error.orEmpty().replace("\t", " "),
        ).joinToString("\t")
    }
    File(outDir, "results.tsv").writeText((listOf(tsvHeader) + tsvRows).joinToString("\n") + "\n", StandardCharsets.UTF_8)

    val byProvider = records.groupBy { it.providerKey }
    val summaryHeader = listOf(
        "providerKey", "providerName", "repo", "enabled", "attempted", "playableDecoded",
        "extractedNotDecoded", "zeroResults", "episodeMismatch", "excludedBadUrl",
        "httpReadinessFailed", "mpvDecodeFailed", "execErrors", "skippedGuard",
        "avgElapsedMs", "formats", "proxyUsed", "audioTracksSeen", "topError",
    ).joinToString("\t")
    val summaryRows = providers.map { p ->
        val rs = byProvider[p.key].orEmpty()
        val playable = rs.count { it.status == "OK_PLAYABLE" }
        val extracted = rs.count { it.status == "OK_EXTRACTED_NOT_DECODED" }
        val zero = rs.count { it.status == "ZERO_RESULTS" }
        val mismatch = rs.count { it.status == "FILTERED_EPISODE_MISMATCH" }
        val excluded = rs.count { it.status == "EXCLUDED_BAD_URL" }
        val readinessFail = rs.count { it.status == "HTTP_READINESS_FAILED" }
        val mpvFail = rs.count { it.status == "MPV_DECODE_FAILED" }
        val execErr = rs.count { it.status == "EXECUTION_ERROR" }
        val guard = rs.count { it.status == "SKIPPED_NUMBERING_GUARD" }
        val avgMs = if (rs.isNotEmpty()) rs.map { it.elapsedMs }.average().toLong() else 0L
        val formats = rs.flatMap { r -> r.samples.map { it.format } }.distinct().joinToString(",")
        val proxyUsed = rs.any { r -> r.samples.any { it.usesProxy } }
        val tracks = rs.flatMap { r -> r.samples.flatMap { it.audioTracks } }.distinct().joinToString(",")
        val topError = rs.mapNotNull { it.error }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
        listOf(
            p.key, p.scraper.name, p.repoTag, p.scraper.enabled.toString(),
            rs.size.toString(), playable.toString(), extracted.toString(), zero.toString(),
            mismatch.toString(), excluded.toString(), readinessFail.toString(), mpvFail.toString(),
            execErr.toString(), guard.toString(), avgMs.toString(), formats, proxyUsed.toString(),
            tracks, topError,
        ).joinToString("\t")
    }
    File(outDir, "provider-summary.tsv").writeText((listOf(summaryHeader) + summaryRows).joinToString("\n") + "\n", StandardCharsets.UTF_8)

    val md = buildString {
        appendLine("# Morrow Standalone Stream & PC Playback Report")
        appendLine()
        appendLine("Total checks completed: ${records.size}")
        appendLine()
        appendLine("| Provider | Repo | Enabled | Attempted | Decoded Playable | Extracted (not decoded) | Zero | Mismatch | Excluded | Readiness Fail | Decode Fail | Exec Err | Avg ms | Formats | Decoded Tracks |")
        appendLine("|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|---|")
        for (row in summaryRows) {
            val cols = row.split('\t')
            appendLine("| `${cols[0]}` | ${cols[2]} | ${cols[3]} | ${cols[4]} | ${cols[5]} | ${cols[6]} | ${cols[7]} | ${cols[8]} | ${cols[9]} | ${cols[10]} | ${cols[11]} | ${cols[12]} | ${cols[14]} | ${cols[15]} | ${cols[17]} |")
        }
    }
    File(outDir, "chart-summary.md").writeText(md, StandardCharsets.UTF_8)
}

private fun parseTesterConfig(args: Array<String>): TesterConfig {
    val defaultMovies = File(
        System.getenv("MORROW_MOVIES_MANIFEST")
            ?: """E:\CodexData\CodexProjects\MorrowProviderAudit-20261123\outputs\antigravity-provider-handoff-20261127\antigravity-work\morrowx1movies\manifest.json""",
    )
    val defaultAnime = File(
        System.getenv("MORROW_ANIME_MANIFEST")
            ?: """E:\CodexData\CodexProjects\MorrowProviderAudit-20261123\outputs\antigravity-provider-handoff-20261127\antigravity-work\morrowx1anime\manifest.json""",
    )
    val movies = mutableListOf<File>()
    val anime = mutableListOf<File>()
    val extras = mutableListOf<ExtraProviderSpec>()
    var includeDisabled = System.getenv("MORROW_TESTER_INCLUDE_DISABLED") == "1"
    val providerFilter = linkedSetOf<String>()
    val kindFilter = linkedSetOf<String>()
    var catalogFile: File? = System.getenv("MORROW_TESTER_CATALOG")?.takeIf { it.isNotBlank() }?.let(::File)
    var limit = System.getenv("MORROW_TESTER_LIMIT")?.toIntOrNull() ?: -1
    var concurrency = System.getenv("MORROW_TESTER_CONCURRENCY")?.toIntOrNull() ?: 8
    var timeoutOverrideMs = System.getenv("MORROW_TESTER_TIMEOUT_MS")?.toLongOrNull() ?: 0L
    var strictAppGuards = System.getenv("MORROW_TESTER_STRICT_GUARDS")?.let { it != "0" && !it.equals("false", true) } ?: true
    var decodeMode = DecodeMode.parse(System.getenv("MORROW_TESTER_DECODE_MODE"))
    var maxDecodePerPair = System.getenv("MORROW_TESTER_MAX_DECODE_PER_PAIR")?.toIntOrNull() ?: 4
    var decodeCapPerProvider = System.getenv("MORROW_TESTER_DECODE_CAP")?.toIntOrNull() ?: -1
    var audioLangs = System.getenv("MORROW_TESTER_AUDIO_LANGS") ?: "hi,hin,ja,jpn,en,eng"
    var checkSkipIntro = System.getenv("MORROW_TESTER_SKIP_INTRO") == "1"
    var outDir = File(
        System.getenv("MORROW_TESTER_OUT_DIR")
            ?: """E:\CodexData\CodexProjects\MorrowProviderAudit-20261123\outputs\standalone-tester-latest""",
    )
    var resume = System.getenv("MORROW_TESTER_RESUME") == "1"
    var lavfCompat = System.getenv("MORROW_LAVF_COMPAT") != "0"

    for (arg in args) {
        when {
            arg.startsWith("--movies-manifest=") -> {
                val raw = arg.substringAfter("=")
                if (!raw.equals("none", ignoreCase = true)) {
                    raw.split(',').filter { it.isNotBlank() }.forEach { movies += File(it.trim()) }
                } else {
                    movies.clear()
                }
            }
            arg.startsWith("--anime-manifest=") -> {
                val raw = arg.substringAfter("=")
                if (!raw.equals("none", ignoreCase = true)) {
                    raw.split(',').filter { it.isNotBlank() }.forEach { anime += File(it.trim()) }
                } else {
                    anime.clear()
                }
            }
            arg == "--no-movies" -> movies.clear()
            arg == "--no-anime" -> anime.clear()
            arg.startsWith("--extra-provider=") -> {
                // Format: repoTag:id=path|typesCsv|numberingOrEmpty
                val payload = arg.substringAfter("=")
                val left = payload.substringBefore("=")
                val right = payload.substringAfter("=", "")
                val repoTag = if (':' in left) left.substringBefore(':') else "candidate"
                val id = if (':' in left) left.substringAfter(':') else left
                val parts = right.split('|')
                val file = File(parts[0].trim())
                val types = parts.getOrNull(1)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: listOf("movie", "tv")
                val numbering = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
                extras += ExtraProviderSpec(id, repoTag, file, types, numbering)
            }
            arg == "--include-disabled" -> includeDisabled = true
            arg.startsWith("--providers=") -> {
                val raw = arg.substringAfter("=")
                if (!raw.equals("all", ignoreCase = true)) {
                    raw.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach { providerFilter += it }
                }
            }
            arg.startsWith("--kinds=") -> {
                arg.substringAfter("=").split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach { kindFilter += it }
            }
            arg.startsWith("--catalog=") -> catalogFile = File(arg.substringAfter("="))
            arg.startsWith("--limit=") -> limit = arg.substringAfter("=").toIntOrNull() ?: limit
            arg.startsWith("--concurrency=") -> concurrency = arg.substringAfter("=").toIntOrNull() ?: concurrency
            arg.startsWith("--timeout-ms=") -> timeoutOverrideMs = arg.substringAfter("=").toLongOrNull() ?: timeoutOverrideMs
            arg.startsWith("--strict-app-guards=") -> strictAppGuards = arg.substringAfter("=").toBooleanStrictOrNull() ?: true
            arg.startsWith("--decode-mode=") -> decodeMode = DecodeMode.parse(arg.substringAfter("="))
            arg.startsWith("--max-decode-per-pair=") -> maxDecodePerPair = arg.substringAfter("=").toIntOrNull() ?: maxDecodePerPair
            arg.startsWith("--decode-cap-per-provider=") -> decodeCapPerProvider = arg.substringAfter("=").toIntOrNull() ?: decodeCapPerProvider
            arg.startsWith("--audio-lang=") -> audioLangs = arg.substringAfter("=")
            arg == "--skip-intro-check" -> checkSkipIntro = true
            arg.startsWith("--out-dir=") -> outDir = File(arg.substringAfter("="))
            arg == "--resume" -> resume = true
            arg.startsWith("--lavf-compat=") -> lavfCompat = arg.substringAfter("=") != "0"
        }
    }

    val noManifestsSpecified = args.none { it.startsWith("--movies-manifest=") || it == "--no-movies" }
    val noAnimeSpecified = args.none { it.startsWith("--anime-manifest=") || it == "--no-anime" }
    if (noManifestsSpecified && defaultMovies.isFile) movies += defaultMovies
    if (noAnimeSpecified && defaultAnime.isFile) anime += defaultAnime

    return TesterConfig(
        moviesManifestPaths = movies,
        animeManifestPaths = anime,
        extraProviders = extras,
        includeDisabled = includeDisabled,
        providerFilter = providerFilter,
        kindFilter = kindFilter,
        catalogFile = catalogFile,
        limit = limit,
        concurrency = concurrency,
        timeoutOverrideMs = timeoutOverrideMs,
        strictAppGuards = strictAppGuards,
        decodeMode = decodeMode,
        maxDecodePerPair = maxDecodePerPair,
        decodeCapPerProvider = decodeCapPerProvider,
        audioLanguageTargets = audioLangs,
        checkSkipIntro = checkSkipIntro,
        outDir = outDir,
        resume = resume,
        lavfCompat = lavfCompat,
    )
}

private fun splitCommandLineArgs(raw: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var quote: Char? = null
    for (ch in raw) {
        when {
            quote != null && ch == quote -> quote = null
            quote == null && (ch == '"' || ch == '\'') -> quote = ch
            quote == null && ch.isWhitespace() -> {
                if (cur.isNotEmpty()) {
                    result += cur.toString()
                    cur.clear()
                }
            }
            else -> cur.append(ch)
        }
    }
    if (cur.isNotEmpty()) result += cur.toString()
    return result
}

private fun resolveDecodeScript(): File {
    System.getenv("MORROW_NATIVE_DECODE_SCRIPT")?.takeIf { it.isNotBlank() }?.let { return File(it) }
    val direct = File("composeApp/src/desktopTest/resources/morrow-native-decode.py")
    if (direct.isFile) return direct
    return File("E:/AntiGravity/MorrowDesktop/composeApp/src/desktopTest/resources/morrow-native-decode.py")
}

private fun resolveMpvLibrary(): File {
    System.getenv("MORROW_NATIVE_MPV_DLL")?.takeIf { it.isNotBlank() }?.let { return File(it) }
    val direct = File("composeApp/src/desktopMain/native/windows/runtime/libmpv-2.dll")
    if (direct.isFile) return direct
    return File("E:/AntiGravity/MorrowDesktop/composeApp/src/desktopMain/native/windows/runtime/libmpv-2.dll")
}
