package com.nuvio.app.features.streams

import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Real title and provider-ID regression set from AniList, TVMaze and IMDb.
 * It validates app-side ID/type/episode routing, not third-party playback availability.
 */
class RealCatalogRoutingDesktopTest {
    @Test
    fun `308 real catalog entries retain correct route and episode coordinates`() {
        val fixtures = loadFixtures()
        assertEquals(308, fixtures.size)
        assertEquals(156, fixtures.count { it.kind == "anime-series" || it.kind == "anime-film" })
        assertEquals(76, fixtures.count { it.kind == "tv-series" })
        assertEquals(76, fixtures.count { it.kind == "movie" })
        assertEquals(
            308,
            fixtures.map { listOf(it.kind, it.id, it.season, it.episode) }.distinct().size,
            "Every catalog row must describe a distinct title/installment/episode coordinate",
        )
        val ben10 = fixtures.single { it.id == "imdb:tt0760437" }
        assertEquals("tv-series", ben10.kind)
        assertEquals("Ben 10", ben10.title)
        assertEquals(4, ben10.season)
        assertEquals(13, ben10.episode)
        val doraemon = fixtures.single { it.id == "imdb:tt29402528" }
        assertEquals("movie", doraemon.kind)
        assertEquals("Doraemon the Movie: Nobita's Earth Symphony", doraemon.title)
        assertEquals(null, doraemon.season)
        assertEquals(null, doraemon.episode)
        val animeSeries = fixtures.filter { it.kind == "anime-series" }
        assertTrue(animeSeries.any { (it.season ?: 0) > 1 }, "Anime routing fixture must include later seasons")
        val attackSeasonTwo = animeSeries.single { it.id == "anilist:20958" }
        assertEquals(2, attackSeasonTwo.season)
        assertEquals(12, attackSeasonTwo.episode)
        assertEquals(37, attackSeasonTwo.absoluteEpisode)
        val attackSeasonThreePartTwo = animeSeries.single { it.id == "anilist:104578" }
        assertEquals(3, attackSeasonThreePartTwo.season)
        assertEquals(22, attackSeasonThreePartTwo.episode)
        assertEquals(59, attackSeasonThreePartTwo.absoluteEpisode)
        assertEquals(10, attackSeasonThreePartTwo.entryEpisode)

        val manifest = AddonManifest(
            id = "real-catalog-audit",
            name = "Real catalog routing audit",
            description = "",
            version = "1",
            resources = listOf(
                AddonResource("stream", listOf("anime"), listOf("anilist:")),
                AddonResource("stream", listOf("series"), listOf("imdb:")),
                AddonResource("stream", listOf("movie"), listOf("imdb:")),
            ),
            types = listOf("anime", "series", "movie"),
            transportUrl = "https://addon.example/manifest.json",
        )

        assertEquals(
            listOf(AddonStreamRequest("series", "imdb:tt0760437:4:13")),
            manifest.streamRequests(
                type = "series",
                videoId = ben10.id,
                mediaLookupId = ben10.id,
                season = ben10.season,
                episode = ben10.episode,
            ),
            "Ben 10 S4E13 must keep the selected season-local coordinates",
        )
        assertEquals(
            listOf(AddonStreamRequest("movie", doraemon.id)),
            manifest.streamRequests(
                type = "movie",
                videoId = doraemon.id,
                mediaLookupId = doraemon.id,
                animeIsSeries = false,
            ),
            "The animated movie must use a movie route, not an episode request",
        )

        fixtures.forEach { item ->
            val requests = when (item.kind) {
                "anime-film" -> manifest.streamRequests(
                    type = "anime",
                    videoId = item.id,
                    animeLookupId = item.id,
                    animeIsSeries = false,
                )
                "anime-series" -> manifest.streamRequests(
                    type = "anime",
                    videoId = item.id,
                    animeLookupId = item.id,
                    season = item.season,
                    episode = item.episode,
                    absoluteAnimeEpisode = item.absoluteEpisode,
                    animeEpisodeNumbering = item.numbering,
                    animeIsSeries = true,
                )
                "tv-series" -> manifest.streamRequests(
                    type = "series",
                    videoId = item.id,
                    mediaLookupId = item.id,
                    season = item.season,
                    episode = item.episode,
                )
                "movie" -> manifest.streamRequests(
                    type = "movie",
                    videoId = item.id,
                    mediaLookupId = item.id,
                    animeIsSeries = false,
                )
                else -> error("Unknown real catalog fixture kind '${item.kind}' for ${item.title}")
            }

            val expected = when (item.kind) {
                "anime-film", "movie" -> listOf(
                    AddonStreamRequest(if (item.kind == "movie") "movie" else "anime", item.id),
                )
                "anime-series" -> listOf(
                    AddonStreamRequest(
                        "anime",
                        if (item.numbering == "absolute") {
                            "${item.id}:1:${item.absoluteEpisode}"
                        } else {
                            "${item.id}:${item.season}:${item.episode}"
                        },
                    ),
                )
                "tv-series" -> listOf(
                    AddonStreamRequest("series", "${item.id}:${item.season}:${item.episode}"),
                )
                else -> error("Unknown real catalog fixture kind '${item.kind}'")
            }
            assertEquals(expected, requests, "wrong route or episode request for ${item.title} (${item.id})")

            when (item.kind) {
                "anime-series" -> {
                    val label = if (item.numbering == "absolute") {
                        "${item.title} S1E${item.absoluteEpisode}"
                    } else {
                        "${item.title} S${item.season}E${item.episode}"
                    }
                    val exact = stream(label)
                    assertTrue(
                        exact.matchesRequestedAnimeEpisode(
                            season = item.season,
                            episode = item.episode,
                            absoluteEpisode = item.absoluteEpisode,
                            numbering = item.numbering,
                        ),
                        "valid episode rejected for ${item.title}",
                    )
                    assertFalse(
                        exact.matchesRequestedAnimeEpisode(
                            season = item.season,
                            episode = requireNotNull(item.episode) + 1,
                            absoluteEpisode = item.absoluteEpisode?.plus(1),
                            numbering = item.numbering,
                        ),
                        "adjacent episode accepted for ${item.title}",
                    )
                }
                "tv-series" -> {
                    val exact = stream("${item.title} S${item.season}E${item.episode}")
                    assertTrue(exact.matchesRequestedEpisode(item.season, item.episode), "valid episode rejected for ${item.title}")
                    assertFalse(
                        exact.matchesRequestedEpisode(requireNotNull(item.season) + 1, requireNotNull(item.episode)),
                        "wrong season accepted for ${item.title}",
                    )
                }
            }
        }
    }

    private fun loadFixtures(): List<RealTitle> {
        val input = requireNotNull(javaClass.classLoader.getResourceAsStream("real-catalog-routing.tsv"))
        return input.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("kind\t") }
                .map { line ->
                    val columns = line.split('\t')
                    require(columns.size == 9) { "Malformed real catalog row: $line" }
                    RealTitle(
                        kind = columns[0],
                        id = columns[1],
                        title = columns[2],
                        season = columns[3].toIntOrNull(),
                        episode = columns[4].toIntOrNull(),
                        absoluteEpisode = columns[5].toIntOrNull(),
                        numbering = columns[6].ifBlank { null },
                        entryEpisode = columns[8].toIntOrNull(),
                    )
                }
                .toList()
        }
    }

    private fun stream(name: String) = StreamItem(
        name = name,
        url = "https://media.example/video.m3u8",
        addonName = "Real catalog test",
        addonId = "real-catalog-test",
    )

    private data class RealTitle(
        val kind: String,
        val id: String,
        val title: String,
        val season: Int?,
        val episode: Int?,
        val absoluteEpisode: Int?,
        val numbering: String?,
        val entryEpisode: Int?,
    )
}
