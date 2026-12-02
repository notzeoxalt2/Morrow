package com.nuvio.app.features.plugins

import com.nuvio.app.features.player.LocalStreamProxy
import com.nuvio.app.features.plugins.runtime.PluginRuntime
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertTrue

class ReAnimeCurrentHostPlaybackTest {
    @Test
    fun `ReAnime ReZero season coordinates survive runtime and native decode`() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_ROLLOUT") == "1")
        verifySamples(
            Sample("anilist:21355", "Re:ZERO -Starting Life in Another World-", 1, 1, 1),
            Sample("anilist:189046", "Re:ZERO -Starting Life in Another World-", 4, 3, 69),
        )
    }

    @Test
    fun `ReAnime later cour episode survives runtime and native decode`() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_ROLLOUT") == "1")
        verifySamples(Sample("anilist:20958", "Attack on Titan Season 2", 2, 12, 12))
    }

    private suspend fun verifySamples(vararg samples: Sample) {
        val repo = File(requireNotNull(System.getenv("MORROW_ANIME_REPO")))
        val code = File(repo, "providers/reanime.js").readText()
        for (sample in samples) {
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = sample.id,
                mediaType = "tv",
                season = sample.season,
                episode = sample.episode,
                scraperId = "reanime-current-live",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to sample.id.substringAfter(':'),
                    "animeTitle" to sample.title,
                    "animeEpisodeNumbering" to "anilist-entry",
                    "animeSeason" to sample.season.toString(),
                    "animeSeasonEpisode" to sample.episode.toString(),
                    "animeEpisode" to sample.episode.toString(),
                    "animeEpisodeAbsolute" to sample.absoluteEpisode.toString(),
                ),
            )
            assertTrue(streams.isNotEmpty(), "No ReAnime source for ${sample.title} S${sample.season}E${sample.episode}")
            assertTrue(streams.all { it.title.contains("S${sample.season} E${sample.episode}") })

            val failures = mutableListOf<String>()
            var decoded = false
            for (stream in streams) {
                val url = LocalStreamProxy.wrapUrl(stream.url, stream.headers)
                val process = ProcessBuilder(
                    "python",
                    requireNotNull(System.getenv("MORROW_NATIVE_DECODE_SCRIPT")),
                    requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL")),
                    url,
                ).redirectErrorStream(true).start()
                if (!process.waitFor(45, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    failures += "${stream.name}: decoder timed out"
                    continue
                }
                val output = process.inputStream.bufferedReader().readText().trim()
                println("REANIME-CURRENT ${sample.title} S${sample.season}E${sample.episode}: $output")
                if (process.exitValue() == 0) {
                    decoded = true
                    break
                }
                failures += "${stream.name}: $output"
            }
            assertTrue(decoded, "No ReAnime stream decoded for ${sample.title}: ${failures.joinToString("; ")}")
        }
    }

    private data class Sample(
        val id: String,
        val title: String,
        val season: Int,
        val episode: Int,
        val absoluteEpisode: Int,
    )
}
