package com.nuvio.app.features.streams

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.fetchAddonResponseText
import com.nuvio.app.features.plugins.PluginRepositoryItem
import com.nuvio.app.features.plugins.PluginRuntimeResult
import com.nuvio.app.features.plugins.PluginScraper
import com.nuvio.app.features.plugins.contentParentId
import com.nuvio.app.features.plugins.normalizePluginType
import com.nuvio.app.features.plugins.usesAniListEntryEpisodeNumbering
import com.nuvio.app.features.plugins.usesAbsoluteAnimeEpisodeNumbering
import com.nuvio.app.features.plugins.isAnimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.streams_plugin_repository_fallback
import org.jetbrains.compose.resources.getString

internal const val STREAM_ADDON_ROUTE_TIMEOUT_MS = 15_000L

internal data class InstalledStreamAddonTarget(
    val addonName: String,
    val addonId: String,
    val manifest: AddonManifest,
    val requests: List<AddonStreamRequest>,
)

internal data class AddonStreamRequest(
    /** Exact type token advertised by the add-on; e.g. `series`, not a local alias like `tv`. */
    val type: String,
    val id: String,
)

/** Resolve a cross-media catalog ID, preferring numeric TMDB IDs used by movie/TV adapters. */
internal fun mediaProviderLookupId(
    videoId: String,
    resolvedParentId: String,
    imdbId: String?,
): String? {
    val parentId = resolvedParentId.trim().takeIf(String::isNotBlank)?.let(::contentParentId)
    val requestId = videoId.trim().takeIf(String::isNotBlank)?.let(::contentParentId)
    val candidates = listOfNotNull(parentId, requestId).distinct()

    // The movie/TV adapter contract is named `tmdbId`; several production
    // providers validate it against TMDB and cannot resolve an IMDb `tt...`
    // value. Prefer an available numeric TMDB identity even when metadata also
    // contains IMDb. Keep IMDb as a fallback for integrations that accept it.
    candidates.firstOrNull { it.isNumericTmdbLookupId() }?.let { candidate ->
        return if (candidate.startsWith("tmdb:", ignoreCase = true)) {
            "tmdb:${candidate.substringAfter(':')}"
        } else {
            candidate
        }
    }
    imdbId?.trim()?.takeIf(String::isNotBlank)?.let { return contentParentId(it) }
    return candidates.firstOrNull { !it.isAnimeNamespaceId() }
}

private fun String.isNumericTmdbLookupId(): Boolean {
    val numericId = if (startsWith("tmdb:", ignoreCase = true)) substringAfter(':') else this
    return numericId.matches(Regex("^[1-9]\\d*$"))
}

internal fun ManagedAddon.streamAddonInstanceId(manifestId: String): String =
    "addon:$manifestId:$manifestUrl"

internal data class PluginProviderGroup(
    val addonId: String,
    val addonName: String,
    val scrapers: List<PluginScraper>,
)

/** Source categories describe the provider, independent of the title being requested. */
internal fun PluginProviderGroup.sourceCategories(): Set<String> =
    scrapers.flatMap { it.sourceCategories() }.toSet()

internal fun PluginProviderGroup.toLoadingStreamGroup(): AddonStreamGroup = AddonStreamGroup(
    addonName = addonName,
    addonId = addonId,
    sourceCategories = sourceCategories(),
    streams = emptyList(),
    isLoading = true,
)

/** Provider display names are presentation only; repository-local IDs identify stream groups. */
internal fun List<AddonStreamGroup>.upsertStreamGroupByProviderId(group: AddonStreamGroup): List<AddonStreamGroup> {
    val index = indexOfFirst { it.addonId == group.addonId }
    return if (index < 0) {
        this + group
    } else {
        mapIndexed { currentIndex, current -> if (currentIndex == index) group else current }
    }
}

internal fun AddonManifest.streamRequests(
    type: String,
    videoId: String,
    animeLookupId: String? = null,
    mediaLookupId: String? = null,
    mediaAlternateLookupIds: List<String> = emptyList(),
    season: Int? = null,
    episode: Int? = null,
    absoluteAnimeEpisode: Int? = null,
    animeEpisodeNumbering: String? = null,
    animeIsSeries: Boolean = season != null || episode != null,
): List<AddonStreamRequest> {
    val requestedType = normalizeStreamRequestType(type)
    val rawParentId = videoId.takeIf(String::isNotBlank)?.let(::contentParentId)
    val rawIsAnimeId = rawParentId.isAnimeNamespaceId()
    val animeBaseIds = listOfNotNull(
        animeLookupId?.takeIf(String::isNotBlank)?.let(::contentParentId),
        rawParentId?.takeIf { rawIsAnimeId },
    ).distinct()
    val mediaBaseIds = (listOfNotNull(
        mediaLookupId?.takeIf(String::isNotBlank)?.let(::contentParentId),
    ) + mediaAlternateLookupIds.mapNotNull { it.takeIf(String::isNotBlank)?.let(::contentParentId) } +
        listOfNotNull(rawParentId?.takeIf { !rawIsAnimeId })).distinct()
    fun withEpisodeCoordinates(baseId: String, routeCategory: String): String {
        val parent = contentParentId(baseId)
        if (routeCategory !in setOf("anime", "tv") || (season ?: 0) <= 0 || (episode ?: 0) <= 0) {
            return parent
        }
        val usesAbsoluteAnimeNumbering = routeCategory == "anime" &&
            animeEpisodeNumbering.equals("absolute", ignoreCase = true) &&
            (absoluteAnimeEpisode ?: 0) > 0
        return if (usesAbsoluteAnimeNumbering) {
            "$parent:1:$absoluteAnimeEpisode"
        } else {
            "$parent:$season:$episode"
        }
    }

    fun routeCandidates(routeCategory: String): List<String> {
        val preferred = when (routeCategory) {
            "anime" -> animeBaseIds + mediaBaseIds
            "tv", "movie" -> mediaBaseIds + animeBaseIds
            else -> emptyList()
        }
        return preferred.distinct().flatMap { base ->
            val routedId = withEpisodeCoordinates(base, routeCategory)
            listOf(routedId) + addonIdPrefixAliases(routedId)
        }.distinct()
    }

    return resources.asSequence()
        .filter { it.name == "stream" }
        .flatMap { resource ->
            val prefixes = resource.idPrefixes.ifEmpty { idPrefixes }
            resource.types.asSequence()
                .map { declaredType -> declaredType to normalizeStreamRequestType(declaredType) }
                .filter { (_, category) ->
                    category in setOf("anime", "tv", "movie") && when (requestedType) {
                        "anime" -> category == "anime" || (animeIsSeries && category == "tv") || (!animeIsSeries && category == "movie")
                        else -> category == requestedType
                    }
                }
                .flatMap { (declaredType, category) ->
                    val candidates = routeCandidates(category)
                    val matchingIds = if (prefixes.isEmpty()) {
                        candidates.firstOrNull()?.let(::sequenceOf) ?: emptySequence()
                    } else {
                        val matching = candidates.filter { candidate ->
                            prefixes.any { candidate.startsWith(it, ignoreCase = true) }
                        }
                        // Prefixes are an explicit ID contract. Do not send a guessed ID to this route.
                        matching.asSequence()
                    }
                    matchingIds.map { AddonStreamRequest(type = declaredType, id = it) }
                }
        }
        .distinctBy { "${it.type.lowercase()}|${it.id.lowercase()}" }
        .toList()
}

private fun String?.isAnimeNamespaceId(): Boolean =
    this?.substringBefore(':')?.lowercase() in setOf("anilist", "mal", "kitsu")

private fun addonIdPrefixAliases(id: String): List<String> {
    if (id.startsWith("tt", ignoreCase = true) && !id.contains(':')) return listOf("imdb:$id")
    val prefix = id.substringBefore(':', missingDelimiterValue = "")
    val payload = id.substringAfter(':', missingDelimiterValue = "")
    if (payload.isBlank()) return emptyList()
    return when (prefix.lowercase()) {
        "imdb" -> listOf(payload)
        "anilist", "mal", "kitsu", "tmdb", "movie", "series" -> listOf(payload)
        else -> if (id.startsWith("tt", ignoreCase = true)) listOf("imdb:$id") else emptyList()
    }
}

internal suspend fun InstalledStreamAddonTarget.fetchStreams(
    forceRefresh: Boolean,
): Result<List<StreamItem>> = coroutineScope {
    val results = requests.map { request ->
        async {
            request to runCatchingUnlessCancelled {
                val url = buildAddonResourceUrl(
                    manifestUrl = manifest.transportUrl,
                    resource = "stream",
                    type = request.type,
                    id = request.id,
                )
                val payload = fetchAddonResponseText(
                    url = url,
                    forceRefresh = forceRefresh,
                    timeoutMillis = STREAM_ADDON_ROUTE_TIMEOUT_MS,
                )
                StreamParser.parse(
                    payload = payload,
                    addonName = addonName,
                    addonId = addonId,
                    addonLogo = manifest.logoUrl,
                )
            }
        }
    }.awaitAll()
    combineStreamRouteResults(results)
}

/** Preserve route-level errors when every advertised route fails without returning any streams. */
internal fun combineStreamRouteResults(
    results: List<Pair<AddonStreamRequest, Result<List<StreamItem>>>>,
): Result<List<StreamItem>> {
    if (results.isEmpty()) return Result.failure(IllegalStateException("No supported stream routes for the available media IDs"))

    val streams = results.flatMap { (_, result) -> result.getOrDefault(emptyList()) }
    if (streams.isNotEmpty()) return Result.success(streams)

    val failures = results.mapNotNull { (request, result) ->
        result.exceptionOrNull()?.let { error ->
            val message = error.message?.takeIf(String::isNotBlank)
            val route = "${request.type} route (${request.id})"
            if (message == null) "$route failed" else "$route: $message"
        }
    }
    return if (failures.isEmpty()) {
        Result.success(emptyList())
    } else {
        Result.failure(IllegalStateException(failures.joinToString("; ")))
    }
}

internal fun normalizeStreamRequestType(type: String): String = when (
    type.trim().lowercase().replace('_', ' ').replace('-', ' ').replace(Regex("\\s+"), " ")
) {
    "anime" -> "anime"
    "movie", "movies", "film", "films", "feature film", "feature films" -> "movie"
    "tv", "series", "show", "shows", "tv show", "tv shows", "tv series" -> "tv"
    else -> type.trim().lowercase()
}

internal sealed interface StreamLoadCompletion {
    data class Addon(val group: AddonStreamGroup) : StreamLoadCompletion
    data class PluginScraper(
        val addonId: String,
        val streams: List<StreamItem>,
        val error: String?,
    ) : StreamLoadCompletion
}

internal fun List<PluginScraper>.toPluginProviderGroups(
    repositories: List<PluginRepositoryItem>,
    groupByRepository: Boolean,
): List<PluginProviderGroup> {
    if (!groupByRepository) {
        val duplicateNames = groupingBy { it.name.trim().lowercase() }.eachCount()
        val duplicateIds = groupingBy { "${it.repositoryUrl.trimEnd('/').lowercase()}|${it.id.lowercase()}" }.eachCount()
        val repoNameByUrl = repositories.associate { it.manifestUrl.trimEnd('/').lowercase() to it.name }
        return map { scraper ->
            val normalizedRepository = scraper.repositoryUrl.trimEnd('/').lowercase()
            val repositoryLabel = repoNameByUrl[normalizedRepository]
                .orEmpty()
                .ifBlank { scraper.repositoryUrl.fallbackRepositoryLabel() }
            val nameIsDuplicated = duplicateNames[scraper.name.trim().lowercase()]?.let { it > 1 } == true
            val groupIdentity = "${scraper.repositoryUrl.trimEnd('/').lowercase()}|${scraper.id.lowercase()}"
            val idIsDuplicated = duplicateIds[groupIdentity]?.let { it > 1 } == true
            val displayName = buildString {
                append(scraper.name)
                if (nameIsDuplicated) append(" · ").append(repositoryLabel)
                if (idIsDuplicated) append(" · ").append(scraper.id)
            }
            PluginProviderGroup(
                addonId = "plugin:$normalizedRepository:${scraper.id.lowercase()}",
                addonName = displayName,
                scrapers = listOf(scraper),
            )
        }
    }

    val repoNameByUrl = repositories.associate { it.manifestUrl to it.name }
    return groupBy { it.repositoryUrl }
        .map { (repositoryUrl, scrapers) ->
            PluginProviderGroup(
                addonId = "plugin-repo:${repositoryUrl.lowercase()}",
                addonName = repoNameByUrl[repositoryUrl].orEmpty().ifBlank { repositoryUrl.fallbackRepositoryLabel() },
                scrapers = scrapers.sortedBy { it.name.lowercase() },
            )
        }
        .sortedBy { it.addonName.lowercase() }
}

// Ranked from measured results (playable streams, playback speed, load time). The first 12 are
// the first batch on the streams screen; "Load more providers" walks the same order 12 at a time.
// Batches are filled 8 Hindi + 4 others by hindiBatches(); this order decides who comes first on
// each side. Hindi order from Hindi links found on Inception, Pathaan and Mirzapur (2026-12-06);
// MovieBox right after 4KHDHub on request.
private val movieProviderRanking = listOf(
    // Hindi
    "4khdhub", "moviebox", "hdhub4u-v2", "movies4u", "netmirror", "moviesdrive", "yupflix", "movieshunt",
    "desiflix", "bollyflix", "moviesmod-v2", "vegamovies", "dudefilms", "tamilblasters", "mallumv",
    "hdmovie2", "cinemabz", "hdhub4u",
    // Others, best first
    "vidnest", "bingr", "vidlink", "castle", "movy", "vidrift", "zxcstream", "punkflix",
    "lookmovie", "allmovieland", "vidup", "xpass", "framextv", "play4u", "kisskh", "dramachi",
    "purstream", "movix", "rivo", "fibwatch", "onlykdrama", "kissasian", "frembed", "moonflix",
    "vidsrcbuzz", "nxsha",
)

/** Slow hosts and rarely-returning providers: always last. */
private val movieProvidersLast = setOf(
    "allmovieland", "hdtoday", "desicinemas", "devideosrc", "streamingunity", "vidspark",
    "cloudypk", "q62", "movieblast", "downloadhub",
    // Can't answer from here (2026-12-04): VidBolt's resolver is behind a Cloudflare block,
    // WorldFree4u's files sit behind a link-protector.
    "vidbolt", "worldfree4u",
    // Foreign-language sources: only via "Load more", after English and Hindi ones.
    "kkphim", "moflix", "filmpalast", "cinecalidad", "pelispedia", "cuevana3",
    "liangzi", "baofeng", "ikun", "modu",
)

private val animeProviderRanking = listOf(
    // Each batch of 12 is 8 Hindi providers + 4 others, so Hindi dubs fill the list first and keep
    // coming with every "Load more". Hindi order = most Hindi episodes found (Naruto, JJK, Demon Slayer).
    // Batch 1
    "animesalt", "animedekho", "subdubanime", "animedubhindi", "multimovies", "toonstream", "justanime", "animevilla",
    "anikage", "anv", "animex", "anidap",
    // Batch 2
    "anixohindi", "piratexplay", "yumezone", "saltanime", "ag48anime", "gokuhd", "rareanimes", "reanime",
    "zokoanime", "hianime-site", "animeparadise", "kickassanime",
    // Batch 3 (manifest says Hindi, none found in the test)
    "aniclover", "anizone", "animeheaven",
    "zanixcloud", "animegg", "meguanime", "nontongo", "cartoonsarea", "anistream", "recloud", "anipm", "anigato",
    // Last
    "animeworld", "123animehub", "anihosts", "fanime", "shonen",
    // Other-language anime (French, Italian, Spanish, Russian, Arabic): only via "Load more".
    "animesama", "franime", "vostfree", "animesaturn", "animeunity", "animeav1", "latanime",
    "monoschinos", "tioanime", "anilibria", "anime4up",
    "animevost", "animego", "animejoy", "jkanime", "kkphim",
    "liangzi", "baofeng", "ikun", "modu", "maoyan", "zy360", "rycj", "jyzy", "yzzy", "lovedan",
)

private fun PluginScraper.rankId(): String = id.substringAfterLast(':').lowercase()

/** Lower runs earlier. Anime titles use the anime ranking first, then movie providers. */
private fun PluginScraper.streamLookupPriority(animeTitle: Boolean): Int {
    val key = rankId()
    return streamLookupBasePriority(key, animeTitle) + ProviderHealth.priorityPenalty(key)
}

private fun PluginScraper.streamLookupBasePriority(key: String, animeTitle: Boolean): Int {
    val movieIndex = movieProviderRanking.indexOf(key)
    val animeIndex = animeProviderRanking.indexOf(key)
    val movieRank = when {
        movieIndex >= 0 -> movieIndex
        key in movieProvidersLast -> 900
        else -> 500
    }
    return if (animeTitle) {
        when {
            animeIndex >= 0 -> animeIndex
            isAnimeProvider() -> 300
            else -> 1_000 + movieRank
        }
    } else {
        if (animeIndex >= 0 && movieIndex < 0) 600 + animeIndex else movieRank
    }
}

/**
 * Start the best sources first, even when a repository contains many scrapers: the order here is
 * the order providers run in, 12 per batch.
 */
internal fun List<String>?.isAnimationGenre(): Boolean =
    orEmpty().any { it.contains("animation", ignoreCase = true) }

/** Sites that are mostly cartoons. They ship as anime providers (and aren't tagged), so without
 * this they ran in the anime section's second batch and only showed up on a second try. */
private val dedicatedCartoonProviderIds = setOf("toonstream", "cartoonsarea", "toonhub", "toonworld")

internal fun PluginScraper.isDedicatedCartoonProvider(): Boolean = rankId() in dedicatedCartoonProviderIds

/** Hindi anime providers that also carry cartoons (probe 2026-12-06: Ben 10, Oggy, Doraemon). */
private val hindiCartoonProviderIds = setOf(
    "animesalt", "multimovies", "subdubanime", "piratexplay", "saltanime", "ag48anime",
)

/** Run for cartoon titles in the first batch: cartoon sites plus Hindi anime providers with cartoons. */
internal fun PluginScraper.isCartoonCapable(): Boolean =
    isDedicatedCartoonProvider() || rankId() in hindiCartoonProviderIds

/** Providers whose streams are (mostly) Hindi dubs. Used to fill each batch with 8 Hindi + 4 others. */
private val hindiProviderIds = setOf(
    // Movies / series
    "4khdhub", "hdhub4u-v2", "hdhub4u", "yupflix", "movies4u", "moviesdrive", "bollyflix", "moviesmod-v2",
    "desiflix", "vegamovies", "netmirror", "tamilblasters", "dudefilms", "mallumv", "hdmovie2", "cinemabz",
    "moviebox", "movieshunt",
    // Anime / cartoons
    "animesalt", "saltanime", "animedekho", "subdubanime", "animedubhindi", "multimovies", "toonstream",
    "animevilla", "anixohindi", "piratexplay", "yumezone", "ag48anime", "gokuhd", "rareanimes",
    "aniclover", "anizone", "animeheaven",
)

internal fun PluginScraper.isHindiProvider(): Boolean =
    rankId() in hindiProviderIds || name.contains("hindi", ignoreCase = true)

/**
 * Each batch of 12 = the next 8 Hindi providers (in rank order) + the next 4 others, so Hindi dubs
 * come first in every batch, for movies, series, cartoons and anime alike. When one side runs out
 * the other fills the batch.
 */
internal fun List<PluginProviderGroup>.hindiBatches(hindiPerBatch: Int = 8, batchSize: Int = 12): List<PluginProviderGroup> {
    val hindi = ArrayDeque(filter { group -> group.scrapers.any { it.isHindiProvider() } })
    val others = ArrayDeque(filterNot { group -> group.scrapers.any { it.isHindiProvider() } })
    val out = ArrayList<PluginProviderGroup>(size)
    while (hindi.isNotEmpty() || others.isNotEmpty()) {
        repeat(hindiPerBatch) { (hindi.removeFirstOrNull() ?: others.removeFirstOrNull())?.let(out::add) }
        repeat(batchSize - hindiPerBatch) { (others.removeFirstOrNull() ?: hindi.removeFirstOrNull())?.let(out::add) }
    }
    return out
}

/** Cartoon sites only declare "anime", so a western cartoon (Ben 10, Oggy...) never ran them. They
 * look titles up by TMDB id like any movie/TV provider, so add them for Animation titles. */
internal fun List<PluginScraper>.withCartoonSites(isCartoon: Boolean): List<PluginScraper> {
    if (!isCartoon) return this
    val have = mapTo(HashSet()) { it.id }
    val sites = com.nuvio.app.features.plugins.PluginRepository.getEnabledScrapersForType("anime")
        .filter { it.isCartoonCapable() && it.id !in have }
    return this + sites
}

private fun PluginScraper.isCartoonTagged(): Boolean =
    tags.any { it.equals("cartoon", true) || it.equals("cartoons", true) }

/** Cartoons (Animation that isn't anime): cartoon sites first, then cartoon-tagged providers, order kept. */
internal fun List<PluginProviderGroup>.cartoonProvidersFirst(isCartoon: Boolean): List<PluginProviderGroup> =
    if (!isCartoon) this else sortedBy { group ->
        when {
            group.scrapers.any { it.isCartoonCapable() } -> 0
            group.scrapers.any { it.isCartoonTagged() } -> 1
            else -> 2
        }
    }

internal fun List<PluginProviderGroup>.prioritizeStreamLookups(animeFirst: Boolean = false): List<PluginProviderGroup> {
    fun PluginScraper.priority(): Int = streamLookupPriority(animeFirst)
    return withIndex()
        .sortedWith(compareBy<IndexedValue<PluginProviderGroup>> { (_, group) ->
            group.scrapers.minOfOrNull { it.priority() } ?: Int.MAX_VALUE
        }.thenBy { it.index })
        .map { (_, group) ->
            group.copy(
                scrapers = group.scrapers.withIndex()
                    .sortedWith(compareBy<IndexedValue<PluginScraper>> { it.value.priority() }
                        .thenBy { it.index })
                    .map { it.value },
            )
        }
}

internal fun List<AddonStreamGroup>.toEmptyStateReason(anyLoading: Boolean): StreamsEmptyStateReason? {
    if (anyLoading || any { it.streams.isNotEmpty() }) {
        return null
    }

    return if (isNotEmpty() && all { !it.error.isNullOrBlank() }) {
        StreamsEmptyStateReason.StreamFetchFailed
    } else {
        StreamsEmptyStateReason.NoStreamsFound
    }
}

/** Ensure a failed or interrupted stream request cannot leave provider rows spinning forever. */
internal fun StreamsUiState.settleInterruptedProviderLoads(
    errorMessage: String = "Provider lookup stalled. Retry to check remaining providers.",
): StreamsUiState {
    if (!isAnyLoading && groups.none { it.isLoading }) return this

    val settledGroups = groups.map { group ->
        if (!group.isLoading) {
            group
        } else {
            group.copy(
                isLoading = false,
                error = group.error ?: errorMessage.takeIf { group.streams.isEmpty() },
            )
        }
    }
    return copy(
        groups = settledGroups,
        isAnyLoading = false,
        emptyStateReason = if (settledGroups.isEmpty()) {
            StreamsEmptyStateReason.StreamFetchFailed
        } else {
            settledGroups.toEmptyStateReason(anyLoading = false)
        },
    )
}

/** Short, safe diagnostics for provider failures; never expose URLs or request tokens in the UI. */
internal fun List<AddonStreamGroup>.providerFailureSummaries(limit: Int = 5): List<Pair<String, String>> =
    asSequence()
        .filter { it.streams.isEmpty() && !it.isLoading && !it.error.isNullOrBlank() }
        .distinctBy { it.addonName.trim().lowercase() }
        .take(limit.coerceAtLeast(0))
        .map { group -> group.addonName to providerFailureSummary(group.error.orEmpty()) }
        .toList()

internal fun providerFailureSummary(error: String): String {
    val status = Regex("(?:http|status)\\s*[:=]?\\s*(\\d{3})", RegexOption.IGNORE_CASE)
        .find(error)?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (status != null) {
        return when (status) {
            401 -> "Authorization required (HTTP 401)."
            403 -> "Access denied by the provider (HTTP 403)."
            404 -> "Provider endpoint not found (HTTP 404)."
            429 -> "Provider rate limited the request (HTTP 429)."
            in 500..599 -> "Provider site returned an error (HTTP $status)."
            else -> "Provider request returned HTTP $status."
        }
    }

    val normalized = error.lowercase()
    return when {
        "timeout" in normalized || "timed out" in normalized -> "Provider request timed out."
        "could not match" in normalized || "mapping required" in normalized || "unverified" in normalized ->
            "This episode could not be matched to the provider's catalog."
        "json" in normalized || "unexpected response" in normalized -> "Provider returned an unexpected response."
        else -> "Provider request failed."
    }
}

internal suspend fun <T> runCatchingUnlessCancelled(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }

internal fun PluginRuntimeResult.toStreamItem(
    scraper: PluginScraper,
    addonName: String = scraper.name,
    addonId: String = "plugin:${scraper.id}",
    includeScraperNameInSubtitle: Boolean = false,
): StreamItem {
    val subtitleParts = listOfNotNull(
        scraper.name.takeIf { includeScraperNameInSubtitle && it.isNotBlank() },
        quality?.takeIf { it.isNotBlank() },
        size?.takeIf { it.isNotBlank() },
        language?.takeIf { it.isNotBlank() },
    )
    val requestHeaders = headers
        .orEmpty()
        .mapNotNull { (key, value) ->
            val headerName = key.trim()
            val headerValue = value.trim()
            if (headerName.isBlank() || headerValue.isBlank() || headerName.equals("Range", ignoreCase = true)) {
                null
            } else {
                headerName to headerValue
            }
        }
        .toMap()

    val normalizedUrl = normalizeStreamUrl(url)
    val externalSitePlayer = normalizeStreamType(type) == "external"
    val safeExternalUrl = normalizedUrl.takeIf {
        it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
    }
    return StreamItem(
        name = name ?: title,
        title = title,
        description = subtitleParts.joinToString(" • ").ifBlank { null },
        declaredAudioLanguage = language?.takeIf { it.isNotBlank() },
        url = normalizedUrl.takeUnless { externalSitePlayer || it.isBlank() },
        externalUrl = safeExternalUrl.takeIf { externalSitePlayer },
        infoHash = infoHash,
        sourceName = scraper.name,
        addonName = addonName,
        addonId = addonId,
        addonLogo = scraper.logo?.takeIf { it.isNotBlank() } ?: providerLogoUrl(scraper.name),
        streamType = normalizeStreamType(type),
        behaviorHints = if (requestHeaders.isEmpty()) {
            StreamBehaviorHints(morrowCheck = morrowCheck, seekable = seekable, morrowSlow = morrowSlow, morrowSpeedMBps = morrowSpeedMBps, morrowSeekUrl = morrowSeekUrl)
        } else {
            StreamBehaviorHints(
                notWebReady = true,
                proxyHeaders = StreamProxyHeaders(request = requestHeaders),
                morrowCheck = morrowCheck,
                seekable = seekable,
                morrowSlow = morrowSlow,
                morrowSpeedMBps = morrowSpeedMBps,
                morrowSeekUrl = morrowSeekUrl,
            )
        },
        externalSubtitles = subtitles?.map {
            StreamSubtitle(
                url = it.url,
                language = it.language,
                name = it.name,
                headers = it.headers
            )
        } ?: emptyList()
    )
}

/** Reject a result only when it explicitly identifies a different season/episode. */
internal fun StreamItem.matchesRequestedEpisode(season: Int?, episode: Int?): Boolean =
    matchesRequestedEpisode(season, episode, listOfNotNull(name, title, description).joinToString(" "))

/** Accept a season-local label or a verified, unqualified flat-catalog episode label. */
internal fun StreamItem.matchesRequestedAnimeEpisode(
    season: Int?,
    episode: Int?,
    absoluteEpisode: Int?,
    numbering: String? = null,
): Boolean {
    if (season == null || episode == null) return true
    val metadata = listOfNotNull(name, title, description).joinToString(" ")
    val coordinate = parseEpisodeCoordinate(metadata) ?: return true
    val verifiedAbsolute = absoluteEpisode?.takeIf { it > 0 }
    val numberingMode = numbering?.trim()?.lowercase()

    if (coordinate.season != null) {
        if (numberingMode == "absolute" && season == 1) {
            val expected = verifiedAbsolute ?: episode
            return coordinate.season == 1 && coordinate.episode == expected
        }
        if (coordinate.season == season && coordinate.episode == episode) return true
        return numberingMode == "absolute" && coordinate.season == 1 &&
            verifiedAbsolute != null && coordinate.episode == verifiedAbsolute
    }

    return when (numberingMode) {
        "season-local" -> coordinate.episode == episode
        "absolute" -> {
            val expectedEpisode = if (season > 1) verifiedAbsolute ?: return false else episode
            coordinate.episode == expectedEpisode
        }
        else -> {
            // Without a declared scheme, a later-season E1 can mean either S2E1
            // or series E1. Do not guess from an episode-only label when the
            // AniList-to-series crosswalk is unavailable.
            if (season > 1) {
                val expected = verifiedAbsolute ?: return false
                coordinate.episode == expected
            } else {
                coordinate.episode == episode
            }
        }
    }
}

internal fun PluginRuntimeResult.matchesRequestedEpisode(season: Int?, episode: Int?): Boolean =
    matchesRequestedEpisode(season, episode, listOfNotNull(name, title, quality, size).joinToString(" "))

/** Accept either the selected season coordinate or a verified absolute anime coordinate. */
internal fun PluginRuntimeResult.matchesRequestedAnimeEpisode(
    scraper: PluginScraper,
    season: Int?,
    episode: Int?,
    absoluteEpisode: Int?,
    entryEpisode: Int? = null,
): Boolean {
    if (season == null || episode == null) return true
    val metadata = listOfNotNull(name, title, quality, size).joinToString(" ")
    val coordinate = parseEpisodeCoordinate(metadata) ?: return true
    val absoluteNumbering = scraper.usesAbsoluteAnimeEpisodeNumbering()
    val entryNumbering = scraper.usesAniListEntryEpisodeNumbering() && entryEpisode?.let { it > 0 } == true
    if (coordinate.season == null) {
        val expectedEpisode = if (entryNumbering) {
            entryEpisode ?: return false
        } else if (absoluteNumbering && season > 1) {
            absoluteEpisode?.takeIf { it > 0 } ?: return false
        } else {
            episode
        }
        return coordinate.episode == expectedEpisode
    }

    if (entryNumbering) {
        if (coordinate.season == 1) return coordinate.episode == entryEpisode
        return coordinate.season == season && coordinate.episode == episode
    }
    if (absoluteNumbering && season == 1) {
        val expected = absoluteEpisode?.takeIf { it > 0 } ?: episode
        return coordinate.season == 1 && coordinate.episode == expected
    }
    if (coordinate.season == season && coordinate.episode == episode) return true
    val providerEpisode = absoluteEpisode?.takeIf { absoluteNumbering && it > 0 } ?: return false
    return coordinate.season == 1 && coordinate.episode == providerEpisode
}

/** Keep episode-mismatch failures visible instead of making a provider look like it returned nothing. */
internal data class PluginEpisodeFilterResult(
    val matched: List<PluginRuntimeResult>,
    val rejectedCount: Int,
)

internal fun filterPluginEpisodeResults(
    results: List<PluginRuntimeResult>,
    scraper: PluginScraper,
    isAnime: Boolean,
    season: Int?,
    episode: Int?,
    absoluteEpisode: Int?,
    entryEpisode: Int? = null,
): PluginEpisodeFilterResult {
    val matched = results.filter { result ->
        if (isAnime) {
            result.matchesRequestedAnimeEpisode(
                scraper = scraper,
                season = season,
                episode = episode,
                absoluteEpisode = absoluteEpisode,
                entryEpisode = entryEpisode,
            )
        } else {
            result.matchesRequestedEpisode(season, episode)
        }
    }
    return PluginEpisodeFilterResult(matched = matched, rejectedCount = results.size - matched.size)
}

internal fun PluginEpisodeFilterResult.failureMessage(
    season: Int?,
    episode: Int?,
): String? {
    if (matched.isNotEmpty()) return null
    if (rejectedCount == 0) return "Provider returned no streams for this title/episode."
    return if (season != null && episode != null) {
        "Provider returned $rejectedCount stream result(s), but none matched S${season}E$episode."
    } else {
        "Provider returned $rejectedCount stream result(s), but none matched the selected episode."
    }
}

private fun matchesRequestedEpisode(season: Int?, episode: Int?, metadata: String): Boolean {
    if (season == null || episode == null) return true
    val coordinate = parseEpisodeCoordinate(metadata) ?: return true
    return if (coordinate.season != null) {
        coordinate.season == season && coordinate.episode == episode
    } else {
        coordinate.episode == episode
    }
}

private data class ParsedEpisodeCoordinate(val season: Int?, val episode: Int)

/** Parse only explicit season/episode labels; avoid treating arbitrary title or quality digits as episodes. */
private fun parseEpisodeCoordinate(metadata: String): ParsedEpisodeCoordinate? {
    val seasonEpisode = Regex(
        "(?i)\\bS(?:eason)?\\s*(\\d{1,2})[\\s._:/-]*E(?:pisode|p)?\\s*(\\d{1,5})\\b|\\b(\\d{1,2})x(\\d{1,5})\\b",
    ).find(metadata)
    if (seasonEpisode != null) {
        val groups = seasonEpisode.groupValues
        val season = (groups[1].ifBlank { groups[3] }).toIntOrNull()
        val episode = (groups[2].ifBlank { groups[4] }).toIntOrNull()
        if (season != null && episode != null && season > 0 && episode > 0) {
            return ParsedEpisodeCoordinate(season, episode)
        }
    }

    val labeledEpisode = Regex("(?i)\\b(?:episode|ep)\\s*[#.:_-]?\\s*(\\d{1,5})\\b")
        .find(metadata)
        ?: Regex("(?i)(?:^|[\\s._:/-])E\\s*[#.:_-]?\\s*(\\d{1,5})\\b").find(metadata)
        ?: return null
    val episode = labeledEpisode.groupValues.lastOrNull()?.toIntOrNull() ?: return null
    return episode.takeIf { it > 0 }?.let { ParsedEpisodeCoordinate(season = null, episode = it) }
}

internal fun List<StreamItem>.sortedForGroupedDisplay(): List<StreamItem> =
    sortedWith(
        compareBy<StreamItem>(
            { providerDisplayName(it.addonName).lowercase() },
            // Hindi audio first, then links that can seek, then quality.
            { !it.isHindiStream() },
            { it.isOtherLanguageStream() },
            { it.isKnownUnseekable() && it.behaviorHints.morrowSeekUrl == null },
            // Highest quality first within a provider (4K, then 1080p, ...), regardless of server.
            { -streamQualityRank(it) },
            { it.sourceName.orEmpty().lowercase() },
            { it.serverDisplayKey() },
            { it.audioGroup().ordinal },
            { it.streamLabel.lowercase() },
            { it.streamSubtitle.orEmpty().lowercase() },
        ),
    )

private fun String.fallbackRepositoryLabel(): String {
    val withoutQuery = substringBefore("?")
    val withoutManifest = withoutQuery.removeSuffix("/manifest.json")
    val host = withoutManifest.substringAfter("://", withoutManifest).substringBefore('/')
    return host.ifBlank {
        withoutManifest.substringAfterLast('/').ifBlank {
            runBlocking { getString(Res.string.streams_plugin_repository_fallback) }
        }
    }
}

/** Manifest capabilities, rather than provider names, determine source filters. */
internal fun sourceCategories(types: List<String>): Set<String> = types.mapNotNull {
    when (normalizePluginType(it)) {
        "anime" -> "anime"
        "movie", "movies" -> "movies"
        "tv", "series", "show", "shows" -> "series"
        else -> null
    }
}.toSet()

/** Use stream routes; a manifest can also advertise unrelated catalog or metadata types. */
internal fun AddonManifest.streamSourceCategories(): Set<String> =
    sourceCategories(resources.filter { it.name.equals("stream", ignoreCase = true) }.flatMap { it.types })

/** Display category is separate from supported request types. Salt's movie/TV routes
 * cover cartoons, but the user finds these anime-focused providers in the Anime tab. */
internal fun PluginScraper.sourceCategories(): Set<String> {
    val saltIdentities = setOf("animesalt", "saltanime", "animesalthindidub", "saltanimehindidub")
    val providerId = id.substringAfterLast(':').lowercase().filter(Char::isLetterOrDigit)
    val providerName = name.lowercase().filter(Char::isLetterOrDigit)
    if (providerId in saltIdentities || providerName in saltIdentities) return setOf("anime")
    return sourceCategories(supportedTypes) +
        (if (isAnimeProvider()) setOf("anime") else emptySet()) +
        (if (isCartoonTagged() || isDedicatedCartoonProvider()) setOf("cartoons") else emptySet())
}

internal fun AddonStreamGroup.matchesSourceCategory(category: String): Boolean =
    if (category == "movies-series") sourceCategories.any { it == "movies" || it == "series" }
    else category in sourceCategories

internal fun normalizeStreamUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.equals("undefined", ignoreCase = true) || trimmed.equals("null", ignoreCase = true)) {
        return ""
    }
    val withScheme = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
    return if (' ' in withScheme) withScheme.replace(" ", "%20") else withScheme
}

private val streamQualityRegex = Regex("(4320|2160|1440|1080|720|576|480|360|240)p|\\b(4k|uhd)\\b", RegexOption.IGNORE_CASE)

/** Vertical resolution found in the stream's name/title/description (4K/UHD = 2160), 0 if unknown. */
internal fun streamQualityRank(stream: StreamItem): Int {
    val text = listOfNotNull(stream.streamLabel, stream.streamSubtitle, stream.name, stream.title, stream.description)
        .joinToString(" ")
    return streamQualityRegex.findAll(text).maxOfOrNull { match ->
        match.groupValues[1].toIntOrNull() ?: 2160
    } ?: 0
}
