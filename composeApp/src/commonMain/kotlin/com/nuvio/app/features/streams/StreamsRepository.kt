package com.nuvio.app.features.streams

import co.touchlab.kermit.Logger
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.fetchAddonResponseText
import com.nuvio.app.features.debrid.DirectDebridStreamPreparer
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DebridStreamPresentation
import com.nuvio.app.features.debrid.LocalDebridAvailabilityService
import com.nuvio.app.features.anime.AnimeMetadataService
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.absoluteEpisodeNumber
import com.nuvio.app.features.details.isAnimeContent
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.plugins.MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS
import com.nuvio.app.features.plugins.animeRequestType
import com.nuvio.app.features.plugins.episodeArgument
import com.nuvio.app.features.plugins.requiresVerifiedAbsoluteAnimeEpisode
import com.nuvio.app.features.plugins.requiresVerifiedAnimeEpisodeNumbering
import com.nuvio.app.features.plugins.needsAbsoluteAnimeEpisodeHint
import com.nuvio.app.features.plugins.PLUGIN_VERIFIED_ANIME_MAPPING_REQUIRED
import com.nuvio.app.features.plugins.PLUGIN_ANIME_EPISODE_FORMAT_UNVERIFIED
import com.nuvio.app.features.plugins.pluginExecutionTimeoutMs
import com.nuvio.app.features.plugins.normalizePluginType
import com.nuvio.app.features.plugins.contentParentId
import com.nuvio.app.features.plugins.pluginContentId
import com.nuvio.app.features.plugins.animeProviderLookupId
import com.nuvio.app.features.plugins.animeEntryCoordinate
import com.nuvio.app.features.plugins.usesAniListEntryEpisodeNumbering
import com.nuvio.app.features.plugins.pluginLookupIdForScraper
import com.nuvio.app.features.plugins.isAnimeProvider
import com.nuvio.app.features.plugins.resolvePluginAnimeTitle
import com.nuvio.app.features.plugins.resolvePluginAnimeTitleAliases
import com.nuvio.app.features.plugins.PluginsUiState
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

object StreamsRepository {
    private const val PROVIDER_COMPLETION_IDLE_TIMEOUT_MS = 50_000L
    private val log = Logger.withTag("StreamsRepo")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _uiState = MutableStateFlow(StreamsUiState())
    val uiState: StateFlow<StreamsUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var activeRequestKey: String? = null

    /** The last request, so it can be re-run when providers finish loading after it started. */
    private data class LastLoad(
        val type: String,
        val videoId: String,
        val parentMetaId: String?,
        val title: String?,
        val season: Int?,
        val episode: Int?,
        val manualSelection: Boolean,
        val scraperIds: Set<String>,
        val startedAtMark: kotlin.time.TimeSource.Monotonic.ValueTimeMark,
    )
    @kotlin.concurrent.Volatile private var lastLoad: LastLoad? = null
    private var providerWatcherStarted = false

    private fun enabledScraperIds(): Set<String> =
        PluginRepository.uiState.value.scrapers.filter { it.enabled }.mapTo(mutableSetOf()) { it.id }

    /**
     * On a fresh start the provider list can still be loading when the streams screen opens,
     * so only some providers were queried ("refresh and then they work"). When new providers
     * appear within a minute of a request, re-run that request once with the full list.
     */
    private fun ensureProviderWatcher() {
        if (providerWatcherStarted || !AppFeaturePolicy.pluginsEnabled) return
        providerWatcherStarted = true
        scope.launch {
            PluginRepository.uiState
                .map { state -> state.scrapers.filter { it.enabled }.mapTo(mutableSetOf()) { it.id } }
                .distinctUntilChanged()
                .collect { ids ->
                    val last = lastLoad ?: return@collect
                    if (last.startedAtMark.elapsedNow() > kotlin.time.Duration.parse("60s")) return@collect
                    // Only while that search is still running: never restart a finished list
                    // (or interfere once the user picked a stream).
                    if (activeJob?.isActive != true) return@collect
                    if ((ids - last.scraperIds).isEmpty()) return@collect
                    log.i { "providers became available (${ids.size}); re-running streams request" }
                    withContext(Dispatchers.Main) {
                        reload(
                            type = last.type,
                            videoId = last.videoId,
                            parentMetaId = last.parentMetaId,
                            title = last.title,
                            season = last.season,
                            episode = last.episode,
                            manualSelection = last.manualSelection,
                        )
                    }
                }
        }
    }

    fun requestToken(
        type: String,
        videoId: String,
        season: Int? = null,
        episode: Int? = null,
        manualSelection: Boolean = false,
    ): String =
        "$type::$videoId::$season::$episode::$manualSelection"

    fun load(
        type: String,
        videoId: String,
        parentMetaId: String? = null,
        title: String? = null,
        season: Int? = null,
        episode: Int? = null,
        manualSelection: Boolean = false,
    ) {
        PluginRepository.setLocalPluginSearchPaused(false)
        load(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            title = title,
            season = season,
            episode = episode,
            manualSelection = manualSelection,
            forceRefresh = false,
        )
    }

    fun reload(
        type: String,
        videoId: String,
        parentMetaId: String? = null,
        title: String? = null,
        season: Int? = null,
        episode: Int? = null,
        manualSelection: Boolean = false,
    ) {
        PluginRepository.setLocalPluginSearchPaused(false)
        load(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            title = title,
            season = season,
            episode = episode,
            manualSelection = manualSelection,
            forceRefresh = true,
        )
    }

    private fun load(
        type: String,
        videoId: String,
        parentMetaId: String?,
        title: String?,
        season: Int?,
        episode: Int?,
        manualSelection: Boolean,
        forceRefresh: Boolean,
    ) {
        val pluginUiState = if (AppFeaturePolicy.pluginsEnabled) {
            PluginRepository.initialize()
            PluginRepository.uiState.value
        } else {
            PluginsUiState(pluginsEnabled = false)
        }
        ensureProviderWatcher()
        lastLoad = LastLoad(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            title = title,
            season = season,
            episode = episode,
            manualSelection = manualSelection,
            scraperIds = enabledScraperIds(),
            startedAtMark = kotlin.time.TimeSource.Monotonic.markNow(),
        )
        val addonUiState = AddonRepository.uiState.value
        val streamCacheScope = streamSourceCacheScope(
            profileId = ProfileRepository.activeProfileId,
            addons = addonUiState.addons,
            scrapers = pluginUiState.scrapers,
        )
        val requestToken = requestToken(
            type = type,
            videoId = videoId,
            season = season,
            episode = episode,
            manualSelection = manualSelection,
        )
        val requestKey = "$requestToken::pluginsGrouped=${pluginUiState.groupStreamsByRepository}" +
            "::providers=${pluginUiState.scrapers.map { Triple(it.id, it.version, it.enabled) }.hashCode()}"
        val currentState = _uiState.value
        if (
            !forceRefresh &&
            activeRequestKey == requestKey &&
            (currentState.groups.isNotEmpty() || currentState.emptyStateReason != null || currentState.isAnyLoading)
        ) {
            log.d { "Skipping stream reload for unchanged request type=$type id=$videoId" }
            return
        }

        activeRequestKey = requestKey
        EpisodeStreamPrefetcher.cancelPending()
        activeJob?.cancel()
        _uiState.value = StreamsUiState(requestToken = requestToken)

        PlayerSettingsRepository.ensureLoaded()
        val playerSettings = PlayerSettingsRepository.uiState.value
        val debridSettings = DebridSettingsRepository.snapshot()
        val streamBadgeRules = StreamBadgeSettingsRepository.snapshot()
        val autoPlayMode = playerSettings.streamAutoPlayMode
        val isAutoPlayEnabled = !manualSelection && autoPlayMode != StreamAutoPlayMode.MANUAL &&
            !(autoPlayMode == StreamAutoPlayMode.REGEX_MATCH &&
                !StreamAutoPlayPolicy.isRegexSelectionConfigured(playerSettings.streamAutoPlayRegex))

        // Look up persisted binge group when both settings are enabled
        val persistedBingeGroup = if (
            playerSettings.streamAutoPlayPreferBingeGroup &&
            playerSettings.streamAutoPlayReuseBingeGroup
        ) {
            parentMetaId?.let { BingeGroupCacheRepository.get(it) }
        } else null

        // Enable direct auto-play flow if normal auto-play is enabled,
        // OR if we have a persisted binge group in MANUAL mode
        val bingeGroupDirectFlow = !manualSelection &&
            persistedBingeGroup != null &&
            autoPlayMode == StreamAutoPlayMode.MANUAL
        val isDirectAutoPlayFlow = isAutoPlayEnabled || bingeGroupDirectFlow

        if (isDirectAutoPlayFlow) {
            _uiState.value = StreamsUiState(
                requestToken = requestToken,
                isDirectAutoPlayFlow = true,
                autoPlayDecided = true,
                showDirectAutoPlayOverlay = true,
            )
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

        val embeddedStreams = MetaDetailsRepository.findEmbeddedStreams(videoId)
        if (embeddedStreams.isNotEmpty()) {
            log.d { "Using ${embeddedStreams.size} embedded streams for type=$type id=$videoId" }
            val group = AddonStreamGroup(
                addonName = embeddedStreams.first().addonName,
                addonId = "embedded",
                streams = embeddedStreams,
                isLoading = false,
            )
            val presentedGroup = presentStreamGroup(group)
            _uiState.value = StreamsUiState(
                requestToken = requestToken,
                groups = listOf(presentedGroup),
                autoPlayDecided = true,
                activeAddonIds = setOf("embedded"),
                isAnyLoading = false,
            )
            return
        }

        val isCacheComplete = if (!forceRefresh) {
            StreamSessionCache.isComplete(
                type = type,
                videoId = videoId,
                season = season,
                episode = episode,
                parentMetaId = parentMetaId,
                sourceScope = streamCacheScope,
            )
        } else false

        val cachedSessionStreams = if (!forceRefresh) {
            StreamSessionCache.get(
                type = type,
                videoId = videoId,
                season = season,
                episode = episode,
                parentMetaId = parentMetaId,
                sourceScope = streamCacheScope,
            )
        } else null

        // Only reuse a finished search as-is when every provider returned streams. A provider
        // that timed out or came back empty last time (e.g. 4KHDHub on a cold start) must be
        // asked again; otherwise it stays at "0" until the user presses refresh.
        val cacheHasFailedProviders = cachedSessionStreams.orEmpty()
            .any { it.streams.isEmpty() || it.error != null }
        if (isCacheComplete && cachedSessionStreams != null && cachedSessionStreams.isNotEmpty() && !cacheHasFailedProviders) {
            log.i { "Instant complete cache hit: ${cachedSessionStreams.size} stream groups for $type $videoId (S$season:E$episode)" }
            val presentedGroups = cachedSessionStreams.map(::presentStreamGroup)
            _uiState.value = StreamsUiState(
                requestToken = requestToken,
                groups = presentedGroups,
                autoPlayDecided = true,
                activeAddonIds = presentedGroups.map { it.addonId }.toSet(),
                isAnyLoading = false,
                isDirectAutoPlayFlow = isDirectAutoPlayFlow,
                showDirectAutoPlayOverlay = isDirectAutoPlayFlow,
            )
            val meta = MetaDetailsRepository.getActiveMeta(parentMetaId ?: videoId)
            EpisodeStreamPrefetcher.prefetchNextEpisodes(
                currentType = type,
                currentVideoId = videoId,
                parentMetaId = parentMetaId,
                currentSeason = season,
                currentEpisode = episode,
                metaVideos = meta?.videos.orEmpty(),
                fallbackTitle = title,
            )
            return
        }

        val resolvedParentId = parentMetaId?.takeIf { it.isNotBlank() }
            ?: contentParentId(videoId).takeIf { it.isNotBlank() }
            ?: videoId
        val meta = MetaDetailsRepository.getActiveMeta(resolvedParentId)
            ?: MetaDetailsRepository.getActiveMeta(videoId)
        val cleanTitle = title?.takeIf { it.isNotBlank() }
            ?: meta?.name
            ?: resolvedParentId
        val metaTitle = cleanTitle
        val isAnime = isAnimeContent(type, videoId, resolvedParentId, meta)
        val fallbackMediaLookupId = mediaProviderLookupId(videoId, resolvedParentId, meta?.imdbId)
        val metaYear = meta?.releaseInfo?.take(4)

        val absoluteAnimeEpisode = if (isAnime) meta?.absoluteEpisodeNumber(season, episode) else null
        val episodeAnimeMalId = if (isAnime) meta?.videos?.firstOrNull { it.season == season && it.episode == episode }?.animeMalId else null
        val isAnimeSeries = isAnime && (season != null || episode != null || meta?.videos?.any { (it.season ?: 0) > 0 } == true)

        val installedAddons = addonUiState.addons.enabledAddons()
        val effectiveType = if (isAnime) "anime" else type
        val pluginScrapers = if (AppFeaturePolicy.pluginsEnabled) {
            if (isAnime) PluginRepository.getEnabledScrapersForAnime(isAnimeSeries)
            else PluginRepository.getEnabledScrapersForType(effectiveType)
        } else {
            emptyList()
        }
        val existingAnimeProviderId = animeProviderLookupId(meta, fallbackMediaLookupId)
        val pluginProviderGroups = pluginScrapers.toPluginProviderGroups(
            repositories = pluginUiState.repositories,
            groupByRepository = false,
        ).prioritizeStreamLookups()

        val offlineAnimeGroups = emptyList<AddonStreamGroup>()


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

        log.d { "Found ${streamAddons.size} addons for stream type=$type id=$videoId" }

        // Initialise loading placeholders
        val installedAddonOrder = streamAddons.map { it.addonName } + offlineAnimeGroups.map { it.addonName }
        val allPlaceholders = (streamAddons.map { addon ->
            AddonStreamGroup(
                addonName = addon.addonName,
                addonId = addon.addonId,
                sourceCategories = addon.manifest.streamSourceCategories(),
                streams = emptyList(),
                isLoading = true,
            )
        } + pluginProviderGroups.map { it.toLoadingStreamGroup() } + offlineAnimeGroups).distinctBy { it.addonId }
        val initialGroups = StreamAutoPlaySelector.orderAddonStreams(allPlaceholders, installedAddonOrder)
        val cachedById = cachedSessionStreams?.associateBy { it.addonId }.orEmpty()
        val populatedInitialGroups = initialGroups.map { group ->
            val cached = cachedById[group.addonId]
            if (cached != null && cached.streams.isNotEmpty()) {
                group.copy(streams = cached.streams)
            } else group
        }
        val isInitiallyLoading = populatedInitialGroups.any { it.isLoading }
        _uiState.value = StreamsUiState(
            requestToken = requestToken,
            groups = populatedInitialGroups,
            activeAddonIds = populatedInitialGroups.map { it.addonId }.toSet(),
            isAnyLoading = isInitiallyLoading,
            emptyStateReason = null,
            isDirectAutoPlayFlow = isDirectAutoPlayFlow,
            autoPlayDecided = true,
            showDirectAutoPlayOverlay = isDirectAutoPlayFlow,
        )

        activeJob = scope.launch {
            try {
            val animeProviderAniListId = if (
                isAnime && existingAnimeProviderId?.startsWith("anilist:", ignoreCase = true) != true &&
                pluginScrapers.any { it.isAnimeProvider() }
            ) {
                async {
                    withTimeoutOrNull(1_800L) {
                        resolveOptionalStreamMetadata("AniList id for $metaTitle") {
                            AnimeMetadataService.resolveAniListId(meta, metaTitle, fallbackMediaLookupId)
                        }
                    }
                }
            } else null
            val completions = Channel<StreamLoadCompletion>(capacity = Channel.BUFFERED)
            val pluginRemainingByAddonId = pluginProviderGroups
                .associate { it.addonId to it.scrapers.size }
                .toMutableMap()
            val pluginFirstErrorByAddonId = mutableMapOf<String, String>()
            val totalTasks = streamAddons.size +
                pluginProviderGroups.sumOf { it.scrapers.size }

            val installedAddonNames = installedAddonOrder.toSet()
            val installedAddonIds = streamAddons.map { it.addonId }.toSet()
            val debridAvailabilityJobs = mutableListOf<Job>()
            val providerLookupJobs = mutableListOf<Job>()
            var autoSelectTriggered = false
            var timeoutElapsed = false
            fun evaluateAutoPlay(bingeGroupOnly: Boolean = false): StreamAutoPlayEvaluation =
                StreamAutoPlaySelector.evaluateAutoPlayStream(
                    streams = _uiState.value.groups.flatMap { it.streams },
                    mode = autoPlayMode,
                    regexPattern = playerSettings.streamAutoPlayRegex,
                    source = playerSettings.streamAutoPlaySource,
                    installedAddonNames = installedAddonNames,
                    selectedAddons = playerSettings.streamAutoPlaySelectedAddons,
                    selectedPlugins = playerSettings.streamAutoPlaySelectedPlugins,
                    preferredBingeGroup = persistedBingeGroup,
                    preferBingeGroupInSelection = persistedBingeGroup != null,
                    bingeGroupOnly = bingeGroupOnly,
                    debridEnabled = debridSettings.canResolvePlayableLinks,
                    activeResolverProviderId = debridSettings.activeResolverProviderId,
                )

            fun settleAutoPlay(evaluation: StreamAutoPlayEvaluation) {
                if (autoSelectTriggered) return
                autoSelectTriggered = true
                _uiState.update { current ->
                    if (evaluation.stream == null) {
                        current.copy(
                            autoPlayStream = null,
                            autoPlayCandidates = emptyList(),
                            isDirectAutoPlayFlow = false,
                            showDirectAutoPlayOverlay = false,
                        )
                    } else {
                        current.copy(
                            autoPlayStream = evaluation.stream,
                            autoPlayCandidates = evaluation.readyStreams,
                        )
                    }
                }
            }

            fun updateAutoPlayAfterStreamsChanged() {
                if (!isDirectAutoPlayFlow || autoSelectTriggered) return

                val earlyEvaluation = when {
                    timeoutElapsed -> evaluateAutoPlay()
                    persistedBingeGroup != null -> evaluateAutoPlay(bingeGroupOnly = true)
                    else -> null
                }
                if (earlyEvaluation?.stream != null) {
                    settleAutoPlay(earlyEvaluation)
                    return
                }

                if (
                    _uiState.value.groups.areAutoPlaySourcesLoaded(
                        source = playerSettings.streamAutoPlaySource,
                        installedAddonIds = installedAddonIds,
                    )
                ) {
                    settleAutoPlay(evaluateAutoPlay())
                }
            }

            fun publishCompletion(completion: StreamLoadCompletion) {
                if (completions.trySend(completion).isFailure) {
                    log.d { "Ignoring late stream load completion after channel close" }
                }
            }

            fun publishAddonGroup(group: AddonStreamGroup) {
                _uiState.update { current ->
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
                            parentMetaId = parentMetaId,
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
                updateAutoPlayAfterStreamsChanged()
            }

            fun publishAddonGroupAfterCacheCheck(group: AddonStreamGroup) {
                if (group.addonId !in installedAddonIds || group.streams.isEmpty()) {
                    publishAddonGroup(presentStreamGroup(group))
                    return
                }

                val eligibleGroupIds = setOf(group.addonId)
                val shouldWaitForCacheCheck = LocalDebridAvailabilityService.hasPendingCacheCheck(
                    groups = listOf(group),
                    eligibleGroupIds = eligibleGroupIds,
                )
                if (!shouldWaitForCacheCheck) {
                    publishAddonGroup(presentStreamGroup(group))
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
                    publishAddonGroup(presentStreamGroup(availabilityGroup))
                }
                debridAvailabilityJobs += availabilityJob
            }

            updateAutoPlayAfterStreamsChanged()

            val timeoutJob = if (isDirectAutoPlayFlow) {
                val timeoutSeconds = playerSettings.streamAutoPlayTimeoutSeconds
                val isUnlimitedTimeout = timeoutSeconds == Int.MAX_VALUE
                if (timeoutSeconds <= 0 || isUnlimitedTimeout) {
                    timeoutElapsed = true
                    if (isUnlimitedTimeout) {
                        launch {
                            delay(60_000L)
                            if (!autoSelectTriggered) {
                                settleAutoPlay(evaluateAutoPlay())
                            }
                        }
                    } else {
                        null
                    }
                } else {
                    launch {
                        delay(timeoutSeconds * 1_000L)
                        timeoutElapsed = true
                        if (!autoSelectTriggered) {
                            val allStreams = _uiState.value.groups.flatMap { it.streams }
                            if (allStreams.isNotEmpty()) {
                                val evaluation = evaluateAutoPlay()
                                if (evaluation.stream != null || !evaluation.hasPendingDebridCandidate) {
                                    settleAutoPlay(evaluation)
                                }
                            }
                        }
                    }
                }
            } else {
                null
            }



            streamAddons.forEach { addon ->
                providerLookupJobs += launch {
                    val displayName = addon.addonName
                    val group = try {
                        log.d { "Fetching streams from ${addon.requests.size} route(s): ${addon.requests}" }
                        val parsed = addon.fetchStreams(forceRefresh).getOrThrow()
                            .filter { stream ->
                                if (isAnime) stream.matchesRequestedAnimeEpisode(
                                    season = season,
                                    episode = episode,
                                    absoluteEpisode = absoluteAnimeEpisode,
                                    numbering = addon.manifest.animeEpisodeNumbering,
                                ) else stream.matchesRequestedEpisode(season, episode)
                            }
                        AddonStreamGroup(
                            addonName = displayName,
                            addonId = addon.addonId,
                            sourceCategories = addon.manifest.streamSourceCategories(),
                            streams = parsed,
                            isLoading = false,
                        )
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        log.w(t) { "Failed to fetch streams from $displayName" }
                        AddonStreamGroup(
                            addonName = displayName,
                            addonId = addon.addonId,
                            sourceCategories = addon.manifest.streamSourceCategories(),
                            streams = emptyList(),
                            isLoading = false,
                            error = t.message,
                        )
                    }
                    publishCompletion(StreamLoadCompletion.Addon(group))
                }
            }

            val pluginSemaphore = Semaphore(permits = MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS)
            val absoluteAnimeEpisodeDeferred = if (
                isAnime && pluginScrapers.any {
                    it.requiresVerifiedAbsoluteAnimeEpisode(season, absoluteAnimeEpisode, isAnime) ||
                        it.needsAbsoluteAnimeEpisodeHint(season, isAnime)
                }
            ) {
                async {
                    resolveOptionalStreamMetadata(
                        label = "absolute episode S${season ?: 1}E${episode ?: 1}",
                        timeoutMillis = ANIME_MAPPING_LOOKUP_TIMEOUT_MS,
                    ) {
                        absoluteAnimeEpisode ?: MetaDetailsRepository.awaitAnimeAbsoluteEpisodeNumber(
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
                async {
                    resolveOptionalStreamMetadata(
                        label = "AniList entry S${season ?: 1}E${episode ?: 1}",
                        timeoutMillis = ANIME_MAPPING_LOOKUP_TIMEOUT_MS,
                    ) {
                        MetaDetailsRepository.awaitAnimeEntryCoordinate(resolvedParentId, season, episode, timeoutMs = ANIME_MAPPING_LOOKUP_TIMEOUT_MS)
                    }
                }
            } else null
            pluginProviderGroups.forEach { providerGroup ->
                val includeScraperNameInSubtitle = false
                providerGroup.scrapers.forEach { scraper ->
                    // Claim scarce QuickJS slots in the order selected above. With
                    // ordinary launches, scheduler races let low-priority providers
                    // occupy every slot before the preferred sources even start.
                    providerLookupJobs += launch(start = CoroutineStart.UNDISPATCHED) {
                        val completion = try {
                        // Only AniList-entry adapters need the installment crosswalk.
                        // Season-local and flat/absolute adapters can begin immediately.
                        // while that lookup is still running for another provider.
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
                        if (unverifiedNumbering || (needsEntry && providerAnimeEntry == null) ||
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
                        } else {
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
                                    resolveOptionalStreamMetadata("absolute episode S${season ?: 1}E${episode ?: 1}") {
                                        absoluteAnimeEpisodeDeferred?.await()
                                    }
                                },
                                lookup = { episodeHint ->
                                  // Cold start (TLS/DNS/script engine warming up, many providers at
                                  // once) can make a working provider time out the first time; retry
                                  // a failed attempt once automatically instead of needing "refresh".
                                  retryProviderOnce {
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
                                                    resolvePluginAnimeTitle(providerAnimeEntry?.title, meta?.name, title, videoId)
                                                } else null,
                                                animeSeasonEpisodeNumber = episode.takeIf { isAnime },
                                                animeMalId = meta?.malId.takeIf { isAnime },
                                                animeEpisodeMalId = episodeAnimeMalId,
                                                animeEntryEpisodeNumber = providerAnimeEntry?.episode,
                                                animeTitleAliases = if (isAnime) resolvePluginAnimeTitleAliases(
                                                    preferredTitle = resolvePluginAnimeTitle(providerAnimeEntry?.title, meta?.name, title, videoId),
                                                    aliases = meta?.animeTitleAliases.orEmpty(),
                                                    fallbackTitle = title,
                                                ) else emptyList(),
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
                                  }
                                },
                                hasExactMatch = { result -> result.getOrNull()?.matched?.isNotEmpty() == true },
                            )
                            lookup.value.fold(
                                onSuccess = { filteredResults ->
                                    StreamLoadCompletion.PluginScraper(
                                        addonId = providerGroup.addonId,
                                        streams = filteredResults.matched.map { result ->
                                            result.toStreamItem(
                                                scraper = scraper,
                                                addonName = providerGroup.addonName,
                                                addonId = providerGroup.addonId,
                                                includeScraperNameInSubtitle = includeScraperNameInSubtitle,
                                            )
                                        },
                                        error = filteredResults.failureMessage(season, episode),
                                    )
                                },
                                onFailure = { error ->
                                    StreamLoadCompletion.PluginScraper(
                                        addonId = providerGroup.addonId,
                                        streams = emptyList(),
                                        error = error.message ?: getString(Res.string.streams_failed_to_load_scraper, scraper.name),
                                    )
                                },
                            )
                        }
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            log.w(t) { "Failed to prepare or fetch ${scraper.name}" }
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

            var receivedCompletions = 0
            while (receivedCompletions < totalTasks) {
                val completion = withTimeoutOrNull(PROVIDER_COMPLETION_IDLE_TIMEOUT_MS) {
                    completions.receive()
                }
                if (completion == null) {
                    log.w {
                        "No stream-provider completion arrived for ${PROVIDER_COMPLETION_IDLE_TIMEOUT_MS}ms; " +
                            "settling remaining rows for request=$requestToken"
                    }
                    providerLookupJobs.forEach(Job::cancel)
                    break
                }
                receivedCompletions++
                when (completion) {
                    is StreamLoadCompletion.Addon -> {
                        val result = completion.group
                        publishAddonGroupAfterCacheCheck(result)
                    }

                    is StreamLoadCompletion.PluginScraper -> {
                        val remaining = (pluginRemainingByAddonId[completion.addonId] ?: 1) - 1
                        pluginRemainingByAddonId[completion.addonId] = remaining.coerceAtLeast(0)
                        if (!completion.error.isNullOrBlank() && pluginFirstErrorByAddonId[completion.addonId].isNullOrBlank()) {
                            pluginFirstErrorByAddonId[completion.addonId] = completion.error
                        }

                        _uiState.update { current ->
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
                                        group.copy(
                                            streams = mergedStreams,
                                            isLoading = stillLoading,
                                            error = finalError,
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
                                    parentMetaId = parentMetaId,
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
                        updateAutoPlayAfterStreamsChanged()
                    }

                }
            }

            for (availabilityJob in debridAvailabilityJobs) {
                availabilityJob.join()
            }

            launch {
                DirectDebridStreamPreparer.prepare(
                    streams = _uiState.value.groups
                        .filter { it.addonId in installedAddonIds }
                        .flatMap { it.streams },
                    season = season,
                    episode = episode,
                    playerSettings = playerSettings,
                    installedAddonNames = installedAddonNames,
                ) { original, prepared ->
                    _uiState.update { current ->
                        current.copy(
                            groups = DirectDebridStreamPreparer.replacePreparedStream(
                                groups = current.groups,
                                original = original,
                                prepared = prepared,
                                eligibleGroupIds = installedAddonIds,
                            ),
                        )
                    }
                    updateAutoPlayAfterStreamsChanged()
                }
            }

            if (isDirectAutoPlayFlow && !autoSelectTriggered) {
                settleAutoPlay(evaluateAutoPlay())
            }
            timeoutJob?.cancel()

            val meta = MetaDetailsRepository.getActiveMeta(parentMetaId ?: videoId)
            EpisodeStreamPrefetcher.prefetchNextEpisodes(
                currentType = type,
                currentVideoId = videoId,
                parentMetaId = parentMetaId,
                currentSeason = season,
                currentEpisode = episode,
                metaVideos = meta?.videos.orEmpty(),
                fallbackTitle = title,
            )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                log.w(t) { "Stream lookup stopped for request=$requestToken" }
            } finally {
                _uiState.update { current ->
                    if (current.requestToken == requestToken) current.settleInterruptedProviderLoads() else current
                }
            }
        }
    }

    fun selectFilter(addonId: String?) {
        _uiState.update { it.copy(selectedFilter = addonId) }
    }

    fun consumeAutoPlay() {
        activeRequestKey = null
        _uiState.update {
            it.copy(
                autoPlayStream = null,
                autoPlayCandidates = emptyList(),
                isDirectAutoPlayFlow = false,
                showDirectAutoPlayOverlay = false,
            )
        }
    }

    fun skipAutoPlayStream(stream: StreamItem): Boolean {
        var hasNext = false
        _uiState.update { current ->
            val failedIndex = current.autoPlayCandidates.indexOf(stream)
            val remaining = if (failedIndex >= 0) {
                current.autoPlayCandidates.drop(failedIndex + 1)
            } else {
                current.autoPlayCandidates.drop(1)
            }
            hasNext = remaining.isNotEmpty()
            current.copy(
                autoPlayStream = remaining.firstOrNull(),
                autoPlayCandidates = remaining,
                isDirectAutoPlayFlow = remaining.isNotEmpty(),
                showDirectAutoPlayOverlay = remaining.isNotEmpty(),
                overlayMessage = null,
            )
        }
        return hasNext
    }

    fun cancelLoading() {
        lastLoad = null
        PluginRepository.setLocalPluginSearchPaused(true)
        activeJob?.cancel()
        activeJob = null
        _uiState.update { current ->
            if (!current.isAnyLoading && current.groups.none { it.isLoading }) {
                current
            } else {
                val updatedGroups = current.groups.map { group ->
                    if (group.isLoading) group.copy(isLoading = false) else group
                }
                current.copy(
                    groups = updatedGroups,
                    isAnyLoading = false,
                    emptyStateReason = if (updatedGroups.isEmpty()) {
                        current.emptyStateReason
                    } else {
                        updatedGroups.toEmptyStateReason(anyLoading = false)
                    },
                )
            }
        }
    }

    fun clear() {
        lastLoad = null
        PluginRepository.setLocalPluginSearchPaused(true)
        activeJob?.cancel()
        activeJob = null
        activeRequestKey = null
        _uiState.value = StreamsUiState()
    }

    fun setOverlayVisible(visible: Boolean, message: String? = null) {
        _uiState.update { it.copy(showDirectAutoPlayOverlay = visible, overlayMessage = message) }
    }
}

/** Runs [attempt]; when it fails (timeout / network error), waits briefly and tries once more. */
private suspend fun <T> retryProviderOnce(attempt: suspend () -> Result<T>): Result<T> {
    val first = attempt()
    if (first.isSuccess) return first
    kotlinx.coroutines.delay(1_200L)
    val second = attempt()
    return if (second.isSuccess) second else first
}
