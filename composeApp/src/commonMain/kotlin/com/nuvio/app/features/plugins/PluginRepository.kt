package com.nuvio.app.features.plugins

import kotlinx.coroutines.flow.StateFlow

expect object PluginRepository {
    val uiState: StateFlow<PluginsUiState>

    fun initialize()

    fun onProfileChanged(profileId: Int)

    fun clearLocalState()

    suspend fun pullFromServer(profileId: Int)

    suspend fun addRepository(rawUrl: String): AddPluginRepositoryResult

    fun removeRepository(manifestUrl: String)

    fun refreshAll()

    fun refreshRepository(manifestUrl: String, pushAfterRefresh: Boolean = false)

    fun toggleScraper(scraperId: String, enabled: Boolean)

    fun setPluginsEnabled(enabled: Boolean)

    fun setGroupStreamsByRepository(enabled: Boolean)

    fun setLocalPluginSearchPaused(paused: Boolean)

    fun getEnabledScrapersForType(type: String): List<PluginScraper>

    /** Anime series can use anime-specific or TV routes; anime films can also use movie routes. */
    fun getEnabledScrapersForAnime(isSeries: Boolean): List<PluginScraper>

    suspend fun testScraper(scraperId: String): Result<List<PluginRuntimeResult>>

    suspend fun executeScraper(
        scraper: PluginScraper,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        animeEpisodeNumber: Int? = null,
        animeTitle: String? = null,
        animeSeasonEpisodeNumber: Int? = null,
        animeMalId: Int? = null,
        animeEpisodeMalId: Int? = null,
        animeEntryEpisodeNumber: Int? = null,
        animeTitleAliases: List<String> = emptyList(),
        /** The title's own TMDB/IMDb id, used when an anime id can't be mapped to TMDB in time. */
        knownMediaLookupId: String? = null,
    ): Result<List<PluginRuntimeResult>>
}
