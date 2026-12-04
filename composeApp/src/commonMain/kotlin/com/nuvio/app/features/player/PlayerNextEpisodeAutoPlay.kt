package com.nuvio.app.features.player

import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.nuvio.app.features.streams.StreamsUiState


internal fun CoroutineScope.launchPlayerNextEpisodeAutoPlay(
    previousJob: Job?,
    nextEpisodeInfo: NextEpisodeInfo?,
    allEpisodes: List<MetaVideo>,
    parentMetaId: String,
    parentMetaType: String,
    contentType: String?,
    title: String? = null,
    settings: PlayerSettingsUiState,
    currentStreamBingeGroup: String?,
    currentProviderId: String? = null,
    currentProviderName: String = "",
    currentStreamLabel: String = "",
    skipCountdown: Boolean = false,
    onDownloadedEpisodeSelected: (DownloadItem, MetaVideo) -> Unit,
    onEpisodeStreamSelected: (StreamItem, MetaVideo) -> Unit,
    onManualSelectionRequired: (MetaVideo) -> Unit,
    onSearchingChanged: (Boolean) -> Unit,
    onSourceNameChanged: (String?) -> Unit,
    onCountdownChanged: (Int?) -> Unit,
    onNextEpisodeCardVisibleChanged: (Boolean) -> Unit,
): Job? {
    val nextVideoId = nextEpisodeInfo?.videoId ?: return null
    val nextVideo = allEpisodes.firstOrNull { video -> video.id == nextVideoId } ?: return null
    if (nextEpisodeInfo.hasAired != true) return null

    val downloadedNextEpisode = DownloadsRepository.findPlayableDownload(
        parentMetaId = parentMetaId,
        seasonNumber = nextVideo.season,
        episodeNumber = nextVideo.episode,
        videoId = nextVideo.id,
    )
    if (downloadedNextEpisode != null) {
        onDownloadedEpisodeSelected(downloadedNextEpisode, nextVideo)
        return null
    }

    previousJob?.cancel()
    onSearchingChanged(true)
    onSourceNameChanged(null)
    onCountdownChanged(null)

    val sourcePreference = NextEpisodeSourcePreference(currentProviderId, currentProviderName, currentStreamLabel, currentStreamBingeGroup)
    val keepCurrentServer = sourcePreference.hasIdentity
    val type = contentType ?: parentMetaType
    val shouldAutoSelectInManualMode =
        settings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL &&
            (
                keepCurrentServer || settings.streamAutoPlayNextEpisodeEnabled ||
                    settings.streamAutoPlayPreferBingeGroup
                )

    val bingeGroupOnlyManualMode =
        shouldAutoSelectInManualMode &&
            (!settings.streamAutoPlayNextEpisodeEnabled ||
                !settings.streamAutoPlayNextEpisodeFallbackEnabled) &&
            settings.streamAutoPlayPreferBingeGroup

    val effectiveMode = if (shouldAutoSelectInManualMode) {
        StreamAutoPlayMode.FIRST_STREAM
    } else {
        settings.streamAutoPlayMode
    }
    val effectiveSource = if (shouldAutoSelectInManualMode) {
        StreamAutoPlaySource.ALL_SOURCES
    } else {
        settings.streamAutoPlaySource
    }
    val effectiveSelectedAddons = if (shouldAutoSelectInManualMode) {
        emptySet()
    } else {
        settings.streamAutoPlaySelectedAddons
    }
    val effectiveSelectedPlugins = if (shouldAutoSelectInManualMode) {
        emptySet()
    } else {
        settings.streamAutoPlaySelectedPlugins
    }
    val effectiveRegex = if (shouldAutoSelectInManualMode) {
        ""
    } else {
        settings.streamAutoPlayRegex
    }
    val preferredBingeGroup = if (settings.streamAutoPlayPreferBingeGroup) {
        currentStreamBingeGroup
    } else {
        null
    }

    return launch {
        PlayerStreamsRepository.loadEpisodeStreams(
            type = type,
            videoId = nextVideo.id,
            season = nextVideo.season,
            episode = nextVideo.episode,
            title = title,
            preferredProviderId = sourcePreference.providerId?.takeIf { keepCurrentServer },
        )

        val installedAddonNames = AddonRepository.uiState.value.addons
            .enabledAddons()
            .map { it.displayTitle }
            .toSet()
        val debridSettings = DebridSettingsRepository.snapshot()

        val timeoutSeconds = settings.streamAutoPlayTimeoutSeconds
        var autoSelectTriggered = false
        var selectedStream: StreamItem? = null
        val autoSelectSettled = CompletableDeferred<Unit>()

        fun settleAutoSelect() {
            if (!autoSelectSettled.isCompleted) {
                autoSelectSettled.complete(Unit)
            }
        }

        fun selectStream(stream: StreamItem) {
            autoSelectTriggered = true
            selectedStream = stream
            settleAutoSelect()
        }

        fun finishWithoutSelection() {
            autoSelectTriggered = true
            settleAutoSelect()
        }

        fun trySelectStream(streams: List<StreamItem>): StreamItem? =
            StreamAutoPlaySelector.selectAutoPlayStream(
                streams = if (keepCurrentServer) sourcePreference.matches(streams) else streams,
                mode = if (keepCurrentServer) StreamAutoPlayMode.FIRST_STREAM else effectiveMode,
                regexPattern = if (keepCurrentServer) "" else effectiveRegex,
                source = if (keepCurrentServer) StreamAutoPlaySource.ALL_SOURCES else effectiveSource,
                installedAddonNames = installedAddonNames,
                selectedAddons = if (keepCurrentServer) emptySet() else effectiveSelectedAddons,
                selectedPlugins = if (keepCurrentServer) emptySet() else effectiveSelectedPlugins,
                preferredBingeGroup = preferredBingeGroup,
                preferBingeGroupInSelection = settings.streamAutoPlayPreferBingeGroup,
                bingeGroupOnly = !keepCurrentServer && bingeGroupOnlyManualMode,
                debridEnabled = debridSettings.canResolvePlayableLinks,
                activeResolverProviderId = debridSettings.activeResolverProviderId,
            )

        fun tryBingeGroupOnly(streams: List<StreamItem>): StreamItem? {
            if (keepCurrentServer) return trySelectStream(streams)
            if (preferredBingeGroup == null || !settings.streamAutoPlayPreferBingeGroup) return null
            return StreamAutoPlaySelector.selectAutoPlayStream(
                streams = streams,
                mode = effectiveMode,
                regexPattern = effectiveRegex,
                source = effectiveSource,
                installedAddonNames = installedAddonNames,
                selectedAddons = effectiveSelectedAddons,
                selectedPlugins = effectiveSelectedPlugins,
                preferredBingeGroup = preferredBingeGroup,
                preferBingeGroupInSelection = true,
                bingeGroupOnly = true,
                debridEnabled = debridSettings.canResolvePlayableLinks,
                activeResolverProviderId = debridSettings.activeResolverProviderId,
            )
        }

        // Same provider first; once it has answered without this episode,
        // take the best stream from any provider instead of waiting for every provider to finish.
        fun sameProviderSettled(state: StreamsUiState): Boolean {
            val own = state.groups.filter(sourcePreference::isProviderGroup)
            // No time limit: the viewer's provider gets to answer. Only fall back once it has
            // finished without this episode (or every provider is done).
            return (own.isNotEmpty() && own.none { it.isLoading }) || !state.isAnyLoading
        }

        fun selectAnyProvider(streams: List<StreamItem>): StreamItem? =
            StreamAutoPlaySelector.selectAutoPlayStream(
                streams = rankFallbackStreams(streams, currentStreamLabel),
                mode = StreamAutoPlayMode.FIRST_STREAM,
                regexPattern = "",
                source = StreamAutoPlaySource.ALL_SOURCES,
                installedAddonNames = installedAddonNames,
                selectedAddons = emptySet(),
                selectedPlugins = emptySet(),
                preferredBingeGroup = preferredBingeGroup,
                preferBingeGroupInSelection = settings.streamAutoPlayPreferBingeGroup,
                bingeGroupOnly = false,
                debridEnabled = debridSettings.canResolvePlayableLinks,
                activeResolverProviderId = debridSettings.activeResolverProviderId,
            )

        fun selectWithFallback(streams: List<StreamItem>): StreamItem? =
            trySelectStream(streams) ?: if (
                keepCurrentServer && sameProviderSettled(PlayerStreamsRepository.episodeStreamsState.value)
            ) selectAnyProvider(streams) else null

        val selectionCoordinator = NextEpisodeStreamSelectionCoordinator(
            selectAfterDelay = ::selectWithFallback,
            selectPreferred = { streams -> tryBingeGroupOnly(streams) ?: if (keepCurrentServer) selectWithFallback(streams) else null },
        )

        fun applySelectionDecision(decision: NextEpisodeStreamSelectionDecision) {
            if (autoSelectTriggered) return
            when (decision) {
                is NextEpisodeStreamSelectionDecision.Selected -> selectStream(decision.stream)
                NextEpisodeStreamSelectionDecision.ManualSelection -> finishWithoutSelection()
                NextEpisodeStreamSelectionDecision.Waiting -> Unit
            }
        }

        val innerJob = launch {
            PlayerStreamsRepository.episodeStreamsState.collectLatest { state ->
                applySelectionDecision(selectionCoordinator.onStreamsChanged(state))
            }
        }


        val timeoutMs = timeoutSeconds * 1_000L
        val isBoundedTimeout = timeoutSeconds in 1..30

        if (isBoundedTimeout) {
            awaitNextEpisodeSelectionWindow(autoSelectSettled, timeoutMs)
        }
        applySelectionDecision(
            selectionCoordinator.onSelectionDelayElapsed(PlayerStreamsRepository.episodeStreamsState.value),
        )
        val completed = withTimeoutOrNull(NEXT_EPISODE_HARD_TIMEOUT_MS) { autoSelectSettled.await() }
        innerJob.cancel()
        if (completed == null && !autoSelectTriggered) {
            val allStreams = PlayerStreamsRepository.episodeStreamsState.value.groups.flatMap { it.streams }
            selectWithFallback(allStreams)?.let(::selectStream) ?: finishWithoutSelection()
        }

        onSearchingChanged(false)
        val selected = selectedStream
        if (selected != null) {
            onSourceNameChanged(selected.addonName)
            if (!keepCurrentServer && !skipCountdown) {
                for (i in 3 downTo 1) {
                    onCountdownChanged(i)
                    delay(1000)
                }
            }
            onEpisodeStreamSelected(selected, nextVideo)
            onNextEpisodeCardVisibleChanged(false)
            onCountdownChanged(null)
            onSourceNameChanged(null)
        } else {
            onManualSelectionRequired(nextVideo)
            onNextEpisodeCardVisibleChanged(false)
        }
    }
}

private val fallbackLanguageWords = Regex(
    """\b(hindi|english|tamil|telugu|malayalam|bengali|japanese|korean|dual|multi|dub|sub)\b""",
    RegexOption.IGNORE_CASE,
)
private val fallbackQualityRegex = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)

/**
 * Fallback order when the current provider has no copy of the next episode: same audio language
 * first (a Hindi stream stays Hindi), then the quality closest to what was playing (never a drop
 * while an equal or better copy exists).
 */
private fun rankFallbackStreams(streams: List<StreamItem>, currentLabel: String): List<StreamItem> {
    val currentLanguages = fallbackLanguageWords.findAll(currentLabel).map { it.value.lowercase() }.toSet()
    val currentQuality = fallbackQualityRegex.find(currentLabel)?.groupValues?.get(1)?.toIntOrNull() ?: 1080
    fun quality(stream: StreamItem): Int =
        fallbackQualityRegex.find("${stream.streamLabel} ${stream.name.orEmpty()} ${stream.title.orEmpty()}")
            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
    return streams.sortedWith(
        compareBy<StreamItem>(
            { stream ->
                if (currentLanguages.isEmpty()) 0 else {
                    val langs = fallbackLanguageWords.findAll("${stream.streamLabel} ${stream.name.orEmpty()} ${stream.title.orEmpty()}")
                        .map { it.value.lowercase() }.toSet()
                    if (langs.intersect(currentLanguages).isNotEmpty()) 0 else 1
                }
            },
            { stream ->
                val q = quality(stream)
                when {
                    q <= 0 -> 500
                    q < currentQuality -> 1000 + (currentQuality - q)
                    else -> q - currentQuality
                }
            },
        ),
    )
}
