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

class ReZeroLivePlaybackTest {
    @Test
    fun `Miruro returns the requested season four episode three or a labeled handoff when blocked`() = runBlocking {
        assumeTrue("Live provider verification is opt-in", System.getenv("MORROW_LIVE_REZERO_S4E3") == "1")
        verifyReZeroS4E3("miruro", "Miruro")
    }

    @Test
    fun `Anikage returns and decodes the requested season four episode three`() = runBlocking {
        assumeTrue("Live provider verification is opt-in", System.getenv("MORROW_LIVE_REZERO_S4E3") == "1")
        verifyReZeroS4E3("anikage", "Anikage")
    }

    private suspend fun verifyReZeroS4E3(providerFile: String, providerName: String) {
        val repo = System.getenv("MORROW_ANIME_REPO")?.let(::File)
        val providerSource = repo?.resolve("providers/$providerFile.js")
        val code = if (providerSource?.isFile == true) {
            providerSource.readText()
        } else {
            requireNotNull(javaClass.classLoader)
                .getResourceAsStream("morrow-provider-preview/providers/$providerFile.js")!!
                .bufferedReader().use { it.readText() }
        }
        val sources = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "anilist:189046",
            mediaType = "tv",
            season = 4,
            episode = 3,
            scraperId = "${providerFile}-rezero-s4e3-live",
            respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "189046",
                "animeTitle" to "Re:ZERO -Starting Life in Another World- Season 4",
                "animeEpisode" to "3",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "3",
                "animeEpisodeAbsolute" to "69",
                "animeEpisodeNumbering" to "anilist-entry",
            ),
        )
        println("REZERO-S4E3 $providerName: ${sources.size} sources: ${sources.map { it.name }}")
        assertTrue(sources.isNotEmpty(), "$providerName returned no validated sources for Re:Zero S4E3")
        if (providerName == "Miruro" && sources.all { it.type == "external" }) {
            val handoff = sources.single()
            assertTrue(handoff.name.orEmpty().contains("API blocked"), "Miruro handoff must explain the API block")
            assertTrue(handoff.title.orEmpty().contains("S4 E3"), "Miruro handoff must preserve the requested episode")
            assertTrue(handoff.url.startsWith("https://www.miruro.to/search?query="), "Miruro handoff must open its site search")
            println("REZERO-S4E3 Miruro: external search handoff only; API blocked and playback not verified")
            return
        }
        assertTrue(
            sources.all {
                it.provider == providerName &&
                    (it.title.contains("S4 E3", ignoreCase = true) || it.title.contains("Episode 3", ignoreCase = true))
            },
            "$providerName returned a mismatched episode: ${sources.map { it.title }}",
        )

        val decoder = File("src/desktopTest/resources/morrow-native-decode.py").absolutePath
        val library = File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath
        val failures = mutableListOf<String>()
        for (source in sources) {
            val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
            val process = ProcessBuilder("python", decoder, library, url)
                .redirectErrorStream(true)
                .apply { environment()["MORROW_LAVF_COMPAT"] = "1" }
                .start()
            if (!process.waitFor(45, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                failures += "${source.name}: decoder timed out"
                continue
            }
            val result = process.inputStream.bufferedReader().readText().trim()
            println("REZERO-S4E3-DECODE $providerName ${source.name}: $result")
            if (process.exitValue() == 0) return
            failures += "${source.name}: $result"
        }
        assertEquals(emptyList(), failures, "No $providerName source decoded through Morrow's proxy")
    }

    @Test
    fun `HiAnime decodes the mapped Attack on Titan season two finale`() = runBlocking {
        assumeTrue("Live season verification is opt-in", System.getenv("MORROW_LIVE_HI_SEASON") == "1")
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/hianime-site.js",
        )).bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code, tmdbId = "anilist:20958", mediaType = "tv", season = 2, episode = 12,
            scraperId = "hianime-site", respectSearchPause = false,
            callContext = mapOf("anilistId" to "20958", "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry", "animeSeason" to "2", "animeSeasonEpisode" to "12",
                "animeEpisodeAbsolute" to "37", "animeEpisode" to "12"),
        )
        assertTrue(sources.isNotEmpty(), "No source for the site's season 2 episode 12")
        assertTrue(sources.all { it.title.contains("Season 2") && it.title.contains("Episode 12") })
        val source = sources.first()
        val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
        val process = ProcessBuilder("python", File("src/desktopTest/resources/morrow-native-decode.py").absolutePath,
            File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath, url)
            .redirectErrorStream(true).start()
        val finished = process.waitFor(45, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        assertTrue(finished, "Decoder timed out")
        val result = process.inputStream.bufferedReader().readText().trim()
        println("HI-SEASON-SAMPLE ${sources.size} sources: $result")
        assertEquals(0, process.exitValue(), result)
    }
    @Test
    fun `ANIMEGG decodes the mapped Attack on Titan season two finale`() = runBlocking {
        assumeTrue("Live season verification is opt-in", System.getenv("MORROW_LIVE_EGG_SEASON") == "1")
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/animegg.js",
        )).bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code, tmdbId = "anilist:20958", mediaType = "tv", season = 2, episode = 12,
            scraperId = "animegg", respectSearchPause = false,
            callContext = mapOf("anilistId" to "20958", "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry", "animeSeason" to "2", "animeSeasonEpisode" to "12",
                "animeEpisodeAbsolute" to "37", "animeEpisode" to "12"),
        )
        assertTrue(sources.isNotEmpty(), "No source for the site's season 2 episode 12")
        assertTrue(sources.all { it.title.contains("Season 2") && it.title.contains("Episode 12") })
        val source = sources.first()
        val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
        val process = ProcessBuilder("python", File("src/desktopTest/resources/morrow-native-decode.py").absolutePath,
            File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath, url)
            .redirectErrorStream(true).start()
        val finished = process.waitFor(45, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        assertTrue(finished, "Decoder timed out")
        val result = process.inputStream.bufferedReader().readText().trim()
        println("EGG-SEASON-SAMPLE ${sources.size} sources: $result")
        assertEquals(0, process.exitValue(), result)
    }
    @Test
    fun `KickAssAnime decodes the mapped Attack on Titan season two finale`() = runBlocking {
        assumeTrue("Live season verification is opt-in", System.getenv("MORROW_LIVE_KAA_SEASON") == "1")
        val code = requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/kickassanime.js",
        )).bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code, tmdbId = "anilist:20958", mediaType = "tv", season = 2, episode = 12,
            scraperId = "kickassanime", respectSearchPause = false,
            callContext = mapOf("anilistId" to "20958", "animeTitle" to "Attack on Titan Season 2",
                "animeEpisodeNumbering" to "anilist-entry", "animeSeason" to "2", "animeSeasonEpisode" to "12",
                "animeEpisodeAbsolute" to "37", "animeEpisode" to "12"),
        )
        assertTrue(sources.isNotEmpty(), "No source for the site's season 2 episode 12")
        assertTrue(sources.all { it.title.contains("Season 2") && it.title.contains("Episode 12") })
        val source = sources.first()
        val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
        val process = ProcessBuilder("python", File("src/desktopTest/resources/morrow-native-decode.py").absolutePath,
            File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath, url)
            .redirectErrorStream(true).start()
        val finished = process.waitFor(45, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        assertTrue(finished, "Decoder timed out")
        val result = process.inputStream.bufferedReader().readText().trim()
        println("KAA-SEASON-SAMPLE ${sources.size} sources: $result")
        assertEquals(0, process.exitValue(), result)
    }

    @Test
    fun `Anikage returns and decodes the requested season four episode four`() = runBlocking {
        assumeTrue("Live provider verification is opt-in", System.getenv("MORROW_LIVE_REZERO") == "1")
        val loader = requireNotNull(javaClass.classLoader)
        val code = loader.getResourceAsStream("morrow-provider-preview/providers/anikage.js")!!
            .bufferedReader().use { it.readText() }
        val sources = PluginRuntime.executePlugin(
            code = code, tmdbId = "anilist:189046", mediaType = "tv", season = 4, episode = 4,
            scraperId = "anikage-rezero-s4e4-live", respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "189046",
                "animeTitle" to "Re:ZERO -Starting Life in Another World- Season 4",
                "animeEpisode" to "4",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "4",
                "animeEpisodeAbsolute" to "70",
                "animeEpisodeNumbering" to "anilist-entry",
            ),
        )
        assertTrue(sources.isNotEmpty(), "Anikage returned no validated sources for Re:Zero S4E4")
        assertTrue(sources.all { it.title.contains("Episode 4") && it.provider == "Anikage" })
        println("REZERO-LIVE: ${sources.size} sources, names=${sources.map { it.name }}")
        val decoder = File("src/desktopTest/resources/morrow-native-decode.py").absolutePath
        val library = File("src/desktopMain/native/windows/runtime/libmpv-2.dll").absolutePath
        val failures = mutableListOf<String>()
        for (source in sources) {
            val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
            val process = ProcessBuilder("python", decoder, library, url)
                .redirectErrorStream(true)
                .apply { environment()["MORROW_LAVF_COMPAT"] = "1" }
                .start()
            if (!process.waitFor(45, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                failures += "${source.name}: decoder timed out"
                continue
            }
            val result = process.inputStream.bufferedReader().readText().trim()
            println("REZERO-DECODE ${source.name}: $result")
            if (process.exitValue() == 0) return@runBlocking
            failures += "${source.name}: $result"
        }
        assertEquals(emptyList(), failures, "No returned stream decoded through Morrow's native proxy")
    }
}
