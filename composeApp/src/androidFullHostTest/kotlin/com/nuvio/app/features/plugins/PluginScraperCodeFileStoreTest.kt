package com.nuvio.app.features.plugins

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PluginScraperCodeFileStoreTest {
    @Test
    fun scraperCodeRoundTripsWithoutRewritingUnlessRequested() {
        val root = Files.createTempDirectory("nuvio-plugin-code").toFile()
        try {
            val store = PluginScraperCodeFileStore(root)
            val scraperId = "https://plugins.example/manifest.json:scraper"
            val original = "x".repeat(4 * 1024 * 1024)
            val refreshed = "updated scraper"

            assertFalse(store.contains(1, scraperId))
            assertTrue(store.save(1, scraperId, original, overwrite = false))
            assertEquals(original, store.load(1, scraperId))

            assertTrue(store.save(1, scraperId, refreshed, overwrite = false))
            assertEquals(original, store.load(1, scraperId))

            assertTrue(store.save(1, scraperId, refreshed, overwrite = true))
            assertEquals(refreshed, store.load(1, scraperId))
            assertFalse(store.contains(2, scraperId))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun concurrentSavesForDifferentScrapersRemainIndependentAndReadable() {
        val root = Files.createTempDirectory("nuvio-plugin-code-concurrent").toFile()
        val store = PluginScraperCodeFileStore(root)
        val workers = Executors.newFixedThreadPool(6)
        val start = CountDownLatch(1)
        val entries = (1..6).map { index ->
            "provider-$index" to "scraper-$index:" + "x".repeat(256 * 1024)
        }
        try {
            val writes = entries.map { (scraperId, code) ->
                workers.submit<Boolean> {
                    start.await()
                    store.save(1, scraperId, code, overwrite = true)
                }
            }
            start.countDown()

            writes.forEach { assertTrue(it.get(15, TimeUnit.SECONDS)) }
            entries.forEach { (scraperId, expected) ->
                assertEquals(expected, store.load(1, scraperId))
            }
        } finally {
            workers.shutdownNow()
            workers.awaitTermination(5, TimeUnit.SECONDS)
            root.deleteRecursively()
        }
    }
}
