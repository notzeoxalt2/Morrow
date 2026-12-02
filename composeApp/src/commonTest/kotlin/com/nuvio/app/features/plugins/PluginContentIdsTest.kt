package com.nuvio.app.features.plugins

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PluginContentIdsTest {
    @Test
    fun `season request uses the exact AniList entry rather than the base series`() {
        val meta = MetaDetails(
            id = "tmdb:65942", type = "series", name = "Re:Zero - Starting Life in Another World",
            anilistId = 21355,
            videos = listOf(
                MetaVideo(id = "s4e3", title = "The Keeper of the Watchtower", season = 4, episode = 3,
                    animeEntryId = 189046, animeEntryEpisode = 3, absoluteEpisodeNumber = 69),
                MetaVideo(id = "s4e4", title = "A White Sky Asterism", season = 4, episode = 4,
                    animeEntryId = 189046, animeEntryEpisode = 4, absoluteEpisodeNumber = 70),
            ),
        )
        for (number in listOf(3, 4)) {
            val entry = meta.animeEntryCoordinate(4, number)
            assertEquals(189046, entry?.id)
            assertEquals(number, entry?.episode)
            assertEquals("anilist:189046", pluginLookupIdForScraper(meta, "tmdb:65942", true, true, entry?.id))
        }
        assertNull(meta.animeEntryCoordinate(4, 5))
    }

    @Test
    fun `conflicting AniList mappings for one displayed episode are rejected`() {
        val meta = MetaDetails(
            id = "tmdb:65942", type = "series", name = "Re:Zero",
            videos = listOf(
                MetaVideo(id = "s4e3-a", title = "The Keeper of the Watchtower", season = 4, episode = 3,
                    animeEntryId = 189046, animeEntryEpisode = 3),
                MetaVideo(id = "s4e3-b", title = "The Keeper of the Watchtower", season = 4, episode = 3,
                    animeEntryId = 119661, animeEntryEpisode = 17),
            ),
        )

        assertNull(meta.animeEntryCoordinate(4, 3))
    }

    @Test
    fun `duplicate rows with the same AniList mapping remain usable`() {
        val meta = MetaDetails(
            id = "tmdb:65942", type = "series", name = "Re:Zero",
            videos = listOf(
                MetaVideo(id = "s4e3-a", title = "The Keeper of the Watchtower", season = 4, episode = 3,
                    animeEntryId = 189046, animeEntryEpisode = 3),
                MetaVideo(id = "s4e3-b", title = "The Keeper of the Watchtower", season = 4, episode = 3,
                    animeEntryId = 189046, animeEntryEpisode = 3),
            ),
        )

        assertEquals(AnimeEntryCoordinate(189046, 3, null), meta.animeEntryCoordinate(4, 3))
    }

    @Test
    fun `anime streams prefer AniList identity over IMDb fallback`() {
        val meta = MetaDetails(
            id = "tmdb:1429",
            type = "series",
            name = "Attack on Titan",
            anilistId = 16498,
            malId = 16498,
            imdbId = "tt2560140",
        )

        val animeId = animeProviderLookupId(meta, "tt2560140")
        assertEquals("anilist:16498", animeId)
        assertEquals(
            "anilist:16498",
            pluginContentId(
                videoId = "tmdb:1429:4:1",
                season = 4,
                episode = 1,
                preferredLookupId = animeId,
            ),
        )
    }

    @Test
    fun `anime streams use a direct AniList namespace before other fallbacks`() {
        val meta = MetaDetails(
            id = "anilist:20958:4:1",
            type = "anime",
            name = "Tokyo Revengers",
        )

        assertEquals("anilist:20958", animeProviderLookupId(meta, "tt13196080"))
    }

    @Test
    fun `anime streams use MAL identity when AniList mapping is not available yet`() {
        val meta = MetaDetails(
            id = "tmdb:1429",
            type = "series",
            name = "Anime",
            malId = 16498,
            imdbId = "tt2560140",
        )

        assertEquals("mal:16498", animeProviderLookupId(meta, "tt2560140"))
    }

    @Test
    fun `anime provider lookup preserves preferred AniList identity over episode TMDB ID`() {
        assertEquals(
            "anilist:20958",
            pluginContentId(
                videoId = "tmdb:1429:2:12",
                season = 2,
                episode = 12,
                preferredLookupId = "anilist:20958",
            ),
        )
    }

    @Test
    fun `anime-native providers use AniList ID while crossover providers keep IMDb ID`() {
        val meta = MetaDetails(
            id = "tmdb:1429",
            type = "series",
            name = "Attack on Titan",
            anilistId = 16498,
            imdbId = "tt2560140",
        )

        assertEquals("anilist:16498", pluginLookupIdForScraper(meta, "tt2560140", true, true))
        assertEquals("tt2560140", pluginLookupIdForScraper(meta, "tt2560140", true, false))
        assertEquals("tt2560140", pluginLookupIdForScraper(meta, "tt2560140", false, true))
    }

    @Test
    fun `resolved AniList ID is used when metadata enrichment has not reached the active screen yet`() {
        val meta = MetaDetails(
            id = "tmdb:1429",
            type = "series",
            name = "Attack on Titan",
            imdbId = "tt2560140",
        )

        assertEquals(
            "anilist:16498",
            pluginLookupIdForScraper(
                meta = meta,
                fallbackLookupId = "tt2560140",
                isAnime = true,
                isAnimeProvider = true,
                resolvedAniListId = 16498,
            ),
        )
    }

    @Test
    fun `preferred IMDb identity is used when present`() {
        assertEquals(
            "tt2560140",
            pluginContentId(
                videoId = "1429:2:12",
                season = 2,
                episode = 12,
                preferredLookupId = "tt2560140:2:12",
            ),
        )
    }

    @Test
    fun `episode-suffixed video ID still falls back to its content parent`() {
        assertEquals("1429", pluginContentId("tmdb:1429:2:12", season = 2, episode = 12))
        assertEquals("imdb:tt0760437", contentParentId("imdb/tt0760437/1/1"))
        assertEquals("imdb:tt0760437", pluginContentId("imdb/tt0760437/1/1", season = 1, episode = 1))
    }

    @Test
    fun `movie and TV provider requests prefer the selected title identity`() {
        val selectedTitleId = pluginLookupIdForScraper(
            meta = null,
            fallbackLookupId = "imdb:tt0760437",
            isAnime = false,
            isAnimeProvider = false,
        )

        assertEquals(
            "imdb:tt0760437",
            pluginContentId("addon:opaque-episode-id", season = 1, episode = 1, preferredLookupId = selectedTitleId),
        )
        assertNull(pluginLookupIdForScraper(null, null, false, false))
        assertNull(pluginLookupIdForScraper(null, "addon:opaque-title", false, false))
    }
}
