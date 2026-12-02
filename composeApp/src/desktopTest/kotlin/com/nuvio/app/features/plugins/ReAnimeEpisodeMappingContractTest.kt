package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReAnimeEpisodeMappingContractTest {
    @Test
    fun `accepts FlixCloud release tags and season episode filename`() = runBlocking {
        val code = loadProviderScript().replace(
            "const source=await fcExtract(server.dataLink,watch);",
            """const source={videoTitle:'[FLE] Re ZERO Starting Life in Another World - S01E25 (BD 1080p HEVC FLAC) [Dual Audio].mkv',audioType:'dual',url:'https://cdn.example.test/video/master.m3u8',headers:{},subtitles:[],playlist:'#EXTM3U\\n#EXT-X-MEDIA:TYPE=AUDIO'};""",
        )
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requested += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val body = when {
                path == "/api/v1/search" ->
                    """{"results":[{"anime_id":"rezero-season-one","anilist_id":21355,"title":{"english":"Re:ZERO Starting Life in Another World"},"format":"TV"}]}"""
                path == "/api/v1/watch/rezero-season-one" ->
                    """{"anime":{"anime_id":"rezero-season-one"}}"""
                path == "/api/v1/anime/rezero-season-one/episodes" ->
                    """{"data":[{"episode_number":25,"playable":true}]}"""
                path == "/api/flix/21355/25" ->
                    """{"success":true,"servers":[{"serverName":"HD-1","dataLink":"https://flixcloud.cc/e/test","dataType":"sub"}]}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code.replace("https://reanime.to", "http://127.0.0.1:${server.address.port}")
            val streams = PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:21355",
                mediaType = "tv",
                season = 1,
                episode = 25,
                scraperId = "reanime-flixcloud-title-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21355",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                    "animeTitleAliases" to "[\"Re:Zero kara Hajimeru Isekai Seikatsu\"]",
                    "animeEpisode" to "25",
                ),
            )

            assertTrue(streams.size == 1, "Valid release-tagged S01E25 stream was rejected: $streams")
            assertTrue(streams.single().title.contains("Episode 25"))
            assertTrue(streams.single().language == "und", "A dual-audio manifest must not be mislabeled as English")

            // ReAnime's current FlixCloud host can omit the title and return
            // only a filename such as `S01E25-Accomplices_..._encoded.mkv`.
            val titlelessCode = loadProviderScript().replace(
                "const source=await fcExtract(server.dataLink,watch);",
                """const source={videoTitle:'S01E25-Accomplices_[D11C937C]_encoded.mkv',audioType:'dual',url:'https://cdn.example.test/video/master.m3u8',headers:{},subtitles:[],playlist:'#EXTM3U\\n#EXT-X-MEDIA:TYPE=AUDIO'};""",
            )
            val titlelessLocalCode = titlelessCode.replace("https://reanime.to", "http://127.0.0.1:${server.address.port}")
            val titlelessStreams = PluginRuntime.executePlugin(
                code = titlelessLocalCode,
                tmdbId = "anilist:21355",
                mediaType = "tv",
                season = 1,
                episode = 25,
                scraperId = "reanime-titleless-episode-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21355",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                    "animeTitleAliases" to "[\"Re:Zero kara Hajimeru Isekai Seikatsu\"]",
                    "animeEpisode" to "25",
                ),
            )
            assertTrue(titlelessStreams.size == 1, "An exact S01E25 host filename without the series title was rejected: $titlelessStreams; requests=$requested")

            val wrongEpisodeCode = titlelessCode.replace("S01E25-Accomplices", "S01E24-Accomplices")
            val wrongEpisodeStreams = PluginRuntime.executePlugin(
                code = wrongEpisodeCode.replace("https://reanime.to", "http://127.0.0.1:${server.address.port}"),
                tmdbId = "anilist:21355",
                mediaType = "tv",
                season = 1,
                episode = 25,
                scraperId = "reanime-titleless-wrong-episode-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21355",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                    "animeTitleAliases" to "[\"Re:Zero kara Hajimeru Isekai Seikatsu\"]",
                    "animeEpisode" to "25",
                ),
            )
            assertTrue(wrongEpisodeStreams.isEmpty(), "A titleless S01E24 file must not be returned for S01E25: $wrongEpisodeStreams")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `searches AniList title aliases when provider catalog misses display title`() = runBlocking {
        val code = loadProviderScript()
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            requested += path + (if (query.isNotBlank()) "?$query" else "")
            val searchTitle = Regex("(?:^|&)q=([^&]*)").find(query)?.groupValues?.get(1)
                ?.let { URLDecoder.decode(it, Charsets.UTF_8) }.orEmpty()
            val body = when {
                path == "/api/v1/search" && searchTitle == "Preferred Display Title" -> """{"results":[]}"""
                path == "/api/v1/search" && searchTitle == "Alternate Catalog Title" ->
                    """{"results":[{"anime_id":"alternate-catalog-entry","anilist_id":0,"title":{"english":"Alternate Catalog Title"},"format":"TV"}]}"""
                path == "/api/v1/watch/alternate-catalog-entry" ->
                    """{"anime":{"anime_id":"alternate-catalog-entry"}}"""
                path == "/api/v1/anime/alternate-catalog-entry/episodes" ->
                    """{"data":[{"episode_number":4,"playable":true}]}"""
                path == "/api/flix/555/4" -> """{"success":true,"servers":[]}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code.replace("https://reanime.to", "http://127.0.0.1:${server.address.port}")
            PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:555",
                mediaType = "tv",
                season = 1,
                episode = 4,
                scraperId = "reanime-alias-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "555",
                    "animeTitle" to "Preferred Display Title",
                    "animeTitleAliases" to "[\"Alternate Catalog Title\"]",
                    "animeEpisode" to "4",
                ),
            )
            assertTrue(requested.any { it.contains("q=Alternate%20Catalog%20Title") }, "Alias was not searched: $requested")
            assertTrue(requested.any { it.startsWith("/api/flix/555/4") }, "Exact alias result was not resolved: $requested")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `prefers exact AniList entry over same title unlinked recap rows`() = runBlocking {
        val code = loadProviderScript()
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requested += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val body = when {
                path == "/api/v1/search" ->
                    """{"results":[{"anime_id":"jujutsu-kaisen-main","anilist_id":113415,"title":{"english":"JUJUTSU KAISEN"},"format":"TV"},{"anime_id":"jujutsu-kaisen-recap","anilist_id":0,"title":{"english":"JUJUTSU KAISEN"},"format":"TV Special"}]}"""
                path == "/api/v1/watch/jujutsu-kaisen-main" ->
                    """{"anime":{"anime_id":"jujutsu-kaisen-main"}}"""
                path == "/api/v1/anime/jujutsu-kaisen-main/episodes" ->
                    """{"data":[{"episode_number":24,"playable":true}]}"""
                path == "/api/flix/113415/24" -> """{"success":true,"servers":[]}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code.replace("https://reanime.to", "http://127.0.0.1:${server.address.port}")
            PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:113415",
                mediaType = "tv",
                season = 1,
                episode = 24,
                scraperId = "reanime-exact-id-priority-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "113415",
                    "animeTitle" to "JUJUTSU KAISEN",
                    "animeTitleAliases" to "[\"Jujutsu Kaisen\",\"呪術廻戦\"]",
                    "animeEpisode" to "24",
                ),
            )
            assertTrue(requested.any { it.startsWith("/api/v1/watch/jujutsu-kaisen-main") },
                "The exact AniList title should win over an unlinked same-title recap row: $requested")
            assertTrue(requested.any { it.startsWith("/api/flix/113415/24") },
                "The mapped AniList entry should be resolved: $requested")
            assertFalse(requested.any { it.startsWith("/api/v1/watch/jujutsu-kaisen-recap") },
                "An unlinked recap must not shadow the exact AniList entry: $requested")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `zero AniList catalog id uses exact requested installment while conflicting ids are rejected`() = runBlocking {
        val code = loadProviderScript()
        val requested = Collections.synchronizedList(mutableListOf<String>())
        val conflictingId = AtomicBoolean(false)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requested += path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val body = when {
                path == "/api/v1/search" -> {
                    val anilistId = if (conflictingId.get()) 12345 else 0
                    """{"results":[{"anime_id":"attack-on-titan-season-2-test","anilist_id":$anilistId,"title":{"english":"Attack on Titan Season 2"},"format":"TV"}]}"""
                }
                path == "/api/v1/watch/attack-on-titan-season-2-test" ->
                    """{"anime":{"anime_id":"attack-on-titan-season-2-test"}}"""
                path == "/api/v1/anime/attack-on-titan-season-2-test/episodes" ->
                    """{"data":[{"episode_number":12,"playable":true}]}"""
                path == "/api/flix/20958/12" -> """{"success":true,"servers":[]}"""
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code.replace("https://reanime.to", "http://127.0.0.1:${server.address.port}")
            val requestContext = mapOf(
                "anilistId" to "20958",
                "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "2",
                "animeSeasonEpisode" to "12",
                "animeEpisode" to "12",
            )

            PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:20958",
                mediaType = "tv",
                season = 2,
                episode = 12,
                scraperId = "reanime-contract",
                respectSearchPause = false,
                callContext = requestContext,
            )
            assertTrue(requested.any { it.startsWith("/api/flix/20958/12") }, "Exact season catalog row was not resolved: $requested")

            requested.clear()
            conflictingId.set(true)
            PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:20958",
                mediaType = "tv",
                season = 2,
                episode = 12,
                scraperId = "reanime-contract",
                respectSearchPause = false,
                callContext = requestContext,
            )
            assertFalse(requested.any { it.startsWith("/api/v1/watch/") || it.startsWith("/api/flix/") },
                "A conflicting non-zero AniList mapping must not be overridden by the title: $requested")
        } finally {
            server.stop(0)
        }
    }

    private fun loadProviderScript(): String {
        val repo = System.getenv("MORROW_ANIME_REPO")?.takeIf(String::isNotBlank)?.let(::File)
        val repositoryScript = repo?.resolve("providers/reanime.js")
        if (repositoryScript?.isFile == true) return repositoryScript.readText()
        return requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/reanime.js",
        )).bufferedReader().use { it.readText() }
    }
}
