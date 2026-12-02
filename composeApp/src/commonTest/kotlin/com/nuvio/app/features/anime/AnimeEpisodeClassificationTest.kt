package com.nuvio.app.features.anime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AnimeEpisodeClassificationTest {
    @Test
    fun identifiesFillerAndRecapFromExplicitEpisodeFlags() {
        assertEquals(
            AnimeEpisodeClassification.Filler,
            AnimeMetadataService.classifyAnimeEpisode(filler = true, recap = false),
        )
        assertEquals(
            AnimeEpisodeClassification.Recap,
            AnimeMetadataService.classifyAnimeEpisode(filler = false, recap = true),
        )
    }

    @Test
    fun `Tenrai episode payload keeps MAL episode coordinate and classification flags`() {
        val payload = Json { ignoreUnknownKeys = true }.decodeFromString<TenraiEpisodeResponse>(
            """{"data":{"mal_id":26,"title":"Special Report","filler":false,"recap":true}}""",
        )
        val episode = requireNotNull(payload.data)

        assertEquals(26, episode.mal_id)
        assertEquals(AnimeEpisodeClassification.Recap, AnimeMetadataService.classifyAnimeEpisode(episode.filler, episode.recap))
    }

    @Test
    fun leavesUnflaggedOrUnknownEpisodesUnlabelled() {
        assertNull(AnimeMetadataService.classifyAnimeEpisode(filler = false, recap = false))
        assertNull(AnimeMetadataService.classifyAnimeEpisode(filler = null, recap = null))
    }

    @Test
    fun laterSeasonUsesVerifiedAbsoluteAnimeEpisodeForSeriesMalId() {
        assertEquals(
            AnimeMalEpisodeLookup(malId = 1735, episode = 73),
            resolveAnimeMalEpisodeLookup(
                malId = 1735,
                episodeMalId = null,
                season = 4,
                episode = 1,
                absoluteEpisode = 73,
            ),
        )
    }

    @Test
    fun exactSeasonMalMappingKeepsSeasonLocalEpisodeNumber() {
        assertEquals(
            AnimeMalEpisodeLookup(malId = 50803, episode = 1),
            resolveAnimeMalEpisodeLookup(
                malId = 127641,
                episodeMalId = 50803,
                season = 4,
                episode = 1,
                absoluteEpisode = 73,
                entryEpisode = 1,
            ),
        )
    }

    @Test
    fun splitCourUsesMalEntryEpisodeInsteadOfTvSeasonEpisode() {
        assertEquals(
            AnimeMalEpisodeLookup(malId = 42203, episode = 4),
            resolveAnimeMalEpisodeLookup(malId = 31240, episodeMalId = 42203,
                season = 2, episode = 17, absoluteEpisode = 42, entryEpisode = 4),
        )
        assertNull(resolveAnimeMalEpisodeLookup(malId = 31240, episodeMalId = 42203,
            season = 2, episode = 17, absoluteEpisode = 42))
    }

    @Test
    fun laterSeasonWithoutVerifiedEpisodeMappingDoesNotGuess() {
        assertNull(
            resolveAnimeMalEpisodeLookup(
                malId = 1735,
                episodeMalId = null,
                season = 4,
                episode = 1,
                absoluteEpisode = null,
            ),
        )
    }

    @Test
    fun invalidSeasonMalIdDoesNotPairSeriesMalIdWithSeasonLocalEpisode() {
        assertNull(
            resolveAnimeMalEpisodeLookup(
                malId = 1735,
                episodeMalId = 0,
                season = 4,
                episode = 1,
                absoluteEpisode = null,
            ),
        )
    }

    @Test
    fun invalidSeasonMalIdFallsBackOnlyWithVerifiedAbsoluteEpisode() {
        assertEquals(
            AnimeMalEpisodeLookup(malId = 1735, episode = 73),
            resolveAnimeMalEpisodeLookup(
                malId = 1735,
                episodeMalId = 0,
                season = 4,
                episode = 1,
                absoluteEpisode = 73,
            ),
        )
    }
}
