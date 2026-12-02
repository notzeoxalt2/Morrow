package com.nuvio.app.features.plugins

import com.nuvio.app.features.player.LocalStreamProxy
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JustAnimeCurrentHostPlaybackTest {
    @Test
    fun `JustAnime live API accepts the desktop HTTP client`() = runBlocking {
        assumeTrue("Live JustAnime verification is opt-in", System.getenv("MORROW_LIVE_JUSTANIME") == "1")

        val response = try {
            httpRequestRaw(
                method = "GET",
                url = "https://core.justanime.to/api/anime/189046",
                headers = mapOf(
                    "Origin" to "https://www.justanime.to",
                    "Referer" to "https://www.justanime.to/",
                    "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36",
                ),
                body = "",
            )
        } catch (failure: Throwable) {
            throw AssertionError("Desktop HTTP client failed before receiving the JustAnime API response: ${failure.javaClass.simpleName}: ${failure.message}", failure)
        }

        assertEquals(200, response.status, "JustAnime API response: ${response.status} ${response.statusText} ${response.body.take(180)}")
        assertTrue(response.body.contains("189046"), "Unexpected JustAnime metadata body: ${response.body.take(180)}")
    }

    @Test
    fun `JustAnime sends a browser user agent and retains site sources without eager preflight`() = runBlocking {
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/justanime.js",
        )).bufferedReader().use { it.readText() }
        val userAgents = Collections.synchronizedList(mutableListOf<String>())
        val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            userAgents += exchange.requestHeaders.getFirst("User-Agent").orEmpty()
            val path = exchange.requestURI.path
            requestedPaths += "$path?${exchange.requestURI.rawQuery.orEmpty()}"
            // Ensure the server-index request opts into the longer JustAnime
            // timeout; this is intentionally just over FetchBridge's 5s default.
            if (path == "/api/watch/123/episode/1/servers") Thread.sleep(5_600)
            val body = when (path) {
                "/api/anime/123" -> """{"data":{"id":123,"title":{"english":"Sample Anime","romaji":"Sample Anime"},"format":"TV"}}"""
                "/api/anime/123/episodes" -> """{"id":123,"episodes":[{"number":1}]}"""
                "/api/watch/123/episode/1" -> """{"anilistId":123,"episode":1,"anime":{"id":123}}"""
                "/api/watch/123/episode/1/servers" -> """{"anilistId":123,"episode":1,"servers":{"momo":{"sub":true,"dub":false}}}"""
                "/api/watch/123/episode/1/momo" -> """{"sub":{"sources":[{"url":"http://127.0.0.1:${server.address.port}/media/master.m3u8","quality":"720p","isM3U8":true}]}}"""
                "/media/master.m3u8" -> "#EXTM3U\n#EXT-X-VERSION:3\n"
                else -> "{}"
            }
            exchange.responseHeaders.add(
                "Content-Type",
                if (path.startsWith("/api/")) "application/json" else "application/vnd.apple.mpegurl",
            )
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val sources = PluginRuntime.executePlugin(
                code = code.replace("https://core.justanime.to/api", "http://127.0.0.1:${server.address.port}/api"),
                tmdbId = "anilist:123",
                mediaType = "tv",
                season = 1,
                episode = 1,
                scraperId = "justanime-user-agent-contract",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "123",
                    "animeTitle" to "Sample Anime",
                    "animeEpisodeNumbering" to "anilist-entry",
                    "animeSeason" to "1",
                    "animeSeasonEpisode" to "1",
                    "animeEpisode" to "1",
                ),
            )

            assertEquals(1, sources.size, "JustAnime should retain the site-returned HLS source")
            assertTrue(userAgents.size >= 5, "Expected API, server-list, and server-source requests: $userAgents")
            assertTrue(userAgents.all { it.contains("Mozilla/5.0") }, "A request omitted the required browser User-Agent: $userAgents")
            assertTrue(requestedPaths.contains("/api/anime/123/episodes?page=1"), "$requestedPaths")
            assertTrue(requestedPaths.contains("/api/watch/123/episode/1/momo?"), "$requestedPaths")
            assertTrue(requestedPaths.none { it.startsWith("/media/") }, "The adapter should not reject site-returned sources via eager media probes: $requestedPaths")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `JustAnime resolves the selected Re Zero installment and a native source`() = runBlocking {
        assumeTrue("Live JustAnime verification is opt-in", System.getenv("MORROW_LIVE_JUSTANIME") == "1")

        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/justanime.js",
        )).bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "anilist:189046",
            mediaType = "tv",
            season = 4,
            episode = 1,
            scraperId = "justanime-live-rezero-s4e1",
            respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "189046",
                "animeTitle" to "Re:ZERO -Starting Life in Another World- Season 4",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "1",
                "animeEpisodeAbsolute" to "67",
                "animeEpisode" to "1",
            ),
        )

        assertTrue(sources.isNotEmpty(), "JustAnime returned no Re:Zero S4E1 servers")
        assertTrue(
            sources.all { it.title.contains("Season 4") && it.title.contains("Episode 1") },
            "JustAnime returned an unexpected installment or episode: ${sources.map { it.title }}",
        )
        println("JUSTANIME-S4E1: ${sources.size} choices; ${sources.map { it.name }.distinct().joinToString()}")

        val decoder = File("src/desktopTest/resources/morrow-native-decode.py").absolutePath
        val mpv = File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath
        val failures = mutableListOf<String>()
        for (source in sources.filter { it.type != "external" }) {
            val proxyUrl = LocalStreamProxy.wrapUrl(source.url, source.headers)
            val process = ProcessBuilder("python", decoder, mpv, proxyUrl)
                .redirectErrorStream(true)
                .apply { environment()["MORROW_LAVF_COMPAT"] = "1" }
                .start()
            if (!process.waitFor(45, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                failures += "${source.name}: decoder timed out"
                continue
            }
            val output = process.inputStream.bufferedReader().readText().trim()
            println("JUSTANIME-NATIVE-DECODE ${source.name}: $output")
            if (process.exitValue() == 0) return@runBlocking
            failures += "${source.name}: ${output.take(240)}"
        }
        assertEquals(emptyList(), failures, "None of the returned sources decoded through Morrow's local proxy")
    }
}
