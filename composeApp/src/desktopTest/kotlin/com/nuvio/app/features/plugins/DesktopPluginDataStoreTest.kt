package com.nuvio.app.features.plugins

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopPluginDataStoreTest {
    @Test
    fun lazilyReadsLegacyStateAndScraperCodeWithoutRewritingTheLegacyStore() {
        val root = Files.createTempDirectory("morrow-plugin-store-test")
        try {
            val legacy = root.resolve("morrow_plugins.properties")
            val state = "{\"active\":true,\"title\":\"雪\"}"
            val code = "const label = \"line one\\nline two = yes\";"
            val properties = Properties().apply {
                setProperty("plugins_state_2", state)
                setProperty("scraper_code_2_${pluginDigestHex("SHA256", "provider:2")}", code)
                setProperty("settings_provider:2", "{\"enabled\":true}")
            }
            val bytes = ByteArrayOutputStream().also { properties.store(it, "legacy fixture") }.toByteArray()
            Files.write(legacy, bytes)

            val store = DesktopPluginDataStore(root)
            assertEquals(state, store.loadState(2))
            assertTrue(store.hasScraperCode(2, "provider:2"))
            assertEquals(code, store.loadScraperCode(2, "provider:2"))
            assertEquals("{\"enabled\":true}", store.loadScraperSettings("provider:2"))

            assertTrue(Files.exists(root.resolve("plugin-data/state/2.json")))
            assertEquals(bytes.toList(), Files.readAllBytes(legacy).toList())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun writesOnlyTheSelectedScraperFileAndRespectsNoOverwrite() {
        val root = Files.createTempDirectory("morrow-plugin-write-test")
        try {
            val code = "export function getStreams() { return []; }"
            val store = DesktopPluginDataStore(root)
            assertTrue(store.saveScraperCode(1, "provider one", code, overwrite = false))
            assertTrue(store.saveScraperCode(1, "provider one", "changed", overwrite = false))
            assertEquals(code, store.loadScraperCode(1, "provider one"))
            assertFalse(Files.exists(root.resolve("morrow_plugins.properties")))
            assertTrue(Files.exists(root.resolve("plugin-data/scrapers/profile-1/${pluginDigestHex("SHA256", "provider one")}.js")))
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
