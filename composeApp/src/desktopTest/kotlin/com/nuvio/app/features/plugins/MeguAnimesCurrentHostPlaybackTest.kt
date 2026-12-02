package com.nuvio.app.features.plugins

import com.nuvio.app.features.player.LocalStreamProxy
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

class MeguAnimesCurrentHostPlaybackTest {
    @Test fun liveBlackCloverEpisode170ReturnsExactSiteEpisode() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_MEGU_BLACK_CLOVER") == "1")
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/meguanimes.js",
        )).bufferedReader().use { it.readText() }
        val started = System.nanoTime()
        val streams = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "anilist:97940",
            mediaType = "tv",
            season = 1,
            episode = 170,
            scraperId = "meguanimes-live-black-clover-e170",
            respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "97940",
                "animeTitle" to "Black Clover",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "1",
                "animeSeasonEpisode" to "170",
                "animeEpisodeAbsolute" to "170",
                "animeEpisode" to "170",
            ),
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        println("MEGU-BLACK-CLOVER-E170: ${streams.size} candidates in ${elapsedMs}ms; ${streams.map { it.name + " / " + it.title }.joinToString()}")
        assertTrue(streams.isNotEmpty(), "MeguAnimes returned no Black Clover E170 candidates")
        assertTrue(streams.all { it.title.contains("Episode 170") }, "MeguAnimes returned the wrong episode: ${streams.map { it.title }}")

        val chosen = streams.first()
        val process = ProcessBuilder(
            "python",
            File("src/desktopTest/resources/morrow-native-decode.py").absolutePath,
            File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath,
            LocalStreamProxy.wrapUrl(chosen.url, chosen.headers),
        ).redirectErrorStream(true).start()
        val finished = process.waitFor(45, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        assertTrue(finished, "Decoder timed out on ${chosen.name}")
        val decode = process.inputStream.bufferedReader().readText().trim()
        assertEquals(0, process.exitValue(), "${chosen.name}: $decode")
        assertTrue(decode.contains("\"decoded\": true"), decode)
        println("MEGU-BLACK-CLOVER-E170-DECODE ${chosen.name}: $decode")
    }

    @Test fun siteReturnedMasterPlaylistIsNotDeepProbed() = runBlocking {
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/meguanimes.js",
        )).bufferedReader().use { it.readText() }
        val requestedPaths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val body = when {
                path == "/graphql" -> """{"data":{"Media":{"id":123,"idMal":456,"format":"TV","seasonYear":2024,"title":{"english":"Sample Anime","romaji":"Sample Anime","native":"Sample"}}}}"""
                path == "/api/langinfo" -> """{"subMax":1,"dubMax":0}"""
                path == "/api/kaa" -> """{"anilistId":123,"episode":1,"providers":[{"name":"HD-1","source":"http://127.0.0.1:${server.address.port}/media/master.m3u8"}]}"""
                path == "/media/master.m3u8" -> "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720\nvariant.m3u8\n"
                path == "/media/variant.m3u8" -> "#EXTM3U\n#EXTINF:6.0,\nsegment.ts\n"
                else -> "{}"
            }
            exchange.responseHeaders.add("Content-Type", if (path.endsWith(".m3u8")) "application/vnd.apple.mpegurl" else "application/json")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code
                .replace("https://meguanime.com", "http://127.0.0.1:${server.address.port}")
                .replace("https://graphql.anilist.co", "http://127.0.0.1:${server.address.port}/graphql")
                .replace("/^https:\\/\\//.test(s.source)", "/^https?:\\/\\//.test(s.source)")
            val streams = PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:123",
                mediaType = "tv",
                season = 1,
                episode = 1,
                scraperId = "meguanimes-master-playlist-contract",
                respectSearchPause = false,
                callContext = mapOf("anilistId" to "123", "animeTitle" to "Sample Anime", "animeEpisode" to "1"),
            )

            assertEquals(1, streams.size, "Keep the site's episode-matched route when its master playlist responds")
            assertEquals("http://127.0.0.1:${server.address.port}/media/master.m3u8", streams.single().url)
            assertTrue(requestedPaths.contains("/media/master.m3u8"), "$requestedPaths")
            assertTrue(!requestedPaths.contains("/media/variant.m3u8"), "The adapter should not walk rendition and segment URLs before playback: $requestedPaths")
        } finally {
            server.stop(0)
        }
    }

    @Test fun everyReturnedNarutoServerDecodesThroughMorrow() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_ROLLOUT") == "1")
        val code=File(requireNotNull(System.getenv("MORROW_ANIME_REPO")),"providers/meguanimes.js").readText()
        val scraper=PluginScraper(id="https://example.test/manifest.json:meguanimes",repositoryUrl="https://example.test/manifest.json",
            name="MeguAnimes",description="Actual site",version="test",filename="meguanimes.js",
            supportedTypes=listOf("anime"),enabled=true,manifestEnabled=true,code=code)
        val streams=PluginRepository.executeScraper(scraper,"tt0409591","series",1,1).getOrThrow()
        assertTrue(streams.isNotEmpty(),"No native MeguAnimes streams")
        assertEquals(setOf("ja","en"),streams.map { it.language }.toSet())
        for(stream in streams){
            assertTrue(stream.title.contains("Naruto")&&stream.title.contains("Episode 1"))
            val process=ProcessBuilder("python",requireNotNull(System.getenv("MORROW_NATIVE_AUDIO_DECODE_SCRIPT")),
                requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL")),LocalStreamProxy.wrapUrl(stream.url,stream.headers),
                if (stream.language == "en") "eng" else "jpn").start()
            val finished=process.waitFor(45,TimeUnit.SECONDS)
            if(!finished)process.destroyForcibly()
            assertTrue(finished,"Decoder timeout: ${stream.name}")
            val decoded=process.inputStream.bufferedReader().readText().trim()
            assertEquals(0,process.exitValue(),"${stream.name}: $decoded")
            assertTrue(decoded.contains("\"audioChannels\": \""),decoded)
            val audioLanguage = Regex("\"selectedAudioLanguage\": \"([^\"]+)\"").find(decoded)?.groupValues?.get(1)
            if (audioLanguage != null) {
                val expected = if (stream.language == "en") setOf("en", "eng") else setOf("ja", "jpn")
                assertTrue(audioLanguage in expected, "Wrong audio for ${stream.name}: $decoded")
            }
            println("MEGU-CURRENT ${stream.name} $decoded")
        }
        println("MEGU-CURRENT verified ${streams.size} returned Naruto E1 sources")
    }
}
