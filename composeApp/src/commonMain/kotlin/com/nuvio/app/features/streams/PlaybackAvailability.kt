package com.nuvio.app.features.streams

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.plugins.PluginsUiState
import com.nuvio.app.features.plugins.supportsAnimeRoute

internal fun AddonManifest.supportsStream(
    type: String,
    videoId: String,
    animeIsSeries: Boolean? = null,
): Boolean {
    val requestedCategory = normalizeStreamRequestType(type)
    val acceptedCategories = if (requestedCategory == "anime") {
        // Only Anime-native routes are safe when the title shape is unknown.
        // Continue Watching knows whether it is an episode or a film, so it
        // can opt in to the matching TV/movie crossover explicitly.
        when (animeIsSeries) {
            true -> setOf("anime", "tv")
            false -> setOf("anime", "movie")
            null -> setOf("anime")
        }
    } else {
        setOf(requestedCategory)
    }
    // Availability has no metadata crosswalk yet, so check declared capabilities here.
    // Stream loading applies idPrefixes and the exact media/episode IDs before requesting.
    return resources.any { resource ->
        resource.name == "stream" && resource.types.any { normalizeStreamRequestType(it) in acceptedCategories }
    }
}

internal fun hasCompatiblePlaybackSource(
    addons: List<ManagedAddon>,
    plugins: PluginsUiState,
    type: String,
    videoId: String,
    animeIsSeries: Boolean? = null,
): Boolean = addons.any { it.enabled && it.manifest?.supportsStream(type, videoId, animeIsSeries) == true } ||
    (plugins.pluginsEnabled && plugins.scrapers.any { scraper ->
        scraper.enabled && if (type.equals("anime", ignoreCase = true)) {
            scraper.supportsAnimeRoute(isSeries = true) || scraper.supportsAnimeRoute(isSeries = false)
        } else {
            scraper.supportsType(type)
        }
    })

internal class PlaybackAvailability(
    private val addons: List<ManagedAddon>,
    private val plugins: PluginsUiState,
) {
    fun canStream(type: String, videoId: String, animeIsSeries: Boolean? = null): Boolean =
        hasCompatiblePlaybackSource(addons, plugins, type, videoId, animeIsSeries) ||
            MetaDetailsRepository.findEmbeddedStreams(videoId).isNotEmpty()

    fun canPlay(
        type: String,
        videoId: String,
        parentMetaId: String,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
    ): Boolean = canStream(
        type = type,
        videoId = videoId,
        animeIsSeries = if (normalizeStreamRequestType(type) == "anime") {
            seasonNumber != null || episodeNumber != null
        } else {
            null
        },
    ) || DownloadsRepository.findPlayableDownload(
        parentMetaId = parentMetaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        videoId = videoId,
    ) != null

    companion object {
        fun current(): PlaybackAvailability = PlaybackAvailability(
            addons = AddonRepository.uiState.value.addons,
            plugins = if (AppFeaturePolicy.pluginsEnabled) {
                PluginRepository.uiState.value
            } else {
                PluginsUiState(pluginsEnabled = false)
            },
        )
    }
}

@Composable
internal fun rememberPlaybackAvailability(): PlaybackAvailability {
    val addons by remember {
        AddonRepository.initialize()
        AddonRepository.uiState
    }.collectAsStateWithLifecycle()
    val plugins = if (AppFeaturePolicy.pluginsEnabled) {
        val state by remember {
            PluginRepository.initialize()
            PluginRepository.uiState
        }.collectAsStateWithLifecycle()
        state
    } else {
        PluginsUiState(pluginsEnabled = false)
    }
    val downloads by remember {
        DownloadsRepository.ensureLoaded()
        DownloadsRepository.uiState
    }.collectAsStateWithLifecycle()
    return remember(addons, plugins, downloads) {
        PlaybackAvailability(addons.addons, plugins)
    }
}
