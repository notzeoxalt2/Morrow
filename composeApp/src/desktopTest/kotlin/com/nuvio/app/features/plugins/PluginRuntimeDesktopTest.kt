package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PluginRuntimeDesktopTest {
    @Test
    fun `runtime resolves protocol relative player playlists`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function() {
                    return [{ title: 'URL resolution', url: new URL('//media.example/master.m3u8', 'https://player.example/embed').toString() }];
                };
            """.trimIndent(),
            tmdbId = "603", mediaType = "movie", season = null, episode = null,
            scraperId = "url-resolution-test",
        )
        assertEquals("https://media.example/master.m3u8", results.single().url)
    }
    @Test
    fun `desktop runtime surfaces provider errors instead of reporting an empty catalog`() = runBlocking {
        val error = assertFailsWith<IllegalStateException> {
            PluginRuntime.executePlugin(
                code = "module.exports.getStreams = async function() { throw new Error('catalog HTTP 403'); };",
                tmdbId = "603",
                mediaType = "movie",
                season = null,
                episode = null,
                scraperId = "desktop-runtime-error-test",
            )
        }

        assertTrue(error.message.orEmpty().contains("catalog HTTP 403"))
    }

    @Test
    fun `desktop runtime executes scraper code`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function(tmdbId, mediaType) {
                    return [{
                        title: "Desktop stream " + tmdbId + " " + mediaType,
                        url: "https://example.test/movie.mp4",
                        quality: "1080p",
                        provider: "Desktop Test"
                    }];
                };
            """.trimIndent(),
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-test",
        )

        assertEquals(1, results.size)
        assertEquals("Desktop stream 603 movie", results.single().title)
        assertEquals("https://example.test/movie.mp4", results.single().url)
        assertEquals("1080p", results.single().quality)
        assertEquals("Desktop Test", results.single().provider)
    }

    @Test
    fun `desktop runtime accepts single and wrapped stream result objects`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function() {
                    return { data: { streams: [
                        { title: "Wrapped server A", url: "https://example.test/a.m3u8", language: "hi" },
                        { title: "Wrapped server B", url: "https://example.test/b.m3u8", language: "en" }
                    ] } };
                };
            """.trimIndent(),
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-wrapped-results-test",
        )

        assertEquals(2, results.size)
        assertEquals(listOf("https://example.test/a.m3u8", "https://example.test/b.m3u8"), results.map { it.url })
        assertEquals(listOf("hi", "en"), results.map { it.language })

        val single = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function() {
                    return { title: "Single server", url: "https://example.test/single.mp4" };
                };
            """.trimIndent(),
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-single-result-test",
        )
        assertEquals("https://example.test/single.mp4", single.single().url)
    }

    @Test
    fun `desktop runtime normalizes common stream url aliases and singular wrappers`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function() {
                    return { result: [
                        { title: "File field", file: "https://example.test/file.m3u8" },
                        { title: "Source field", src: "https://example.test/src.mp4" },
                        "https://example.test/direct.mpd"
                    ] };
                };
            """.trimIndent(),
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-url-alias-test",
        )

        assertEquals(
            listOf(
                "https://example.test/file.m3u8",
                "https://example.test/src.mp4",
                "https://example.test/direct.mpd",
            ),
            results.map { it.url },
        )
    }

    @Test
    fun `desktop runtime merges nested provider wrappers and quality maps`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function() {
                    return {
                        streams: [{ result: [{ url: "https://example.test/1080.m3u8" }] }],
                        data: { sources: { "720p": "https://example.test/720.mp4" } }
                    };
                };
            """.trimIndent(),
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-nested-wrapper-test",
        )

        assertEquals(
            listOf("https://example.test/1080.m3u8", "https://example.test/720.mp4"),
            results.map { it.url },
        )
        assertEquals("720p", results.last().quality)
    }

    @Test
    fun `desktop runtime reports unsupported provider result shape`() = runBlocking {
        val error = assertFailsWith<IllegalStateException> {
            PluginRuntime.executePlugin(
                code = "module.exports.getStreams = async function() { return { data: { ok: true } }; };",
                tmdbId = "603",
                mediaType = "movie",
                season = null,
                episode = null,
                scraperId = "desktop-runtime-unsupported-shape-test",
            )
        }

        assertTrue(error.message.orEmpty().contains("unsupported stream result format"))
    }

    @Test
    fun `desktop runtime reports nonempty stream objects without usable urls`() = runBlocking {
        val error = assertFailsWith<IllegalStateException> {
            PluginRuntime.executePlugin(
                code = "module.exports.getStreams = async function() { return [{ title: 'No media URL' }]; };",
                tmdbId = "603",
                mediaType = "movie",
                season = null,
                episode = null,
                scraperId = "desktop-runtime-missing-url-test",
            )
        }

        assertTrue(error.message.orEmpty().contains("none contained a usable URL"))
    }

    @Test
    fun `desktop runtime treats explicit empty stream wrapper as a valid no-results response`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = "module.exports.getStreams = async function() { return { data: { streams: [] } }; };",
            tmdbId = "603",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-empty-wrapper-test",
        )

        assertTrue(results.isEmpty())
    }

    @Test
    fun `desktop runtime handles concurrent scraper executions`() = runBlocking {
        val results = coroutineScope {
            (0 until 32).map { index ->
                async(Dispatchers.Default) {
                    PluginRuntime.executePlugin(
                        code = """
                            module.exports.getStreams = async function(tmdbId, mediaType) {
                                await Promise.resolve();
                                return [{
                                    title: "Concurrent stream " + tmdbId + " " + mediaType,
                                    url: "https://example.test/" + tmdbId + ".mp4",
                                    provider: "Desktop Stress Test"
                                }];
                            };
                        """.trimIndent(),
                        tmdbId = index.toString(),
                        mediaType = "movie",
                        season = null,
                        episode = null,
                        scraperId = "desktop-runtime-stress-$index",
                    )
                }
            }.awaitAll()
        }

        assertEquals(32, results.size)
        results.forEachIndexed { index, streams ->
            assertEquals(1, streams.size)
            assertEquals("https://example.test/$index.mp4", streams.single().url)
        }
    }

    @Test
    fun `desktop runtime parses proxyHeaders protocol relative urls link aliases and multi line size`() = runBlocking {
        val results = PluginRuntime.executePlugin(
            code = """
                module.exports.getStreams = async function() {
                    return {
                        links: [
                            {
                                title: "Proxy Headers Item",
                                link: "//cdn.example.test/video path/stream.m3u8",
                                size: "Multi line info\n1.45 GB\nextra text",
                                behaviorHints: {
                                    proxyHeaders: {
                                        request: {
                                            Referer: "https://provider.example/",
                                            "User-Agent": "TestAgent/1.0"
                                        }
                                    }
                                },
                                headers: {
                                    referer: "https://override.example/"
                                },
                                subtitles: [
                                    { file: "//subs.example.test/en.vtt", lang: "en" }
                                ]
                            },
                            "//plain.example.test/direct.mp4"
                        ]
                    };
                };
            """.trimIndent(),
            tmdbId = "550",
            mediaType = "movie",
            season = null,
            episode = null,
            scraperId = "desktop-runtime-link-formats-test",
        )

        assertEquals(2, results.size)
        val first = results[0]
        assertEquals("https://cdn.example.test/video%20path/stream.m3u8", first.url)
        assertEquals("1.45 GB", first.size)
        assertEquals("https://override.example/", first.headers?.get("referer"))
        assertEquals("TestAgent/1.0", first.headers?.get("User-Agent"))
        assertEquals(2, first.headers?.size)
        assertEquals("https://subs.example.test/en.vtt", first.subtitles?.single()?.url)
        assertEquals("en", first.subtitles?.single()?.language)

        val second = results[1]
        assertEquals("https://plain.example.test/direct.mp4", second.url)
    }
}
