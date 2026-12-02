package com.nuvio.app.features.streams

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Exercises the real desktop HTTP implementation against loopback only. */
class SourceReadinessHttpDesktopTest {
    @Test
    fun `direct probe forwards range and request headers for a media response`() = runBlocking {
        val range = AtomicReference<String?>()
        val referer = AtomicReference<String?>()
        withServer { server ->
            val path = "/manifest-${UUID.randomUUID()}"
            server.createContext(path) { exchange ->
                range.set(exchange.requestHeaders.getFirst("Range"))
                referer.set(exchange.requestHeaders.getFirst("Referer"))
                val body = "#EXTM3U\n#EXTINF:6,local probe\nsegment.ts\n".toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()

            val url = "HTTP://127.0.0.1:${server.address.port}$path"
            val result = SourceReadinessChecks.check(stream(
                url = url,
                headers = mapOf("Referer" to "https://local-test.invalid/watch"),
            ))

            assertEquals(SourceReadiness.REACHABLE, result)
            assertEquals("bytes=0-2047", range.get())
            assertEquals("https://local-test.invalid/watch", referer.get())
            assertTrue(result.label.contains("playback unverified"))
        }
    }

    @Test
    fun `direct probe rejects html challenge returned with success status`() = runBlocking {
        withServer { server ->
            val path = "/challenge-${UUID.randomUUID()}"
            server.createContext(path) { exchange ->
                val body = "<!doctype html><html>challenge</html>".toByteArray()
                exchange.responseHeaders.add("Content-Type", "video/mp4")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()

            assertEquals(
                SourceReadiness.FAILED,
                SourceReadinessChecks.check(stream("http://127.0.0.1:${server.address.port}$path")),
            )
        }
    }

    @Test
    fun `direct probe reports forbidden response as unavailable`() = runBlocking {
        withServer { server ->
            val path = "/forbidden-${UUID.randomUUID()}"
            server.createContext(path) { exchange ->
                val body = "blocked".toByteArray()
                exchange.sendResponseHeaders(403, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.start()

            assertEquals(
                SourceReadiness.FAILED,
                SourceReadinessChecks.check(stream("http://127.0.0.1:${server.address.port}$path")),
            )
        }
    }

    @Test
    fun `client resolved stream is deferred to resolver instead of probing url`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val path = "/must-not-be-requested-${UUID.randomUUID()}"
        var requestCount = 0
        server.createContext(path) { exchange ->
            requestCount += 1
            exchange.sendResponseHeaders(500, -1)
            exchange.close()
        }
        server.start()
        try {
            val stream = StreamItem(
                url = "http://127.0.0.1:${server.address.port}$path",
                clientResolve = StreamClientResolve(),
                addonName = "Local test",
                addonId = "local-test",
            )

            assertEquals(SourceReadiness.RESOLVE, SourceReadinessChecks.check(stream))
            assertEquals(0, requestCount)
        } finally {
            server.stop(0)
        }
    }

    private fun stream(url: String, headers: Map<String, String> = emptyMap()) = StreamItem(
        url = url,
        addonName = "Local test",
        addonId = "local-test",
        behaviorHints = StreamBehaviorHints(
            proxyHeaders = headers.takeIf { it.isNotEmpty() }?.let { StreamProxyHeaders(request = it) },
        ),
    )

    private suspend fun withServer(block: suspend (HttpServer) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            block(server)
        } finally {
            server.stop(0)
        }
    }
}
