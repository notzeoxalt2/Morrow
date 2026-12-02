package com.nuvio.app.features.plugins

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PluginEpisodeArgumentTest {
    private fun scraper(
        code: String,
        type: String = "anime",
        numbering: String? = null,
        id: String = "provider",
    ) = PluginScraper(
        id = id,
        repositoryUrl = "https://example.com/manifest.json",
        name = "Provider",
        description = "",
        version = "1",
        filename = "provider.js",
        supportedTypes = listOf(type),
        enabled = true,
        manifestEnabled = true,
        animeEpisodeNumbering = numbering,
        code = code,
    )

    @Test fun legacyAnimeProviderDefaultsToSeasonLocalEpisode() {
        assertEquals(18, scraper("function getStreams(id, type, season, episode) {}")
            .episodeArgument(18, 117, isAnime = true, season = 2))
    }

    @Test fun unverifiedSharedResolverAliasesAreBlockedForLaterSeasons() {
        listOf("animepahe", "anidb", "aniwaves", "anitaku", "kurage", "animedekho", "anime-nexus", "lunarx")
            .forEach { providerId ->
                val provider = scraper("function getStreams(id, type, season, episode) {}", id = "cached-repo:$providerId")
                assertEquals("unverified", provider.animeEpisodeNumberingMode(), providerId)
                assertTrue(provider.requiresVerifiedAnimeEpisodeNumbering(season = 2, isAnime = true), providerId)
                assertFalse(provider.requiresVerifiedAnimeEpisodeNumbering(season = 1, isAnime = true), providerId)
            }
    }

    @Test fun explicitUnverifiedManifestModeIsRecognized() {
        val provider = scraper("", numbering = "unverified", id = "animedekho")
        assertEquals("unverified", provider.animeEpisodeNumberingMode())
        assertTrue(provider.requiresVerifiedAnimeEpisodeNumbering(season = 3, isAnime = true))
    }

    @Test fun flatCatalogReceivesAbsoluteEpisodeOnlyWhenDeclared() {
        assertEquals(117, scraper("function getStreams(id, type, season, episode) {}", numbering = "absolute")
            .episodeArgument(18, 117, isAnime = true, season = 2))
    }

    @Test fun knownAniListInstallmentProviderUsesEntryEpisodeWhenCachedManifestIsOld() {
        val knownFlatProvider = scraper("function getStreams(id, type, season, episode) {}", id = "cached-repo:miruro")
        assertEquals("anilist-entry", knownFlatProvider.animeEpisodeNumberingMode())
        assertEquals(true, knownFlatProvider.usesAniListEntryEpisodeNumbering())
        assertEquals(1, knownFlatProvider.episodeArgument(1, 117, isAnime = true, season = 2))
    }

    @Test fun explicitAbsoluteContractOverridesLegacyEntryFallback() {
        val declaredFlat = scraper("", id = "cached-repo:miruro", numbering = "absolute")
        assertEquals(false, declaredFlat.usesAniListEntryEpisodeNumbering())
        assertEquals("absolute", declaredFlat.animeEpisodeNumberingMode())
        assertEquals(37, declaredFlat.episodeArgument(12, 37, isAnime = true, season = 2))
    }

    @Test fun kickAssAnimeRequiresAnAniListEntryForLaterSeasons() {
        assertEquals(true, scraper("", id = "cached-repo:kickassanime").usesAniListEntryEpisodeNumbering())
        assertEquals(true, scraper("", id = "cached-repo:animegg").usesAniListEntryEpisodeNumbering())
        assertEquals(true, scraper("", id = "cached-repo:hianime-site").usesAniListEntryEpisodeNumbering())
    }

    @Test fun cachedAniListInstallmentCatalogsUseEntryEpisodeWhenManifestIsOld() {
        listOf("animegg", "anikage", "anidap", "anistream", "animex", "justanime", "miruro", "reanime", "meguanimes", "kickassanime", "hianime-site").forEach { providerId ->
            val provider = scraper(
                "function getStreams(id, type, season, episode) {}",
                id = "cached-repo:$providerId",
            )
            assertEquals("anilist-entry", provider.animeEpisodeNumberingMode(), providerId)
            assertEquals(true, provider.usesAniListEntryEpisodeNumbering(), providerId)
            assertEquals(12, provider.episodeArgument(12, 37, isAnime = true, season = 2), providerId)
        }
    }

    @Test fun explicitSeasonLocalManifestOverridesKnownProviderFallback() {
        val provider = scraper("function getStreams(id, type, season, episode) {}", numbering = "season-local", id = "miruro")
        assertEquals("season-local", provider.animeEpisodeNumberingMode())
        assertEquals(false, provider.usesAniListEntryEpisodeNumbering())
        assertEquals(1, provider.episodeArgument(1, 117, isAnime = true, season = 2))
    }

    @Test fun cachedNativeSeasonCatalogsKeepTheirKnownCoordinateFormat() {
        listOf("animesalt", "saltanime", "animeworld", "watchanimeworld").forEach { providerId ->
            val provider = scraper(
                "function getStreams(id, type, season, episode) {}",
                numbering = null,
                id = "cached-repo:$providerId",
            )
            assertEquals("season-local", provider.animeEpisodeNumberingMode(), providerId)
            assertEquals(false, provider.requiresVerifiedAnimeEpisodeNumbering(season = 2, isAnime = true), providerId)
            assertEquals(1, provider.episodeArgument(1, 117, isAnime = true, season = 2), providerId)
        }
    }

    @Test fun seasonLocalSaltProvidersRequestAnOptionalAbsoluteCrosswalkForLaterSeasons() {
        listOf("animesalt", "saltanime").forEach { providerId ->
            val provider = scraper(
                "function getStreams(id, type, season, episode) {}",
                numbering = "season-local",
                id = "cached-repo:$providerId",
            )
            assertTrue(provider.needsAbsoluteAnimeEpisodeHint(season = 5, isAnime = true), providerId)
            assertFalse(provider.needsAbsoluteAnimeEpisodeHint(season = 1, isAnime = true), providerId)
            assertFalse(provider.needsAbsoluteAnimeEpisodeHint(season = 5, isAnime = false), providerId)
        }

        val seasonOnlyCatalog = scraper(
            "function getStreams(id, type, season, episode) {}",
            numbering = "season-local",
            id = "cached-repo:animeworld",
        )
        assertFalse(seasonOnlyCatalog.needsAbsoluteAnimeEpisodeHint(season = 5, isAnime = true))
    }

    @Test fun undeclaredAnimeNumberingDoesNotDefaultToSeasonLocal() {
        val provider = scraper(
            "function getStreams(id, type, season, episode) {}",
            numbering = null,
            id = "new-anime-adapter",
        )

        assertEquals("unverified", provider.animeEpisodeNumberingMode())
        assertEquals(true, provider.requiresVerifiedAnimeEpisodeNumbering(season = 2, isAnime = true))
        assertEquals(false, provider.requiresVerifiedAnimeEpisodeNumbering(season = 1, isAnime = true))
    }

    @Test fun flatCatalogDoesNotGuessAbsoluteNumberForLaterSeason() {
        val flatProvider = scraper("function getStreams(id, type, season, episode) {}", numbering = "absolute")
        assertEquals(null, flatProvider.episodeArgument(12, null, isAnime = true, season = 2))
        assertEquals(true, flatProvider.requiresVerifiedAbsoluteAnimeEpisode(season = 2, absoluteAnimeEpisode = null, isAnime = true))
        assertEquals(false, flatProvider.requiresVerifiedAbsoluteAnimeEpisode(season = 2, absoluteAnimeEpisode = 117, isAnime = true))
    }

    @Test fun flatCatalogCanUseSeasonOneEpisodeWhenAbsoluteMappingIsMissing() {
        val flatProvider = scraper("function getStreams(id, type, season, episode) {}", numbering = "absolute")
        assertEquals(12, flatProvider.episodeArgument(12, null, isAnime = true, season = 1))
        assertEquals(false, flatProvider.requiresVerifiedAbsoluteAnimeEpisode(season = 1, absoluteAnimeEpisode = null, isAnime = true))
    }

    @Test fun enabledAnimeX1ProvidersKeepTheirDeclaredSeasonCoordinateAtHighSeasons() {
        val enabledContracts = mapOf(
            "hianime-site" to "anilist-entry",
            "animesalt" to "season-local",
            "anikage" to "anilist-entry",
            "miruro" to "anilist-entry",
            "reanime" to "anilist-entry",
            "animeheaven" to "anilist-entry",
            "saltanime" to "season-local",
            "kickassanime" to "anilist-entry",
            "anidap" to "anilist-entry",
            "anistream" to "anilist-entry",
            "animex" to "anilist-entry",
            "justanime" to "anilist-entry",
            "zokoanime" to "anilist-entry",
            "anihosts" to "anilist-entry",
            "animetvplus" to "anilist-entry",
            "shonen" to "anilist-entry",
            "anigato" to "anilist-entry",
        )

        assertEquals(17, enabledContracts.size)
        enabledContracts.forEach { (providerId, expectedMode) ->
            val provider = scraper(
                code = "function getStreams(id, type, season, episode) {}",
                numbering = expectedMode,
                id = "morrowx1anime:$providerId",
            )
            assertEquals(expectedMode, provider.animeEpisodeNumberingMode(), providerId)
            assertFalse(provider.requiresVerifiedAnimeEpisodeNumbering(season = 6, isAnime = true), providerId)
            assertEquals(15, provider.episodeArgument(15, 135, isAnime = true, season = 6), providerId)
        }
    }

    @Test fun seasonAwareAnimeProviderKeepsSeasonLocalEpisode() {
        assertEquals(18, scraper("const context = MORROW_MEDIA_CONTEXT.animeEpisode;")
            .episodeArgument(18, 117, isAnime = true, season = 2))
    }

    @Test fun nonAnimeProviderKeepsRequestedEpisode() {
        assertEquals(18, scraper("function getStreams(id, type, season, episode) {}", "tv")
            .episodeArgument(18, 117, isAnime = true))
    }

    @Test fun multiServerProvidersKeepTheirExtendedLookupWindow() {
        assertEquals(PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS, pluginExecutionTimeoutMs("https://repo.example/manifest.json:animesalt"))
        assertEquals(PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS, pluginExecutionTimeoutMs("https://repo.example/manifest.json:saltanime"))
        assertEquals(PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS, pluginExecutionTimeoutMs("saltanime-live-one-piece-s2e1"))
        assertEquals(PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS, pluginExecutionTimeoutMs("https://repo.example/manifest.json:animegg"))
        assertEquals(PLUGIN_EXTENDED_EXECUTION_TIMEOUT_MS, pluginExecutionTimeoutMs("https://repo.example/manifest.json:aniflix-server-2"))
        assertEquals(PLUGIN_DEFAULT_EXECUTION_TIMEOUT_MS, pluginExecutionTimeoutMs("https://repo.example/manifest.json:hianime-site"))
    }
}
