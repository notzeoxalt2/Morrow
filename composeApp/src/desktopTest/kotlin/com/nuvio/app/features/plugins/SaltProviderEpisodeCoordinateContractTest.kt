package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SaltProviderEpisodeCoordinateContractTest {
    private data class EpisodeCase(
        val title: String,
        val slug: String,
        val season: Int,
        val episode: Int,
        val absoluteEpisode: Int,
        val firstSiteEpisode: Int,
    )

    @Test
    fun `AnimeSalt and SaltAnime preserve requested coordinates for mapped season slugs`() = runBlocking {
        val providers = listOf(
            "animesalt" to "https://animesalt.cx",
            "saltanime" to "https://saltanime.in",
        )
        val episodes = listOf(
            EpisodeCase("Naruto", "naruto", 5, 41, 220, 180),
            EpisodeCase(
                "Mushoku Tensei: Jobless Reincarnation Cour 2",
                "mushoku-tensei-cour-2",
                1,
                24,
                24,
                1,
            ),
        )

        for ((providerId, originalRoot) in providers) {
            val code = loadProviderScript(providerId)
            for (episode in episodes) {
                val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
                server.createContext("/") { exchange ->
                    val path = exchange.requestURI.path
                    requestedPaths += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
                    if (path == "/media.mp4") {
                        exchange.responseHeaders.add("Content-Type", "video/mp4")
                        exchange.sendResponseHeaders(200, -1)
                    } else {
                        val episodePath = "/episode/${episode.slug}-${episode.season}x${episode.absoluteEpisode}"
                        val body = when {
                            path == "/" || path == "/search.php" ->
                                "<a href=\"/series/${episode.slug}\">${episode.title}</a>"
                            path == "/series/${episode.slug}" -> """
                                <h1>${episode.title}</h1>
                                <a href="/episode/${episode.slug}-${episode.season}x${episode.firstSiteEpisode}">First episode</a>
                                <a href="$episodePath">Requested episode</a>
                            """.trimIndent()
                            path == episodePath ->
                                "<a href=\"/series/${episode.slug}\">${episode.title}</a><iframe src=\"/media.mp4\"></iframe>"
                            else -> "not found"
                        }
                        exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                        exchange.sendResponseHeaders(if (body == "not found") 404 else 200, body.toByteArray().size.toLong())
                        exchange.responseBody.use { it.write(body.toByteArray()) }
                    }
                    exchange.close()
                }
                server.start()
                try {
                    val localRoot = "http://127.0.0.1:${server.address.port}"
                    val streams = PluginRuntime.executePlugin(
                        code = code.replace(originalRoot, localRoot),
                        tmdbId = "anilist:20",
                        mediaType = "tv",
                        season = episode.season,
                        episode = episode.episode,
                        scraperId = "season-coordinate-$providerId",
                        respectSearchPause = false,
                        callContext = mapOf(
                            "anilistId" to "20",
                            "animeTitle" to episode.title,
                            "animeEpisodeNumbering" to "season-local",
                            "animeSeason" to episode.season.toString(),
                            "animeSeasonEpisode" to episode.episode.toString(),
                            "animeEpisodeAbsolute" to episode.absoluteEpisode.toString(),
                            "animeEpisode" to episode.episode.toString(),
                        ),
                    )

                    val expectedPath = "/episode/${episode.slug}-${episode.season}x${episode.absoluteEpisode}"
                    val wrongAppCoordinatePath = "/episode/${episode.slug}-${episode.season}x${episode.episode}"
                    assertTrue(requestedPaths.contains(expectedPath),
                        "$providerId did not select the mapped site episode for ${episode.title}: $requestedPaths")
                    if (episode.absoluteEpisode != episode.episode) {
                        assertTrue(wrongAppCoordinatePath !in requestedPaths,
                            "$providerId queried the app coordinate as the site suffix: $requestedPaths")
                    }
                    assertEquals(1, streams.size, "$providerId did not resolve the matching media URL for ${episode.title}")
                    assertEquals("${episode.title} · S${episode.season} E${episode.episode}", streams.single().title,
                        "$providerId must report the requested season/episode, not the site's suffix")
                } finally {
                    server.stop(0)
                }
            }
        }
    }

    @Test
    fun `AnimeSalt accepts Ben 10 episode route alias but keeps season and episode exact`() = runBlocking {
        val originalRoot = "https://animesalt.cx"
        val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val body = when {
                path == "/" || path == "/search.php" ->
                    "<a href=\"/series/ben-10/\">Ben 10</a>"
                path == "/series/ben-10/" -> """<h1>Ben 10: Classic</h1>
                    <a href="javascript:void(0)" data-post="253" data-season="1">Season 1</a>
                    <a href="javascript:void(0)" data-post="253" data-season="4">Season 4</a>
                    <a href="/episode/ben-10-classic-1x1/">First</a>"""
                path == "/wp-admin/admin-ajax.php" -> when (exchange.requestURI.query.orEmpty()) {
                    "action=action_select_season&season=4&post=253" ->
                        (1..13).joinToString("") { number ->
                            "<a href=\"/episode/ben-10-classic-4x$number/\">Season four episode $number</a>"
                        }
                    else -> "not found"
                }
                path == "/episode/ben-10-classic-4x13/" ->
                    "<title>Ben 10: Classic 4x13 - Anime Salt</title><a href=\"/series/ben-10/\">Ben 10</a><iframe src=\"/media.mp4\"></iframe>"
                path == "/media.mp4" -> ""
                else -> "not found"
            }
            val isMedia = path == "/media.mp4"
            exchange.responseHeaders.add("Content-Type", if (isMedia) "video/mp4" else "text/html; charset=utf-8")
            exchange.sendResponseHeaders(if (body == "not found") 404 else 200,
                if (exchange.requestMethod == "HEAD" || isMedia) -1 else body.toByteArray().size.toLong())
            if (exchange.requestMethod != "HEAD" && !isMedia) exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localRoot = "http://127.0.0.1:${server.address.port}"
            val streams = PluginRuntime.executePlugin(
                code = loadProviderScript("animesalt").replace(originalRoot, localRoot),
                tmdbId = "Ben 10",
                mediaType = "tv",
                season = 4,
                episode = 13,
                scraperId = "animesalt-ben10-route-alias",
                respectSearchPause = false,
                callContext = mapOf(
                    "originalId" to "Ben 10",
                    "animeTitle" to "Ben 10",
                    "animeEpisodeNumbering" to "season-local",
                    "animeSeason" to "4",
                    "animeSeasonEpisode" to "13",
                    "animeEpisode" to "13",
                ),
            )

            assertTrue(requestedPaths.any { it.contains("action_select_season") && it.contains("season=4") },
                "AnimeSalt did not request the selected Ben 10 season: $requestedPaths")
            assertTrue("/episode/ben-10-classic-4x13/" in requestedPaths,
                "AnimeSalt rejected the real Ben 10 route alias: $requestedPaths")
            assertEquals(1, streams.size, "AnimeSalt did not resolve the selected Ben 10 episode")
            assertEquals("Ben 10 · S4 E13", streams.single().title)

            requestedPaths.clear()
            val wrongEpisode = PluginRuntime.executePlugin(
                code = loadProviderScript("animesalt").replace(originalRoot, localRoot),
                tmdbId = "Ben 10",
                mediaType = "tv",
                season = 4,
                episode = 12,
                scraperId = "animesalt-ben10-reject-wrong-episode",
                respectSearchPause = false,
                callContext = mapOf(
                    "originalId" to "Ben 10",
                    "animeTitle" to "Ben 10",
                    "animeEpisodeNumbering" to "season-local",
                    "animeSeason" to "4",
                    "animeSeasonEpisode" to "12",
                    "animeEpisode" to "12",
                ),
            )
            assertTrue(wrongEpisode.isEmpty(), "AnimeSalt must not relabel Ben 10 S4E13 as S4E12")
            assertTrue("/episode/ben-10-classic-4x13/" !in requestedPaths,
                "Wrong episode request played the S4E13 route: $requestedPaths")
        } finally {
            server.stop(0)
        }
    }

    private fun loadProviderScript(providerId: String): String {
        val repo = System.getenv("MORROW_ANIME_REPO")?.takeIf(String::isNotBlank)?.let(::File)
        val repositoryScript = repo?.resolve("providers/$providerId.js")
        if (repositoryScript?.isFile == true) return repositoryScript.readText()
        return requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/$providerId.js",
        )) { "Missing preview adapter: $providerId" }.bufferedReader().use { it.readText() }
    }
}
