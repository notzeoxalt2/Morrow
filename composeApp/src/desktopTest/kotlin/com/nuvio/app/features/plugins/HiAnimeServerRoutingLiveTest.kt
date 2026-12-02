package com.nuvio.app.features.plugins

import com.nuvio.app.features.player.LocalStreamProxy
import com.nuvio.app.features.plugins.runtime.PluginRuntime
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HiAnimeServerRoutingLiveTest {
    @Test
    fun `HiAnime returns the site's ZokoAnime and HD-1 servers for Re Zero episode one`() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_HIANIME_SERVERS") == "1")
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/hianime-site.js",
        )).bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "anilist:21355",
            mediaType = "tv",
            season = 1,
            episode = 1,
            scraperId = "hianime-site-live-servers",
            respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "21355",
                "originalId" to "mal:31240",
                "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                "animeTitleAliases" to "[\"Re:Zero kara Hajimeru Isekai Seikatsu\"]",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "1",
                "animeSeasonEpisode" to "1",
                "animeEpisode" to "1",
            ),
        )

        val serverNames = sources.map { it.name.orEmpty() }
        println("HIANIME-SERVER-ROUTING: ${serverNames.joinToString(" | ")}")
        assertTrue(serverNames.any { it.contains("ZokoAnime", ignoreCase = true) }, "Missing ZokoAnime source")
        assertTrue(serverNames.any { it.contains("HD-1", ignoreCase = true) }, "Missing HD-1 source")
        assertTrue(sources.all { it.title.contains("Episode 1") })

        val decoder = File("src/desktopTest/resources/morrow-native-decode.py").absolutePath
        val mpv = File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath
        for (server in listOf("ZokoAnime", "HD-1")) {
            val source = sources.first { it.name.orEmpty().contains(server, ignoreCase = true) && it.language == "ja" }
            val proxyUrl = LocalStreamProxy.wrapUrl(source.url, source.headers)
            val process = ProcessBuilder("python", decoder, mpv, proxyUrl).redirectErrorStream(true).start()
            val finished = process.waitFor(45, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            assertTrue(finished, "$server native decoder timed out")
            val output = process.inputStream.bufferedReader().readText().trim()
            println("HIANIME-NATIVE-DECODE $server: $output")
            assertEquals(0, process.exitValue(), "$server failed through Morrow's native proxy: $output")
        }
    }

    @Test
    fun `HiAnime resolves Re Zero season four episode four to that installment`() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_HIANIME_SERVERS") == "1")
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/hianime-site.js",
        )).bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "anilist:189046",
            mediaType = "tv",
            season = 4,
            episode = 4,
            scraperId = "hianime-site-live-season-four",
            respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "189046",
                "originalId" to "anilist:189046",
                "animeTitle" to "Re:ZERO -Starting Life in Another World- Season 4",
                "animeTitleAliases" to "[\"Re:Zero kara Hajimeru Isekai Seikatsu 4th Season\"]",
                "animeEpisodeNumbering" to "anilist-entry",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "4",
                "animeEpisode" to "4",
            ),
        )

        assertTrue(sources.isNotEmpty(), "No HiAnime source for selected S4E4")
        assertTrue(sources.all { it.title.contains("Season 4") && it.title.contains("Episode 4") },
            "Provider result did not preserve the requested Re:Zero installment: ${sources.map { it.title }}")
        println("HIANIME-SEASON-ROUTING S4E4: ${sources.map { it.name }}")
    }
}
