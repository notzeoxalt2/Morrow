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
import com.nuvio.app.features.plugins.singleEntryAnimeCoordinate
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
import kotlinx.coroutines.flow.first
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
    /** Provider groups allowed to run; everything else waits for its section's "Load more". */
    private val releasedProviderIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    /** Ranked provider order per section ("movies" / "anime") with each group's scraper count. */
    @kotlin.concurrent.Volatile private var sectionOrder: Map<String, List<Pair<String, Int>>> = emptyMap()
    @kotlin.concurrent.Volatile private var primarySection: String = "movies"
    private var secondaryStartJob: Job? = null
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
            "::providers=${pluginUiState.scrapers.map { it.id to it.enabled }.hashCode()}"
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

        // Shown at once on refresh too, so the list never goes blank while providers reload.
        val prefillSessionStreams = StreamSessionCache.get(
            type = type,
            videoId = videoId,
            season = season,
            episode = episode,
            parentMetaId = parentMetaId,
            sourceScope = streamCacheScope,
        )
        val cachedSessionStreams = if (!forceRefresh) prefillSessionStreams else null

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
            else PluginRepository.getEnabledScrapersForType(effectiveType).withCartoonSites(
                isCartoon = meta?.genres.isAnimationGenre(),
            )
        } else {
            emptyList()
        }
        val existingAnimeProviderId = animeProviderLookupId(meta, fallbackMediaLookupId)
        val pluginProviderGroups = pluginScrapers.toPluginProviderGroups(
            repositories = pluginUiState.repositories,
            groupByRepository = false,
        ).prioritizeStreamLookups(animeFirst = isAnime)
            .cartoonProvidersFirst(isCartoon = !isAnime && meta?.genres.isAnimationGenre())

        val offlineAnimeGroups = emptyList<AddonStreamGroup>()
        // Two sections, each loading its best 12 providers at a time. Running every provider at once
        // starved the slower half (they came back empty). The title's own section starts at once;
        // for movies the anime section follows a few seconds later, for anime the movie section
        // waits until it's opened.
        val isCartoonTitle = !isAnime && meta?.genres.isAnimationGenre()
        val providerSectionById = pluginProviderGroups.associate { group ->
            // Cartoon sites ship as anime providers; for a cartoon they belong in the first batch,
            // not the anime section that starts later.
            val cartoonForCartoon = isCartoonTitle && group.scrapers.any { it.isCartoonCapable() }
            group.addonId to if (!cartoonForCartoon && group.scrapers.any { it.isAnimeProvider() }) "anime" else "movies"
        }
        sectionOrder = pluginProviderGroups
            .groupBy { providerSectionById.getValue(it.addonId) }
            .mapValues { (_, groups) -> groups.hindiBatches().map { it.addonId to it.scrapers.size.coerceAtLeast(1) } }
        primarySection = if (isAnime) "anime" else "movies"
        val firstRelease = nextBatch(primarySection, emptySet())
        val deferredAtStart = pluginProviderGroups.map { it.addonId }.toSet() - firstRelease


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
        } + pluginProviderGroups.map { group ->
            group.toLoadingStreamGroup().copy(isLoading = group.addonId !in deferredAtStart)
        } + offlineAnimeGroups).distinctBy { it.addonId }
        val initialGroups = StreamAutoPlaySelector.orderAddonStreams(allPlaceholders, installedAddonOrder)
        val cachedById = prefillSessionStreams?.associateBy { it.addonId }.orEmpty()
        // Reopening a title: providers that already found streams this session aren't asked
        // again (instant); only empty/failed ones search again. The refresh button asks everyone.
        val reusedProviderIds: Set<String> = if (forceRefresh) emptySet() else cachedSessionStreams.orEmpty()
            .filter { it.streams.isNotEmpty() && it.error == null }
            .map { it.addonId }
            .toSet()
        // Groups that will search again start from their cached streams; the first fresh result
        // replaces them instead of being appended (no duplicates).
        val replaceOnFirstResult = cachedById.filterValues { it.streams.isNotEmpty() }.keys
            .minus(reusedProviderIds)
            .toMutableSet()
        val populatedInitialGroups = initialGroups.map { group ->
            val cached = cachedById[group.addonId]
            if (cached != null && cached.streams.isNotEmpty()) {
                group.copy(streams = cached.streams)
            } else group
        }
        val isInitiallyLoading = populatedInitialGroups.any { it.isLoading }
        releasedProviderIds.value = firstRelease
        secondaryStartJob?.cancel()
        if (isAnime && sectionOrder["movies"].orEmpty().isNotEmpty()) {
            // Anime titles: movie sites often carry anime too, so their best 12 follow once the anime
            // batch settles (or a few seconds in). Movie titles never auto-run anime providers:
            // they almost never have results there ("Load anime providers" runs them on demand).
            secondaryStartJob = scope.launch {
                withTimeoutOrNull(SECONDARY_SECTION_DELAY_MS) {
                    _uiState.first { state ->
                        state.requestToken == requestToken && state.groups
                            .filter { providerSectionById[it.addonId] == "anime" }
                            .none { it.isLoading }
                    }
                }
                if (_uiState.value.requestToken == requestToken) startSectionIfIdle("movies")
            }
        }
        _uiState.value = StreamsUiState(
            requestToken = requestToken,
            deferredProviderIds = deferredAtStart,
            providerSections = providerSectionById,
            selectedFilter = if (isAnime) "category:anime" else null,
            isCartoonTitle = !isAnime && meta?.genres.isAnimationGenre(),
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
                            isComplete = !anyLoading && current.deferredProviderIds.isEmpty(),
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
                maybeAutoLoadMore()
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
            // Long single-entry anime (Naruto, One Piece, Bleach, Conan…): TMDB splits one AniList
            // entry into seasons, and the season crosswalk often has no exact hit for later seasons
            // (it uses TVDB seasons). Fall back to counting TMDB episodes straight through.
            val singleEntryFallback = if (isAnime && (season ?: 0) > 1) {
                async {
                    resolveOptionalStreamMetadata(
                        label = "single-entry mapping S${season ?: 1}E${episode ?: 1}",
                        timeoutMillis = ANIME_MAPPING_LOOKUP_TIMEOUT_MS,
                    ) {
                        singleEntryAnimeCoordinate(
                            meta = meta,
                            season = season,
                            episode = episode,
                            aniListId = animeProviderAniListId?.await()
                                ?: AnimeMetadataService.resolveAniListId(meta, metaTitle, fallbackMediaLookupId),
                            title = metaTitle,
                        )
                    }
                }
            } else null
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
                        ) ?: singleEntryFallback?.await()?.episode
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
                            ?: singleEntryFallback?.await()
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
                        if (providerGroup.addonId !in releasedProviderIds.value) {
                            releasedProviderIds.first { providerGroup.addonId in it }
                        }
                        if (providerGroup.addonId in reusedProviderIds) {
                            publishCompletion(
                                StreamLoadCompletion.PluginScraper(providerGroup.addonId, emptyList(), null),
                            )
                            return@launch
                        }
                        val timingStart = kotlin.time.TimeSource.Monotonic.markNow()
                        var timingQueuedMs = -1L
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
                                  retryProviderOnce(
                                    // First call of a provider since the app started that finds nothing
                                    // is often a cold-start miss (script engine/DNS/cookies warming up),
                                    // so try once more; later empty answers are trusted.
                                    retryWhenEmpty = ColdStartProviders.firstCall(scraper.id),
                                    isEmpty = { it.matched.isEmpty() },
                                  ) {
                                    pluginSemaphore.withPermit {
                                        if (timingQueuedMs < 0) timingQueuedMs = timingStart.elapsedNow().inWholeMilliseconds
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
                        if (completion is StreamLoadCompletion.PluginScraper) {
                            val total = timingStart.elapsedNow().inWholeMilliseconds
                            log.i {
                                "ProviderTiming ${scraper.name}: sinceTap=${lastLoad?.startedAtMark?.elapsedNow()?.inWholeMilliseconds}ms total=${total}ms queued=${timingQueuedMs}ms " +
                                    "streams=${completion.streams.size} error=${completion.error?.take(60)}"
                            }
                        }
                        publishCompletion(completion)
                        // Per-device score: providers that keep finding nothing here move back.
                        if (completion is StreamLoadCompletion.PluginScraper) {
                            val err = completion.error
                            val mappingIssue = err != null && (err == PLUGIN_ANIME_EPISODE_FORMAT_UNVERIFIED ||
                                err == PLUGIN_VERIFIED_ANIME_MAPPING_REQUIRED || err.startsWith("Could not match") ||
                                err.contains("absolute episode", ignoreCase = true))
                            if (!mappingIssue) {
                                ProviderHealth.record(
                                    providerKey = scraper.id.substringAfterLast(':').lowercase(),
                                    titleKey = "$videoId:${season ?: 0}:${episode ?: 0}",
                                    found = completion.streams.isNotEmpty(),
                                    error = err,
                                )
                            }
                        }
                    }
                }
            }

            var receivedCompletions = 0
            while (receivedCompletions < totalTasks) {
                val completion = withTimeoutOrNull(PROVIDER_COMPLETION_IDLE_TIMEOUT_MS) {
                    completions.receive()
                }
                if (completion == null && _uiState.value.deferredProviderIds.isNotEmpty()) {
                    // Remaining work is providers waiting for "Load more": keep waiting for them
                    // instead of cancelling (that made Load more do nothing after ~50 s).
                    continue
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
                                        val base = if (completion.streams.isNotEmpty() &&
                                            replaceOnFirstResult.remove(completion.addonId)
                                        ) emptyList() else group.streams
                                        val mergedStreams = if (completion.streams.isEmpty()) {
                                            group.streams
                                        } else {
                                            (base + completion.streams).sortedForGroupedDisplay()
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
                                    isComplete = !anyLoading && current.deferredProviderIds.isEmpty(),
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
                        maybeAutoLoadMore()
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
        when (addonId) {
            // Opening a tab shows it; anime providers for movie titles start only from their button.
            "category:movies-series" -> startSectionIfIdle("movies")
        }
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

    /** Next up-to-12 scrapers (whole provider groups) of [section] that haven't been released. */
    private fun nextBatch(section: String, released: Set<String>): Set<String> {
        val batch = mutableSetOf<String>()
        var count = 0
        for ((id, scrapers) in sectionOrder[section].orEmpty()) {
            if (id in released) continue
            if (count > 0 && count + scrapers > PROVIDER_BATCH_SIZE) break
            batch += id
            count += scrapers
        }
        return batch
    }

    /** Section shown now: the selected Movies/Anime chip, otherwise the title's own section. */
    private fun activeSection(state: StreamsUiState = _uiState.value): String = when (state.selectedFilter) {
        "category:anime" -> "anime"
        "category:movies-series" -> "movies"
        else -> primarySection
    }

    /** Providers of [section] still waiting for "Load more". */
    fun deferredCount(section: String, state: StreamsUiState = _uiState.value): Int =
        state.deferredProviderIds.count { state.providerSections[it] == section }

    /** Start [section]'s first batch if none of its providers has run yet (opening its tab). */
    private fun startSectionIfIdle(section: String) {
        val released = releasedProviderIds.value
        val ids = sectionOrder[section].orEmpty().map { it.first }
        if (ids.isEmpty() || ids.any { it in released }) return
        loadMoreProviders(section)
    }

    /** Start the next 12 providers of the shown section (or [section]). One batch at a time per section. */
    fun loadMoreProviders(section: String? = null) {
        val state = _uiState.value
        val target = section ?: activeSection(state)
        val sectionRunning = state.groups.any { state.providerSections[it.addonId] == target && it.isLoading }
        if (section == null && sectionRunning) return
        val next = nextBatch(target, releasedProviderIds.value)
        if (next.isEmpty()) return
        _uiState.update { current ->
            current.copy(
                groups = current.groups.map { group ->
                    if (group.addonId in next) group.copy(isLoading = true) else group
                },
                deferredProviderIds = current.deferredProviderIds - next,
                isAnyLoading = true,
                emptyStateReason = null,
            )
        }
        releasedProviderIds.value = releasedProviderIds.value + next
    }

    /** When the shown section settles with almost nothing, start its next batch by itself. */
    internal fun maybeAutoLoadMore() {
        val state = _uiState.value
        val section = activeSection(state)
        val sectionGroups = state.groups.filter { state.providerSections[it.addonId] == section }
        if (sectionGroups.any { it.isLoading } || deferredCount(section, state) == 0) return
        if (sectionGroups.sumOf { it.streams.size } < AUTO_LOAD_MORE_BELOW_STREAMS) loadMoreProviders(section)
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
private suspend fun <T> retryProviderOnce(
    retryWhenEmpty: Boolean = false,
    isEmpty: (T) -> Boolean = { false },
    attempt: suspend () -> Result<T>,
): Result<T> {
    val first = attempt()
    val firstValue = first.getOrNull()
    if (firstValue != null && !(retryWhenEmpty && isEmpty(firstValue))) return first
    kotlinx.coroutines.delay(1_200L)
    val second = attempt()
    val secondValue = second.getOrNull() ?: return first
    return if (firstValue != null && isEmpty(secondValue)) first else second
}

/** Remembers which providers already ran once in this app session. */
private object ColdStartProviders {
    private val seen = kotlinx.atomicfu.atomic(emptySet<String>())
    fun firstCall(id: String): Boolean {
        while (true) {
            val current = seen.value
            if (id in current) return false
            if (seen.compareAndSet(current, current + id)) return true
        }
    }
}

/** Providers started per batch on the streams screen ("Load more providers" starts the next). */
internal const val PROVIDER_BATCH_SIZE = 12
private const val AUTO_LOAD_MORE_BELOW_STREAMS = 5
private const val SECONDARY_SECTION_DELAY_MS = 3_000L
