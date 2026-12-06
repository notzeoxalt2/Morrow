package com.nuvio.app.features.streams

import co.touchlab.kermit.Logger
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.fetchAddonResponseText
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.absoluteEpisodeNumber
import com.nuvio.app.features.details.isAnimeContent
import com.nuvio.app.features.anime.AnimeMetadataService
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.plugins.MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS
import com.nuvio.app.features.plugins.BackgroundPluginLookup
import com.nuvio.app.features.plugins.animeRequestType
import com.nuvio.app.features.plugins.episodeArgument
import com.nuvio.app.features.plugins.requiresVerifiedAbsoluteAnimeEpisode
import com.nuvio.app.features.plugins.requiresVerifiedAnimeEpisodeNumbering
import com.nuvio.app.features.plugins.needsAbsoluteAnimeEpisodeHint
import com.nuvio.app.features.plugins.normalizePluginType
import com.nuvio.app.features.plugins.pluginExecutionTimeoutMs
import com.nuvio.app.features.plugins.contentParentId
import com.nuvio.app.features.plugins.pluginContentId
import com.nuvio.app.features.plugins.animeProviderLookupId
import com.nuvio.app.features.plugins.animeEntryCoordinate
import com.nuvio.app.features.plugins.usesAniListEntryEpisodeNumbering
import com.nuvio.app.features.plugins.pluginLookupIdForScraper
import com.nuvio.app.features.plugins.resolvePluginAnimeTitle
import com.nuvio.app.features.plugins.resolvePluginAnimeTitleAliases
import com.nuvio.app.features.plugins.isAnimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * In-memory multi-episode stream cache.
 * Keeps streams for the current and adjacent episodes loaded in memory
 * so switching episodes or opening streams is instant (0ms).
 */
object StreamSessionCache {
    private val log = Logger.withTag("StreamSessionCache")
    private const val MAX_CACHE_AGE_MS = 45 * 60 * 1000L // 45 minutes

    data class CacheEntry(
        val groups: List<AddonStreamGroup>,
        val timestamp: Long,
        val isComplete: Boolean = false,
    )

    private val cache = mutableMapOf<String, CacheEntry>()

    private fun makeKey(
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        sourceScope: String,
    ): String = "${type.lowercase()}::$videoId::$season::$episode::$sourceScope"

    private fun makeMetaKey(parentMetaId: String, season: Int?, episode: Int?, sourceScope: String): String =
        "meta::$parentMetaId::$season::$episode::$sourceScope"

    fun get(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        parentMetaId: String? = null,
        sourceScope: String = "",
    ): List<AddonStreamGroup>? {
        val now = epochMs()
        val key = makeKey(type, videoId, season, episode, sourceScope)
        val entry = cache[key] ?: parentMetaId?.let { cache[makeMetaKey(it, season, episode, sourceScope)] }
        if (entry != null) {
            if (now - entry.timestamp < MAX_CACHE_AGE_MS && entry.groups.any { it.streams.isNotEmpty() }) {
                log.d { "Stream cache hit (${entry.groups.sumOf { it.streams.size }} streams, complete=${entry.isComplete})" }
                return entry.groups.map { it.copy(isLoading = false) }
            } else {
                cache.remove(key)
                parentMetaId?.let { cache.remove(makeMetaKey(it, season, episode, sourceScope)) }
            }
        }
        return null
    }

    fun isComplete(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        parentMetaId: String? = null,
        sourceScope: String = "",
    ): Boolean {
        val key = makeKey(type, videoId, season, episode, sourceScope)
        val entry = cache[key] ?: parentMetaId?.let { cache[makeMetaKey(it, season, episode, sourceScope)] } ?: return false
        val now = epochMs()
        return (now - entry.timestamp < MAX_CACHE_AGE_MS) && entry.isComplete && entry.groups.any { it.streams.isNotEmpty() }
    }

    fun has(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        parentMetaId: String? = null,
        sourceScope: String = "",
    ): Boolean {
        return get(type, videoId, season, episode, parentMetaId, sourceScope) != null
    }

    fun put(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        parentMetaId: String? = null,
        groups: List<AddonStreamGroup>,
        isComplete: Boolean = false,
        sourceScope: String = "",
    ) {
        val validGroups = groups.filter { it.streams.isNotEmpty() }
        if (validGroups.isEmpty()) return

        val key = makeKey(type, videoId, season, episode, sourceScope)
        val existing = cache[key] ?: parentMetaId?.let { cache[makeMetaKey(it, season, episode, sourceScope)] }

        val mergedGroups = if (existing != null) {
            val existingById = existing.groups.associateBy { it.addonId }.toMutableMap()
            validGroups.forEach { newGroup ->
                val prev = existingById[newGroup.addonId]
                if (prev != null) {
                    // A provider may expose several server/audio variants behind the same
                    // media URL. Keep those variants (name, headers, subtitles, resolve
                    // contract, etc. can differ) and collapse only truly identical results.
                    val combinedStreams = (prev.streams + newGroup.streams).distinct()
                    existingById[newGroup.addonId] = prev.copy(streams = combinedStreams, isLoading = false)
                } else {
                    existingById[newGroup.addonId] = newGroup.copy(isLoading = false)
                }
            }
            existingById.values.toList()
        } else {
            validGroups.map { it.copy(isLoading = false) }
        }

        val entry = CacheEntry(
            groups = mergedGroups,
            timestamp = epochMs(),
            isComplete = isComplete || existing?.isComplete == true,
        )
        cache[key] = entry
        if (!parentMetaId.isNullOrBlank()) {
            cache[makeMetaKey(parentMetaId, season, episode, sourceScope)] = entry
        }
        log.d { "Cached streams (${mergedGroups.sumOf { it.streams.size }} streams, complete=${entry.isComplete})" }
    }

    fun clear() {
        cache.clear()
    }
}

/**
 * Background prefetcher for adjacent episodes (e.g. Ep 2 and Ep 3 while watching Ep 1).
 */
object EpisodeStreamPrefetcher {
    private val log = Logger.withTag("EpisodePrefetcher")
    // Every lookup started here is a warm-up: it uses the background pool, never the user's slots.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + BackgroundPluginLookup)
    private var prefetchJob: Job? = null

    private fun currentSourceScope(): String = streamSourceCacheScope(
        profileId = ProfileRepository.activeProfileId,
        addons = AddonRepository.uiState.value.addons,
        scrapers = if (AppFeaturePolicy.pluginsEnabled) PluginRepository.uiState.value.scrapers else emptyList(),
    )

    data class EpisodeTarget(
        val season: Int,
        val episode: Int,
        val videoId: String,
    )

    private var playTargetJob: Job? = null
    private var playTargetKey: String? = null

    internal fun cancelPending() {
        prefetchJob?.cancel()
        prefetchJob = null
        // A real stream request replaces any details-page warm-up, so providers
        // are never queried twice for the same title at the same time.
        playTargetJob?.cancel()
        playTargetJob = null
        playTargetKey = null
    }

    /**
     * Fresh start: once watch history is loaded, warm the streams of the most recent unfinished
     * Continue Watching item. Runs once per launch and never blocks the UI.
     */
    private var warmedContinueWatching = false

    fun warmContinueWatching() {
        if (warmedContinueWatching) return
        warmedContinueWatching = true
        scope.launch {
            val entry = withTimeoutOrNull(15_000L) {
                com.nuvio.app.features.watchprogress.WatchProgressRepository.uiState
                    .first { state -> state.entries.isNotEmpty() }
                    .entries
                    .filter { !it.isCompleted && it.videoId.isNotBlank() }
                    .maxByOrNull { it.lastUpdatedEpochMs }
            } ?: return@launch
            // The title the user actually opened wins over the guess from watch history.
            if (playTargetJob?.isActive == true) return@launch
            prefetchPlayTarget(
                type = entry.contentType.ifBlank { entry.parentMetaType },
                videoId = entry.videoId,
                parentMetaId = entry.parentMetaId,
                season = entry.seasonNumber,
                episode = entry.episodeNumber,
                fallbackTitle = entry.title,
            )
        }
    }

    /**
     * Warm the stream cache for the movie/episode the details page's Play
     * button opens. Completes into [StreamSessionCache], which the Streams
     * screen reads as an instant hit.
     */
    fun prefetchPlayTarget(
        type: String,
        videoId: String,
        parentMetaId: String?,
        season: Int?,
        episode: Int?,
        fallbackTitle: String? = null,
    ) {
        val key = "$type::$videoId::$season::$episode"
        if (playTargetKey == key && playTargetJob?.isActive == true) return
        playTargetJob?.cancel()
        playTargetKey = key
        playTargetJob = scope.launch {
            if (AppFeaturePolicy.pluginsEnabled) PluginRepository.initialize()
            // Let the details page finish rendering first; cancelled if the user leaves.
            delay(400L)
            val sourceScope = currentSourceScope()
            if (StreamSessionCache.isComplete(type, videoId, season, episode, parentMetaId, sourceScope)) return@launch
            log.i { "Prefetching play target $type $videoId S${season}E$episode" }
            runCatching {
                prefetchSingleEpisode(
                    type = type,
                    videoId = videoId,
                    season = season,
                    episode = episode,
                    parentMetaId = parentMetaId,
                    sourceScope = sourceScope,
                    fallbackTitle = fallbackTitle,
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                log.w(e) { "Play-target prefetch failed for $videoId" }
            }
        }
    }

    fun prefetchNextEpisodes(
        currentType: String,
        currentVideoId: String,
        parentMetaId: String?,
        currentSeason: Int?,
        currentEpisode: Int?,
        metaVideos: List<MetaVideo> = emptyList(),
        fallbackTitle: String? = null,
    ) {
        if (currentSeason == null || currentEpisode == null) return

        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            if (AppFeaturePolicy.pluginsEnabled) PluginRepository.initialize()
            val sourceScope = currentSourceScope()
            // Delay so current episode's streams have 100% priority
            delay(5000L)

            val targets = resolveTargets(
                currentVideoId = currentVideoId,
                parentMetaId = parentMetaId,
                currentSeason = currentSeason,
                currentEpisode = currentEpisode,
                metaVideos = metaVideos,
            )

            for (target in targets) {
                if (currentSourceScope() != sourceScope) return@launch
                if (StreamSessionCache.isComplete(
                        currentType,
                        target.videoId,
                        target.season,
                        target.episode,
                        parentMetaId,
                        sourceScope,
                    )
                ) {
                    log.d { "Prefetch skip: already fully cached S${target.season}E${target.episode}" }
                    continue
                }

                log.i { "Prefetching streams for next episode: S${target.season}E${target.episode} (${target.videoId})" }
                runCatching {
                    prefetchSingleEpisode(
                        type = currentType,
                        videoId = target.videoId,
                        season = target.season,
                        episode = target.episode,
                        parentMetaId = parentMetaId,
                        sourceScope = sourceScope,
                        fallbackTitle = fallbackTitle,
                    )
                }.onFailure { e ->
                    log.w(e) { "Prefetch failed for S${target.season}E${target.episode}" }
                }

                delay(1500L)
            }
        }
    }

    private fun resolveTargets(
        currentVideoId: String,
        parentMetaId: String?,
        currentSeason: Int,
        currentEpisode: Int,
        metaVideos: List<MetaVideo>,
    ): List<EpisodeTarget> {
        val targets = mutableListOf<EpisodeTarget>()

        // Next three episodes, so "Next Ep." keeps being instant through a binge.
        for (offset in 1..3) {
            val targetEp = currentEpisode + offset

            // 1. Try to find in metaVideos
            val fromMeta = metaVideos.firstOrNull { it.season == currentSeason && it.episode == targetEp }
            if (fromMeta != null && fromMeta.id.isNotBlank()) {
                targets.add(EpisodeTarget(currentSeason, targetEp, fromMeta.id))
                continue
            }

            // 2. Synthesize from currentVideoId or parentMetaId
            val synthesizedId = when {
                currentVideoId.startsWith("tt") && currentVideoId.contains(":") -> {
                    val imdbBase = currentVideoId.substringBefore(":")
                    "$imdbBase:$currentSeason:$targetEp"
                }
                parentMetaId?.startsWith("tt") == true -> {
                    val imdbBase = parentMetaId.substringBefore(":")
                    "$imdbBase:$currentSeason:$targetEp"
                }
                currentVideoId.startsWith("kitsu:") -> {
                    val kitsuBase = currentVideoId.substringBeforeLast(":")
                    "$kitsuBase:$targetEp"
                }
                else -> null
            }

            if (synthesizedId != null) {
                targets.add(EpisodeTarget(currentSeason, targetEp, synthesizedId))
            }
        }

        return targets
    }

    private suspend fun prefetchSingleEpisode(
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        parentMetaId: String?,
        sourceScope: String,
        fallbackTitle: String?,
    ): Unit = supervisorScope {
        // Provider runs are children of this call: cancelling a warm-up (the user tapped Play,
        // or opened another title) stops them instead of leaving them to compete with the
        // real stream request.
        val resolvedParentId = parentMetaId?.takeIf { it.isNotBlank() }
            ?: contentParentId(videoId).takeIf { it.isNotBlank() }
            ?: videoId
        val meta = MetaDetailsRepository.getActiveMeta(resolvedParentId)
            ?: MetaDetailsRepository.getActiveMeta(videoId)
        val animeTitle = resolvePluginAnimeTitle(null, meta?.name, fallbackTitle, videoId)
        val cleanTitle = animeTitle ?: resolvedParentId
        val fallbackMediaLookupId = mediaProviderLookupId(videoId, resolvedParentId, meta?.imdbId)
        val metaYear = meta?.releaseInfo?.take(4)

        val collectedGroups = mutableListOf<AddonStreamGroup>()
        // Each provider's streams go into the session cache as soon as they arrive, so tapping
        // Play mid-warm-up shows them instantly and only the providers still searching run again.
        fun publish(group: AddonStreamGroup) {
            synchronized(collectedGroups) {
                collectedGroups.add(group)
                if (currentSourceScope() == sourceScope) {
                    StreamSessionCache.put(
                        type = type,
                        videoId = videoId,
                        season = season,
                        episode = episode,
                        parentMetaId = parentMetaId,
                        groups = listOf(group),
                        isComplete = false,
                        sourceScope = sourceScope,
                    )
                }
            }
        }

        val isAnime = isAnimeContent(type, videoId, resolvedParentId, meta)
        val existingAnimeProviderId = animeProviderLookupId(meta, fallbackMediaLookupId)
        val absoluteAnimeEpisode = if (isAnime) meta?.absoluteEpisodeNumber(season, episode) else null
        val episodeAnimeMalId = if (isAnime) meta?.videos?.firstOrNull { it.season == season && it.episode == episode }?.animeMalId else null
        val isAnimeSeries = isAnime && (season != null || episode != null || meta?.videos?.any { (it.season ?: 0) > 0 } == true)



        // 2. Stremio Addons
        val installedAddons = AddonRepository.uiState.value.addons.enabledAddons()
        val streamAddons = installedAddons.mapNotNull { addon ->
            val manifest = addon.manifest ?: return@mapNotNull null
            val effectiveType = if (isAnime) "anime" else type
            val requests = manifest.streamRequests(
                type = effectiveType,
                videoId = videoId,
                animeLookupId = existingAnimeProviderId?.takeIf { isAnime },
                mediaLookupId = fallbackMediaLookupId,
                mediaAlternateLookupIds = listOfNotNull(meta?.imdbId),
                season = season,
                episode = episode,
                absoluteAnimeEpisode = absoluteAnimeEpisode,
                animeEpisodeNumbering = manifest.animeEpisodeNumbering,
                animeIsSeries = isAnimeSeries,
            )
            if (requests.isEmpty()) return@mapNotNull null
            InstalledStreamAddonTarget(
                addonName = addon.displayTitle.ifBlank { manifest.name },
                addonId = addon.streamAddonInstanceId(manifest.id),
                manifest = manifest,
                requests = requests,
            )
        }

        val addonJobs = streamAddons.map { addon ->
            launch {
                runCatching {
                    withTimeoutOrNull(10_000L) {
                        val parsed = addon.fetchStreams(forceRefresh = false).getOrThrow()
                            .filter { stream ->
                                if (isAnime) stream.matchesRequestedAnimeEpisode(
                                    season = season,
                                    episode = episode,
                                    absoluteEpisode = absoluteAnimeEpisode,
                                    numbering = addon.manifest.animeEpisodeNumbering,
                                ) else stream.matchesRequestedEpisode(season, episode)
                            }
                        if (parsed.isNotEmpty()) {
                            publish(
                                    AddonStreamGroup(
                                        addonName = addon.addonName,
                                        addonId = addon.addonId,
                                        sourceCategories = addon.manifest.streamSourceCategories(),
                                        streams = parsed,
                                        isLoading = false,
                                    )
                            )
                        }
                    }
                }
            }
        }

        // 3. Community Plugins
        val pluginJobs = if (AppFeaturePolicy.pluginsEnabled) {
            val effectiveType = if (isAnime) "anime" else type
            val pluginScrapers = if (isAnime) PluginRepository.getEnabledScrapersForAnime(isAnimeSeries)
            else PluginRepository.getEnabledScrapersForType(effectiveType)
                .withCartoonSites(isCartoon = meta?.genres.isAnimationGenre())
            val animeProviderAniListId = if (
                isAnime && existingAnimeProviderId?.startsWith("anilist:", ignoreCase = true) != true &&
                pluginScrapers.any { it.isAnimeProvider() }
            ) {
                CoroutineScope(currentCoroutineContext()).async {
                    withTimeoutOrNull(1_800L) {
                        resolveOptionalStreamMetadata("prefetch AniList id for $cleanTitle") {
                            AnimeMetadataService.resolveAniListId(meta, cleanTitle, fallbackMediaLookupId)
                        }
                    }
                }
            } else null
            // Share one AniZip wait among flat-numbered adapters. Season-local adapters
            // can prefetch while that mapping is still pending.
            val absoluteAnimeEpisodeDeferred = if (
                isAnime && absoluteAnimeEpisode == null && pluginScrapers.any {
                    it.requiresVerifiedAbsoluteAnimeEpisode(season, null, isAnime) ||
                        it.needsAbsoluteAnimeEpisodeHint(season, isAnime)
                }
            ) {
                CoroutineScope(currentCoroutineContext()).async {
                    resolveOptionalStreamMetadata(
                        label = "prefetch absolute episode S${season}E$episode",
                        timeoutMillis = ANIME_MAPPING_LOOKUP_TIMEOUT_MS,
                    ) {
                        MetaDetailsRepository.awaitAnimeAbsoluteEpisodeNumber(
                            id = resolvedParentId,
                            season = season,
                            episode = episode,
                        )
                    }
                }
            } else {
                null
            }
            val initialAnimeEntry = meta.animeEntryCoordinate(season, episode)
            val animeEntryDeferred = if (isAnime && (season ?: 0) > 1 && initialAnimeEntry == null &&
                pluginScrapers.any { it.usesAniListEntryEpisodeNumbering() }) {
                CoroutineScope(currentCoroutineContext()).async {
                    resolveOptionalStreamMetadata(
                        label = "prefetch AniList entry S${season}E$episode",
                        timeoutMillis = ANIME_MAPPING_LOOKUP_TIMEOUT_MS,
                    ) {
                        MetaDetailsRepository.awaitAnimeEntryCoordinate(resolvedParentId, season, episode, timeoutMs = ANIME_MAPPING_LOOKUP_TIMEOUT_MS)
                    }
                }
            } else null
            val pluginUiState = PluginRepository.uiState.value
            val providerGroups = pluginScrapers.toPluginProviderGroups(
                repositories = pluginUiState.repositories,
                groupByRepository = false,
            ).prioritizeStreamLookups(animeFirst = isAnime)
                .cartoonProvidersFirst(isCartoon = !isAnime && meta?.genres.isAnimationGenre())
                .hindiBatches()
            // Background while something is playing: a few providers at a time (best first),
            // so it never competes with the episode on screen.
            val semaphore = Semaphore(BACKGROUND_PREFETCH_CONCURRENCY)
            providerGroups.flatMap { pGroup ->
                pGroup.scrapers.map { scraper ->
                    launch {
                        runCatching {
                            val needsEntry = isAnime && (season ?: 0) > 1 && scraper.usesAniListEntryEpisodeNumbering()
                            val providerAnimeEntry = if (needsEntry) initialAnimeEntry ?: animeEntryDeferred?.await() else null
                            val needsAbsoluteEpisodeHint = !needsEntry && scraper.needsAbsoluteAnimeEpisodeHint(season, isAnime)
                            val requiresAbsoluteEpisode = !needsEntry &&
                                scraper.requiresVerifiedAbsoluteAnimeEpisode(season, absoluteAnimeEpisode, isAnime)
                            val providerAbsoluteEpisode = if (requiresAbsoluteEpisode) {
                                absoluteAnimeEpisodeDeferred?.await() ?: absoluteAnimeEpisode
                            } else {
                                absoluteAnimeEpisode
                            }
                            if (!scraper.requiresVerifiedAnimeEpisodeNumbering(season, isAnime) &&
                                (!needsEntry || providerAnimeEntry != null) &&
                                (needsEntry || !scraper.requiresVerifiedAbsoluteAnimeEpisode(season, providerAbsoluteEpisode, isAnime))) {
                                val targetContentId = pluginContentId(
                                    videoId = videoId,
                                    season = season,
                                    episode = episode,
                                    preferredLookupId = pluginLookupIdForScraper(
                                        meta = meta,
                                        fallbackLookupId = fallbackMediaLookupId,
                                        isAnime = isAnime,
                                        isAnimeProvider = scraper.isAnimeProvider(),
                                        resolvedAniListId = if (isAnime && scraper.isAnimeProvider()) {
                                            providerAnimeEntry?.id ?: animeProviderAniListId?.await()
                                        } else null,
                                    ),
                                )
                                val lookup = lookupWithOptionalEpisodeHint(
                                    initialEpisodeHint = providerAbsoluteEpisode,
                                    hintIsOptional = needsAbsoluteEpisodeHint && providerAbsoluteEpisode == null,
                                    resolveEpisodeHint = { absoluteAnimeEpisodeDeferred?.await() },
                                    lookup = { episodeHint ->
                                        semaphore.withPermit {
                                            withTimeoutOrNull(pluginExecutionTimeoutMs(scraper.id) + 1_000L) {
                                                PluginRepository.executeScraper(
                                                    scraper = scraper,
                                                    tmdbId = targetContentId,
                                                    mediaType = if (isAnime) scraper.animeRequestType(isAnimeSeries) ?: "anime"
                                                        else normalizePluginType(type),
                                                    season = season,
                                                    episode = providerAnimeEntry?.episode ?: scraper.episodeArgument(episode, episodeHint, isAnime, season),
                                                    animeEpisodeNumber = episodeHint.takeIf { isAnime },
                                                    animeTitle = if (isAnime) {
                                                        resolvePluginAnimeTitle(providerAnimeEntry?.title, meta?.name, fallbackTitle, videoId)
                                                    } else null,
                                                    animeSeasonEpisodeNumber = episode.takeIf { isAnime },
                                                    animeMalId = meta?.malId.takeIf { isAnime },
                                                    animeEpisodeMalId = episodeAnimeMalId,
                                                    animeEntryEpisodeNumber = providerAnimeEntry?.episode,
                                                    animeTitleAliases = if (isAnime) resolvePluginAnimeTitleAliases(
                                                        preferredTitle = resolvePluginAnimeTitle(providerAnimeEntry?.title, meta?.name, fallbackTitle, videoId),
                                                        aliases = meta?.animeTitleAliases.orEmpty(),
                                                        fallbackTitle = fallbackTitle,
                                                    ) else emptyList(),
                                                    knownMediaLookupId = fallbackMediaLookupId.takeIf { isAnime },
                                                ).map { results ->
                                                    filterPluginEpisodeResults(
                                                        results = results,
                                                        scraper = scraper,
                                                        isAnime = isAnime,
                                                        season = season,
                                                        episode = episode,
                                                        absoluteEpisode = episodeHint,
                                                        entryEpisode = providerAnimeEntry?.episode,
                                                    )
                                                }
                                            } ?: Result.failure(IllegalStateException("Scraper timed out"))
                                        }
                                    },
                                    hasExactMatch = { result -> result.getOrNull()?.matched?.isNotEmpty() == true },
                                )
                                lookup.value.getOrNull()?.let { episodeFilter ->
                                    if (episodeFilter.matched.isNotEmpty()) {
                                        val items = episodeFilter.matched.map {
                                            it.toStreamItem(
                                                scraper = scraper,
                                                addonName = pGroup.addonName,
                                                addonId = pGroup.addonId,
                                            )
                                        }
                                        publish(
                                                AddonStreamGroup(
                                                    addonName = pGroup.addonName,
                                                    addonId = pGroup.addonId,
                                                    sourceCategories = pGroup.sourceCategories(),
                                                    streams = items,
                                                    isLoading = false,
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else emptyList()

        addonJobs.forEach { it.join() }
        pluginJobs.forEach { it.join() }

        if (collectedGroups.isNotEmpty() && currentSourceScope() == sourceScope) {
            StreamSessionCache.put(
                type = type,
                videoId = videoId,
                season = season,
                episode = episode,
                parentMetaId = parentMetaId,
                groups = collectedGroups,
                isComplete = true,
                sourceScope = sourceScope,
            )
            log.i { "Successfully prefetched and cached ${collectedGroups.sumOf { it.streams.size }} streams for S${season}E${episode}" }
        }
    }
}

/** Providers run at once while preloading upcoming episodes during playback. */
private const val BACKGROUND_PREFETCH_CONCURRENCY = 3
