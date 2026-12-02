package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue

class MiruroCurrentHostContractTest {
    private fun miruroProviderCode(): String {
        val liveFeedCopy = System.getenv("MORROW_ANIME_REPO")
            ?.let { File(it, "providers/miruro.js") }
            ?.takeIf(File::isFile)
        return liveFeedCopy?.readText() ?: requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/miruro.js",
        )).bufferedReader().use { it.readText() }
    }

    @Test
    fun `offers a clearly labeled Miruro search handoff when catalog API is blocked`() = runBlocking {
        val code = miruroProviderCode()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = "<html><title>Access denied</title></html>"
            exchange.responseHeaders.add("Content-Type", "text/html; charset=UTF-8")
            exchange.sendResponseHeaders(403, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localBase = "http://127.0.0.1:${server.address.port}"
            assertTrue(code.contains("const MIRURO_SITE = 'https://www.miruro.to'"))
            val localCode = code
                .replace("https://www.miruro.to", localBase)
                .replace("https://miruro.to", localBase)
                .replace("https://www.miruro.cx", localBase)
                .replace("https://miruro.cx", localBase)
            val streams = PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:21355",
                mediaType = "tv",
                season = 1,
                episode = 25,
                scraperId = "miruro-blocked-api-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21355",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                    "animeEpisode" to "25",
                ),
            )

            assertEquals(1, streams.size, "A blocked API should offer the public UI search handoff")
            val fallback = streams.single()
            assertEquals("external", fallback.type)
            assertTrue(fallback.name.orEmpty().contains("API blocked"))
            assertTrue(fallback.title.orEmpty().contains("S1 E25"))
            assertTrue(fallback.url.startsWith("http://127.0.0.1:${server.address.port}/search?query="))
            assertTrue(fallback.url.contains("Re%3AZERO"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `uses exact AniList installment and local episode instead of TMDB season coordinates`() = runBlocking {
        val code = miruroProviderCode()
        val requested = java.util.Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val dubTrack = """{"track":"dub","providers":[{"provider":"Miruro","headers":{},"subtitles":[],"servers":[{"server":"sun DL","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-dub-sun.mp4","format":"mp4","quality":"720p"}]},{"server":"bee","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-dub-bee.mp4","format":"mp4","quality":"720p"}]},{"server":"hop","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-dub-hop.mp4","format":"mp4","quality":"720p"}]},{"server":"bun EMBED","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-dub-bun.mp4","format":"mp4","quality":"720p"}]}]}]}"""
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            requested += path + if (query.isBlank()) "" else "?$query"
            val body = when {
                path == "/3/tv/987" ->
                    """{"name":"Re:ZERO -Starting Life in Another World-","original_name":"Re:Zero kara Hajimeru Isekai Seikatsu","first_air_date":"2016-04-04"}"""
                path == "/3/tv/987/season/2/episode/1" ->
                    """{"season_number":2,"episode_number":1,"name":"TMDB's different cour episode","air_date":"2020-07-08"}"""
                path == "/api/v1/anime" ->
                    """{"data":[{"id":"rezero-s2-part-2","external_ids":{"anilist":["119661"]},"title":{"english":"Re:ZERO -Starting Life in Another World- Season 2 Part 2"},"format":"TV","season_year":2021,"episode_count":12}]}"""
                path == "/api/v1/anime/rezero-s2-part-2/episodes/1/play" ->
                    """{"episode_number":1,"tracks":[{"track":"sub","providers":[{"provider":"Miruro","headers":{},"subtitles":[],"servers":[{"server":"sun DL S-SUB","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-sun.mp4","format":"mp4","quality":"720p"}]},{"server":"sun DL H-SUB","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-sun-hard.mp4","format":"mp4","quality":"720p"}]},{"server":"bee S-SUB","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-bee.mp4","format":"mp4","quality":"720p"}]},{"server":"hop S-SUB","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-hop.mp4","format":"mp4","quality":"720p"}]},{"server":"kiwi DL H-SUB","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-kiwi.mp4","format":"mp4","quality":"720p"}]},{"server":"bun EMBED S-SUB","headers":{},"streams":[{"url":"https://cdn.example.test/rezero-s2p2-e1-bun.mp4","format":"mp4","quality":"720p"}]}]}]}]}"""
                else -> "{}"
            }
            val responseBody = if (path.endsWith("/play") && body.contains("rezero-s2p2-e1-bun.mp4")) {
                body.dropLast(2) + "," + dubTrack + "]}"
            } else body
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, responseBody.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(responseBody.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localBase = "http://127.0.0.1:${server.address.port}"
            val localCode = "globalThis.TMDB_API_KEY='test-key';\n" + code
                .replace("https://www.miruro.to", localBase)
                .replace("https://miruro.to", localBase)
                .replace("https://www.miruro.cx", localBase)
                .replace("https://miruro.cx", localBase)
                .replace("https://api.themoviedb.org/3", "$localBase/3")
            val streams = PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "987",
                mediaType = "tv",
                season = 2,
                episode = 1,
                scraperId = "miruro-season-installment-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "119661",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World- Season 2 Part 2",
                    "animeEpisodeNumbering" to "anilist-entry",
                    "animeEpisode" to "1",
                ),
            )

            assertEquals(10, streams.size, "Miruro's six subtitle and four dub server choices should all be surfaced: $streams")
            assertTrue(streams.first().title.contains("S2 E1"))
            assertEquals(
                setOf("sun DL S-SUB", "sun DL H-SUB", "bee S-SUB", "hop S-SUB", "kiwi DL H-SUB", "bun EMBED S-SUB"),
                streams.filter { it.language == "ja" }.map { it.name.orEmpty().substringAfter("Miruro | Miruro / ").substringBefore(" [SUB]") }.toSet(),
            )
            assertEquals(
                setOf("sun DL", "bee", "hop", "bun EMBED"),
                streams.filter { it.language == "en" }.map { it.name.orEmpty().substringAfter("Miruro | Miruro / ").substringBefore(" [DUB]") }.toSet(),
            )
            assertTrue(streams.all { it.title.contains("S2 E1") })
            assertTrue(streams.any { it.url.endsWith("rezero-s2p2-e1-kiwi.mp4") })
            assertEquals(6, streams.count { it.language == "ja" }, "All six subtitle server choices should be tagged as Japanese: $streams")
            assertEquals(4, streams.count { it.language == "en" }, "All four dub server choices should be tagged as English: $streams")
            assertTrue(streams.all { it.language in setOf("ja", "en") })
            assertTrue(requested.any { it == "/api/v1/anime/rezero-s2-part-2/episodes/1/play" }, "Miruro local episode 1 was not requested: $requested")
            assertTrue(requested.none { it.startsWith("/3/tv/987/season/2/episode/1") }, "TMDB season coordinates must not override an exact AniList installment: $requested")
        } finally {
            server.stop(0)
        }
    }
}
