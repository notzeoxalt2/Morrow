package com.nuvio.app.features.anime

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.details.MetaVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

@Serializable
data class AniListResponse(
    val data: AniListData? = null,
)

@Serializable
data class AniListData(
    val Page: AniListPage? = null,
    val Media: AniListMediaItem? = null,
)

@Serializable
data class AniListPage(
    val media: List<AniListMediaItem> = emptyList(),
)

@Serializable
data class AniListMediaItem(
    val id: Int = 0,
    val idMal: Int? = null,
    val format: String? = null,
    val title: AniListTitle? = null,
    /** Official alternate spellings used by provider title-search catalogs. */
    val synonyms: List<String> = emptyList(),
    val bannerImage: String? = null,
    val coverImage: AniListCoverImage? = null,
    val description: String? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val seasonYear: Int? = null,
    val averageScore: Int? = null,
    val genres: List<String> = emptyList(),
    val status: String? = null,
) {
    val displayTitle: String
        get() = title?.english?.takeIf { it.isNotBlank() }
            ?: title?.userPreferred?.takeIf { it.isNotBlank() }
            ?: title?.romaji?.takeIf { it.isNotBlank() }
            ?: title?.native.orEmpty()
}

@Serializable
data class AniListTitle(
    val english: String? = null,
    val romaji: String? = null,
    val userPreferred: String? = null,
    val native: String? = null,
)

@Serializable
data class AniListCoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
    val color: String? = null,
)

@Serializable
data class AniZipResponse(
    val titles: Map<String, String?> = emptyMap(),
    val mappings: AniZipMappings? = null,
    val episodes: Map<String, AniZipEpisode>? = null,
)

@Serializable
data class AniZipMappings(
    val anilist_id: Int? = null,
    val mal_id: Int? = null,
    val thetvdb_id: Int? = null,
    val imdb_id: String? = null,
    val themoviedb_id: String? = null,
    val type: String? = null,
)

@Serializable
data class AniZipEpisode(
    val episodeNumber: Int? = null,
    val seasonNumber: Int? = null,
    val absoluteEpisodeNumber: Int? = null,
    val episode: String? = null,
    val airDate: String? = null,
    val title: Map<String, String?>? = null,
    val image: String? = null,
    val overview: String? = null,
    val summary: String? = null,
) {
    val displayTitle: String?
        get() = title?.get("en")?.takeIf { it.isNotBlank() }
            ?: title?.get("x-jat")?.takeIf { it.isNotBlank() }
            ?: title?.get("ja")
}

/** One episode crosswalk, retaining which AniList entry supplied its MAL mapping. */
internal data class AniListEpisodeCrosswalk(
    val media: AniListMediaItem,
    val episode: AniZipEpisode,
    val malId: Int?,
    val entryEpisode: Int? = episode.episode?.toIntOrNull(),
)

internal fun buildAniListEpisodeCrosswalks(
    candidateMappings: List<Pair<AniListMediaItem, AniZipResponse>>,
    fallbackMedia: AniListMediaItem? = null,
    fallbackMapping: AniZipResponse? = null,
): List<AniListEpisodeCrosswalk> {
    val mappings = candidateMappings + listOfNotNull(
        fallbackMedia?.let { media -> fallbackMapping?.let { media to it } },
    )
    return mappings.flatMap { (media, mapping) ->
        mapping.episodes.orEmpty().map { (key, episode) ->
            AniListEpisodeCrosswalk(
                media = media,
                episode = episode,
                malId = mapping.mappings?.mal_id,
                entryEpisode = key.toIntOrNull() ?: episode.episode?.toIntOrNull(),
            )
        }
    }.filter { candidate ->
        // AniZip can know an installment-local episode, title, or air date
        // without a TVDB season/episode coordinate. Keep those records so the
        // resolver can use its exact title/date path instead of dropping a
        // valid AniList entry before crosswalk matching starts.
        (candidate.entryEpisode ?: 0) > 0 ||
            (candidate.episode.episodeNumber ?: 0) > 0 ||
            !candidate.episode.displayTitle.isNullOrBlank() ||
            !candidate.episode.airDate.isNullOrBlank()
    }
}

private val animeIsoDatePattern = Regex("\\d{4}-\\d{2}-\\d{2}")

/**
 * Resolve a TMDB episode to AniZip without assuming that AniList's season number
 * matches TMDB's. Split anime entries commonly number every AniList season as 1.
 * Coordinates are accepted only when known title and air-date evidence does not
 * contradict them. Different catalogues may divide a long show into different seasons.
 */
internal fun resolveAniListEpisodeCrosswalk(
    video: MetaVideo,
    candidates: List<AniListEpisodeCrosswalk>,
): AniListEpisodeCrosswalk? {
    val episodeNumber = video.episode?.takeIf { it > 0 } ?: return null
    val valid = candidates.filter {
        (it.entryEpisode ?: 0) > 0 || (it.episode.episodeNumber ?: 0) > 0
    }

    fun unique(matches: List<AniListEpisodeCrosswalk>): AniListEpisodeCrosswalk? =
        matches.distinctBy { Triple(it.media.id, it.episode, it.malId) }
            .singleOrNull()

    val exactSeason = video.season?.takeIf { it > 0 }?.let { season ->
        unique(valid.filter {
            it.episode.seasonNumber == season && it.episode.episodeNumber == episodeNumber
        })
    }
    val normalizedTitle = normalizeAnimeEpisodeTitle(video.title)
    val releaseDate = video.released?.take(10)?.takeIf(animeIsoDatePattern::matches)
    fun episodeDate(candidate: AniListEpisodeCrosswalk): String? =
        candidate.episode.airDate?.take(10)?.takeIf(animeIsoDatePattern::matches)
    if (exactSeason != null) {
        val candidateTitle = normalizeAnimeEpisodeTitle(exactSeason.episode.displayTitle.orEmpty())
        val candidateDate = episodeDate(exactSeason)
        val titleConflict = normalizedTitle != null && candidateTitle != null && normalizedTitle != candidateTitle
        val dateConflict = releaseDate != null && candidateDate != null && releaseDate != candidateDate
        if (!titleConflict && !dateConflict) return exactSeason
        if (normalizedTitle != null && releaseDate != null) {
            unique(valid.filter {
                episodeDate(it) == releaseDate &&
                    normalizeAnimeEpisodeTitle(it.episode.displayTitle.orEmpty()) == normalizedTitle
            })?.let { return it }
        }
        // A conflicting coordinate alone cannot identify the requested episode.
        return null
    }
    if (normalizedTitle != null) {
        val titleMatches = valid.filter {
            normalizeAnimeEpisodeTitle(it.episode.displayTitle.orEmpty()) == normalizedTitle
        }
        if (releaseDate != null) {
            unique(titleMatches.filter { episodeDate(it) == releaseDate })?.let { return it }
        }
        unique(titleMatches.filter { releaseDate == null || episodeDate(it) == null || episodeDate(it) == releaseDate })
            ?.let { return it }
    }

    if ((video.season ?: 0) <= 0) return null
    val releaseYear = video.released?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2200 }
        ?: return null
    val yearMatches = valid.filter { candidate ->
        val candidateTitle = normalizeAnimeEpisodeTitle(candidate.episode.displayTitle.orEmpty())
        val candidateDate = episodeDate(candidate)
        // AniZip's map key is the episode number inside its AniList entry. Some
        // records omit episodeNumber even though the key is present; use that
        // key as the season-local fallback only when the AniList installment's
        // own release year matches this TMDB episode. The year guard prevents a
        // franchise-wide key from being mistaken for a later-season local E1.
        val candidateSeasonEpisode = candidate.episode.episodeNumber ?: candidate.entryEpisode
        candidate.media.seasonYear == releaseYear &&
            candidateSeasonEpisode == episodeNumber &&
            (normalizedTitle == null || candidateTitle == null || normalizedTitle == candidateTitle) &&
            (releaseDate == null || candidateDate == null || releaseDate == candidateDate) &&
            candidate.media.format?.uppercase() in setOf("TV", "TV_SHORT", "ONA", "OVA")
    }
    return unique(yearMatches)
}

/** Avoid matching generic episode labels while allowing TMDB's SxEy title prefix. */
private fun normalizeAnimeEpisodeTitle(value: String): String? {
    val normalized = value
        .replace(Regex("(?i)^\\s*s\\d{1,2}\\s*e\\s*\\d{1,3}\\s*[-:|.]?\\s*"), "")
        .replace(Regex("(?i)^\\s*episode\\s*\\d+\\s*[:|.-]?\\s*"), "")
        .lowercase()
        .filter(Char::isLetterOrDigit)
    return normalized.takeIf { it.length >= 4 && !it.matches(Regex("episode\\d+")) }
}

/** A season-local AniZip number is not a franchise-wide number unless it carries an offset. */
internal fun AniListEpisodeCrosswalk.verifiedAbsoluteEpisodeNumber(video: MetaVideo): Int? {
    val absolute = episode.absoluteEpisodeNumber?.takeIf { it > 0 } ?: return null
    val local = episode.episodeNumber?.takeIf { it > 0 } ?: return null
    return absolute.takeIf { (video.season ?: 1) <= 1 || it > local }
}

@Serializable
data class JikanResponse(
    val data: JikanAnimeData? = null,
)

@Serializable
data class JikanAnimeData(
    val mal_id: Int = 0,
    val score: Double? = null,
    val scored_by: Int? = null,
    val rank: Int? = null,
    val popularity: Int? = null,
    val synopsis: String? = null,
    val background: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
)

@Serializable
data class TenraiEpisodeResponse(
    val data: TenraiEpisodeData? = null,
)

@Serializable
data class TenraiEpisodeData(
    val mal_id: Int = 0,
    val filler: Boolean? = null,
    val recap: Boolean? = null,
)

@Serializable
data class TenraiEpisodeListResponse(
    val pagination: TenraiPagination? = null,
    val data: List<TenraiEpisodeData> = emptyList(),
)

@Serializable
data class TenraiPagination(
    val has_next_page: Boolean = false,
)

enum class AnimeEpisodeClassification {
    Filler,
    Recap,
}

internal data class AnimeMalEpisodeLookup(
    val malId: Int,
    val episode: Int,
)

/** Resolve the MAL episode coordinate without confusing a TMDB season-local index with an anime episode. */
internal fun resolveAnimeMalEpisodeLookup(
    malId: Int?,
    episodeMalId: Int?,
    season: Int?,
    episode: Int?,
    absoluteEpisode: Int?,
    entryEpisode: Int? = null,
): AnimeMalEpisodeLookup? {
    val localEpisode = episode?.takeIf { it > 0 } ?: return null
    val verifiedAbsoluteEpisode = absoluteEpisode?.takeIf { it > 0 }
    val resolvedEpisodeMalId = episodeMalId?.takeIf { it > 0 }
    val resolvedMalId = resolvedEpisodeMalId
        ?: malId?.takeIf { it > 0 && (season == null || season <= 1 || verifiedAbsoluteEpisode != null) }
        ?: return null
    // A split cour may start partway through a TV season, so its MAL entry
    // uses the verified entry episode rather than the TV season's episode.
    val resolvedEpisode = if (resolvedEpisodeMalId != null) {
        entryEpisode?.takeIf { it > 0 } ?: localEpisode.takeIf { season == null || season <= 1 }
    } else {
        verifiedAbsoluteEpisode
            ?: localEpisode.takeIf { season == null || season <= 1 }
    }
        ?: return null
    return AnimeMalEpisodeLookup(malId = resolvedMalId, episode = resolvedEpisode)
}

/** Keep every matching AniList season entry; later sequels can carry the only AniZip crosswalk for a TMDB season. */
internal fun animeSeasonMappingCandidates(
    metaName: String,
    candidates: List<AniListMediaItem>,
): List<AniListMediaItem> {
    val baseTitle = metaName.lowercase().filter(Char::isLetterOrDigit)
    if (baseTitle.isBlank()) return emptyList()

    return candidates.distinctBy(AniListMediaItem::id).filter { candidate ->
        val format = candidate.format?.uppercase()
        val titles = listOfNotNull(
            candidate.title?.english,
            candidate.title?.romaji,
            candidate.title?.native,
            candidate.title?.userPreferred,
        ) + candidate.synonyms
        val normalizedTitles = titles.map { it.lowercase().filter(Char::isLetterOrDigit) }
        format in setOf("TV", "TV_SHORT", "ONA", "OVA") &&
            normalizedTitles.any { title ->
                if (title.isBlank()) return@any false
                if (title == baseTitle) return@any true
                if (!title.startsWith(baseTitle)) return@any false

                val suffix = title.removePrefix(baseTitle)
                val explicitInstallment = suffix.startsWith("season") || suffix.startsWith("thefinalseason") ||
                    suffix.startsWith("finalseason") || suffix.startsWith("part") ||
                    suffix.startsWith("cour") || suffix.firstOrNull()?.isDigit() == true
                // Many anime sequels are titled by their story arc instead of
                // "Season 2" (e.g. Tokyo Revengers: Tenjiku-hen or Naruto
                // Shippuden). Those entries still need AniZip's AniList-ID
                // crosswalk to avoid sending a season-local E1 request to the
                // original season. Keep multi-episode TV entries, but exclude
                // common franchise side stories that share a title prefix.
                val sideStory = listOf(
                    "chibi", "juniorhigh", "jrhigh", "picturedrama", "parody", "recap", "special",
                ).any(suffix::startsWith)
                explicitInstallment || (!sideStory && (candidate.episodes ?: 0) > 1)
            }
    }
}

/** Pick a stable base-series AniList ID even when search returns duplicate title matches. */
internal fun selectBaseAnimeMappingCandidate(
    metaName: String,
    candidates: List<AniListMediaItem>,
): AniListMediaItem? {
    val normalizedMetaName = metaName.lowercase().filter(Char::isLetterOrDigit)
    if (normalizedMetaName.isBlank()) return null

    val formatRank = mapOf("TV" to 0, "TV_SHORT" to 1, "ONA" to 2, "OVA" to 3)
    return candidates.asSequence()
        .filter { it.id > 0 && it.format?.uppercase() in formatRank }
        .filter { candidate ->
            (listOfNotNull(
                candidate.title?.english,
                candidate.title?.romaji,
                candidate.title?.native,
                candidate.title?.userPreferred,
            ) + candidate.synonyms).any { title ->
                title.lowercase().filter(Char::isLetterOrDigit) == normalizedMetaName
            }
        }
        // AniList search can return multiple exact-title entries (TV, ONA, recap, or sequel).
        // Anchor cross-season lookup on the original TV series when one exists.
        .sortedWith(
            compareBy<AniListMediaItem> { formatRank[it.format?.uppercase()] ?: Int.MAX_VALUE }
                .thenBy { it.seasonYear ?: Int.MAX_VALUE }
                .thenByDescending { it.episodes ?: 0 }
                .thenBy { it.id },
        )
        .firstOrNull()
}

/**
 * Anime metadata & ID mapping service ported from SmoothVega's animeMetadata.ts.
 * Integrates AniList GraphQL (graphql.anilist.co), AniZip (api.ani.zip), and Tenrai/MAL.
 */
object AnimeMetadataService {
    private val log = Logger.withTag("AnimeMetadataService")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private const val ANILIST_URL = "https://graphql.anilist.co"
    private const val ANIZIP_URL = "https://api.ani.zip/mappings"
    private const val TENRAI_URL = "https://api.tenrai.org/v1/anime"
    private const val KITSU_URL = "https://kitsu.io/api/edge/anime"
    private const val TVMAZE_URL = "https://api.tvmaze.com"

    private val searchCache = mutableMapOf<String, List<AniListMediaItem>>()
    private val idCache = mutableMapOf<Int, AniListMediaItem>()
    private val aniZipCache = mutableMapOf<Int, AniZipResponse>()
    private val aniZipGates = mutableMapOf<Int, Mutex>()
    private val episodeClassificationCache = AnimeEpisodeClassificationCache()
    private val cacheMutex = Mutex()

    private const val SEARCH_QUERY = """
        query SearchAnime(${'$'}search: String) {
          Page(page: 1, perPage: 50) {
            media(search: ${'$'}search, type: ANIME, isAdult: false) {
              id
              idMal
              format
              title {
                english
                romaji
                userPreferred
                native
              }
              synonyms
              bannerImage
              coverImage {
                extraLarge
                large
                color
              }
              description(asHtml: false)
              episodes
              duration
              seasonYear
              averageScore
              genres
              status
            }
          }
        }
    """

    private const val ID_QUERY = """
        query AnimeById(${'$'}id: Int) {
          Media(id: ${'$'}id, type: ANIME, isAdult: false) {
            id
            idMal
            format
            title {
              english
              romaji
              userPreferred
              native
            }
            synonyms
            bannerImage
            coverImage {
              extraLarge
              large
              color
            }
            description(asHtml: false)
            episodes
            duration
            seasonYear
            averageScore
            genres
            status
          }
        }
    """

    suspend fun searchAniList(title: String): List<AniListMediaItem> {
        val clean = title.trim()
        if (clean.isBlank()) return emptyList()
        val cacheKey = clean.lowercase()
        cacheMutex.withLock { searchCache[cacheKey] }?.let { return it }

        return try {
            val payload = buildJsonObject {
                put("query", SEARCH_QUERY)
                putJsonObject("variables") {
                    put("search", clean)
                }
            }.toString()

            val responseText = withTimeoutOrNull(5000L) {
                httpPostJsonWithHeaders(
                    url = ANILIST_URL,
                    body = payload,
                    headers = mapOf(
                        "Content-Type" to "application/json",
                        "Accept" to "application/json",
                    )
                )
            } ?: return emptyList()

            val parsed = json.decodeFromString<AniListResponse>(responseText)
            val results = parsed.data?.Page?.media.orEmpty()
            if (results.isNotEmpty()) {
                cacheMutex.withLock {
                    searchCache[cacheKey] = results
                    results.forEach { idCache[it.id] = it }
                }
            }
            results
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log.w(t) { "AniList search failed for '$title'" }
            emptyList()
        }
    }

    suspend fun getAniListById(id: Int): AniListMediaItem? {
        if (id <= 0) return null
        cacheMutex.withLock { idCache[id] }?.let { return it }

        return try {
            val payload = buildJsonObject {
                put("query", ID_QUERY)
                putJsonObject("variables") {
                    put("id", id)
                }
            }.toString()

            val responseText = withTimeoutOrNull(5000L) {
                httpPostJsonWithHeaders(
                    url = ANILIST_URL,
                    body = payload,
                    headers = mapOf(
                        "Content-Type" to "application/json",
                        "Accept" to "application/json",
                    )
                )
            } ?: return null

            val parsed = json.decodeFromString<AniListResponse>(responseText)
            val item = parsed.data?.Media
            if (item != null) {
                cacheMutex.withLock { idCache[id] = item }
            }
            item
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log.w(t) { "AniList fetch failed for id=$id" }
            null
        }
    }

    suspend fun searchKitsuId(title: String): String? {
        val clean = title.trim()
        if (clean.isBlank()) return null
        return try {
            val encoded = clean.encodeURLParameter()
            val url = "$KITSU_URL?filter[text]=$encoded&page[limit]=1"
            val text = withTimeoutOrNull(4000L) { httpGetText(url) } ?: return null
            val root = json.parseToJsonElement(text).jsonObject
            val data = root["data"]?.jsonArray
            val first = data?.firstOrNull()?.jsonObject
            first?.get("id")?.jsonPrimitive?.content
        } catch (_: Throwable) { null }
    }

    suspend fun getAniZipMappings(anilistId: Int): AniZipResponse? {
        if (anilistId <= 0) return null
        cacheMutex.withLock { aniZipCache[anilistId] }?.let { return it }
        // Every anime provider asks for the same mapping at once when a title opens. One request
        // at a time per id: the rest wait for it and read the cache instead of racing 12 copies
        // of the same call (which crowded the connection and timed some of them out).
        val gate = cacheMutex.withLock { aniZipGates.getOrPut(anilistId) { Mutex() } }
        return gate.withLock { fetchAniZipMappings(anilistId) }
    }

    private suspend fun fetchAniZipMappings(anilistId: Int): AniZipResponse? {
        cacheMutex.withLock { aniZipCache[anilistId] }?.let { return it }
        return try {
            val url = "$ANIZIP_URL?anilist_id=$anilistId"
            val text = withTimeoutOrNull(5000L) {
                httpGetText(url)
            } ?: return null

            val parsed = json.decodeFromString<AniZipResponse>(text)
            cacheMutex.withLock { aniZipCache[anilistId] = parsed }
            parsed
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log.w(t) { "AniZip lookup failed for anilistId=$anilistId" }
            null
        }
    }

    suspend fun getMalDetails(malId: Int): JikanAnimeData? {
        if (malId <= 0) return null
        return try {
            val url = "$TENRAI_URL/$malId"
            val text = withTimeoutOrNull(5000L) {
                httpGetText(url)
            } ?: return null

            val parsed = json.decodeFromString<JikanResponse>(text)
            parsed.data
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log.w(t) { "Tenrai MAL lookup failed for malId=$malId" }
            null
        }
    }

    /** Returns a community classification for one exact MAL episode, or null when unknown/canon. */
    suspend fun getEpisodeClassification(malId: Int, episode: Int): AnimeEpisodeClassification? {
        if (malId <= 0 || episode <= 0) return null
        val cacheKey = "$malId:$episode"
        return try {
            episodeClassificationCache.get(cacheKey) {
                val response = withTimeoutOrNull(3_500L) {
                    httpGetText("$TENRAI_URL/$malId/episodes/$episode")
                } ?: return@get AnimeEpisodeClassificationLookup(value = null, cacheable = false)
                val payload = json.decodeFromString<TenraiEpisodeResponse>(response).data
                    ?: return@get AnimeEpisodeClassificationLookup(value = null, cacheable = false)
                if (payload.mal_id != episode) {
                    AnimeEpisodeClassificationLookup(value = null, cacheable = false)
                } else {
                    AnimeEpisodeClassificationLookup(
                        value = classifyAnimeEpisode(payload.filler, payload.recap),
                        cacheable = true,
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            log.w(error) { "Tenrai episode classification failed for $cacheKey" }
            null
        }
    }

    private val fillerEpisodesCache = HashMap<Int, Set<Int>>()

    /**
     * MAL episode numbers marked filler for a whole show (Tenrai/Jikan list, 100 per page).
     * Used to colour filler episodes in the episode grids. Empty when unknown.
     */
    suspend fun getFillerEpisodes(malId: Int): Set<Int> {
        if (malId <= 0) return emptySet()
        cacheMutex.withLock { fillerEpisodesCache[malId] }?.let { return it }
        val result = mutableSetOf<Int>()
        var page = 1
        var complete = false
        try {
            while (page <= 20) {
                val text = withTimeoutOrNull(6_000L) {
                    httpGetText("$TENRAI_URL/$malId/episodes?page=$page")
                } ?: break
                val parsed = json.decodeFromString<TenraiEpisodeListResponse>(text)
                parsed.data.forEach { if (it.filler == true && it.mal_id > 0) result += it.mal_id }
                if (parsed.pagination?.has_next_page != true) {
                    complete = true
                    break
                }
                page++
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            log.w(t) { "Tenrai filler list failed for malId=$malId" }
        }
        val value = result.toSet()
        if (complete) cacheMutex.withLock { fillerEpisodesCache[malId] = value }
        return value
    }

    internal fun classifyAnimeEpisode(filler: Boolean?, recap: Boolean?): AnimeEpisodeClassification? =
        when {
            filler == true -> AnimeEpisodeClassification.Filler
            recap == true -> AnimeEpisodeClassification.Recap
            else -> null
        }

    /**
     * Enriches a MetaDetails item using AniList GraphQL, AniZip mappings, and MAL data.
     * Supplements missing banner images, high-res posters, episode stills, and ratings.
     */
    suspend fun resolveAniListId(meta: MetaDetails?, title: String, lookupId: String?): Int? {
        val searchTitle = meta?.name?.takeIf(String::isNotBlank) ?: title
        val mapped = meta?.anilistId?.takeIf { it > 0 }
            ?: lookupId?.takeIf(String::isNotBlank)
                ?.let { getMappingsForLookupId(it)?.mappings?.anilist_id }
            ?: meta?.id?.takeIf(String::isNotBlank)
                ?.let { getMappingsForLookupId(it)?.mappings?.anilist_id }
            // Catalog titles carry TMDB/IMDb ids: map them through AniZip too, so a rate-limited
            // AniList search (429) no longer leaves every anime provider without a context.
            ?: sequenceOf(lookupId, meta?.id)
                .filterNotNull()
                .firstNotNullOfOrNull { getMappingsForMediaId(it, meta?.type)?.mappings?.anilist_id }
        if (mapped != null && !isImplausibleEntryForLongRunner(meta, mapped)) return mapped
        // No mapping, or the mapping pointed at a short spin-off of a long-running show
        // (One Piece -> "Koisuru ONE PIECE"): search and take the base TV entry instead.
        return selectBaseAnimeMappingCandidate(searchTitle, searchAniList(searchTitle))?.id ?: mapped
    }

    /**
     * A show with 100+ TMDB episodes can't be a 12-episode entry: that's a spin-off that merely
     * shares the franchise name.
     */
    private suspend fun isImplausibleEntryForLongRunner(meta: MetaDetails?, aniListId: Int): Boolean {
        val total = meta?.videos.orEmpty()
            .filter { (it.season ?: 0) > 0 && (it.episode ?: 0) > 0 }
            .distinctBy { it.season to it.episode }
            .size
        if (total < 100) return false
        val entry = getAniListById(aniListId) ?: return false
        val episodes = entry.episodes ?: return false
        val tvLike = entry.format == null || entry.format.equals("TV", true) || entry.format.equals("TV_SHORT", true)
        return !tvLike || episodes < total / 4
    }

    suspend fun enrichMeta(meta: MetaDetails, lookupId: String): MetaDetails {
        val extractedAniListId = resolveAniListId(meta, meta.name, lookupId)

        if (extractedAniListId == null || extractedAniListId <= 0) {
            return meta
        }

        val (aniListMedia, searchResults) = coroutineScope {
            val byId = async { getAniListById(extractedAniListId) }
            val byTitle = async { searchAniList(meta.name) }
            byId.await() to byTitle.await()
        }
        val animeCandidates = animeSeasonMappingCandidates(
            metaName = meta.name,
            candidates = listOfNotNull(aniListMedia) + searchResults,
        )
        val (animeMappings, initialMalData) = coroutineScope {
            // Ratings are optional. Fetch them in parallel so a slow MAL endpoint
            // cannot consume the entire enrichment deadline before the episode
            // crosswalk is published to the stream picker.
            val malDetails = aniListMedia?.idMal?.let { id ->
                async { withTimeoutOrNull(1_000L) { getMalDetails(id) } }
            }
            // A title search can return multiple split seasons and related TV entries.
            // Keep enough parallelism to avoid serial latency without launching dozens
            // of mapping requests at once (which can trigger rate limits and delay the
            // exact season crosswalk needed by playback).
            val mappingRequestLimit = Semaphore(permits = 4)
            val mappings = animeCandidates.map { candidate ->
                async {
                    mappingRequestLimit.withPermit {
                        candidate.id to withTimeoutOrNull(2_500L) { getAniZipMappings(candidate.id) }
                    }
                }
            }.awaitAll().mapNotNull { (id, mapping) -> mapping?.let { id to mapping } }.toMap()
            mappings to malDetails?.await()
        }
        val aniZip = animeMappings[extractedAniListId] ?: if (animeCandidates.none { it.id == extractedAniListId }) {
            withTimeoutOrNull(1_000L) { getAniZipMappings(extractedAniListId) }
        } else null
        val candidateMappings = animeCandidates.mapNotNull { candidate ->
            animeMappings[candidate.id]?.let { candidate to it }
        }
        val needsBaseFallback = extractedAniListId !in animeMappings
        val mappedAnimeEpisodes = buildAniListEpisodeCrosswalks(
            candidateMappings = candidateMappings,
            fallbackMedia = if (needsBaseFallback) {
                aniListMedia ?: AniListMediaItem(id = extractedAniListId)
            } else null,
            fallbackMapping = aniZip.takeIf { needsBaseFallback },
        )
        val malId = aniListMedia?.idMal ?: aniZip?.mappings?.mal_id
        val malData = initialMalData ?: malId?.takeIf { aniListMedia?.idMal == null }?.let { id ->
            withTimeoutOrNull(500L) { getMalDetails(id) }
        }

        var background = meta.background
        if (background.isNullOrBlank()) {
            background = aniListMedia?.bannerImage
        }

        var poster = meta.poster
        if (poster.isNullOrBlank()) {
            poster = aniListMedia?.coverImage?.extraLarge
                ?: aniListMedia?.coverImage?.large
        }

        var description = meta.description
        if (description.isNullOrBlank()) {
            description = aniListMedia?.description ?: malData?.synopsis
        }

        val ratings = meta.externalRatings.toMutableList()
        aniListMedia?.averageScore?.let { score ->
            ratings.add(
                MetaExternalRating(
                    source = "AniList",
                    value = score / 10.0,
                    isCertified = score >= 80,
                )
            )
        }
        malData?.score?.let { malScore ->
            ratings.add(
                MetaExternalRating(
                    source = "MyAnimeList",
                    value = malScore,
                    isCertified = malScore >= 8.0,
                )
            )
        }

        val genres = if (meta.genres.isEmpty() && aniListMedia != null) {
            aniListMedia.genres
        } else {
            meta.genres
        }

        // Enrich videos with episode stills and canonical titles from AniZip
        val enrichedVideos = if ((mappedAnimeEpisodes.isNotEmpty() || aniZip?.episodes != null) && meta.videos.isNotEmpty()) {
            meta.videos.map { video ->
                val resolvedMapping = resolveAniListEpisodeCrosswalk(video, mappedAnimeEpisodes)
                    ?: if (video.season == null && video.episode != null) {
                        mappedAnimeEpisodes.singleOrNull {
                            it.episode.absoluteEpisodeNumber == video.episode &&
                                (it.episode.absoluteEpisodeNumber ?: 0) > 0
                        } ?: aniZip?.episodes?.get(video.episode.toString())?.let { episode ->
                            aniListMedia?.let { media ->
                                AniListEpisodeCrosswalk(media, episode, aniZip.mappings?.mal_id)
                            }
                        }
                    } else {
                        null
                    }
                val zipEp = resolvedMapping?.episode
                val episodeMalId = resolvedMapping?.malId
                val entryId = resolvedMapping?.media?.id?.takeIf { it > 0 }
                val entryEpisode = resolvedMapping?.entryEpisode?.takeIf { it > 0 }
                val hasEntryCoordinate = entryId != null && entryEpisode != null

                if (zipEp != null) {
                    video.copy(
                        title = if (video.title.startsWith("Episode ", ignoreCase = true) && !zipEp.displayTitle.isNullOrBlank()) {
                            "Episode ${video.episode}: ${zipEp.displayTitle}"
                        } else video.title,
                        absoluteEpisodeNumber = resolvedMapping?.verifiedAbsoluteEpisodeNumber(video)
                            ?: video.absoluteEpisodeNumber,
                        animeMalId = episodeMalId ?: video.animeMalId,
                        animeEntryId = if (hasEntryCoordinate) entryId else video.animeEntryId,
                        animeEntryEpisode = if (hasEntryCoordinate) entryEpisode else video.animeEntryEpisode,
                        animeEntryTitle = if (hasEntryCoordinate) {
                            resolvedMapping?.media?.title?.english ?: resolvedMapping?.media?.title?.romaji
                        } else video.animeEntryTitle,
                        thumbnail = video.thumbnail ?: zipEp.image,
                        overview = video.overview ?: zipEp.overview ?: zipEp.summary,
                    )
                } else {
                    video
                }
            }
        } else {
            meta.videos
        }

        val resolvedImdbId = meta.imdbId?.takeIf { it.isNotBlank() }
            ?: aniZip?.mappings?.imdb_id?.takeIf { it.isNotBlank() }

        return meta.copy(
            anilistId = extractedAniListId,
            malId = malId ?: meta.malId,
            animeTitleAliases = buildList {
                add(meta.name)
                // Only the resolved entry's own names: franchise-wide candidates mixed other
                // seasons' titles ("Season 2") into a season 1 request.
                val sources = listOfNotNull(aniListMedia).ifEmpty { animeCandidates.take(1) }
                sources.forEach { media ->
                    addAll(listOfNotNull(
                        media.title?.english,
                        media.title?.romaji,
                        media.title?.userPreferred,
                        media.title?.native,
                    ))
                    addAll(media.synonyms)
                }
            }.map(String::trim)
                .filter(String::isNotBlank)
                .distinctBy { it.lowercase().filter(Char::isLetterOrDigit) }
                .take(24),
            imdbId = resolvedImdbId,
            background = background,
            poster = poster,
            description = description,
            externalRatings = ratings.distinctBy { it.source },
            genres = genres,
            videos = enrichedVideos,
        )
    }

    /** Only explicit AniList IDs belong to the AniList namespace. */
    fun extractAniListId(value: String): Int? =
        Regex("^anilist:(\\d+)(?:[:/].*)?$", RegexOption.IGNORE_CASE)
            .matchEntire(value.trim())?.groupValues?.get(1)?.toIntOrNull()

    private val lookupMappingCache = mutableMapOf<String, AniZipResponse>()

    /**
     * AniZip mapping for a TMDB ("tmdb:123", "123") or IMDb ("tt123") id. TMDB reuses numbers across
     * movies and shows, so the entry's type must agree with [mediaType] ("movie" vs anything else).
     */
    suspend fun getMappingsForMediaId(mediaId: String, mediaType: String?): AniZipResponse? {
        val raw = mediaId.trim().substringBefore(':', mediaId.trim()).let { head ->
            if (head.equals("tmdb", true)) mediaId.trim().split(':').getOrNull(1).orEmpty() else head
        }
        val query = when {
            Regex("^tt\\d{5,}$", RegexOption.IGNORE_CASE).matches(raw) -> "imdb_id=" + raw.lowercase()
            Regex("^\\d+$").matches(raw) -> "themoviedb_id=$raw"
            else -> return null
        }
        val isMovie = mediaType.equals("movie", ignoreCase = true)
        val key = "media:$query:${if (isMovie) "movie" else "tv"}"
        cacheMutex.withLock { lookupMappingCache[key] }?.let { return it }
        return try {
            val body = withTimeoutOrNull(3000L) { httpGetText("$ANIZIP_URL?$query") } ?: return null
            val mapped = json.decodeFromString<AniZipResponse>(body)
            val m = mapped.mappings ?: return null
            if (m.anilist_id == null) return null
            val entryIsMovie = m.type.equals("MOVIE", ignoreCase = true)
            if (query.startsWith("themoviedb_id") && (m.themoviedb_id != raw || entryIsMovie != isMovie)) return null
            cacheMutex.withLock { lookupMappingCache[key] = mapped }
            mapped
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            log.w(error) { "Anime media-id mapping failed for $query" }
            null
        }
    }

    suspend fun getMappingsForLookupId(lookupId: String): AniZipResponse? {
        val match = Regex("^(anilist|mal|kitsu):(\\d+)(?:[:/].*)?$", RegexOption.IGNORE_CASE)
            .matchEntire(lookupId.trim()) ?: return null
        val namespace = match.groupValues[1].lowercase()
        val id = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
        if (namespace == "anilist") return getAniZipMappings(id)
        val key = "$namespace:$id"
        cacheMutex.withLock { lookupMappingCache[key] }?.let { return it }
        return try {
            val body = withTimeoutOrNull(5000L) { httpGetText("$ANIZIP_URL?" + namespace + "_id=$id") } ?: return null
            val mapped = json.decodeFromString<AniZipResponse>(body)
            if (mapped.mappings?.anilist_id == null) return null
            cacheMutex.withLock { lookupMappingCache[key] = mapped }
            mapped
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            log.w(error) { "Anime ID mapping failed for $key" }
            null
        }
    }
}
