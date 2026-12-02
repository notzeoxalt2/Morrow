package com.nuvio.app.features.plugins

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PluginScraperTypeSupportTest {
    private fun scraper(
        name: String,
        id: String,
        repositoryUrl: String,
        supportedTypes: List<String>,
    ) = PluginScraper(
        id = id,
        repositoryUrl = repositoryUrl,
        name = name,
        description = "test",
        version = "1",
        filename = "$id.js",
        supportedTypes = supportedTypes,
        enabled = true,
        manifestEnabled = true,
        code = "",
    )

    @Test
    fun movieAndTvScrapersDoNotAutomaticallyRunForAnime() {
        val movieProvider = scraper(
            name = "DahmerMovies",
            id = "dahmermovies",
            repositoryUrl = "https://example.com/movies/manifest.json",
            supportedTypes = listOf("movie", "tv"),
        )

        assertFalse(movieProvider.supportsType("anime"))
        assertTrue(movieProvider.supportsType("tv"))
        assertTrue(movieProvider.supportsType("movie"))
    }

    @Test
    fun manifestTypeAliasesNormalizeAcrossCommonLegacySpellings() {
        val tvAliases = listOf("series", "show", "Shows", "TV Show", "tv_series", "tv-series")
        val movieAliases = listOf("movies", "film", "Films", "feature film", "feature_films")

        tvAliases.forEach { type ->
            assertTrue(scraper("TV", "provider-$type", "https://example.com/manifest.json", listOf(type)).supportsType("tv"), type)
        }
        movieAliases.forEach { type ->
            assertTrue(scraper("Movie", "provider-$type", "https://example.com/manifest.json", listOf(type)).supportsType("movie"), type)
        }
        assertTrue(scraper("Anime", "anime", "https://example.com/manifest.json", listOf(" Anime ")).supportsType("anime"))
    }

    @Test
    fun animeSearchDoesNotPullEveryGenericSeriesOrFilmProviderIntoTheAnimeTab() {
        val tvProvider = scraper(
            name = "General TV catalog",
            id = "general-tv",
            repositoryUrl = "https://example.com/manifest.json",
            supportedTypes = listOf("tv"),
        )
        val movieProvider = scraper(
            name = "General film catalog",
            id = "general-movie",
            repositoryUrl = "https://example.com/manifest.json",
            supportedTypes = listOf("movie"),
        )
        val animeProviderWithLegacyRoute = scraper(
            name = "Miruro",
            id = "miruro",
            repositoryUrl = "https://example.com/manifest.json",
            supportedTypes = listOf("tv"),
        )

        // Movie/TV providers also run for anime on their declared route (often 4K sources).
        assertTrue(tvProvider.supportsAnimeRoute(isSeries = true))
        assertFalse(tvProvider.supportsAnimeRoute(isSeries = false))
        assertFalse(movieProvider.supportsAnimeRoute(isSeries = true))
        assertTrue(movieProvider.supportsAnimeRoute(isSeries = false))
        assertTrue(animeProviderWithLegacyRoute.supportsAnimeRoute(isSeries = false))
        assertTrue(animeProviderWithLegacyRoute.animeRequestType(isSeries = true) == "anime")
        assertTrue(tvProvider.animeRequestType(isSeries = true) == "tv")
        assertTrue(movieProvider.animeRequestType(isSeries = false) == "movie")
    }

    @Test
    fun animeProvidersAppearInRequestedOrderWithoutReorderingTheRest() {
        val providers = listOf(
            scraper("Anidap", "anidap", "https://example.com/manifest.json", listOf("anime")),
            scraper("HiAnime", "hianime-site", "https://example.com/manifest.json", listOf("anime")),
            scraper("AnimeSalt", "animesalt", "https://example.com/manifest.json", listOf("anime")),
            scraper("AnimeX", "animex", "https://example.com/manifest.json", listOf("anime")),
        )

        assertEquals(
            listOf("animesalt", "hianime-site", "anidap", "animex"),
            providers.prioritizeAnimeProviderDisplayOrder().map { it.id },
        )
    }

    @Test
    fun explicitlyDeclaredAnimeCrossoverProviderRunsForAnime() {
        val crossoverProvider = scraper(
            name = "Cinema Anime",
            id = "cinema-anime",
            repositoryUrl = "https://example.com/movies/manifest.json",
            supportedTypes = listOf("movie", "tv", "anime"),
        )

        assertTrue(crossoverProvider.supportsType("anime"))
    }

    @Test
    fun animeSpecificProviderIdentityIsRecognizedEvenWithLegacyTvRoute() {
        val legacyAnimeProvider = scraper(
            name = "Miruro",
            id = "miruro",
            repositoryUrl = "https://example.com/manifest.json",
            supportedTypes = listOf("tv"),
        )

        assertTrue(legacyAnimeProvider.supportsType("anime"))
    }

    @Test
    fun newlyListedLegacyAnimeProvidersAreNotDroppedWhenTheirManifestSaysTv() {
        val providerNames = listOf("AniClover", "ani.pm", "Enma", "Kartoonsme", "WatchAnimeWorld")

        providerNames.forEach { providerName ->
            val legacyProvider = scraper(
                name = providerName,
                id = providerName,
                repositoryUrl = "https://example.com/manifest.json",
                supportedTypes = listOf("tv"),
            )

            assertTrue(legacyProvider.supportsType("anime"), providerName)
            assertTrue(legacyProvider.supportsAnimeRoute(isSeries = true), providerName)
            assertEquals("anime", legacyProvider.animeRequestType(isSeries = true), providerName)
        }
    }

    @Test
    fun animeNamedRepositoryDoesNotTurnEveryScraperIntoAnAnimeAdapter() {
        val generalTvProvider = scraper(
            name = "General TV catalog",
            id = "general-tv",
            repositoryUrl = "https://example.com/morrowxanime/manifest.json",
            supportedTypes = listOf("tv"),
        )

        assertFalse(generalTvProvider.isAnimeProvider())
        assertTrue(generalTvProvider.supportsAnimeRoute(isSeries = true))
        assertFalse(generalTvProvider.supportsAnimeRoute(isSeries = false))
        assertEquals("tv", generalTvProvider.animeRequestType(isSeries = true))
    }

    @Test
    fun genericAnimeWordInProviderNameDoesNotChangeItsDeclaredRoute() {
        val generalTvProvider = scraper(
            name = "Anime Movies and TV",
            id = "general-media",
            repositoryUrl = "https://example.com/manifest.json",
            supportedTypes = listOf("tv"),
        )

        assertFalse(generalTvProvider.isAnimeProvider())
        assertTrue(generalTvProvider.supportsAnimeRoute(isSeries = true))
        assertFalse(generalTvProvider.supportsAnimeRoute(isSeries = false))
        assertEquals("tv", generalTvProvider.animeRequestType(isSeries = true))
    }

    @Test
    fun movieAndTvProviderMeowTvDoesNotGetMisclassifiedAsAnime() {
        val meowTv = scraper(
            name = "MeowTV",
            id = "meowtv",
            repositoryUrl = "https://example.com/manifest.json",
            supportedTypes = listOf("movie", "tv"),
        )

        assertFalse(meowTv.isAnimeProvider())
        // Not an anime adapter, but as a movie/TV provider it still runs for anime titles.
        assertTrue(meowTv.supportsAnimeRoute(isSeries = true))
        assertTrue(meowTv.supportsAnimeRoute(isSeries = false))
        assertEquals("tv", meowTv.animeRequestType(isSeries = true))
        assertEquals("movie", meowTv.animeRequestType(isSeries = false))
    }

    @Test
    fun animeRouteKeepsDifferentRepositoriesWithTheSameScraperId() {
        val firstRepository = scraper(
            name = "Anime Source A",
            id = "shared-id",
            repositoryUrl = "https://one.example/manifest.json",
            supportedTypes = listOf("anime"),
        )
        val secondRepository = firstRepository.copy(
            name = "Anime Source B",
            repositoryUrl = "https://two.example/manifest.json",
        )

        val merged = mergeAnimeRouteScrapers(
            animeScrapers = listOf(firstRepository),
            conventionalScrapers = listOf(firstRepository, secondRepository),
            isSeries = true,
        )

        assertEquals(listOf(firstRepository.repositoryUrl, secondRepository.repositoryUrl), merged.map { it.repositoryUrl })
    }

    @Test
    fun animeContextIsPassedToLegacyTvAndMovieRoutesWithSeasonAndEpisodeIds() {
        assertTrue(
            isAnimePluginRequest(
                mediaType = "tv",
                animeEpisodeNumber = 93,
                animeTitle = "Tokyo Revengers",
                animeSeasonEpisodeNumber = 7,
                animeMalId = 142877,
                animeEpisodeMalId = 142877,
            ),
            "Anime metadata must survive the provider's legacy TV route",
        )
        val context = buildPluginAnimeCallContext(
            isAnimeRequest = true,
            numbering = "season-local",
            season = 4,
            episode = 7,
            absoluteEpisode = 93,
            title = "Tokyo Revengers",
            seriesMalId = 142877,
            episodeMalId = 142877,
            mappedAniListId = 127761,
            mappedEnglishTitle = null,
        )

        assertEquals("true", context["animeRequest"])
        assertEquals("season-local", context["animeEpisodeNumbering"])
        assertEquals("4", context["animeSeason"])
        assertEquals("7", context["animeSeasonEpisode"])
        assertEquals("93", context["animeEpisodeAbsolute"])
        assertEquals("7", context["animeEpisode"])
        assertEquals("Tokyo Revengers", context["animeTitle"])
        assertEquals("142877", context["animeMalId"])
        assertEquals("142877", context["animeEpisodeMalId"])
        assertEquals("127761", context["anilistId"])
    }

    @Test
    fun entryContextRetainsBroadcastAndSeasonNumbersSeparately() {
        val context = buildPluginAnimeCallContext(
            isAnimeRequest = true, numbering = "anilist-entry", season = 4, episode = 4,
            absoluteEpisode = 70, title = "Re:ZERO Season 4", seriesMalId = null,
            episodeMalId = 61316, mappedAniListId = 189046, mappedEnglishTitle = null,
            entryEpisode = 4,
        )
        assertEquals("189046", context["anilistId"])
        assertEquals("4", context["animeEpisode"])
        assertEquals("70", context["animeEpisodeAbsolute"])
        assertEquals("4", context["animeSeasonEpisode"])
    }

    @Test
    fun firstAniListInstallmentUsesTheRegularEpisodeArgumentInPluginContext() {
        val context = buildPluginAnimeCallContext(
            isAnimeRequest = true, numbering = "anilist-entry", season = 1, episode = 12,
            absoluteEpisode = 12, title = "Example Anime", seriesMalId = null,
            episodeMalId = null, mappedAniListId = 21, mappedEnglishTitle = null,
        )

        assertEquals("12", context["animeEpisode"])
        assertEquals("12", context["animeSeasonEpisode"])
        assertEquals("12", context["animeEpisodeAbsolute"])
    }

    @Test
    fun animeTitleFallbackPrefersCatalogTitleAndNeverUsesContentIdsAsSearchText() {
        assertEquals(
            "Re:Zero Season 4",
            resolvePluginAnimeTitle(" Re:Zero Season 4 ", "Re:Zero", "Re:Zero", "anilist:21355:4:3"),
        )
        assertEquals(
            "Re:Zero",
            resolvePluginAnimeTitle(null, "Re:Zero", "anilist:21355:4:3", "anilist:21355:4:3"),
        )
        assertEquals(
            "Re:Zero",
            resolvePluginAnimeTitle(null, "tmdb:12345", "Re:Zero", "tmdb:12345:4:3"),
        )
        assertEquals(
            null,
            resolvePluginAnimeTitle(null, "anilist:21355", "tt1234567:4:3", "tt1234567:4:3"),
        )
    }

    @Test
    fun nonAnimeRequestsDoNotReceiveAnimeContext() {
        assertFalse(
            isAnimePluginRequest(
                mediaType = "movie",
                animeEpisodeNumber = null,
                animeTitle = null,
                animeSeasonEpisodeNumber = null,
                animeMalId = null,
                animeEpisodeMalId = null,
            ),
        )
        assertTrue(
            buildPluginAnimeCallContext(
                isAnimeRequest = false,
                numbering = "season-local",
                season = 1,
                episode = 1,
                absoluteEpisode = null,
                title = null,
                seriesMalId = null,
                episodeMalId = null,
                mappedAniListId = null,
                mappedEnglishTitle = null,
            ).isEmpty(),
        )
    }

    @Test
    fun currentAnimeX1ProvidersAllKeepTheAnimeEpisodeRoute() {
        val providerIds = listOf(
            "hianime-site", "animesalt", "anikage", "miruro", "reanime", "animeheaven",
            "saltanime", "kickassanime", "anidap", "anistream", "animex", "justanime",
        )

        providerIds.forEach { id ->
            val provider = scraper(
                name = id,
                id = id,
                repositoryUrl = "https://example.com/anime/manifest.json",
                supportedTypes = listOf("anime"),
            )

            assertTrue(provider.supportsType("anime"), "$id must be discoverable as an anime source")
            assertTrue(provider.supportsAnimeRoute(isSeries = true), "$id must accept episodic anime")
            assertEquals("anime", provider.animeRequestType(isSeries = true), "$id must receive the anime request format")
        }
    }

    @Test
    fun failedProviderUpdateRetainsCachedCodeAndTheUsersDisabledChoice() {
        val previous = scraper(
            name = "Miruro",
            id = "miruro",
            repositoryUrl = "https://example.com/anime/manifest.json",
            supportedTypes = listOf("anime"),
        ).copy(version = "1.2", enabled = false, code = "last-known-good")
        val manifest = PluginManifestScraper(
            id = "miruro",
            name = "Miruro",
            description = "Updated listing",
            version = "2.0",
            filename = "providers/miruro.js",
            supportedTypes = listOf("anime"),
            enabled = true,
            animeEpisodeNumbering = "absolute",
        )

        val retained = previous.retainCachedCodeAfterLoadFailure(
            scraperId = "repo:miruro",
            repositoryUrl = "https://example.com/anime/manifest.json",
            manifestScraper = manifest,
        )

        assertEquals("last-known-good", retained.code)
        assertEquals("1.2", retained.version)
        assertFalse(retained.enabled, "A refresh failure must not turn a user-disabled provider back on")
        assertEquals("absolute", retained.animeEpisodeNumbering)
        assertTrue(retained.description.contains("cached provider code v1.2"))
    }

    @Test
    fun failedProviderUpdateCanRestoreManifestEnabledProviderButCannotOverrideManifestDisable() {
        val previouslyRetired = scraper(
            name = "Miruro",
            id = "miruro",
            repositoryUrl = "https://example.com/anime/manifest.json",
            supportedTypes = listOf("anime"),
        ).copy(manifestEnabled = false, enabled = false, code = "cached")
        val enabledManifest = PluginManifestScraper(
            id = "miruro", name = "Miruro", version = "2", filename = "miruro.js",
            supportedTypes = listOf("anime"), enabled = true,
        )
        val disabledManifest = enabledManifest.copy(enabled = false)

        assertTrue(previouslyRetired.retainCachedCodeAfterLoadFailure(
            "repo:miruro", "https://example.com/anime/manifest.json", enabledManifest,
        ).enabled)
        assertFalse(previouslyRetired.retainCachedCodeAfterLoadFailure(
            "repo:miruro", "https://example.com/anime/manifest.json", disabledManifest,
        ).enabled)
    }
}
