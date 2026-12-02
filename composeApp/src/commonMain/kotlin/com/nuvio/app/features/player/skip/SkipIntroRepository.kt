package com.nuvio.app.features.player.skip

import com.nuvio.app.features.player.PlayerSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

object SkipIntroRepository {

    private val cache = SkipLookupCache()

    private const val INTRODB_PROVIDER_ENABLED = true

    suspend fun getMovieSkipIntervals(
        imdbId: String,
        requireSkipIntroEnabled: Boolean = true,
    ): List<SkipInterval> {
        val settings = PlayerSettingsRepository.uiState.value
        if (requireSkipIntroEnabled && !settings.skipIntroEnabled) return emptyList()

        val cacheKey = "movie:$imdbId"
        cache.intervals(cacheKey)?.let { return it }
        return fetchFromIntroDb(imdbId, season = null, episode = null, isMovie = true)
            .also { cache.rememberIntervals(cacheKey, it) }
    }

    suspend fun getSkipIntervals(
        imdbId: String?,
        season: Int,
        episode: Int,
        requireSkipIntroEnabled: Boolean = true,
    ): List<SkipInterval> = coroutineScope {
        if (imdbId == null) return@coroutineScope emptyList()
        val settings = PlayerSettingsRepository.uiState.value
        if (requireSkipIntroEnabled && !settings.skipIntroEnabled) return@coroutineScope emptyList()

        val cacheKey = "$imdbId:$season:$episode"
        cache.intervals(cacheKey)?.let { return@coroutineScope it }

        val introDbDeferred = async {
            if (INTRODB_PROVIDER_ENABLED) fetchFromIntroDb(imdbId, season, episode) else emptyList()
        }
        // Resolve IMDB -> season-specific MAL/AniList via Simkl full_anime_seasons
        val simklIdsDeferred = async { SimklIdResolver.resolveIdsForImdbEpisode(imdbId, season, episode) }
        val simklIds = simklIdsDeferred.await()
        val malId = simklIds?.mal
        val anilistId = simklIds?.anilist

        // Remap the TVDB episode number to the anime-entry-local episode number.
        val animeEpisode = if (simklIds != null) {
            val mapping = SimklIdResolver.getEpisodeMapping(simklIds.simklId, simklIds.type)
            resolveSimklAnimeEpisode(mapping, season, episode)
        } else null

        val aniSkipDeferred = async {
            if (malId != null && animeEpisode != null) fetchFromAniSkip(malId, animeEpisode) else emptyList()
        }
        val animeSkipDeferred = async {
            if (anilistId != null && animeEpisode != null) fetchFromAnimeSkip(anilistId, animeEpisode, season = season) else emptyList()
        }

        return@coroutineScope mergeByPriority(
            introDbDeferred.await(),
            animeSkipDeferred.await(),
            aniSkipDeferred.await(),
        ).also { cache.rememberIntervals(cacheKey, it) }
    }

    suspend fun getSkipIntervalsForMal(
        malId: String,
        episode: Int,
        requireSkipIntroEnabled: Boolean = true,
        imdbId: String? = null,
        imdbSeason: Int? = null,
        imdbEpisode: Int? = null,
    ): List<SkipInterval> = coroutineScope {
        val settings = PlayerSettingsRepository.uiState.value
        if (requireSkipIntroEnabled && !settings.skipIntroEnabled) return@coroutineScope emptyList()

        val cacheKey = malSkipCacheKey(malId, episode, imdbId, imdbSeason, imdbEpisode)
        cache.intervals(cacheKey)?.let { return@coroutineScope it }

        val aniSkipDeferred = async { fetchFromAniSkip(malId, episode) }

        val simklIdsDeferred = async { SimklIdResolver.resolveIds("mal", malId) }
        val simklIds = simklIdsDeferred.await()
        val resolvedImdbId = imdbId ?: simklIds?.imdb

        val tvdbDeferred = async {
            if (resolvedImdbId != null && imdbSeason == null && simklIds != null) {
                SimklIdResolver.resolveEpisodeTvdb("mal", malId, episode)
            } else null
        }

        var introDb = emptyList<SkipInterval>()
        var animeSkip = emptyList<SkipInterval>()
        if (resolvedImdbId != null) {
            val tvdb = tvdbDeferred.await()
            val introDbSeason = imdbSeason ?: tvdb?.first ?: return@coroutineScope run {
                mergeByPriority(introDb, animeSkip, aniSkipDeferred.await()).also { cache.rememberIntervals(cacheKey, it) }
            }
            val introDbEpisode = imdbEpisode ?: tvdb?.second ?: episode
            val introDbDeferred = async {
                if (INTRODB_PROVIDER_ENABLED) fetchFromIntroDb(resolvedImdbId, introDbSeason, introDbEpisode) else emptyList()
            }
            val anilistId = simklIds?.anilist
            val animeSkipSeason = imdbSeason ?: tvdb?.first ?: simklIds?.tvdbSeason
            val animeSkipDeferred = async {
                if (anilistId != null) fetchFromAnimeSkip(anilistId, episode, season = animeSkipSeason) else emptyList()
            }
            introDb = introDbDeferred.await()
            animeSkip = animeSkipDeferred.await()
        } else {
            val anilistId = simklIds?.anilist
            if (anilistId != null) animeSkip = fetchFromAnimeSkip(
                anilistId,
                episode,
                season = imdbSeason ?: simklIds?.tvdbSeason,
            )
        }

        return@coroutineScope mergeByPriority(introDb, animeSkip, aniSkipDeferred.await()).also { cache.rememberIntervals(cacheKey, it) }
    }

    suspend fun getSkipIntervalsForKitsu(
        kitsuId: String,
        episode: Int,
        requireSkipIntroEnabled: Boolean = true,
        imdbId: String? = null,
        imdbSeason: Int? = null,
        imdbEpisode: Int? = null,
    ): List<SkipInterval> = coroutineScope {
        val settings = PlayerSettingsRepository.uiState.value
        if (requireSkipIntroEnabled && !settings.skipIntroEnabled) return@coroutineScope emptyList()

        val cacheKey = kitsuSkipCacheKey(kitsuId, episode, imdbId, imdbSeason, imdbEpisode)
        cache.intervals(cacheKey)?.let { return@coroutineScope it }

        val simklIdsDeferred = async { SimklIdResolver.resolveIds("kitsu", kitsuId) }
        val simklIds = simklIdsDeferred.await()
        val malIdStr = simklIds?.mal
        val resolvedImdbId = imdbId ?: simklIds?.imdb

        val aniSkipDeferred = async {
            if (malIdStr != null) fetchFromAniSkip(malIdStr, episode) else emptyList()
        }

        val tvdbDeferred = async {
            if (resolvedImdbId != null && imdbSeason == null && simklIds != null) {
                SimklIdResolver.resolveEpisodeTvdb("kitsu", kitsuId, episode)
            } else null
        }

        var introDb = emptyList<SkipInterval>()
        var animeSkip = emptyList<SkipInterval>()
        if (resolvedImdbId != null) {
            val tvdb = tvdbDeferred.await()
            val introDbSeason = imdbSeason ?: tvdb?.first ?: return@coroutineScope run {
                mergeByPriority(introDb, animeSkip, aniSkipDeferred.await()).also { cache.rememberIntervals(cacheKey, it) }
            }
            val introDbEpisode = imdbEpisode ?: tvdb?.second ?: episode
            val introDbDeferred = async {
                if (INTRODB_PROVIDER_ENABLED) fetchFromIntroDb(resolvedImdbId, introDbSeason, introDbEpisode) else emptyList()
            }
            val anilistId = simklIds?.anilist
            val animeSkipSeason = imdbSeason ?: tvdb?.first ?: simklIds?.tvdbSeason
            val animeSkipDeferred = async {
                if (anilistId != null) fetchFromAnimeSkip(anilistId, episode, season = animeSkipSeason) else emptyList()
            }
            introDb = introDbDeferred.await()
            animeSkip = animeSkipDeferred.await()
        } else {
            val anilistId = simklIds?.anilist
            if (anilistId != null) animeSkip = fetchFromAnimeSkip(
                anilistId,
                episode,
                season = imdbSeason ?: simklIds?.tvdbSeason,
            )
        }

        return@coroutineScope mergeByPriority(introDb, animeSkip, aniSkipDeferred.await()).also { cache.rememberIntervals(cacheKey, it) }
    }

    suspend fun getSkipIntervalsForAniList(
        anilistId: String,
        episode: Int,
        requireSkipIntroEnabled: Boolean = true,
        imdbId: String? = null,
        imdbSeason: Int? = null,
        imdbEpisode: Int? = null,
    ): List<SkipInterval> = coroutineScope {
        val settings = PlayerSettingsRepository.uiState.value
        if (requireSkipIntroEnabled && !settings.skipIntroEnabled) return@coroutineScope emptyList()

        val cacheKey = "anilist:$anilistId:$episode:${imdbId.orEmpty()}:${imdbSeason ?: -1}:${imdbEpisode ?: -1}"
        cache.intervals(cacheKey)?.let { return@coroutineScope it }

        val numericId = anilistId.toIntOrNull()
        val aniZipDeferred = async {
            if (numericId != null) com.nuvio.app.features.anime.AnimeMetadataService.getAniZipMappings(numericId) else null
        }
        val simklIdsDeferred = async { SimklIdResolver.resolveIds("anilist", anilistId) }

        val aniZip = aniZipDeferred.await()
        val simklIds = simklIdsDeferred.await()
        val malId = aniZip?.mappings?.mal_id?.takeIf { it > 0 }?.toString() ?: simklIds?.mal
        val resolvedImdbId = imdbId ?: aniZip?.mappings?.imdb_id ?: simklIds?.imdb

        val aniSkipDeferred = async {
            if (malId != null) fetchFromAniSkip(malId, episode) else emptyList()
        }
        val animeSkipDeferred = async {
            fetchFromAnimeSkip(anilistId, episode, season = imdbSeason ?: simklIds?.tvdbSeason)
        }
        val introDbDeferred = async {
            if (INTRODB_PROVIDER_ENABLED && resolvedImdbId != null && imdbSeason != null) {
                fetchFromIntroDb(resolvedImdbId, imdbSeason, imdbEpisode ?: episode)
            } else emptyList()
        }

        return@coroutineScope mergeByPriority(
            introDbDeferred.await(),
            animeSkipDeferred.await(),
            aniSkipDeferred.await(),
        ).also { cache.rememberIntervals(cacheKey, it) }
    }

    internal fun mergeByPriority(vararg providerResults: List<SkipInterval>): List<SkipInterval> {
        val chosen = LinkedHashMap<String, SkipInterval>()
        for (result in providerResults) {
            for (interval in result) {
                if (!interval.hasUsableBounds()) continue
                val category = segmentCategory(interval.type) ?: continue
                if (category !in chosen) chosen[category] = interval
            }
        }
        return chosen.values.toList()
    }

    private fun segmentCategory(type: String): String? = when (type.lowercase()) {
        "intro", "op", "mixed-op" -> "opening"
        "outro", "ed", "mixed-ed", "credits", "ending" -> "ending"
        "post-credits", "post credits", "postcredits" -> "post-credits"
        "recap" -> "recap"
        "preview" -> "preview"
        else -> null
    }

    private suspend fun fetchFromIntroDb(
        imdbId: String,
        season: Int?,
        episode: Int?,
        isMovie: Boolean = false,
    ): List<SkipInterval> {
        return try {
            val data = SkipIntroApi.getIntroDbSegments(imdbId, season, episode, isMovie)
            if (data == null) return emptyList()
            data.toSkipIntervals()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun IntroDbSegmentsResponse.toSkipIntervals(): List<SkipInterval> = buildList {
        intro?.toSkipIntervalOrNull("intro")?.let(::add)
        recap?.toSkipIntervalOrNull("recap")?.let(::add)
        outro?.toSkipIntervalOrNull("outro")?.let(::add)
        postCredits?.toSkipIntervalOrNull("post-credits")?.let(::add)
    }

    private fun IntroDbSegment.toSkipIntervalOrNull(type: String): SkipInterval? {
        val start = startSec ?: startMs?.let { it / 1000.0 }
        val end = endSec ?: endMs?.let { it / 1000.0 }
        if (start == null || end == null || end <= start) return null
        return SkipInterval(startTime = start, endTime = end, type = type, provider = "introdb")
    }

    private suspend fun fetchFromAniSkip(malId: String, episode: Int): List<SkipInterval> {
        return try {
            val response = SkipIntroApi.getAniSkipTimes(malId, episode)
            if (response == null) return emptyList()
            if (!response.found) return emptyList()
            response.results?.map { result ->
                SkipInterval(
                    startTime = result.interval.startTime,
                    endTime = result.interval.endTime,
                    type = result.skipType,
                    provider = "aniskip",
                )
            } ?: emptyList()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchFromAnimeSkip(anilistId: String, episode: Int, season: Int?): List<SkipInterval> {
        val settings = PlayerSettingsRepository.uiState.value
        val clientId = settings.animeSkipClientId.trim()
        if (clientId.isBlank()) return emptyList()
        if (!settings.animeSkipEnabled) return emptyList()

        return try {
            val showIds = resolveAnimeSkipShowIds(anilistId, clientId)
            if (showIds.isEmpty()) return emptyList()

            for (showId in showIds) {
                val query = "{ findEpisodesByShowId(showId: \"$showId\") { season number timestamps { at type { name } } } }"
                val response = SkipIntroApi.queryAnimeSkip(clientId, query) ?: continue
                val episodes = response.data?.findEpisodesByShowId ?: continue

                val targetEpisode = selectAnimeSkipEpisode(episodes, episode, season) ?: continue

                val result = animeSkipIntervals(targetEpisode.timestamps ?: continue)
                if (result.isNotEmpty()) return result
            }
            emptyList()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun resolveAnimeSkipShowIds(anilistId: String, clientId: String): List<String> {
        cache.animeSkipShowId(anilistId)?.let { return listOf(it) }
        val query = "{ findShowsByExternalId(service: ANILIST, serviceId: \"$anilistId\") { id } }"
        val showIds = try {
            SkipIntroApi.queryAnimeSkip(clientId, query)
                ?.data?.findShowsByExternalId?.map { it.id } ?: emptyList()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }

        if (showIds.size == 1) {
            val showId = showIds.single()
            cache.rememberAnimeSkipShowId(anilistId, showId)
            return listOf(showId)
        }

        // The API can return multiple records for an external ID. Without a title or
        // season identity, taking the first one can attach another season's timestamps.
        return emptyList()
    }

    suspend fun submitIntro(
        imdbId: String,
        season: Int,
        episode: Int,
        startSec: Double,
        endSec: Double,
        segmentType: String,
    ): Boolean {
        val settings = PlayerSettingsRepository.uiState.value
        val apiKey = settings.introDbApiKey.trim()
        if (!settings.introSubmitEnabled || apiKey.isBlank()) return false

        val request = SubmitIntroRequest(
            imdbId = imdbId,
            season = season,
            episode = episode,
            startSec = startSec,
            endSec = endSec,
            startMs = (startSec * 1000).toLong(),
            endMs = (endSec * 1000).toLong(),
            segmentType = segmentType,
        )

        return SkipIntroApi.submitIntro(apiKey, request)
    }

    suspend fun verifyIntroDbApiKey(apiKey: String): Boolean {
        return SkipIntroApi.verifyIntroDbApiKey(apiKey)
    }

    suspend fun clearCache() {
        cache.clear()
        SimklIdResolver.clearCache()
    }
}
