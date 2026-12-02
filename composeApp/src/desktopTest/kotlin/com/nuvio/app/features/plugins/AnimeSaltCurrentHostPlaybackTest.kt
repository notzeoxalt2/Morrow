package com.nuvio.app.features.plugins
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnimeSaltCurrentHostPlaybackTest {
    @Test fun animeSaltResolvesAndDecodesBen10SeasonFourEpisodeThirteen() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_SALT") == "1")
        val repository = File(requireNotNull(System.getenv("MORROW_ANIME_REPO")), "providers")
        val scraper = PluginScraper(
            id = "animesalt-ben10-current-live",
            repositoryUrl = "https://example.test/manifest.json",
            name = "AnimeSalt",
            description = "Actual host cartoon season routing check",
            version = "test",
            filename = "animesalt.js",
            supportedTypes = listOf("anime", "tv", "movie"),
            enabled = true,
            manifestEnabled = true,
            code = File(repository, "animesalt.js").readText(),
            animeEpisodeNumbering = "season-local",
        )
        val streams = PluginRepository.executeScraper(
            scraper = scraper,
            tmdbId = "Ben 10",
            mediaType = "tv",
            season = 4,
            episode = 13,
            animeTitle = "Ben 10",
            animeSeasonEpisodeNumber = 13,
        ).getOrThrow()
        println("ANIMESALT-BEN10 S4E13: ${streams.size} stream(s), titles=${streams.map { it.title }}, labels=${streams.map { it.name }}")
        assertTrue(streams.isNotEmpty(), "AnimeSalt did not return a stream for Ben 10 S4E13")
        assertTrue(streams.all { it.title.contains("S4 E13") }, "AnimeSalt returned the wrong Ben 10 episode: ${streams.map { it.title }}")
        assertTrue(streams.all { it.title == "Ben 10 · S4 E13" },
            "AnimeSalt mapped Ben 10 S4E13 to another season/episode: ${streams.map { it.title }}")

        val playable = streams.firstOrNull { it.type != "external" }
        assertTrue(playable != null, "AnimeSalt returned only a browser handoff for Ben 10 S4E13")
        val proxiedUrl = com.nuvio.app.features.player.LocalStreamProxy.wrapUrl(playable!!.url, playable.headers)
        val process = ProcessBuilder(
            "python",
            requireNotNull(System.getenv("MORROW_NATIVE_AUDIO_DECODE_SCRIPT")),
            requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL")),
            proxiedUrl,
        ).redirectErrorStream(true).start()
        val finished = process.waitFor(45, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        assertTrue(finished, "AnimeSalt Ben 10 S4E13 decode timed out")
        val decoded = process.inputStream.bufferedReader().readText().trim()
        assertEquals(0, process.exitValue(), "AnimeSalt Ben 10 S4E13 decode failed: $decoded")
        assertTrue(decoded.contains("\"decoded\": true"), "AnimeSalt Ben 10 S4E13 did not decode: $decoded")
        println("ANIMESALT-BEN10-DECODE ${playable.name}: $decoded")
    }

    @Test fun highSeasonEpisodeResolvesExactCatalogEpisodeAndDecodes() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_SALT") == "1")
        val repository = File(requireNotNull(System.getenv("MORROW_ANIME_REPO")), "providers")
        val failures = mutableListOf<String>()
        for (provider in listOf("animesalt", "saltanime")) {
            val scraper = PluginScraper(
                id = "$provider-high-episode-live",
                repositoryUrl = "https://example.test/manifest.json",
                name = if (provider == "animesalt") "AnimeSalt" else "SaltAnime",
                description = "Actual host high-episode check",
                version = "test",
                filename = "$provider.js",
                supportedTypes = listOf("anime"),
                enabled = true,
                manifestEnabled = true,
                code = File(repository, "$provider.js").readText(),
            )
            val sources = PluginRepository.executeScraper(
                scraper = scraper,
                tmdbId = "Naruto Shippuden",
                mediaType = "anime",
                season = 22,
                episode = 42,
                animeEpisodeNumber = 500,
                animeTitle = "Naruto: Shippuden",
                animeSeasonEpisodeNumber = 42,
            ).getOrThrow()
            println("SALT-HIGH $provider Naruto Shippuden S22E42 (absolute E500): ${sources.size} source(s), titles=${sources.map { it.title }}, labels=${sources.map { it.name }}")
            assertTrue(sources.isNotEmpty(), "$provider did not find Naruto Shippuden S22E42")
            assertTrue(sources.all { it.title.contains("S22 E42") }, "$provider mislabeled the selected episode: ${sources.map { it.title }}")
            assertTrue(sources.none { it.title.contains("S1 E42") || it.title.contains("S22 E500") }, "$provider mapped the requested episode to the wrong season or number")

            val playable = sources.firstOrNull { it.type != "external" }
            if (playable == null) {
                failures += "$provider returned only browser handoffs for S22E42"
                continue
            }
            val proxiedUrl = com.nuvio.app.features.player.LocalStreamProxy.wrapUrl(playable.url, playable.headers)
            val process = ProcessBuilder(
                "python",
                requireNotNull(System.getenv("MORROW_NATIVE_AUDIO_DECODE_SCRIPT")),
                requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL")),
                proxiedUrl,
            ).redirectErrorStream(true).start()
            val finished = process.waitFor(45, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            assertTrue(finished, "$provider high-episode native decode timed out")
            val decoded = process.inputStream.bufferedReader().readText().trim()
            if (process.exitValue() != 0 || !decoded.contains("\"decoded\": true")) {
                failures += "$provider did not decode its S22E42 media candidate: $decoded"
            }
            println("SALT-HIGH-DECODE $provider ${playable.name}: $decoded")
        }
        assertTrue(failures.isEmpty(), failures.joinToString("; "))
    }

    @Test fun currentMyStreamUsesCorrectCatalogEpisodeAndMultiAudio() = runBlocking {
        assumeTrue(System.getenv("MORROW_LIVE_ROLLOUT") == "1")
        val originalCode=File(requireNotNull(System.getenv("MORROW_ANIME_REPO")),"providers/animesalt.js").readText()
        val code = originalCode
        val scraper=PluginScraper(id="animesalt-current-live",repositoryUrl="https://example.test/manifest.json",name="AnimeSalt",description="Actual host",version="test",filename="animesalt.js",supportedTypes=listOf("anime"),enabled=true,manifestEnabled=true,code=code)
        for ((id,title) in listOf("tt0388629" to "One Piece", "tt0409591" to "Naruto")) {
            val sources=PluginRepository.executeScraper(scraper,id,"series",1,1,animeTitle=title).getOrThrow()
            assertTrue(sources.isNotEmpty(),"$title S1E1 current MyStream returned no native stream")
            val source=sources.single { it.name?.contains("Multi-Audio") == true }
            assertTrue(source.title.contains(title)&&source.title.contains("S1 E1"))
            for (language in listOf("eng","jpn","hin")) {
                val url=com.nuvio.app.features.player.LocalStreamProxy.wrapUrl(source.url,source.headers)
                val process=ProcessBuilder("python",requireNotNull(System.getenv("MORROW_NATIVE_AUDIO_DECODE_SCRIPT")),requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL")),url,language).redirectErrorStream(true).start()
                val finished=process.waitFor(45,TimeUnit.SECONDS)
                if(!finished)process.destroyForcibly()
                assertTrue(finished,"$title decoder timeout")
                val decoded=process.inputStream.bufferedReader().readText().trim()
                assertEquals(0,process.exitValue(),"$title $language decode failed: $decoded")
                assertTrue(decoded.contains("\"decoded\": true"),"Missing decoded video: $decoded")
                assertTrue(decoded.contains("\"selectedAudioLanguage\": \"$language\""),"Wrong selected audio: $decoded")
                println("SALT-CURRENT $title S1E1 $language $decoded")
            }
        }
    }
}





