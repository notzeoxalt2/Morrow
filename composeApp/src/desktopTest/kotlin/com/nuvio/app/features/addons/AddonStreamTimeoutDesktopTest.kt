package com.nuvio.app.features.addons

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFails
import kotlin.test.assertTrue
import java.net.InetSocketAddress

class AddonStreamTimeoutDesktopTest {
    @Test
    fun requestTimeoutCapsSlowStreamRoute() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/stream") { exchange ->
            try {
                Thread.sleep(1_500L)
                exchange.sendResponseHeaders(200, 2)
                exchange.responseBody.use { it.write("{}".encodeToByteArray()) }
            } catch (_: Exception) {
                exchange.close()
            }
        }
        server.start()
        try {
            val startedAt = System.nanoTime()
            assertFails {
                httpGetText("http://127.0.0.1:${server.address.port}/stream", timeoutMillis = 250L)
            }
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
            assertTrue(elapsedMs < 1_200L, "request took ${elapsedMs}ms despite a 250ms timeout")
        } finally {
            server.stop(0)
        }
    }
}
