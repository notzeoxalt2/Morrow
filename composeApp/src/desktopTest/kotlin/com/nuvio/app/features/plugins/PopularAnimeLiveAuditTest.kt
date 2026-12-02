package com.nuvio.app.features.plugins

import com.nuvio.app.features.player.LocalStreamProxy
import com.nuvio.app.features.streams.filterPluginEpisodeResults
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Resumable real-network audit. An empty result is recorded, not called a dead site. */
class PopularAnimeLiveAuditTest {
    private data class Title(
        val id: String,
        val name: String,
        val season: Int?,
        val episode: Int?,
        val absoluteEpisode: Int?,
        val entryEpisode: Int?,
        val movie: Boolean,
    )

    @Test
    fun `audit popular anime against every enabled adapter`() = runBlocking {
        assumeTrue("Live audit is opt-in", System.getenv("MORROW_LIVE_POPULAR_AUDIT") == "1")
        val repo = File(requireNotNull(System.getenv("MORROW_ANIME_REPO")))
        val output = File(requireNotNull(System.getenv("MORROW_AUDIT_OUTPUT")))
        output.parentFile.mkdirs()
        val runId = requireNotNull(System.getenv("MORROW_AUDIT_RUN"))
        val json = Json { ignoreUnknownKeys = true }
        val manifest = json.decodeFromString<PluginManifest>(File(repo, "manifest.json").readText())
        val rows = requireNotNull(javaClass.classLoader.getResourceAsStream("real-catalog-routing.tsv"))
            .bufferedReader().use { it.readLines() }.filterNot { it.startsWith("#") }.drop(1)
        val allTitles = rows.map { it.split('\t') }.filter { it.first().startsWith("anime-") }
            .map { columns ->
                val movie = columns[0] == "anime-film"
                Title(
                    id = columns[1],
                    name = columns[2],
                    season = columns[3].toIntOrNull().takeUnless { movie },
                    episode = columns[4].toIntOrNull().takeUnless { movie },
                    absoluteEpisode = columns[5].toIntOrNull().takeUnless { movie },
                    entryEpisode = columns.getOrNull(8)?.toIntOrNull().takeUnless { movie },
                    movie = movie,
                )
            }
        assertEquals(156, allTitles.size)
        // Allow a focused live rerun at a site-confirmed episode coordinate
        // without rewriting the checked-in catalog snapshot. Format:
        // `anilist:189046=4x15`. The snapshot's absolute number is cleared
        // because an override is only authoritative for the supplied season
        // and local episode unless a separate crosswalk is added.
        val episodeOverrides = System.getenv("MORROW_AUDIT_EPISODE_OVERRIDES")
            ?.split(',')
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            ?.associate { raw ->
                val separator = raw.indexOf('=')
                require(separator > 0) { "Invalid episode override: $raw" }
                val id = raw.substring(0, separator).trim()
                val coordinate = Regex("""^(?:S)?(\d+)[x:]E?(\d+)$""", RegexOption.IGNORE_CASE)
                    .matchEntire(raw.substring(separator + 1).trim())
                    ?: error("Invalid episode coordinate in override: $raw")
                id to (coordinate.groupValues[1].toInt() to coordinate.groupValues[2].toInt())
            }
            .orEmpty()
        val routedTitles = allTitles.map { title ->
            val coordinate = episodeOverrides[title.id] ?: return@map title
            require(!title.movie) { "Cannot apply a TV episode override to a movie: ${title.id}" }
            title.copy(
                season = coordinate.first,
                episode = coordinate.second,
                absoluteEpisode = null,
                entryEpisode = coordinate.second,
            )
        }
        val titleFilter = System.getenv("MORROW_AUDIT_TITLE_IDS")
            ?.split(',')?.map(String::trim)?.filter(String::isNotBlank)?.toSet().orEmpty()
        val minSeason = System.getenv("MORROW_AUDIT_SEASON_MIN")?.toIntOrNull() ?: 0
        val titles = routedTitles.filter { title ->
            (titleFilter.isEmpty() || title.id in titleFilter) &&
                (minSeason <= 0 || (!title.movie && (title.season ?: 0) >= minSeason))
        }
        assertTrue(titles.isNotEmpty(), "The selected audit title/season filter returned no catalog entries")
        val providerFilter = System.getenv("MORROW_AUDIT_PROVIDER_IDS")
            ?.split(',')
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            ?.toSet()
            .orEmpty()
        val enabled = manifest.scrapers.filter { definition ->
            definition.enabled && (providerFilter.isEmpty() || definition.id in providerFilter)
        }
        assertTrue(enabled.isNotEmpty())
        assertTrue(providerFilter.all { requestedId -> enabled.any { it.id == requestedId } },
            "Requested audit provider ID is not enabled in this manifest: $providerFilter")
        val completed = if (output.isFile) output.readLines().mapNotNull { line ->
            runCatching { json.parseToJsonElement(line).jsonObject["key"]?.jsonPrimitive?.content }.getOrNull()
        }.toHashSet() else hashSetOf()
        val writeLock = Mutex()
        // One sequential title queue per provider; allow independent providers to
        // progress together so the 2,400-check audit completes in a useful time.
        val permits = Semaphore(8)
        coroutineScope {
            enabled.map { definition -> async {
                val code = File(repo, definition.filename).readText()
                val digest = MessageDigest.getInstance("SHA-256").digest(code.toByteArray()).joinToString("") { "%02x".format(it) }
                // Look up every title for every adapter, but only start a small
                // number of native decoders per provider and media kind. The
                // lookup/episode audit is the broad check; decoding every returned
                // URL made a 2,184-row run spend minutes in redundant player probes.
                val nativeDecodeAttempts = mutableMapOf<String, Int>()
                val nativeDecodeSuccesses = mutableSetOf<String>()
                val scraper = PluginScraper(id = definition.id, repositoryUrl = repo.toURI().toString(), name = definition.name,
                    description = "Live popular title audit", version = definition.version, filename = definition.filename,
                    supportedTypes = definition.supportedTypes, enabled = true, manifestEnabled = true,
                    animeEpisodeNumbering = definition.animeEpisodeNumbering, code = code)
                for (title in titles) {
                    val key = "$runId:${definition.id}:$digest:${title.id}:${title.season ?: 0}:${title.episode ?: "movie"}:${title.entryEpisode ?: 0}"
                    if (key in completed) continue
                    val result = permits.withPermit {
                        val started = System.nanoTime()
                        var returned = 0
                        var rejected = 0
                        var native = 0
                        var decoded = false
                        var nativeDecodeSampleAttempted = false
                        var nativeDecodeSampleState = "not_applicable"
                        var status = "no_sources"
                        var errorType = ""
                        var errorDetail = ""
                        var providerEpisodeArgument: Int? = null
                        var providerEntryEpisodeArgument: Int? = null
                        var languages = ""
                        var resultEvidence = ""
                        var sourceFingerprintEvidence = ""
                        var rejectedEvidence = ""
                        try {
                            // Match StreamsRepository: only providers that declare
                            // AniList-entry numbering receive this crosswalk, and
                            // only when a later season needs it. Passing this value
                            // to every adapter made the audit request/filter the
                            // wrong episode for season-local and flat catalogs.
                            val providerEntryEpisode = title.entryEpisode.takeIf {
                                !title.movie && (title.season ?: 0) > 1 &&
                                    scraper.usesAniListEntryEpisodeNumbering()
                            }
                            providerEntryEpisodeArgument = providerEntryEpisode
                            val episodeArgument = when {
                                title.movie -> null
                                providerEntryEpisode != null -> providerEntryEpisode
                                else -> scraper.episodeArgument(
                                    episode = title.episode,
                                    absoluteAnimeEpisode = title.absoluteEpisode,
                                    isAnime = true,
                                    season = title.season,
                                )
                            }
                            providerEpisodeArgument = episodeArgument
                            if (!title.movie && episodeArgument == null) {
                                status = "missing_episode_mapping"
                            } else {
                            val results = PluginRepository.executeScraper(scraper, title.id, "anime",
                                title.season, episodeArgument,
                                animeEpisodeNumber = title.absoluteEpisode,
                                animeTitle = title.name,
                                animeSeasonEpisodeNumber = title.episode,
                                animeEntryEpisodeNumber = providerEntryEpisode).getOrThrow()
                            returned = results.size
                            resultEvidence = results.joinToString(" || ") { result ->
                                val host = runCatching { java.net.URI(result.url).host.orEmpty() }.getOrDefault("")
                                listOfNotNull(result.provider, result.name, result.title, result.type, host)
                                    .joinToString(" | ")
                            }
                            sourceFingerprintEvidence = results.joinToString(" | ") { result ->
                                "${result.name.orEmpty()}@${sourceFingerprint(result.url)}"
                            }
                            val filtered = filterPluginEpisodeResults(results, scraper, true,
                                title.season, title.episode, title.absoluteEpisode, providerEntryEpisode)
                            rejected = filtered.rejectedCount
                            rejectedEvidence = results.filter { result ->
                                filterPluginEpisodeResults(listOf(result), scraper, true,
                                    title.season, title.episode, title.absoluteEpisode, providerEntryEpisode).rejectedCount > 0
                            }.joinToString(" || ") { result ->
                                listOfNotNull(result.name, result.title, result.type).joinToString(" | ")
                            }
                            val sources = filtered.matched.filter { it.type != "external" }
                            native = sources.size
                            languages = filtered.matched.mapNotNull { it.language }.distinct().sorted().joinToString(",")
                            status = when {
                                sources.isNotEmpty() -> "source_returned_unverified"
                                filtered.matched.isNotEmpty() -> "external_player_only"
                                rejected > 0 -> "episode_mismatch"
                                else -> "no_sources"
                            }
                            if (sources.isNotEmpty()) {
                                val mediaKind = if (title.movie) "movie" else "series"
                                val attempts = nativeDecodeAttempts.getOrDefault(mediaKind, 0)
                                when {
                                    mediaKind in nativeDecodeSuccesses -> {
                                        nativeDecodeSampleState = "provider_sample_previously_decoded"
                                    }
                                    attempts >= 2 -> {
                                        nativeDecodeSampleState = "sample_limit_reached"
                                    }
                                    System.getenv("MORROW_NATIVE_DECODE_SCRIPT").isNullOrBlank() ||
                                        System.getenv("MORROW_NATIVE_MPV_DLL").isNullOrBlank() -> {
                                        nativeDecodeSampleState = "decoder_not_configured"
                                    }
                                    else -> {
                                        // Probe up to two distinct URLs for this sample
                                        // title, with two titles at most per kind.
                                        for (source in sources.take(2)) {
                                            if (nativeDecodeAttempts.getOrDefault(mediaKind, 0) >= 2) break
                                            nativeDecodeSampleAttempted = true
                                            nativeDecodeAttempts[mediaKind] = nativeDecodeAttempts.getOrDefault(mediaKind, 0) + 1
                                            val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
                                            val process = ProcessBuilder("python", requireNotNull(System.getenv("MORROW_NATIVE_DECODE_SCRIPT")),
                                                requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL")), url).redirectErrorStream(true).start()
                                            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                                                process.destroyForcibly()
                                                process.waitFor(2, TimeUnit.SECONDS)
                                                nativeDecodeSampleState = "sample_timeout"
                                            } else if (process.exitValue() == 0) {
                                                decoded = true
                                                nativeDecodeSuccesses += mediaKind
                                                nativeDecodeSampleState = "sample_decoded"
                                                status = "decoded_sample"
                                                break
                                            } else {
                                                nativeDecodeSampleState = "sample_failed"
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        } catch (failure: TimeoutCancellationException) {
                            status = "lookup_timeout"
                            errorType = failure.javaClass.simpleName
                            errorDetail = safeErrorDetail(failure)
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            status = "lookup_error"
                            errorType = failure.javaClass.simpleName
                            errorDetail = safeErrorDetail(failure)
                        }
                        buildJsonObject {
                            put("key", key); put("run", runId); put("provider", definition.name); put("providerId", definition.id)
                            put("codeHash", digest)
                            put("title", title.name); put("id", title.id); put("season", title.season ?: 0)
                            put("episode", title.episode ?: 0); put("absoluteEpisode", title.absoluteEpisode ?: 0)
                            put("entryEpisode", title.entryEpisode ?: 0); put("numbering", scraper.animeEpisodeNumberingMode())
                            put("providerEpisodeArgument", providerEpisodeArgument ?: 0)
                            put("providerEntryEpisodeArgument", providerEntryEpisodeArgument ?: 0)
                            put("movie", title.movie)
                            put("returned", returned); put("rejectedEpisode", rejected); put("native", native)
                            put("resultEvidence", resultEvidence); put("sourceFingerprints", sourceFingerprintEvidence)
                            put("rejectedEvidence", rejectedEvidence)
                            put("decoded", decoded); put("languages", languages); put("status", status); put("errorType", errorType)
                            put("nativeDecodeSampleAttempted", nativeDecodeSampleAttempted)
                            put("nativeDecodeSampleState", nativeDecodeSampleState)
                            put("errorDetail", errorDetail)
                            put("elapsedMs", (System.nanoTime() - started) / 1_000_000)
                        }
                    }
                    writeLock.withLock {
                        output.appendText(result.toString() + "\n")
                        println("POPULAR-AUDIT ${definition.id} ${title.id} ${result["status"]}")
                    }
                }
            } }.awaitAll()
        }
        println("POPULAR-AUDIT complete: ${enabled.size} adapters x ${titles.size} titles. Results: ${output.name}")
    }

    private fun sourceFingerprint(url: String): String = runCatching {
        val uri = java.net.URI(url)
        val ignored = setOf("token", "auth", "expires", "expiry", "signature", "sig", "key", "md5", "hdnts")
        val stableQuery = uri.rawQuery.orEmpty().split('&').mapNotNull { parameter ->
            val key = parameter.substringBefore('=').lowercase()
            parameter.takeIf { key.isNotBlank() && key !in ignored }
        }.sorted().joinToString("&")
        val canonical = "${uri.host.orEmpty().lowercase()}${uri.rawPath.orEmpty()}" +
            if (stableQuery.isBlank()) "" else "?$stableQuery"
        MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }
    }.getOrDefault("invalid")

    private fun safeErrorDetail(failure: Throwable): String {
        val detail = failure.cause?.message?.takeIf { it.isNotBlank() } ?: failure.message.orEmpty()
        return detail
            .replace(Regex("https?://[^\\s\\\"']+"), "[url]")
            .replace(Regex("(?i)(token|key|sig|signature|auth|cookie)(=|%3d)[^&\\s]+")) { match ->
                "${match.groupValues[1]}=[redacted]"
            }
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .take(240)
    }
}
