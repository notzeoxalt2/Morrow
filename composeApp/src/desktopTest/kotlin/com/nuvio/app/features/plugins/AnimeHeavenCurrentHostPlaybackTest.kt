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

class AnimeHeavenCurrentHostPlaybackTest {
    @Test
    fun `season page wins over franchise page and requests its local episode`() = runBlocking {
        val code = providerCode()
        val paths = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val seasonKey = "911ccd5ccd3b341a04da48bef66ed93b"
        val episode12 = """<a id="$seasonKey"><div class='trackep0 watch'><div class='watch2'>12</div></div></a>"""
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path + "?" + exchange.requestURI.rawQuery.orEmpty()
            paths += path
            val body = when {
                path.startsWith("/search.php") -> """
                    <div class='similarname'><a href='anime.php?main'>Attack on Titan</a></div>
                    <div class='similarname'><a href='anime.php?season2'>Attack on Titan 2nd Season</a></div>
                    <div class='similarname'><a href='anime.php?season3'>Attack on Titan 3rd Season</a></div>
                """.trimIndent()
                path == "/anime.php?main" -> """<div class='infotitle'>Attack on Titan</div>$episode12"""
                path == "/anime.php?season2" -> """<div class='infotitle'>Attack on Titan 2nd Season</div>$episode12"""
                path == "/anime.php?season3" -> """<div class='infotitle'>Attack on Titan 3rd Season</div>$episode12"""
                path == "/gate.php?" -> {
                    val key = exchange.requestHeaders.getFirst("Cookie").orEmpty().removePrefix("key=")
                    """<source src='http://127.0.0.1:$port/video.mp4?$key&token=1' type='video/mp4'>"""
                }
                path.startsWith("/video.mp4?") -> ""
                else -> "not found"
            }
            exchange.responseHeaders.add("Content-Type", if (path.startsWith("/video.mp4")) "video/mp4" else "text/html")
            if (exchange.requestMethod == "HEAD") {
                exchange.sendResponseHeaders(200, -1)
            } else {
                exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
                exchange.responseBody.use { it.write(body.toByteArray()) }
            }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code
                .replace("const AH_ROOT = 'https://animeheaven.me';", "const AH_ROOT = 'http://127.0.0.1:$port';")
                .replace(
                    """https:\/\/[^/]+\.animeheaven\.me\/video\.mp4\?""",
                    """http:\/\/127\.0\.0\.1:\d+\/video\.mp4\?""",
                )
            val streams = PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:20958",
                mediaType = "tv",
                season = 2,
                episode = 37,
                scraperId = "animeheaven-season-coordinate-contract",
                respectSearchPause = false,
                callContext = callContext(
                    id = "20958",
                    title = "Attack on Titan Season 2",
                    season = 2,
                    localEpisode = 12,
                    absoluteEpisode = 37,
                ),
            )

            assertEquals(1, streams.size, "The adapter should keep the matching Season 2 page only")
            assertTrue(streams.single().title.contains("S2E12"), streams.single().title)
            assertTrue(streams.single().url.contains("?$seasonKey&token=1"), streams.single().url)
            assertTrue(paths.contains("/anime.php?season2"), "$paths")
            assertTrue(!paths.contains("/anime.php?main"), "It must not use the similarly titled franchise page: $paths")
            assertTrue(!paths.contains("/anime.php?season3"), "It must not use another installment: $paths")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `flat franchise page falls back to the absolute episode coordinate`() = runBlocking {
        val code = providerCode()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val episode37 = """<a id="${"a".repeat(32)}"><div class='trackep0 watch'><div class='watch2'>37</div></div></a>"""
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path + "?" + exchange.requestURI.rawQuery.orEmpty()
            val body = when {
                path.startsWith("/search.php") -> """<div class='similarname'><a href='anime.php?main'>Attack on Titan</a></div>"""
                path == "/anime.php?main" -> """<div class='infotitle'>Attack on Titan</div>$episode37"""
                path == "/gate.php?" -> """<source src='http://127.0.0.1:$port/video.mp4?${"a".repeat(32)}&token=1' type='video/mp4'>"""
                else -> "not found"
            }
            exchange.responseHeaders.add("Content-Type", if (path.startsWith("/video.mp4")) "video/mp4" else "text/html")
            exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val localCode = code
                .replace("const AH_ROOT = 'https://animeheaven.me';", "const AH_ROOT = 'http://127.0.0.1:$port';")
                .replace(
                    """https:\/\/[^/]+\.animeheaven\.me\/video\.mp4\?""",
                    """http:\/\/127\.0\.0\.1:\d+\/video\.mp4\?""",
                )
            val streams = PluginRuntime.executePlugin(
                code = localCode,
                tmdbId = "anilist:20958",
                mediaType = "tv",
                season = 2,
                episode = 37,
                scraperId = "animeheaven-flat-absolute-coordinate-contract",
                respectSearchPause = false,
                callContext = callContext("20958", "Attack on Titan Season 2", 2, 12, 37),
            )
            assertEquals(1, streams.size)
            assertTrue(streams.single().title.contains("Episode 37"), streams.single().title)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `live later Attack on Titan installments return and decode through Morrow`() = runBlocking {
        assumeTrue("Live AnimeHeaven verification is opt-in", System.getenv("MORROW_LIVE_ANIMEHEAVEN") == "1")
        val samples = listOf(
            Sample("20958", "Attack on Titan Season 2", 2, 12, 37),
            Sample("104578", "Attack on Titan Season 3 Part 2", 3, 10, 59),
        )
        val code = providerCode()
        val results = samples.map { sample ->
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = "anilist:${sample.id}",
                mediaType = "tv",
                season = sample.season,
                episode = sample.absoluteEpisode,
                scraperId = "animeheaven-live-${sample.id}",
                respectSearchPause = false,
                callContext = callContext(sample.id, sample.title, sample.season, sample.localEpisode, sample.absoluteEpisode),
            )
            assertTrue(streams.isNotEmpty(), "No AnimeHeaven sources for ${sample.title} S${sample.season}E${sample.localEpisode}")
            assertTrue(streams.all { it.title.orEmpty().contains("S${sample.season}E${sample.localEpisode}") }, streams.joinToString { it.title.orEmpty() })
            println("ANIMEHEAVEN ${sample.title} S${sample.season}E${sample.localEpisode}: ${streams.size} site choices; ${streams.joinToString { it.name.orEmpty() }}")
            streams
        }

        val decoder = requireNotNull(System.getenv("MORROW_NATIVE_DECODE_SCRIPT"))
        val mpv = requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL"))
        for ((sampleIndex, sample) in samples.withIndex()) {
            var decoded = false
            val failures = mutableListOf<String>()
            for (stream in results[sampleIndex]) {
                val process = ProcessBuilder(
                    "python",
                    decoder,
                    mpv,
                    LocalStreamProxy.wrapUrl(stream.url, stream.headers),
                ).redirectErrorStream(true).start()
                val finished = process.waitFor(45, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    failures += "${stream.name}: decoder timed out"
                    continue
                }
                val output = process.inputStream.bufferedReader().readText().trim()
                println("ANIMEHEAVEN-DECODE ${sample.title} S${sample.season}E${sample.localEpisode} ${stream.name}: $output")
                if (process.exitValue() == 0 && output.contains("\"decoded\": true")) {
                    decoded = true
                    break
                }
                failures += "${stream.name}: $output"
            }
            assertTrue(decoded, "No AnimeHeaven source decoded through Morrow for ${sample.title} S${sample.season}E${sample.localEpisode}: ${failures.joinToString("; ")}")
        }
    }

    private fun providerCode(): String {
        System.getenv("MORROW_ANIMEHEAVEN_SCRIPT")?.takeIf(String::isNotBlank)?.let { path ->
            return File(path).readText()
        }
        return requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/animeheaven.js",
        )).bufferedReader().use { it.readText() }
    }

    private fun callContext(id: String, title: String, season: Int, localEpisode: Int, absoluteEpisode: Int) = mapOf(
        "anilistId" to id,
        "animeTitle" to title,
        "animeTitleAliases" to "[\"$title\",\"Attack on Titan\",\"Shingeki no Kyojin\"]",
        "animeEpisodeNumbering" to "anilist-entry",
        "animeSeason" to season.toString(),
        "animeSeasonEpisode" to localEpisode.toString(),
        "animeEpisode" to localEpisode.toString(),
        "animeEpisodeAbsolute" to absoluteEpisode.toString(),
    )

    private data class Sample(
        val id: String,
        val title: String,
        val season: Int,
        val localEpisode: Int,
        val absoluteEpisode: Int,
    )
}
