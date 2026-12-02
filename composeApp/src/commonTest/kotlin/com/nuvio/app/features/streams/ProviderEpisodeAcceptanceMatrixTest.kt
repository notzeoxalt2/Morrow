package com.nuvio.app.features.streams

import com.nuvio.app.features.plugins.PluginRuntimeResult
import com.nuvio.app.features.plugins.PluginScraper
import com.nuvio.app.features.plugins.animeRequestType
import com.nuvio.app.features.plugins.episodeArgument
import com.nuvio.app.features.plugins.supportsAnimeRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Deterministic routing and coordinate regression matrix. These fixtures verify
 * the request contract used by providers; they do not contact streaming sites.
 */
class ProviderEpisodeAcceptanceMatrixTest {
    private data class ConventionalCase(
        val id: Int,
        val kind: String,
        val season: Int? = null,
        val episode: Int? = null,
    )

    private data class AnimeCase(
        val id: Int,
        val isSeries: Boolean,
        val season: Int? = null,
        val episode: Int? = null,
        val absoluteEpisode: Int? = null,
        val numbering: String? = null,
        val crossover: Boolean = false,
    )

    @Test
    fun `150 movie and series requests keep their declared route and episode`() {
        val movies = (1..75).map { ConventionalCase(id = it, kind = "movie") }
        val series = (1..75).map { index ->
            ConventionalCase(
                id = index,
                kind = "tv",
                season = (index % 8) + 1,
                episode = (index % 24) + 1,
            )
        }
        val cases = movies + series
        assertEquals(150, cases.size)

        cases.forEach { case ->
            val scraper = scraper(
                id = "matrix:${case.kind}-provider-${case.id}",
                supportedTypes = listOf(case.kind),
            )
            if (case.kind == "movie") {
                assertTrue(scraper.supportsType("movie"), "movie case ${case.id} must be routed to movie providers")
                assertTrue("movies" in scraper.sourceCategories(), "movie case ${case.id} must remain in movie filters")
                assertEquals("movie", scraper.animeRequestType(isSeries = false))
            } else {
                assertTrue(scraper.supportsType("tv"), "series case ${case.id} must be routed to TV providers")
                assertTrue("series" in scraper.sourceCategories(), "series case ${case.id} must remain in series filters")
                assertEquals("tv", scraper.animeRequestType(isSeries = true))

                val season = requireNotNull(case.season)
                val episode = requireNotNull(case.episode)
                val exact = result("Example Series S${season}E$episode")
                assertTrue(exact.matchesRequestedEpisode(season, episode), "series case ${case.id} exact coordinate rejected")
                assertFalse(exact.matchesRequestedEpisode(season, episode + 1), "series case ${case.id} adjacent episode accepted")
                assertFalse(exact.matchesRequestedEpisode(season + 1, episode), "series case ${case.id} wrong season accepted")
            }
        }
    }

    @Test
    fun `150 anime requests preserve seasonal and absolute coordinates and explicit anime film crossovers`() {
        val animeSeries = (1..100).map { index ->
            val season = ((index - 1) % 8) + 1
            val episode = ((index - 1) % 24) + 1
            AnimeCase(
                id = index,
                isSeries = true,
                season = season,
                episode = episode,
                absoluteEpisode = ((season - 1) * 24) + episode,
                numbering = if (index % 2 == 0) "absolute" else "season-local",
            )
        }
        val animeFilms = (1..50).map { index ->
            // Exercise anime-native adapters and movie-only crossover adapters.
            AnimeCase(
                id = index,
                isSeries = false,
                crossover = index % 2 == 0,
            )
        }
        val cases = animeSeries + animeFilms
        assertEquals(150, cases.size)

        cases.forEach { case ->
            val scraper = if (case.crossover) {
                // A movie adapter that explicitly declares Anime uses the Anime
                // route (generic movie providers use their own movie route).
                scraper(id = "matrix:movie-crossover-${case.id}", supportedTypes = listOf("movie", "anime"))
            } else {
                scraper(
                    id = "matrix:anime-provider-${case.id}",
                    supportedTypes = listOf("anime"),
                    numbering = case.numbering,
                )
            }
            assertTrue(
                scraper.supportsAnimeRoute(isSeries = case.isSeries),
                "anime case ${case.id} must be eligible for its content kind",
            )
            assertEquals(
                "anime",
                scraper.animeRequestType(isSeries = case.isSeries),
                "anime case ${case.id} must use the Anime route when Anime support is explicitly declared",
            )

            if (case.isSeries) {
                val season = requireNotNull(case.season)
                val episode = requireNotNull(case.episode)
                val absolute = requireNotNull(case.absoluteEpisode)
                val absoluteNumbering = case.numbering == "absolute"
                assertEquals(
                    if (absoluteNumbering) absolute else episode,
                    scraper.episodeArgument(episode, absolute, isAnime = true, season = season),
                    "anime series case ${case.id} sent the wrong provider episode number",
                )
                val expectedTitle = if (absoluteNumbering) {
                    "Example Anime S1E$absolute"
                } else {
                    "Example Anime S${season}E$episode"
                }
                val wrongTitle = if (absoluteNumbering) {
                    "Example Anime S1E${absolute + 1}"
                } else {
                    "Example Anime S${season}E${episode + 1}"
                }
                assertTrue(
                    result(expectedTitle).matchesRequestedAnimeEpisode(scraper, season, episode, absolute),
                    "anime series case ${case.id} exact coordinate rejected",
                )
                assertFalse(
                    result(wrongTitle).matchesRequestedAnimeEpisode(scraper, season, episode, absolute),
                    "anime series case ${case.id} incorrect coordinate accepted",
                )
            }
        }
    }

    @Test
    fun `absolute providers use mapped episode when local and absolute episode differ in season one`() {
        val absolute = scraper("matrix:flat-provider", listOf("anime"), numbering = "absolute")
        val requestedSeason = 1
        val requestedLocalEpisode = 23
        val verifiedAbsoluteEpisode = 24

        assertEquals(verifiedAbsoluteEpisode, absolute.episodeArgument(
            requestedLocalEpisode, verifiedAbsoluteEpisode, isAnime = true, season = requestedSeason,
        ))
        assertTrue(
            result("Mushoku Tensei Cour 2 S1E24").matchesRequestedAnimeEpisode(
                absolute, requestedSeason, requestedLocalEpisode, verifiedAbsoluteEpisode,
            ),
            "verified flat episode should match",
        )
        assertFalse(
            result("Mushoku Tensei S1E23").matchesRequestedAnimeEpisode(
                absolute, requestedSeason, requestedLocalEpisode, verifiedAbsoluteEpisode,
            ),
            "local episode must not be mistaken for the mapped flat episode",
        )
        assertFalse(
            result("Mushoku Tensei S1E24").matchesRequestedAnimeEpisode(
                absolute, requestedSeason, requestedLocalEpisode + 1, verifiedAbsoluteEpisode + 1,
            ),
            "neighboring flat episode must not pass via the requested local number",
        )
    }

    @Test
    fun `entry-numbered providers reject a local number when an entry crosswalk differs`() {
        val entryProvider = scraper("matrix:anikage", listOf("anime"), numbering = "anilist-entry")
        val exact = result("Mushoku Tensei Cour 2 S1E12")
        assertTrue(exact.matchesRequestedAnimeEpisode(entryProvider, 1, 23, 24, entryEpisode = 12))
        assertFalse(
            result("Mushoku Tensei S1E23").matchesRequestedAnimeEpisode(
                entryProvider, 1, 23, 24, entryEpisode = 12,
            ),
        )
        assertFalse(
            exact.matchesRequestedAnimeEpisode(entryProvider, 1, 24, 25, entryEpisode = 13),
            "the previous entry episode must not match the next requested episode",
        )
    }

    @Test
    fun `season-local providers do not get filtered by an unrelated AniList entry number`() {
        val animeSalt = scraper("matrix:animesalt", listOf("anime"), numbering = "season-local")
        val saltAnime = scraper("matrix:saltanime", listOf("anime"), numbering = "season-local")

        for (provider in listOf(animeSalt, saltAnime)) {
            assertTrue(
                result("Food Wars! S1E24").matchesRequestedAnimeEpisode(
                    provider, season = 1, episode = 24, absoluteEpisode = 24, entryEpisode = 23,
                ),
                "${provider.id} uses the selected season coordinate, not the AniList entry key",
            )
            assertFalse(
                result("Food Wars! S1E23").matchesRequestedAnimeEpisode(
                    provider, season = 1, episode = 24, absoluteEpisode = 24, entryEpisode = 23,
                ),
                "${provider.id} must still reject the adjacent episode",
            )
        }
    }

    private fun scraper(
        id: String,
        supportedTypes: List<String>,
        numbering: String? = null,
    ) = PluginScraper(
        id = id,
        repositoryUrl = "https://matrix.example/manifest.json",
        name = "Matrix Provider",
        description = "deterministic test fixture",
        version = "1",
        filename = "provider.js",
        supportedTypes = supportedTypes,
        enabled = true,
        manifestEnabled = true,
        animeEpisodeNumbering = numbering,
        code = "",
    )

    private fun result(title: String) = PluginRuntimeResult(
        title = title,
        url = "https://matrix.example/media.m3u8",
    )
}
