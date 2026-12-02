package com.nuvio.app.features.player.skip

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.anime.AnimeMalEpisodeLookup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class AnimeSkipEpisodeSelectionTest {
    @Test
    fun mappingKeyChangesWhenEpisodeMetadataArrivesAfterPlaybackStarts() {
        val initial = animeEpisodeMappingKey(meta = null, season = 4, episode = 1)
        val enriched = animeEpisodeMappingKey(
            meta = MetaDetails(
                id = "tmdb:series:42",
                type = "series",
                name = "Tokyo Revengers",
                malId = 200,
                videos = listOf(
                    MetaVideo(
                        id = "s4e1",
                        title = "Break Up",
                        season = 4,
                        episode = 1,
                        animeMalId = 53000,
                        animeEntryEpisode = 1,
                        absoluteEpisodeNumber = 51,
                    ),
                ),
            ),
            season = 4,
            episode = 1,
        )

        assertNotEquals(initial, enriched)
        assertEquals(null, initial.episodeMalId)
        assertEquals(53000, enriched.episodeMalId)
        assertEquals(AnimeMalEpisodeLookup(malId = 53000, episode = 1), enriched.resolve(season = 4, episode = 1))
    }

    @Test
    fun mappingKeyUsesVerifiedAbsoluteNumberForSeriesLevelMalId() {
        val mapping = animeEpisodeMappingKey(
            meta = MetaDetails(
                id = "tmdb:series:99",
                type = "series",
                name = "Re:Zero",
                malId = 21355,
                videos = listOf(
                    MetaVideo(
                        id = "s4e1",
                        title = "Episode 1",
                        season = 4,
                        episode = 1,
                        absoluteEpisodeNumber = 67,
                    ),
                ),
            ),
            season = 4,
            episode = 1,
        )

        assertEquals(AnimeMalEpisodeLookup(malId = 21355, episode = 67), mapping.resolve(season = 4, episode = 1))
    }

    @Test
    fun splitCourMappingKeyUsesEntryEpisodeForSkipAndFillerLookup() {
        val meta = MetaDetails(id = "tmdb:65942", type = "series", name = "Re:ZERO", malId = 31240,
            videos = listOf(MetaVideo(id = "s2e17", title = "Episode 17", season = 2, episode = 17,
                absoluteEpisodeNumber = 42, animeMalId = 42203, animeEntryEpisode = 4)))
        val mapped = animeEpisodeMappingKey(meta, 2, 17)
        assertEquals(AnimeMalEpisodeLookup(42203, 4), mapped.resolve(2, 17))
        assertNotEquals(mapped, animeEpisodeMappingKey(meta.copy(videos = meta.videos.map { it.copy(animeEntryEpisode = 5) }), 2, 17))
    }

    @Test
    fun selectsEpisodeFromRequestedSeasonWhenEpisodeNumbersRepeat() {
        val seasonOne = episode(season = "1", number = "1")
        val seasonFour = episode(season = "4", number = "1")

        assertEquals(seasonFour, selectAnimeSkipEpisode(listOf(seasonOne, seasonFour), episode = 1, season = 4))
    }

    @Test
    fun matchesSeasonWithDocumentedDescriptorSuffix() {
        val seasonFourDirectorCut = episode(season = "4 Directors Cut", number = "1")

        assertEquals(seasonFourDirectorCut, selectAnimeSkipEpisode(listOf(seasonFourDirectorCut), episode = 1, season = 4))
    }

    @Test
    fun acceptsLeadingSeasonMarkerButDoesNotTreatFractionalSeasonAsSameSeason() {
        val seasonFour = episode(season = "S04", number = "1")
        val fractionalSeason = episode(season = "4.5", number = "1")

        assertEquals(seasonFour, selectAnimeSkipEpisode(listOf(seasonFour), episode = 1, season = 4))
        assertNull(selectAnimeSkipEpisode(listOf(fractionalSeason), episode = 1, season = 4))
    }

    @Test
    fun rejectsAmbiguousEpisodeWhenSeasonIsUnknownOrDoesNotMatch() {
        val episodes = listOf(episode("1", "1"), episode("4", "1"))

        assertNull(selectAnimeSkipEpisode(episodes, episode = 1, season = null))
        assertNull(selectAnimeSkipEpisode(episodes, episode = 1, season = 3))
    }

    @Test
    fun rejectsOnlyExplicitlyDifferentSeasonEntry() {
        val onlyEntry = episode(season = "1", number = "7")

        assertNull(selectAnimeSkipEpisode(listOf(onlyEntry), episode = 7, season = 4))
    }

    @Test
    fun acceptsUniqueEpisodeWhenProviderOmitsSeasonMetadata() {
        val onlyEntry = episode(season = "", number = "7")

        assertEquals(onlyEntry, selectAnimeSkipEpisode(listOf(onlyEntry), episode = 7, season = 4))
    }

    @Test
    fun episodeLookupCachesKeepSeasonCoordinatesSeparate() {
        assertEquals(
            "mal:123:1:tt123:1:1",
            malSkipCacheKey(malId = "123", episode = 1, imdbId = "tt123", imdbSeason = 1, imdbEpisode = 1),
        )
        assertEquals(
            "mal:123:1:tt123:4:1",
            malSkipCacheKey(malId = "123", episode = 1, imdbId = "tt123", imdbSeason = 4, imdbEpisode = 1),
        )
        assertEquals(
            "kitsu:456:1:tt123:4:1",
            kitsuSkipCacheKey(kitsuId = "456", episode = 1, imdbId = "tt123", imdbSeason = 4, imdbEpisode = 1),
        )
        assertNotEquals(
            malSkipCacheKey("123", 1, "tt123", 1, 1),
            malSkipCacheKey("123", 1, "tt456", 1, 1),
        )
    }

    private fun episode(season: String, number: String) = AnimeSkipEpisode(season = season, number = number)
}
