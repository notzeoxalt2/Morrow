package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SeasonLocalProviderEpisodeTest {
    @Test
    fun `hianime requests the mapped sequel episode and refuses an unmapped later season`() = runBlocking {
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/hianime-site.js",
        )).bufferedReader().use { it.readText() }
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requested += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val body = when (path) {
                "/search" -> """<div class="flw-item"><a class="dynamic-name" href="/attack-on-titan-season-2-865" title="Attack on Titan Season 2"></a><span class="fdi-item">TV</span></div>"""
                "/api/theme/episode/list/865" -> """{"html":"<a data-number='12' data-id='season2-final' href='/watch/season2-final'>Episode 12</a>"}"""
                "/api/theme/episode/servers" -> """{"html":""}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", if (path == "/search") "text/html" else "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val local = code.replace("https://hianime.at", "http://127.0.0.1:${server.address.port}")
            val mapped = mapOf("anilistId" to "20958", "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry", "animeEpisode" to "12")
            PluginRuntime.executePlugin(local, "anilist:20958", "tv", 2, 12, "hianime-site", respectSearchPause = false, callContext = mapped)
            assertTrue(requested.any { it == "/api/theme/episode/servers?episodeId=season2-final" }, "$requested")
            requested.clear()
            PluginRuntime.executePlugin(local, "anilist:16498", "tv", 2, 37, "hianime-site", respectSearchPause = false,
                callContext = mapped + mapOf("animeTitle" to "Attack on Titan", "animeEpisodeNumbering" to "absolute", "animeEpisode" to "37"))
            assertTrue(requested.isEmpty(), "Unmapped later season requested a catalog: $requested")
        } finally { server.stop(0) }
    }
    @Test
    fun `animegg selects the mapped sequel and refuses unmapped later seasons`() = runBlocking {
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/animegg.js",
        )).bufferedReader().use { it.readText() }
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requested += path
            val body = when (path) {
                "/search/" -> """<a class="mse" href="/series/attack-on-titan-season-2"><h2>Attack on Titan Season 2</h2></a>"""
                "/series/attack-on-titan-season-2" -> """<a class="anm_det_pop" href="/attack-on-titan-season-2-episode-12">12</a>"""
                else -> "<html></html>"
            }
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val local = code.replace("https://www.animegg.org", "http://127.0.0.1:${server.address.port}")
            val mapped = mapOf("anilistId" to "20958", "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry", "animeEpisode" to "12")
            PluginRuntime.executePlugin(local, "anilist:20958", "tv", 2, 12, "animegg", respectSearchPause = false, callContext = mapped)
            assertTrue(requested.contains("/attack-on-titan-season-2-episode-12"), "$requested")
            requested.clear()
            PluginRuntime.executePlugin(local, "anilist:16498", "tv", 2, 37, "animegg", respectSearchPause = false,
                callContext = mapped + mapOf("animeTitle" to "Attack on Titan", "animeEpisodeNumbering" to "absolute", "animeEpisode" to "37"))
            assertTrue(requested.isEmpty(), "Unmapped later season requested a catalog: $requested")
        } finally { server.stop(0) }
    }
    @Test
    fun `kickassanime uses the mapped sequel entry and rejects unmapped later seasons`() = runBlocking {
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/kickassanime.js",
        )).bufferedReader().use { it.readText() }
        val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val body = when (path) {
                "/api/fsearch" -> """{"result":[{"title_en":"Attack on Titan Season 2","type":"tv","slug":"attack-season-2"}]}"""
                "/api/show/attack-season-2/episodes" -> """{"result":[{"episode_number":12,"slug":"scream"}]}"""
                "/api/show/attack-season-2/episode/ep-12-scream" -> """{"show_slug":"attack-season-2","episode_number":12,"servers":[]}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
        }
        server.start()
        try {
            val localRoot = "http://127.0.0.1:${server.address.port}"
            val localCode = code.replace("https://kaa.lt", localRoot)
            val mapped = mapOf("anilistId" to "20958", "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry", "animeEpisode" to "12")
            PluginRuntime.executePlugin(localCode, "anilist:20958", "tv", 2, 12, "kickassanime", respectSearchPause = false, callContext = mapped)
            assertTrue(requestedPaths.contains("/api/show/attack-season-2/episode/ep-12-scream"), "$requestedPaths")
            requestedPaths.clear()
            PluginRuntime.executePlugin(localCode, "anilist:16498", "tv", 2, 37, "kickassanime", respectSearchPause = false,
                callContext = mapped + mapOf("anilistId" to "16498", "animeTitle" to "Attack on Titan", "animeEpisodeNumbering" to "absolute", "animeEpisode" to "37"))
            assertTrue(requestedPaths.isEmpty(), "An unmapped later season should not request a possibly wrong title: $requestedPaths")
        } finally { server.stop(0) }
    }
    @Test
    fun `season local providers request season two episode one instead of franchise episode one`() = runBlocking {
        val classLoader = requireNotNull(javaClass.classLoader)
        val providers = listOf(
            "animesalt" to "https://animesalt.cx",
            "saltanime" to "https://saltanime.in",
            "animeworld" to "https://watchanimeworld.one",
        )

        providers.forEach { (providerId, originalRoot) ->
            val code = requireNotNull(
                classLoader.getResourceAsStream("morrow-provider-preview/providers/$providerId.js"),
            ) { "Missing preview adapter: $providerId" }.bufferedReader().use { it.readText() }
            val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val path = exchange.requestURI.path
                requestedPaths += path
                val body = when {
                    path == "/" || path == "/search.php" ->
                        "<a href=\"/series/naruto\">Naruto</a>"
                    path == "/series/naruto" -> """
                        <h1>Naruto</h1>
                        <a href="/episode/naruto-1x1">Episode 1</a>
                        <a href="/episode/naruto-2x1">Season 2 Episode 1</a>
                    """.trimIndent()
                    path == "/episode/naruto-2x1" -> "<a href=\"/series/naruto\">Naruto</a>"
                    else -> "not found"
                }
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(if (body == "not found") 404 else 200, body.toByteArray().size.toLong())
                exchange.responseBody.use { it.write(body.toByteArray()) }
                exchange.close()
            }
            server.start()
            try {
                val localRoot = "http://127.0.0.1:${server.address.port}"
                PluginRuntime.executePlugin(
                    code = code.replace(originalRoot, localRoot),
                    tmdbId = "anilist:20",
                    mediaType = "tv",
                    season = 2,
                    episode = 1,
                    scraperId = "season-local-$providerId",
                    respectSearchPause = false,
                    callContext = mapOf(
                        "anilistId" to "20",
                        "animeTitle" to "Naruto",
                        "animeEpisodeNumbering" to "season-local",
                        "animeSeason" to "2",
                        "animeSeasonEpisode" to "1",
                        "animeEpisodeAbsolute" to "14",
                        "animeEpisode" to "1",
                    ),
                )

                assertTrue(
                    requestedPaths.contains("/episode/naruto-2x1"),
                    "$providerId did not request S2E1: $requestedPaths",
                )
                assertFalse(
                    requestedPaths.contains("/episode/naruto-1x1"),
                    "$providerId requested the first franchise episode for S2E1",
                )
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun `animeworld keeps requested season-local label for franchise-numbered site URL`() = runBlocking {
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/animeworld.js",
        )).bufferedReader().use { it.readText() }
        val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val body = when (path) {
                "/" -> "<a href=\"/series/naruto\">Naruto</a>"
                "/series/naruto" -> """
                    <h1>Naruto</h1>
                    <a href="/episode/naruto-5x220">Episode 220</a>
                """.trimIndent()
                "/episode/naruto-5x220" -> """
                    <a href="/series/naruto">Naruto</a>
                    <iframe src="http://127.0.0.1:${server.address.port}/naruto-5x220.m3u8"></iframe>
                """.trimIndent()
                "/naruto-5x220.m3u8" -> "#EXTM3U\n#EXTINF:10,\nsegment.ts\n#EXT-X-ENDLIST"
                else -> "not found"
            }
            exchange.responseHeaders.add("Content-Type", if (path.endsWith(".m3u8")) "application/vnd.apple.mpegurl" else "text/html; charset=utf-8")
            exchange.sendResponseHeaders(if (body == "not found") 404 else 200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val streams = PluginRuntime.executePlugin(
                code = code.replace("https://watchanimeworld.one", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:20",
                mediaType = "anime",
                season = 5,
                episode = 41,
                scraperId = "animeworld-franchise-numbered",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "20",
                    "animeTitle" to "Naruto",
                    "animeEpisodeNumbering" to "season-local",
                    "animeSeason" to "5",
                    "animeSeasonEpisode" to "41",
                    "animeEpisodeAbsolute" to "220",
                    "animeEpisode" to "41",
                ),
            )

            assertTrue(requestedPaths.contains("/episode/naruto-5x220"), "$requestedPaths")
            assertTrue(streams.any { it.title.contains("S5 E41") }, "Wrong requested-episode label: ${streams.map { it.title }}")
            assertFalse(streams.any { it.title.contains("S5 E220") }, "Franchise number leaked into label: ${streams.map { it.title }}")
        } finally {
            server.stop(0)
        }
    }
}
