package com.nuvio.app.features.player.skip

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SkipIntervalLookupTest {
    @Test
    fun resolvesImdbEpisodeFromPlayerMetadata() {
        assertEquals(
            SkipIntervalLookup.Imdb("tt1234567", season = 2, episode = 4),
            resolveSkipIntervalLookup("tt1234567:2:4", season = 2, episode = 4),
        )
    }

    @Test
    fun usesVerifiedMalCoordinateForImdbAnimeEpisode() {
        assertEquals(
            SkipIntervalLookup.Mal("53000", episode = 1),
            resolveSkipIntervalLookup(
                "tt13196080:4:1", season = 4, episode = 1,
                mappedMalId = 53000, mappedMalEpisode = 1,
            ),
        )
    }

    @Test
    fun resolvesMalEpisodeEmbeddedInVideoId() {
        assertEquals(
            SkipIntervalLookup.Mal("62322", episode = 4),
            resolveSkipIntervalLookup("mal:62322:4", season = 1, episode = null),
        )
    }

    @Test
    fun usesActiveEpisodeForSeasonQualifiedMalId() {
        assertEquals(
            SkipIntervalLookup.Mal("63375", episode = 5),
            resolveSkipIntervalLookup("mal:63375:1:5", season = 1, episode = 5),
        )
    }

    @Test
    fun prefersExactSeasonMalMappingAndLocalEpisode() {
        assertEquals(
            SkipIntervalLookup.Mal("11223", episode = 3),
            resolveSkipIntervalLookup(
                "mal:62322:4:3",
                season = 4,
                episode = 3,
                mappedMalId = 11223,
                mappedMalEpisode = 3,
                absoluteEpisode = 91,
            ),
        )
    }

    @Test
    fun mapsParentMalIdOnlyWhenAnExactEpisodeIsKnown() {
        assertEquals(
            SkipIntervalLookup.Mal("62322", episode = 91),
            resolveSkipIntervalLookup(
                "tmdb:123",
                season = 4,
                episode = 3,
                mappedMalId = 62322,
                absoluteEpisode = 91,
            ),
        )
        assertNull(
            resolveSkipIntervalLookup("tmdb:123", season = 4, episode = 3, mappedMalId = 62322),
        )
    }

    @Test
    fun resolvesKitsuEpisodeEmbeddedInVideoId() {
        assertEquals(
            SkipIntervalLookup.Kitsu("12345", episode = 8),
            resolveSkipIntervalLookup("kitsu:12345:8", season = null, episode = null),
        )
    }

    @Test
    fun doesNotGuessKitsuEpisodeForLaterSeason() {
        assertNull(resolveSkipIntervalLookup("kitsu:12345", season = 2, episode = 1))
        assertEquals(
            SkipIntervalLookup.Imdb("tt1234567", season = 2, episode = 1),
            resolveSkipIntervalLookup("kitsu:12345", season = 2, episode = 1, fallbackImdbId = "tt1234567"),
        )
    }

    @Test
    fun requiresAnUnambiguousSimklEpisodeForLaterSeasons() {
        val mapping = listOf(SimklIdResolver.EpisodeMapping(animeEpisode = 12, tvdbSeason = 2, tvdbEpisode = 12))
        assertEquals(12, resolveSimklAnimeEpisode(mapping, 2, 12))
        assertNull(resolveSimklAnimeEpisode(mapping, 2, 1))
        assertNull(resolveSimklAnimeEpisode(mapping + SimklIdResolver.EpisodeMapping(37, 2, 12), 2, 12))
        assertEquals(3, resolveSimklAnimeEpisode(emptyList(), 1, 3))
    }

    @Test
    fun usesResolvedImdbForTmdbShowWhenNoAnimeMappingExists() {
        assertEquals(
            SkipIntervalLookup.Imdb("tt1234567", season = 2, episode = 4),
            resolveSkipIntervalLookup("tmdb:456", 2, 4, fallbackImdbId = "tt1234567"),
        )
        assertEquals(
            SkipIntervalLookup.Imdb("tt1234567", season = 2, episode = 4),
            resolveSkipIntervalLookup("tmdb:456", 2, 4, mappedMalId = 99, fallbackImdbId = "tt1234567"),
        )
        assertNull(resolveSkipIntervalLookup("tmdb:456", 2, null, fallbackImdbId = "tt1234567"))
        assertNull(resolveSkipIntervalLookup("tmdb:456", 0, 4, fallbackImdbId = "tt1234567"))
        assertNull(resolveSkipIntervalLookup("tmdb:456", 2, 4, fallbackImdbId = "not-an-imdb-id"))
    }

    @Test
    fun rejectsUnsupportedOrIncompleteIds() {
        assertNull(resolveSkipIntervalLookup("tmdb:123", season = 1, episode = 2))
        assertNull(resolveSkipIntervalLookup("mal:62322", season = 1, episode = null))
    }
}
