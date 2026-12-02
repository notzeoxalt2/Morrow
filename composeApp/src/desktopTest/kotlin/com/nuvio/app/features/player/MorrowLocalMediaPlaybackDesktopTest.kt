package com.nuvio.app.features.player

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Opt-in smoke tests for Morrow's local proxy and bundled libmpv on generated media. */
class MorrowLocalMediaPlaybackDesktopTest {
    @Test
    fun `bundled player selects Hindi when generated clip has a Hindi track`() {
        assumeTrue("Local media playback probe is opt-in", System.getenv("MORROW_LOCAL_PLAYBACK_PROBE") == "1")
        val media = generateMedia(fileName = "morrow-generated-hindi-probe.mp4", includeHindi = true)
        val targets = hindiFirstTargets()

        val selectedAudio = playThroughMorrowProxy(media, targets)

        assertTrue(selectedAudio.equals("hin", ignoreCase = true) || selectedAudio.equals("hi", ignoreCase = true),
            "libmpv did not select the generated Hindi track: $selectedAudio")
    }

    @Test
    fun `bundled player falls back when generated clip has no Hindi track`() {
        assumeTrue("Local media playback probe is opt-in", System.getenv("MORROW_LOCAL_PLAYBACK_PROBE") == "1")
        val media = generateMedia(fileName = "morrow-generated-english-probe.mp4", includeHindi = false)

        val selectedAudio = playThroughMorrowProxy(media, hindiFirstTargets())

        assertTrue(selectedAudio.equals("eng", ignoreCase = true) || selectedAudio.equals("en", ignoreCase = true),
            "libmpv did not fall back to the available English track: $selectedAudio")
    }

    private fun hindiFirstTargets(): List<String> = sourcePreferredAudioTargets(
        providerName = "AnimeSalt",
        providerAddonId = null,
        fallback = listOf("ja", "en"),
    ).also { assertEquals("hi", it.first()) }

    private fun generateMedia(fileName: String, includeHindi: Boolean): File {
        val workDir = File(requireNotNull(System.getenv("MORROW_LOCAL_PLAYBACK_DIR")))
        assertTrue(workDir.mkdirs() || workDir.isDirectory, "Could not create the E/F local playback work directory")
        val media = File(workDir, fileName)
        val ffmpeg = System.getenv("MORROW_TEST_FFMPEG")?.takeIf(String::isNotBlank) ?: "ffmpeg"
        val command = buildList {
            addAll(listOf(
                ffmpeg,
                "-hide_banner", "-loglevel", "error", "-y",
                "-f", "lavfi", "-i", "color=c=blue:s=640x360:r=24:d=4",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=4",
            ))
            if (includeHindi) addAll(listOf("-f", "lavfi", "-i", "sine=frequency=880:duration=4"))
            addAll(listOf("-map", "0:v:0", "-map", "1:a:0"))
            if (includeHindi) addAll(listOf("-map", "2:a:0"))
            addAll(listOf("-c:v", "mpeg4", "-q:v", "3", "-pix_fmt", "yuv420p", "-c:a", "aac"))
            addAll(listOf("-metadata:s:a:0", "language=eng"))
            if (includeHindi) addAll(listOf("-metadata:s:a:1", "language=hin"))
            addAll(listOf("-shortest", "-movflags", "+faststart", media.absolutePath))
        }
        val encoder = ProcessBuilder(command).redirectErrorStream(true).start()
        assertTrue(encoder.waitFor(30, TimeUnit.SECONDS), "ffmpeg timed out generating the local test clip")
        val encoderOutput = encoder.inputStream.bufferedReader().use { it.readText() }
        assertEquals(0, encoder.exitValue(), "ffmpeg could not generate the local test clip: $encoderOutput")
        assertTrue(media.isFile && media.length() > 0L, "ffmpeg produced no local media file")
        return media
    }

    private fun playThroughMorrowProxy(media: File, audioTargets: List<String>): String {
        val expectedReferer = "https://morrow-local-playback.invalid/"
        val authorizedUpstreamRequest = AtomicBoolean(false)
        val mediaBytes = media.readBytes()
        val upstream = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        upstream.createContext("/probe.mp4") { exchange ->
            val authorized = exchange.requestHeaders.getFirst("Referer") == expectedReferer
            authorizedUpstreamRequest.set(authorized)
            exchange.responseHeaders.add("Content-Type", "video/mp4")
            exchange.sendResponseHeaders(if (authorized) 200 else 403, if (authorized) mediaBytes.size.toLong() else -1L)
            if (authorized) exchange.responseBody.use { it.write(mediaBytes) }
            exchange.close()
        }
        upstream.start()
        try {
            val sourceUrl = "http://127.0.0.1:${upstream.address.port}/probe.mp4"
            val morrowUrl = LocalStreamProxy.wrapUrl(sourceUrl, mapOf("Referer" to expectedReferer))
            val script = requireNotNull(System.getenv("MORROW_NATIVE_DECODE_SCRIPT"))
            val library = requireNotNull(System.getenv("MORROW_NATIVE_MPV_DLL"))
            val player = ProcessBuilder("python", script, library, morrowUrl, audioTargets.joinToString(","))
                .redirectErrorStream(true)
                .start()
            assertTrue(player.waitFor(50, TimeUnit.SECONDS), "Bundled libmpv timed out on the local Morrow proxy")
            val playerOutput = player.inputStream.bufferedReader().use { it.readText() }
            assertEquals(0, player.exitValue(), "Bundled libmpv did not decode the local proxied clip: $playerOutput")
            assertTrue(Regex("\"decoded\"\\s*:\\s*true").containsMatchIn(playerOutput), playerOutput)
            assertTrue(authorizedUpstreamRequest.get(), "Morrow proxy did not forward the configured Referer")
            return Regex("\"selectedAudioLanguage\"\\s*:\\s*\"([^\"]+)\"")
                .find(playerOutput)?.groupValues?.getOrNull(1)
                .orEmpty()
        } finally {
            upstream.stop(0)
        }
    }
}
