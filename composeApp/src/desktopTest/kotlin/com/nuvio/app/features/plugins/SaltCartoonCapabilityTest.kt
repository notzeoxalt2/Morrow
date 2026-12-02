package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SaltCartoonCapabilityTest {
    @Test
    fun `salt providers advertise and resolve movie routes`() = runBlocking {
        val loader = requireNotNull(javaClass.classLoader)
        val repo = System.getenv("MORROW_ANIME_REPO")?.takeIf(String::isNotBlank)?.let(::File)
        val manifestFile = repo?.resolve("manifest.json")?.takeIf(File::isFile)
        val manifestText = manifestFile?.readText() ?: loader.getResourceAsStream("morrow-provider-preview/manifest.json")!!
            .bufferedReader().use { it.readText() }
        val manifest = Json { ignoreUnknownKeys = true }.decodeFromString<PluginManifest>(manifestText)
        val providers = listOf("animesalt" to "https://animesalt.cx", "saltanime" to "https://saltanime.in")
        for ((id, originalRoot) in providers) {
            val scraper = manifest.scrapers.single { it.id == id }
            assertTrue(scraper.supportedTypes.containsAll(listOf("anime", "movie", "tv")))
            val scriptFile = repo?.resolve(scraper.filename)?.takeIf(File::isFile)
            val code = scriptFile?.readText() ?: loader.getResourceAsStream("morrow-provider-preview/${scraper.filename}")!!
                .bufferedReader().use { it.readText() }
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                val path = exchange.requestURI.path
                val body = when (path) {
                    "/" -> "<a href=\"/movies/doraemon\">Doraemon</a>"
                    "/search.php" -> if (id == "saltanime") "<title>Search results</title>" else
                        "<a href=\"/movies/doraemon\">Doraemon</a>"
                    "/movies/doraemon" -> "<h1>Doraemon</h1><iframe src=\"/doraemon.mp4\"></iframe>"
                    "/doraemon.mp4" -> ""
                    else -> "not found"
                }
                exchange.responseHeaders.add("Content-Type", if (path.endsWith(".mp4")) "video/mp4" else "text/html")
                exchange.sendResponseHeaders(if (body == "not found") 404 else 200,
                    if (exchange.requestMethod == "HEAD") -1 else body.toByteArray().size.toLong())
                exchange.responseBody.use { if (exchange.requestMethod != "HEAD") it.write(body.toByteArray()) }
                exchange.close()
            }
            server.start()
            try {
                val local = "http://127.0.0.1:${server.address.port}"
                val streams = PluginRuntime.executePlugin(code.replace(originalRoot, local), "Doraemon", "movie",
                    null, null, "cartoon-$id", respectSearchPause = false)
                assertEquals(1, streams.size, "$id failed to return the matching movie")
                assertEquals("$local/doraemon.mp4", streams.single().url)
                assertEquals(scraper.name, streams.single().provider)
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun `SaltAnime uses its exact catalog slug when site search returns no results`() = runBlocking {
        val loader = requireNotNull(javaClass.classLoader)
        val providerId = "saltanime"
        val originalRoot = "https://saltanime.in"
        val repo = System.getenv("MORROW_ANIME_REPO")?.takeIf(String::isNotBlank)?.let(::File)
        val scriptFile = repo?.resolve("providers/$providerId.js")?.takeIf(File::isFile)
        val code = scriptFile?.readText() ?: loader.getResourceAsStream(
            "morrow-provider-preview/providers/$providerId.js",
        )!!.bufferedReader().use { it.readText() }
        val requestedPaths = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val body = when (path) {
                "/search.php" -> "<title>No matching search results</title>"
                "/movies/doraemon-the-movie-nobitas-earth-symphony" ->
                    "<h1>Doraemon the Movie: Nobita's Earth Symphony</h1><iframe src=\"/cartoon.mp4\"></iframe>"
                "/cartoon.mp4" -> ""
                else -> "not found"
            }
            exchange.responseHeaders.add("Content-Type", if (path.endsWith(".mp4")) "video/mp4" else "text/html")
            exchange.sendResponseHeaders(if (body == "not found") 404 else 200,
                if (exchange.requestMethod == "HEAD" || path.endsWith(".mp4")) -1 else body.toByteArray().size.toLong())
            if (exchange.requestMethod != "HEAD" && !path.endsWith(".mp4")) exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val local = "http://127.0.0.1:${server.address.port}"
            val streams = PluginRuntime.executePlugin(
                code = code.replace(originalRoot, local),
                tmdbId = "Doraemon the Movie: Nobita's Earth Symphony",
                mediaType = "movie",
                season = null,
                episode = null,
                scraperId = "saltanime-cartoon-slug-fallback",
                respectSearchPause = false,
                callContext = mapOf("animeTitle" to "Doraemon the Movie: Nobita's Earth Symphony"),
            )

            assertTrue("/search.php" in requestedPaths, "SaltAnime search route was not tried: $requestedPaths")
            assertTrue("/movies/doraemon-the-movie-nobitas-earth-symphony" in requestedPaths,
                "SaltAnime did not try its title's canonical movie slug: $requestedPaths")
            assertEquals(1, streams.size, "SaltAnime did not resolve the exact cartoon-movie catalog page")
            assertEquals("$local/cartoon.mp4", streams.single().url)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `SaltAnime maps a cartoon season and local episode from the catalog`() = runBlocking {
        val loader = requireNotNull(javaClass.classLoader)
        val providerId = "saltanime"
        val originalRoot = "https://saltanime.in"
        val repo = System.getenv("MORROW_ANIME_REPO")?.takeIf(String::isNotBlank)?.let(::File)
        val scriptFile = repo?.resolve("providers/$providerId.js")?.takeIf(File::isFile)
        val code = scriptFile?.readText() ?: loader.getResourceAsStream(
            "morrow-provider-preview/providers/$providerId.js",
        )!!.bufferedReader().use { it.readText() }
        val requestedPaths = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val body = when (path) {
                "/search.php" -> "<title>No matching search results</title>"
                "/series/ben-10" -> """<h1>Ben 10: Classic</h1>
                    <script>const seasonsData = [{"season":"4","episodes":[{"number":13,"title":"Ben 10 Classic 4x13","id":"episode/ben-10-classic-4x13"}]}];</script>"""
                "/episode/ben-10-classic-4x13" ->
                    "<title>Ben 10: Classic 4x13</title><a href=\"/series/ben-10\">Ben 10</a><iframe src=\"/cartoon.mp4\"></iframe>"
                "/cartoon.mp4" -> ""
                else -> "not found"
            }
            exchange.responseHeaders.add("Content-Type", if (path.endsWith(".mp4")) "video/mp4" else "text/html")
            exchange.sendResponseHeaders(if (body == "not found") 404 else 200,
                if (exchange.requestMethod == "HEAD" || path.endsWith(".mp4")) -1 else body.toByteArray().size.toLong())
            if (exchange.requestMethod != "HEAD" && !path.endsWith(".mp4")) exchange.responseBody.use { it.write(body.toByteArray()) }
            exchange.close()
        }
        server.start()
        try {
            val local = "http://127.0.0.1:${server.address.port}"
            suspend fun request(episode: Int) = PluginRuntime.executePlugin(
                code = code.replace(originalRoot, local),
                tmdbId = "Ben 10",
                mediaType = "tv",
                season = 4,
                episode = episode,
                scraperId = "saltanime-ben10-s4e$episode",
                respectSearchPause = false,
                callContext = mapOf(
                    "animeTitle" to "Ben 10",
                    "animeSeason" to "4",
                    "animeSeasonEpisode" to episode.toString(),
                    "animeEpisodeNumbering" to "season-local",
                ),
            )

            val correctEpisode = request(13)
            assertEquals("$local/episode/ben-10-classic-4x13", requestedPaths.lastOrNull { it.startsWith("/episode/") }
                ?.let { "$local$it" })
            assertEquals(1, correctEpisode.size, "SaltAnime did not resolve cartoon S4E13")
            assertEquals("Ben 10 · S4 E13", correctEpisode.single().title)

            requestedPaths.clear()
            val wrongEpisode = request(12)
            assertTrue(wrongEpisode.isEmpty(), "SaltAnime must not label Ben 10 S4E13 as S4E12")
            assertTrue(requestedPaths.none { it.contains("ben-10-classic-4x13") },
                "SaltAnime fetched the wrong Ben 10 episode: $requestedPaths")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `AnimeSalt maps a cartoon season-local episode and rejects adjacent episode`() = runBlocking {
        val loader = requireNotNull(javaClass.classLoader)
        val providerId = "animesalt"
        val originalRoot = "https://animesalt.cx"
        val repo = System.getenv("MORROW_ANIME_REPO")?.takeIf(String::isNotBlank)?.let(::File)
        val scriptFile = repo?.resolve("providers/$providerId.js")?.takeIf(File::isFile)
        val code = scriptFile?.readText() ?: loader.getResourceAsStream(
            "morrow-provider-preview/providers/$providerId.js",
        )!!.bufferedReader().use { it.readText() }
        val requestedPaths = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requestedPaths += path
            val body = when (path) {
                "/" -> "<a href=\"/series/ben-10\">Ben 10</a>"
                "/series/ben-10" -> """<h1>Ben 10: Classic</h1>
                    <a href="/episode/ben-10-classic-4x1">Ben 10 Classic S4E1</a>
                    <a href="/episode/ben-10-classic-4x13">Ben 10 Classic S4E13</a>"""
                "/episode/ben-10-classic-4x13" ->
                    """<title>Ben 10: Classic S4E13</title><a href="/series/ben-10">Ben 10</a><iframe src="/cartoon.mp4"></iframe>"""
                "/cartoon.mp4" -> ""
                else -> "not found"
            }
            val isMedia = path.endsWith(".mp4")
            exchange.responseHeaders.add("Content-Type", if (isMedia) "video/mp4" else "text/html")
            exchange.sendResponseHeaders(
                if (body == "not found") 404 else 200,
                if (exchange.requestMethod == "HEAD" || isMedia) -1 else body.toByteArray().size.toLong(),
            )
            if (exchange.requestMethod != "HEAD" && !isMedia) {
                exchange.responseBody.use { it.write(body.toByteArray()) }
            }
            exchange.close()
        }
        server.start()
        try {
            val local = "http://127.0.0.1:${server.address.port}"
            suspend fun request(season: Int, episode: Int) = PluginRuntime.executePlugin(
                code = code.replace(originalRoot, local),
                tmdbId = "Ben 10",
                mediaType = "tv",
                season = season,
                episode = episode,
                scraperId = "animesalt-ben10-s${season}e$episode",
                respectSearchPause = false,
                callContext = mapOf(
                    "animeTitle" to "Ben 10",
                    "animeSeason" to season.toString(),
                    "animeSeasonEpisode" to episode.toString(),
                    "animeEpisodeNumbering" to "season-local",
                ),
            )

            val correctEpisode = request(4, 13)
            assertTrue("/series/ben-10" in requestedPaths, "AnimeSalt did not find the Ben 10 catalog: $requestedPaths")
            assertTrue("/episode/ben-10-classic-4x13" in requestedPaths,
                "AnimeSalt did not select the exact S4E13 route: $requestedPaths")
            assertEquals(1, correctEpisode.size, "AnimeSalt did not resolve cartoon S4E13")
            assertEquals("Ben 10 · S4 E13", correctEpisode.single().title)
            assertEquals("$local/cartoon.mp4", correctEpisode.single().url)

            requestedPaths.clear()
            val wrongEpisode = request(4, 12)
            assertTrue(wrongEpisode.isEmpty(), "AnimeSalt must not label Ben 10 S4E13 as S4E12")
            assertTrue(requestedPaths.none { it.contains("ben-10-classic-4x13") },
                "AnimeSalt fetched the wrong Ben 10 episode: $requestedPaths")

            requestedPaths.clear()
            val wrongSeason = request(3, 13)
            assertTrue(wrongSeason.isEmpty(), "AnimeSalt must not label Ben 10 S4E13 as S3E13")
            assertTrue(requestedPaths.none { it.contains("ben-10-classic-4x13") },
                "AnimeSalt fetched a different season's episode: $requestedPaths")
        } finally {
            server.stop(0)
        }
    }
}
