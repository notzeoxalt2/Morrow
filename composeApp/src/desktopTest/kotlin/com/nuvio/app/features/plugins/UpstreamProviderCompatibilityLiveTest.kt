package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import java.io.File
import java.net.URI
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Opt-in smoke matrix for upstream candidates; MovieBox cases require exact-title and exact-episode matches. */
class UpstreamProviderCompatibilityLiveTest {
    private data class Case(
        val id: String,
        val file: File,
        val tmdbId: String,
        val type: String,
        val season: Int? = null,
        val episode: Int? = null,
        val context: Map<String, String> = emptyMap(),
    )

    @Test
    fun `candidate and existing adapters run through Morrow runtime`() = runBlocking {
        assumeTrue(
            "Set MORROW_LIVE_UPSTREAM_PROVIDER_TEST=1 to run live source checks",
            System.getenv("MORROW_LIVE_UPSTREAM_PROVIDER_TEST") == "1",
        )
        val animeRoot = File(requireNotNull(System.getenv("MORROW_UPSTREAM_ANIME_ROOT")))
        val movieRoot = File(requireNotNull(System.getenv("MORROW_UPSTREAM_MOVIE_ROOT")))
        val morrowAnimeRoot = File(requireNotNull(System.getenv("MORROW_MORROW_ANIME_ROOT")))
        val morrowMovieRoot = File(requireNotNull(System.getenv("MORROW_MORROW_MOVIE_ROOT")))
        val allCases = listOf(
            Case(
                id = "animesalt-morrow-ben10-s4e13",
                file = morrowAnimeRoot.resolve("animesalt.js"),
                tmdbId = "Ben 10",
                type = "tv",
                season = 4,
                episode = 13,
                context = mapOf(
                    "animeEpisodeNumbering" to "season-local",
                    "animeTitle" to "Ben 10",
                    "animeSeason" to "4",
                    "animeSeasonEpisode" to "13",
                    "animeEpisode" to "13",
                ),
            ),
            Case(
                id = "animepahe-upstream-attack-on-titan-s2e12",
                file = animeRoot.resolve("animepahe.js"),
                tmdbId = "1429",
                type = "tv",
                season = 2,
                episode = 12,
                context = mapOf(
                    "animeRequest" to "true",
                    "animeEpisodeNumbering" to "season-local",
                    "animeTitle" to "Attack on Titan Season 2",
                    "animeSeason" to "2",
                    "animeSeasonEpisode" to "12",
                    "animeEpisode" to "12",
                ),
            ),
            Case(
                id = "animelok-upstream",
                file = animeRoot.resolve("animelok.js"),
                tmdbId = "1429",
                type = "tv",
                season = 2,
                episode = 12,
                context = mapOf(
                    "animeRequest" to "true",
                    "animeEpisodeNumbering" to "season-local",
                    "animeTitle" to "Attack on Titan Season 2",
                    "animeSeason" to "2",
                    "animeSeasonEpisode" to "12",
                    "animeEpisode" to "12",
                ),
            ),
            Case(
                id = "toonhub-upstream-ben10-s1e1",
                file = animeRoot.resolve("toonhub.js"),
                tmdbId = "Ben 10",
                type = "tv",
                season = 1,
                episode = 1,
                context = mapOf(
                    "animeRequest" to "true",
                    "animeEpisodeNumbering" to "season-local",
                    "animeTitle" to "Ben 10",
                    "animeSeason" to "1",
                    "animeSeasonEpisode" to "1",
                    "animeEpisode" to "1",
                ),
            ),
            Case("streamflix-upstream", movieRoot.resolve("streamflix.js"), "550", "movie"),
            Case("streamflix-tv-upstream", movieRoot.resolve("streamflix.js"), "82856", "tv", season = 1, episode = 1),
            Case("dvdplay-upstream", movieRoot.resolve("dvdplay.js"), "706872", "movie"),
            Case("mallumv-upstream", movieRoot.resolve("mallumv.js"), "706872", "movie"),
            Case("moviebox-current", morrowMovieRoot.resolve("moviebox.js"), "550", "movie"),
            Case("moviebox-tv-current", morrowMovieRoot.resolve("moviebox.js"), "82856", "tv", season = 1, episode = 1),
            Case("moviebox-tv-s3-current", morrowMovieRoot.resolve("moviebox.js"), "82856", "tv", season = 3, episode = 1),
            Case("moviebox-reacher-s1-current", morrowMovieRoot.resolve("moviebox.js"), "108978", "tv", season = 1, episode = 1),
            Case("moviebox-reacher-s2-current", morrowMovieRoot.resolve("moviebox.js"), "108978", "tv", season = 2, episode = 1),
            Case("moviebox-breakingbad-s1-current", morrowMovieRoot.resolve("moviebox.js"), "1396", "tv", season = 1, episode = 1),
            Case("moviebox-breakingbad-s5-current", morrowMovieRoot.resolve("moviebox.js"), "1396", "tv", season = 5, episode = 1),
            Case("dramachi-qot-s1e16", morrowMovieRoot.resolve("dramachi.js"), "215720", "tv", season = 1, episode = 16),
            Case("4khdhub-current", morrowMovieRoot.resolve("4khdhub.js"), "550", "movie"),
            Case("hdhub4u-current", morrowMovieRoot.resolve("hdhub4u.js"), "550", "movie"),
            Case("streamflix-morrow-adapted", morrowMovieRoot.resolve("streamflix.js"), "550", "movie"),
            Case("streamflix-morrow-tv", morrowMovieRoot.resolve("streamflix.js"), "82856", "tv", season = 1, episode = 1),
        )
        val filterIds = System.getenv("MORROW_LIVE_PROVIDER_IDS")?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)?.toSet()
        val cases = allCases.filter { filterIds.isNullOrEmpty() || it.id in filterIds }

        val report = File(requireNotNull(System.getenv("MORROW_UPSTREAM_REPORT")))
        report.parentFile?.mkdirs()
        val rows = mutableListOf<String>()
        val contractFailures = mutableListOf<String>()
        cases.forEach { sample ->
            require(sample.file.isFile) { "Missing adapter file: ${sample.file}" }
            val started = System.nanoTime()
            val result = runCatching {
                PluginRuntime.executePlugin(
                    code = sample.file.readText(),
                    tmdbId = sample.tmdbId,
                    mediaType = sample.type,
                    season = sample.season,
                    episode = sample.episode,
                    scraperId = sample.id,
                    respectSearchPause = false,
                    callContext = sample.context,
                )
            }
            val elapsedMs = (System.nanoTime() - started) / 1_000_000L
            val streams = result.getOrNull().orEmpty()
            val error = result.exceptionOrNull()?.message.orEmpty().take(180)
            val exactTitleMatch = when (sample.id) {
                "moviebox-current" -> streams.any { it.title.contains("Fight Club", ignoreCase = true) }
                "moviebox-tv-current" -> streams.any {
                    it.title.contains("The Mandalorian", ignoreCase = true) &&
                        it.title.contains("S1E1", ignoreCase = true)
                }
                "moviebox-tv-s3-current" -> streams.any {
                    it.title.contains("The Mandalorian", ignoreCase = true) &&
                        it.title.contains("S3E1", ignoreCase = true)
                }
                "moviebox-reacher-s1-current" -> streams.any {
                    it.title.contains("Reacher", ignoreCase = true) && it.title.contains("S1E1", ignoreCase = true)
                }
                "moviebox-reacher-s2-current" -> streams.any {
                    it.title.contains("Reacher", ignoreCase = true) && it.title.contains("S2E1", ignoreCase = true)
                }
                "moviebox-breakingbad-s1-current" -> streams.any {
                    it.title.contains("Breaking Bad", ignoreCase = true) && it.title.contains("S1E1", ignoreCase = true)
                }
                "moviebox-breakingbad-s5-current" -> streams.any {
                    it.title.contains("Breaking Bad", ignoreCase = true) && it.title.contains("S5E1", ignoreCase = true)
                }
                "dramachi-qot-s1e16" -> streams.any {
                    it.title.contains("Queen of Tears", ignoreCase = true) &&
                        it.title.contains("S01E16", ignoreCase = true)
                }
                else -> null
            }
            if (exactTitleMatch != null) println("MORROW-UPSTREAM-EXACT-MATCH ${sample.id} $exactTitleMatch")
            when (sample.id) {
                "moviebox-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return a title-matched Fight Club source (${streams.size} results; $error)"
                }
                "moviebox-tv-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return exact Mandalorian S1E1 (${streams.size} results; $error)"
                }
                "moviebox-tv-s3-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return exact Mandalorian S3E1 (${streams.size} results; $error)"
                }
                "moviebox-reacher-s1-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return exact Reacher S1E1 (${streams.size} results; $error)"
                }
                "moviebox-reacher-s2-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return exact Reacher S2E1 (${streams.size} results; $error)"
                }
                "moviebox-breakingbad-s1-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return exact Breaking Bad S1E1 (${streams.size} results; $error)"
                }
                "moviebox-breakingbad-s5-current" -> if (exactTitleMatch != true) {
                    contractFailures += "MovieBox did not return exact Breaking Bad S5E1 (${streams.size} results; $error)"
                }
                "dramachi-qot-s1e16" -> if (exactTitleMatch != true) {
                    contractFailures += "DramaChi did not return exact Queen of Tears S1E16 (${streams.size} results; $error)"
                }
            }
            val mediaProbe = if (sample.id in setOf("streamflix-morrow-adapted", "moviebox-current", "moviebox-tv-current", "moviebox-tv-s3-current", "moviebox-reacher-s1-current", "moviebox-reacher-s2-current", "moviebox-breakingbad-s1-current", "moviebox-breakingbad-s5-current", "dramachi-qot-s1e16", "4khdhub-current", "animesalt-morrow-ben10-s4e13")) {
                val ffprobe = System.getenv("MORROW_TEST_FFPROBE")?.takeIf(String::isNotBlank) ?: "ffprobe"
                val probeCount = if (sample.id in setOf("moviebox-tv-current", "moviebox-tv-s3-current", "moviebox-reacher-s1-current", "moviebox-reacher-s2-current", "moviebox-breakingbad-s1-current", "moviebox-breakingbad-s5-current", "dramachi-qot-s1e16", "animesalt-morrow-ben10-s4e13")) 2 else 3
                if (streams.isEmpty()) "no-source" else streams.take(probeCount).mapIndexed { index, source -> runCatching {
                    val command = mutableListOf(ffprobe, "-v", "error", "-rw_timeout", "12000000")
                    if (sample.id == "animesalt-morrow-ben10-s4e13") command += listOf("-allowed_extensions", "ALL")
                    val headers = source.headers.orEmpty()
                    if (headers.isNotEmpty()) {
                        command += listOf("-headers", headers.entries.joinToString("") { (key, value) -> "$key: $value\r\n" })
                    }
                    command += listOf("-show_entries", "stream=codec_type,codec_name", "-of", "csv=p=0", source.url)
                    val process = ProcessBuilder(command).redirectErrorStream(true).start()
                    val finished = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
                    if (!finished) process.destroyForcibly()
                    val output = process.inputStream.bufferedReader().readText().replace(Regex("https?://\\S+"), "[media URL]").trim()
                    "${index + 1}: " + if (!finished) "timeout" else "exit=${process.exitValue()}; ${output.take(120)}"
                }.getOrElse { "${index + 1}: unavailable: ${it.javaClass.simpleName}" } }.joinToString("; ")
            } else "not-run"
            if (sample.id == "4khdhub-current" && !mediaProbe.contains("exit=0;")) {
                contractFailures += "4KHDHub did not return a media-decodable sample among the first three sources ($mediaProbe)"
            }
            if (sample.id == "dramachi-qot-s1e16" && !mediaProbe.contains("exit=0; hevc,video")) {
                contractFailures += "DramaChi Queen of Tears S1E16 did not decode as video ($mediaProbe)"
            }
            val decodedFrame = if (sample.id in setOf("moviebox-current", "moviebox-tv-current", "moviebox-tv-s3-current", "moviebox-reacher-s1-current", "moviebox-reacher-s2-current", "moviebox-breakingbad-s1-current", "moviebox-breakingbad-s5-current", "dramachi-qot-s1e16", "4khdhub-current", "animesalt-morrow-ben10-s4e13") && streams.isNotEmpty()) {
                val ffmpeg = System.getenv("MORROW_TEST_FFMPEG")?.takeIf(String::isNotBlank) ?: "ffmpeg"
                val framePath = System.getenv("MORROW_UPSTREAM_FRAME_OUT")?.takeIf(String::isNotBlank)
                if (framePath == null) "not-requested" else runCatching {
                    val source = streams.first()
                    val command = mutableListOf(ffmpeg, "-v", "error", "-rw_timeout", "12000000")
                    if (sample.id == "animesalt-morrow-ben10-s4e13") command += listOf("-allowed_extensions", "ALL")
                    val headers = source.headers.orEmpty()
                    if (headers.isNotEmpty()) {
                        command += listOf("-headers", headers.entries.joinToString("") { (key, value) -> "$key: $value\r\n" })
                    }
                    command += listOf("-i", source.url, "-ss", "1", "-frames:v", "1", "-y", framePath)
                    val process = ProcessBuilder(command).redirectErrorStream(true).start()
                    val finished = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)
                    if (!finished) process.destroyForcibly()
                    val output = process.inputStream.bufferedReader().readText().replace(Regex("https?://\\S+"), "[media URL]").trim()
                    if (!finished) "timeout" else "exit=${process.exitValue()}; ${output.take(120)}"
                }.getOrElse { "unavailable: ${it.javaClass.simpleName}" }
            } else "not-run"
            val preview = streams.take(5).map { stream ->
                val host = runCatching { URI(stream.url).host }
                    .getOrNull()
                    ?.takeIf(String::isNotBlank)
                    ?: Regex("https?://([^/:?#]+)", RegexOption.IGNORE_CASE)
                        .find(stream.url)
                        ?.groupValues
                        ?.getOrNull(1)
                        .orEmpty()
                val headerNames = stream.headers.orEmpty().keys.joinToString(",")
                "${stream.provider.orEmpty()}|${stream.title.take(100)}|${stream.language.orEmpty()}|$host|${stream.type.orEmpty()}|headers=$headerNames"
            }
            val row = listOf(
                sample.id,
                "${sample.season ?: 0}x${sample.episode ?: 0}",
                streams.size.toString(),
                elapsedMs.toString(),
                mediaProbe.replace('|', '/'),
                decodedFrame.replace('|', '/'),
                error.replace('|', '/'),
                preview.joinToString(";").replace('|', '/'),
            ).joinToString("|")
            rows += row
            println("MORROW-UPSTREAM-CHECK $row")
            println("MORROW-UPSTREAM-RESULTS ${sample.id} ${streams.size} via Morrow runtime language-parallel recheck")
        }
        report.writeText("provider|requested_episode|results|elapsed_ms|media_probe|decoded_frame|error|sample_streams\n" + rows.joinToString("\n", postfix = "\n"))
        assertEquals(cases.size, rows.size, "Every candidate and baseline must produce an audit row")
        assertTrue(contractFailures.isEmpty(), contractFailures.joinToString("\n"))
    }
}
