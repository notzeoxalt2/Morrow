package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.nuvio.app.features.player.LocalStreamProxy
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SaltAnimeLivePlaybackTest {
    private fun providerCode(provider: String): String {
        val repositoryCode = System.getenv("MORROW_ANIME_REPO")
            ?.takeIf(String::isNotBlank)
            ?.let(::File)
            ?.resolve("providers/$provider.js")
            ?.takeIf(File::isFile)
        if (repositoryCode != null) return repositoryCode.readText()
        return requireNotNull(javaClass.classLoader.getResourceAsStream(
            "morrow-provider-preview/providers/$provider.js",
        )).bufferedReader().use { it.readText() }
    }

    @Test
    fun `salt providers resolve Demon Slayer canonical title to the listed S1E26`() = runBlocking {
        assumeTrue("Live Salt site verification is opt-in", System.getenv("MORROW_LIVE_SALT") == "1")
        val title = "Demon Slayer: Kimetsu no Yaiba"
        val failures = mutableListOf<String>()
        for (provider in listOf("animesalt", "saltanime")) {
            val code = providerCode(provider)
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = title,
                mediaType = "anime",
                season = 1,
                episode = 26,
                scraperId = "$provider-live-demon-slayer-s1e26",
                respectSearchPause = false,
                callContext = mapOf(
                    "animeTitle" to title,
                    "animeEpisode" to "26",
                    "animeSeason" to "1",
                    "animeSeasonEpisode" to "26",
                    "animeEpisodeAbsolute" to "26",
                    "animeEpisodeNumbering" to "season-local",
                ),
            )
            println("SALT-LIVE $provider Demon Slayer S1E26: ${streams.size} result(s), names=${streams.map { it.name }}")
            if (streams.isEmpty()) failures += "$provider did not resolve the canonical title to a listed S1E26 source"
            if (streams.any { !it.title.contains("S1 E26") }) failures += "$provider returned a different episode label: ${streams.map { it.title }}"
        }
        assertTrue(failures.isEmpty(), failures.joinToString("; "))
    }

    @Test
    fun `salt providers find an actual Doraemon movie`() = runBlocking {
        assumeTrue("Live cartoon verification is opt-in", System.getenv("MORROW_LIVE_CARTOON") == "1")
        val decoderScript = System.getenv("MORROW_NATIVE_AUDIO_DECODE_SCRIPT")?.takeIf(String::isNotBlank)
        val mpvDll = System.getenv("MORROW_NATIVE_MPV_DLL")?.takeIf(String::isNotBlank)
        val title = "Doraemon the Movie: Nobita's Earth Symphony"
        var animeSaltListedMovie = false
        for (provider in listOf("animesalt", "saltanime")) {
            val code = traceIfRequested(providerCode(provider))
            val streams = PluginRuntime.executePlugin(
                code = code, tmdbId = title, mediaType = "movie", season = null, episode = null,
                scraperId = "$provider-live-doraemon-movie", respectSearchPause = false,
                callContext = mapOf("animeTitle" to title),
            )
            println("SALT-CARTOON $provider: ${streams.size} result(s), names=${streams.map { it.name }}, languages=${streams.map { it.language }}")
            if (provider == "animesalt" && streams.isNotEmpty()) animeSaltListedMovie = true
            val source = streams.firstOrNull { it.type != "external" }
            if (source == null) {
                println("SALT-CARTOON $provider: no in-app media source returned for this movie")
                continue
            }
            if (decoderScript == null || mpvDll == null) {
                println("SALT-CARTOON-DECODE $provider: skipped; native decoder is not configured")
                continue
            }
            val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
            val declaredHindi = source.language.equals("hi", ignoreCase = true) ||
                source.language.equals("hin", ignoreCase = true)
            val process = ProcessBuilder("python", decoderScript, mpvDll, url, if (declaredHindi) "hin" else "")
                .redirectErrorStream(true).start()
            val finished = process.waitFor(45, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            assertTrue(finished, "$provider cartoon decoder timed out")
            val decoded = process.inputStream.bufferedReader().readText().trim()
            println("SALT-CARTOON-DECODE $provider: $decoded")
            assertTrue(process.exitValue() == 0 && decoded.contains("\"decoded\": true"),
                "$provider movie source did not decode through Morrow's proxy and libmpv: $decoded")
            if (declaredHindi) {
                assertTrue(decoded.contains("\"selectedAudioLanguage\": \"hin\""),
                    "$provider declared Hindi but libmpv selected another track: $decoded")
            }
        }
        assertTrue(animeSaltListedMovie, "AnimeSalt returned no listed Doraemon movie route")
    }

    @Test
    fun `AnimeSalt resolves the requested Ben 10 season four episode thirteen`() = runBlocking {
        assumeTrue("Live cartoon verification is opt-in", System.getenv("MORROW_LIVE_CARTOON") == "1")
        val code = traceIfRequested(providerCode("animesalt"))
        val streams = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "Ben 10",
            mediaType = "tv",
            season = 4,
            episode = 13,
            scraperId = "animesalt-live-ben10-s4e13",
            respectSearchPause = false,
            callContext = mapOf(
                "originalId" to "Ben 10",
                "animeTitle" to "Ben 10",
                "animeSeason" to "4",
                "animeSeasonEpisode" to "13",
                "animeEpisodeNumbering" to "season-local",
            ),
        )
        println("SALT-CARTOON AnimeSalt Ben 10 S4E13: ${streams.size} result(s), names=${streams.map { it.name }}, titles=${streams.map { it.title }}")
        assertTrue(streams.isNotEmpty(), "AnimeSalt returned no source for the requested Ben 10 S4E13")
        assertTrue(streams.all { it.title == "Ben 10 · S4 E13" },
            "AnimeSalt returned a different Ben 10 season/episode: ${streams.map { it.title }}")
        assertTrue(streams.any { it.type != "external" }, "AnimeSalt returned only a browser handoff for Ben 10 S4E13")
    }

    private fun traceIfRequested(code: String): String {
        if (System.getenv("MORROW_SALT_TRACE") != "1") return code
        val original = "const response=await fetch(url,options);"
        check(original in code)
        val replacement = """
            const started=Date.now(), parsed=new URL(url), path=parsed.pathname;
            const kind=/wp-admin/.test(path)?'season':/\/episode\//.test(path)?'episode':/\/series\//.test(path)?'catalog':/master\.m3u8/.test(path)?'master':/\.m3u8/.test(path)?'playlist':/seg-/.test(path)?'segment':'other';
            const response=await fetch(url,options);
            console.log('SALT-TRACE '+parsed.hostname+' '+kind+' '+response.status+' '+(Date.now()-started)+'ms');
        """.trimIndent()
        return code.replace(original, replacement)
    }

    @Test
    fun `AnimeSalt and SaltAnime resolve the mapped One Piece season two episode one`() = runBlocking {
        assumeTrue("Live Salt site verification is opt-in", System.getenv("MORROW_LIVE_SALT") == "1")
        val failures = mutableListOf<String>()
        var animeSaltFound = false
        for (provider in listOf("animesalt", "saltanime")) {
            val code = traceIfRequested(providerCode(provider))
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = "anilist:21",
                mediaType = "anime",
                season = 2,
                episode = 1,
                scraperId = "$provider-live-one-piece-s2e1",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21",
                    "animeTitle" to "One Piece",
                    "animeEpisode" to "1",
                    "animeSeason" to "2",
                    "animeSeasonEpisode" to "1",
                    "animeEpisodeAbsolute" to "62",
                    "animeEpisodeNumbering" to "season-local",
                ),
            )
            println("SALT-LIVE $provider One Piece S2E1: ${streams.size} result(s), names=${streams.map { it.name }}, languages=${streams.map { it.language }}")
            if (streams.isEmpty()) {
                println("SALT-LIVE $provider One Piece S2E1: no source at this site")
                if (provider == "animesalt") failures += "$provider returned no source for the previously listed One Piece S2E1 route"
                continue
            }
            if (provider == "animesalt") animeSaltFound = true
            if (streams.any { !it.title.contains("S2 E1") }) {
                failures += "$provider emitted incorrect season title: ${streams.map { it.title }}"
            }
            if (streams.any { it.title.contains("E62") }) {
                failures += "$provider exposed source absolute numbering as the selected season episode"
            }
        }
        if (!animeSaltFound) failures += "AnimeSalt did not return its previously listed One Piece S2E1 source"
        assertTrue(failures.isEmpty(), failures.joinToString("; "))
    }

    @Test
    fun `AnimeSalt resolves Naruto first episode through the app runtime`() = runBlocking {
        assumeTrue("Live Salt site verification is opt-in", System.getenv("MORROW_LIVE_SALT") == "1")
        val code = traceIfRequested(providerCode("animesalt"))
        val streams = PluginRuntime.executePlugin(
            code = code,
            tmdbId = "anilist:20",
            mediaType = "anime",
            season = 1,
            episode = 1,
            scraperId = "animesalt-live-naruto-s1e1",
            respectSearchPause = false,
            callContext = mapOf(
                "anilistId" to "20", "animeTitle" to "Naruto", "animeEpisode" to "1",
                "animeSeason" to "1", "animeSeasonEpisode" to "1",
                "animeEpisodeAbsolute" to "1", "animeEpisodeNumbering" to "season-local",
            ),
        )
        println("SALT-LIVE animesalt Naruto S1E1: ${streams.size} result(s), names=${streams.map { it.name }}, languages=${streams.map { it.language }}")
        assertTrue(streams.any { it.type != "external" }, "AnimeSalt returned no native source for Naruto S1E1")
        assertTrue(streams.all { it.title.contains("S1 E1") }, "An incorrect episode was returned")
        assertTrue(streams.any { it.type == "external" && it.language == "hi" && it.name?.contains("Abyss") == true },
            "AnimeSalt did not offer its Hindi Abyss site player")
    }

    @Test
    fun `salt providers resolve Re Zero season four first episode instead of season one`() = runBlocking {
        assumeTrue("Live Salt site verification is opt-in", System.getenv("MORROW_LIVE_SALT") == "1")
        for (provider in listOf("animesalt", "saltanime")) {
            val code = traceIfRequested(providerCode(provider))
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = "anilist:21355",
                mediaType = "anime",
                season = 4,
                episode = 1,
                scraperId = "$provider-live-rezero-s4e1",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21355",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                    "animeEpisode" to "1",
                    "animeSeason" to "4",
                    "animeSeasonEpisode" to "1",
                    "animeEpisodeAbsolute" to "66",
                    "animeEpisodeNumbering" to "season-local",
                ),
            )
            println("SALT-LIVE $provider Re:Zero S4E1: ${streams.size} result(s), names=${streams.map { it.name }}, titles=${streams.map { it.title }}")
            assertTrue(streams.isNotEmpty(), "$provider returned no sources for its listed Re:Zero S4E1 page")
            assertTrue(streams.all { it.title.contains("S4 E1") }, "$provider returned the wrong Re:Zero season/episode: ${streams.map { it.title }}")
            assertTrue(streams.none { it.title.contains("S1 E1") || it.title.contains("E66") },
                "$provider substituted season one or franchise-absolute numbering: ${streams.map { it.title }}")
            assertTrue(streams.any { it.language == "hi" && it.name?.contains("Multi-Audio", ignoreCase = true) == true },
                "$provider did not expose the verified Hindi track on its multi-audio source: ${streams.map { it.name to it.language }}")
            if (provider == "animesalt") {
                assertTrue(streams.any { it.type == "external" && it.language == "hi" && it.name?.contains("Abyss") == true },
                    "AnimeSalt's verified Hindi Abyss option was not returned for S4E1")
            }
        }
    }

    @Test
    fun `salt providers resolve and decode Re Zero season four episode fifteen`() = runBlocking {
        assumeTrue("Live Salt site verification is opt-in", System.getenv("MORROW_LIVE_SALT") == "1")
        val decoderScript = System.getenv("MORROW_NATIVE_AUDIO_DECODE_SCRIPT")?.takeIf(String::isNotBlank)
        val mpvDll = System.getenv("MORROW_NATIVE_MPV_DLL")?.takeIf(String::isNotBlank)
        for (provider in listOf("animesalt", "saltanime")) {
            val code = traceIfRequested(providerCode(provider))
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = "anilist:21355",
                mediaType = "anime",
                season = 4,
                episode = 15,
                scraperId = "$provider-live-rezero-s4e15",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "21355",
                    "animeTitle" to "Re:ZERO -Starting Life in Another World-",
                    "animeEpisode" to "15",
                    "animeSeason" to "4",
                    "animeSeasonEpisode" to "15",
                    "animeEpisodeAbsolute" to "80",
                    "animeEpisodeNumbering" to "season-local",
                ),
            )
            println("SALT-LIVE $provider Re:Zero S4E15: ${streams.size} result(s), names=${streams.map { it.name }}, titles=${streams.map { it.title }}")
            assertTrue(streams.any { it.type != "external" }, "$provider returned no in-app source for Re:Zero S4E15")
            assertTrue(streams.all { it.title.contains("S4 E15") }, "$provider returned the wrong Re:Zero episode: ${streams.map { it.title }}")
            assertTrue(streams.none { it.title.contains("S1 E15") || it.title.contains("E80") },
                "$provider substituted season one or franchise-absolute numbering: ${streams.map { it.title }}")
            val source = streams.first { it.type != "external" }
            if (decoderScript == null || mpvDll == null) {
                println("SALT-LIVE-DECODE $provider Re:Zero S4E15: skipped; native decoder is not configured")
                continue
            }
            val url = LocalStreamProxy.wrapUrl(source.url, source.headers)
            val process = ProcessBuilder(
                "python",
                decoderScript,
                mpvDll,
                url,
                "hin",
            ).redirectErrorStream(true).start()
            val finished = process.waitFor(45, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            assertTrue(finished, "$provider Re:Zero S4E15 decoder timed out")
            val decoded = process.inputStream.bufferedReader().use { it.readText().trim() }
            println("SALT-LIVE-DECODE $provider Re:Zero S4E15: $decoded")
            assertTrue(process.exitValue() == 0 && decoded.contains("\"decoded\": true") &&
                decoded.contains("\"selectedAudioLanguage\": \"hin\""),
                "$provider did not decode Re:Zero S4E15 with Hindi audio: $decoded")
        }
    }

    @Test
    fun `salt providers map AniZip Naruto Shippuden season twenty two episode forty two to provider episode five hundred`() = runBlocking {
        assumeTrue("Live Salt site verification is opt-in", System.getenv("MORROW_LIVE_SALT") == "1")
        for (provider in listOf("animesalt", "saltanime")) {
            val code = traceIfRequested(providerCode(provider))
            val streams = PluginRuntime.executePlugin(
                code = code,
                tmdbId = "anilist:1735",
                mediaType = "anime",
                season = 22,
                episode = 42,
                scraperId = "$provider-live-naruto-shippuden-s22e42",
                respectSearchPause = false,
                callContext = mapOf(
                    "anilistId" to "1735",
                    "animeTitle" to "Naruto: Shippuden",
                    "animeEpisode" to "500",
                    "animeSeason" to "22",
                    "animeSeasonEpisode" to "42",
                    "animeEpisodeAbsolute" to "500",
                    "animeEpisodeNumbering" to "season-local",
                ),
            )
            println("SALT-LIVE $provider Naruto Shippuden S22E42 (absolute 500): ${streams.size} result(s), names=${streams.map { it.name }}, titles=${streams.map { it.title }}")
            assertTrue(streams.isNotEmpty(), "$provider did not resolve the verified AniZip S22E42 / absolute E500 crosswalk")
            assertTrue(streams.all { it.title.contains("S22 E42") }, "$provider exposed the provider's global route number as the selected episode: ${streams.map { it.title }}")
            assertTrue(streams.none { it.title.contains("S22 E500") || it.title.contains("S1 E42") },
                "$provider mislabeled the mapped episode or fell back to Season 1: ${streams.map { it.title }}")
        }
    }
}
