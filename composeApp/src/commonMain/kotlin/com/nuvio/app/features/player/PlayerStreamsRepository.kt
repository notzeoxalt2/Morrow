package com.nuvio.app.features.player

import co.touchlab.kermit.Logger
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.fetchAddonResponseText
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DebridStreamPresentation
import com.nuvio.app.features.debrid.DirectDebridStreamPreparer
import com.nuvio.app.features.debrid.LocalDebridAvailabilityService
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.absoluteEpisodeNumber
import com.nuvio.app.features.details.isAnimeContent
import com.nuvio.app.features.anime.AnimeMetadataService
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.plugins.PluginsUiState
import com.nuvio.app.features.plugins.MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS
import com.nuvio.app.features.plugins.animeRequestType
import com.nuvio.app.features.plugins.normalizePluginType
import com.nuvio.app.features.plugins.episodeArgument
import com.nuvio.app.features.plugins.requiresVerifiedAbsoluteAnimeEpisode
import com.nuvio.app.features.plugins.requiresVerifiedAnimeEpisodeNumbering
import com.nuvio.app.features.plugins.needsAbsoluteAnimeEpisodeHint
import com.nuvio.app.features.plugins.PLUGIN_VERIFIED_ANIME_MAPPING_REQUIRED
import com.nuvio.app.features.plugins.PLUGIN_ANIME_EPISODE_FORMAT_UNVERIFIED
import com.nuvio.app.features.plugins.pluginExecutionTimeoutMs
import com.nuvio.app.features.plugins.contentParentId
import com.nuvio.app.features.plugins.pluginContentId
import com.nuvio.app.features.plugins.animeProviderLookupId
import com.nuvio.app.features.plugins.animeEntryCoordinate
import com.nuvio.app.features.plugins.usesAniListEntryEpisodeNumbering
import com.nuvio.app.features.plugins.pluginLookupIdForScraper
import com.nuvio.app.features.plugins.isAnimeProvider
import com.nuvio.app.features.plugins.resolvePluginAnimeTitle
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.InstalledStreamAddonTarget
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamBadgePresentation
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLoadCompletion
import com.nuvio.app.features.streams.StreamParser
import com.nuvio.app.features.streams.StreamSessionCache
import com.nuvio.app.features.streams.streamSourceCacheScope
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.fetchStreams
import com.nuvio.app.features.streams.runCatchingUnlessCancelled
import com.nuvio.app.features.streams.streamSourceCategories
import com.nuvio.app.features.streams.sortedForGroupedDisplay
import com.nuvio.app.features.streams.streamRequests
import com.nuvio.app.features.streams.lookupWithOptionalEpisodeHint
import com.nuvio.app.features.streams.mediaProviderLookupId
import com.nuvio.app.features.streams.streamAddonInstanceId
import com.nuvio.app.features.streams.toEmptyStateReason
import com.nuvio.app.features.streams.toPluginProviderGroups
import com.nuvio.app.features.streams.toLoadingStreamGroup
import com.nuvio.app.features.streams.matchesRequestedEpisode
import com.nuvio.app.features.streams.matchesRequestedAnimeEpisode
import com.nuvio.app.features.streams.filterPluginEpisodeResults
import com.nuvio.app.features.streams.failureMessage
import com.nuvio.app.features.streams.upsertStreamGroupByProviderId
import com.nuvio.app.features.streams.toStreamItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

/**
 * Dedicated stream fetcher for use inside the player (sources & episodes panels).
 * Uses its own state so it doesn't interfere with the main [StreamsRepository].
 */
object PlayerStreamsRepository {
    private val log = Logger.withTag("PlayerStreamsRepo")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // source panel
    private val _sourceState = MutableStateFlow(StreamsUiState())
    val sourceState: StateFlow<StreamsUiState> = _sourceState.asStateFlow()
    private var sourceJob: Job? = null
    private var sourceRequestKey: String? = null

    // episode streams panel
    private val _episodeStreamsState = MutableStateFlow(StreamsUiState())
    val episodeStreamsState: StateFlow<StreamsUiState> = _episodeStreamsState.asStateFlow()
    private var episodeStreamsJob: Job? = null
    private var episodeStreamsRequestKey: String? = null

    fun loadSources(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        title: String? = null,
        forceRefresh: Boolean = false,
    ) {
        fetchStreams(
            panelName = "sources",
            type = type,
            videoId = videoId,
            season = season,
            episode = episode,
            fallbackTitle = title,
            forceRefresh = forceRefresh,
            stateFlow = _sourceState,
            requestKeyHolder = { sourceRequestKey },
            setRequestKey = { sourceRequestKey = it },
            jobHolder = { sourceJob },
            setJob = { sourceJob = it },
        )
    }

    fun loadEpisodeStreams(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        title: String? = null,
        forceRefresh: Boolean = false,
        preferredProviderId: String? = null,
    ) {
        fetchStreams(
            panelName = "episodeStreams",
            preferredProviderId = preferredProviderId,
            type = type,
            videoId = videoId,
            season = season,
            episode = episode,
            fallbackTitle = title,
            forceRefresh = forceRefresh,
            stateFlow = _episodeStreamsState,
            requestKeyHolder = { episodeStreamsRequestKey },
            setRequestKey = { episodeStreamsRequestKey = it },
            jobHolder = { episodeStreamsJob },
            setJob = { episodeStreamsJob = it },
        )
    }

    fun stopSourcesLoading() {
        PluginRepository.setLocalPluginSearchPaused(true)
        cancelSourceJob()
    }

    fun pauseSearchForPlayback() {
        PluginRepository.setLocalPluginSearchPaused(true)
        cancelSourceJob()
        cancelEpisodeStreamsJob()
    }

    private fun cancelSourceJob() {
        val job = sourceJob ?: return
        job.cancel()
        sourceJob = null
        sourceRequestKey = null
        _sourceState.update { current ->
            current.copy(
                isAnyLoading = false,
                groups = current.groups.map { group ->
                    if (group.isLoading) group.copy(isLoading = false) else group
                },
            )
        }
    }

    private fun cancelEpisodeStreamsJob() {
        val job = episodeStreamsJob ?: return
        job.cancel()
        episodeStreamsJob = null
        episodeStreamsRequestKey = null
        _episodeStreamsState.update { current ->
            current.copy(
                isAnyLoading = false,
                groups = current.groups.map { group ->
                    if (group.isLoading) group.copy(isLoading = false) else group
                },
            )
        }
    }

    fun selectSourceFilter(addonId: String?) {
        _sourceState.update { it.copy(selectedFilter = addonId) }
    }

    fun selectEpisodeStreamsFilter(addonId: String?) {
        _episodeStreamsState.update { it.copy(selectedFilter = addonId) }
    }

    fun clearEpisodeStreams() {
        PluginRepository.setLocalPluginSearchPaused(true)
        episodeStreamsJob?.cancel()
        episodeStreamsRequestKey = null
        _episodeStreamsState.value = StreamsUiState()
    }

    fun clearAll() {
        PluginRepository.setLocalPluginSearchPaused(true)
        sourceJob?.cancel()
        sourceRequestKey = null
        _sourceState.value = StreamsUiState()
        clearEpisodeStreams()
    }

    private fun fetchStreams(
        panelName: String,
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        fallbackTitle: String?,
        forceRefresh: Boolean,
        stateFlow: MutableStateFlow<StreamsUiState>,
        requestKeyHolder: () -> String?,
        setRequestKey: (String?) -> Unit,
        jobHolder: () -> Job?,
        setJob: (Job) -> Unit,
        preferredProviderId: String? = null,
    ) {
        val pluginUiState = if (AppFeaturePolicy.pluginsEnabled) {
            PluginRepository.initialize()
            PluginRepository.uiState.value
        } else {
            PluginsUiState(pluginsEnabled = false)
        }
        val addonUiState = AddonRepository.uiState.value
        val streamCacheScope = streamSourceCacheScope(
            profileId = ProfileRepository.activeProfileId,
            addons = addonUiState.addons,
            scrapers = pluginUiState.scrapers,
        )
        val requestKey = "$type::$videoId::$season::$episode::title=${fallbackTitle.orEmpty()}::pluginsGrouped=${pluginUiState.groupStreamsByRepository}"
        PluginRepository.setLocalPluginSearchPaused(false)
        val current = stateFlow.value
        if (
            !forceRefresh &&
            requestKeyHolder() == requestKey &&
            (current.groups.isNotEmpty() || current.emptyStateReason != null || current.isAnyLoading)
        ) {
            log.d { "skip $panelName request=$requestKey reason=already-active ${current.streamDiagnostics()}" }
            return
        }

        log.d { "start $panelName request=$requestKey force=$forceRefresh previous=${current.streamDiagnostics()}" }
        setRequestKey(requestKey)
        jobHolder()?.cancel()
        stateFlow.value = StreamsUiState()

        val streamBadgeRules = StreamBadgeSettingsRepository.snapshot()
        val embeddedStreams = MetaDetailsRepository.findEmbeddedStreams(videoId)
        if (embeddedStreams.isNotEmpty()) {
            log.d { "using embedded $panelName request=$requestKey streams=${embeddedStreams.size}" }
            val group = AddonStreamGroup(
                addonName = embeddedStreams.first().addonName,
                addonId = "embedded",
                streams = embeddedStreams,
                isLoading = false,
            )
            val presentedGroup = StreamBadgePresentation.apply(
                groups = listOf(group),
                rules = streamBadgeRules,
            ).firstOrNull() ?: group
            stateFlow.value = StreamsUiState(
                groups = listOf(presentedGroup),
                activeAddonIds = setOf("embedded"),
                isAnyLoading = false,
            )
            log.d { "finish $panelName request=$requestKey reason=embedded ${stateFlow.value.streamDiagnostics()}" }
            return
        }

        val debridSettings = DebridSettingsRepository.snapshot()
        val isCacheComplete = if (!forceRefresh) {
            StreamSessionCache.isComplete(
                type = type,
                videoId = videoId,
                season = season,
                episode = episode,
                sourceScope = streamCacheScope,
            )
        } else false

        val cachedSessionStreams = if (!forceRefresh) {
            StreamSessionCache.get(
                type = type,
                videoId = videoId,
                season = season,
                episode = episode,
                sourceScope = streamCacheScope,
            )
        } else null

        // Re-query providers that failed/returned nothing last time instead of showing "0" forever.
        val cacheHasFailedProviders = cachedSessionStreams.orEmpty()
            .any { it.streams.isEmpty() || it.error != null }
        if (isCacheComplete && cachedSessionStreams != null && cachedSessionStreams.isNotEmpty() && !cacheHasFailedProviders) {
            log.i { "PlayerStreamsRepo instant complete cache hit: ${cachedSessionStreams.size} stream groups for $type $videoId (S$season:E$episode)" }
            val presentedGroups = cachedSessionStreams.map { group ->
                val badgeGroup = StreamBadgePresentation.apply(
                    groups = listOf(group),
                    rules = streamBadgeRules,
                ).firstOrNull() ?: group
                DebridStreamPresentation.apply(
                    groups = listOf(badgeGroup),
                    settings = debridSettings,
                ).firstOrNull() ?: badgeGroup
            }
            stateFlow.value = StreamsUiState(
                groups = presentedGroups,
                activeAddonIds = presentedGroups.map { it.addonId }.toSet(),
                isAnyLoading = false,
            )
            return
        }

        val installedAddons = addonUiState.addons.enabledAddons()
        PlayerSettingsRepository.ensureLoaded()
        val playerSettings = PlayerSettingsRepository.uiState.value
        val resolvedParentId = contentParentId(videoId).takeIf { it.isNotBlank() } ?: videoId
        val meta = MetaDetailsRepository.getActiveMeta(resolvedParentId)
            ?: MetaDetailsRepository.getActiveMeta(videoId)
        val isAnime = isAnimeContent(type, videoId, resolvedParentId, meta)

        val effectiveType = if (isAnime) "anime" else type
        val isAnimeSeries = isAnime && (season != null || episode != null || meta?.videos?.any { (it.season ?: 0) > 0 } == true)
        val fallbackMediaLookupId = mediaProviderLookupId(videoId, resolvedParentId, meta?.imdbId)
        val existingAnimeProviderId = animeProviderLookupId(meta, fallbackMediaLookupId)
        val requestedAbsoluteAnimeEpisode = if (isAnime) meta?.absoluteEpisodeNumber(season, episode) else null
        val pluginScrapers = if (AppFeaturePolicy.pluginsEnabled) {
            val availableScrapers = if (isAnime) PluginRepository.getEnabledScrapersForAnime(isAnimeSeries)
            else PluginRepository.getEnabledScrapersForType(effectiveType)
            availableScrapers.filter { scraper ->
                val isAnimeScraper = scraper.supportedTypes.any { normalizePluginType(it) == "anime" } ||
                    scraper.repositoryUrl.contains("anime", ignoreCase = true) ||
                    scraper.id.contains("anime", ignoreCase = true) ||
                    scraper.name.contains("anime", ignoreCase = true) ||
                    listOf("anikage", "animesalt", "hianime", "animepahe", "anidb", "anikototv", "aniwaves", "anitaku", "miruro", "reanime", "animeheaven", "kurage", "animedekho", "anime-nexus", "lunarx", "saltanime", "marin", "zoro", "yugen", "kickassanime", "allanime", "otaku").any {
                        scraper.id.contains(it, ignoreCase = true) || scraper.name.contains(it, ignoreCase = true)
                    }
                if (isAnime) true else !isAnimeScraper
            }
        } else {
            emptyList()
        }
        val pluginProviderGroups = pluginScrapers.toPluginProviderGroups(
            repositories = pluginUiState.repositories,
            groupByRepository = false,
        ).let { groups ->
            // Next episode: start the provider the current episode plays from first, so it gets
            // a worker right away instead of queueing behind every other provider.
            if (preferredProviderId.isNullOrBlank()) groups
            else groups.sortedByDescending { group ->
                group.addonId == preferredProviderId || group.scrapers.any { it.id == preferredProviderId }
            }
        }

        if (installedAddons.isEmpty() && pluginProviderGroups.isEmpty()) {
            stateFlow.value = StreamsUiState(
                isAnyLoading = false,
                emptyStateReason = com.nuvio.app.features.streams.StreamsEmptyStateReason.NoAddonsInstalled,
            )
            log.d { "finish $panelName request=$requestKey reason=no-addons ${stateFlow.value.streamDiagnostics()}" }
            return
        }

        val streamAddons = installedAddons
            .mapNotNull { addon ->
                val manifest = addon.manifest ?: return@mapNotNull null
                val requests = manifest.streamRequests(
                    type = effectiveType,
                    videoId = videoId,
                    animeLookupId = existingAnimeProviderId?.takeIf { isAnime },
                    mediaLookupId = fallbackMediaLookupId,
                    mediaAlternateLookupIds = listOfNotNull(meta?.imdbId),
                    season = season,
                    episode = episode,
                    absoluteAnimeEpisode = requestedAbsoluteAnimeEpisode,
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

        val offlineAnimeGroups = emptyList<AddonStreamGroup>()


        if (streamAddons.isEmpty() && pluginProviderGroups.isEmpty() && offlineAnimeGroups.isEmpty()) {
            stateFlow.value = StreamsUiState(
                isAnyLoading = false,
                emptyStateReason = com.nuvio.app.features.streams.StreamsEmptyStateReason.NoCompatibleAddons,
            )
            log.d {
                "finish $panelName request=$requestKey reason=no-compatible-addons " +
                    "installed=${installedAddons.size} ${stateFlow.value.streamDiagnostics()}"
            }
            return
        }

        val installedAddonOrder = streamAddons.map { it.addonName } + offlineAnimeGroups.map { it.addonName }
        log.d {
            "targets $panelName request=$requestKey installed=${installedAddons.size} " +
                "compatible=${streamAddons.size} plugins=${pluginScrapers.size}"
        }
        val initialGroups = StreamAutoPlaySelector.orderAddonStreams((streamAddons.map { addon ->
            AddonStreamGroup(
                addonName = addon.addonName,
                addonId = addon.addonId,
                sourceCategories = addon.manifest.streamSourceCategories(),
                streams = emptyList(),
                isLoading = true,
            )
        } + pluginProviderGroups.map { it.toLoadingStreamGroup() } + offlineAnimeGroups).distinctBy { it.addonId }, installedAddonOrder)
        // Show what the streams screen already found for this episode right away (the panel used
        // to sit on "Loading streams…" while every provider started again from zero); providers
        // still refresh in the background and replace these as they finish.
        val cachedById = cachedSessionStreams.orEmpty()
            .filter { it.streams.isNotEmpty() }
            .associateBy { it.addonId }
        val prefilledGroups = initialGroups.map { group ->
            cachedById[group.addonId]?.let { cached -> group.copy(streams = cached.streams) } ?: group
        }
        val isInitiallyLoading = prefilledGroups.any { it.isLoading }
        stateFlow.value = StreamsUiState(
            groups = prefilledGroups,
            activeAddonIds = prefilledGroups.map { it.addonId }.toSet(),
            isAnyLoading = isInitiallyLoading,
        )
        log.d { "state $panelName request=$requestKey stage=initial ${stateFlow.value.streamDiagnostics()}" }

        val job = scope.launch {
            val installedAddonIds = streamAddons.map { it.addonId }.toSet()
            val installedAddonNames = installedAddonOrder.toSet()
            val pluginRemainingByAddonId = pluginProviderGroups
                .associate { it.addonId to it.scrapers.size }
                .toMutableMap()
            val pluginFirstErrorByAddonId = mutableMapOf<String, String>()
            val totalTasks = streamAddons.size + pluginProviderGroups.sumOf { it.scrapers.size }
            val completions = Channel<StreamLoadCompletion>(capacity = Channel.BUFFERED)
            val debridAvailabilityJobs = mutableListOf<Job>()

            fun publishCompletion(completion: StreamLoadCompletion) {
                if (completions.trySend(completion).isFailure) {
                    log.d { "Ignoring late player stream load completion after channel close" }
                }
            }

            fun presentStreamGroup(group: AddonStreamGroup): AddonStreamGroup {
                val badgeGroup = StreamBadgePresentation.apply(
                    groups = listOf(group),
                    rules = streamBadgeRules,
                ).firstOrNull() ?: group
                return DebridStreamPresentation.apply(
                    groups = listOf(badgeGroup),
                    settings = debridSettings,
                ).firstOrNull() ?: badgeGroup
            }

            fun publishStreamGroup(group: AddonStreamGroup) {
                var nextState: StreamsUiState? = null
                stateFlow.update { current ->
                    val updatedList = current.groups.upsertStreamGroupByProviderId(group)
                    val updated = StreamAutoPlaySelector.orderAddonStreams(
                        groups = updatedList.distinctBy { it.addonId },
                        installedOrder = installedAddonOrder,
                    )
                    val anyLoading = updated.any { it.isLoading }
                    if (!anyLoading || updated.any { it.streams.isNotEmpty() }) {
                        StreamSessionCache.put(
                            type = type,
                            videoId = videoId,
                            season = season,
                            episode = episode,
                            groups = updated,
                            isComplete = !anyLoading,
                            sourceScope = streamCacheScope,
                        )
                    }
                    current.copy(
                        groups = updated,
                        isAnyLoading = anyLoading,
                        emptyStateReason = updated.toEmptyStateReason(anyLoading),
                    ).also { nextState = it }
                }
                nextState?.let { state ->
                    log.d {
                        "state $panelName request=$requestKey stage=publish addon=${group.addonName} " +
                            "streams=${group.streams.size} loading=${group.isLoading} " +
                            "error=${!group.error.isNullOrBlank()} ${state.streamDiagnostics()}"
                    }
                }
            }

            fun publishStreamGroupAfterCacheCheck(group: AddonStreamGroup) {
                if (group.addonId !in installedAddonIds || group.streams.isEmpty()) {
                    publishStreamGroup(presentStreamGroup(group))
                    return
                }

                val eligibleGroupIds = setOf(group.addonId)
                val shouldWaitForCacheCheck = LocalDebridAvailabilityService.hasPendingCacheCheck(
                    groups = listOf(group),
                    eligibleGroupIds = eligibleGroupIds,
                )
                if (!shouldWaitForCacheCheck) {
                    publishStreamGroup(presentStreamGroup(group))
                    return
                }

                val checkingGroup = LocalDebridAvailabilityService.markChecking(
                    groups = listOf(group),
                    eligibleGroupIds = eligibleGroupIds,
                ).firstOrNull() ?: group

                val availabilityJob = launch {
                    val availabilityGroup = LocalDebridAvailabilityService.annotateCachedAvailability(
                        groups = listOf(checkingGroup),
                        eligibleGroupIds = eligibleGroupIds,
                    ).firstOrNull() ?: checkingGroup
                    publishStreamGroup(presentStreamGroup(availabilityGroup))
                }
                debridAvailabilityJobs += availabilityJob
            }

            streamAddons.forEach { addon ->
                launch {
                    val displayName = addon.addonName
                    val group = addon.fetchStreams(forceRefresh).fold(
                        onSuccess = { streams ->
                            val matchingStreams = streams.filter { stream ->
                                if (isAnime) stream.matchesRequestedAnimeEpisode(
                                    season = season,
                                    episode = episode,
                                    absoluteEpisode = requestedAbsoluteAnimeEpisode,
                                    numbering = addon.manifest.animeEpisodeNumbering,
                                ) else stream.matchesRequestedEpisode(season, episode)
                            }
                            log.d { "fetched $panelName request=$requestKey addon=$displayName streams=${matchingStreams.size} routes=${addon.requests}" }
                            AddonStreamGroup(
                                addonName = displayName,
                                addonId = addon.addonId,
                                streams = matchingStreams,
                                isLoading = false,
                                sourceCategories = addon.manifest.streamSourceCategories(),
                            )
                        },
                        onFailure = { err ->
                            log.w(err) { "failed $panelName request=$requestKey addon=$displayName routes=${addon.requests}" }
                            AddonStreamGroup(
                                addonName = displayName,
                                addonId = addon.addonId,
                                streams = emptyList(),
                                isLoading = false,
                                error = err.message,
                                sourceCategories = addon.manifest.streamSourceCategories(),
                            )
                        },
                    )
                    publishCompletion(StreamLoadCompletion.Addon(group))
                }
            }

            val cleanTitle = resolvePluginAnimeTitle(
                providerEntryTitle = null,
                metadataTitle = meta?.name,
                fallbackTitle = fallbackTitle,
                videoId = videoId,
            ) ?: resolvedParentId
            val animeProviderAniListId = if (
                isAnime && existingAnimeProviderId?.startsWith("anilist:", ignoreCase = true) != true &&
                pluginProviderGroups.any { group -> group.scrapers.any { it.isAnimeProvider() } }
            ) {
                async {
                    withTimeoutOrNull(1_800L) {
                        AnimeMetadataService.resolveAniListId(meta, cleanTitle, fallbackMediaLookupId)
                    }
                }
            } else null
            val metaYear = meta?.releaseInfo?.take(4)
            val absoluteAnimeEpisode = if (isAnime) meta?.absoluteEpisodeNumber(season, episode) else null
            val episodeAnimeMalId = if (isAnime) meta?.videos?.firstOrNull { it.season == season && it.episode == episode }?.animeMalId else null
            val isAnimeSeries = isAnime && (season != null || episode != null || meta?.videos?.any { (it.season ?: 0) > 0 } == true)


            val absoluteAnimeEpisodeDeferred = if (
                isAnime && absoluteAnimeEpisode == null && pluginProviderGroups.any { group ->
                    group.scrapers.any {
                        it.requiresVerifiedAbsoluteAnimeEpisode(season, null, isAnime) ||
                            it.needsAbsoluteAnimeEpisodeHint(season, isAnime)
                    }
                }
            ) {
                async {
                    MetaDetailsRepository.awaitAnimeAbsoluteEpisodeNumber(
                        id = resolvedParentId,
                        season = season,
                        episode = episode,
                    )
                }
            } else {
                null
            }

            val initialAnimeEntry = meta.animeEntryCoordinate(season, episode)
            val animeEntryDeferred = if (isAnime && (season ?: 0) > 1 && initialAnimeEntry == null &&
                pluginProviderGroups.any { group -> group.scrapers.any { it.usesAniListEntryEpisodeNumbering() } }) {
                async { MetaDetailsRepository.awaitAnimeEntryCoordinate(resolvedParentId, season, episode) }
            } else null
            val pluginSemaphore = Semaphore(permits = MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS)
            pluginProviderGroups.forEach { providerGroup ->
                val includeScraperNameInSubtitle = false
                providerGroup.scrapers.forEach { scraper ->
                    // Preserve preferred provider ordering when acquiring the
                    // bounded QuickJS worker pool, matching the stream picker.
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        log.d { "fetch $panelName request=$requestKey plugin=${scraper.name}" }
                        // Only providers with flat episode catalogs need the AniZip
                        // mapping; all of them share one request, while season-local
                        // providers can publish immediately.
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
                        val unverifiedNumbering = scraper.requiresVerifiedAnimeEpisodeNumbering(season, isAnime)
                        val completion = if (unverifiedNumbering || (needsEntry && providerAnimeEntry == null) ||
                            (!needsEntry && scraper.requiresVerifiedAbsoluteAnimeEpisode(season, providerAbsoluteEpisode, isAnime))) {
                            StreamLoadCompletion.PluginScraper(
                                addonId = providerGroup.addonId,
                                streams = emptyList(),
                                error = when {
                                    unverifiedNumbering -> PLUGIN_ANIME_EPISODE_FORMAT_UNVERIFIED
                                    needsEntry -> "Could not match this episode to the provider's anime entry."
                                    else -> PLUGIN_VERIFIED_ANIME_MAPPING_REQUIRED
                                },
                            )
                        } else try {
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
                                resolveEpisodeHint = {
                                    absoluteAnimeEpisodeDeferred?.await()
                                },
                                lookup = { episodeHint ->
                                    pluginSemaphore.withPermit {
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
                            lookup.value.fold(
                                onSuccess = { episodeFilter ->
                                    log.d {
                                        "fetched $panelName request=$requestKey plugin=${scraper.name} " +
                                            "streams=${episodeFilter.matched.size} rejected=${episodeFilter.rejectedCount}"
                                    }
                                    StreamLoadCompletion.PluginScraper(
                                        addonId = providerGroup.addonId,
                                        streams = episodeFilter.matched.map { result ->
                                            result.toStreamItem(
                                                scraper = scraper,
                                                addonName = providerGroup.addonName,
                                                addonId = providerGroup.addonId,
                                                includeScraperNameInSubtitle = includeScraperNameInSubtitle,
                                            )
                                        },
                                        error = episodeFilter.failureMessage(season, episode),
                                    )
                                },
                                onFailure = { error ->
                                    log.w(error) { "failed $panelName request=$requestKey plugin=${scraper.name}" }
                                    StreamLoadCompletion.PluginScraper(
                                        addonId = providerGroup.addonId,
                                        streams = emptyList(),
                                        error = error.message ?: getString(Res.string.streams_failed_to_load_scraper, scraper.name),
                                    )
                                },
                            )
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            StreamLoadCompletion.PluginScraper(
                                addonId = providerGroup.addonId,
                                streams = emptyList(),
                                error = t.message ?: "Scraper failed",
                            )
                        }
                        publishCompletion(completion)
                    }
                }
            }

            repeat(totalTasks) {
                when (val completion = completions.receive()) {
                    is StreamLoadCompletion.Addon -> {
                        publishStreamGroupAfterCacheCheck(completion.group)
                    }

                    is StreamLoadCompletion.PluginScraper -> {
                        val remaining = (pluginRemainingByAddonId[completion.addonId] ?: 1) - 1
                        pluginRemainingByAddonId[completion.addonId] = remaining.coerceAtLeast(0)
                        if (!completion.error.isNullOrBlank() && pluginFirstErrorByAddonId[completion.addonId].isNullOrBlank()) {
                            pluginFirstErrorByAddonId[completion.addonId] = completion.error
                        }

                        stateFlow.update { current ->
                            val updated = StreamAutoPlaySelector.orderAddonStreams(
                                groups = current.groups.map { group ->
                                    if (group.addonId != completion.addonId) {
                                        group
                                    } else {
                                        val mergedStreams = if (completion.streams.isEmpty()) {
                                            group.streams
                                        } else {
                                            (group.streams + completion.streams).sortedForGroupedDisplay()
                                        }
                                        val stillLoading = remaining > 0
                                        val finalError = if (mergedStreams.isEmpty() && !stillLoading) {
                                            pluginFirstErrorByAddonId[completion.addonId]
                                        } else {
                                            null
                                        }
                                        presentStreamGroup(
                                            group.copy(
                                                streams = mergedStreams,
                                                isLoading = stillLoading,
                                                error = finalError,
                                            ),
                                        )
                                    }
                                },
                                installedOrder = installedAddonOrder,
                            )
                            val anyLoading = updated.any { it.isLoading }
                            if (!anyLoading || updated.any { it.streams.isNotEmpty() }) {
                                StreamSessionCache.put(
                                    type = type,
                                    videoId = videoId,
                                    season = season,
                                    episode = episode,
                                    groups = updated,
                                    isComplete = !anyLoading,
                                    sourceScope = streamCacheScope,
                                )
                            }
                            current.copy(
                                groups = updated,
                                isAnyLoading = anyLoading,
                                emptyStateReason = updated.toEmptyStateReason(anyLoading),
                            )
                        }
                    }
                }
            }

            for (availabilityJob in debridAvailabilityJobs) {
                availabilityJob.join()
            }
            log.d { "complete $panelName request=$requestKey ${stateFlow.value.streamDiagnostics()}" }
            launch {
                DirectDebridStreamPreparer.prepare(
                    streams = stateFlow.value.groups
                        .filter { it.addonId in installedAddonIds }
                        .flatMap { it.streams },
                    season = season,
                    episode = episode,
                    playerSettings = playerSettings,
                    installedAddonNames = installedAddonNames,
                ) { original, prepared ->
                    stateFlow.update { current ->
                        current.copy(
                            groups = DirectDebridStreamPreparer.replacePreparedStream(
                                groups = current.groups,
                                original = original,
                                prepared = prepared,
                                eligibleGroupIds = installedAddonIds,
                            ),
                        )
                    }
                }
            }
            completions.close()
        }
        setJob(job)
    }
}

private fun StreamsUiState.streamDiagnostics(): String {
    val streamCount = groups.sumOf { it.streams.size }
    val loadingCount = groups.count { it.isLoading }
    val errorCount = groups.count { !it.error.isNullOrBlank() }
    val sampleGroups = groups.take(4).joinToString(prefix = "[", postfix = "]") { group ->
        buildString {
            append(group.addonName)
            append(':')
            append(group.streams.size)
            if (group.isLoading) append(":loading")
            if (!group.error.isNullOrBlank()) append(":error")
        }
    }
    val suffix = if (groups.size > 4) "+${groups.size - 4}" else ""
    return "groups=${groups.size} streams=$streamCount isAnyLoading=$isAnyLoading " +
        "loadingGroups=$loadingCount errorGroups=$errorCount empty=${emptyStateReason ?: "none"} " +
        "sample=$sampleGroups$suffix"
}

private fun com.nuvio.app.features.addons.ManagedAddon.streamAddonInstanceId(manifestId: String): String =
    "addon:$manifestId:$manifestUrl"
