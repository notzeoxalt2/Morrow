package com.nuvio.app.features.streams

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.plugins.PluginRepositoryItem
import com.nuvio.app.features.plugins.PluginRuntimeResult
import com.nuvio.app.features.plugins.PluginScraper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PluginProviderGroupsTest {
    private fun scraper(repository: String) = PluginScraper(
        id = "shared-provider-id",
        repositoryUrl = repository,
        name = "AnimeSalt",
        description = "",
        version = "1",
        filename = "animesalt.js",
        supportedTypes = listOf("anime"),
        enabled = true,
        manifestEnabled = true,
        code = "",
    )

    @Test fun priorityMovieProvidersAreScheduledBeforeTheLongTail() {
        val ids = listOf("other", "desiflix", "moviebox", "4khdhub", "dramachi")
        val groups = ids.map { id ->
            scraper("https://$id.example/manifest.json").copy(id = id, name = id)
        }.toPluginProviderGroups(repositories = emptyList(), groupByRepository = false)

        assertEquals(
            listOf("4khdhub", "moviebox", "desiflix", "dramachi", "other"),
            groups.prioritizeStreamLookups().map { it.scrapers.single().id },
        )
    }

    @Test fun priorityProvidersMoveAheadInsideOneRepositoryGroup() {
        val repository = "https://morrow.example/manifest.json"
        val ids = listOf("other", "desiflix", "moviebox", "4khdhub", "dramachi")
        val group = ids.map { id ->
            scraper(repository).copy(id = id, name = id)
        }.toPluginProviderGroups(
            repositories = listOf(PluginRepositoryItem(manifestUrl = repository, name = "Morrow Movies")),
            groupByRepository = true,
        ).single()

        assertEquals(
            listOf("4khdhub", "moviebox", "desiflix", "dramachi", "other"),
            listOf(group).prioritizeStreamLookups().single().scrapers.map { it.id },
        )
    }

    @Test fun everyBatchOfTwelveIsEightHindiThenFourOthers() {
        val hindi = listOf("4khdhub", "moviebox", "hdhub4u-v2", "movies4u", "netmirror", "moviesdrive", "yupflix",
            "movieshunt", "desiflix", "bollyflix")
        val others = listOf("vidnest", "bingr", "vidlink", "castle", "movy", "vidrift")
        val groups = (others + hindi).map { id ->
            scraper("https://$id.example/manifest.json").copy(id = id, name = id)
        }.toPluginProviderGroups(repositories = emptyList(), groupByRepository = false)

        val order = groups.prioritizeStreamLookups().hindiBatches().map { it.scrapers.single().id }

        assertEquals(hindi.take(8) + others.take(4), order.take(12))
        // Second batch: the 2 Hindi left, then the 2 others left.
        assertEquals(hindi.drop(8) + others.drop(4), order.drop(12))
    }

    @Test fun sameProviderIdFromDifferentRepositoriesRemainsSeparate() {
        val first = "https://one.example/manifest.json"
        val second = "https://two.example/manifest.json"
        val groups = listOf(scraper(first), scraper(second)).toPluginProviderGroups(
            repositories = listOf(
                PluginRepositoryItem(manifestUrl = first, name = "Anime Pack One"),
                PluginRepositoryItem(manifestUrl = second, name = "Anime Pack Two"),
            ),
            groupByRepository = false,
        )

        assertEquals(2, groups.size)
        assertNotEquals(groups[0].addonId, groups[1].addonId)
        assertNotEquals(groups[0].addonName, groups[1].addonName)
        assertEquals(listOf(1, 1), groups.map { it.scrapers.size })
    }

    @Test fun groupedRepositoryPreservesTheActualProviderForPlayback() {
        val repository = "https://anime.example/manifest.json"
        val provider = scraper(repository).copy(id = "animesalt")
        val group = listOf(provider).toPluginProviderGroups(
            repositories = listOf(PluginRepositoryItem(manifestUrl = repository, name = "Morrow Anime X1")),
            groupByRepository = true,
        ).single()
        val stream = PluginRuntimeResult(title = "Foo S1E1", url = "https://example.invalid/video.m3u8", language = "hi")
            .toStreamItem(provider, group.addonName, group.addonId)

        assertEquals("Morrow Anime X1", stream.addonName)
        assertEquals("AnimeSalt", stream.playbackProviderName)
        assertEquals("hi", stream.declaredAudioLanguage)
        assertEquals("(Hindi) Foo S1E1", stream.displayStreamLabel())
    }

    @Test fun differentProvidersWithSameDisplayNameKeepSeparateResults() {
        val first = AddonStreamGroup("AnimeSalt", "plugin:one:animesalt", emptyList(), isLoading = true)
        val second = AddonStreamGroup("AnimeSalt", "plugin:two:animesalt", emptyList(), isLoading = true)

        val groups = listOf(first).upsertStreamGroupByProviderId(second)

        assertEquals(2, groups.size)
        assertEquals(setOf(first.addonId, second.addonId), groups.map { it.addonId }.toSet())
    }

    @Test fun animeCategoryUsesAdvertisedCapabilitiesInsteadOfCurrentTitleType() {
        val movieAndTv = AddonStreamGroup(
            "Movie scraper",
            "movie-scraper",
            emptyList(),
            sourceCategories = sourceCategories(listOf("movie", "tv")),
        )
        val animeAndTv = AddonStreamGroup(
            "Anime scraper",
            "anime-scraper",
            emptyList(),
            sourceCategories = sourceCategories(listOf("anime", "tv")),
        )

        assertFalse(movieAndTv.matchesSourceCategory("anime"))
        assertTrue(movieAndTv.matchesSourceCategory("movies-series"))
        assertTrue(animeAndTv.matchesSourceCategory("anime"))
    }

    @Test fun movieProvidersStayOutOfAnimeStreamFilter() {
        val providers = listOf("meowtv" to "MeowTV", "moviebox" to "MovieBox").map { (id, name) ->
            scraper("https://$id.example/manifest.json").copy(
                id = id,
                name = name,
                supportedTypes = listOf("movie", "tv"),
            )
        }
        val groups = providers.map { provider ->
            AddonStreamGroup(
                addonName = provider.name,
                addonId = provider.id,
                streams = emptyList(),
                sourceCategories = provider.sourceCategories(),
            )
        }
        val uiState = StreamsUiState(groups = groups)

        assertTrue(uiState.copy(selectedFilter = "category:anime").filteredGroups.isEmpty())
        assertEquals(
            setOf("MeowTV", "MovieBox"),
            uiState.copy(selectedFilter = "category:movies-series").filteredGroups.map { it.addonName }.toSet(),
        )
    }

    @Test fun sourceCategoryFiltersUseTheSameAliasesAsProviderRequestRouting() {
        assertEquals(
            setOf("anime", "movies", "series"),
            sourceCategories(listOf(" Anime ", "feature_film", "tv_series")),
        )

        val manifest = AddonManifest(
            id = "legacy-aliases",
            name = "Legacy aliases",
            description = "",
            version = "1",
            types = listOf("movie", "tv", "anime"),
            resources = listOf(
                AddonResource("stream", listOf("feature-film", "TV Show", "anime")),
            ),
            transportUrl = "https://example.invalid/manifest.json",
        )
        assertEquals(setOf("movies", "series", "anime"), manifest.streamSourceCategories())
    }

    @Test fun knownAnimeAdaptersRemainInAnimeCategoryWhenLegacyManifestOmitsAnimeType() {
        val legacyAnimeAdapter = scraper("https://anime-pack.example/manifest.json").copy(
            supportedTypes = listOf("movie", "tv"),
        )
        val movieAdapter = legacyAnimeAdapter.copy(
            repositoryUrl = "https://movies.example/manifest.json",
            name = "4KHDHub",
            id = "4khdhub",
        )

        assertTrue(legacyAnimeAdapter.sourceCategories().contains("anime"))
        assertFalse(movieAdapter.sourceCategories().contains("anime"))
    }

    @Test fun saltCartoonSupportDoesNotPutThoseProvidersInTheMoviesTab() {
        for (name in listOf("AnimeSalt", "SaltAnime")) {
            val salt = scraper("https://anime.example/manifest.json").copy(
                id = name.lowercase(), name = name, supportedTypes = listOf("anime", "movie", "tv"),
            )
            assertEquals(setOf("anime"), salt.sourceCategories())
            assertTrue(salt.supportsType("movie"))
            assertTrue(salt.supportsType("tv"))
        }
        val mixedProvider = scraper("https://mixed.example/manifest.json").copy(
            id = "mixed", name = "Mixed", supportedTypes = listOf("anime", "movie", "tv"),
        )
        assertEquals(setOf("anime", "movies", "series"), mixedProvider.sourceCategories())
    }

    @Test fun crossoverMovieResultsStayInMovieFilterWhenSearchingAnime() {
        val movies = scraper("https://movies.example/manifest.json").copy(
            id = "desiflix",
            name = "DesiFlix",
            supportedTypes = listOf("movie", "tv"),
        )
        val anime = scraper("https://anime.example/manifest.json").copy(
            id = "hianime",
            name = "HiAnime",
            supportedTypes = listOf("tv"),
        )
        val groups = listOf(movies, anime).toPluginProviderGroups(
            repositories = emptyList(),
            groupByRepository = false,
        ).map { it.toLoadingStreamGroup() }

        // Both providers are still searched for this title. Their filter category
        // comes from the provider's capability rather than the title being anime.
        assertEquals(2, StreamsUiState(groups = groups).filteredGroups.size)
        assertEquals(listOf("HiAnime"), StreamsUiState(groups = groups, selectedFilter = "category:anime")
            .filteredGroups.map { it.addonName })
        assertEquals(setOf("DesiFlix", "HiAnime"), StreamsUiState(groups = groups, selectedFilter = "category:movies-series")
            .filteredGroups.map { it.addonName }.toSet())
    }

    @Test fun addonCategoryFollowsStreamRoutesRatherThanOtherManifestTypes() {
        val manifest = AddonManifest(
            id = "addon",
            name = "Addon",
            description = "",
            version = "1",
            types = listOf("movie", "series", "anime"),
            resources = listOf(
                AddonResource("stream", listOf("movie", "series")),
                AddonResource("meta", listOf("anime")),
            ),
            transportUrl = "https://example.invalid/manifest.json",
        )

        assertEquals(setOf("movies", "series"), manifest.streamSourceCategories())
    }
}
