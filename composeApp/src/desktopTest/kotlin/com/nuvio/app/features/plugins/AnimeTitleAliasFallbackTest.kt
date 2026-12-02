package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Collections
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnimeTitleAliasFallbackTest {
    @Test
    fun `ANIMEGG retries a title alias and requests the exact mapped sequel episode`() = runBlocking {
        val code = loadProvider("animegg")
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            val searchTitle = query.substringAfter("q=", "").let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
            requested += "$path?$query"
            val body = when {
                path == "/search/" && searchTitle == "Attack on Titan Season 2 English" -> "<html></html>"
                path == "/search/" && searchTitle == "Shingeki no Kyojin Season 2" ->
                    """<a class="mse" href="/series/aot-season-2"><h2>Shingeki no Kyojin Season 2</h2></a>"""
                path == "/series/aot-season-2" ->
                    """<a class="anm_det_pop" href="/attack-on-titan-season-2-episode-12">12</a>"""
                else -> "<html></html>"
            }
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val context = mapOf(
                "anilistId" to "20958",
                "animeTitle" to "Attack on Titan Season 2 English",
                "animeTitleAliases" to "[\"Shingeki no Kyojin Season 2\"]",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "2",
                "animeSeasonEpisode" to "12",
                "animeEpisode" to "12",
            )
            PluginRuntime.executePlugin(
                code = code.replace("https://www.animegg.org", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:20958",
                mediaType = "tv",
                season = 2,
                episode = 12,
                scraperId = "animegg-alias-season-contract",
                respectSearchPause = false,
                callContext = context,
            )
            assertTrue(requested.any { it.contains("q=Attack%20on%20Titan%20Season%202%20English") }, "$requested")
            assertTrue(requested.any { it.contains("q=Shingeki%20no%20Kyojin%20Season%202") }, "$requested")
            assertTrue(requested.contains("/attack-on-titan-season-2-episode-12?"), "$requested")
            assertTrue(requested.none { it.contains("episode-1?") }, "ANIMEGG requested a different episode: $requested")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `Anikoto retries a title alias and requests the exact mapped sequel episode`() = runBlocking {
        val code = loadProvider("anikototv")
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            requested += "$path?$query"
            val keyword = query.substringAfter("keyword=", "").let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
            val body = when {
                path == "/filter" && keyword == "ReZero Season 4 English" -> "<html></html>"
                path == "/filter" && keyword == "Re:ZERO -Starting Life in Another World- Season 4" -> """
                    <div id="list-items" class="ani items">
                      <div class="item "><div class="inner">
                        <div class="ani poster tip" data-tip="8738">
                          <a href="https://anikototv.to/watch/re-zero-starting-life-in-another-world-season-4-4hk9h/ep-1">
                            <img src="https://cdn.anipixcdn.co/thumbnail/re-zero.jpg" alt="Re:ZERO -Starting Life in Another World- Season 4" />
                            <div class="meta"><div class="inner"><div class="right">TV</div></div></div>
                          </a>
                        </div>
                        <div class="info"><div class="b1">
                          <a class="name d-title" href="https://anikototv.to/watch/re-zero-starting-life-in-another-world-season-4-4hk9h/ep-1" data-jp="Re:Zero kara Hajimeru Isekai Seikatsu 4th Season">Re:ZERO -Starting Life in Another World- Season 4</a>
                        </div></div>
                      </div></div>
                    </div>
                """.trimIndent()
                path == "/ajax/episode/list/8738" ->
                    """{"status":200,"result":"<a data-num='19' data-ids='s4e19'>Episode 19</a>"}"""
                path == "/ajax/server/list" -> """{"status":200,"result":""}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", if (path.startsWith("/ajax/")) "application/json" else "text/html")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val context = mapOf(
                "anilistId" to "189046",
                "animeTitle" to "ReZero Season 4 English",
                "animeTitleAliases" to "[\"Re:ZERO -Starting Life in Another World- Season 4\"]",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "19",
                "animeEpisode" to "19",
            )
            PluginRuntime.executePlugin(
                code = code.replace("https://anikototv.to", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:189046",
                mediaType = "tv",
                season = 4,
                episode = 19,
                scraperId = "anikoto-alias-season-contract",
                respectSearchPause = false,
                callContext = context,
            )
            assertTrue(requested.any { it.contains("keyword=ReZero%20Season%204%20English") }, "$requested")
            assertTrue(requested.any { it.contains("keyword=Re%3AZERO%20-Starting%20Life%20in%20Another%20World-%20Season%204") }, "$requested")
            assertTrue(requested.contains("/ajax/episode/list/8738?style=list"), "$requested")
            assertTrue(requested.none { it.contains("/ajax/episode/list/1?") }, "Anikoto requested a different entry: $requested")
            assertTrue(requested.any { it.contains("servers=s4e19") }, "Anikoto did not resolve the requested S4E19 server list: $requested")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `Anikoto manifest uses AniList installment-local episode numbering`() {
        val manifestText = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/manifest.json",
        )).bufferedReader().use { it.readText() }
        val providers = Json.parseToJsonElement(manifestText).jsonObject.getValue("scrapers").jsonArray
        val provider = providers.single { it.jsonObject.getValue("id").jsonPrimitive.content == "anikoto-site" }
        assertEquals("anilist-entry", provider.jsonObject.getValue("animeEpisodeNumbering").jsonPrimitive.content)
    }

    @Test
    fun `KickAssAnime retries title aliases and keeps the exact mapped sequel episode`() = runBlocking {
        val code = loadProvider("kickassanime")
        val requestedTitles = Collections.synchronizedList(mutableListOf<String>())
        val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val body = if (path == "/api/fsearch") {
                val payload = exchange.requestBody.bufferedReader().use { it.readText() }
                val title = Regex("\\\"query\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"").find(payload)?.groupValues?.get(1).orEmpty()
                requestedTitles += title
                if (title == "Attack on Titan Season 2 English") """{"result":[]}"""
                else """{"result":[{"title_en":"Attack on Titan Season 2","type":"tv","slug":"aot-season-2"}]}"""
            } else when (path) {
                "/api/show/aot-season-2/episodes" -> """{"result":[{"episode_number":12,"slug":"scream"}]}"""
                "/api/show/aot-season-2/episode/ep-12-scream" -> """{"show_slug":"aot-season-2","episode_number":12,"servers":[]}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val context = mapOf(
                "anilistId" to "20958",
                "animeTitle" to "Attack on Titan Season 2 English",
                "animeTitleAliases" to "[\"Attack on Titan Season 2\"]",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "2",
                "animeSeasonEpisode" to "12",
                "animeEpisode" to "12",
            )
            PluginRuntime.executePlugin(
                code = code.replace("https://kaa.lt", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:20958",
                mediaType = "tv",
                season = 2,
                episode = 12,
                scraperId = "kaa-alias-season-contract",
                respectSearchPause = false,
                callContext = context,
            )
            assertTrue(requestedTitles.contains("Attack on Titan Season 2 English"), "$requestedTitles")
            assertTrue(requestedTitles.contains("Attack on Titan Season 2"), "$requestedTitles")
            assertTrue(requestedPaths.contains("/api/show/aot-season-2/episode/ep-12-scream"), "$requestedPaths")
            assertTrue(requestedPaths.none { it.contains("/episodes?ep=1&") }, "KickAssAnime requested the wrong episode: $requestedPaths")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `AnimeHeaven retries title aliases and still selects the exact requested episode`() = runBlocking {
        val code = loadProvider("animeheaven")
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            requested += "$path?$query"
            val decodedQuery = query.substringAfter("s=", "").let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
            val body = when {
                path == "/search.php" && decodedQuery == "Re Zero English Season 2" -> "<html></html>"
                path == "/search.php" && decodedQuery == "Re Zero Romaji" ->
                    """<div class="similarname"><a href="anime.php?id=rezero">Re Zero Romaji</a></div>"""
                path == "/anime.php" -> """
                    <div class="infotitle">Re Zero Romaji</div>
                    <a id="0123456789abcdef0123456789abcdef"><div class="trackep0 watch"></div><div class="watch2">4</div></a>
                """.trimIndent()
                path == "/gate.php" -> "<html>selected gate</html>"
                else -> "not found"
            }
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(if (body == "not found") 404 else 200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            PluginRuntime.executePlugin(
                code = code.replace("https://animeheaven.me", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:20",
                mediaType = "anime",
                season = 2,
                episode = 4,
                scraperId = "animeheaven-alias-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "20",
                    "animeTitle" to "Re Zero English Season 2",
                    "animeTitleAliases" to "[\"Re Zero Romaji\"]",
                    "animeEpisodeNumbering" to "season-local",
                    "animeSeason" to "2",
                    "animeSeasonEpisode" to "4",
                    "animeEpisode" to "4",
                ),
            )

            assertTrue(requested.any { it.contains("s=Re%20Zero%20English%20Season%202") }, "$requested")
            assertTrue(requested.any { it.contains("s=Re%20Zero%20Romaji") }, "$requested")
            assertTrue(requested.contains("/anime.php?id=rezero"), "$requested")
            assertTrue(requested.contains("/gate.php?"), "The exact episode gate was not requested: $requested")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `Anikage retries a known title alias but keeps AniList identity and episode`() = runBlocking {
        val code = loadProvider("anikage")
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        lateinit var mediaUrl: String
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            requested += "$path?$query"
            val searchTitle = query.substringAfter("q=", "").let {
                URLDecoder.decode(it, StandardCharsets.UTF_8)
            }
            val body = when {
                path == "/api/media/anime/search" && searchTitle == "Re Zero English Season 4" -> """{"data":[]}"""
                path == "/api/media/anime/search" && searchTitle == "Re:Zero kara Hajimeru Isekai Seikatsu" ->
                    """{"data":[{"id":481,"anilistId":189046,"format":"TV","slug":"rezero-season-4"}]}"""
                path == "/api/media/anime/rezero-season-4/episodes/4/servers" ->
                    """{"servers":[{"id":"koto","providerId":"koto","subTypes":["sub"]}]}"""
                path == "/api/media/anime/rezero-season-4/episodes/4/sources" ->
                    """{"subType":"sub","sources":[{"url":"$mediaUrl","isM3U8":true,"label":"HLS"}]}"""
                path == "/media/master.m3u8" -> {
                    exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
                    "#EXTM3U\n#EXTINF:10,\nsegment.ts\n"
                }
                path == "/media/segment.ts" -> {
                    exchange.responseHeaders.add("Content-Type", "video/mp2t")
                    "transport-stream-segment"
                }
                else -> "{}"
            }
            if (path.startsWith("/api/")) exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        mediaUrl = "http://127.0.0.1:${server.address.port}/media/master.m3u8"
        try {
            val context = mapOf(
                "anilistId" to "189046",
                "animeTitle" to "Re Zero English Season 4",
                "animeTitleAliases" to "[\"Re:Zero kara Hajimeru Isekai Seikatsu\"]",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "4",
                "animeEpisode" to "4",
            )
            val sources = PluginRuntime.executePlugin(
                code = code.replace("https://anikage.cc", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:189046",
                mediaType = "anime",
                season = 4,
                episode = 4,
                scraperId = "anikage-alias-contract",
                respectSearchPause = false,
                callContext = context,
            )

            assertTrue(requested.any { it.contains("q=Re%20Zero%20English%20Season%204") }, "$requested")
            assertTrue(requested.any { it.contains("q=Re%3AZero%20kara%20Hajimeru%20Isekai%20Seikatsu") }, "$requested")
            assertTrue(requested.contains("/api/media/anime/rezero-season-4/episodes/4/servers?"), "$requested")
            assertTrue(requested.none { it.contains("/episodes/1/servers") }, "Wrong season episode was requested: $requested")
            assertTrue(requested.any { it.startsWith("/api/media/anime/rezero-season-4/episodes/4/sources?") }, "$requested")
            assertTrue(sources.any {
                it.provider == "Anikage" && it.title.contains("Re Zero English Season 4") &&
                    it.title.contains("Episode 4") && it.url == mediaUrl
            }, "Anikage should return the exact season episode with a formatted title: $sources")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `AnimeSalt SaltAnime and AnimeWorld use a title alias and preserve season local coordinates`() = runBlocking {
        val providers = listOf(
            "animesalt" to "https://animesalt.cx",
            "saltanime" to "https://saltanime.in",
            "animeworld" to "https://watchanimeworld.one",
        )
        for ((provider, originalRoot) in providers) {
            val code = loadProvider(provider)
            val requested = Collections.synchronizedList(mutableListOf<String>())
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val path = exchange.requestURI.path
                val query = exchange.requestURI.rawQuery.orEmpty()
                requested += path + if (query.isBlank()) "" else "?$query"
                val decodedQuery = query.substringAfter("s=", query.substringAfter("search=", ""))
                    .let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
                val body = when {
                    path == "/" || path == "/search.php" -> {
                        if (decodedQuery.contains("Re Zero Romaji"))
                            """<a href="/series/re-zero-season-2">Re Zero Romaji</a>"""
                        else "<html></html>"
                    }
                    path == "/series/re-zero-season-2" -> """
                        <h1>Re Zero Romaji</h1>
                        <a href="/episode/re-zero-season-2-2x1">Season 2 Episode 1</a>
                        <a href="/episode/re-zero-season-2-2x3">Season 2 Episode 3</a>
                    """.trimIndent()
                    path == "/episode/re-zero-season-2-2x3" -> """
                        <a href="/series/re-zero-season-2">Re Zero Romaji</a>
                        <iframe src="http://127.0.0.1:${server.address.port}/media.mp4"></iframe>
                    """.trimIndent()
                    path == "/media.mp4" -> ""
                    else -> "not found"
                }
                val type = if (path == "/media.mp4") "video/mp4" else "text/html; charset=utf-8"
                exchange.responseHeaders.add("Content-Type", type)
                val status = if (body == "not found") 404 else 200
                exchange.sendResponseHeaders(status, if (exchange.requestMethod == "HEAD" || body.isEmpty()) -1 else body.toByteArray().size.toLong())
                if (exchange.requestMethod != "HEAD" && body.isNotEmpty()) {
                    exchange.responseBody.use { it.write(body.toByteArray()) }
                }
                exchange.close()
            }
            server.start()
            try {
                val root = "http://127.0.0.1:${server.address.port}"
                val context = mapOf(
                    "anilistId" to "20",
                    "animeTitle" to "Re Zero English Season 2",
                    "animeTitleAliases" to "[\"Re Zero Romaji\"]",
                    "animeEpisodeNumbering" to "season-local",
                    "animeSeason" to "2",
                    "animeSeasonEpisode" to "3",
                    "animeEpisodeAbsolute" to "29",
                    "animeEpisode" to "3",
                )
                val streams = PluginRuntime.executePlugin(
                    code = code.replace(originalRoot, root),
                    tmdbId = "anilist:20",
                    mediaType = "anime",
                    season = 2,
                    episode = 3,
                    scraperId = "$provider-alias-contract",
                    respectSearchPause = false,
                    callContext = context,
                )

                assertTrue(requested.any { it.contains("Re%20Zero%20Romaji") }, "$provider did not try its alias: $requested")
                assertTrue(requested.contains("/episode/re-zero-season-2-2x3"), "$provider did not request S2E3: $requested")
                assertTrue(requested.none { it.contains("2x1") }, "$provider requested a different episode: $requested")
                assertTrue(streams.any { it.title.contains("S2 E3") }, "$provider returned no correctly labeled S2E3 stream: ${streams.map { it.title }}")
                assertEquals(1, streams.size, "$provider fixture should resolve one exact source")
            } finally {
                server.stop(0)
            }
        }
    }

    private fun loadProvider(id: String): String = requireNotNull(
        javaClass.classLoader.getResourceAsStream("morrow-provider-preview/providers/$id.js"),
    ) { "Missing preview adapter $id" }.bufferedReader().use { it.readText() }
}
