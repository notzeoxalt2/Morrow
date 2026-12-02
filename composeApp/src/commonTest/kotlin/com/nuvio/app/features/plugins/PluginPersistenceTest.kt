package com.nuvio.app.features.plugins

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PluginPersistenceTest {
    private val json = Json { encodeDefaults = true }

    @Test
    fun recentRepositoryDoesNotRequireRefresh() {
        val now = 10 * PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS

        assertFalse(
            isPluginRepositoryRefreshDue(
                lastUpdatedEpochMs = now - PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS + 1L,
                nowEpochMs = now,
            ),
        )
    }

    @Test
    fun staleOrUninitializedRepositoryRequiresRefresh() {
        val now = 10 * PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS

        assertTrue(
            isPluginRepositoryRefreshDue(
                lastUpdatedEpochMs = now - PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS,
                nowEpochMs = now,
            ),
        )
        assertTrue(isPluginRepositoryRefreshDue(lastUpdatedEpochMs = 0L, nowEpochMs = now))
    }

    @Test
    fun bundledRepositoryRefreshesOnlyWhenItsVersionChanges() {
        assertFalse(isBundledPluginRepositoryRefreshDue("1.8.4", "1.8.4"))
        assertTrue(isBundledPluginRepositoryRefreshDue("1.8.3", "1.8.4"))
        assertTrue(isBundledPluginRepositoryRefreshDue("1.8.4", null))
    }

    @Test
    fun failedProviderUpdateRetainsTheLastCachedScript() {
        val cached = pluginScraper("last-known-good provider code")
        val result = cached.retainCachedCodeAfterLoadFailure(
            scraperId = cached.id,
            repositoryUrl = cached.repositoryUrl,
            manifestScraper = PluginManifestScraper(
                id = "scraper",
                name = "Scraper",
                version = "2.0.0",
                filename = "scraper.js",
            ),
        )

        assertEquals("last-known-good provider code", result.code)
        assertEquals(cached.version, result.version)
        assertTrue(result.description.contains("Using cached provider code v${cached.version}"))
        assertTrue(result.enabled)
    }

    @Test
    fun metadataStateDoesNotSerializeScraperSourceCode() {
        val sourceCode = "module.exports = " + "x".repeat(4 * 1024 * 1024)
        val stored = PluginsUiState(
            scrapers = listOf(pluginScraper(sourceCode)),
        ).toStoredPluginsState()

        val encoded = json.encodeToString(stored)

        assertNull(stored.scrapers.single().code)
        assertTrue(encoded.length < 2_048)
        assertFalse(sourceCode in encoded)
    }

    @Test
    fun cachedScraperCodeRestoresOfflineWithoutMigration() {
        val sourceCode = "offline scraper source"
        val stored = pluginScraper(sourceCode).toStoredPluginScraper()

        val restored = stored.restorePluginScraper { scraperId ->
            if (scraperId == stored.id) sourceCode else null
        }

        assertEquals(sourceCode, restored?.scraper?.code)
        assertFalse(restored?.requiresMigration ?: true)
    }

    @Test
    fun legacyEmbeddedScraperCodeIsPreservedForMigration() {
        val sourceCode = "legacy scraper source"
        val stored = pluginScraper(sourceCode)
            .toStoredPluginScraper()
            .copy(code = sourceCode)

        val restored = stored.restorePluginScraper { null }

        assertEquals(sourceCode, restored?.scraper?.code)
        assertTrue(restored?.requiresMigration == true)
    }

    private fun pluginScraper(code: String): PluginScraper = PluginScraper(
        id = "https://plugins.example/manifest.json:scraper",
        repositoryUrl = "https://plugins.example/manifest.json",
        name = "Scraper",
        description = "",
        version = "1.0.0",
        filename = "scraper.js",
        supportedTypes = listOf("movie", "tv"),
        enabled = true,
        manifestEnabled = true,
        code = code,
    )
}
