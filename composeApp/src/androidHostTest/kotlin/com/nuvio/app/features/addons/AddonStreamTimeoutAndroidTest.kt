package com.nuvio.app.features.addons

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Test
import kotlin.test.assertFails
import kotlin.test.assertTrue

class AddonStreamTimeoutAndroidTest {
    @Test
    fun requestTimeoutCapsSlowStreamRoute() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            server.start()

            val startedAt = System.nanoTime()
            assertFails {
                httpGetText(server.url("/stream").toString(), timeoutMillis = 250L)
            }
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
            assertTrue(elapsedMs < 1_200L, "request took ${elapsedMs}ms despite a 250ms timeout")
        }
    }
}
