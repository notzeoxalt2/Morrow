package com.nuvio.app.features.anime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.plugins.animeEntryCoordinate
import com.nuvio.app.features.plugins.buildPluginAnimeCallContext
import com.nuvio.app.features.plugins.pluginLookupIdForScraper
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AnimeSeasonMappingCandidatesTest {

    @Test
    fun `later season candidates are not dropped after the first four search results`() {
        val candidates = listOf(
            anime(21355, "TV", "Re:ZERO -Starting Life in Another World-"),
            anime(21780, "TV_SHORT", "Re:ZERO Break Time"),
            anime(120700, "ONA", "Re:Zero Break Time 2nd Season"),
            anime(210687, "ONA", "Re:Zero Break Time 4th Season"),
            anime(189046, "TV", "Re:ZERO -Starting Life in Another World- Season 4"),
        )

        val mapped = animeSeasonMappingCandidates(
            metaName = "Re:Zero - Starting Life in Another World",
            candidates = candidates,
        )

        assertTrue(mapped.any { it.id == 189046 })
        assertEquals(listOf(21355, 189046), mapped.map { it.id })
    }

    @Test
    fun `season mapping candidates reject unrelated shows and movies`() {
        val candidates = listOf(
            anime(1, "TV", "Re:ZERO -Starting Life in Another World- Season 4"),
            anime(2, "MOVIE", "Re:Zero Feature Film"),
            anime(3, "TV", "Unrelated Show"),
        )

        assertEquals(
            listOf(1),
            animeSeasonMappingCandidates("Re:Zero - Starting Life in Another World", candidates).map { it.id },
        )
    }

    @Test
    fun `arc-titled anime sequels are candidates while franchise side stories are excluded`() {
        val candidates = listOf(
            anime(1, "TV", "Tokyo Revengers", seasonYear = 2021).copy(episodes = 24),
            anime(2, "TV", "Tokyo Revengers: Tenjiku-hen", seasonYear = 2023).copy(episodes = 13),
            anime(3, "TV_SHORT", "Tokyo Revengers: Chibi", seasonYear = 2021).copy(episodes = 12),
            anime(4, "MOVIE", "Tokyo Revengers: A Letter from Keisuke Baji", seasonYear = 2023),
            anime(178083, "TV", "Tokyo Revengers: War of the Three Titans Arc", seasonYear = 2026).copy(episodes = 13),
        )

        val installments = animeSeasonMappingCandidates("Tokyo Revengers", candidates)
        assertEquals(listOf(1, 2, 178083), installments.map { it.id })

        // AniList 178083 / AniZip data verified 2026-11-03:
        // the arc subtitle entry is Tokyo Revengers S4E1 "Break Up".
        val episode = AniZipEpisode(
            seasonNumber = 4,
            episodeNumber = 1,
            absoluteEpisodeNumber = 51,
            episode = "1",
            airDate = "2026-10-03",
            title = mapOf("en" to "Break Up"),
        )
        val mapping = AniZipResponse(
            mappings = AniZipMappings(anilist_id = 178083, mal_id = 59088),
            episodes = mapOf("1" to episode),
        )
        val video = MetaVideo(
            id = "s4e1",
            title = "S4E1 - Break Up",
            released = "2026-10-03",
            season = 4,
            episode = 1,
        )
        val resolved = resolveAniListEpisodeCrosswalk(
            video,
            buildAniListEpisodeCrosswalks(listOf(installments.single { it.id == 178083 } to mapping)),
        )
        assertEquals(178083, resolved?.media?.id)
        assertEquals(1, resolved?.entryEpisode)
        assertEquals(59088, resolved?.malId)
    }

    @Test
    fun `subtitle-named long-running sequel such as Naruto Shippuden is found`() {
        val candidates = listOf(
            anime(1, "TV", "Naruto", seasonYear = 2002).copy(episodes = 220),
            anime(2, "TV", "Naruto Shippuden", seasonYear = 2007).copy(episodes = 500),
        )

        assertEquals(
            listOf(1, 2),
            animeSeasonMappingCandidates("Naruto", candidates).map { it.id },
        )
    }

    @Test
    fun `ambiguous exact title picks original TV entry instead of failing mapping`() {
        val selected = selectBaseAnimeMappingCandidate(
            metaName = "Attack on Titan",
            candidates = listOf(
                anime(131681, "TV", "Attack on Titan", seasonYear = 2022),
                anime(16498, "TV", "Attack on Titan", seasonYear = 2013),
                anime(1394, "ONA", "Attack on Titan"),
                anime(1, "MOVIE", "Attack on Titan"),
            ),
        )

        assertEquals(16498, selected?.id)
    }

    @Test
    fun `exact base entry can use user preferred title`() {
        val selected = selectBaseAnimeMappingCandidate(
            metaName = "A Title",
            candidates = listOf(
                AniListMediaItem(
                    id = 44,
                    format = "TV",
                    title = AniListTitle(userPreferred = "A Title"),
                ),
            ),
        )

        assertEquals(44, selected?.id)
    }

    @Test
    fun `AniList alternate titles are used for base selection and season candidates`() {
        val base = anime(1, "TV", "Shingeki no Kyojin").copy(
            synonyms = listOf("Attack on Titan"),
        )
        val laterSeason = anime(2, "TV", "The Final Season").copy(
            synonyms = listOf("Attack on Titan: The Final Season"),
        )
        val unrelated = anime(3, "TV", "Attack on Titan Junior High")

        assertEquals(
            1,
            selectBaseAnimeMappingCandidate("Attack on Titan", listOf(base, laterSeason, unrelated))?.id,
        )
        assertEquals(
            listOf(1, 2),
            animeSeasonMappingCandidates("Attack on Titan", listOf(base, laterSeason, unrelated)).map { it.id },
        )
    }

    @Test
    fun `split sequel season maps by exact episode title instead of AniZip season one`() {
        val video = MetaVideo(
            id = "s4e1",
            title = "S4E1 - Break Up",
            released = "2026-01-11",
            season = 4,
            episode = 1,
        )
        val mapping = crosswalk(
            mediaId = 200,
            title = "Tokyo Revengers: Tenjiku-hen",
            seasonYear = 2023,
            malId = 53000,
            episode = AniZipEpisode(
                seasonNumber = 1,
                episodeNumber = 1,
                absoluteEpisodeNumber = 1,
                title = mapOf("en" to "Break Up"),
            ),
        )

        val resolved = resolveAniListEpisodeCrosswalk(video, listOf(mapping))

        assertEquals(200, resolved?.media?.id)
        assertEquals(53000, resolved?.malId)
        assertNull(resolved?.verifiedAbsoluteEpisodeNumber(video))
    }

    @Test
    fun `AniZip title and date crosswalk survives missing TV season coordinates`() {
        val video = MetaVideo(
            id = "s4e3",
            title = "S4E3 - The Keeper of the Watchtower",
            released = "2026-02-08",
            season = 4,
            episode = 3,
        )
        val installment = anime(189046, "TV", "Re:ZERO Season 4", seasonYear = 2026)
        val mapping = AniZipResponse(
            mappings = AniZipMappings(anilist_id = installment.id, mal_id = 61316),
            episodes = mapOf(
                "3" to AniZipEpisode(
                    episode = "3",
                    airDate = "2026-02-08",
                    title = mapOf("en" to "The Keeper of the Watchtower"),
                ),
            ),
        )

        val crosswalks = buildAniListEpisodeCrosswalks(listOf(installment to mapping))
        val resolved = resolveAniListEpisodeCrosswalk(video, crosswalks)

        assertEquals(1, crosswalks.size)
        assertEquals(189046, resolved?.media?.id)
        assertEquals(3, resolved?.entryEpisode)
        assertEquals(61316, resolved?.malId)
        assertNull(resolved?.verifiedAbsoluteEpisodeNumber(video))
    }

    @Test
    fun `unique release year maps a season-local episode when titles are generic`() {
        val video = MetaVideo(
            id = "s4e1",
            title = "Episode 1",
            released = "2024-10-01",
            season = 4,
            episode = 1,
        )
        val priorSeason = crosswalk(
            mediaId = 100,
            title = "Show",
            seasonYear = 2021,
            malId = 1000,
            episode = AniZipEpisode(seasonNumber = 1, episodeNumber = 1),
        )
        val requestedSeason = crosswalk(
            mediaId = 400,
            title = "Show Season 4",
            seasonYear = 2024,
            malId = 4000,
            episode = AniZipEpisode(
                seasonNumber = 1,
                episodeNumber = 1,
                absoluteEpisodeNumber = 1,
                title = mapOf("en" to "The New Beginning"),
            ),
        )

        val resolved = resolveAniListEpisodeCrosswalk(video, listOf(priorSeason, requestedSeason))

        assertEquals(400, resolved?.media?.id)
        assertEquals(4000, resolved?.malId)
        assertNull(resolved?.verifiedAbsoluteEpisodeNumber(video))
    }

    @Test
    fun `unique release year maps AniZip entry key when episodeNumber is omitted`() {
        val video = MetaVideo(
            id = "s4e3",
            title = "Episode 3",
            released = "2026-02-08",
            season = 4,
            episode = 3,
        )
        val requestedInstallment = crosswalk(
            mediaId = 189046,
            title = "Re:ZERO Season 4",
            seasonYear = 2026,
            malId = 61316,
            episode = AniZipEpisode(
                seasonNumber = null,
                episodeNumber = null,
                episode = "3",
                airDate = "2026-02-08",
            ),
        )

        val resolved = resolveAniListEpisodeCrosswalk(video, listOf(requestedInstallment))

        assertEquals(189046, resolved?.media?.id)
        assertEquals(3, resolved?.entryEpisode)
        assertEquals(61316, resolved?.malId)
    }

    @Test
    fun `ambiguous title and release year stay unmapped`() {
        val video = MetaVideo(
            id = "s3e1",
            title = "S3E1 - The Return",
            released = "2025-02-01",
            season = 3,
            episode = 1,
        )
        val first = crosswalk(
            mediaId = 301,
            title = "Show Season 3",
            seasonYear = 2025,
            malId = 3001,
            episode = AniZipEpisode(seasonNumber = 1, episodeNumber = 1, title = mapOf("en" to "The Return")),
        )
        val second = first.copy(
            media = first.media.copy(id = 302),
            malId = 3002,
        )

        assertNull(resolveAniListEpisodeCrosswalk(video, listOf(first, second)))
    }

    @Test
    fun `year-only mapping does not attach a special to a regular season episode`() {
        val special = MetaVideo(
            id = "special1",
            title = "Episode 1",
            released = "2024-10-01",
            season = 0,
            episode = 1,
        )
        val regularSeason = crosswalk(
            mediaId = 400,
            title = "Show Season 4",
            seasonYear = 2024,
            malId = 4000,
            episode = AniZipEpisode(seasonNumber = 1, episodeNumber = 1),
        )

        assertNull(resolveAniListEpisodeCrosswalk(special, listOf(regularSeason)))
    }

    @Test
    fun `conflicting title and season coordinate without dates stays unmapped`() {
        val video = MetaVideo(
            id = "s2e1",
            title = "S2E1 - Reunion",
            season = 2,
            episode = 1,
        )
        val seasonOne = crosswalk(
            mediaId = 10,
            title = "Show",
            seasonYear = 2020,
            malId = 100,
            episode = AniZipEpisode(seasonNumber = 1, episodeNumber = 1, title = mapOf("en" to "Reunion")),
        )
        val seasonTwo = crosswalk(
            mediaId = 10,
            title = "Show",
            seasonYear = 2020,
            malId = 100,
            episode = AniZipEpisode(
                seasonNumber = 2,
                episodeNumber = 1,
                absoluteEpisodeNumber = 13,
                title = mapOf("en" to "Different Title"),
            ),
        )

        val resolved = resolveAniListEpisodeCrosswalk(video, listOf(seasonOne, seasonTwo))

        assertNull(resolved)
    }

    @Test
    fun `matching title and air date wins over a conflicting season partition`() {
        // TMDB One Piece S2E1 and AniZip episode 62, checked October 29, 2026.
        val video = MetaVideo(id = "s2e1", title = "The First Line of Defense? The Giant Whale Laboon Appears!",
            released = "2001-03-21", season = 2, episode = 1)
        val wrongCoordinate = crosswalk(21, "One Piece", 1999, 21,
            AniZipEpisode(seasonNumber = 2, episodeNumber = 1, absoluteEpisodeNumber = 9,
                episode = "9", airDate = "2000-01-12", title = mapOf("en" to "The Honorable Liar? Captain Usopp!")))
        val correctTitleAndDate = crosswalk(21, "One Piece", 1999, 21,
            AniZipEpisode(seasonNumber = 5, episodeNumber = 2, absoluteEpisodeNumber = 62,
                episode = "62", airDate = "2001-03-21", title = mapOf("en" to "The First Line of Defense? The Giant Whale Laboon Appears!")))
        val resolved = requireNotNull(resolveAniListEpisodeCrosswalk(video, listOf(wrongCoordinate, correctTitleAndDate)))
        assertEquals(62, resolved.entryEpisode)
        assertEquals(62, resolved.verifiedAbsoluteEpisodeNumber(video))
    }

    @Test
    fun `a repeated episode title with a different air date is not selected`() {
        val video = MetaVideo(id = "s2e1", title = "Reunion", released = "2024-03-01", season = 2, episode = 1)
        val old = crosswalk(10, "Show", 2020, 100,
            AniZipEpisode(seasonNumber = 1, episodeNumber = 1, airDate = "2020-03-01", title = mapOf("en" to "Reunion")))
        val conflicting = crosswalk(10, "Show", 2020, 100,
            AniZipEpisode(seasonNumber = 2, episodeNumber = 1, airDate = "2021-03-01", title = mapOf("en" to "Different Title")))
        assertNull(resolveAniListEpisodeCrosswalk(video, listOf(old, conflicting)))
    }

    @Test
    fun `Re Zero fourth season maps to its AniList entry and entry episode`() {
        val season = anime(189046, "TV", "Re:ZERO -Starting Life in Another World- Season 4", 2026)
        for ((episodeNumber, broadcastNumber, episodeTitle) in listOf(
            Triple(3, 69, "The Keeper of the Watchtower"),
            Triple(4, 70, "A White Sky Asterism"),
        )) {
            val sourceEpisode = AniZipEpisode(
                seasonNumber = 4, episodeNumber = episodeNumber,
                absoluteEpisodeNumber = broadcastNumber, episode = episodeNumber.toString(),
                title = mapOf("en" to episodeTitle),
            )
            val mapping = AniListEpisodeCrosswalk(season, sourceEpisode, 61316)
            val video = MetaVideo(id = "s4e$episodeNumber", title = episodeTitle, season = 4, episode = episodeNumber)
            val resolved = resolveAniListEpisodeCrosswalk(video, listOf(mapping))
            assertEquals(189046, resolved?.media?.id)
            assertEquals(episodeNumber, resolved?.entryEpisode)
            assertEquals(broadcastNumber, resolved?.verifiedAbsoluteEpisodeNumber(video))
        }
    }

    @Test
    fun `entry episode is independent from TV season episode for a split cour`() {
        val season = anime(119661, "TV", "Re:ZERO Season 2 Part 2", 2021)
        val sourceEpisode = AniZipEpisode(seasonNumber = 2, episodeNumber = 17, absoluteEpisodeNumber = 42, episode = "4")
        val resolved = resolveAniListEpisodeCrosswalk(
            MetaVideo(id = "s2e17", title = "Episode 17", season = 2, episode = 17),
            listOf(AniListEpisodeCrosswalk(season, sourceEpisode, null)),
        )
        assertEquals(4, resolved?.entryEpisode)
        assertEquals(42, resolved?.episode?.absoluteEpisodeNumber)
    }

    @Test
    fun `captured AniZip Re Zero season four episodes reach provider with entry coordinates`() {
        // Fields captured from api.ani.zip/mappings?anilist_id=189046 on 2026-10-28.
        val captured = """{"episodes":{"3":{"absoluteEpisodeNumber":69,"seasonNumber":4,"title":{"en":"The Keeper of the Watchtower"},"episode":"3","episodeNumber":3},"4":{"absoluteEpisodeNumber":70,"seasonNumber":4,"title":{"en":"A White Sky Asterism"},"episode":"4","episodeNumber":4}},"mappings":{"anilist_id":189046,"mal_id":61316}}"""
        val mapping = Json { ignoreUnknownKeys = true }.decodeFromString<AniZipResponse>(captured)
        val installment = anime(189046, "TV", "Re:ZERO -Starting Life in Another World- Season 4", 2026)
        val crosswalks = buildAniListEpisodeCrosswalks(listOf(installment to mapping))
        for (episode in 3..4) {
            val video = MetaVideo(id = "s4e$episode", title = mapping.episodes!![episode.toString()]!!.displayTitle!!,
                season = 4, episode = episode)
            val crosswalk = requireNotNull(resolveAniListEpisodeCrosswalk(video, crosswalks))
            val enriched = video.copy(animeEntryId = crosswalk.media.id, animeEntryEpisode = crosswalk.entryEpisode,
                absoluteEpisodeNumber = crosswalk.verifiedAbsoluteEpisodeNumber(video))
            val meta = MetaDetails(id = "tmdb:65942", type = "series", name = "Re:ZERO", anilistId = 21355,
                videos = listOf(enriched))
            val entry = requireNotNull(meta.animeEntryCoordinate(4, episode))
            assertEquals("anilist:189046", pluginLookupIdForScraper(meta, "tmdb:65942", true, true, entry.id))
            val context = buildPluginAnimeCallContext(true, "anilist-entry", 4, episode,
                enriched.absoluteEpisodeNumber, installment.displayTitle, 31240, crosswalk.malId,
                entry.id, null, entry.episode)
            assertEquals(episode.toString(), context["animeEpisode"])
            assertEquals((episode + 66).toString(), context["animeEpisodeAbsolute"])
            assertEquals("189046", context["anilistId"])

            // AnimeSalt/SaltAnime index episodes by season-local 1xN coordinates,
            // while HiAnime/Miruro use the selected AniList installment entry.
            val seasonLocal = buildPluginAnimeCallContext(true, "season-local", 4, episode,
                enriched.absoluteEpisodeNumber, "Re:ZERO -Starting Life in Another World-", 31240,
                crosswalk.malId, 21355, null)
            assertEquals("4", seasonLocal["animeSeason"])
            assertEquals(episode.toString(), seasonLocal["animeSeasonEpisode"])
            assertEquals(episode.toString(), seasonLocal["animeEpisode"])
            assertEquals((episode + 66).toString(), seasonLocal["animeEpisodeAbsolute"])
            assertEquals("21355", seasonLocal["anilistId"])
        }
    }

    private fun crosswalk(
        mediaId: Int,
        title: String,
        seasonYear: Int,
        malId: Int,
        episode: AniZipEpisode,
    ) = AniListEpisodeCrosswalk(
        media = anime(mediaId, "TV", title, seasonYear),
        episode = episode,
        malId = malId,
    )

    private fun anime(id: Int, format: String, title: String, seasonYear: Int? = null) = AniListMediaItem(
        id = id,
        format = format,
        seasonYear = seasonYear,
        title = AniListTitle(english = title, romaji = title),
    )
}
